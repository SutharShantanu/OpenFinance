package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.preferences.UserPreferences
import com.example.ui.AppLockOverlay
import com.example.ui.OpenFinanceViewModelFactory
import com.example.ui.navigation.OpenFinanceRoute
import com.example.ui.navigation.TOP_LEVEL_DESTINATIONS
import com.example.ui.screens.activity.ActivityScreen
import com.example.ui.screens.activity.ActivityViewModel
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.insights.InsightsScreen
import com.example.ui.screens.insights.InsightsViewModel
import com.example.ui.screens.planning.PlanningScreen
import com.example.ui.screens.planning.PlanningViewModel
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.OpenFinanceTheme
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope

class MainActivity : ComponentActivity() {
    private val smsPermissions = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted[android.Manifest.permission.READ_SMS] == true) {
            lifecycleScope.launch { (application as OpenFinanceApp).container.syncSmsNow() }
        }
    }

    override fun onResume() {
        super.onResume()
        val container = (application as OpenFinanceApp).container
        if (com.example.platform.detection.SmsInbox.hasPermission(this)) {
            lifecycleScope.launch { container.syncSmsNow() }
        } else if (!smsAsked) {
            smsAsked = true
            smsPermissions.launch(
                arrayOf(android.Manifest.permission.READ_SMS, android.Manifest.permission.RECEIVE_SMS)
            )
        }
    }

    private var smsAsked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as OpenFinanceApp
        val container = app.container
        val factory = OpenFinanceViewModelFactory(container)

        setContent {
            val prefs by container.preferencesRepository.preferences
                .collectAsStateWithLifecycle(initialValue = UserPreferences())
            var unlockedSession by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()

            OpenFinanceTheme(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColorEnabled,
                accentPalette = prefs.accentPalette
            ) {
                if (prefs.appLockEnabled && prefs.hasAppPin && !unlockedSession) {
                    AppLockOverlay(
                        onVerifyPin = { pin, onResult ->
                            scope.launch {
                                val ok = container.preferencesRepository.verifyPin(pin)
                                if (ok) unlockedSession = true
                                onResult(ok)
                            }
                        }
                    )
                } else {
                    OpenFinanceMainShell(factory = factory)
                }
            }
        }
    }
}

@Composable
private fun OpenFinanceMainShell(factory: OpenFinanceViewModelFactory) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    var openAiInSettings by remember { mutableStateOf(false) }

    fun navigateTopLevel(route: OpenFinanceRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 4.dp
                    ) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            TOP_LEVEL_DESTINATIONS.forEach { dest ->
                                val selected = currentDestination?.hasRoute(dest.route::class) == true
                                val iconScale by animateFloatAsState(
                                    targetValue = if (selected) 1.12f else 1f,
                                    animationSpec = ExpressiveMotion.spatialFast(),
                                    label = "nav_icon_scale_${dest.label}"
                                )
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    colors = NavigationBarItemDefaults.colors(
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary
                                    ),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label,
                                            modifier = Modifier.graphicsLayer {
                                                scaleX = iconScale
                                                scaleY = iconScale
                                            }
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        TOP_LEVEL_DESTINATIONS.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            val iconScale by animateFloatAsState(
                                targetValue = if (selected) 1.12f else 1f,
                                animationSpec = ExpressiveMotion.spatialFast(),
                                label = "rail_icon_scale_${dest.label}"
                            )
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                        modifier = Modifier.graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = OpenFinanceRoute.Home,
                        enterTransition = { fadeIn(ExpressiveMotion.effectsDefault()) },
                        exitTransition = { fadeOut(ExpressiveMotion.effectsFast()) }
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
                            ActivityScreen(viewModel = vm)
                        }
                        composable<OpenFinanceRoute.Insights> {
                            val vm: InsightsViewModel = viewModel(factory = factory)
                            InsightsScreen(
                                viewModel = vm,
                                onOpenAiSettings = {
                                    openAiInSettings = true
                                    navigateTopLevel(OpenFinanceRoute.Settings)
                                }
                            )
                        }
                        composable<OpenFinanceRoute.Planning> {
                            val vm: PlanningViewModel = viewModel(factory = factory)
                            PlanningScreen(viewModel = vm)
                        }
                        composable<OpenFinanceRoute.Settings> {
                            val vm: SettingsViewModel = viewModel(factory = factory)
                            SettingsScreen(
                                viewModel = vm,
                                openAiConfigImmediately = openAiInSettings,
                                onConsumedAiShortcut = { openAiInSettings = false }
                            )
                        }
                    }
                }
            }
        }
    }
}
