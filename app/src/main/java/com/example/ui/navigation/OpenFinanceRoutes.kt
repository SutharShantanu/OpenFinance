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
sealed interface OpenFinanceRoute {
    @Serializable data object Home : OpenFinanceRoute
    @Serializable data object Activity : OpenFinanceRoute
    @Serializable data object Insights : OpenFinanceRoute
    @Serializable data object Planning : OpenFinanceRoute
    @Serializable data object Settings : OpenFinanceRoute
    @Serializable data class Account(val id: String) : OpenFinanceRoute
}

data class TopLevelDestination(
    val route: OpenFinanceRoute,
    val label: String,
    val testTag: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val TOP_LEVEL_DESTINATIONS = listOf(
    TopLevelDestination(
        route = OpenFinanceRoute.Home,
        label = "Home",
        testTag = "nav_home",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home
    ),
    TopLevelDestination(
        route = OpenFinanceRoute.Activity,
        label = "Activity",
        testTag = "nav_activity",
        selectedIcon = Icons.AutoMirrored.Filled.ReceiptLong,
        unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong
    ),
    TopLevelDestination(
        route = OpenFinanceRoute.Insights,
        label = "Insights",
        testTag = "nav_insights",
        selectedIcon = Icons.Filled.Insights,
        unselectedIcon = Icons.Outlined.Insights
    ),
    TopLevelDestination(
        route = OpenFinanceRoute.Planning,
        label = "Planning",
        testTag = "nav_planning",
        selectedIcon = Icons.Filled.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth
    ),
    TopLevelDestination(
        route = OpenFinanceRoute.Settings,
        label = "Settings",
        testTag = "nav_settings",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
)
