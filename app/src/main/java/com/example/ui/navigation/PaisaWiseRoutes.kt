package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

@Serializable
sealed interface PaisaWiseRoute {
    @Serializable data object Home : PaisaWiseRoute
    @Serializable data object Activity : PaisaWiseRoute
    @Serializable data object Insights : PaisaWiseRoute
    @Serializable data object Planning : PaisaWiseRoute
    @Serializable data object Settings : PaisaWiseRoute
}

data class TopLevelDestination(
    val route: PaisaWiseRoute,
    val label: String,
    val testTag: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val TOP_LEVEL_DESTINATIONS = listOf(
    TopLevelDestination(
        route = PaisaWiseRoute.Home,
        label = "Home",
        testTag = "nav_home",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home
    ),
    TopLevelDestination(
        route = PaisaWiseRoute.Activity,
        label = "Activity",
        testTag = "nav_activity",
        selectedIcon = Icons.AutoMirrored.Filled.ReceiptLong,
        unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong
    ),
    TopLevelDestination(
        route = PaisaWiseRoute.Insights,
        label = "Insights",
        testTag = "nav_insights",
        selectedIcon = Icons.Filled.Insights,
        unselectedIcon = Icons.Outlined.Insights
    ),
    TopLevelDestination(
        route = PaisaWiseRoute.Planning,
        label = "Planning",
        testTag = "nav_planning",
        selectedIcon = Icons.Filled.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth
    ),
    TopLevelDestination(
        route = PaisaWiseRoute.Settings,
        label = "Settings",
        testTag = "nav_settings",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
)
