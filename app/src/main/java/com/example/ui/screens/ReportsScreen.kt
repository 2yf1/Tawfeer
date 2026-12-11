package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ExchangeRatesState
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionStatus
import com.example.data.model.safeEnum
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.money.MoneyMath
import com.example.ui.components.DonutCategoryChart
import com.example.ui.components.DonutSlice
import com.example.ui.components.IncomeExpenseBarChart
import com.example.ui.components.TawfeerCard
import com.example.ui.components.TawfeerEmptyState
import com.example.ui.theme.LocalTawfeerColors
import com.example.ui.viewmodel.UiState
import com.example.utils.CurrencyUtils
import com.example.utils.ExportUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReportsScreen(
    displayCurrency: String,
    rates: ExchangeRatesState,
    transactionsState: UiState<List<FinancialTransaction>>,
    onShowMessage: (String) -> Unit,
    onOpenReceiptArchive: () -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalTawfeerColors.current
    val chartPalette = listOf(
        MaterialTheme.colorScheme.primary,
        semantic.gold,
        semantic.transfer,
        semantic.income,
        semantic.warning,
        MaterialTheme.colorScheme.secondary
    )
    val transactions = (transactionsState as? UiState.Success)?.data.orEmpty()
    val activeTransactions = remember(transactions) {
        transactions.filter { safeEnum(it.status, TransactionStatus.POSTED) != TransactionStatus.VOIDED }
    }

    val summary = remember(transactions, displayCurrency, rates) {
        LedgerCalculator.summarizeForReports(transactions, displayCurrency, rates)
    }

    val totalIncome = remember(summary, displayCurrency) {
        MoneyMath.minorUnitsToDouble(summary.incomeMinor, displayCurrency)
    }
    val totalExpense = remember(summary, displayCurrency) {
        MoneyMath.minorUnitsToDouble(summary.netExpenseMinor, displayCurrency)
    }

    val monthFormatter = remember { SimpleDateFormat("yyyy/MM", Locale.US) }
    val availableMonths = remember(transactions) {
        transactions
            .groupBy { monthFormatter.format(Date(it.occurredAtMillis)) }
            .keys
            .sortedDescending()
    }
    var selectedMonth by remember(availableMonths) {
        mutableStateOf(availableMonths.firstOrNull().orEmpty())
    }
    val activeMonth = selectedMonth.takeIf { availableMonths.contains(it) }
        ?: availableMonths.firstOrNull().orEmpty()
    val monthTransactions = remember(transactions, activeMonth) {
        if (activeMonth.isBlank()) emptyList()
        else transactions.filter { monthFormatter.format(Date(it.occurredAtMillis)) == activeMonth }
    }
    val monthSummary = remember(monthTransactions, displayCurrency, rates) {
        LedgerCalculator.summarizeForReports(monthTransactions, displayCurrency, rates)
    }

    val categorySlices = remember(summary, displayCurrency, chartPalette) {
        summary.categoryNetExpensesMinor.entries
            .sortedByDescending { it.value }
            .take(6)
            .mapIndexed { idx, entry ->
                DonutSlice(
                    label = entry.key,
                    value = MoneyMath.minorUnitsToDouble(entry.value, displayCurrency),
                    color = chartPalette[idx % chartPalette.size]
                )
            }
    }

    val weekAgoMillis = remember { System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000 }
    val weeklySummary = remember(transactions, displayCurrency, rates, weekAgoMillis) {
        LedgerCalculator.summarizeForReports(
            transactions = transactions.filter { it.occurredAtMillis >= weekAgoMillis },
            displayCurrency = displayCurrency,
            currentRates = rates
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "التقارير والتحليلات",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )
        }

        if (activeTransactions.isEmpty()) {
            item {
                TawfeerEmptyState(
                    icon = Icons.Rounded.PieChart,
                    title = "لا توجد بيانات كافية للرسوم البيانية",
                    subtitle = "سجّل بعض المصاريف أو الدخل لتظهر لك الرسوم البيانية وتقرير الجمعة الأسبوعي."
                )
            }
        } else {
            // Weekly Friday Summary Card
            item {
                TawfeerCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "ملخص الجمعة الأسبوعي",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "صافي إنفاقك خلال آخر 7 أيام: ${MoneyMath.formatMinorUnits(weeklySummary.netExpenseMinor, displayCurrency)}",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        val topCat = categorySlices.firstOrNull()?.label ?: "لا يوجد"
                        Text(
                            text = "أعلى فئة إنفاق: $topCat • صافي التدفق: ${MoneyMath.formatMinorUnits(summary.netCashFlowMinor, displayCurrency)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (summary.refundMinor > 0L || summary.transfersVolumeMinor > 0L) {
                            Text(
                                text = "مستردات مخصومة: ${MoneyMath.formatMinorUnits(summary.refundMinor, displayCurrency)} • تحويلات داخلية مستبعدة: ${MoneyMath.formatMinorUnits(summary.transfersVolumeMinor, displayCurrency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Donut Chart by Category
            item {
                TawfeerCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "توزيع صافي المصروفات حسب التصنيف",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth()
                        )
                        DonutCategoryChart(
                            slices = categorySlices,
                            centerLabel = "صافي الإنفاق\n${MoneyMath.formatMinorUnits(summary.netExpenseMinor, displayCurrency)}"
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            categorySlices.forEach { slice ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(slice.color)
                                        )
                                        Text(slice.label, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    Text(
                                        text = CurrencyUtils.formatAmount(slice.value, displayCurrency),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Income vs Expense Bar Chart
            item {
                TawfeerCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "مقارنة الدخل وصافي المصروفات",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IncomeExpenseBarChart(income = totalIncome, expense = totalExpense)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("الدخل", style = MaterialTheme.typography.labelMedium, color = semantic.income)
                                Text(
                                    MoneyMath.formatMinorUnits(summary.incomeMinor, displayCurrency),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("صافي المصروفات", style = MaterialTheme.typography.labelMedium, color = semantic.expense)
                                Text(
                                    MoneyMath.formatMinorUnits(summary.netExpenseMinor, displayCurrency),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // أرشيف صور الفواتير
            item {
                TawfeerCard(onClick = onOpenReceiptArchive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("أرشيف صور الفواتير", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "كل صورة فاتورة محفوظة كمرجع دائم مع تاريخها ومبلغها",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // تقرير شهري مفصل + تصدير
            item {
                TawfeerCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "كشف العمليات الشهري",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "كل عملية محفوظة بالتفصيل حسب الشهر، ويمكن تصدير شهر واحد أو كل الأشهر.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (availableMonths.isEmpty()) {
                            Text("لا توجد أشهر للتصدير بعد.")
                        } else {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                availableMonths.forEach { month ->
                                    FilterChip(
                                        selected = activeMonth == month,
                                        onClick = { selectedMonth = month },
                                        label = { Text(month) }
                                    )
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        "شهر $activeMonth • ${monthTransactions.size} عملية",
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "الدخل: ${MoneyMath.formatMinorUnits(monthSummary.incomeMinor, displayCurrency)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semantic.income
                                    )
                                    Text(
                                        "صافي المصروفات: ${MoneyMath.formatMinorUnits(monthSummary.netExpenseMinor, displayCurrency)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semantic.expense
                                    )
                                    Text(
                                        "الصافي: ${MoneyMath.formatMinorUnits(monthSummary.netCashFlowMinor, displayCurrency)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val topCategories = monthSummary.categoryNetExpensesMinor.entries
                                        .sortedByDescending { it.value }
                                        .take(4)
                                    topCategories.forEach { entry ->
                                        Text(
                                            "• ${entry.key}: ${MoneyMath.formatMinorUnits(entry.value, displayCurrency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        ExportUtils.exportMonthlyReportPdf(
                                            context = context,
                                            monthLabel = activeMonth,
                                            transactions = monthTransactions,
                                            displayCurrency = displayCurrency,
                                            rates = rates
                                        ).onFailure { onShowMessage("تعذر تصدير تقرير الشهر: ${it.localizedMessage}") }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("export_month_pdf_button")
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("PDF لهذا الشهر")
                                }
                                OutlinedButton(
                                    onClick = {
                                        ExportUtils.exportCsvAndShare(
                                            context = context,
                                            transactions = monthTransactions,
                                            fileNamePrefix = "tawfeer_month_${activeMonth.replace('/', '-')}"
                                        ).onFailure { onShowMessage("تعذر تصدير CSV الشهر: ${it.localizedMessage}") }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("CSV للشهر")
                                }
                            }
                            Button(
                                onClick = {
                                    ExportUtils.exportAllMonthsPdf(
                                        context = context,
                                        transactions = activeTransactions,
                                        displayCurrency = displayCurrency,
                                        rates = rates
                                    ).onFailure { onShowMessage("تعذر تصدير كل الأشهر: ${it.localizedMessage}") }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("export_all_months_pdf_button")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تصدير كل الأشهر في PDF واحد")
                            }
                        }
                    }
                }
            }

            // تصدير شامل إضافي
            item {
                TawfeerCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "تصدير سريع",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    ExportUtils.exportCsvAndShare(context, activeTransactions)
                                        .onFailure { onShowMessage("تعذر تصدير CSV: ${it.localizedMessage}") }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_csv_button")
                            ) {
                                Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("كل العمليات CSV")
                            }
                        }
                    }
                }
            }
        }
    }
}
