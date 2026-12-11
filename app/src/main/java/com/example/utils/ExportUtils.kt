package com.example.utils

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.model.DebtPayment
import com.example.data.model.DebtRecord
import com.example.data.model.ExchangeRatesState
import com.example.data.model.FinancialTransaction
import com.example.data.model.SharedJamiya
import com.example.data.model.SharedJamiyaMember
import com.example.data.model.TransactionStatus
import com.example.data.model.TransactionType
import com.example.data.model.safeEnum
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.money.MoneyMath
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * تصدير التقارير: PDF شهري، PDF لكل الأشهر، CSV، وكشف حساب دين لأي شخص.
 * كل النصوص العربية تُرسم عبر StaticLayout لضمان تشكيل الحروف واتجاه RTL الصحيح.
 */
object ExportUtils {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 34f

    private const val NAVY = 0xFF0B3B6F.toInt()
    private const val NAVY_DARK = 0xFF071C33.toInt()
    private const val GOLD = 0xFFC8A24A.toInt()
    private const val TEXT = 0xFF0F1B2D.toInt()
    private const val MUTED = 0xFF4A5B70.toInt()
    private const val LIGHT_ROW = 0xFFF4F7FB.toInt()

    // ──────────────────────────────────────────────────────────────
    // CSV
    // ──────────────────────────────────────────────────────────────

    fun exportCsvAndShare(
        context: Context,
        transactions: List<FinancialTransaction>,
        fileNamePrefix: String = "tawfeer_report"
    ): Result<Unit> {
        return runCatching {
            val file = File(context.cacheDir, "${fileNamePrefix}_${System.currentTimeMillis()}.csv")
            val sb = StringBuilder()
            sb.append('\uFEFF')
            sb.append("Date,Type,Status,Amount,Currency,Category,Provider,Merchant,Source,Attachment,Note\n")
            transactions.forEach { tx ->
                val date = CurrencyUtils.formatDateShort(tx.occurredAtMillis)
                val safeNote = tx.note.replace(",", " ").replace("\n", " ")
                val safeMerchant = tx.merchant.replace(",", " ")
                val safeAttachment = tx.attachmentRef.orEmpty().replace(",", " ")
                sb.append(
                    "$date,${tx.type},${tx.status},${tx.effectiveAmountDouble()},${tx.currency}," +
                        "${tx.category},${tx.providerName},$safeMerchant,${tx.source},$safeAttachment,$safeNote\n"
                )
            }
            file.writeText(sb.toString(), Charsets.UTF_8)
            shareFile(context, file, "text/csv", "مشاركة تقرير توفير (CSV)")
        }
    }

    // ──────────────────────────────────────────────────────────────
    // PDF: تقرير شهري
    // ──────────────────────────────────────────────────────────────

