package com.example.utils

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionType
import com.example.data.model.safeEnum
import java.io.File
import java.io.FileOutputStream

object ExportUtils {

    fun exportCsvAndShare(context: Context, transactions: List<FinancialTransaction>): Result<Unit> {
        return runCatching {
            val file = File(context.cacheDir, "tawfeer_report_${System.currentTimeMillis()}.csv")
            val sb = StringBuilder()
            // UTF-8 BOM for clean Arabic Excel opening
            sb.append('\uFEFF')
            sb.append("Date,Type,Status,Amount,Currency,Category,Provider,Merchant,Source,Note\n")
            transactions.forEach { tx ->
                val date = CurrencyUtils.formatDateShort(tx.occurredAtMillis)
                val safeNote = tx.note.replace(",", " ").replace("\n", " ")
                val safeMerchant = tx.merchant.replace(",", " ")
                sb.append("$date,${tx.type},${tx.status},${tx.effectiveAmountDouble()},${tx.currency},${tx.category},${tx.providerName},$safeMerchant,${tx.source},$safeNote\n")
            }
            file.writeText(sb.toString(), Charsets.UTF_8)
            shareFile(context, file, "text/csv", "مشاركة تقرير توفير (CSV)")
        }
    }

    fun exportPdfAndShare(
        context: Context,
        transactions: List<FinancialTransaction>,
        totalIncomeFormatted: String,
        totalExpenseFormatted: String
    ): Result<Unit> {
        return runCatching {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            val headerPaint = Paint().apply {
                color = Color.parseColor("#1E2614")
                style = Paint.Style.FILL
            }
            canvas.drawRect(0f, 0f, 595f, 110f, headerPaint)

            val titlePaint = Paint().apply {
                color = Color.parseColor("#CFE189")
                textSize = 24f
                isFakeBoldText = true
                isAntiAlias = true
            }
            canvas.drawText("TAWFEER | توفير - التقرير المالي", 36f, 52f, titlePaint)

            val subPaint = Paint().apply {
                color = Color.parseColor("#E7F5DC")
                textSize = 13f
                isAntiAlias = true
            }
            canvas.drawText("إجمالي الدخل: $totalIncomeFormatted   |   إجمالي المصروفات: $totalExpenseFormatted", 36f, 84f, subPaint)

            val bodyPaint = Paint().apply {
                color = Color.parseColor("#1E2614")
                textSize = 12f
                isAntiAlias = true
            }
            val mutedPaint = Paint().apply {
                color = Color.parseColor("#4A5738")
                textSize = 11f
                isAntiAlias = true
            }

            var y = 148f
            canvas.drawText("أحدث العمليات المسجلة (${transactions.size}):", 36f, y, bodyPaint)
            y += 24f

            transactions.take(26).forEach { tx ->
                val typeLabel = safeEnum(tx.type, TransactionType.EXPENSE).labelAr
                val dateStr = CurrencyUtils.formatDateShort(tx.occurredAtMillis)
                val amtStr = CurrencyUtils.formatAmount(tx.amount, tx.currency)
                val line = "$dateStr | $typeLabel | $amtStr | ${tx.category} | ${tx.merchant.ifBlank { tx.providerName }}"
                canvas.drawText(line.take(78), 36f, y, mutedPaint)
                y += 22f
            }

            doc.finishPage(page)

            val file = File(context.cacheDir, "tawfeer_summary_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            doc.close()

            shareFile(context, file, "application/pdf", "مشاركة تقرير توفير (PDF)")
        }
    }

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
