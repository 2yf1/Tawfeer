package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

private val chartPalette = listOf(
    Color(0xFF728156),
    Color(0xFF98A77C),
    Color(0xFFCFE189),
    Color(0xFF2E7D32),
    Color(0xFFB8860B),
    Color(0xFF1565C0)
)

@Composable
fun ReportsScreen(
    displayCurrency: String,
    rates: ExchangeRatesState,
    transactionsState: UiState<List<FinancialTransaction>>,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalTawfeerColors.current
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

    val categorySlices = remember(summary, displayCurrency) {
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

            // 1-Click PDF & CSV Export
            item {
                TawfeerCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "تصدير ومشاركة التقارير",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = {
                                    ExportUtils.exportPdfAndShare(
                                        context = context,
                                        transactions = activeTransactions,
                                        totalIncomeFormatted = MoneyMath.formatMinorUnits(summary.incomeMinor, displayCurrency),
                                        totalExpenseFormatted = MoneyMath.formatMinorUnits(summary.netExpenseMinor, displayCurrency)
                                    ).onFailure { onShowMessage("تعذر تصدير PDF: ${it.localizedMessage}") }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_pdf_button")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تصدير PDF")
                            }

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
                                Text("ملف Excel/CSV")
                            }
                        }
                    }
                }
            }
        }
    }
}
