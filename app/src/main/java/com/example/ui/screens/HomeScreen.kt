package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Budget
import com.example.data.model.ExchangeRatesState
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.NotificationReviewStatus
import com.example.data.model.StoredNotification
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionStatus
import com.example.data.model.TransactionType
import com.example.data.model.safeEnum
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.money.MoneyMath
import com.example.ui.components.AnimatedBalanceText
import com.example.ui.components.TawfeerCard
import com.example.ui.components.TawfeerEmptyState
import com.example.ui.components.TawfeerLogoHeader
import com.example.ui.components.TawfeerSkeletonCard
import com.example.ui.theme.LocalTawfeerColors
import com.example.ui.viewmodel.UiState
import com.example.utils.CurrencyUtils
import com.example.utils.PermissionUtils

@Composable
fun HomeScreen(
    displayCurrency: String,
    rates: ExchangeRatesState,
    accountsState: UiState<List<FinancialAccount>>,
    transactionsState: UiState<List<FinancialTransaction>>,
    budgetsState: UiState<List<Budget>>,
    notificationInbox: List<StoredNotification>,
    notificationCaptureEnabled: Boolean,
    walletSourcesCount: Int,
    onChangeDisplayCurrency: (String) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAiCopilot: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenBudgetsGoals: () -> Unit,
    onOpenDebtsJamiya: () -> Unit,
    onOpenGoldZakat: () -> Unit,
    onOpenParserEngine: () -> Unit,
    onOpenReceiptArchive: () -> Unit,
    onOpenQuickAdd: () -> Unit,
    onOpenTransactions: () -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalTawfeerColors.current
    val listenerEnabled = remember { PermissionUtils.isNotificationListenerEnabled(context) }
    val pendingCount = notificationInbox.count {
        it.statusEnum() == NotificationReviewStatus.PENDING
    }

    val accounts = (accountsState as? UiState.Success)?.data.orEmpty()
    val transactions = (transactionsState as? UiState.Success)?.data.orEmpty()
    val budgets = (budgetsState as? UiState.Success)?.data.orEmpty()

    val totalBalance = remember(accounts, displayCurrency, rates) {
        val totalMinor = accounts.sumOf {
            MoneyMath.convertMinorUnits(it.effectiveBalanceMinor(), it.currency, displayCurrency, rates)
        }
        MoneyMath.minorUnitsToDouble(totalMinor, displayCurrency)
    }
    val reportSummary = remember(transactions, displayCurrency, rates) {
        LedgerCalculator.summarizeForReports(transactions, displayCurrency, rates)
    }
    val totalIncome = remember(reportSummary, displayCurrency) {
        MoneyMath.minorUnitsToDouble(reportSummary.incomeMinor, displayCurrency)
    }
    val totalExpense = remember(reportSummary, displayCurrency) {
        MoneyMath.minorUnitsToDouble(reportSummary.netExpenseMinor, displayCurrency)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header + Ask TAWFEER pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TawfeerLogoHeader(
                    subtitle = "منطقة الصرف: ${rates.yerRegion.labelAr}"
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        IconButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier.testTag("home_notifications_bell")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsNone,
                                contentDescription = "مركز الإشعارات",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (pendingCount > 0) {
                            Surface(
                                shape = CircleShape,
                                color = semantic.expense
                            ) {
                                Text(
                                    text = if (pendingCount > 9) "9+" else pendingCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = onOpenAiCopilot,
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.testTag("home_ask_tawfeer_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "اسأل توفير",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "اسأل توفير",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    }
                }
            }
        }

        // Hero Net Worth Card
        item {
            Surface(
                shape = RoundedCornerShape(26.dp),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    semantic.heroGradientStart,
                                    semantic.heroGradientMid,
                                    semantic.heroGradientEnd
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "إجمالي الرصيد المتاح",
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.heroMuted.copy(alpha = 0.9f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("YER", "SAR", "USD").forEach { code ->
                                    val selected = displayCurrency == code
                                    Surface(
                                        onClick = { onChangeDisplayCurrency(code) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) semantic.gold else Color.White.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = code,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) semantic.heroGradientStart else Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedBalanceText(
                            targetAmount = totalBalance,
                            currency = displayCurrency,
                            color = semantic.heroContent
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = null,
                                        tint = semantic.income,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "الدخل",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semantic.heroMuted.copy(alpha = 0.85f)
                                        )
                                        Text(
                                            text = CurrencyUtils.formatAmount(totalIncome, displayCurrency),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = semantic.heroContent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Surface(
                                color = Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = null,
                                        tint = semantic.expense,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "المصروفات",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semantic.heroMuted.copy(alpha = 0.85f)
                                        )
                                        Text(
                                            text = CurrencyUtils.formatAmount(totalExpense, displayCurrency),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = semantic.heroContent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // مركز الإشعارات — استعراض سريع (بدون مفتاح تشغيل/إيقاف هنا)
        item {
            Surface(
                onClick = onOpenNotifications,
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semantic.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_notifications_card")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                if (pendingCount > 0) semantic.warning.copy(alpha = 0.15f)
                                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (pendingCount > 0) semantic.warning else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                pendingCount > 0 -> "لديك $pendingCount إشعار مالي بانتظار المراجعة"
                                !notificationCaptureEnabled -> "الرصد التلقائي متوقف"
                                walletSourcesCount == 0 -> "حدّد محافظك ليبدأ الرصد التلقائي"
                                !listenerEnabled -> "إذن الإشعارات غير مفعّل"
                                else -> "مركز الإشعارات"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when {
                                pendingCount > 0 -> "وافق أو ارفض، وسيبقى السجل محفوظاً بالتاريخ والوقت"
                                walletSourcesCount == 0 -> "لن يُقرأ أي إشعار عشوائي — فقط المصادر التي تختارها"
                                else -> "كل الإشعارات السابقة محفوظة ويمكن تعديل قرارها في أي وقت"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Quick Financial Modules Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "الأقسام المالية الشاملة",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleShortcutPill("المحافظ والعملات", Icons.Rounded.AccountBalanceWallet, onOpenAccounts, "pill_accounts")
                    ModuleShortcutPill("الميزانيات والأهداف", Icons.Rounded.Savings, onOpenBudgetsGoals, "pill_budgets")
                    ModuleShortcutPill("الديون والجمعية", Icons.Rounded.Groups, onOpenDebtsJamiya, "pill_debts")
                    ModuleShortcutPill("الذهب والزكاة", Icons.Rounded.Diamond, onOpenGoldZakat, "pill_gold")
                    ModuleShortcutPill("محرك البنوك", Icons.Rounded.Tune, onOpenParserEngine, "pill_parser")
                    ModuleShortcutPill("أرشيف الفواتير", Icons.AutoMirrored.Rounded.ReceiptLong, onOpenReceiptArchive, "pill_receipts")
                }
            }
        }

        // Budgets Highlight
        if (budgets.isNotEmpty()) {
            item {
                TawfeerCard(onClick = onOpenBudgetsGoals) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("حالة الميزانيات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("عرض الكل", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        budgets.take(2).forEach { budget ->
                            val budgetSummary = LedgerCalculator.summarizeForReports(transactions, budget.currency, rates)
                            val spentMinor = budgetSummary.categoryNetExpensesMinor[budget.category] ?: 0L
                            val spent = MoneyMath.minorUnitsToDouble(spentMinor, budget.currency)
                            val ratio = (spent / budget.limitAmount.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(budget.category, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${CurrencyUtils.formatAmount(spent, budget.currency)} / ${CurrencyUtils.formatAmount(budget.limitAmount, budget.currency)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (ratio >= 0.8f) semantic.expense else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    color = if (ratio >= 1f) semantic.expense else if (ratio >= 0.8f) semantic.warning else MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "أحدث العمليات",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onOpenTransactions) {
                    Text("سجل العمليات")
                }
            }
        }

        when (transactionsState) {
            is UiState.Loading -> {
                items(3) { TawfeerSkeletonCard() }
            }
            is UiState.Error -> {
                item {
                    TawfeerEmptyState(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        title = "تعذر تحميل العمليات",
                        subtitle = transactionsState.message
                    )
                }
            }
            is UiState.Success -> {
                val recent = transactionsState.data.take(6)
                if (recent.isEmpty()) {
                    item {
                        TawfeerEmptyState(
                            icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                            title = "لا توجد عمليات مسجلة بعد",
                            subtitle = "اضغط على زر (+) بالأسفل لتسجيل أول مصروف يدوياً أو بالصوت أو بتصوير فاتورة.",
                            actionLabel = "إضافة أول عملية",
                            onAction = onOpenQuickAdd
                        )
                    }
                } else {
                    items(recent, key = { it.id }) { tx ->
                        AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically()) {
                            TransactionRowCard(tx = tx)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModuleShortcutPill(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    tag: String
) {
    val semantic = LocalTawfeerColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .width(104.dp)
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TransactionRowCard(
    tx: FinancialTransaction,
    onClick: (() -> Unit)? = null
) {
    val semantic = LocalTawfeerColors.current
    val type = safeEnum(tx.type, TransactionType.EXPENSE)
    val status = safeEnum(tx.status, TransactionStatus.POSTED)
    val source = safeEnum(tx.source, TransactionSource.MANUAL)
    val isVoided = status == TransactionStatus.VOIDED

    val (tint, sign, icon) = when (type) {
        TransactionType.INCOME -> Triple(semantic.income, "+", Icons.Rounded.ArrowDownward)
        TransactionType.REFUND -> Triple(semantic.income, "+", Icons.Rounded.Replay)
        TransactionType.DEBT_PAYABLE -> Triple(semantic.income, "+", Icons.Rounded.Payments)
        TransactionType.EXPENSE -> Triple(semantic.expense, "-", Icons.Rounded.ArrowUpward)
        TransactionType.PURCHASE -> Triple(semantic.expense, "-", Icons.Rounded.ShoppingBag)
        TransactionType.DEBT_RECEIVABLE,
        TransactionType.DEBT_PAYMENT -> Triple(semantic.expense, "-", Icons.Rounded.Payments)
        TransactionType.TRANSFER -> Triple(semantic.transfer, "⇄", Icons.Rounded.SwapHoriz)
        TransactionType.ADJUSTMENT -> {
            val adjSign = if (tx.adjustmentSignedMinor >= 0L) "+" else "-"
            Triple(semantic.warning, adjSign, Icons.Rounded.Tune)
        }
    }

    val effectiveTint = if (isVoided) MaterialTheme.colorScheme.onSurfaceVariant else tint

    TawfeerCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (isVoided) 0.58f else 1f)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = effectiveTint.copy(alpha = 0.14f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = type.labelAr,
                            tint = effectiveTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tx.merchant.ifBlank { tx.category },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (status != TransactionStatus.POSTED) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = (if (isVoided) semantic.expense else semantic.warning).copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = status.labelAr,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isVoided) semantic.expense else semantic.warning,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${type.labelAr} • ${tx.category} • ${tx.providerName.ifBlank { source.labelAr }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = CurrencyUtils.formatDateTime(tx.occurredAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                    if (!tx.attachmentRef.isNullOrBlank()) {
                        Text(
                            text = "📎 صورة الفاتورة محفوظة",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Text(
                text = "$sign ${MoneyMath.formatMinorUnits(tx.effectiveAmountMinor(), tx.currency)}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = effectiveTint,
                textDecoration = if (isVoided) TextDecoration.LineThrough else TextDecoration.None
            )
        }
    }
}
