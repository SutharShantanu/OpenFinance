package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.example.data.preferences.AccentPalette

@Immutable
data class FinancialColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val transfer: Color,
    val transferContainer: Color,
    val credit: Color,
    val creditContainer: Color,
    val onIncome: Color = Color.White,
    val onIncomeContainer: Color = Color.Black,
    val onExpense: Color = Color.White,
    val onExpenseContainer: Color = Color.Black,
    val onWarning: Color = Color.White,
    val onWarningContainer: Color = Color.Black,
    val onTransferContainer: Color = Color.Black,
    val onCreditContainer: Color = Color.Black
)

val LightFinancialColors = FinancialColors(
    income = Color(0xFF146C2E),
    incomeContainer = Color(0xFFC2F1CA),
    onIncomeContainer = Color(0xFF00210A),
    expense = Color(0xFFBA1A1A),
    expenseContainer = Color(0xFFFFDAD6),
    onExpenseContainer = Color(0xFF410002),
    warning = Color(0xFF8A5000),
    warningContainer = Color(0xFFFFDDB7),
    onWarningContainer = Color(0xFF2C1600),
    transfer = Color(0xFF0061A4),
    transferContainer = Color(0xFFD1E4FF),
    onTransferContainer = Color(0xFF001D36),
    credit = Color(0xFF7B4380),
    creditContainer = Color(0xFFFFD6FE),
    onCreditContainer = Color(0xFF310035)
)

val DarkFinancialColors = FinancialColors(
    income = Color(0xFF7CE293),
    incomeContainer = Color(0xFF0F5223),
    onIncome = Color(0xFF003914),
    onIncomeContainer = Color(0xFFC2F1CA),
    expense = Color(0xFFFFB4AB),
    expenseContainer = Color(0xFF93000A),
    onExpense = Color(0xFF690005),
    onExpenseContainer = Color(0xFFFFDAD6),
    warning = Color(0xFFFFB960),
    warningContainer = Color(0xFF693C00),
    onWarning = Color(0xFF492900),
    onWarningContainer = Color(0xFFFFDDB7),
    transfer = Color(0xFF9ECAFF),
    transferContainer = Color(0xFF00497D),
    onTransferContainer = Color(0xFFD1E4FF),
    credit = Color(0xFFEEB2F0),
    creditContainer = Color(0xFF612B67),
    onCreditContainer = Color(0xFFFFD6FE)
)

val LocalFinancialColors = staticCompositionLocalOf { LightFinancialColors }
val LocalReduceMotion = staticCompositionLocalOf { false }

val MaterialTheme.financialColors: FinancialColors
    @Composable
    @ReadOnlyComposable
    get() = LocalFinancialColors.current

private object ReducedMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

private object NoHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Edge-to-edge system bar icon & contrast controller based on actual surface luminance.
 */
@Composable
fun OpenFinanceStatusBarStyle(
    color: Color,
    useDarkIcons: Boolean = ColorUtils.calculateLuminance(color.toArgb()) > 0.5,
    navigationColor: Color? = null,
    useDarkNavigationIcons: Boolean = navigationColor
        ?.let { ColorUtils.calculateLuminance(it.toArgb()) > 0.5 }
        ?: useDarkIcons
) {
    val view = LocalView.current
    if (view.isInEditMode) return

    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = useDarkIcons
            if (navigationColor != null) {
                @Suppress("DEPRECATION")
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                isAppearanceLightNavigationBars = useDarkNavigationIcons
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OpenFinanceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    accentPalette: AccentPalette = AccentPalette.EMERALD_TEAL,
    amoledBlack: Boolean = false,
    fontChoice: String = "default",
    reduceMotion: Boolean = false,
    haptics: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val wallpaper = rememberWallpaperColors()
    val colorScheme = remember(context, darkTheme, dynamicColor, accentPalette, wallpaper, amoledBlack) {
        pickColorScheme(
            context = context,
            darkTheme = darkTheme,
            dynamicColor = dynamicColor,
            accentPalette = accentPalette,
            wallpaper = wallpaper,
            amoledBlack = amoledBlack
        )
    }

    OpenFinanceStatusBarStyle(
        color = colorScheme.background,
        navigationColor = colorScheme.surfaceContainer
    )

    val systemReduced = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val resolvedReduced = reduceMotion || systemReduced
    SideEffect { ExpressiveMotion.reduced = resolvedReduced }

    val financialColors = if (darkTheme) DarkFinancialColors else LightFinancialColors
    val systemHaptics = LocalHapticFeedback.current
    val typography = remember(fontChoice) { openFinanceTypography(fontChoice) }

    CompositionLocalProvider(
        LocalFinancialColors provides financialColors,
        LocalReduceMotion provides resolvedReduced,
        LocalHapticFeedback provides if (haptics) systemHaptics else NoHaptics
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = if (resolvedReduced) ReducedMotionScheme else MotionScheme.expressive(),
            typography = typography,
            shapes = OpenFinanceShapes,
            content = content
        )
    }
}
