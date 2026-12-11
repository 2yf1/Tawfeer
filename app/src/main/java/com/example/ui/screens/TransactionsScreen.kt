package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AuditAction
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionAuditLog
import com.example.data.model.TransactionStatus
import com.example.data.model.TransactionType
import com.example.data.model.safeEnum
import com.example.domain.money.MoneyMath
import com.example.ui.components.TawfeerEmptyState
import com.example.ui.components.TawfeerSkeletonCard
import com.example.ui.viewmodel.UiState
import coil.compose.AsyncImage
import java.io.File

@Composable
fun TransactionsScreen(
    transactionsState: UiState<List<FinancialTransaction>>,
    auditLogsState: UiState<List<TransactionAuditLog>>,
    onEditTransaction: (FinancialTransaction) -> Unit,
    onVoidTransaction: (FinancialTransaction, String) -> Unit,
    onRefundTransaction: (FinancialTransaction, Long, String) -> Unit,
    onOpenQuickAdd: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var selectedStatusFilter by remember { mutableStateOf<TransactionStatus?>(null) }
    var txToInspect by remember { mutableStateOf<FinancialTransaction?>(null) }
    var txToRefund by remember { mutableStateOf<FinancialTransaction?>(null) }
    var txToVoid by remember { mutableStateOf<FinancialTransaction?>(null) }

    val auditLogs = (auditLogsState as? UiState.Success)?.data.orEmpty()

    if (txToInspect != null) {
        val tx = txToInspect!!
        val txType = safeEnum(tx.type, TransactionType.EXPENSE)
        val txStatus = safeEnum(tx.status, TransactionStatus.POSTED)
        val matchingLogs = remember(auditLogs, tx.id) {
            auditLogs.filter { it.transactionId == tx.id || it.transactionId == tx.parentTransactionId }
        }

        AlertDialog(
            onDismissRequest = { txToInspect = null },
            title = { Text(tx.merchant.ifBlank { tx.category }, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("النوع: ${txType.labelAr} • الحالة: ${txStatus.labelAr}")
                    Text("المبلغ: ${MoneyMath.formatMinorUnits(tx.effectiveAmountMinor(), tx.currency)}")
                    if (tx.baseAmountMinorAtTime > 0L && !tx.baseCurrencyAtTime.equals(tx.currency, ignoreCase = true)) {
                        Text(
                            "المعادل المثبت وقت العملية: ${MoneyMath.formatMinorUnits(tx.baseAmountMinorAtTime, tx.baseCurrencyAtTime)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text("التصنيف: ${tx.category}")
                    Text("الحساب: ${tx.providerName}")
                    if (tx.note.isNotBlank()) Text("ملاحظة: ${tx.note}")
                    val receiptRefs = com.example.utils.ReceiptStorage.refs(tx.attachmentRef)
                    if (receiptRefs.isNotEmpty()) {
                        Text("صور الفواتير المحفوظة (${receiptRefs.size}):", fontWeight = FontWeight.Bold)
                        receiptRefs.forEachIndexed { index, path ->
                            AsyncImage(
                                model = File(path),
                                contentDescription = "صورة الفاتورة ${index + 1}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                    }

                    if (matchingLogs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("سجل التعديلات (${matchingLogs.size})", fontWeight = FontWeight.Bold)
                        }
                        matchingLogs.forEach { log ->
                            val actionLabel = safeEnum(log.action, AuditAction.CREATE).labelAr
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(actionLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    if (log.summaryBefore.isNotBlank()) {
                                        Text("قبل: ${log.summaryBefore}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (log.summaryAfter.isNotBlank()) {
                                        Text("بعد: ${log.summaryAfter}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (log.reason.isNotBlank()) {
                                        Text("السبب: ${log.reason}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    if (txStatus != TransactionStatus.VOIDED) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    txToInspect = null
                                    onEditTransaction(tx)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تعديل")
                            }
                            if ((txType == TransactionType.EXPENSE || txType == TransactionType.PURCHASE) &&
                                txStatus != TransactionStatus.REFUNDED
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        txToInspect = null
                                        txToRefund = tx
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("استرداد")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (txStatus != TransactionStatus.VOIDED) {
                    Button(
                        onClick = {
                            txToInspect = null
                            txToVoid = tx
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("إلغاء بقيد عكسي")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { txToInspect = null }) {
                    Text("إغلاق")
                }
            }
        )
    }

    if (txToVoid != null) {
        val tx = txToVoid!!
        var voidReason by remember(tx.id) { mutableStateOf("إلغاء يدوي من السجل") }
        AlertDialog(
            onDismissRequest = { txToVoid = null },
            title = { Text("تأكيد الإلغاء بقيد عكسي", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("سيتم الإبقاء على العملية في السجل بحالة «ملغاة» وإنشاء قيد محاسبي عكسي يعيد الرصيد تلقائياً.")
                    OutlinedTextField(
                        value = voidReason,
                        onValueChange = { voidReason = it },
                        label = { Text("سبب الإلغاء") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onVoidTransaction(tx, voidReason.trim().ifBlank { "إلغاء يدوي" })
                        txToVoid = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("تأكيد الإلغاء")
                }
            },
            dismissButton = {
                TextButton(onClick = { txToVoid = null }) { Text("تراجع") }
            }
        )
    }

    if (txToRefund != null) {
        val tx = txToRefund!!
        var refundAmountText by remember(tx.id) {
            mutableStateOf(
                MoneyMath.minorUnitsToBigDecimal(tx.effectiveAmountMinor(), tx.currency)
                    .stripTrailingZeros()
                    .toPlainString()
            )
        }
        var refundReason by remember(tx.id) { mutableStateOf("استرداد مشتريات") }
        AlertDialog(
            onDismissRequest = { txToRefund = null },
            title = { Text("تسجيل استرداد مالي", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الحد الأقصى: ${MoneyMath.formatMinorUnits(tx.effectiveAmountMinor(), tx.currency)}")
                    OutlinedTextField(
                        value = refundAmountText,
                        onValueChange = { refundAmountText = it },
                        label = { Text("مبلغ الاسترداد (${tx.currency})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = refundReason,
                        onValueChange = { refundReason = it },
                        label = { Text("السبب") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                val refundMinor = MoneyMath.parseToMinorUnits(refundAmountText, tx.currency) ?: 0L
                Button(
                    onClick = {
                        onRefundTransaction(tx, refundMinor, refundReason.trim())
                        txToRefund = null
                    },
                    enabled = refundMinor in 1L..tx.effectiveAmountMinor()
                ) {
                    Text("تسجيل الاسترداد")
                }
            },
            dismissButton = {
                TextButton(onClick = { txToRefund = null }) { Text("إلغاء") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = "سجل العمليات",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 12.dp, bottom = 10.dp)
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            placeholder = { Text("ابحث عن تاجر، تصنيف، أو محفظة...") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("transactions_search_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedTypeFilter == null,
                onClick = { selectedTypeFilter = null },
                label = { Text("كل الأنواع") }
            )
            TransactionType.entries.forEach { t ->
                FilterChip(
                    selected = selectedTypeFilter == t,
                    onClick = { selectedTypeFilter = if (selectedTypeFilter == t) null else t },
                    label = { Text(t.labelAr) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedStatusFilter == null,
                onClick = { selectedStatusFilter = null },
                label = { Text("كل الحالات") }
            )
            TransactionStatus.entries.forEach { s ->
                FilterChip(
                    selected = selectedStatusFilter == s,
                    onClick = { selectedStatusFilter = if (selectedStatusFilter == s) null else s },
                    label = { Text(s.labelAr) }
                )
            }
        }

        when (transactionsState) {
            is UiState.Loading -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(5) { TawfeerSkeletonCard() }
                }
            }
            is UiState.Error -> {
                TawfeerEmptyState(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    title = "تعذر تحميل السجل",
                    subtitle = transactionsState.message
                )
            }
            is UiState.Success -> {
                val filtered = remember(transactionsState.data, searchQuery, selectedTypeFilter, selectedStatusFilter) {
                    transactionsState.data.filter { tx ->
                        val typeOk = selectedTypeFilter == null ||
                            safeEnum(tx.type, TransactionType.EXPENSE) == selectedTypeFilter
                        val statusOk = selectedStatusFilter == null ||
                            safeEnum(tx.status, TransactionStatus.POSTED) == selectedStatusFilter
                        val q = searchQuery.trim()
                        val queryOk = q.isBlank() ||
                            tx.category.contains(q, ignoreCase = true) ||
                            tx.merchant.contains(q, ignoreCase = true) ||
                            tx.providerName.contains(q, ignoreCase = true) ||
                            tx.note.contains(q, ignoreCase = true)
                        typeOk && statusOk && queryOk
                    }
                }

                if (filtered.isEmpty()) {
                    TawfeerEmptyState(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        title = "لا توجد عمليات مطابقة",
                        subtitle = "جرّب تغيير كلمات البحث أو أضف عملية مالية جديدة.",
                        actionLabel = "إضافة عملية",
                        onAction = onOpenQuickAdd
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { tx ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TransactionRowCard(
                                    tx = tx,
                                    onClick = { txToInspect = tx }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
