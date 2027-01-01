@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.BuildConfig
import com.example.data.local.entity.DetectionStatus
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.ui.AppLockOverlay
import com.example.ui.OpenFinanceViewModelFactory
import com.example.ui.navigation.OpenFinanceRoute
import com.example.ui.navigation.TOP_LEVEL_DESTINATIONS
import com.example.ui.components.LocalStitchShell
import com.example.ui.components.StitchBottomNav
import com.example.ui.components.StitchShellActions
import com.example.ui.components.StitchSideRail
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.toRoute
import com.example.ui.screens.accounts.AccountScreen
import com.example.ui.screens.accounts.openUpiApp
import com.example.ui.screens.accounts.rememberBalanceCheck
import com.example.ui.screens.activity.ActivityScreen
import com.example.ui.screens.activity.ActivityViewModel
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.insights.AiChatBottomSheet
import com.example.ui.screens.insights.InsightsScreen
import com.example.ui.screens.insights.InsightsViewModel
import com.example.ui.screens.planning.PlanningScreen
import com.example.ui.screens.planning.PlanningViewModel
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.OpenFinanceTheme
import com.example.ui.theme.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val smsPermissions = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (com.example.platform.detection.SmsInbox.hasPermission(this)) {
            lifecycleScope.launch { (application as OpenFinanceApp).container.syncSmsNow() }
        }
    }

    companion object {
        // Both outlive the activity: a rotation, or Android rebuilding the screen, must neither unlock nor leave the decoy profile.
        private val lockSession = com.example.core.security.AppLockSession()
        @android.annotation.SuppressLint("StaticFieldLeak") // holds the application context only
        private var decoyContainer: AppContainer? = null
        // View models of the two sessions must never meet. Kept in one store they would share instances by class name,
        // and a decoy session would show the figures of the real one opened before it.
        private val decoyOwner = object : androidx.lifecycle.ViewModelStoreOwner {
            override val viewModelStore = androidx.lifecycle.ViewModelStore()
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        lockSession.touched(android.os.SystemClock.elapsedRealtime())
    }

    @Deprecated("Called by the activity result API for every picker, permission page and sign-in")
    override fun startActivityForResult(intent: android.content.Intent, requestCode: Int, options: Bundle?) {
        lockSession.openedForResult()
        try {
            @Suppress("DEPRECATION")
            super.startActivityForResult(intent, requestCode, options)
        } catch (_: android.content.ActivityNotFoundException) {
            // For example a phone whose Files app is turned off. Every picker starts here.
            android.widget.Toast.makeText(this, "No app on this phone can do this. Turn on the Files app in Android's settings.", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Called by the activity result API for sign-in")
    override fun startIntentSenderForResult(intent: android.content.IntentSender, requestCode: Int, fillInIntent: android.content.Intent?, flagsMask: Int, flagsValues: Int, extraFlags: Int, options: Bundle?) {
        lockSession.openedForResult()
        @Suppress("DEPRECATION")
        super.startIntentSenderForResult(intent, requestCode, fillInIntent, flagsMask, flagsValues, extraFlags, options)
    }

    override fun onStart() {
        super.onStart()
        lockSession.returned(android.os.SystemClock.elapsedRealtime())
        val app = application as OpenFinanceApp
        val container = app.container
        lifecycleScope.launch {
            // Nothing is fetched into records that can't be opened.
            app.databaseState.first { it == com.example.data.local.DatabaseState.Ready }
            launch { container.refreshSplitup(minAgeMillis = 10 * 60_000L) }
            launch { container.refreshGmail(minAgeMillis = 3 * 3_600_000L) }
            if (com.example.platform.detection.SmsInbox.hasPermission(this@MainActivity)) launch { container.syncSmsNow() }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            lockSession.left(android.os.SystemClock.elapsedRealtime())
        }
    }

    private val pendingRouteFlow = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    private fun consumeOpenRoute(intent: android.content.Intent?) {
        val route = intent?.getStringExtra(com.example.platform.notifications.AlertNotificationHelper.EXTRA_OPEN_ROUTE)
        if (!route.isNullOrBlank()) {
            pendingRouteFlow.value = route
            intent.removeExtra(com.example.platform.notifications.AlertNotificationHelper.EXTRA_OPEN_ROUTE)
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeOpenRoute(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeOpenRoute(intent)
        enableEdgeToEdge()
        val container = (application as OpenFinanceApp).container

        setContent {
            val stored by container.preferencesRepository.preferences.collectAsStateWithLifecycle<UserPreferences?>(initialValue = null)
            // Until the settings are read nobody knows whether there is a PIN, so nothing is shown.
            val prefs = stored ?: run {
                val dark = androidx.compose.foundation.isSystemInDarkTheme()
                OpenFinanceTheme(darkTheme = dark) { androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {} }
                return@setContent
            }
            androidx.compose.runtime.SideEffect { lockSession.timeoutMillis = prefs.autoLockSeconds * 1000L }
            val round by lockSession.round.collectAsStateWithLifecycle()
            var unlockedRound by rememberSaveable { mutableStateOf<Int?>(null) }
            var decoySession by rememberSaveable { mutableStateOf(false) }
            // A fingerprint is no touch on the screen, so the time without use starts here.
            val unlock = { lockSession.touched(android.os.SystemClock.elapsedRealtime()); unlockedRound = round }
            // A decoy session without its profile must never fall back to the real one.
            val isLocked = prefs.appLockEnabled && prefs.hasAppPin && (unlockedRound != round || decoySession && decoyContainer == null)
            val activeContainer = decoyContainer.takeIf { decoySession && !isLocked } ?: container
            val activeFactory = remember(activeContainer) {
                OpenFinanceViewModelFactory(activeContainer)
            }
            val activePrefs by activeContainer.preferencesRepository.preferences
                .collectAsStateWithLifecycle(initialValue = UserPreferences())
            val databaseState by (application as OpenFinanceApp).databaseState.collectAsStateWithLifecycle()
            val readable = activeContainer.isDecoy || databaseState == com.example.data.local.DatabaseState.Ready
            val detections by remember(activeContainer, readable) { if (readable) activeContainer.financeRepository.detections else kotlinx.coroutines.flow.flowOf(emptyList()) }
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val pendingCount = remember(detections) {
                detections.count { it.status == DetectionStatus.PENDING.name }
            }

            // Keep balances and transactions out of screenshots, screen recordings and the recents
            // thumbnail while screenshot protection is on. The user controls it in Settings; it
            // defaults to on while App lock is enabled until they choose otherwise.
            val secureWindow = prefs.screenshotBlockingEnabled ||
                activePrefs.screenshotBlockingEnabled
            LaunchedEffect(secureWindow) {
                if (secureWindow) {
                    this@MainActivity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    this@MainActivity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(isLocked, decoySession) {
                if (isLocked || decoySession) {
                    withContext(Dispatchers.IO) {
                        com.example.core.security.ReceiptCryptoManager.clearPreviewCache(this@MainActivity)
                    }
                }
            }
            // An app left open without a touch locks too. The message shows over any dialog, and any touch keeps it open.
            if (!isLocked && prefs.appLockEnabled && prefs.hasAppPin) LaunchedEffect(round) {
                lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                    com.example.core.security.IdleWatcher(this@MainActivity, lockSession) { seconds ->
                        android.widget.Toast.makeText(this@MainActivity, "OpenFinance locks in $seconds seconds. Touch the screen to stay.", android.widget.Toast.LENGTH_LONG).show()
                    }.run()
                }
            }
            val sessions = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            val uiPrefs = if (isLocked) prefs else activePrefs
            val darkTheme = when (uiPrefs.themeMode) {
                ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            OpenFinanceTheme(
                darkTheme = darkTheme,
                dynamicColor = uiPrefs.dynamicColorEnabled,
                accentPalette = uiPrefs.accentPalette,
                amoledBlack = uiPrefs.amoledBlackEnabled,
                fontChoice = uiPrefs.appFontChoice,
                reduceMotion = uiPrefs.reduceMotionOverride,
                haptics = uiPrefs.hapticsEnabled
            ) {
                if (isLocked) {
                    // Fingerprint (Android 9+), only when the user turned it on in Settings: prompt once on open,
                    // and again from the lock screen's fingerprint button. The PIN stays as fallback.
                    val canBiometric = prefs.biometricEnabled && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P
                    val promptBiometric: () -> Unit = {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                            android.hardware.biometrics.BiometricPrompt.Builder(this@MainActivity)
                                .setTitle("Unlock OpenFinance")
                                .setNegativeButton("Use PIN", mainExecutor) { _, _ -> }
                                .build()
                                .authenticate(
                                    android.os.CancellationSignal(),
                                    mainExecutor,
                                    object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                                        override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) {
                                            decoySession = false
                                            unlock()
                                        }
                                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                                            // Keep PIN fallback visible without crashing or auto-unlocking.
                                        }
                                    }
                                )
                        }
                    }
                    val canDeviceRecover = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q
                    val promptDeviceRecovery: (() -> Unit)? = if (canDeviceRecover) {
                        {
                            val builder = android.hardware.biometrics.BiometricPrompt.Builder(this@MainActivity)
                                .setTitle("Verify device lock to reset PIN")
                                .setSubtitle("Confirm your identity to remove the OpenFinance App Lock PIN.")
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                                builder.setAllowedAuthenticators(
                                    android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL or
                                        android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
                                )
                            } else {
                                @Suppress("DEPRECATION")
                                builder.setDeviceCredentialAllowed(true)
                            }
                            builder.build().authenticate(
                                android.os.CancellationSignal(),
                                mainExecutor,
                                object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                                    override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) {
                                        lifecycleScope.launch {
                                            container.preferencesRepository.setAppLockPin(null)
                                            decoySession = false
                                        }
                                    }
                                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                                        // Fail closed: keep App Lock active.
                                    }
                                }
                            )
                        }
                    } else null
                    if (canBiometric) androidx.compose.runtime.LaunchedEffect(Unit) { promptBiometric() }
                    AppLockOverlay(
                        onBiometric = if (canBiometric) promptBiometric else null,
                        onRecoverWithDeviceCredential = promptDeviceRecovery,
                        onVerifyPin = { pin, onResult ->
                            lifecycleScope.launch {
                                when (val result = container.preferencesRepository.verifyPinDetailed(pin)) {
                                    is com.example.core.security.PinVerification.Success -> {
                                        if (result.isDecoy) {
                                            val dc = decoyContainer ?: AppContainer(
                                                context = applicationContext,
                                                isDecoy = true
                                            ).also { decoyContainer = it }
                                            dc.ensureDecoySeeded()
                                            decoySession = true
                                        } else {
                                            decoySession = false
                                        }
                                        unlock()
                                        onResult(true, null)
                                    }
                                    is com.example.core.security.PinVerification.Failure -> {
                                        onResult(false, result.message())
                                    }
                                }
                            }
                        }
                    )
                } else if (!readable) {
                    var problem by remember { mutableStateOf<String?>(null) }
                    when (val state = databaseState) {
                        is com.example.data.local.DatabaseState.Broken -> com.example.ui.screens.security.DatabaseProblemPage(
                            state, problem, onTryAgain = { problem = null; (application as OpenFinanceApp).openDatabase() },
                            onSetAside = {
                                runCatching { com.example.data.local.DatabaseRecovery.setAside(applicationContext) }
                                    .onSuccess { restartApp() }.onFailure { problem = "The file could not be moved. Nothing was changed." }
                            }
                        )
                        else -> androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
                    }
                } else sessions.SaveableStateProvider(if (decoySession) "decoy" else "real") { CompositionLocalProvider(
                    androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner provides (if (decoySession) decoyOwner else this@MainActivity),
                    com.example.ui.components.LocalDecoySession provides decoySession,
                    com.example.ui.components.LocalAppLockSession provides lockSession
                ) { Typing {
                    val pendingRoute by pendingRouteFlow.collectAsStateWithLifecycle()
                    androidx.compose.runtime.key(decoySession) {
                        OpenFinanceMainShell(
                            factory = activeFactory,
                            pendingDetectionCount = pendingCount,
                            pendingRoute = pendingRoute,
                            onConsumedRoute = { pendingRouteFlow.value = null },
                            // Whoever just chose the PIN is holding the unlocked app; it locks when they leave.
                            onPinChosen = { unlock() },
                            onToggleTheme = {
                                (application as? OpenFinanceApp)?.appScope?.launch {
                                    activeContainer.preferencesRepository.setThemeMode(if (darkTheme) ThemeMode.LIGHT else ThemeMode.DARK)
                                }
                            }
                        )
                        if (BuildConfig.DIRECT) com.example.ui.ReleaseSheetsHost(activeContainer.preferencesRepository)
                    }
                } } }
            }
        }
    }

    /** Tells the lock about typing in any field below, dialogs included. */
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Composable
    private fun Typing(content: @Composable () -> Unit) = androidx.compose.ui.platform.InterceptPlatformTextInput(
        interceptor = remember {
            androidx.compose.ui.platform.PlatformTextInputInterceptor { request, next ->
                next.startInputMethod { attributes ->
                    com.example.core.security.IdleWatcher.listeningTo(request.createInputConnection(attributes)) { lockSession.touched(android.os.SystemClock.elapsedRealtime()) }
                }
            }
        },
        content = content
    )

    /** A new process, so that nothing keeps the old database open. */
    private fun restartApp() {
        startActivity(android.content.Intent.makeRestartActivityTask(android.content.ComponentName(this, MainActivity::class.java)))
        Runtime.getRuntime().exit(0)
    }

    override fun onDestroy() {
        if (isFinishing) {
            (application as? OpenFinanceApp)?.appScope?.launch {
                com.example.core.security.ReceiptCryptoManager.clearPreviewCache(applicationContext)
            }
        }
        super.onDestroy()
    }
}

