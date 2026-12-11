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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.Budget
import com.example.data.model.BudgetPeriod
import com.example.data.model.ExchangeRatesState
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.SavingsGoal
import com.example.data.model.safeEnum
import com.example.domain.ledger.AccountIntegrityResult
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.money.MoneyMath
import com.example.ui.components.TawfeerCard
import com.example.ui.components.TawfeerEmptyState
import com.example.ui.theme.LocalTawfeerColors
import com.example.ui.viewmodel.UiState
import androidx.fragment.app.FragmentActivity
import com.example.security.BiometricHelper
import com.example.utils.CurrencyUtils

@Composable
fun AccountsScreen(
    accountsState: UiState<List<FinancialAccount>>,
    rates: ExchangeRatesState,
    integrityResults: List<AccountIntegrityResult>,
    onAddAccount: (FinancialAccount) -> Unit,
    onAdjustAccountBalance: (FinancialAccount, Long, String) -> Unit,
    onVerifyIntegrity: () -> Unit,
    onDeleteAccount: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? FragmentActivity
    val biometricAvailable = remember(context) { BiometricHelper.isBiometricAvailable(context) }
    var isAuthorized by remember { mutableStateOf(!biometricAvailable) }
    var authError by remember { mutableStateOf<String?>(null) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (biometricAvailable && !isAuthorized) {
            activity?.let {
                BiometricHelper.authenticate(
                    activity = it,
                    title = "مصادقة مطلوبة",
                    subtitle = "الوصول إلى الحسابات والمحافظ يتطلب بصمة الإصبع أو الوجه",
                    onSuccess = { isAuthorized = true },
                    onError = { err -> authError = err }
                )
            }
        }
    }

    if (!isAuthorized) {
        androidx.compose.material3.Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Rounded.Fingerprint,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text("المحتوى محمي", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("يرجى المصادقة بالبصمة لعرض الحسابات", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (authError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(authError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(modifier = Modifier.height(24.dp))
                Button(onClick = {
                    activity?.let {
                        BiometricHelper.authenticate(
                            activity = it,
                            title = "مصادقة مطلوبة",
                            subtitle = "الوصول إلى الحسابات والمحافظ يتطلب بصمة الإصبع أو الوجه",
                            onSuccess = { isAuthorized = true },
                            onError = { err -> authError = err }
                        )
                    }
                }) {
                    Text("إعادة المحاولة بالبصمة")
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onBack) {
                    Text("رجوع")
                }
            }
        }
        return
    }

    val semantic = LocalTawfeerColors.current
    val accounts = (accountsState as? UiState.Success)?.data.orEmpty()
    var showAddDialog by remember { mutableStateOf(false) }
    var accountToAdjust by remember { mutableStateOf<FinancialAccount?>(null) }

    // Inline currency converter state
    var convAmount by remember { mutableStateOf("100") }
    var fromCur by remember { mutableStateOf("SAR") }
    var toCur by remember { mutableStateOf("YER") }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var balanceText by remember { mutableStateOf("0") }
        var type by remember { mutableStateOf(AccountType.EWALLET) }
        var provider by remember { mutableStateOf("JAIB") }
        var currency by remember { mutableStateOf("YER") }
        var creditLimitText by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("إضافة حساب أو محفظة", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("اسم الحساب (مثلاً: محفظة جيب)") },
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AccountType.entries.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { type = t },
                                label = { Text(t.labelAr) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = provider,
                        onValueChange = { provider = it },
                        label = { Text("المزود (JAIB, ONECASH, KURAIMI...)") },
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CurrencyUtils.supportedCurrencies.forEach { c ->
                            FilterChip(selected = currency == c, onClick = { currency = c }, label = { Text(c) })
                        }
                    }
                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { balanceText = it },
                        label = { Text("الرصيد الابتدائي") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    if (type == AccountType.CREDIT_CARD) {
                        OutlinedTextField(
                            value = creditLimitText,
                            onValueChange = { creditLimitText = it },
                            label = { Text("الحد الائتماني") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val initialMinor = MoneyMath.parseToMinorUnits(balanceText, currency) ?: 0L
                        onAddAccount(
                            FinancialAccount(
                                name = name.trim(),
                                type = type.name,
                                provider = provider.trim().ifBlank { "OTHER" },
                                currency = currency,
                                balance = MoneyMath.minorUnitsToDouble(initialMinor, currency),
                                balanceMinor = initialMinor,
                                openingBalanceMinor = initialMinor,
                                schemaVersion = 2,
                                creditLimit = creditLimitText.toDoubleOrNull()
                            )
                        )
                        showAddDialog = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("إضافة") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("إلغاء") }
            }
        )
    }

    if (accountToAdjust != null) {
        val acc = accountToAdjust!!
        var targetText by remember(acc.id) {
            mutableStateOf(
                MoneyMath.minorUnitsToBigDecimal(acc.effectiveBalanceMinor(), acc.currency)
                    .stripTrailingZeros()
                    .toPlainString()
            )
        }
        var reasonText by remember(acc.id) { mutableStateOf("جرد وتسوية الرصيد الفعلي") }

        AlertDialog(
            onDismissRequest = { accountToAdjust = null },
            title = { Text("تسوية رصيد ${acc.name}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "الرصيد المسجل حالياً: ${MoneyMath.formatMinorUnits(acc.effectiveBalanceMinor(), acc.currency)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { targetText = it },
                        label = { Text("الرصيد الفعلي الجديد (${acc.currency})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = reasonText,
                        onValueChange = { reasonText = it },
                        label = { Text("سبب التسوية") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                val targetMinor = MoneyMath.parseToMinorUnits(targetText, acc.currency)
                Button(
                    onClick = {
                        if (targetMinor != null) {
                            onAdjustAccountBalance(acc, targetMinor, reasonText.trim())
                            accountToAdjust = null
                        }
                    },
                    enabled = targetMinor != null && targetMinor != acc.effectiveBalanceMinor()
                ) { Text("اعتماد التسوية") }
            },
            dismissButton = {
                TextButton(onClick = { accountToAdjust = null }) { Text("إلغاء") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
                }
                Text("المحافظ والعملات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Button(onClick = { showAddDialog = true }, shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("حساب جديد")
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Accounting Ledger Integrity Card
            item {
                val unbalanced = integrityResults.filter { !it.isBalanced }
                TawfeerCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (unbalanced.isEmpty()) Icons.Rounded.VerifiedUser else Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = if (unbalanced.isEmpty()) semantic.income else semantic.warning
                                )
                                Column {
                                    Text("التحقق المحاسبي للدفتر", fontWeight = FontWeight.Bold)
                                    Text(
                                        text = when {
                                            integrityResults.isEmpty() -> "اضغط فحص لمطابقة الأرصدة مع قيود الدفتر"
                                            unbalanced.isEmpty() -> "متزن 100% عبر ${integrityResults.size} حساب"
                                            else -> "يوجد ${unbalanced.size} حساب به فرق عن قيود الدفتر"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            OutlinedButton(onClick = onVerifyIntegrity, shape = RoundedCornerShape(10.dp)) {
                                Text("فحص التوازن")
                            }
                        }
                        unbalanced.forEach { res ->
                            Text(
                                text = "• ${res.accountName}: فرق ${MoneyMath.formatMinorUnits(res.discrepancyMinor, res.currency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.expense
                            )
                        }
                    }
                }
            }

            // Instant Currency Converter
            item {
                TawfeerCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CurrencyExchange, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("محول العملات (${rates.yerRegion.labelAr})", fontWeight = FontWeight.Bold)
                        }
                        OutlinedTextField(
                            value = convAmount,
                            onValueChange = { convAmount = it },
                            label = { Text("المبلغ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CurrencyUtils.supportedCurrencies.forEach { c ->
                                FilterChip(selected = fromCur == c, onClick = { fromCur = c }, label = { Text("من $c") })
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CurrencyUtils.supportedCurrencies.forEach { c ->
                                FilterChip(selected = toCur == c, onClick = { toCur = c }, label = { Text("إلى $c") })
                            }
                        }
                        val fromMinor = MoneyMath.parseToMinorUnits(convAmount, fromCur) ?: 0L
                        val convertedMinor = MoneyMath.convertMinorUnits(fromMinor, fromCur, toCur, rates)
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "النتيجة: ${MoneyMath.formatMinorUnits(convertedMinor, toCur)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            if (accounts.isEmpty()) {
                item {
                    TawfeerEmptyState(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = "لا توجد حسابات",
                        subtitle = "أضف محافظك الإلكترونية (جيب، ون كاش) أو حساباتك البنكية.",
                        actionLabel = "إضافة حساب",
                        onAction = { showAddDialog = true }
                    )
                }
            } else {
                items(accounts, key = { it.id }) { acc ->
                    val accType = safeEnum(acc.type, AccountType.CASH)
                    val accIntegrity = integrityResults.firstOrNull { it.accountId == acc.id }
                    TawfeerCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(acc.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    if (accIntegrity?.isBalanced == true) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "متزن",
                                            tint = semantic.income,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    "${accType.labelAr} • ${acc.provider}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (acc.creditLimit != null && acc.creditLimit > 0.0) {
                                    Text(
                                        "الحد الائتماني: ${CurrencyUtils.formatAmount(acc.creditLimit, acc.currency)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = MoneyMath.formatMinorUnits(acc.effectiveBalanceMinor(), acc.currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                IconButton(onClick = { accountToAdjust = acc }) {
                                    Icon(Icons.Rounded.Tune, contentDescription = "تسوية الرصيد")
                                }
                                IconButton(onClick = { onDeleteAccount(acc.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف الحساب")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BudgetsGoalsScreen(
    budgetsState: UiState<List<Budget>>,
    goalsState: UiState<List<SavingsGoal>>,
    transactionsState: UiState<List<FinancialTransaction>>,
    rates: ExchangeRatesState,
    defaultCurrency: String,
    onAddBudget: (Budget) -> Unit,
    onDeleteBudget: (String) -> Unit,
    onAddGoal: (SavingsGoal) -> Unit,
    onContributeGoal: (String, Double) -> Unit,
    onDeleteGoal: (String) -> Unit,
    onBack: () -> Unit
) {
    val semantic = LocalTawfeerColors.current
    val budgets = (budgetsState as? UiState.Success)?.data.orEmpty()
    val goals = (goalsState as? UiState.Success)?.data.orEmpty()
    val transactions = (transactionsState as? UiState.Success)?.data.orEmpty()

    var tabIndex by remember { mutableIntStateOf(0) }
    var showAddBudget by remember { mutableStateOf(false) }
    var showAddGoal by remember { mutableStateOf(false) }
    var goalToContribute by remember { mutableStateOf<SavingsGoal?>(null) }

    if (showAddBudget) {
        var category by remember { mutableStateOf("مطاعم وكافيهات") }
        var limitText by remember { mutableStateOf("50000") }
        var currency by remember { mutableStateOf(defaultCurrency) }
        var period by remember { mutableStateOf(BudgetPeriod.MONTHLY) }
        AlertDialog(
            onDismissRequest = { showAddBudget = false },
            title = { Text("إنشاء ميزانية", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("التصنيف") })
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it },
                        label = { Text("الحد الأقصى للإنفاق") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BudgetPeriod.entries.forEach { p ->
                            FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.labelAr) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = limitText.toDoubleOrNull() ?: 0.0
                        if (category.isNotBlank() && amt > 0.0) {
                            onAddBudget(Budget(category = category.trim(), limitAmount = amt, currency = currency, period = period.name))
                            showAddBudget = false
                        }
                    }
                ) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showAddBudget = false }) { Text("إلغاء") } }
        )
    }

    if (showAddGoal) {
        var title by remember { mutableStateOf("") }
        var targetText by remember { mutableStateOf("") }
        var currency by remember { mutableStateOf(defaultCurrency) }
        AlertDialog(
            onDismissRequest = { showAddGoal = false },
            title = { Text("هدف ادخار جديد", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("اسم الهدف (مثلاً: صندوق الطوارئ)") })
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { targetText = it },
                        label = { Text("المبلغ المستهدف") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CurrencyUtils.supportedCurrencies.forEach { c ->
                            FilterChip(selected = currency == c, onClick = { currency = c }, label = { Text(c) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = targetText.toDoubleOrNull() ?: 0.0
                        if (title.isNotBlank() && target > 0.0) {
                            onAddGoal(SavingsGoal(title = title.trim(), targetAmount = target, currency = currency))
                            showAddGoal = false
                        }
                    }
                ) { Text("إنشاء") }
            },
            dismissButton = { TextButton(onClick = { showAddGoal = false }) { Text("إلغاء") } }
        )
    }

    if (goalToContribute != null) {
        val g = goalToContribute!!
        var addAmt by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { goalToContribute = null },
            title = { Text("إيداع في ${g.title}") },
            text = {
                OutlinedTextField(
                    value = addAmt,
                    onValueChange = { addAmt = it },
                    label = { Text("المبلغ (${g.currency})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            },
            confirmButton = {
                Button(onClick = {
                    val amt = addAmt.toDoubleOrNull() ?: 0.0
                    if (amt > 0.0) {
                        onContributeGoal(g.id, amt)
                        goalToContribute = null
                    }
                }) { Text("إيداع") }
            },
            dismissButton = { TextButton(onClick = { goalToContribute = null }) { Text("إلغاء") } }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
                }
                Text("الميزانيات والأهداف", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { if (tabIndex == 0) showAddBudget = true else showAddGoal = true },
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(if (tabIndex == 0) "ميزانية" else "هدف")
            }
        }

        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("الميزانيات") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("أهداف الادخار") })
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (tabIndex == 0) {
                if (budgets.isEmpty()) {
                    item {
                        TawfeerEmptyState(
                            icon = Icons.Rounded.Savings,
                            title = "لا توجد ميزانيات محددة",
                            subtitle = "حدّد سقف إنفاق شهري أو أسبوعي لكل فئة لتلقي تنبيهات عند بلوغ 80% و100%.",
                            actionLabel = "إضافة ميزانية",
                            onAction = { showAddBudget = true }
                        )
                    }
                } else {
                    items(budgets, key = { it.id }) { budget ->
                        val budgetSummary = LedgerCalculator.summarizeForReports(transactions, budget.currency, rates)
                        val spentMinor = budgetSummary.categoryNetExpensesMinor[budget.category] ?: 0L
                        val spent = MoneyMath.minorUnitsToDouble(spentMinor, budget.currency)
                        val ratio = (spent / budget.limitAmount.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                        TawfeerCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(budget.category, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    IconButton(onClick = { onDeleteBudget(budget.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف")
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    color = if (ratio >= 1f) semantic.expense else if (ratio >= 0.8f) semantic.warning else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(CircleShape)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "صافي المصروف: ${CurrencyUtils.formatAmount(spent, budget.currency)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        "الحد: ${CurrencyUtils.formatAmount(budget.limitAmount, budget.currency)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (ratio >= 0.8f) {
                                    Surface(
                                        color = (if (ratio >= 1f) semantic.expense else semantic.warning).copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Rounded.Warning, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text(
                                                if (ratio >= 1f) "تنبيه: تجاوزت حد الميزانية 100%!" else "تنبيه: وصلت إلى ${(ratio * 100).toInt()}% من الميزانية",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (goals.isEmpty()) {
                    item {
                        TawfeerEmptyState(
                            icon = Icons.Rounded.Savings,
                            title = "لا توجد حصّالات ادخار بعد",
                            subtitle = "أنشئ صندوقاً ادخارياً لهدفك القادم وتابع نسبة الإنجاز خطوة بخطوة.",
                            actionLabel = "إنشاء هدف ادخار",
                            onAction = { showAddGoal = true }
                        )
                    }
                } else {
                    items(goals, key = { it.id }) { goal ->
                        val ratio = (goal.currentAmount / goal.targetAmount.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                        TawfeerCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(goal.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    IconButton(onClick = { onDeleteGoal(goal.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف")
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(CircleShape)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${CurrencyUtils.formatAmount(goal.currentAmount, goal.currency)} / ${CurrencyUtils.formatAmount(goal.targetAmount, goal.currency)}")
                                    Text("${(ratio * 100).toInt()}%", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                                OutlinedButton(
                                    onClick = { goalToContribute = goal },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("إضافة دفعة ادخار")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
