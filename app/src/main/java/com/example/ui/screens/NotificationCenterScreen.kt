package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.example.data.model.FinancialAccount
import com.example.data.model.NotificationReviewStatus
import com.example.data.model.StoredNotification
import com.example.data.model.WalletSource
import com.example.notifications.TawfeerNotificationPublisher
import com.example.parser.NotificationCapturePolicy
import com.example.ui.components.TawfeerCard
import com.example.ui.components.TawfeerEmptyState
import com.example.ui.theme.LocalTawfeerColors
import com.example.utils.CurrencyUtils
import com.example.utils.PermissionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class InboxFilter(val labelAr: String) {
    ALL("الكل"),
    PENDING("جديدة"),
    APPROVED("معتمدة"),
    REJECTED("مستبعدة")
}

@Composable
fun NotificationCenterScreen(
    inbox: List<StoredNotification>,
    accounts: List<FinancialAccount>,
    sources: List<WalletSource>,
    captureEnabled: Boolean,
    onApprove: (StoredNotification, String) -> Unit,
    onReject: (StoredNotification) -> Unit,
    onReopen: (StoredNotification) -> Unit,
    onDelete: (String) -> Unit,
    onClearResolved: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalTawfeerColors.current
    var filter by remember { mutableStateOf(InboxFilter.ALL) }
    var accountPickerFor by remember { mutableStateOf<StoredNotification?>(null) }
    var selectedAccounts by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    val listenerEnabled = remember { PermissionUtils.isNotificationListenerEnabled(context) }
    var canPost by remember {
        mutableStateOf(TawfeerNotificationPublisher.canPostNotifications(context))
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        canPost = granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    val pendingCount = inbox.count { it.statusEnum() == NotificationReviewStatus.PENDING }
    val visible = remember(inbox, filter) {
        when (filter) {
            InboxFilter.ALL -> inbox
            InboxFilter.PENDING -> inbox.filter { it.statusEnum() == NotificationReviewStatus.PENDING }
            InboxFilter.APPROVED -> inbox.filter { it.statusEnum() == NotificationReviewStatus.APPROVED }
            InboxFilter.REJECTED -> inbox.filter { it.statusEnum() == NotificationReviewStatus.REJECTED }
        }
    }

    if (accountPickerFor != null) {
        val item = accountPickerFor!!
        AlertDialog(
            onDismissRequest = { accountPickerFor = null },
            title = { Text("اختر الحساب أو المحفظة", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (accounts.isEmpty()) {
                        Text("لا توجد حسابات بعد. أضف حساباً من شاشة المحافظ أولاً.")
                    } else {
                        Text(
                            "العملية: ${CurrencyUtils.formatAmount(item.amount, item.currency)} — ${item.merchant.ifBlank { item.category }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        accounts.forEach { account ->
                            TextButton(
                                onClick = {
                                    selectedAccounts = selectedAccounts + (item.id to account.id)
                                    accountPickerFor = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "${account.name} • ${CurrencyUtils.formatAmount(account.effectiveBalanceDouble(), account.currency)}",
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { accountPickerFor = null }) { Text("إغلاق") } }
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
                Column {
                    Text("مركز الإشعارات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "$pendingCount بانتظار المراجعة • ${inbox.size} إجمالي",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row {
                IconButton(onClick = onOpenSources) {
                    Icon(Icons.Rounded.Tune, contentDescription = "المصادر الموثوقة")
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = "إعدادات الإشعارات")
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!listenerEnabled) {
                item {
                    TawfeerCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = semantic.warning)
                                Text("إذن قراءة الإشعارات غير مفعّل", fontWeight = FontWeight.Bold)
                            }
                            Text(
                                "لن يستطيع توفير رصد عمليات محافظك قبل منحه إذن الوصول إلى الإشعارات.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { PermissionUtils.openNotificationListenerSettings(context) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("فتح إعدادات إذن الإشعارات") }
                        }
                    }
                }
            }

            if (!canPost && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    TawfeerCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("إشعارات الهاتف غير مسموحة", fontWeight = FontWeight.Bold)
                            Text(
                                "اسمح بإشعارات توفير حتى يصلك تنبيه فوري بكل عملية مرصودة، وتبقى محفوظة هنا حتى لو لم تنقر عليها.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("السماح بإشعارات الهاتف") }
                        }
                    }
                }
            }

            item {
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
                                Text("الرصد التلقائي", fontWeight = FontWeight.Bold)
                                Text(
                                    when {
                                        !captureEnabled -> "متوقف من الإعدادات"
                                        sources.none { it.enabled } -> "لم تحدد أي محفظة بعد — لن يُقرأ أي إشعار"
                                        else -> "يقرأ فقط: ${sources.count { it.enabled }} مصدر موثوق"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                onClick = onOpenSettings,
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    "الإعدادات",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenSources,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إدارة المحافظ والمصادر الموثوقة (${sources.size})")
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InboxFilter.entries.forEach { f ->
                        val count = when (f) {
                            InboxFilter.ALL -> inbox.size
                            InboxFilter.PENDING -> inbox.count { it.statusEnum() == NotificationReviewStatus.PENDING }
                            InboxFilter.APPROVED -> inbox.count { it.statusEnum() == NotificationReviewStatus.APPROVED }
                            InboxFilter.REJECTED -> inbox.count { it.statusEnum() == NotificationReviewStatus.REJECTED }
                        }
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text("${f.labelAr} ($count)") }
                        )
                    }
                }
            }

            if (visible.isEmpty()) {
                item {
                    TawfeerEmptyState(
                        icon = Icons.Rounded.NotificationsActive,
                        title = if (inbox.isEmpty()) "لا توجد إشعارات مالية محفوظة" else "لا يوجد شيء في هذا التصنيف",
                        subtitle = if (inbox.isEmpty()) {
                            "حدد محافظك في «المصادر الموثوقة»، وعند وصول إشعار مالي جديد سيُحفظ هنا وتصلك إشعار على الهاتف. لن يقرأ توفير أي إشعار من تطبيقات أخرى."
                        } else {
                            "جرّب تصنيفاً آخر لعرض الإشعارات السابقة."
                        },
                        actionLabel = "إدارة المصادر",
                        onAction = onOpenSources
                    )
                }
            } else {
                items(visible, key = { it.id }) { item ->
                    val status = item.statusEnum()
                    val currentAccountId = selectedAccounts[item.id]
                        ?: item.accountId.takeIf { accId -> accId.isNotBlank() && accounts.any { it.id == accId } }
                        ?: accounts.firstOrNull { acc ->
                            acc.name.contains(item.providerName.substringBefore(" "), ignoreCase = true) ||
                                item.providerName.contains(acc.provider, ignoreCase = true)
                        }?.id
                        ?: accounts.firstOrNull()?.id.orEmpty()
                    val accountName = accounts.firstOrNull { it.id == currentAccountId }?.name ?: "اختر حساباً"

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
                                    Text(
                                        item.merchant.ifBlank { item.providerName.ifBlank { "إشعار مالي" } },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${item.appLabel.ifBlank { item.packageName }} • ${CurrencyUtils.formatDateTime(item.postedAtMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = when (status) {
                                        NotificationReviewStatus.PENDING -> semantic.warning.copy(alpha = 0.15f)
                                        NotificationReviewStatus.APPROVED -> semantic.income.copy(alpha = 0.15f)
                                        NotificationReviewStatus.REJECTED -> semantic.expense.copy(alpha = 0.12f)
                                    }
                                ) {
                                    Text(
                                        status.labelAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = when (status) {
                                            NotificationReviewStatus.PENDING -> semantic.warning
                                            NotificationReviewStatus.APPROVED -> semantic.income
                                            NotificationReviewStatus.REJECTED -> semantic.expense
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${item.typeEnum().labelAr} • ${item.category}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    CurrencyUtils.formatAmount(item.amount, item.currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.typeEnum().name == "INCOME") semantic.income else MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Text(
                                item.body.ifBlank { item.title },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (status == NotificationReviewStatus.PENDING) {
                                Surface(
                                    onClick = { accountPickerFor = item },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, semantic.cardBorder)
                                ) {
                                    Text(
                                        "الحساب: $accountName (تغيير)",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onApprove(item, currentAccountId) },
                                        enabled = currentAccountId.isNotBlank(),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("موافق واعتماد")
                                    }
                                    OutlinedButton(
                                        onClick = { onReject(item) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("رفض")
                                    }
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onReopen(item) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("تعديل القرار")
                                    }
                                    TextButton(
                                        onClick = { onDelete(item.id) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("حذف")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (inbox.any { it.statusEnum() != NotificationReviewStatus.PENDING }) {
                item {
                    OutlinedButton(
                        onClick = onClearResolved,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("حذف الإشعارات المعتمدة والمستبعدة") }
                }
            }
        }
    }
}

@Composable
fun NotificationSourcesScreen(
    sources: List<WalletSource>,
    accounts: List<FinancialAccount>,
    captureEnabled: Boolean,
    onToggleCapture: (Boolean) -> Unit,
    onAddSource: (WalletSource) -> Unit,
    onUpdateSource: (WalletSource) -> Unit,
    onRemoveSource: (String) -> Unit,
    onToggleSource: (String, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalTawfeerColors.current
    var showCustomDialog by remember { mutableStateOf(false) }
    var searchApps by remember { mutableStateOf("") }
    var editingSource by remember { mutableStateOf<WalletSource?>(null) }

    val installedApps by produceState(initialValue = emptyList<Pair<String, String>>()) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                pm.queryIntentActivities(intent, 0)
                    .mapNotNull { info ->
                        val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                        if (pkg == context.packageName) return@mapNotNull null
                        pkg to info.loadLabel(pm).toString()
                    }
                    .distinctBy { it.first }
                    .sortedBy { it.second }
            }.getOrDefault(emptyList())
        }
    }

    if (showCustomDialog) {
        var displayName by remember { mutableStateOf("") }
        var packageName by remember { mutableStateOf("") }
        var keywords by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = { Text("إضافة مصدر موثوق", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "أضف اسم المحفظة أو البنك. يمكنك إضافة اسم الحزمة للمطابقة الأدق، وكلمات تظهر في رسائل المحفظة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("اسم المحفظة / البنك (مثل: محفظتي)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { packageName = it.trim() },
                        label = { Text("اسم الحزمة (اختياري مثل com.example.wallet)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = keywords,
                        onValueChange = { keywords = it },
                        label = { Text("كلمات دالة تفصلها فواصل (محفظتي, mahfazati)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (displayName.isNotBlank() || packageName.isNotBlank()) {
                            onAddSource(
                                WalletSource(
                                    packageName = packageName.trim(),
                                    displayName = displayName.trim().ifBlank { packageName.trim() },
                                    keywords = keywords.trim()
                                )
                            )
                            showCustomDialog = false
                        }
                    }
                ) { Text("إضافة") }
            },
            dismissButton = { TextButton(onClick = { showCustomDialog = false }) { Text("إلغاء") } }
        )
    }

    val dialogSource = editingSource
    if (dialogSource != null) {
        var linkedAccountId by remember(dialogSource.id) { mutableStateOf(dialogSource.linkedAccountId) }
        var autoPost by remember(dialogSource.id) { mutableStateOf(dialogSource.autoPost) }
        AlertDialog(
            onDismissRequest = { editingSource = null },
            title = { Text("ربط «${dialogSource.displayName}» بحساب", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "اختر المحفظة أو الحساب الذي تُسجَّل عليه عمليات هذا التطبيق. عند تفعيل «تسجيل تلقائي» تُضاف العملية مباشرة إلى الدفتر عند وصول الإشعار، وإلا تبقى بانتظار موافقتك.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(
                        modifier = Modifier
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = linkedAccountId.isBlank(),
                            onClick = { linkedAccountId = ""; autoPost = false },
                            label = { Text("بلا ربط (مراجعة يدوية)") }
                        )
                        accounts.forEach { account ->
                            FilterChip(
                                selected = linkedAccountId == account.id,
                                onClick = { linkedAccountId = account.id },
                                label = { Text("${account.name} • ${account.currency}") }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("تسجيل تلقائي دون مراجعة", fontWeight = FontWeight.SemiBold)
                            Text(
                                "يُطبَّق فقط على الإشعارات المالية القادمة من هذا المصدر.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoPost,
                            onCheckedChange = { autoPost = it },
                            enabled = linkedAccountId.isNotBlank()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateSource(
                            dialogSource.copy(
                                linkedAccountId = linkedAccountId,
                                autoPost = autoPost && linkedAccountId.isNotBlank()
                            )
                        )
                        editingSource = null
                    }
                ) { Text("حفظ الربط") }
            },
            dismissButton = { TextButton(onClick = { editingSource = null }) { Text("إلغاء") } }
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
                Text("المحافظ والمصادر", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Button(onClick = { showCustomDialog = true }, shape = RoundedCornerShape(12.dp)) {
                Text("إضافة")
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TawfeerCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("الرصد التلقائي", fontWeight = FontWeight.Bold)
                            Text(
                                "المفتاح الرئيسي؛ عند إيقافه لن يُقرأ أي إشعار من أي تطبيق.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = captureEnabled, onCheckedChange = onToggleCapture)
                    }
                }
            }

            item {
                Surface(
                    color = semantic.income.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "🔒 لن يقرأ توفير أي إشعار إلا من المصادر التي تضيفها هنا. الإشعارات الأخرى تُتجاهل تماماً، كما تُستبعد رسائل التحقق والإعلانات تلقائياً.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            item {
                Text("مصادرك الموثوقة (${sources.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            if (sources.isEmpty()) {
                item {
                    TawfeerEmptyState(
                        icon = Icons.Rounded.NotificationsOff,
                        title = "لم تُضف أي مصدر بعد",
                        subtitle = "ابدأ بإضافة محفظتك من الاقتراحات بالأسفل أو أضف اسماً وحزمة يدوياً.",
                        actionLabel = "إضافة مصدر يدوياً",
                        onAction = { showCustomDialog = true }
                    )
                }
            } else {
                items(sources, key = { it.id }) { source ->
                    TawfeerCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(source.displayName.ifBlank { source.packageName }, fontWeight = FontWeight.Bold)
                                Text(
                                    listOfNotNull(
                                        source.packageName.takeIf { it.isNotBlank() },
                                        source.keywordList().joinToString("، ").takeIf { it.isNotBlank() }
                                    ).joinToString(" • ").ifBlank { "مطابقة بالاسم" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = source.enabled,
                                    onCheckedChange = { onToggleSource(source.id, it) }
                                )
                                IconButton(onClick = { onRemoveSource(source.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف المصدر")
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 10.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val linkedName = accounts.firstOrNull { it.id == source.linkedAccountId }?.name
                            Text(
                                when {
                                    linkedName != null && source.autoPost -> "تسجيل تلقائي إلى: $linkedName"
                                    linkedName != null -> "الحساب المقترح: $linkedName"
                                    else -> "بلا حساب مرتبط — راجع الإشعارات يدوياً"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (source.autoPost) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { editingSource = source }) {
                                Text("تحديد الحساب")
                            }
                        }
                    }
                }
            }

            item {
                Text("اقتراحات جاهزة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(NotificationCapturePolicy.walletCatalog) { suggestion ->
                val alreadyAdded = sources.any {
                    (suggestion.packageName.isNotBlank() && it.packageName.equals(suggestion.packageName, ignoreCase = true)) ||
                        it.displayName.equals(suggestion.displayName, ignoreCase = true)
                }
                TawfeerCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(suggestion.displayName, fontWeight = FontWeight.SemiBold)
                            Text(
                                suggestion.packageName.ifBlank { suggestion.keywords },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = {
                                onAddSource(
                                    WalletSource(
                                        packageName = suggestion.packageName,
                                        displayName = suggestion.displayName,
                                        keywords = suggestion.keywords
                                    )
                                )
                            },
                            enabled = !alreadyAdded
                        ) {
                            Text(if (alreadyAdded) "مضاف" else "إضافة")
                        }
                    }
                }
            }

            item {
                Text("تطبيقات مثبتة على جهازك", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "أضف تطبيق المحفظة أو البنك مباشرة من قائمة التطبيقات.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                OutlinedTextField(
                    value = searchApps,
                    onValueChange = { searchApps = it },
                    label = { Text("بحث عن تطبيق") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            val filteredApps = installedApps.filter {
                searchApps.isBlank() || it.second.contains(searchApps, ignoreCase = true) || it.first.contains(searchApps, ignoreCase = true)
            }
            items(filteredApps.take(120)) { app ->
                val alreadyAdded = sources.any { it.packageName.equals(app.first, ignoreCase = true) }
                TawfeerCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.second, fontWeight = FontWeight.SemiBold)
                            Text(
                                app.first,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = {
                                onAddSource(
                                    WalletSource(
                                        packageName = app.first,
                                        displayName = app.second,
                                        keywords = ""
                                    )
                                )
                            },
                            enabled = !alreadyAdded
                        ) { Text(if (alreadyAdded) "مضاف" else "إضافة") }
                    }
                }
            }
        }
    }
}
