@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationItemIconPosition
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarArrangement
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.entity.DetectionStatus
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.ui.AppLockOverlay
import com.example.ui.OpenFinanceViewModelFactory
import com.example.ui.navigation.OpenFinanceRoute
import com.example.ui.navigation.TOP_LEVEL_DESTINATIONS
import com.example.ui.screens.activity.ActivityScreen
import com.example.ui.screens.activity.ActivityViewModel
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.insights.AiChatBottomSheet
import com.example.ui.screens.insights.FloatingAiButton
import com.example.ui.screens.insights.InsightsScreen
import com.example.ui.screens.insights.InsightsViewModel
import com.example.ui.screens.planning.PlanningScreen
import com.example.ui.screens.planning.PlanningViewModel
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.OpenFinanceTheme
import com.example.ui.theme.appIconButtonShapes
import com.example.ui.theme.rememberHaptics
import kotlinx.coroutines.Dispatchers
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

    /** Tracks when the activity went to background for lifecycle auto-locking. */
    private var backgroundedAtElapsedMs: Long? = null
    private val relockTrigger = kotlinx.coroutines.flow.MutableStateFlow(0)

    companion object {
        /** Re-lock after 30 seconds in background when App Lock is enabled. */
        const val APP_LOCK_GRACE_MS = 30_000L
    }

    override fun onStart() {
        super.onStart()
        val bgAt = backgroundedAtElapsedMs
        if (bgAt != null && android.os.SystemClock.elapsedRealtime() - bgAt >= APP_LOCK_GRACE_MS) {
            relockTrigger.value++
        }
        backgroundedAtElapsedMs = null
        val container = (application as OpenFinanceApp).container
        lifecycleScope.launch { container.refreshSplitup(minAgeMillis = 10 * 60_000L) }
        lifecycleScope.launch { container.refreshGmail(minAgeMillis = 3 * 3_600_000L) }
        if (com.example.platform.detection.SmsInbox.hasPermission(this)) {
            lifecycleScope.launch { container.syncSmsNow() }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            backgroundedAtElapsedMs = android.os.SystemClock.elapsedRealtime()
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
            val prefs by container.preferencesRepository.preferences
                .collectAsStateWithLifecycle(initialValue = UserPreferences())
            var unlockedSession by rememberSaveable { mutableStateOf(false) }
            var decoySession by rememberSaveable { mutableStateOf(false) }
            // AppContainer holds live DB/coroutines and is not Parcelable; keep in composition memory only.
            var decoyContainer by remember { mutableStateOf<AppContainer?>(null) }
            val relockCount by relockTrigger.collectAsStateWithLifecycle()
            LaunchedEffect(relockCount) {
                if (relockCount > 0 && prefs.appLockEnabled && prefs.hasAppPin) {
                    unlockedSession = false
                    decoySession = false
                }
            }

            val activeContainer = if (decoySession) {
                decoyContainer ?: container
            } else {
                container
            }
            val activeFactory = remember(activeContainer) {
                OpenFinanceViewModelFactory(activeContainer)
            }
            val activePrefs by activeContainer.preferencesRepository.preferences
                .collectAsStateWithLifecycle(initialValue = UserPreferences())
            val detections by activeContainer.financeRepository.detections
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

            val isLocked = prefs.appLockEnabled && prefs.hasAppPin && !unlockedSession
            LaunchedEffect(isLocked, decoySession) {
                if (isLocked || decoySession) {
                    withContext(Dispatchers.IO) {
                        com.example.core.security.ReceiptCryptoManager.clearPreviewCache(this@MainActivity)
                    }
                }
            }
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
                                            unlockedSession = true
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
                                            unlockedSession = false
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
                                        unlockedSession = true
                                        onResult(true, null)
                                    }
                                    is com.example.core.security.PinVerification.Failure -> {
                                        onResult(false, result.message())
                                    }
                                }
                            }
                        }
                    )
                } else {
                    val pendingRoute by pendingRouteFlow.collectAsStateWithLifecycle()
                    androidx.compose.runtime.key(decoySession) {
                        OpenFinanceMainShell(
                            factory = activeFactory,
                            pendingDetectionCount = pendingCount,
                            pendingRoute = pendingRoute,
                            onConsumedRoute = { pendingRouteFlow.value = null },
                            onCompleteOnboarding = {
                                (application as? OpenFinanceApp)?.appScope?.launch {
                                    activeContainer.preferencesRepository.setOnboardingCompleted(true)
                                }
                            }
                        )
                        com.example.ui.ReleaseSheetsHost(activeContainer.preferencesRepository)
                    }
                }
            }
        }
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
    onCompleteOnboarding: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    var openAiInSettings by remember { mutableStateOf(false) }
    var openSalaryInSettings by remember { mutableStateOf(false) }
    var settingsInSalary by remember { mutableStateOf(false) }
    var showOnboardingGuide by remember { mutableStateOf(false) }
    var showAiChat by remember { mutableStateOf(false) }
    var activityFabExpanded by remember { mutableStateOf(false) }
    var activityFabIsMenu by remember { mutableStateOf(true) }
    var planningHasFab by remember { mutableStateOf(true) }
    val sharedInsightsVm: InsightsViewModel = viewModel(factory = factory)
    val aiState by sharedInsightsVm.uiState.collectAsStateWithLifecycle()
    val isOnActivity = currentDestination?.hasRoute(OpenFinanceRoute.Activity::class) == true
    val isOnPlanning = currentDestination?.hasRoute(OpenFinanceRoute.Planning::class) == true
    val isOnSettings = currentDestination?.hasRoute(OpenFinanceRoute.Settings::class) == true
    LaunchedEffect(isOnActivity) {
        if (!isOnActivity) activityFabExpanded = false
    }
    LaunchedEffect(isOnSettings) {
        if (!isOnSettings) settingsInSalary = false
    }
    val shouldAutoShowOnboarding = aiState.hasLoadedData &&
        !aiState.prefs.onboardingCompleted &&
        aiState.accountSummaries.isEmpty() &&
        !aiState.prefs.demoDataLoaded &&
        aiState.monthlyTrend.all { it.incomePaise == 0L && it.expensePaise == 0L }
    LaunchedEffect(shouldAutoShowOnboarding) {
        if (shouldAutoShowOnboarding) showOnboardingGuide = true
    }
    val aiFabBottomPadding by animateDpAsState(
        targetValue = when {
            isOnActivity && activityFabIsMenu -> 104.dp
            isOnActivity || (isOnPlanning && planningHasFab) -> 88.dp
            else -> 16.dp
        },
        label = "ai_fab_bottom_padding"
    )
    val aiFabEndPadding by animateDpAsState(
        targetValue = if (isOnActivity && activityFabIsMenu) 32.dp else 16.dp,
        label = "ai_fab_end_padding"
    )
    val haptic = rememberHaptics()
    val railState = rememberWideNavigationRailState(WideNavigationRailValue.Collapsed)
    val railExpanded = railState.targetValue == WideNavigationRailValue.Expanded
    val coroutineScope = rememberCoroutineScope()

    fun navigateTopLevel(route: OpenFinanceRoute) {
        haptic(ExpressiveHaptic.Tap)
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
        }
        onConsumedRoute()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompact = maxWidth < 600.dp
        val isCompactHeight = maxHeight < 500.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (isCompact) {
                    ShortNavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        arrangement = ShortNavigationBarArrangement.EqualWeight,
                        windowInsets = ShortNavigationBarDefaults.windowInsets
                    ) {
                        TOP_LEVEL_DESTINATIONS.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            val showBadge = dest.route == OpenFinanceRoute.Activity && pendingDetectionCount > 0
                            ShortNavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                iconPosition = NavigationItemIconPosition.Top,
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    val iconVec = if (selected) dest.selectedIcon else dest.unselectedIcon
                                    if (showBadge) {
                                        BadgedBox(
                                            badge = {
                                                Badge(
                                                    containerColor = MaterialTheme.colorScheme.error,
                                                    contentColor = MaterialTheme.colorScheme.onError
                                                ) {
                                                    Text(if (pendingDetectionCount > 9) "9+" else "$pendingDetectionCount")
                                                }
                                            }
                                        ) {
                                            Icon(iconVec, contentDescription = null)
                                        }
                                    } else {
                                        Icon(iconVec, contentDescription = null)
                                    }
                                },
                                label = {
                                    Text(text = dest.label)
                                }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (!isCompact) {
                    WideNavigationRail(
                        state = railState,
                        colors = WideNavigationRailDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        arrangement = if (isCompactHeight) {
                            androidx.compose.foundation.layout.Arrangement.SpaceEvenly
                        } else {
                            androidx.compose.foundation.layout.Arrangement.Top
                        },
                        header = if (isCompactHeight) {
                            null
                        } else {
                            {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    IconButton(
                                        onClick = {
                                            haptic(ExpressiveHaptic.Tap)
                                            coroutineScope.launch { railState.toggle() }
                                        },
                                        shapes = appIconButtonShapes()
                                    ) {
                                        Icon(
                                            imageVector = if (railExpanded) Icons.AutoMirrored.Filled.MenuOpen else Icons.Filled.Menu,
                                            contentDescription = if (railExpanded) "Collapse navigation rail" else "Expand navigation rail"
                                        )
                                    }
                                    if (railExpanded) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "OPENFINANCE",
                                            style = ExpressiveTextStyles.eyebrow,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 4.dp)
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        TOP_LEVEL_DESTINATIONS.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            val showBadge = dest.route == OpenFinanceRoute.Activity && pendingDetectionCount > 0
                            WideNavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                railExpanded = railExpanded,
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    val iconVec = if (selected) dest.selectedIcon else dest.unselectedIcon
                                    if (showBadge) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(if (pendingDetectionCount > 9) "9+" else "$pendingDetectionCount")
                                                }
                                            }
                                        ) {
                                            Icon(iconVec, contentDescription = null)
                                        }
                                    } else {
                                        Icon(iconVec, contentDescription = null)
                                    }
                                },
                                label = { Text(dest.label) }
                            )
                        }
                    }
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
                                onNavigateToSettings = { navigateTopLevel(OpenFinanceRoute.Settings) }
                            )
                        }
                        composable<OpenFinanceRoute.Activity> {
                            val vm: ActivityViewModel = viewModel(factory = factory)
                            ActivityScreen(
                                viewModel = vm,
                                onFabMenuExpandedChange = { activityFabExpanded = it },
                                onFabIsMenuChange = { activityFabIsMenu = it }
                            )
                        }
                        composable<OpenFinanceRoute.Insights> {
                            InsightsScreen(
                                viewModel = sharedInsightsVm,
                                onOpenAiSettings = {
                                    openAiInSettings = true
                                    navigateTopLevel(OpenFinanceRoute.Settings)
                                },
                                onOpenSalarySettings = {
                                    openSalaryInSettings = true
                                    navigateTopLevel(OpenFinanceRoute.Settings)
                                },
                                showFloatingAiButton = false
                            )
                        }
                        composable<OpenFinanceRoute.Planning> {
                            val vm: PlanningViewModel = viewModel(factory = factory)
                            PlanningScreen(
                                viewModel = vm,
                                onAddFabVisibleChange = { planningHasFab = it }
                            )
                        }
                        composable<OpenFinanceRoute.Settings> {
                            val vm: SettingsViewModel = viewModel(factory = factory)
                            SettingsScreen(
                                viewModel = vm,
                                openAiConfigImmediately = openAiInSettings,
                                onConsumedAiShortcut = { openAiInSettings = false },
                                openSalaryImmediately = openSalaryInSettings,
                                onConsumedSalaryShortcut = { openSalaryInSettings = false },
                                onSalarySectionVisibleChange = { settingsInSalary = it },
                                onOpenOnboarding = { showOnboardingGuide = true }
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = !(isOnActivity && activityFabExpanded) &&
                            !(isOnPlanning && !planningHasFab) &&
                            !(isOnSettings && settingsInSalary),
                        enter = fadeIn() + scaleIn(initialScale = 0.85f),
                        exit = fadeOut() + scaleOut(targetScale = 0.85f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = aiFabEndPadding, bottom = aiFabBottomPadding)
                    ) {
                        FloatingAiButton(
                            loading = aiState.aiLoading,
                            hasConversation = aiState.aiChat.isNotEmpty(),
                            onClick = {
                                haptic(ExpressiveHaptic.Tap)
                                showAiChat = true
                            }
                        )
                    }
                }
            }
        }

        if (showOnboardingGuide) {
            com.example.ui.OnboardingIntroDialog(
                onOpenAccountsOrSettings = { navigateTopLevel(OpenFinanceRoute.Settings) },
                onComplete = {
                    showOnboardingGuide = false
                    onCompleteOnboarding()
                }
            )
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
