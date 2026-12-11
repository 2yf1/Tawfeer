package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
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
import kotlinx.coroutines.flow.Flow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DebtDirection
import com.example.data.model.DebtRecord
import com.example.data.model.DebtStatus
import com.example.data.model.ExchangeRatesState
import com.example.data.model.FinancialAccount
import com.example.data.model.JamiyaRecord
import com.example.data.model.MetalType
import com.example.data.model.PreciousAsset
import com.example.data.model.SharedJamiya
import com.example.data.model.SharedJamiyaMember
import com.example.data.model.safeEnum
import com.example.ui.components.TawfeerCard
import com.example.ui.components.TawfeerEmptyState
import com.example.ui.theme.LocalTawfeerColors
import com.example.ui.viewmodel.UiState
import com.example.utils.CurrencyUtils
import com.example.utils.PermissionUtils

@Composable
fun DebtsJamiyaScreen(
    debtsState: UiState<List<DebtRecord>>,
    jamiyasState: UiState<List<JamiyaRecord>>,
    sharedJamiyasState: UiState<List<SharedJamiya>>,
    currentUserEmail: String,
    currentUid: String,
    defaultCurrency: String,
    onAddDebt: (DebtRecord) -> Unit,
    onPayDebt: (DebtRecord, Double) -> Unit,
    onDeleteDebt: (String) -> Unit,
    onExportDebtStatement: (String, List<DebtRecord>) -> Unit,
    onAddJamiya: (JamiyaRecord) -> Unit,
    onAdvanceJamiya: (JamiyaRecord, Boolean?) -> Unit,
    onDeleteJamiya: (String) -> Unit,
    onCreateSharedJamiya: (SharedJamiya, List<SharedJamiyaMember>) -> Unit,
    onAddSharedMember: (String, SharedJamiyaMember) -> Unit,
    onRemoveSharedMember: (String, SharedJamiyaMember) -> Unit,
    onMarkSharedPaid: (String, SharedJamiyaMember) -> Unit,
    onToggleSharedPayout: (String, SharedJamiyaMember, Boolean) -> Unit,
    onDeleteSharedJamiya: (String) -> Unit,
    onExportSharedJamiya: (SharedJamiya, List<SharedJamiyaMember>) -> Unit,
    onLoadSharedMembers: (String) -> Flow<List<SharedJamiyaMember>>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalTawfeerColors.current
    val debts = (debtsState as? UiState.Success)?.data.orEmpty()
    val jamiyas = (jamiyasState as? UiState.Success)?.data.orEmpty()
    val sharedJamiyas = (sharedJamiyasState as? UiState.Success)?.data.orEmpty()

    var tabIndex by remember { mutableIntStateOf(0) }
    var showAddDebt by remember { mutableStateOf(false) }
    var showAddJamiya by remember { mutableStateOf(false) }
    var showAddShared by remember { mutableStateOf(false) }
    var addMemberToJamiya by remember { mutableStateOf<SharedJamiya?>(null) }

    if (showAddDebt) {
        var personName by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("") }
        var direction by remember { mutableStateOf(DebtDirection.LENT) }
        var currency by remember { mutableStateOf(defaultCurrency) }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDebt = false },
            title = { Text("تسجيل سلفة أو دين", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DebtDirection.entries.forEach { dir ->
                            FilterChip(selected = direction == dir, onClick = { direction = dir }, label = { Text(dir.labelAr) })
                        }
                    }
                    OutlinedTextField(value = personName, onValueChange = { personName = it }, label = { Text("اسم الشخص") })
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("رقم الجوال للتذكير (مثلاً +96777...)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("المبلغ ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (personName.isNotBlank() && amt > 0.0) {
                        onAddDebt(
                            DebtRecord(
                                personName = personName.trim(),
                                personPhone = phone.trim(),
                                direction = direction.name,
                                amount = amt,
                                currency = currency,
                                note = note.trim()
                            )
                        )
                        showAddDebt = false
                    }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showAddDebt = false }) { Text("إلغاء") } }
        )
    }

    if (showAddJamiya) {
        var title by remember { mutableStateOf("") }
        var shareText by remember { mutableStateOf("500") }
        var membersText by remember { mutableStateOf("10") }
        var turnText by remember { mutableStateOf("1") }
        var currency by remember { mutableStateOf("SAR") }
        AlertDialog(
            onDismissRequest = { showAddJamiya = false },
            title = { Text("جمعية جديدة", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("اسم الجمعية (مثلاً: جمعية الأهل)") })
                    OutlinedTextField(
                        value = shareText,
                        onValueChange = { shareText = it },
                        label = { Text("السهم الشهري") },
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = membersText,
                            onValueChange = { membersText = it },
                            label = { Text("عدد الأشهر/الأعضاء") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = turnText,
                            onValueChange = { turnText = it },
                            label = { Text("ترتيب دورك") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val share = shareText.toDoubleOrNull() ?: 0.0
                    val total = (membersText.toIntOrNull() ?: 6).coerceIn(2, 60)
                    val turn = (turnText.toIntOrNull() ?: 1).coerceIn(1, total)
                    if (title.isNotBlank() && share > 0.0) {
                        onAddJamiya(
                            JamiyaRecord(
                                title = title.trim(),
                                monthlyShare = share,
                                currency = currency,
                                totalMembers = total,
                                myTurnOrder = turn,
                                membersList = (1..total).map { "عضو $it" }
                            )
                        )
                        showAddJamiya = false
                    }
                }) { Text("إنشاء") }
            },
            dismissButton = { TextButton(onClick = { showAddJamiya = false }) { Text("إلغاء") } }
        )
    }


    if (showAddShared) {
        var title by remember { mutableStateOf("") }
        var shareText by remember { mutableStateOf("500") }
        var currency by remember { mutableStateOf("SAR") }
        var emailsText by remember {
            mutableStateOf(currentUserEmail.lowercase())
        }
        AlertDialog(
            onDismissRequest = { showAddShared = false },
            title = { Text("جمعية مشتركة جديدة", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "أضف بريد كل عضو (بريده في حساب Google). سيراها جميع الأعضاء ويشاهدون تحليل الجميع: من دفع، من استلم، والدور القادم.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("اسم الجمعية") })
                    OutlinedTextField(
                        value = shareText,
                        onValueChange = { shareText = it },
                        label = { Text("السهم الشهري") },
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
                    OutlinedTextField(
                        value = emailsText,
                        onValueChange = { emailsText = it },
                        label = { Text("بريد الأعضاء (سطر أو فاصلة بين كل بريد)") },
                        minLines = 3
                    )
                    Text(
                        "مطلوب عنوان الجمعية، سهم شهري أكبر من صفر، وبريدان على الأقل (حتى 60 عضواً). سيُضاف بريدك تلقائياً.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val share = shareText.toDoubleOrNull() ?: 0.0
                    val emails = emailsText
                        .split(',', '،', '\n', ';')
                        .map { it.trim().lowercase() }
                        .filter { it.contains('@') }
                        .distinct()
                        .take(60)
                        .toMutableList()
                    if (currentUserEmail.isNotBlank() && !emails.contains(currentUserEmail.lowercase())) {
                        emails.add(0, currentUserEmail.lowercase())
                    }
                    while (emails.size > 60) {
                        emails.removeAt(emails.lastIndex)
                    }
                    if (title.isNotBlank() && share > 0.0 && emails.size in 2..60) {
                        val members = emails.mapIndexed { index, email ->
                            SharedJamiyaMember(
                                name = email.substringBefore('@'),
                                email = email,
                                isOwner = email.equals(currentUserEmail, ignoreCase = true),
                                turnOrder = index + 1
                            )
                        }
                        onCreateSharedJamiya(
                            SharedJamiya(
                                ownerName = currentUserEmail.substringBefore('@').ifBlank { "عضو توفير" },
                                title = title.trim(),
                                monthlyShare = share,
                                currency = currency,
                                totalMembers = emails.size,
                                memberEmails = emails
                            ),
                            members
                        )
                        showAddShared = false
                    }
                }) { Text("إنشاء ومشاركة") }
            },
            dismissButton = { TextButton(onClick = { showAddShared = false }) { Text("إلغاء") } }
        )
    }

    if (addMemberToJamiya != null) {
        val j = addMemberToJamiya!!
        var name by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addMemberToJamiya = null },
            title = { Text("إضافة عضو إلى ${j.title}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "سيتمكن العضو من رؤية الجمعية وتحليل جميع الأعضاء بعد تسجيل الدخول بنفس البريد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم العضو") })
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it.trim() },
                        label = { Text("البريد الإلكتروني في Google") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (email.contains('@')) {
                        onAddSharedMember(
                            j.id,
                            SharedJamiyaMember(
                                jamiyaId = j.id,
                                name = name.trim().ifBlank { email.substringBefore('@') },
                                email = email.lowercase(),
                                turnOrder = j.memberEmails.size + 1
                            )
                        )
                        addMemberToJamiya = null
                    }
                }) { Text("إضافة") }
            },
            dismissButton = { TextButton(onClick = { addMemberToJamiya = null }) { Text("إلغاء") } }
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
                Text("السلف والديون والجمعية", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    when (tabIndex) {
                        0 -> showAddDebt = true
                        1 -> showAddJamiya = true
                        else -> showAddShared = true
                    }
                },
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(if (tabIndex == 0) "دين" else "جمعية")
            }
        }

        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("السُلف والديون") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("جمعيتي") })
            Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("جمعية مشتركة") })
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (tabIndex == 0) {
                if (debts.isEmpty()) {
                    item {
                        TawfeerEmptyState(
                            icon = Icons.Rounded.Groups,
                            title = "لا توجد ديون أو سلف مسجلة",
                            subtitle = "وثّق ما لك وما عليك وأرسل تذكيرات لطيفة عبر واتساب بنقرة واحدة.",
                            actionLabel = "تسجيل دين",
                            onAction = { showAddDebt = true }
                        )
                    }
                } else {
                    items(debts, key = { it.id }) { debt ->
                        val dir = safeEnum(debt.direction, DebtDirection.LENT)
                        val status = safeEnum(debt.status, DebtStatus.ACTIVE)
                        val remaining = (debt.amount - debt.paidAmount).coerceAtLeast(0.0)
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
                                    Column {
                                        Text(debt.personName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${dir.labelAr} • ${status.labelAr}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (dir == DebtDirection.LENT) semantic.income else semantic.expense
                                        )
                                    }
                                    IconButton(onClick = { onDeleteDebt(debt.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف")
                                    }
                                }
                                Text(
                                    "المتبقي: ${CurrencyUtils.formatAmount(remaining, debt.currency)} من أصل ${CurrencyUtils.formatAmount(debt.amount, debt.currency)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (status == DebtStatus.ACTIVE) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onPayDebt(debt, remaining) },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("سداد كامل")
                                        }
                                        if (dir == DebtDirection.LENT) {
                                            OutlinedButton(
                                                onClick = {
                                                    val msg = "السلام عليكم ${debt.personName}، تذكير ودي بالمبلغ المتبقي (${CurrencyUtils.formatAmount(remaining, debt.currency)}). جزاك الله خيراً."
                                                    PermissionUtils.openWhatsAppReminder(context, debt.personPhone, msg)
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("تذكير واتساب")
                                            }
                                        }
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        onExportDebtStatement(
                                            debt.personName,
                                            debts.filter { it.personName.equals(debt.personName, ignoreCase = true) }
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("تصدير كشف حساب PDF")
                                }
                            }
                        }
                    }
                }
            } else if (tabIndex == 1) {
                if (jamiyas.isEmpty()) {
                    item {
                        TawfeerEmptyState(
                            icon = Icons.Rounded.Groups,
                            title = "لا توجد جمعيات مسجلة",
                            subtitle = "تابع أقساط الجمعية الشهرية وترتيب دورك في الاستلام بسهولة.",
                            actionLabel = "إضافة جمعية",
                            onAction = { showAddJamiya = true }
                        )
                    }
                } else {
                    items(jamiyas, key = { it.id }) { j ->
                        val ratio = (j.paidMonths.toFloat() / j.totalMembers.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val totalPayout = j.monthlyShare * j.totalMembers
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
                                    Text(j.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    IconButton(onClick = { onDeleteJamiya(j.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف")
                                    }
                                }
                                Text(
                                    "السهم: ${CurrencyUtils.formatAmount(j.monthlyShare, j.currency)} • إجمالي الاستلام: ${CurrencyUtils.formatAmount(totalPayout, j.currency)}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "دورك: الشهر ${j.myTurnOrder} من ${j.totalMembers} • المدفوع: ${j.paidMonths}/${j.totalMembers}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                )
                                if (j.paidMonths < j.totalMembers) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onAdvanceJamiya(j, null) },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("تسجيل قسط شهر") }
                                        if (!j.receivedPayout) {
                                            OutlinedButton(
                                                onClick = { onAdvanceJamiya(j, true) },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f)
                                            ) { Text("تم استلام القبض") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (sharedJamiyas.isEmpty()) {
                    item {
                        TawfeerEmptyState(
                            icon = Icons.Rounded.Groups,
                            title = "لا توجد جمعيات مشتركة",
                            subtitle = "أنشئ جمعية وأضف أعضاءها ببريدهم الإلكتروني. سيرى الجميع تحليل الجميع: من دفع، من استلم، والدور القادم.",
                            actionLabel = "إنشاء جمعية مشتركة",
                            onAction = { showAddShared = true }
                        )
                    }
                } else {
                    items(sharedJamiyas, key = { it.id }) { j ->
                        val membersFlow = remember(j.id) { onLoadSharedMembers(j.id) }
                        val members by membersFlow.collectAsState(initial = emptyList())
                        val isOwner = j.ownerUid == currentUid
                        val myMember = members.firstOrNull {
                            it.email.equals(currentUserEmail, ignoreCase = true)
                        }
                        val totalExpected = j.monthlyShare * members.size.coerceAtLeast(1)
                        val totalCollected = j.monthlyShare * members.sumOf { it.paidMonths }
                        val paidMembers = members.count { it.paidMonths > 0 }
                        val nextTurnMember = members
                            .filter { !it.payoutReceived }
                            .minByOrNull { it.turnOrder }
                        val ratio = (totalCollected / totalExpected.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)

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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(j.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            "أنشأها ${j.ownerName} • ${members.size} أعضاء",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isOwner) {
                                        IconButton(onClick = { onDeleteSharedJamiya(j.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف الجمعية")
                                        }
                                    }
                                }

                                Text(
                                    "السهم الشهري: ${CurrencyUtils.formatAmount(j.monthlyShare, j.currency)} • " +
                                        "المتوقع الكلي: ${CurrencyUtils.formatAmount(totalExpected, j.currency)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                )
                                Text(
                                    "تم جمع: ${CurrencyUtils.formatAmount(totalCollected, j.currency)} • " +
                                        "دفعوا: $paidMembers/${members.count()} • " +
                                        "الدور القادم: ${nextTurnMember?.name ?: "اكتملت الأدوار"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("تحليل الجميع (يظهر لكل الأعضاء)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                        members.forEach { member ->
                                            val canEdit = isOwner || member.email.equals(currentUserEmail, ignoreCase = true)
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            "${member.name}${if (member.isOwner) " (المنشئ)" else ""}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            "${member.email} • الدور ${member.turnOrder} • دفع ${member.paidMonths}/${j.totalMembers} • ${if (member.payoutReceived) "استلم القبض" else "لم يقبض" }",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    if (isOwner) {
                                                        IconButton(
                                                            onClick = { onRemoveSharedMember(j.id, member) },
                                                            enabled = members.size > 2 &&
                                                                !member.email.equals(currentUserEmail, ignoreCase = true),
                                                            modifier = Modifier.size(26.dp)
                                                        ) {
                                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف العضو", modifier = Modifier.size(15.dp))
                                                        }
                                                    }
                                                }
                                                if (canEdit) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        OutlinedButton(
                                                            onClick = { onMarkSharedPaid(j.id, member) },
                                                            enabled = member.paidMonths < j.totalMembers,
                                                            shape = RoundedCornerShape(10.dp),
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                        ) {
                                                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text("تسجيل قسط", style = MaterialTheme.typography.labelSmall)
                                                        }
                                                        OutlinedButton(
                                                            onClick = { onToggleSharedPayout(j.id, member, !member.payoutReceived) },
                                                            shape = RoundedCornerShape(10.dp),
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                        ) {
                                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(
                                                                if (member.payoutReceived) "إلغاء القبض" else "تم القبض",
                                                                style = MaterialTheme.typography.labelSmall
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (isOwner) {
                                    OutlinedButton(
                                        onClick = { addMemberToJamiya = j },
                                        enabled = members.size < 60,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("إضافة عضو")
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onExportSharedJamiya(j, members) },
                                    enabled = members.isNotEmpty(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("تصدير كشف الجمعية (PDF)")
                                }
                                if (myMember == null) {
                                    Text(
                                        "أنت لست عضواً مسجلاً في هذه الجمعية بعد.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.warning
                                    )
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
fun GoldZakatScreen(
    assetsState: UiState<List<PreciousAsset>>,
    accountsState: UiState<List<FinancialAccount>>,
    rates: ExchangeRatesState,
    displayCurrency: String,
    onAddAsset: (PreciousAsset) -> Unit,
    onDeleteAsset: (String) -> Unit,
    onBack: () -> Unit
) {
    val semantic = LocalTawfeerColors.current
    val assets = (assetsState as? UiState.Success)?.data.orEmpty()
    val accounts = (accountsState as? UiState.Success)?.data.orEmpty()
    var showAddAsset by remember { mutableStateOf(false) }

    val cashUsd = remember(accounts, rates) {
        accounts.sumOf { CurrencyUtils.toUsd(it.effectiveBalanceDouble(), it.currency, rates) }
    }
    val (totalWealth, nisabThreshold, zakatDue) = remember(cashUsd, assets, rates, displayCurrency) {
        CurrencyUtils.calculateZakatSummary(cashUsd, assets, rates, displayCurrency)
    }

    if (showAddAsset) {
        var metal by remember { mutableStateOf(MetalType.GOLD_21K) }
        var gramsText by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddAsset = false },
            title = { Text("إضافة ذهب أو فضة", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MetalType.entries.forEach { m ->
                            FilterChip(selected = metal == m, onClick = { metal = m }, label = { Text(m.labelAr) })
                        }
                    }
                    OutlinedTextField(
                        value = gramsText,
                        onValueChange = { gramsText = it },
                        label = { Text("الوزن بالجرام") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة (مثلاً: سبيكة)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val g = gramsText.toDoubleOrNull() ?: 0.0
                    if (g > 0.0) {
                        onAddAsset(
                            PreciousAsset(
                                metalType = metal.name,
                                grams = g,
                                purchasePricePerGram = if (metal == MetalType.SILVER) rates.silverPerGramUsd else rates.gold24PerGramUsd * metal.purityFactor,
                                currency = "USD",
                                note = note.trim()
                            )
                        )
                        showAddAsset = false
                    }
                }) { Text("إضافة") }
            },
            dismissButton = { TextButton(onClick = { showAddAsset = false }) { Text("إلغاء") } }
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
                Text("الذهب وحاسبة الزكاة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Button(onClick = { showAddAsset = true }, shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("أصل جديد")
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Image(
                    painter = painterResource(id = R.drawable.img_zakat_gold_banner),
                    contentDescription = "محفظة الذهب والزكاة",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, semantic.gold.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
                )
            }

            // Zakat Calculator Card
            item {
                TawfeerCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("حاسبة الزكاة الشرعية (2.5%)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("إجمالي الثروة (السيولة + المعادن): ${CurrencyUtils.formatAmount(totalWealth, displayCurrency)}")
                        Text(
                            "نصاب الزكاة (85 جم ذهب عيار 24): ${CurrencyUtils.formatAmount(nisabThreshold, displayCurrency)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            color = if (zakatDue > 0.0) semantic.gold.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (zakatDue > 0.0) {
                                    "الزكاة الواجبة (إذا حال الحول): ${CurrencyUtils.formatAmount(zakatDue, displayCurrency)}"
                                } else {
                                    "لم يبلغ المال النصاب الشرعي بعد"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            if (assets.isEmpty()) {
                item {
                    TawfeerEmptyState(
                        icon = Icons.Rounded.Diamond,
                        title = "لا توجد مدخرات ذهب أو فضة",
                        subtitle = "أضف جرامات الذهب (24، 21، 18) أو الفضة لحساب قيمتها السوقية والزكاة تلقائياً.",
                        actionLabel = "إضافة ذهب / فضة",
                        onAction = { showAddAsset = true }
                    )
                }
            } else {
                items(assets, key = { it.id }) { asset ->
                    val metal = safeEnum(asset.metalType, MetalType.GOLD_21K)
                    val valueUsd = CurrencyUtils.assetValueUsd(asset, rates)
                    val valueDisplay = CurrencyUtils.fromUsd(valueUsd, displayCurrency, rates)
                    TawfeerCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(metal.labelAr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("${asset.grams} جرام ${if (asset.note.isNotBlank()) "• ${asset.note}" else ""}")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    CurrencyUtils.formatAmount(valueDisplay, displayCurrency),
                                    fontWeight = FontWeight.Bold,
                                    color = semantic.gold
                                )
                                IconButton(onClick = { onDeleteAsset(asset.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