    fun exportMonthlyReportPdf(
        context: Context,
        monthLabel: String,
        transactions: List<FinancialTransaction>,
        displayCurrency: String,
        rates: ExchangeRatesState
    ): Result<Unit> {
        return runCatching {
            val summary = LedgerCalculator.summarizeForReports(transactions, displayCurrency, rates)
            val doc = PdfDocument()
            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            var y = drawDocumentHeader(
                canvas,
                title = "كشف العمليات الشهرية — $monthLabel",
                subtitle = buildSummaryLine(summary, displayCurrency, transactions.size)
            )
            y = drawSectionTitle(canvas, "تفاصيل العمليات", y)

            transactions.sortedBy { it.occurredAtMillis }.forEach { tx ->
                if (y > PAGE_HEIGHT - 70f) {
                    drawPageFooter(canvas, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = drawDocumentHeader(canvas, "كشف العمليات الشهرية — $monthLabel", "")
                    y = drawSectionTitle(canvas, "تفاصيل العمليات (تكملة)", y)
                }
                y = drawTransactionRow(canvas, tx, y)
            }

            // ملخص التصنيفات
            y += 14f
            if (y > PAGE_HEIGHT - 150f) {
                drawPageFooter(canvas, pageNumber)
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = drawDocumentHeader(canvas, "كشف العمليات الشهرية — $monthLabel", "")
            }
            y = drawSectionTitle(canvas, "ملخص الإنفاق حسب التصنيف", y)
            summary.categoryNetExpensesMinor.entries
                .sortedByDescending { it.value }
                .forEach { entry ->
                    y = drawTableLine(
                        canvas,
                        rightText = entry.key,
                        leftText = MoneyMath.formatMinorUnits(entry.value, displayCurrency),
                        y = y
                    )
                }

            drawPageFooter(canvas, pageNumber)
            doc.finishPage(page)

            val file = File(context.cacheDir, "tawfeer_month_${monthLabel.replace('/', '-')}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()
            shareFile(context, file, "application/pdf", "مشاركة تقرير الشهر $monthLabel")
        }
    }

    // ──────────────────────────────────────────────────────────────
    // PDF: جميع الأشهر (كل شهر في صفحات مرتبة)
    // ──────────────────────────────────────────────────────────────

    fun exportAllMonthsPdf(
        context: Context,
        transactions: List<FinancialTransaction>,
        displayCurrency: String,
        rates: ExchangeRatesState
    ): Result<Unit> {
        return runCatching {
            val months = groupByMonth(transactions)
            require(months.isNotEmpty()) { "لا توجد عمليات للتصدير" }
            val doc = PdfDocument()
            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            var y = drawDocumentHeader(
                canvas,
                title = "التقرير المالي الشامل — كل الأشهر",
                subtitle = "عدد الأشهر: ${months.size} • عدد العمليات: ${transactions.size}"
            )

            months.forEach { (monthLabel, monthTx) ->
                val summary = LedgerCalculator.summarizeForReports(monthTx, displayCurrency, rates)
                if (y > PAGE_HEIGHT - 170f) {
                    drawPageFooter(canvas, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = drawDocumentHeader(canvas, "التقرير المالي الشامل — كل الأشهر", "")
                }

                y = drawMonthBanner(canvas, monthLabel, summary, displayCurrency, monthTx.size, y)
                monthTx.sortedBy { it.occurredAtMillis }.forEach { tx ->
                    if (y > PAGE_HEIGHT - 70f) {
                        drawPageFooter(canvas, pageNumber)
                        doc.finishPage(page)
                        pageNumber++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                        canvas = page.canvas
                        y = drawDocumentHeader(canvas, "التقرير المالي الشامل — كل الأشهر", "")
                        y = drawMonthBanner(canvas, "$monthLabel (تكملة)", summary, displayCurrency, monthTx.size, y)
                    }
                    y = drawTransactionRow(canvas, tx, y)
                }
                y += 16f
            }

            drawPageFooter(canvas, pageNumber)
            doc.finishPage(page)

            val file = File(context.cacheDir, "tawfeer_all_months_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()
            shareFile(context, file, "application/pdf", "مشاركة التقرير الشامل (PDF)")
        }
    }

    // ──────────────────────────────────────────────────────────────
    // PDF: كشف حساب دين لأي شخص
    // ──────────────────────────────────────────────────────────────

    fun exportDebtStatementPdf(
        context: Context,
        personName: String,
        debts: List<DebtRecord>,
        paymentsByDebt: Map<String, List<DebtPayment>>,
        displayCurrency: String
    ): Result<Unit> {
        return runCatching {
            require(debts.isNotEmpty()) { "لا توجد ديون مسجلة لهذا الشخص" }
            val doc = PdfDocument()
            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            val totalAmount = debts.sumOf { it.amount }
            val totalPaid = debts.sumOf { it.paidAmount }
            val remaining = (totalAmount - totalPaid).coerceAtLeast(0.0)
            val currency = debts.firstOrNull()?.currency ?: displayCurrency

            var y = drawDocumentHeader(
                canvas,
                title = "كشف حساب دين — $personName",
                subtitle = "تاريخ الإصدار: ${CurrencyUtils.formatDateShort(System.currentTimeMillis())}"
            )
            y = drawSummaryBox(
                canvas,
                listOf(
                    "إجمالي المبلغ" to CurrencyUtils.formatAmount(totalAmount, currency),
                    "إجمالي المسدد" to CurrencyUtils.formatAmount(totalPaid, currency),
                    "المتبقي" to CurrencyUtils.formatAmount(remaining, currency)
                ),
                y
            )

            y = drawSectionTitle(canvas, "الديون المسجلة", y)
            debts.forEach { debt ->
                if (y > PAGE_HEIGHT - 90f) {
                    drawPageFooter(canvas, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = drawDocumentHeader(canvas, "كشف حساب دين — $personName", "")
                }
                val direction = if (debt.direction == "LENT") "مستحق لي" else "مستحق عليّ"
                y = drawDebtRow(canvas, debt, direction, y)

                val payments = paymentsByDebt[debt.id].orEmpty()
                if (payments.isNotEmpty()) {
                    y = drawSmallLabel(canvas, "دفعات هذا الدين (${payments.size}):", y + 4f)
                    payments.forEach { payment ->
                        y = drawTableLine(
                            canvas,
                            rightText = "دفعة بتاريخ ${CurrencyUtils.formatDateShort(payment.paidAtMillis)}",
                            leftText = CurrencyUtils.formatAmount(payment.amount, payment.currency),
                            y = y
                        )
                    }
                }
                y += 10f
            }

            drawPageFooter(canvas, pageNumber)
            doc.finishPage(page)

            val safeName = personName.replace(Regex("[^\\p{L}0-9_-]"), "_").take(30)
            val file = File(context.cacheDir, "tawfeer_debt_${safeName}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()
            shareFile(context, file, "application/pdf", "مشاركة كشف حساب $personName")
        }
    }

    // ──────────────────────────────────────────────────────────────
    // PDF: كشف جمعية مشتركة (يُصدّره أي عضو ويراه الجميع)
    // ──────────────────────────────────────────────────────────────

    fun exportSharedJamiyaStatementPdf(
        context: Context,
        jamiya: SharedJamiya,
        members: List<SharedJamiyaMember>
    ): Result<Unit> {
        return runCatching {
            require(members.isNotEmpty()) { "لا توجد بيانات أعضاء لتصديرها" }
            val currency = jamiya.currency.ifBlank { "SAR" }
            val totalExpected = jamiya.monthlyShare * members.size
            val totalCollected = jamiya.monthlyShare * members.sumOf { it.paidMonths }
            val remaining = (totalExpected - totalCollected).coerceAtLeast(0.0)
            val paidMembers = members.count { it.paidMonths > 0 }
            val nextTurn = members.filter { !it.payoutReceived }.minByOrNull { it.turnOrder }

            val doc = PdfDocument()
            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            var y = drawDocumentHeader(
                canvas,
                title = "كشف جمعية — ${jamiya.title}",
                subtitle = "المنشئ: ${jamiya.ownerName} • تاريخ الإصدار: ${CurrencyUtils.formatDateShort(System.currentTimeMillis())}"
            )
            y = drawSummaryBox(
                canvas,
                listOf(
                    "السهم الشهري" to CurrencyUtils.formatAmount(jamiya.monthlyShare, currency),
                    "عدد الأعضاء" to members.size.toString(),
                    "المتوقع الكلي" to CurrencyUtils.formatAmount(totalExpected, currency),
                    "تم جمعه" to CurrencyUtils.formatAmount(totalCollected, currency),
                    "المتبقي" to CurrencyUtils.formatAmount(remaining, currency),
                    "دفعوا" to "$paidMembers/${members.size}",
                    "الدور القادم" to (nextTurn?.name ?: "اكتملت الأدوار")
                ),
                y
            )

            y = drawSectionTitle(canvas, "تحليل جميع الأعضاء", y)
            members.sortedBy { it.turnOrder }.forEach { member ->
                if (y > PAGE_HEIGHT - 80f) {
                    drawPageFooter(canvas, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = drawDocumentHeader(canvas, "كشف جمعية — ${jamiya.title}", "")
                }
                y = drawTableLine(
                    canvas,
                    rightText = "${member.name} • دفع ${member.paidMonths}/${members.size}",
                    leftText = if (member.payoutReceived) "استلم القبض" else "لم يقبض",
                    y = y
                )
            }

            drawPageFooter(canvas, pageNumber)
            doc.finishPage(page)

            val safeName = jamiya.title.replace(Regex("[^\\p{L}0-9_-]"), "_").take(30).ifBlank { "jamiya" }
            val file = File(context.cacheDir, "tawfeer_jamiya_${safeName}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()
            shareFile(context, file, "application/pdf", "مشاركة كشف الجمعية")
        }
    }

    // ──────────────────────────────────────────────────────────────
    // أدوات الرسم
    // ──────────────────────────────────────────────────────────────

    private fun groupByMonth(transactions: List<FinancialTransaction>): LinkedHashMap<String, List<FinancialTransaction>> {
        val formatter = SimpleDateFormat("yyyy/MM", Locale.US)
        val grouped = transactions
            .sortedByDescending { it.occurredAtMillis }
            .groupBy { formatter.format(Date(it.occurredAtMillis)) }
        val result = LinkedHashMap<String, List<FinancialTransaction>>()
        grouped.keys.sortedDescending().forEach { month ->
            result[month] = grouped.getValue(month)
        }
        return result
    }

    private fun buildSummaryLine(
        summary: com.example.domain.ledger.ReportTotalsMinor,
        currency: String,
        count: Int
    ): String = "الدخل: ${MoneyMath.formatMinorUnits(summary.incomeMinor, currency)}   |   " +
        "صافي المصروفات: ${MoneyMath.formatMinorUnits(summary.netExpenseMinor, currency)}   |   " +
        "التدفق: ${MoneyMath.formatMinorUnits(summary.netCashFlowMinor, currency)}   |   العمليات: $count"

    private fun textPaint(size: Float, color: Int, bold: Boolean = false): TextPaint =
        TextPaint().apply {
            this.color = color
            textSize = size
            isAntiAlias = true
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }

    private fun drawArabic(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        paint: TextPaint,
        width: Int = (PAGE_WIDTH - MARGIN * 2).toInt(),
        alignEnd: Boolean = true
    ): Float {
        if (text.isBlank()) return y
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setAlignment(if (alignEnd) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return layout.height.toFloat()
    }

    private fun drawDocumentHeader(canvas: Canvas, title: String, subtitle: String): Float {
        val headerPaint = Paint().apply {
            color = NAVY_DARK
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 104f, headerPaint)
        canvas.drawRect(0f, 104f, PAGE_WIDTH.toFloat(), 108f, Paint().apply { color = GOLD })

        // الشعار النصي
        drawArabic(
            canvas,
            "TAWFEER | توفير",
            MARGIN,
            18f,
            textPaint(20f, 0xFFCFE189.toInt(), bold = true),
            width = 220,
            alignEnd = false
        )
        drawArabic(
            canvas,
            title,
            MARGIN,
            48f,
            textPaint(15f, Color.WHITE, bold = true),
            width = (PAGE_WIDTH - MARGIN * 2).toInt()
        )
        if (subtitle.isNotBlank()) {
            drawArabic(
                canvas,
                subtitle,
                MARGIN,
                78f,
                textPaint(9.5f, 0xFFD6E4F2.toInt()),
                width = (PAGE_WIDTH - MARGIN * 2).toInt()
            )
        }
        return 132f
    }

    private fun drawSectionTitle(canvas: Canvas, title: String, y: Float): Float {
        val height = drawArabic(
            canvas,
            title,
            MARGIN,
            y,
            textPaint(12f, NAVY, bold = true),
            width = (PAGE_WIDTH - MARGIN * 2).toInt()
        )
        return y + height + 8f
    }

    private fun drawSmallLabel(canvas: Canvas, text: String, y: Float): Float {
        val height = drawArabic(
            canvas,
            text,
            MARGIN,
            y,
            textPaint(9.5f, MUTED, bold = true),
            width = (PAGE_WIDTH - MARGIN * 2).toInt()
        )
        return y + height + 4f
    }

    private fun drawTransactionRow(canvas: Canvas, tx: FinancialTransaction, y: Float): Float {
        val type = safeEnum(tx.type, TransactionType.EXPENSE).labelAr
        val status = safeEnum(tx.status, TransactionStatus.POSTED)
        val sign = when (safeEnum(tx.type, TransactionType.EXPENSE)) {
            TransactionType.INCOME, TransactionType.REFUND, TransactionType.DEBT_PAYABLE -> "+"
            TransactionType.TRANSFER -> "⇄"
            else -> "-"
        }
        val amount = "$sign ${MoneyMath.formatMinorUnits(tx.effectiveAmountMinor(), tx.currency)}"
        val right = "${CurrencyUtils.formatDateShort(tx.occurredAtMillis)}  •  $type" +
            (if (status != TransactionStatus.POSTED) " (${status.labelAr})" else "")
        val left = "${tx.merchant.ifBlank { tx.category }}  |  $amount"
        return drawTableLine(canvas, right, left, y)
    }

    private fun drawTableLine(canvas: Canvas, rightText: String, leftText: String, y: Float): Float {
        val paint = textPaint(9.5f, TEXT)
        val full = (PAGE_WIDTH - MARGIN * 2).toInt()
        val rightHeight = drawArabic(canvas, rightText, MARGIN, y, paint, width = full)
        val leftHeight = drawArabic(canvas, leftText, MARGIN, y, paint, width = full, alignEnd = false)
        val height = maxOf(rightHeight, leftHeight)
        val linePaint = Paint().apply {
            color = 0xFFE3E9F1.toInt()
            strokeWidth = 0.5f
        }
        canvas.drawLine(MARGIN, y + height + 3f, PAGE_WIDTH - MARGIN, y + height + 3f, linePaint)
        return y + height + 9f
    }

    private fun drawMonthBanner(
        canvas: Canvas,
        monthLabel: String,
        summary: com.example.domain.ledger.ReportTotalsMinor,
        currency: String,
        count: Int,
        y: Float
    ): Float {
        val bannerPaint = Paint().apply {
            color = LIGHT_ROW
            style = Paint.Style.FILL
        }
        canvas.drawRect(MARGIN, y - 2f, PAGE_WIDTH - MARGIN, y + 34f, bannerPaint)
        canvas.drawRect(MARGIN, y - 2f, MARGIN + 3f, y + 34f, Paint().apply { color = GOLD })
        drawArabic(
            canvas,
            "شهر $monthLabel  •  $count عملية",
            MARGIN + 8f,
            y + 5f,
            textPaint(11f, NAVY, bold = true),
            width = (PAGE_WIDTH - MARGIN * 2 - 16).toInt()
        )
        drawArabic(
            canvas,
            "الدخل: ${MoneyMath.formatMinorUnits(summary.incomeMinor, currency)}   |   " +
                "المصروف: ${MoneyMath.formatMinorUnits(summary.netExpenseMinor, currency)}   |   " +
                "الصافي: ${MoneyMath.formatMinorUnits(summary.netCashFlowMinor, currency)}",
            MARGIN + 8f,
            y + 21f,
            textPaint(8.8f, MUTED),
            width = (PAGE_WIDTH - MARGIN * 2 - 16).toInt()
        )
        return y + 48f
    }

    private fun drawSummaryBox(canvas: Canvas, rows: List<Pair<String, String>>, y: Float): Float {
        val boxHeight = 26f * rows.size + 12f
        canvas.drawRect(
            MARGIN,
            y,
            PAGE_WIDTH - MARGIN,
            y + boxHeight,
            Paint().apply { color = LIGHT_ROW }
        )
        canvas.drawRect(MARGIN, y, MARGIN + 4f, y + boxHeight, Paint().apply { color = GOLD })
        var cursor = y + 8f
        val innerWidth = (PAGE_WIDTH - MARGIN * 2 - 20).toInt()
        rows.forEach { (label, value) ->
            val height = drawArabic(
                canvas,
                label,
                MARGIN + 10f,
                cursor,
                textPaint(10.5f, MUTED, bold = true),
                width = innerWidth
            )
            drawArabic(
                canvas,
                value,
                MARGIN + 10f,
                cursor,
                textPaint(11f, NAVY, bold = true),
                width = innerWidth,
                alignEnd = false
            )
            cursor += maxOf(height, 18f) + 8f
        }
        return y + boxHeight + 16f
    }

    private fun drawDebtRow(canvas: Canvas, debt: DebtRecord, direction: String, y: Float): Float {
        val boxHeight = 64f
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxHeight, Paint().apply { color = LIGHT_ROW })
        drawArabic(
            canvas,
            "$direction — ${CurrencyUtils.formatAmount(debt.amount, debt.currency)}",
            MARGIN + 8f,
            y + 7f,
            textPaint(10.5f, NAVY, bold = true),
            width = (PAGE_WIDTH - MARGIN * 2 - 16).toInt()
        )
        drawArabic(
            canvas,
            "المسدد: ${CurrencyUtils.formatAmount(debt.paidAmount, debt.currency)}   |   " +
                "المتبقي: ${CurrencyUtils.formatAmount((debt.amount - debt.paidAmount).coerceAtLeast(0.0), debt.currency)}   |   " +
                "الحالة: ${if (debt.status == "SETTLED") "تم السداد" else "نشط"}",
            MARGIN + 8f,
            y + 27f,
            textPaint(9f, MUTED),
            width = (PAGE_WIDTH - MARGIN * 2 - 16).toInt()
        )
        drawArabic(
            canvas,
            "تاريخ التسجيل: ${CurrencyUtils.formatDateShort(debt.createdAt?.toDate()?.time ?: 0L)}" +
                (if (debt.note.isNotBlank()) "   |   ملاحظة: ${debt.note}" else ""),
            MARGIN + 8f,
            y + 45f,
            textPaint(8.6f, MUTED),
            width = (PAGE_WIDTH - MARGIN * 2 - 16).toInt()
        )
        return y + boxHeight + 8f
    }

    private fun drawPageFooter(canvas: Canvas, pageNumber: Int) {
        val footerPaint = Paint().apply {
            color = 0xFFE3E9F1.toInt()
            strokeWidth = 0.7f
        }
        canvas.drawLine(MARGIN, PAGE_HEIGHT - 44f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 44f, footerPaint)
        drawArabic(
            canvas,
            "توفير — تقرير مالي موثّق | صفحة $pageNumber",
            MARGIN,
            PAGE_HEIGHT - 34f,
            textPaint(8f, MUTED),
            width = (PAGE_WIDTH - MARGIN * 2).toInt()
        )
        drawArabic(
            canvas,
            "تم إنشاؤه في ${CurrencyUtils.formatDateTime(System.currentTimeMillis())}",
            MARGIN,
            PAGE_HEIGHT - 34f,
            textPaint(8f, MUTED),
            width = (PAGE_WIDTH - MARGIN * 2).toInt(),
            alignEnd = false
        )
    }

    // ──────────────────────────────────────────────────────────────
    // مشاركة الملف
    // ──────────────────────────────────────────────────────────────

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
