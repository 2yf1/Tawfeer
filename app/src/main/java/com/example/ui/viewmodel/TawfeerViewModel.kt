package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.MigrationOutcome
import com.example.data.firebase.TawfeerAiService
import com.example.data.firebase.TawfeerRepository
import com.example.data.local.NotificationInboxStore
import com.example.data.local.NotificationSettingsStore
import com.example.data.model.Budget
import com.example.data.model.ChatMessage
import com.example.data.model.DebtRecord
import com.example.data.model.DetectedNotificationEvent
import com.example.data.model.ExchangeRatesState
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.JamiyaRecord
import com.example.data.model.LedgerEntry
import com.example.data.model.NotificationReviewStatus
import com.example.data.model.ParsedTransactionCandidate
import com.example.data.model.ParserRule
import com.example.data.model.PreciousAsset
import com.example.data.model.SavingsGoal
import com.example.data.model.SharedJamiya
import com.example.data.model.SharedJamiyaMember
import com.example.data.model.StoredNotification
import com.example.data.model.TransactionAuditLog
import com.example.data.model.TransactionSource
import com.example.data.model.UserProfile
import com.example.data.model.WalletSource
import com.example.data.model.YerRegion
import com.example.data.prefs.TawfeerPreferences
import com.example.domain.ai.CopilotScope
import com.example.domain.ai.CopilotScopeGuard
import com.example.domain.ledger.AccountIntegrityResult
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.money.MoneyMath
import com.example.parser.AutoTransactionBus
import com.example.parser.BankSmsParserEngine
import com.example.ui.theme.TawfeerPaletteId
import com.example.ui.theme.ThemePreference
import com.example.utils.CurrencyUtils
import com.example.utils.ExportUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiParseState {
    data object Idle : AiParseState
    data object Loading : AiParseState
    data class Ready(val candidate: ParsedTransactionCandidate) : AiParseState
    data class Error(val message: String) : AiParseState
}