@Composable
private fun OpenFinanceMainShell(
    factory: OpenFinanceViewModelFactory,
    pendingDetectionCount: Int,
    pendingRoute: String? = null,
    onConsumedRoute: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onPinChosen: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    var openAiInSettings by remember { mutableStateOf(false) }
    var openDataPage by remember { mutableStateOf<String?>(null) }
    var openSecurityInSettings by remember { mutableStateOf(false) }
    var openSalaryInSettings by remember { mutableStateOf(false) }
    var openAccountsInSettings by remember { mutableStateOf(false) }
    var planningTarget by remember { mutableStateOf<String?>(null) }
    var openIousInActivity by remember { mutableStateOf(false) }
    // The guide page on screen, or null. A leading "!" marks the first run.
    var guide by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var showAiChat by remember { mutableStateOf(false) }
    val sharedInsightsVm: InsightsViewModel = viewModel(factory = factory)
    val aiState by sharedInsightsVm.uiState.collectAsStateWithLifecycle()
    // Only an empty vault gets the introduction by itself, or a first run that was cut short. An upgrade never does.
    val firstRunPage = if (!aiState.hasLoadedData || aiState.prefs.onboardingCompleted || aiState.prefs.demoDataLoaded) null
        else aiState.prefs.setupPage.takeIf { com.example.ui.screens.guide.canResume(it) }
            ?: "welcome".takeIf { aiState.accountSummaries.isEmpty() && aiState.monthlyTrend.all { it.incomePaise == 0L && it.expensePaise == 0L } }
    LaunchedEffect(firstRunPage != null) {
        if (firstRunPage != null && guide == null) guide = "!$firstRunPage"
    }
    val haptic = rememberHaptics()
    val selectedRoute = TOP_LEVEL_DESTINATIONS.firstOrNull { currentDestination?.hasRoute(it.route::class) == true }?.route

    fun navigateTopLevel(route: OpenFinanceRoute) {
        haptic(ExpressiveHaptic.Tap)
        // An open account is not part of a tab's saved state; otherwise the tab would keep reopening it.
        navController.popBackStack<OpenFinanceRoute.Account>(inclusive = true)
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Opened from a notification, the graph isn't there until the first screen is laid out.
    LaunchedEffect(pendingRoute, backStackEntry != null) {
        if (pendingRoute == null || backStackEntry == null) return@LaunchedEffect
        when (pendingRoute) {
            "activity" -> navigateTopLevel(OpenFinanceRoute.Activity)
            "planning" -> navigateTopLevel(OpenFinanceRoute.Planning)
            "backup" -> { openDataPage = ""; navigateTopLevel(OpenFinanceRoute.Settings) }
        }
        onConsumedRoute()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompact = maxWidth < 600.dp

        CompositionLocalProvider(
            LocalStitchShell provides StitchShellActions(
                onOpenAi = {
                    haptic(ExpressiveHaptic.Tap)
                    showAiChat = true
                },
                aiBusy = aiState.aiLoading,
                onToggleTheme = onToggleTheme
            )
        ) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (isCompact) {
                    StitchBottomNav(TOP_LEVEL_DESTINATIONS, selectedRoute, pendingDetectionCount, ::navigateTopLevel)
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (!isCompact) {
                    StitchSideRail(TOP_LEVEL_DESTINATIONS, selectedRoute, pendingDetectionCount, ::navigateTopLevel)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding())
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = OpenFinanceRoute.Home,
                        enterTransition = { ExpressiveMotion.fadeThrough().targetContentEnter },
                        exitTransition = { ExpressiveMotion.fadeThrough().initialContentExit },
                        popEnterTransition = { ExpressiveMotion.fadeThrough().targetContentEnter },
                        popExitTransition = { ExpressiveMotion.fadeThrough().initialContentExit }
                    ) {
                        composable<OpenFinanceRoute.Home> {
                            val vm: HomeViewModel = viewModel(factory = factory)
                            HomeScreen(
                                viewModel = vm,
                                onNavigateToActivity = { navigateTopLevel(OpenFinanceRoute.Activity) },
                                onNavigateToInsights = { navigateTopLevel(OpenFinanceRoute.Insights) },
                                onNavigateToPlanning = { navigateTopLevel(OpenFinanceRoute.Planning) },
                                onNavigateToSettings = { navigateTopLevel(OpenFinanceRoute.Settings) },
                                onOpenGuide = { guide = it },
                                onOpenData = {
                                    openDataPage = it
                                    navigateTopLevel(OpenFinanceRoute.Settings)
                                },
                                onOpenAccounts = {
                                    openAccountsInSettings = true
                                    navigateTopLevel(OpenFinanceRoute.Settings)
                                }
                            )
                        }
                        composable<OpenFinanceRoute.Activity> {
                            val vm: ActivityViewModel = viewModel(factory = factory)
                            ActivityScreen(
                                viewModel = vm,
                                openIous = openIousInActivity,
                                onConsumedOpenIous = { openIousInActivity = false }
                            )
                        }
                        composable<OpenFinanceRoute.Insights> {
                            InsightsScreen(
                                viewModel = sharedInsightsVm,
                                onOpenReports = {
                                    openDataPage = "reports"
                                    navigateTopLevel(OpenFinanceRoute.Settings)
                                },
                                onOpenSalarySettings = {
                                    openSalaryInSettings = true
                                    navigateTopLevel(OpenFinanceRoute.Settings)
                                },
                                onOpenPlanning = { planningTarget = it; navigateTopLevel(OpenFinanceRoute.Planning) },
                                onOpenAccount = { navController.navigate(OpenFinanceRoute.Account(it)) },
                                onOpenIous = { openIousInActivity = true; navigateTopLevel(OpenFinanceRoute.Activity) }
                            )
                        }
                        composable<OpenFinanceRoute.Planning> {
                            val vm: PlanningViewModel = viewModel(factory = factory)
                            PlanningScreen(
                                viewModel = vm,
                                openTarget = planningTarget,
                                onConsumedTarget = { planningTarget = null },
                                epfBalancePaise = aiState.netWorthBreakdown.epfAndPpfPaise,
                                onOpenIous = {
                                    openIousInActivity = true
                                    navigateTopLevel(OpenFinanceRoute.Activity)
                                },
                                onOpenSalary = {
                                    openSalaryInSettings = true
                                    navigateTopLevel(OpenFinanceRoute.Settings)
                                }
                            )
                        }
                        composable<OpenFinanceRoute.Settings> {
                            val vm: SettingsViewModel = viewModel(factory = factory)
                            SettingsScreen(
                                viewModel = vm,
                                dataViewModel = viewModel(factory = factory),
                                reportsViewModel = viewModel(factory = factory),
                                openDataPage = openDataPage,
                                onConsumedDataShortcut = { openDataPage = null },
                                openSecurityImmediately = openSecurityInSettings,
                                onConsumedSecurityShortcut = { openSecurityInSettings = false },
                                onOpenPrivacy = { guide = "privacy" },
                                onPinChosen = onPinChosen,
                                openAiConfigImmediately = openAiInSettings,
                                onConsumedAiShortcut = { openAiInSettings = false },
                                openSalaryImmediately = openSalaryInSettings,
                                onConsumedSalaryShortcut = { openSalaryInSettings = false },
                                openAccountsImmediately = openAccountsInSettings,
                                onConsumedAccountsShortcut = { openAccountsInSettings = false },
                                onOpenAccount = { navController.navigate(OpenFinanceRoute.Account(it)) },
                                onOpenOnboarding = { guide = "help" }
                            )
                        }
                        composable<OpenFinanceRoute.Account> { entry ->
                            val vm: ActivityViewModel = viewModel(factory = factory)
                            val context = LocalContext.current
                            AccountScreen(
                                accountId = entry.toRoute<OpenFinanceRoute.Account>().id,
                                viewModel = vm,
                                onBack = { navController.popBackStack<OpenFinanceRoute.Account>(inclusive = true) },
                                onCheckBalance = rememberBalanceCheck(onMessage = vm::showMessage, onSyncSms = vm::syncFromSms),
                                onOpenUpi = { if (!openUpiApp(context)) vm.showMessage("No UPI app installed. Try *99# instead.") },
                                onDialUssd = {
                                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + android.net.Uri.encode("*99#"))))
                                }
                            )
                        }
                    }
                }
            }
        }
        }

        guide?.let { page ->
            val firstRun = page.startsWith("!")
            val dataVm: com.example.ui.screens.data.DataViewModel = viewModel(factory = factory)
            val backups by dataVm.config.collectAsStateWithLifecycle()
            val guideContext = androidx.compose.ui.platform.LocalContext.current
            // Its own window, so a screen reader can't wander into the app behind it.
            com.example.ui.components.StitchFullScreen(onDismiss = { if (!firstRun) guide = null }, secure = aiState.prefs.screenshotBlockingEnabled) {
                com.example.ui.screens.guide.GuideScreen(
                    viewModel = viewModel(factory = factory),
                    backups = backups,
                    onFolder = { dataVm.useFolder(guideContext, it) },
                    start = page.removePrefix("!"),
                    firstRun = firstRun,
                    actions = com.example.ui.screens.guide.GuideActions(
                        openData = { openDataPage = it; navigateTopLevel(OpenFinanceRoute.Settings) },
                        openSecurity = { openSecurityInSettings = true; navigateTopLevel(OpenFinanceRoute.Settings) },
                        pinChosen = onPinChosen
                    ),
                    onClose = { guide = null }
                )
            }
        }

        if (showAiChat) {
            AiChatBottomSheet(
                state = aiState,
                onAskAi = sharedInsightsVm::askAi,
                readSplitup = sharedInsightsVm::splitupAttachment,
                onClearChat = sharedInsightsVm::clearAiChat,
                onDeleteTurn = sharedInsightsVm::deleteAiTurn,
                onNewChat = sharedInsightsVm::startNewAiChat,
                onSelectThread = sharedInsightsVm::selectAiThread,
                onDeleteThread = sharedInsightsVm::deleteAiThread,
                onApplyAction = sharedInsightsVm::applyAiAction,
                onDismissAction = sharedInsightsVm::dismissAiAction,
                onOpenAiSettings = {
                    showAiChat = false
                    openAiInSettings = true
                    navigateTopLevel(OpenFinanceRoute.Settings)
                },
                onDismiss = { showAiChat = false }
            )
        }
    }
}
