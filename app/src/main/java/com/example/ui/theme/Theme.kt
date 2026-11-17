package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.data.preferences.AccentPalette
import com.example.data.preferences.ThemeMode

@Immutable
data class FinancialColors(
    val income: Color,
    val onIncomeContainer: Color,
    val incomeContainer: Color,
    val expense: Color,
    val onExpenseContainer: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val info: Color,
    val infoContainer: Color
)

private val LightFinancialColors = FinancialColors(
    income = Color(0xFF0A7E5C),
    onIncomeContainer = Color(0xFF002116),
    incomeContainer = Color(0xFFD0F5E8),
    expense = Color(0xFFC62828),
    onExpenseContainer = Color(0xFF410002),
    expenseContainer = Color(0xFFFFE4E2),
    warning = Color(0xFFB45309),
    warningContainer = Color(0xFFFEF3C7),
    info = Color(0xFF0369A1),
    infoContainer = Color(0xFFE0F2FE)
)

private val DarkFinancialColors = FinancialColors(
    income = Color(0xFF5CE0B5),
    onIncomeContainer = Color(0xFFD0F5E8),
    incomeContainer = Color(0xFF004D36),
    expense = Color(0xFFFF8A80),
    onExpenseContainer = Color(0xFFFFDAD6),
    expenseContainer = Color(0xFF6B1414),
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0xFF5C3A06),
    info = Color(0xFF7DD3FC),
    infoContainer = Color(0xFF0C4A6E)
)

val LocalFinancialColors = staticCompositionLocalOf { LightFinancialColors }

@Composable
fun OpenFinanceTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    accentPalette: AccentPalette = AccentPalette.EMERALD_TEAL,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> staticColorSchemeFor(accentPalette, darkTheme)
    }

    val financialColors = if (darkTheme) DarkFinancialColors else LightFinancialColors

    CompositionLocalProvider(LocalFinancialColors provides financialColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = OpenFinanceTypography,
            shapes = OpenFinanceShapes,
            content = content
        )
    }
}
