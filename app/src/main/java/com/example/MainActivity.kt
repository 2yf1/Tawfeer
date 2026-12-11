package com.example

import android.app.Activity
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.compose.rememberNavController
import com.example.data.firebase.TawfeerAiService
import com.example.data.firebase.TawfeerRepository
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.signOutUser
import com.example.data.local.NotificationInboxStore
import com.example.data.local.NotificationSettingsStore
import com.example.data.model.FinancialTransaction
import com.example.data.model.SharedJamiya
import com.example.data.model.SharedJamiyaMember
import com.example.data.prefs.TawfeerPreferences
import com.example.notifications.TawfeerNotificationPublisher
import com.example.domain.money.MoneyMath
import com.example.security.configureAppCheck
import com.example.ui.components.CoachMarksOverlay
import com.example.ui.components.FloatingBottomNavigationBar
import com.example.ui.components.TawfeerTab
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.AiCopilotScreen
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ConfirmProfileScreen
import com.example.ui.screens.BudgetsGoalsScreen
import com.example.ui.screens.DebtsJamiyaScreen
import com.example.ui.screens.GoldZakatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotificationCenterScreen
import com.example.ui.screens.NotificationSourcesScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ParserEngineScreen
import com.example.ui.screens.QuickEntrySheet
import com.example.ui.screens.ReceiptArchiveScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.theme.TawfeerPaletteId
import com.example.ui.theme.TawfeerTheme
import com.example.ui.theme.ThemePreference
import com.example.ui.viewmodel.TawfeerViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val ROUTE_HOME = "home"
private const val ROUTE_REPORTS = "reports"
private const val ROUTE_TRANSACTIONS = "transactions"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_AI_COPILOT = "ai_copilot"
private const val ROUTE_ACCOUNTS = "accounts"
private const val ROUTE_BUDGETS_GOALS = "budgets_goals"
private const val ROUTE_DEBTS_JAMIYA = "debts_jamiya"
private const val ROUTE_GOLD_ZAKAT = "gold_zakat"
private const val ROUTE_PARSER_ENGINE = "parser_engine"
private const val ROUTE_NOTIFICATIONS = "notifications"
private const val ROUTE_NOTIFICATION_SOURCES = "notification_sources"
private const val ROUTE_RECEIPT_ARCHIVE = "receipt_archive"

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        TawfeerNotificationPublisher.ensureChannels(this)
        enableEdgeToEdge()

        setContent {
            val appContext = applicationContext
            val prefs = remember { TawfeerPreferences(appContext) }
            val scope = rememberCoroutineScope()

            val themePreference by prefs.themePreference.collectAsStateWithLifecycle(ThemePreference.SYSTEM)
            val brandPaletteId by prefs.paletteId.collectAsStateWithLifecycle(TawfeerPaletteId.BANKING_NAVY)
            val appLockEnabled by remember { prefs.appLockEnabled.map<Boolean, Boolean?> { it } }
                .collectAsStateWithLifecycle(initialValue = null)
            val pinCode by prefs.pinCode.collectAsStateWithLifecycle(initialValue = "0000")
            val onboardingSeen by remember { prefs.onboardingSeen.map<Boolean, Boolean?> { it } }
                .collectAsStateWithLifecycle(initialValue = null)
            val currentUser by remember { Firebase.auth.authStateFlow() }
                .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
            var showProfileCompletion by rememberSaveable { mutableStateOf(false) }

            var isUnlocked by rememberSaveable { mutableStateOf(false) }

            TawfeerTheme(themePreference = themePreference, paletteId = brandPaletteId) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when {
                        appLockEnabled == null || onboardingSeen == null -> {
                            Box(modifier = Modifier.fillMaxSize())
                        }

                        appLockEnabled == true && !isUnlocked -> {
                            AppLockScreen(
                                expectedPin = pinCode,
                                onUnlocked = { isUnlocked = true }
                            )
                        }

                        onboardingSeen == false -> {
                            OnboardingScreen(
                                onFinished = {
                                    scope.launch { prefs.setOnboardingSeen(true) }
                                }
                            )
                        }

                        currentUser == null -> {
                            AuthScreen(
                                onAuthSuccess = {
                                    showProfileCompletion = true
                                },
                                onReplayOnboarding = {
                                    scope.launch { prefs.setOnboardingSeen(false) }
                                }
                            )
                        }

                        showProfileCompletion && currentUser != null -> {
                            ConfirmProfileScreen(
                                onProfileComplete = { profile ->
                                    scope.launch {
                                        val repo = TawfeerRepository(appContext)
                                        repo.ensureUserProfileAndStarterAccounts(
                                            displayName = profile.displayName,
                                            email = profile.email
                                        )
                                        showProfileCompletion = false
                                    }
                                },
                                onBack = { showProfileCompletion = false }
                            )
                        }

                        else -> {
                            val user = currentUser!!
                            key(user.uid) {
                                TawfeerAuthenticatedApp(
                                    user = user,
                                    prefs = prefs,
                                    themePreference = themePreference,
                                    appLockEnabled = appLockEnabled == true
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TawfeerAuthenticatedApp(
    user: FirebaseUser,
    prefs: TawfeerPreferences,
    themePreference: ThemePreference,
    appLockEnabled: Boolean
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val inboxStore = remember(appContext, user.uid) { NotificationInboxStore(appContext, user.uid) }
    val notificationSettingsStore = remember(appContext, user.uid) {
        NotificationSettingsStore(appContext, user.uid)
    }

    val viewModel: TawfeerViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                TawfeerViewModel(
                    repository = TawfeerRepository(appContext),
                    aiService = TawfeerAiService(),
                    prefs = prefs,
                    currentUserId = user.uid,
                    inboxStore = inboxStore,
                    notificationSettings = notificationSettingsStore
                )
            }
        }
    )

    val accountsState by viewModel.accountsState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val integrityResults by viewModel.integrityResults.collectAsStateWithLifecycle()
    val budgetsState by viewModel.budgetsState.collectAsStateWithLifecycle()
    val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
    val debtsState by viewModel.debtsState.collectAsStateWithLifecycle()
    val jamiyasState by viewModel.jamiyasState.collectAsStateWithLifecycle()
    val assetsState by viewModel.assetsState.collectAsStateWithLifecycle()
    val customParsersState by viewModel.customParsersState.collectAsStateWithLifecycle()
    val pendingNotifications by viewModel.pendingNotifications.collectAsStateWithLifecycle()
    val rates by viewModel.exchangeRates.collectAsStateWithLifecycle()
    val displayCurrency by viewModel.displayCurrency.collectAsStateWithLifecycle()
    val coachMarksSeen by viewModel.coachMarksSeen.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val aiParseState by viewModel.aiParseState.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val isCopilotStreaming by viewModel.isCopilotStreaming.collectAsStateWithLifecycle()
    val notificationInbox by viewModel.notificationInbox.collectAsStateWithLifecycle()
    val walletSources by viewModel.walletSources.collectAsStateWithLifecycle()
    val notificationCaptureEnabled by viewModel.notificationCaptureEnabled.collectAsStateWithLifecycle()
    val brandPaletteId by viewModel.paletteId.collectAsStateWithLifecycle()
    val sharedJamiyasState by viewModel.sharedJamiyasState.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HOME

    var showQuickEntry by rememberSaveable { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<FinancialTransaction?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val hostingActivity = context as? Activity

    LaunchedEffect(Unit) {
        if (hostingActivity?.intent?.getBooleanExtra(
                TawfeerNotificationPublisher.EXTRA_OPEN_NOTIFICATIONS,
                false
            ) == true
        ) {
            navController.navigate(ROUTE_NOTIFICATIONS) { launchSingleTop = true }
            hostingActivity.intent.removeExtra(TawfeerNotificationPublisher.EXTRA_OPEN_NOTIFICATIONS)
        }
    }

    LaunchedEffect(statusBanner) {
        val message = statusBanner
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearStatusBanner()
        }
    }

    fun navigateToTopTab(tab: TawfeerTab) {
        val targetRoute = when (tab) {
            TawfeerTab.HOME -> ROUTE_HOME
            TawfeerTab.REPORTS -> ROUTE_REPORTS
            TawfeerTab.TRANSACTIONS -> ROUTE_TRANSACTIONS
            TawfeerTab.SETTINGS -> ROUTE_SETTINGS
        }
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val isMainTab = currentRoute in setOf(
        ROUTE_HOME,
        ROUTE_REPORTS,
        ROUTE_TRANSACTIONS,
        ROUTE_SETTINGS
    )

    val selectedTab = when (currentRoute) {
        ROUTE_REPORTS -> TawfeerTab.REPORTS
        ROUTE_TRANSACTIONS -> TawfeerTab.TRANSACTIONS
        ROUTE_SETTINGS -> TawfeerTab.SETTINGS
        else -> TawfeerTab.HOME
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (isMainTab) 96.dp else 16.dp)
                )
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = ROUTE_HOME,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                composable(ROUTE_HOME, enterTransition = { fadeIn(animationSpec = tween(300)) }, exitTransition = { fadeOut(animationSpec = tween(300)) }) {
                    HomeScreen(
                        displayCurrency = displayCurrency,
                        rates = rates,
                        accountsState = accountsState,
                        transactionsState = transactionsState,
                        budgetsState = budgetsState,
                        notificationInbox = notificationInbox,
                        notificationCaptureEnabled = notificationCaptureEnabled,
                        walletSourcesCount = walletSources.size,
                        onChangeDisplayCurrency = viewModel::setDisplayCurrency,
                        onOpenNotifications = {
                            navController.navigate(ROUTE_NOTIFICATIONS) { launchSingleTop = true }
                        },
                        onOpenAiCopilot = { navController.navigate(ROUTE_AI_COPILOT) { launchSingleTop = true } },
                        onOpenAccounts = { navController.navigate(ROUTE_ACCOUNTS) { launchSingleTop = true } },
                        onOpenBudgetsGoals = { navController.navigate(ROUTE_BUDGETS_GOALS) { launchSingleTop = true } },
                        onOpenDebtsJamiya = { navController.navigate(ROUTE_DEBTS_JAMIYA) { launchSingleTop = true } },
                        onOpenGoldZakat = { navController.navigate(ROUTE_GOLD_ZAKAT) { launchSingleTop = true } },
                        onOpenParserEngine = { navController.navigate(ROUTE_PARSER_ENGINE) { launchSingleTop = true } },
                        onOpenReceiptArchive = {
                            navController.navigate(ROUTE_RECEIPT_ARCHIVE) { launchSingleTop = true }
                        },
                        onOpenQuickAdd = { showQuickEntry = true },
                        onOpenTransactions = { navigateToTopTab(TawfeerTab.TRANSACTIONS) }
                    )
                }

                composable(ROUTE_REPORTS, enterTransition = { fadeIn(animationSpec = tween(300)) }, exitTransition = { fadeOut(animationSpec = tween(300)) }) {
                    ReportsScreen(
                        displayCurrency = displayCurrency,
                        rates = rates,
                        transactionsState = transactionsState,
                        onShowMessage = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        onOpenReceiptArchive = {
                            navController.navigate(ROUTE_RECEIPT_ARCHIVE) { launchSingleTop = true }
                        }
                    )
                }

                composable(ROUTE_TRANSACTIONS, enterTransition = { fadeIn(animationSpec = tween(300)) }, exitTransition = { fadeOut(animationSpec = tween(300)) }) {
                    TransactionsScreen(
                        transactionsState = transactionsState,
                        auditLogsState = auditLogsState,
                        onEditTransaction = { tx ->
                            editingTransaction = tx
                            showQuickEntry = true
                        },
                        onVoidTransaction = viewModel::voidTransaction,
                        onRefundTransaction = viewModel::refundTransaction,
                        onOpenQuickAdd = {
                            editingTransaction = null
                            showQuickEntry = true
                        }
                    )
                }

                composable(ROUTE_SETTINGS, enterTransition = { fadeIn(animationSpec = tween(300)) }, exitTransition = { fadeOut(animationSpec = tween(300)) }) {
                    SettingsScreen(
                        userEmail = user.email,
                        userName = user.displayName,
                        themePreference = themePreference,
                        paletteId = brandPaletteId,
                        appLockEnabled = appLockEnabled,
                        rates = rates,
                        notificationCaptureEnabled = notificationCaptureEnabled,
                        walletSourcesCount = walletSources.size,
                        onChangeTheme = viewModel::setThemePreference,
                        onChangePalette = viewModel::setPaletteId,
                        onToggleAppLock = { enabled, pin ->
                            scope.launch { prefs.setAppLock(enabled, pin) }
                        },
                        onSaveRates = viewModel::updateExchangeRates,
                        onToggleNotificationCapture = viewModel::setNotificationCaptureEnabled,
                        onOpenNotificationSources = {
                            navController.navigate(ROUTE_NOTIFICATION_SOURCES) { launchSingleTop = true }
                        },
                        onOpenNotifications = {
                            navController.navigate(ROUTE_NOTIFICATIONS) { launchSingleTop = true }
                        },
                        onOpenParserEngine = { navController.navigate(ROUTE_PARSER_ENGINE) { launchSingleTop = true } },
                        onReplayCoachMarks = {
                            viewModel.replayCoachMarks()
                            navigateToTopTab(TawfeerTab.HOME)
                        },
                        onSignOut = {
                            signOutUser(
                                credentialManager = credentialManager,
                                scope = scope
                            )
                        }
                    )
                }

                composable(ROUTE_AI_COPILOT, enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)) }, exitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(300)) }) {
                    AiCopilotScreen(
                        messages = chatMessages,
                        isStreaming = isCopilotStreaming,
                        accounts = (accountsState as? UiState.Success)?.data.orEmpty(),
                        onSendMessage = viewModel::sendCopilotMessage,
                        onQuickLogCandidate = { candidate, accountId ->
                            val minor = MoneyMath.doubleToMinorUnits(candidate.amount, candidate.currency)
                            viewModel.addTransaction(
                                FinancialTransaction(
                                    accountId = accountId,
                                    type = candidate.type.name,
                                    amount = candidate.amount,
                                    amountMinor = minor,
                                    currency = candidate.currency,
                                    category = candidate.categoryGuess,
                                    merchant = candidate.merchant,
                                    note = candidate.rawText.take(160),
                                    source = candidate.source.name,
                                    providerName = candidate.providerName,
                                    occurredAtMillis = System.currentTimeMillis()
                                )
                            )
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_ACCOUNTS, enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)) }, exitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(300)) }) {
                    AccountsScreen(
                        accountsState = accountsState,
                        rates = rates,
                        integrityResults = integrityResults,
                        onAddAccount = viewModel::addAccount,
                        onAdjustAccountBalance = viewModel::adjustAccountBalance,
                        onVerifyIntegrity = viewModel::verifyLedgerIntegrity,
                        onDeleteAccount = viewModel::deleteAccount,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_BUDGETS_GOALS, enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)) }, exitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(300)) }) {
                    BudgetsGoalsScreen(
                        budgetsState = budgetsState,
                        goalsState = goalsState,
                        transactionsState = transactionsState,
                        rates = rates,
                        defaultCurrency = displayCurrency,
                        onAddBudget = viewModel::addBudget,
                        onDeleteBudget = viewModel::deleteBudget,
                        onAddGoal = viewModel::addGoal,
                        onContributeGoal = viewModel::contributeToGoal,
                        onDeleteGoal = viewModel::deleteGoal,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_DEBTS_JAMIYA, enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)) }, exitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(300)) }) {
                    DebtsJamiyaScreen(
                        debtsState = debtsState,
                        jamiyasState = jamiyasState,
                        sharedJamiyasState = sharedJamiyasState,
                        currentUserEmail = user.email.orEmpty(),
                        currentUid = user.uid,
                        defaultCurrency = displayCurrency,
                        onAddDebt = viewModel::addDebt,
                        onPayDebt = viewModel::recordDebtPayment,
                        onDeleteDebt = viewModel::deleteDebt,
                        onExportDebtStatement = { personName, debts ->
                            viewModel.exportDebtStatement(
                                context = context,
                                personName = personName,
                                debts = debts,
                                displayCurrency = displayCurrency
                            ) { result ->
                                result.onFailure {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "تعذر تصدير كشف الحساب: ${it.localizedMessage}"
                                        )
                                    }
                                }
                            }
                        },
                        onAddJamiya = viewModel::addJamiya,
                        onAdvanceJamiya = viewModel::advanceJamiyaMonth,
                        onDeleteJamiya = viewModel::deleteJamiya,
                        onCreateSharedJamiya = viewModel::createSharedJamiya,
                        onAddSharedMember = viewModel::addSharedJamiyaMember,
                        onRemoveSharedMember = viewModel::removeSharedJamiyaMember,
                        onMarkSharedPaid = viewModel::markSharedJamiyaMemberPaid,
                        onToggleSharedPayout = viewModel::setSharedJamiyaPayout,
                        onDeleteSharedJamiya = viewModel::deleteSharedJamiya,
                        onExportSharedJamiya = { jamiya, members ->
                            viewModel.exportSharedJamiyaStatement(
                                context = context,
                                jamiya = jamiya,
                                members = members
                            ) { result ->
                                result.onFailure {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "تعذر تصدير كشف الجمعية: ${it.localizedMessage}"
                                        )
                                    }
                                }
                            }
                        },
                        onLoadSharedMembers = viewModel::sharedJamiyaMembers,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_GOLD_ZAKAT, enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)) }, exitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(300)) }) {
                    GoldZakatScreen(
                        assetsState = assetsState,
                        accountsState = accountsState,
                        rates = rates,
                        displayCurrency = displayCurrency,
                        onAddAsset = viewModel::addAsset,
                        onDeleteAsset = viewModel::deleteAsset,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_PARSER_ENGINE, enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)) }, exitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(300)) }) {
                    ParserEngineScreen(
                        customParsersState = customParsersState,
                        onAddParserRule = viewModel::addParserRule,
                        onToggleParserRule = viewModel::toggleParserRule,
                        onDeleteParserRule = viewModel::deleteParserRule,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_NOTIFICATIONS, enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)) }, exitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(300)) }) {
                    NotificationCenterScreen(
                        inbox = notificationInbox,
                        accounts = (accountsState as? UiState.Success)?.data.orEmpty(),
                        sources = walletSources,
                        captureEnabled = notificationCaptureEnabled,
                        onApprove = viewModel::approveNotification,
                        onReject = viewModel::rejectNotification,
                        onReopen = viewModel::reopenNotification,
                        onDelete = viewModel::deleteNotification,
                        onClearResolved = viewModel::clearResolvedNotifications,
                        onOpenSources = {
                            navController.navigate(ROUTE_NOTIFICATION_SOURCES) { launchSingleTop = true }
                        },
                        onOpenSettings = {
                            navigateToTopTab(TawfeerTab.SETTINGS)
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_NOTIFICATION_SOURCES, enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)) }, exitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(300)) }) {
                    NotificationSourcesScreen(
                        sources = walletSources,
                        accounts = (accountsState as? UiState.Success)?.data.orEmpty(),
                        captureEnabled = notificationCaptureEnabled,
                        onToggleCapture = viewModel::setNotificationCaptureEnabled,
                        onAddSource = viewModel::addWalletSource,
                        onUpdateSource = viewModel::updateWalletSource,
                        onRemoveSource = viewModel::removeWalletSource,
                        onToggleSource = viewModel::toggleWalletSource,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_RECEIPT_ARCHIVE, enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)) }, exitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(300)) }) {
                    ReceiptArchiveScreen(
                        transactions = (transactionsState as? UiState.Success)?.data.orEmpty(),
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }

        if (isMainTab) {
            FloatingBottomNavigationBar(
                selectedTab = selectedTab,
                onTabSelected = ::navigateToTopTab,
                onQuickAddClick = {
                    editingTransaction = null
                    showQuickEntry = true
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        if (showQuickEntry) {
            QuickEntrySheet(
                accounts = (accountsState as? UiState.Success)?.data.orEmpty(),
                defaultCurrency = displayCurrency,
                rates = rates,
                aiParseState = aiParseState,
                editingTransaction = editingTransaction,
                onResetAiParse = viewModel::resetAiParse,
                onParseText = viewModel::parseTextWithLocalAndAi,
                onParseReceipt = viewModel::parseReceiptImage,
                onSaveTransaction = viewModel::addTransaction,
                onEditTransaction = { origId, updated ->
                    viewModel.editTransaction(origId, updated)
                },
                onDismiss = {
                    editingTransaction = null
                    showQuickEntry = false
                }
            )
        }

        CoachMarksOverlay(
            visible = !coachMarksSeen && currentRoute == ROUTE_HOME,
            onFinish = viewModel::markCoachMarksSeen
        )
    }
}
