package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.model.ExchangeRatesState
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import com.example.data.model.safeEnum
import com.example.domain.money.MoneyMath
import com.example.ui.components.ContextualPermissionDialog
import com.example.ui.viewmodel.AiParseState
import com.example.utils.CurrencyUtils
import com.example.utils.PermissionUtils
import com.example.utils.ReceiptStorage
import coil.compose.AsyncImage
import java.io.File
import java.util.UUID

private val defaultCategories = listOf(
    "مطاعم وكافيهات", "بقالة وتموينات", "مواصلات ووقود",
    "فواتير واتصالات", "تسوق", "صحة وعلاج", "راتب", "حوالات واردة", "تحويلات", "ديون", "مصاريف عامة"
)

private val entryTransactionTypes = listOf(
    TransactionType.EXPENSE,
    TransactionType.PURCHASE,
    TransactionType.INCOME,
    TransactionType.TRANSFER,
    TransactionType.REFUND,
    TransactionType.DEBT_PAYMENT,
    TransactionType.DEBT_RECEIVABLE,
    TransactionType.DEBT_PAYABLE
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickEntrySheet(
    accounts: List<FinancialAccount>,
    defaultCurrency: String,
    rates: ExchangeRatesState,
    aiParseState: AiParseState,
    editingTransaction: FinancialTransaction? = null,
    onResetAiParse: () -> Unit,
    onParseText: (String, TransactionSource) -> Unit,
    onParseReceipt: (Bitmap) -> Unit,
    onSaveTransaction: (FinancialTransaction) -> Unit,
    onEditTransaction: ((String, FinancialTransaction) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditMode = editingTransaction != null
    var activeMode by remember(editingTransaction?.id) { mutableIntStateOf(0) }

    // Form fields
    var txType by remember(editingTransaction?.id) {
        mutableStateOf(
            editingTransaction?.let { safeEnum(it.type, TransactionType.EXPENSE) } ?: TransactionType.EXPENSE
        )
    }
    var amountText by remember(editingTransaction?.id) {
        mutableStateOf(
            editingTransaction?.let {
                MoneyMath.minorUnitsToBigDecimal(it.effectiveAmountMinor(), it.currency)
                    .stripTrailingZeros()
                    .toPlainString()
            }.orEmpty()
        )
    }
    var selectedCurrency by remember(editingTransaction?.id) {
        mutableStateOf(editingTransaction?.currency ?: defaultCurrency)
    }
    var selectedAccountId by remember(accounts, editingTransaction?.id) {
        mutableStateOf(editingTransaction?.accountId ?: accounts.firstOrNull()?.id.orEmpty())
    }
    var selectedTargetAccountId by remember(accounts, editingTransaction?.id) {
        mutableStateOf(
            editingTransaction?.targetAccountId
                ?: accounts.firstOrNull { it.id != selectedAccountId }?.id.orEmpty()
        )
    }
    var targetAmountOverrideText by remember(editingTransaction?.id) {
        mutableStateOf(
            if (editingTransaction?.targetAmountMinor != null &&
                editingTransaction.targetCurrency != null &&
                !editingTransaction.targetCurrency.equals(editingTransaction.currency, ignoreCase = true)
            ) {
                MoneyMath.minorUnitsToBigDecimal(
                    editingTransaction.targetAmountMinor,
                    editingTransaction.targetCurrency
                ).stripTrailingZeros().toPlainString()
            } else ""
        )
    }
    var selectedCategory by remember(editingTransaction?.id) {
        mutableStateOf(editingTransaction?.category ?: "مطاعم وكافيهات")
    }
    var merchant by remember(editingTransaction?.id) {
        mutableStateOf(editingTransaction?.merchant.orEmpty())
    }
    var note by remember(editingTransaction?.id) {
        mutableStateOf(editingTransaction?.note.orEmpty())
    }
    var activeSource by remember(editingTransaction?.id) {
        mutableStateOf(
            editingTransaction?.let { safeEnum(it.source, TransactionSource.MANUAL) } ?: TransactionSource.MANUAL
        )
    }
    // صورة الفاتورة تُحفظ في أرشيف التطبيق فور اختيارها، وتبقى مرجعاً دائماً للعملية.
    var receiptPath by remember(editingTransaction?.id) {
        mutableStateOf(editingTransaction?.attachmentRef.orEmpty())
    }

    // Voice & Clipboard & Permission states
    var voiceInputText by remember { mutableStateOf("") }
    var smsInputText by remember { mutableStateOf("") }
    var isListeningVoice by remember { mutableStateOf(false) }
    var showMicPrePermission by remember { mutableStateOf(false) }
    var showCameraPrePermission by remember { mutableStateOf(false) }
    var tempPhotoUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(aiParseState) {
        if (aiParseState is AiParseState.Ready && !isEditMode) {
            val c = aiParseState.candidate
            txType = c.type
            amountText = if (c.amount % 1.0 == 0.0) c.amount.toLong().toString() else c.amount.toString()
            selectedCurrency = c.currency
            selectedCategory = c.categoryGuess
            merchant = c.merchant
            note = c.rawText.take(160)
            activeSource = c.source
            val matchedAcc = accounts.firstOrNull {
                it.name.contains(c.providerName, ignoreCase = true) ||
                    c.providerName.contains(it.provider, ignoreCase = true)
            }
            if (matchedAcc != null) selectedAccountId = matchedAcc.id
            activeMode = 0
        }
    }

    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }
    DisposableEffect(Unit) {
        onDispose { speechRecognizer?.destroy() }
    }

    fun startVoiceListening() {
        val sr = speechRecognizer ?: return
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { isListeningVoice = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isListeningVoice = false }
            override fun onError(error: Int) { isListeningVoice = false }
            override fun onResults(results: Bundle?) {
                isListeningVoice = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    voiceInputText = spoken
                    onParseText(spoken, TransactionSource.VOICE)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-YE")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        sr.startListening(intent)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceListening()
    }

    fun loadBitmapFromUri(uri: Uri): Bitmap? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(src)
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
        }.getOrNull()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            loadBitmapFromUri(it)?.let { bitmap ->
                ReceiptStorage.saveReceipt(context, bitmap)?.let { saved ->
                    receiptPath = ReceiptStorage.appendRef(receiptPath, saved)
                }
                onParseReceipt(bitmap)
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            tempPhotoUri?.let {
                loadBitmapFromUri(it)?.let { bitmap ->
                    ReceiptStorage.saveReceipt(context, bitmap)?.let { saved ->
                        receiptPath = ReceiptStorage.appendRef(receiptPath, saved)
                    }
                    onParseReceipt(bitmap)
                }
            }
        }
    }

    fun launchCameraCapture() {
        val photoFile = File(context.cacheDir, "receipt_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
        tempPhotoUri = uri
        cameraLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCameraCapture()
    }

    if (showMicPrePermission) {
        ContextualPermissionDialog(
            title = "إذن الميكروفون للإدخال الصوتي",
            explanation = "نحتاج إلى الميكروفون للاستماع إلى كلامك باللهجة اليمنية أو العربية وتحويله فوراً إلى عملية مالية.",
            onConfirm = {
                showMicPrePermission = false
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onDismiss = { showMicPrePermission = false }
        )
    }

    if (showCameraPrePermission) {
        ContextualPermissionDialog(
            title = "إذن الكاميرا لمسح الفواتير",
            explanation = "نحتاج إلى الكاميرا لتصوير إيصالات الشراء واستخراج المبلغ واسم المتجر تلقائياً عبر الذكاء الاصطناعي.",
            onConfirm = {
                showCameraPrePermission = false
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onDismiss = { showCameraPrePermission = false }
        )
    }

    ModalBottomSheet(
        onDismissRequest = {
            onResetAiParse()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (isEditMode) "تعديل العملية (حفظ قيد جديد)" else "تسجيل عملية جديدة",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )

            if (!isEditMode) {
                TabRow(selectedTabIndex = activeMode) {
                    ModeTab("يدوي", Icons.Rounded.Edit, activeMode == 0) { activeMode = 0 }
                    ModeTab("صوت", Icons.Rounded.Mic, activeMode == 1) { activeMode = 1 }
                    ModeTab("فاتورة", Icons.Rounded.CameraAlt, activeMode == 2) { activeMode = 2 }
                    ModeTab("رسالة", Icons.Rounded.ContentPaste, activeMode == 3) { activeMode = 3 }
                }
            }

            if (aiParseState is AiParseState.Loading) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text("جاري التحليل الذكي وتعبئة الحقول...")
                    }
                }
            } else if (aiParseState is AiParseState.Error) {
                Surface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = aiParseState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            when (activeMode) {
                0 -> {
                    // Transaction type chips in horizontal scroll (supports all v2 types cleanly)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        entryTransactionTypes.forEach { t ->
                            FilterChip(
                                selected = txType == t,
                                onClick = { txType = t },
                                label = { Text(t.labelAr) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("المبلغ ($selectedCurrency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_amount_input")
                    )

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(500L, 1000L, 3000L, 5000L, 10000L).forEach { delta ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val currMinor = MoneyMath.parseToMinorUnits(amountText, selectedCurrency) ?: 0L
                                    val addMinor = MoneyMath.parseToMinorUnits(delta.toString(), selectedCurrency) ?: 0L
                                    val sumMinor = currMinor + addMinor
                                    amountText = MoneyMath.minorUnitsToBigDecimal(sumMinor, selectedCurrency)
                                        .stripTrailingZeros()
                                        .toPlainString()
                                },
                                label = { Text("+$delta") }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CurrencyUtils.supportedCurrencies.forEach { cur ->
                            FilterChip(
                                selected = selectedCurrency == cur,
                                onClick = { selectedCurrency = cur },
                                label = { Text("$cur (${CurrencyUtils.currencySymbol(cur)})") }
                            )
                        }
                    }

                    if (accounts.isNotEmpty()) {
                        Text(
                            if (txType == TransactionType.TRANSFER) "من حساب:" else "الحساب / المحفظة:",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            accounts.forEach { acc ->
                                FilterChip(
                                    selected = selectedAccountId == acc.id,
                                    onClick = {
                                        selectedAccountId = acc.id
                                        if (txType != TransactionType.TRANSFER) {
                                            selectedCurrency = acc.currency
                                        }
                                    },
                                    label = { Text("${acc.name} (${acc.currency})") }
                                )
                            }
                        }
                    }

                    val parsedAmountMinor = MoneyMath.parseToMinorUnits(amountText, selectedCurrency) ?: 0L
                    val targetAccount = accounts.firstOrNull { it.id == selectedTargetAccountId }

                    if (txType == TransactionType.TRANSFER && accounts.size > 1) {
                        Text("إلى حساب:", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            accounts.filter { it.id != selectedAccountId }.forEach { acc ->
                                FilterChip(
                                    selected = selectedTargetAccountId == acc.id,
                                    onClick = { selectedTargetAccountId = acc.id },
                                    label = { Text("${acc.name} (${acc.currency})") }
                                )
                            }
                        }

                        if (targetAccount != null && !targetAccount.currency.equals(selectedCurrency, ignoreCase = true)) {
                            val suggestedTargetMinor = MoneyMath.convertMinorUnits(
                                amountMinor = parsedAmountMinor,
                                fromCurrency = selectedCurrency,
                                toCurrency = targetAccount.currency,
                                rates = rates
                            )
                            val suggestedText = MoneyMath.formatMinorUnits(suggestedTargetMinor, targetAccount.currency)
                            OutlinedTextField(
                                value = targetAmountOverrideText,
                                onValueChange = { targetAmountOverrideText = it },
                                label = { Text("المبلغ المستلم في ${targetAccount.name} (${targetAccount.currency})") },
                                placeholder = { Text("الافتراضي حسب الصرف: $suggestedText") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Text("التصنيف:", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        defaultCategories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = merchant,
                        onValueChange = { merchant = it },
                        label = { Text("التاجر / الجهة (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("ملاحظة (اختياري)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    val transferTargetValid = txType != TransactionType.TRANSFER ||
                        (selectedTargetAccountId.isNotBlank() && selectedTargetAccountId != selectedAccountId)

                    Button(
                        onClick = {
                            val acc = accounts.firstOrNull { it.id == selectedAccountId }
                            val explicitTargetMinor = if (txType == TransactionType.TRANSFER && targetAccount != null) {
                                MoneyMath.parseToMinorUnits(targetAmountOverrideText, targetAccount.currency)
                                    ?: MoneyMath.convertMinorUnits(
                                        amountMinor = parsedAmountMinor,
                                        fromCurrency = selectedCurrency,
                                        toCurrency = targetAccount.currency,
                                        rates = rates
                                    )
                            } else null

                            val tx = FinancialTransaction(
                                accountId = selectedAccountId,
                                targetAccountId = if (txType == TransactionType.TRANSFER) {
                                    selectedTargetAccountId.takeIf { it.isNotBlank() }
                                } else null,
                                type = txType.name,
                                amount = MoneyMath.minorUnitsToDouble(parsedAmountMinor, selectedCurrency),
                                amountMinor = parsedAmountMinor,
                                targetAmountMinor = explicitTargetMinor,
                                targetCurrency = if (txType == TransactionType.TRANSFER) targetAccount?.currency else null,
                                currency = selectedCurrency,
                                category = selectedCategory,
                                merchant = merchant.trim(),
                                note = note.trim(),
                                source = activeSource.name,
                                providerName = acc?.name ?: "نقدي",
                                attachmentRef = receiptPath.takeIf { it.isNotBlank() },
                                idempotencyKey = UUID.randomUUID().toString(),
                                occurredAtMillis = editingTransaction?.occurredAtMillis ?: System.currentTimeMillis()
                            )

                            if (editingTransaction != null && onEditTransaction != null) {
                                onEditTransaction(editingTransaction.id, tx)
                            } else {
                                onSaveTransaction(tx)
                            }
                            onResetAiParse()
                            onDismiss()
                        },
                        enabled = parsedAmountMinor > 0L && selectedAccountId.isNotBlank() && transferTargetValid,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_transaction_button")
                    ) {
                        Text(
                            if (isEditMode) "حفظ التعديل بالقيد المحاسبي" else "حفظ العملية",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                1 -> {
                    Text(
                        text = "تحدث باللهجة اليمنية أو العربية (مثال: صرفت 3500 ريال يمني غداء من محفظة جيب)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (speechRecognizer != null) {
                        Button(
                            onClick = {
                                if (isListeningVoice) {
                                    speechRecognizer.stopListening()
                                    isListeningVoice = false
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) startVoiceListening() else showMicPrePermission = true
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Icon(
                                imageVector = if (isListeningVoice) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isListeningVoice) "إيقاف الاستماع" else "ابدأ التحدث بالميكروفون")
                        }
                    }

                    OutlinedTextField(
                        value = voiceInputText,
                        onValueChange = { voiceInputText = it },
                        label = { Text("أو اكتب جملتك هنا للتحليل الذكي") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onParseText(voiceInputText, TransactionSource.VOICE) },
                        enabled = voiceInputText.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تحليل وتعبئة الحقول بالذكاء الاصطناعي")
                    }
                }

                2 -> {
                    Text(
                        text = "التقط صورة للفاتورة أو اختر صورة من المعرض ليقوم توفير بقراءة المبلغ والمتجر تلقائياً.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) launchCameraCapture() else showCameraPrePermission = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تصوير فاتورة")
                        }
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("اختيار صورة")
                        }
                    }
                    if (receiptPath.isNotBlank()) {
                        Text(
                            "✅ تم حفظ ${ReceiptStorage.refs(receiptPath).size} صورة للفاتورة في أرشيف توفير وستُربط بهذه العملية. يمكنك إضافة المزيد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        ReceiptStorage.refs(receiptPath).take(3).forEach { path ->
                            AsyncImage(
                                model = File(path),
                                contentDescription = "صورة الفاتورة المحفوظة",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                    }
                }

                3 -> {
                    Text(
                        text = "الصق رسالة البنك أو المحفظة (جيب، ون كاش، الكريمي...) ليتم تحليلها محلياً فوراً.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            val clip = PermissionUtils.readClipboardText(context)
                            if (!clip.isNullOrBlank()) {
                                smsInputText = clip
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("جلب من الحافظة")
                    }
                    OutlinedTextField(
                        value = smsInputText,
                        onValueChange = { smsInputText = it },
                        label = { Text("نص رسالة البنك أو الإشعار") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onParseText(smsInputText, TransactionSource.CLIPBOARD) },
                        enabled = smsInputText.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تحليل الرسالة فوراً")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ModeTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Tab(
        selected = selected,
        onClick = onClick,
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(16.dp))
                Text(text = label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    )
}
