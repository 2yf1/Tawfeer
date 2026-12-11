package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ExchangeRatesState
import com.example.data.model.ParserRule
import com.example.notifications.TawfeerNotificationPublisher
import com.example.data.model.YerRegion
import com.example.parser.BankSmsParserEngine
import com.example.ui.components.ContextualPermissionDialog
import com.example.ui.components.TawfeerCard
import com.example.ui.theme.LocalTawfeerColors
import com.example.ui.theme.TawfeerPaletteId
import com.example.ui.theme.TawfeerPalettes
import com.example.ui.theme.ThemePreference
import com.example.ui.viewmodel.UiState
import com.example.utils.CurrencyUtils
import com.example.utils.PermissionUtils

@Composable
fun SettingsScreen(
    userEmail: String?,
    userName: String?,
    themePreference: ThemePreference,
    paletteId: TawfeerPaletteId,
    appLockEnabled: Boolean,
    rates: ExchangeRatesState,
    notificationCaptureEnabled: Boolean,
    walletSourcesCount: Int,
    onChangeTheme: (ThemePreference) -> Unit,
    onChangePalette: (TawfeerPaletteId) -> Unit,
    onToggleAppLock: (Boolean, String?) -> Unit,
    onSaveRates: (YerRegion, Double, Double, Double, Double, Double, Double) -> Unit,
    onToggleNotificationCapture: (Boolean) -> Unit,
    onOpenNotificationSources: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenParserEngine: () -> Unit,
    onReplayCoachMarks: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showRatesDialog by remember { mutableStateOf(false) }
    var notificationPermissionGranted by remember {
        mutableStateOf(TawfeerNotificationPublisher.canPostNotifications(context))
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { notificationPermissionGranted = it }

    if (showPinSetupDialog) {
        var pinInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            title = { Text("تعيين رمز قفل (4 أرقام)", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) pinInput = it },
                    label = { Text("رمز PIN من 4 أرقام") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onToggleAppLock(true, pinInput)
                        showPinSetupDialog = false
                    },
                    enabled = pinInput.length == 4
                ) { Text("تفعيل القفل") }
            },
            dismissButton = { TextButton(onClick = { showPinSetupDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showRatesDialog) {
        var region by remember { mutableStateOf(rates.yerRegion) }
        var usdSanaa by remember { mutableStateOf(rates.usdToYerSanaa.toString()) }
        var sarSanaa by remember { mutableStateOf(rates.sarToYerSanaa.toString()) }
        var usdAden by remember { mutableStateOf(rates.usdToYerAden.toString()) }
        var sarAden by remember { mutableStateOf(rates.sarToYerAden.toString()) }
        var gold24 by remember { mutableStateOf(rates.gold24PerGramUsd.toString()) }
        var silver by remember { mutableStateOf(rates.silverPerGramUsd.toString()) }

        AlertDialog(
            onDismissRequest = { showRatesDialog = false },
            title = { Text("إدارة أسعار الصرف والمعادن", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        YerRegion.entries.forEach { r ->
                            FilterChip(selected = region == r, onClick = { region = r }, label = { Text(r.labelAr) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = usdSanaa,
                            onValueChange = { usdSanaa = it },
                            label = { Text("دولار صنعاء") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = sarSanaa,
                            onValueChange = { sarSanaa = it },
                            label = { Text("سعودي صنعاء") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = usdAden,
                            onValueChange = { usdAden = it },
                            label = { Text("دولار عدن") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = sarAden,
                            onValueChange = { sarAden = it },
                            label = { Text("سعودي عدن") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = gold24,
                            onValueChange = { gold24 = it },
                            label = { Text("ذهب 24 ($/جم)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = silver,
                            onValueChange = { silver = it },
                            label = { Text("فضة ($/جم)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveRates(
                        region,
                        usdSanaa.toDoubleOrNull() ?: rates.usdToYerSanaa,
                        sarSanaa.toDoubleOrNull() ?: rates.sarToYerSanaa,
                        usdAden.toDoubleOrNull() ?: rates.usdToYerAden,
                        sarAden.toDoubleOrNull() ?: rates.sarToYerAden,
                        gold24.toDoubleOrNull() ?: rates.gold24PerGramUsd,
                        silver.toDoubleOrNull() ?: rates.silverPerGramUsd
                    )
                    showRatesDialog = false
                }) { Text("حفظ الأسعار") }
            },
            dismissButton = { TextButton(onClick = { showRatesDialog = false }) { Text("إلغاء") } }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "الإعدادات والأمان",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )
        }

        // User Profile Card
        item {
            TawfeerCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(userName?.ifBlank { "مستخدم توفير" } ?: "مستخدم توفير", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (!userEmail.isNullOrBlank()) {
                        Text(userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Theme Mode
        item {
            TawfeerCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("المظهر (الوضع الفاتح والداكن)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemePreference.SYSTEM to "النظام",
                            ThemePreference.LIGHT to "فاتح",
                            ThemePreference.DARK to "داكن"
                        ).forEach { (pref, label) ->
                            FilterChip(
                                selected = themePreference == pref,
                                onClick = { onChangeTheme(pref) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("theme_${pref.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // الهوية البصرية (تُعدّل من ملف BrandPalette.kt)
        item {
            TawfeerCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("الهوية البصرية الموحدة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "هوية Monochromatic Cool باردة وموحدة للوضعين الفاتح والداكن. كل الألوان تُعدَّل من ملف واحد: ui/theme/BrandPalette.kt",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TawfeerPalettes.all.forEach { palette ->
                            FilterChip(
                                selected = paletteId == palette.id,
                                onClick = { onChangePalette(palette.id) },
                                label = { Text(palette.displayName) }
                            )
                        }
                    }
                }
            }
        }

        // الإشعارات والرصد التلقائي
        item {
            TawfeerCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("الرصد التلقائي لإشعارات المحافظ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                if (notificationCaptureEnabled) "مفعّل — يقرأ فقط المصادر الموثوقة التي تحددها" else "متوقف — لن يقرأ أي إشعار",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = notificationCaptureEnabled,
                            onCheckedChange = onToggleNotificationCapture
                        )
                    }
                    Text(
                        "إذن النظام: ${if (PermissionUtils.isNotificationListenerEnabled(context)) "ممنوح" else "غير ممنوح"} • المصادر الموثوقة: $walletSourcesCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "إشعارات الهاتف: ${if (notificationPermissionGranted) "مسموحة" else "غير مسموحة"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenNotificationSources,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("المحافظ والمصادر") }
                        OutlinedButton(
                            onClick = onOpenNotifications,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("مركز الإشعارات") }
                    }
                    if (!PermissionUtils.isNotificationListenerEnabled(context)) {
                        Button(
                            onClick = { PermissionUtils.openNotificationListenerSettings(context) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("منح إذن قراءة الإشعارات") }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationPermissionGranted) {
                        Button(
                            onClick = { notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("السماح بإشعارات الهاتف") }
                    }
                }
            }
        }

        // Security & Biometrics
        item {
            TawfeerCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("قفل التطبيق بالبصمة و PIN", fontWeight = FontWeight.Bold)
                            Text(
                                "حماية فورية عند فتح التطبيق",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = appLockEnabled,
                        onCheckedChange = { enable ->
                            if (enable) showPinSetupDialog = true else onToggleAppLock(false, null)
                        }
                    )
                }
            }
        }

        // Exchange Rates & Parser Engine
        item {
            TawfeerCard(onClick = { showRatesDialog = true }) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("أسعار الصرف (صنعاء / عدن) والذهب", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "المعتمد حالياً: ${rates.yerRegion.labelAr} • ذهب 24: $${rates.gold24PerGramUsd}/جم",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            TawfeerCard(onClick = onOpenParserEngine) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("محرك قراءة البنوك والمحافظ (Sandbox)", fontWeight = FontWeight.Bold)
                            Text(
                                "إدارة الرصد التلقائي واختبار أنماط Regex للرسائل",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        if (PermissionUtils.isNotificationListenerEnabled(context)) "نشط" else "معطل",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onReplayCoachMarks,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("إعادة عرض الجولة الإرشادية بالصفحة الرئيسية")
            }
        }

        item {
            Button(
                onClick = onSignOut,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("تسجيل الخروج")
            }
        }
    }
}

@Composable
fun ParserEngineScreen(
    customParsersState: UiState<List<ParserRule>>,
    onAddParserRule: (ParserRule) -> Unit,
    onToggleParserRule: (String, Boolean) -> Unit,
    onDeleteParserRule: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalTawfeerColors.current
    val customRules = (customParsersState as? UiState.Success)?.data.orEmpty()
    val listenerEnabled = PermissionUtils.isNotificationListenerEnabled(context)

    var showPrePermission by remember { mutableStateOf(false) }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var sandboxText by remember { mutableStateOf(BankSmsParserEngine.builtInProviders.first().sampleSms) }
    var sandboxResult by remember { mutableStateOf<String?>(null) }

    if (showPrePermission) {
        ContextualPermissionDialog(
            title = "تفعيل راصد الإشعارات التلقائي",
            explanation = "لتسجيل عمليات جيب، ون كاش، الكريمي، محفظتي، والبنوك تلقائياً عند وصول الإشعار، دون الحاجة لطلب إذن قراءة الرسائل النصية الحساس.",
            confirmText = "فتح إعدادات الإشعارات",
            onConfirm = {
                showPrePermission = false
                PermissionUtils.openNotificationListenerSettings(context)
            },
            onDismiss = { showPrePermission = false }
        )
    }

    if (showAddRuleDialog) {
        var providerName by remember { mutableStateOf("") }
        var packageName by remember { mutableStateOf("") }
        var regexPattern by remember { mutableStateOf("([0-9,.]+)\\s*ريال") }
        var defaultCurrency by remember { mutableStateOf("YER") }
        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("إضافة قاعدة Regex مخصصة", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = providerName, onValueChange = { providerName = it }, label = { Text("اسم البنك / المحفظة") })
                    OutlinedTextField(value = packageName, onValueChange = { packageName = it }, label = { Text("اسم الحزمة (اختياري مثل com.jaib.app)") })
                    OutlinedTextField(value = regexPattern, onValueChange = { regexPattern = it }, label = { Text("نمط Regex لاستخراج المبلغ") })
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CurrencyUtils.supportedCurrencies.forEach { c ->
                            FilterChip(selected = defaultCurrency == c, onClick = { defaultCurrency = c }, label = { Text(c) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (providerName.isNotBlank() && regexPattern.isNotBlank()) {
                        onAddParserRule(
                            ParserRule(
                                providerName = providerName.trim(),
                                packageName = packageName.trim(),
                                regexPattern = regexPattern.trim(),
                                defaultCurrency = defaultCurrency
                            )
                        )
                        showAddRuleDialog = false
                    }
                }) { Text("حفظ القاعدة") }
            },
            dismissButton = { TextButton(onClick = { showAddRuleDialog = false }) { Text("إلغاء") } }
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
                Text("محرك البنوك والاختبار", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Button(onClick = { showAddRuleDialog = true }, shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("قاعدة")
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Permission Status Card
            item {
                TawfeerCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = if (listenerEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = if (listenerEnabled) semantic.income else semantic.warning
                            )
                            Text(
                                text = if (listenerEnabled) "إذن قراءة الإشعارات مفعّل" else "إذن قراءة الإشعارات غير مفعّل",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "يلتقط الإشعارات الواردة من تطبيقات المحافظ والبنوك ورسائل SMS في شريط الإشعارات ويعالجها 100% محلياً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { showPrePermission = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (listenerEnabled) "مراجعة إعدادات الإشعارات" else "تفعيل الرصد التلقائي الآن")
                        }
                    }
                }
            }

            // Live Regex Sandbox Tester
            item {
                TawfeerCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("مختبر التحليل الفوري (Live Sandbox)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BankSmsParserEngine.builtInProviders.forEach { spec ->
                                FilterChip(
                                    selected = sandboxText == spec.sampleSms,
                                    onClick = { sandboxText = spec.sampleSms },
                                    label = { Text(spec.providerName) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = sandboxText,
                            onValueChange = { sandboxText = it },
                            label = { Text("نص رسالة الاختبار") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val parsed = BankSmsParserEngine.parseText(sandboxText, customRules = customRules)
                                sandboxResult = if (parsed != null) {
                                    "المزود: ${parsed.providerName} | النوع: ${parsed.type.labelAr} | المبلغ: ${CurrencyUtils.formatAmount(parsed.amount, parsed.currency)} | التصنيف: ${parsed.categoryGuess} | التاجر: ${parsed.merchant}"
                                } else {
                                    "لم تتطابق الرسالة مع أي نمط مالي."
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sandbox_test_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("اختبار التحليل الآن")
                        }
                        if (sandboxResult != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = sandboxResult.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Custom Rules List
            if (customRules.isNotEmpty()) {
                item {
                    Text("قواعدك المخصصة (${customRules.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                items(customRules, key = { it.id }) { rule ->
                    TawfeerCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.providerName, fontWeight = FontWeight.Bold)
                                Text(rule.regexPattern, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(checked = rule.enabled, onCheckedChange = { onToggleParserRule(rule.id, it) })
                                IconButton(onClick = { onDeleteParserRule(rule.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف القاعدة")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