class TawfeerViewModel(
    private val repository: TawfeerRepository,
    private val aiService: TawfeerAiService,
    private val prefs: TawfeerPreferences,
    private val currentUserId: String,
    private val inboxStore: NotificationInboxStore,
    private val notificationSettings: NotificationSettingsStore
) : ViewModel() {

    private val currentEmail: String =
        Firebase.auth.currentUser?.email?.trim()?.lowercase().orEmpty()

    private fun <T> Flow<T>.toSafeUiState(errorFallback: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, errorFallback, root)
                emit(UiState.Error(root.localizedMessage ?: errorFallback))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val ledgerCoordinator = LedgerCoordinator(
        repository = repository,
        currentUserId = currentUserId,
        scope = viewModelScope,
        onBanner = { msg -> _statusBanner.value = msg }
    )

    private val modulesCoordinator = ModulesCoordinator(
        repository = repository,
        scope = viewModelScope,
        onBanner = { msg -> _statusBanner.value = msg }
    )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeProfile(currentUserId).toSafeUiState("تعذر تحميل الملف الشخصي")

    val accountsState: StateFlow<UiState<List<FinancialAccount>>> =
        repository.observeAccounts(currentUserId).toSafeUiState("تعذر تحميل الحسابات والمحافظ")

    val transactionsState: StateFlow<UiState<List<FinancialTransaction>>> =
        repository.observeTransactions(currentUserId).toSafeUiState("تعذر تحميل سجل العمليات")

    val ledgerEntriesState: StateFlow<UiState<List<LedgerEntry>>> =
        repository.observeLedgerEntries(currentUserId).toSafeUiState("تعذر تحميل قيود الدفتر")

    val auditLogsState: StateFlow<UiState<List<TransactionAuditLog>>> =
        repository.observeAuditLogs(currentUserId).toSafeUiState("تعذر تحميل سجل التعديلات")

    val budgetsState: StateFlow<UiState<List<Budget>>> =
        repository.observeBudgets(currentUserId).toSafeUiState("تعذر تحميل الميزانيات")

    val goalsState: StateFlow<UiState<List<SavingsGoal>>> =
        repository.observeGoals(currentUserId).toSafeUiState("تعذر تحميل أهداف الادخار")

    val debtsState: StateFlow<UiState<List<DebtRecord>>> =
        repository.observeDebts(currentUserId).toSafeUiState("تعذر تحميل السلف والديون")

    val jamiyasState: StateFlow<UiState<List<JamiyaRecord>>> =
        repository.observeJamiyas(currentUserId).toSafeUiState("تعذر تحميل الجمعيات")

    val assetsState: StateFlow<UiState<List<PreciousAsset>>> =
        repository.observeAssets(currentUserId).toSafeUiState("تعذر تحميل أصول الذهب والفضة")

    val customParsersState: StateFlow<UiState<List<ParserRule>>> =
        repository.observeCustomParsers(currentUserId).toSafeUiState("تعذر تحميل قواعد التحليل")

    val pendingNotifications: StateFlow<List<DetectedNotificationEvent>> =
        AutoTransactionBus.pendingEvents

    /** كل الإشعارات المحفوظة (جديدة، معتمدة، مستبعدة) مع تاريخها ووقتها. */
    val notificationInbox: StateFlow<List<StoredNotification>> = inboxStore.notifications
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    /** المصادر الموثوقة التي حددها المستخدم. */
    val walletSources: StateFlow<List<WalletSource>> = notificationSettings.sources
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    /** مفتاح الرصد التلقائي (موجود في الإعدادات فقط). */
    val notificationCaptureEnabled: StateFlow<Boolean> = notificationSettings.enabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val sharedJamiyasState: StateFlow<UiState<List<SharedJamiya>>> =
        repository.observeSharedJamiyas(currentEmail)
            .toSafeUiState("تعذر تحميل الجمعيات المشتركة")

    val paletteId: StateFlow<TawfeerPaletteId> = prefs.paletteId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), TawfeerPaletteId.BANKING_NAVY)

    val integrityResults: StateFlow<List<AccountIntegrityResult>> =
        ledgerCoordinator.integrityResults

    val migrationOutcome: StateFlow<MigrationOutcome?> =
        ledgerCoordinator.migrationOutcome

    val themePreference: StateFlow<ThemePreference> = prefs.themePreference
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ThemePreference.SYSTEM)

    val exchangeRates: StateFlow<ExchangeRatesState> = prefs.exchangeRates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ExchangeRatesState())

    val displayCurrency: StateFlow<String> = prefs.displayCurrency
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "YER")

    val coachMarksSeen: StateFlow<Boolean> = prefs.coachMarksSeen
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    private val _aiParseState = MutableStateFlow<AiParseState>(AiParseState.Idle)
    val aiParseState: StateFlow<AiParseState> = _aiParseState.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        listOf(
            ChatMessage(
                id = "welcome",
                isUser = false,
                text = "أهلاً بك في مساعد «اسأل توفير» الذكي! يمكنك سؤالي عن مصروفاتك، توقع رصيدك، أو إخباري بتسجيل عملية مثل: \"صرفت 3500 ريال يمني غداء من جيب\"."
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isCopilotStreaming = MutableStateFlow(false)
    val isCopilotStreaming: StateFlow<Boolean> = _isCopilotStreaming.asStateFlow()

    init {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            val result = repository.ensureUserProfileAndStarterAccounts(
                displayName = user?.displayName ?: "مستخدم توفير",
                email = user?.email
            )
            result.onSuccess {
                val initRates = prefs.exchangeRates.first()
                val initCur = prefs.displayCurrency.first()
                ledgerCoordinator.runStartupMigration(initRates, initCur)
            }.onFailure {
                Log.w(TAG, "Profile initialization notice: ${it.message}")
            }
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun resetAiParse() {
        _aiParseState.value = AiParseState.Idle
    }

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch { prefs.setThemePreference(theme) }
    }

    fun setPaletteId(paletteId: TawfeerPaletteId) {
        viewModelScope.launch {
            prefs.setPaletteId(paletteId)
            _statusBanner.value = "تم تطبيق الهوية البصرية: ${paletteId.labelAr}"
        }
    }

    // --- مركز الإشعارات والمصادر الموثوقة ---
    fun setNotificationCaptureEnabled(enabled: Boolean) {
        viewModelScope.launch {
            notificationSettings.setEnabled(enabled)
            _statusBanner.value = if (enabled) "تم تشغيل الرصد التلقائي" else "تم إيقاف الرصد التلقائي"
        }
    }

    fun addWalletSource(source: WalletSource) {
        viewModelScope.launch {
            notificationSettings.upsertSource(source)
            _statusBanner.value = "تمت إضافة المصدر: ${source.displayName}"
        }
    }

    fun updateWalletSource(source: WalletSource) {
        viewModelScope.launch {
            notificationSettings.upsertSource(source)
            _statusBanner.value = "تم تحديث إعدادات المصدر: ${source.displayName}"
        }
    }

    fun removeWalletSource(sourceId: String) {
        viewModelScope.launch { notificationSettings.removeSource(sourceId) }
    }

    fun toggleWalletSource(sourceId: String, enabled: Boolean) {
        viewModelScope.launch { notificationSettings.toggleSource(sourceId, enabled) }
    }

    fun approveNotification(item: StoredNotification, accountId: String) {
        if (accountId.isBlank()) {
            _statusBanner.value = "يرجى اختيار الحساب أو المحفظة أولاً"
            return
        }
        viewModelScope.launch {
            val amountMinor = MoneyMath.doubleToMinorUnits(item.amount, item.currency)
            val tx = FinancialTransaction(
                userId = currentUserId,
                accountId = accountId,
                type = item.type,
                amount = item.amount,
                amountMinor = amountMinor,
                currency = item.currency,
                category = item.category,
                merchant = item.merchant,
                note = item.body.take(200),
                source = TransactionSource.AUTO_NOTIFICATION.name,
                providerName = item.providerName,
                idempotencyKey = "notif_${item.id}",
                occurredAtMillis = item.postedAtMillis
            )
            repository.postLedgerTransaction(tx, exchangeRates.value, displayCurrency.value)
                .onSuccess { transactionId ->
                    inboxStore.updateStatus(
                        id = item.id,
                        status = NotificationReviewStatus.APPROVED,
                        accountId = accountId,
                        transactionId = transactionId
                    )
                    _statusBanner.value = "تم اعتماد العملية وتسجيلها في الدفتر"
                }
                .onFailure {
                    _statusBanner.value = it.localizedMessage ?: "تعذر اعتماد العملية"
                }
        }
    }

    fun rejectNotification(item: StoredNotification) {
        viewModelScope.launch {
            inboxStore.updateStatus(item.id, NotificationReviewStatus.REJECTED)
            _statusBanner.value = "تم استبعاد الإشعار (يمكن التراجع عنه في أي وقت)"
        }
    }

    /**
     * إعادة فتح قرار سابق: إن كانت العملية قد سُجلت تُلغى بقيد عكسي،
     * ثم يرجع الإشعار إلى «بانتظار المراجعة» ليتم اختيار حساب آخر أو رفضه.
     */
    fun reopenNotification(item: StoredNotification) {
        viewModelScope.launch {
            if (item.transactionId.isNotBlank()) {
                val cached = (transactionsState.value as? UiState.Success)?.data
                    ?.firstOrNull { it.id == item.transactionId }
                val tx = cached ?: repository.getTransactionById(item.transactionId)
                if (tx != null) {
                    repository.voidTransaction(tx, "إعادة فتح قرار الإشعار")
                }
            }
            inboxStore.updateStatus(
                id = item.id,
                status = NotificationReviewStatus.PENDING,
                clearTransactionId = true
            )
            _statusBanner.value = "أصبح الإشعار قابلاً للمراجعة من جديد"
        }
    }

    fun deleteNotification(itemId: String) {
        viewModelScope.launch { inboxStore.remove(itemId) }
    }

    fun clearResolvedNotifications() {
        viewModelScope.launch {
            inboxStore.removeResolved()
            _statusBanner.value = "تم حذف الإشعارات المعتمدة والمستبعدة"
        }
    }

    fun clearAllNotifications() {
        viewModelScope.launch { inboxStore.clearAll() }
    }

    fun suggestAccountForNotification(item: StoredNotification): String {
        val accounts = (accountsState.value as? UiState.Success)?.data.orEmpty()
        val linked = walletSources.value.firstOrNull { source ->
            source.linkedAccountId.isNotBlank() &&
                (source.packageName.equals(item.packageName, ignoreCase = true) ||
                    item.appLabel.equals(source.displayName, ignoreCase = true))
        }?.linkedAccountId
        if (!linked.isNullOrBlank() && accounts.any { it.id == linked }) return linked

        if (item.accountId.isNotBlank() && accounts.any { it.id == item.accountId }) return item.accountId
        val provider = item.providerName.substringBefore(" ").trim()
        return accounts.firstOrNull {
            it.name.contains(provider, ignoreCase = true) ||
                it.provider.contains(provider, ignoreCase = true) ||
                provider.contains(it.name, ignoreCase = true)
        }?.id ?: accounts.firstOrNull()?.id.orEmpty()
    }

    fun setDisplayCurrency(currency: String) {
        viewModelScope.launch { prefs.setDisplayCurrency(currency) }
    }

    fun markCoachMarksSeen() {
        viewModelScope.launch { prefs.setCoachMarksSeen(true) }
    }

    fun replayCoachMarks() {
        viewModelScope.launch { prefs.setCoachMarksSeen(false) }
    }

    fun updateExchangeRates(
        yerRegion: YerRegion,
        usdToYerSanaa: Double,
        sarToYerSanaa: Double,
        usdToYerAden: Double,
        sarToYerAden: Double,
        gold24Usd: Double,
        silverUsd: Double
    ) {
        viewModelScope.launch {
            prefs.updateRates(
                yerRegion = yerRegion,
                usdToYerSanaa = usdToYerSanaa,
                sarToYerSanaa = sarToYerSanaa,
                usdToYerAden = usdToYerAden,
                sarToYerAden = sarToYerAden,
                gold24Usd = gold24Usd,
                silverUsd = silverUsd
            )
            repository.updateProfilePreferences(yerRegion = yerRegion)
            _statusBanner.value = "تم تحديث أسعار الصرف والمعادن"
        }
    }

    // --- Ledger & Account Actions ---
    fun addAccount(account: FinancialAccount) = ledgerCoordinator.addAccount(account)

    fun deleteAccount(accountId: String) = ledgerCoordinator.deleteAccount(accountId)

    fun addTransaction(tx: FinancialTransaction) =
        ledgerCoordinator.postTransaction(tx, exchangeRates.value, displayCurrency.value)

    fun editTransaction(originalTxId: String, updatedTx: FinancialTransaction, reason: String = "تعديل العملية") =
        ledgerCoordinator.editTransaction(originalTxId, updatedTx, exchangeRates.value, displayCurrency.value, reason)

    fun voidTransaction(tx: FinancialTransaction, reason: String = "إلغاء يدوي") =
        ledgerCoordinator.voidTransaction(tx, reason)

    fun refundTransaction(originalTx: FinancialTransaction, refundAmountMinor: Long, reason: String = "استرداد مبلغ") =
        ledgerCoordinator.refundTransaction(originalTx, refundAmountMinor, exchangeRates.value, displayCurrency.value, reason)

    fun adjustAccountBalance(account: FinancialAccount, targetBalanceMinor: Long, reason: String) =
        ledgerCoordinator.adjustAccountBalance(account, targetBalanceMinor, reason, exchangeRates.value, displayCurrency.value)

    fun verifyLedgerIntegrity() = ledgerCoordinator.verifyIntegrity(silent = false)

    fun confirmDetectedNotification(event: DetectedNotificationEvent, accountId: String) =
        ledgerCoordinator.confirmDetectedNotification(event, accountId, exchangeRates.value, displayCurrency.value)

    fun dismissDetectedNotification(eventId: String) {
        AutoTransactionBus.dismiss(eventId)
    }

    // --- Parsing & AI Copilot ---
    fun parseTextWithLocalAndAi(text: String, source: TransactionSource) {
        viewModelScope.launch {
            _aiParseState.value = AiParseState.Loading
            val rules = (customParsersState.value as? UiState.Success)?.data.orEmpty()
            val localMatch = if (source == TransactionSource.CLIPBOARD || source == TransactionSource.AUTO_NOTIFICATION) {
                BankSmsParserEngine.parseText(text, customRules = rules, source = source)
            } else null

            if (localMatch != null) {
                _aiParseState.value = AiParseState.Ready(localMatch)
                return@launch
            }

            val aiResult = aiService.parseNaturalTextTransaction(text, source)
            aiResult.onSuccess { candidate ->
                _aiParseState.value = AiParseState.Ready(candidate)
            }.onFailure { err ->
                val offlineFallback = BankSmsParserEngine.parseText(text, customRules = rules, source = source)
                if (offlineFallback != null) {
                    _aiParseState.value = AiParseState.Ready(offlineFallback)
                } else {
                    _aiParseState.value = AiParseState.Error(err.localizedMessage ?: "تعذر تحليل النص")
                }
            }
        }
    }

    fun parseReceiptImage(bitmap: Bitmap) {
        viewModelScope.launch {
            _aiParseState.value = AiParseState.Loading
            aiService.parseReceiptImage(bitmap)
                .onSuccess { candidate ->
                    _aiParseState.value = AiParseState.Ready(candidate)
                }
                .onFailure { err ->
                    _aiParseState.value = AiParseState.Error(err.localizedMessage ?: "تعذر مسح الفاتورة")
                }
        }
    }

    // --- Modules Delegation ---
    fun addBudget(budget: Budget) = modulesCoordinator.addBudget(budget)
    fun deleteBudget(id: String) = modulesCoordinator.deleteBudget(id)
    fun addGoal(goal: SavingsGoal) = modulesCoordinator.addGoal(goal)
    fun contributeToGoal(goalId: String, amount: Double) = modulesCoordinator.contributeToGoal(goalId, amount)
    fun deleteGoal(id: String) = modulesCoordinator.deleteGoal(id)
    fun addDebt(debt: DebtRecord) = modulesCoordinator.addDebt(debt)
    fun recordDebtPayment(debt: DebtRecord, payment: Double) = modulesCoordinator.recordDebtPayment(debt, payment)
    fun deleteDebt(id: String) = modulesCoordinator.deleteDebt(id)
    fun addJamiya(jamiya: JamiyaRecord) = modulesCoordinator.addJamiya(jamiya)
    fun advanceJamiyaMonth(jamiya: JamiyaRecord, markPayout: Boolean? = null) =
        modulesCoordinator.advanceJamiyaMonth(jamiya, markPayout)
    fun deleteJamiya(id: String) = modulesCoordinator.deleteJamiya(id)
    fun addAsset(asset: PreciousAsset) = modulesCoordinator.addAsset(asset)
    fun deleteAsset(id: String) = modulesCoordinator.deleteAsset(id)
    fun addParserRule(rule: ParserRule) = modulesCoordinator.addParserRule(rule)
    fun toggleParserRule(ruleId: String, enabled: Boolean) = modulesCoordinator.toggleParserRule(ruleId, enabled)
    fun deleteParserRule(ruleId: String) = modulesCoordinator.deleteParserRule(ruleId)

    // --- الجمعيات المشتركة بين المستخدمين ---
    fun sharedJamiyaMembers(jamiyaId: String): Flow<List<SharedJamiyaMember>> =
        repository.observeSharedJamiyaMembers(jamiyaId)

    fun createSharedJamiya(jamiya: SharedJamiya, members: List<SharedJamiyaMember>) =
        modulesCoordinator.createSharedJamiya(jamiya, members)

    fun addSharedJamiyaMember(jamiyaId: String, member: SharedJamiyaMember) =
        modulesCoordinator.addSharedJamiyaMember(jamiyaId, member)

    fun removeSharedJamiyaMember(jamiyaId: String, member: SharedJamiyaMember) =
        modulesCoordinator.removeSharedJamiyaMember(jamiyaId, member)

    fun markSharedJamiyaMemberPaid(jamiyaId: String, member: SharedJamiyaMember) =
        modulesCoordinator.markSharedJamiyaMemberPaid(jamiyaId, member)

    fun setSharedJamiyaPayout(jamiyaId: String, member: SharedJamiyaMember, received: Boolean) =
        modulesCoordinator.setSharedJamiyaPayout(jamiyaId, member, received)

    fun deleteSharedJamiya(jamiyaId: String) = modulesCoordinator.deleteSharedJamiya(jamiyaId)

    fun sendCopilotMessage(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank() || _isCopilotStreaming.value) return

        val scope = CopilotScopeGuard.classify(trimmed)
        val userMsg = ChatMessage(id = "u_${System.currentTimeMillis()}", isUser = true, text = trimmed)

        if (scope == CopilotScope.OUT_OF_SCOPE) {
            _chatMessages.update {
                it + userMsg + ChatMessage(
                    id = "b_${System.currentTimeMillis() + 1}",
                    isUser = false,
                    text = CopilotScopeGuard.REFUSAL_MESSAGE
                )
            }
            return
        }
        if (scope == CopilotScope.GREETING) {
            _chatMessages.update {
                it + userMsg + ChatMessage(
                    id = "b_${System.currentTimeMillis() + 1}",
                    isUser = false,
                    text = CopilotScopeGuard.greetingResponse()
                )
            }
            return
        }

        val botId = "b_${System.currentTimeMillis() + 1}"
        _chatMessages.update { it + userMsg + ChatMessage(id = botId, isUser = false, text = "...") }
        _isCopilotStreaming.value = true

        viewModelScope.launch {
            try {
                val summary = buildPrivacySafeFinancialSummary()
                val txCandidate = BankSmsParserEngine.parseText(
                    rawText = trimmed,
                    source = TransactionSource.AI_CHAT
                )

                aiService.streamFinancialCopilot(trimmed, summary).collect { streamed ->
                    _chatMessages.update { list ->
                        list.map { msg ->
                            if (msg.id == botId) msg.copy(text = streamed, suggestedTransaction = txCandidate)
                            else msg
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Copilot error", e)
                _chatMessages.update { list ->
                    list.map { msg ->
                        if (msg.id == botId) {
                            msg.copy(text = "تعذر الاتصال بالمساعد الذكي: ${e.localizedMessage ?: "تحقق من الشبكة وحاول مجدداً"}")
                        } else msg
                    }
                }
            } finally {
                _isCopilotStreaming.value = false
            }
        }
    }

    private fun buildPrivacySafeFinancialSummary(): String {
        val rates = exchangeRates.value
        val cur = displayCurrency.value
        val accounts = (accountsState.value as? UiState.Success)?.data.orEmpty()
        val transactions = (transactionsState.value as? UiState.Success)?.data.orEmpty()
        val budgets = (budgetsState.value as? UiState.Success)?.data.orEmpty()
        val goals = (goalsState.value as? UiState.Success)?.data.orEmpty()
        val debts = (debtsState.value as? UiState.Success)?.data.orEmpty()
        val jamiyas = (jamiyasState.value as? UiState.Success)?.data.orEmpty()
        val sharedJamiyas = (sharedJamiyasState.value as? UiState.Success)?.data.orEmpty()
        val assets = (assetsState.value as? UiState.Success)?.data.orEmpty()

        val totalBalanceMinor = accounts.sumOf {
            MoneyMath.convertMinorUnits(it.effectiveBalanceMinor(), it.currency, cur, rates)
        }
        val allSummary = LedgerCalculator.summarizeForReports(transactions, cur, rates)

        val calendar = java.util.Calendar.getInstance()
        calendar.set(java.util.Calendar.DAY_OF_MONTH, 1)
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        val monthStart = calendar.timeInMillis
        val monthTransactions = transactions.filter { it.occurredAtMillis >= monthStart }
        val monthSummary = LedgerCalculator.summarizeForReports(monthTransactions, cur, rates)
        val monthLabel = java.text.SimpleDateFormat("yyyy/MM", java.util.Locale.US)
            .format(java.util.Date(monthStart))

        val byCategory = monthSummary.categoryNetExpensesMinor.entries
            .sortedByDescending { it.value }
            .take(5)
            .joinToString("، ") { "${it.key}: ${MoneyMath.formatMinorUnits(it.value, cur)}" }

        val accountLines = accounts.joinToString("\n") { acc ->
            "- ${acc.name} (${acc.type}) بعملة ${acc.currency}: " +
                MoneyMath.formatMinorUnits(acc.effectiveBalanceMinor(), acc.currency)
        }.ifBlank { "- لا توجد حسابات بعد" }

        val recentLines = transactions.take(10).joinToString("\n") { tx ->
            "- ${CurrencyUtils.formatDateShort(tx.occurredAtMillis)} | ${safeTxType(tx.type)} | " +
                "${MoneyMath.formatMinorUnits(tx.effectiveAmountMinor(), tx.currency)} | " +
                "${tx.category} | ${tx.merchant.ifBlank { tx.providerName }}"
        }.ifBlank { "- لا توجد عمليات مسجلة" }

        val budgetLines = budgets.take(8).joinToString("\n") { b ->
            val spent = monthSummary.categoryNetExpensesMinor[b.category] ?: 0L
            "- ${b.category}: ${MoneyMath.formatMinorUnits(spent, cur)} من ${MoneyMath.formatMinorUnits(MoneyMath.doubleToMinorUnits(b.limitAmount, b.currency), cur)} (${b.period})"
        }.ifBlank { "- لا توجد ميزانيات" }

        val goalLines = goals.joinToString("\n") { g ->
            "- ${g.title}: ${CurrencyUtils.formatAmount(g.currentAmount, g.currency)} من ${CurrencyUtils.formatAmount(g.targetAmount, g.currency)}"
        }.ifBlank { "- لا توجد أهداف ادخار" }

        val debtLines = debts.joinToString("\n") { d ->
            val remaining = (d.amount - d.paidAmount).coerceAtLeast(0.0)
            val direction = if (d.direction == "LENT") "مستحق لي" else "مستحق عليّ"
            "- ${d.personName}: $direction ${CurrencyUtils.formatAmount(remaining, d.currency)} (المدفوع ${CurrencyUtils.formatAmount(d.paidAmount, d.currency)} من ${CurrencyUtils.formatAmount(d.amount, d.currency)})"
        }.ifBlank { "- لا توجد ديون" }

        val jamiyaLines = jamiyas.joinToString("\n") { j ->
            "- ${j.title}: سهم ${CurrencyUtils.formatAmount(j.monthlyShare, j.currency)}، مدفوع ${j.paidMonths}/${j.totalMembers}، دورك ${j.myTurnOrder}، ${if (j.receivedPayout) "تم استلام القبض" else "لم تستلم بعد"}"
        }.ifBlank { "- لا توجد جمعيات شخصية" }

        val sharedLines = sharedJamiyas.joinToString("\n") { j ->
            "- ${j.title}: ${j.memberEmails.size} أعضاء، سهم ${CurrencyUtils.formatAmount(j.monthlyShare, j.currency)}، الإجمالي المتوقع ${CurrencyUtils.formatAmount(j.monthlyShare * j.memberEmails.size.coerceAtLeast(1), j.currency)}"
        }.ifBlank { "- لا توجد جمعيات مشتركة" }

        val metalsUsd = assets.sumOf { CurrencyUtils.assetValueUsd(it, rates) }
        val metalsValue = CurrencyUtils.fromUsd(metalsUsd, cur, rates)

        return """
            [بيانات المستخدم الحقيقية — استخدمها فقط ولا تختلق أرقاماً]
            - التاريخ: ${CurrencyUtils.formatDateShort(System.currentTimeMillis())} | عملة العرض: $cur | منطقة الصرف: ${rates.yerRegion.labelAr}
            - إجمالي الرصيد المتاح (${accounts.size} حساب): ${MoneyMath.formatMinorUnits(totalBalanceMinor, cur)}
            - الشهر الحالي ($monthLabel): الدخل ${MoneyMath.formatMinorUnits(monthSummary.incomeMinor, cur)} | صافي المصروفات ${MoneyMath.formatMinorUnits(monthSummary.netExpenseMinor, cur)} | التدفق الصافي ${MoneyMath.formatMinorUnits(monthSummary.netCashFlowMinor, cur)}
            - إجمالي كل الفترات: الدخل ${MoneyMath.formatMinorUnits(allSummary.incomeMinor, cur)} | صافي المصروفات ${MoneyMath.formatMinorUnits(allSummary.netExpenseMinor, cur)}
            - أعلى فئات إنفاق هذا الشهر: ${byCategory.ifBlank { "لا يوجد إنفاق مسجل بعد" }}
            - أسعار الصرف: دولار صنعاء ${rates.usdToYerSanaa} | سعودي صنعاء ${rates.sarToYerSanaa} | دولار عدن ${rates.usdToYerAden} | سعودي عدن ${rates.sarToYerAden} | ذهب 24 ${rates.gold24PerGramUsd}$/جم

            الحسابات والمحافظ:
            $accountLines

            أحدث 10 عمليات:
            $recentLines

            الميزانيات (مصروف الشهر الحالي):
            $budgetLines

            أهداف الادخار:
            $goalLines

            الديون والسلف:
            $debtLines

            الجمعيات الشخصية:
            $jamiyaLines

            الجمعيات المشتركة:
            $sharedLines

            الذهب والفضة: ${assets.size} أصل بقيمة تقريبية ${CurrencyUtils.formatAmount(metalsValue, cur)} (تُحتسب الزكاة عند بلوغ النصاب وحولان الحول)
        """.trimIndent()
    }

    private fun safeTxType(raw: String): String =
        runCatching { com.example.data.model.TransactionType.valueOf(raw).labelAr }.getOrDefault(raw)

    // --- تصدير كشف حساب دين لأي شخص ---
    fun exportDebtStatement(
        context: Context,
        personName: String,
        debts: List<DebtRecord>,
        displayCurrency: String,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val payments = mutableMapOf<String, List<com.example.data.model.DebtPayment>>()
            debts.forEach { debt ->
                repository.getDebtPayments(debt.id)
                    .onSuccess { payments[debt.id] = it }
            }
            val result = ExportUtils.exportDebtStatementPdf(
                context = context,
                personName = personName,
                debts = debts,
                paymentsByDebt = payments,
                displayCurrency = displayCurrency
            )
            if (result.isSuccess) {
                _statusBanner.value = "تم إنشاء كشف حساب $personName"
            }
            onDone(result)
        }
    }

    // --- تصدير كشف الجمعية المشتركة (PDF) ---
    fun exportSharedJamiyaStatement(
        context: Context,
        jamiya: com.example.data.model.SharedJamiya,
        members: List<com.example.data.model.SharedJamiyaMember>,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val result = ExportUtils.exportSharedJamiyaStatementPdf(context, jamiya, members)
            if (result.isSuccess) {
                _statusBanner.value = "تم إنشاء كشف جمعية ${jamiya.title}"
            }
            onDone(result)
        }
    }

    private companion object {
        const val TAG = "TawfeerVM"
    }
}
