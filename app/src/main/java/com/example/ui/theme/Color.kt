package com.example.ui.theme

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import com.example.data.preferences.AccentPalette
import kotlin.math.abs
import kotlin.math.hypot

// ── 1. OpenFinance Quiet Luxury (Stitch Design System — Light & Dark) ───────────
val EmeraldLightColorScheme = lightColorScheme(
    primary = Color(0xFF0F3D2E),
    onPrimary = Color(0xFFFAF9F5),
    primaryContainer = Color(0xFF1A523E),
    onPrimaryContainer = Color(0xFFD8EFE2),
    secondary = Color(0xFF4C5950),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E7DC),
    onSecondaryContainer = Color(0xFF1E2B22),
    tertiary = Color(0xFFC9E86B),
    onTertiary = Color(0xFF162008),
    tertiaryContainer = Color(0xFFE6F4B8),
    onTertiaryContainer = Color(0xFF1D280B),
    error = Color(0xFFA62626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9E2E2),
    onErrorContainer = Color(0xFF6E1414),
    background = Color(0xFFFAF9F5),
    onBackground = Color(0xFF171A17),
    surface = Color(0xFFFAF9F5),
    onSurface = Color(0xFF171A17),
    surfaceVariant = Color(0xFFE3E6DC),
    onSurfaceVariant = Color(0xFF5C615B),
    surfaceBright = Color(0xFFFAF9F5),
    surfaceDim = Color(0xFFE4E3DC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F2EC),
    surfaceContainer = Color(0xFFEAECE4),
    surfaceContainerHigh = Color(0xFFE1E4DA),
    surfaceContainerHighest = Color(0xFFD7DBD0),
    outline = Color(0xFF6E736C),
    outlineVariant = Color(0xFFE2E1D9),
    inverseSurface = Color(0xFF232724),
    inverseOnSurface = Color(0xFFF3F2EC),
    inversePrimary = Color(0xFF7CD4A7)
)

val EmeraldDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7CD4A7),
    onPrimary = Color(0xFF08291D),
    primaryContainer = Color(0xFF184434),
    onPrimaryContainer = Color(0xFFBEEAD2),
    secondary = Color(0xFFA6B5AA),
    onSecondary = Color(0xFF18241C),
    secondaryContainer = Color(0xFF272E29),
    onSecondaryContainer = Color(0xFFD6E0D8),
    tertiary = Color(0xFFBBE35C),
    onTertiary = Color(0xFF182206),
    tertiaryContainer = Color(0xFF324016),
    onTertiaryContainer = Color(0xFFD9F299),
    error = Color(0xFFF28B82),
    onError = Color(0xFF4A0E0E),
    errorContainer = Color(0xFF5C1B1B),
    onErrorContainer = Color(0xFFF9D6D3),
    background = Color(0xFF121413),
    onBackground = Color(0xFFECEDE8),
    surface = Color(0xFF121413),
    onSurface = Color(0xFFECEDE8),
    surfaceVariant = Color(0xFF2C312D),
    onSurfaceVariant = Color(0xFF9EA39C),
    surfaceBright = Color(0xFF2E332F),
    surfaceDim = Color(0xFF0D0F0E),
    surfaceContainerLowest = Color(0xFF0D0F0E),
    surfaceContainerLow = Color(0xFF181B19),
    surfaceContainer = Color(0xFF1F2320),
    surfaceContainerHigh = Color(0xFF282D29),
    surfaceContainerHighest = Color(0xFF323833),
    outline = Color(0xFF7D837C),
    outlineVariant = Color(0xFF2A2E2B),
    inverseSurface = Color(0xFFECEDE8),
    inverseOnSurface = Color(0xFF1F2320),
    inversePrimary = Color(0xFF0F3D2E)
)

// ── 2. Indigo Mint ─────────────────────────────────────────────────────────────
val IndigoLightColorScheme = lightColorScheme(
    primary = Color(0xFF4254B5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDFE1FF),
    onPrimaryContainer = Color(0xFF00105C),
    secondary = Color(0xFF236B59),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFABF2DC),
    onSecondaryContainer = Color(0xFF002119),
    tertiary = Color(0xFF7D4E70),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD8F0),
    onTertiaryContainer = Color(0xFF310B29),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1A1B23),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1A1B23),
    surfaceVariant = Color(0xFFE3E1EC),
    onSurfaceVariant = Color(0xFF454650),
    surfaceBright = Color(0xFFFBF8FF),
    surfaceDim = Color(0xFFDBD9E2),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F2FA),
    surfaceContainer = Color(0xFFEEECF5),
    surfaceContainerHigh = Color(0xFFE8E7EF),
    surfaceContainerHighest = Color(0xFFE2E1EA),
    outline = Color(0xFF767681),
    outlineVariant = Color(0xFFC6C5D0),
    inverseSurface = Color(0xFF2F3038),
    inverseOnSurface = Color(0xFFF1EFF8),
    inversePrimary = Color(0xFFBCC3FF)
)

val IndigoDarkColorScheme = darkColorScheme(
    primary = Color(0xFFBCC3FF),
    onPrimary = Color(0xFF072185),
    primaryContainer = Color(0xFF283B9C),
    onPrimaryContainer = Color(0xFFDFE1FF),
    secondary = Color(0xFF90D5C0),
    onSecondary = Color(0xFF00382C),
    secondaryContainer = Color(0xFF005141),
    onSecondaryContainer = Color(0xFFABF2DC),
    tertiary = Color(0xFFEEB5DC),
    onTertiary = Color(0xFF4A2040),
    tertiaryContainer = Color(0xFF633757),
    onTertiaryContainer = Color(0xFFFFD8F0),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF12131A),
    onBackground = Color(0xFFE3E1EA),
    surface = Color(0xFF12131A),
    onSurface = Color(0xFFE3E1EA),
    surfaceVariant = Color(0xFF454650),
    onSurfaceVariant = Color(0xFFC6C5D0),
    surfaceBright = Color(0xFF383941),
    surfaceDim = Color(0xFF12131A),
    surfaceContainerLowest = Color(0xFF0C0E14),
    surfaceContainerLow = Color(0xFF1A1B23),
    surfaceContainer = Color(0xFF1E1F27),
    surfaceContainerHigh = Color(0xFF282A32),
    surfaceContainerHighest = Color(0xFF33353D),
    outline = Color(0xFF90909A),
    outlineVariant = Color(0xFF454650),
    inverseSurface = Color(0xFFE3E1EA),
    inverseOnSurface = Color(0xFF2F3038),
    inversePrimary = Color(0xFF4254B5)
)

// ── 3. Terracotta Gold ─────────────────────────────────────────────────────────
val TerracottaLightColorScheme = lightColorScheme(
    primary = Color(0xFF9A4129),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBD1),
    onPrimaryContainer = Color(0xFF3B0900),
    secondary = Color(0xFF735A2C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDEA6),
    onSecondaryContainer = Color(0xFF271900),
    tertiary = Color(0xFF2C6756),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFB0EED8),
    onTertiaryContainer = Color(0xFF002119),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFFF8F6),
    onBackground = Color(0xFF221A17),
    surface = Color(0xFFFFF8F6),
    onSurface = Color(0xFF221A17),
    surfaceVariant = Color(0xFFF4DDD7),
    onSurfaceVariant = Color(0xFF52433F),
    surfaceBright = Color(0xFFFFF8F6),
    surfaceDim = Color(0xFFE7D7D3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF1ED),
    surfaceContainer = Color(0xFFFAEAE5),
    surfaceContainerHigh = Color(0xFFF4E4DF),
    surfaceContainerHighest = Color(0xFFEEE0DB),
    outline = Color(0xFF84736E),
    outlineVariant = Color(0xFFD7C2BC),
    inverseSurface = Color(0xFF382E2B),
    inverseOnSurface = Color(0xFFFFEDE8),
    inversePrimary = Color(0xFFFFB5A0)
)

val TerracottaDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFB5A0),
    onPrimary = Color(0xFF5E1704),
    primaryContainer = Color(0xFF7B2B15),
    onPrimaryContainer = Color(0xFFFFDBD1),
    secondary = Color(0xFFE3C289),
    onSecondary = Color(0xFF402D03),
    secondaryContainer = Color(0xFF594317),
    onSecondaryContainer = Color(0xFFFFDEA6),
    tertiary = Color(0xFF94D2BC),
    onTertiary = Color(0xFF00382B),
    tertiaryContainer = Color(0xFF0E4F40),
    onTertiaryContainer = Color(0xFFB0EED8),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1A120F),
    onBackground = Color(0xFFF0DFDB),
    surface = Color(0xFF1A120F),
    onSurface = Color(0xFFF0DFDB),
    surfaceVariant = Color(0xFF52433F),
    onSurfaceVariant = Color(0xFFD7C2BC),
    surfaceBright = Color(0xFF413734),
    surfaceDim = Color(0xFF1A120F),
    surfaceContainerLowest = Color(0xFF140D0B),
    surfaceContainerLow = Color(0xFF221A17),
    surfaceContainer = Color(0xFF271E1B),
    surfaceContainerHigh = Color(0xFF322825),
    surfaceContainerHighest = Color(0xFF3D332F),
    outline = Color(0xFFA08D87),
    outlineVariant = Color(0xFF52433F),
    inverseSurface = Color(0xFFF0DFDB),
    inverseOnSurface = Color(0xFF382E2B),
    inversePrimary = Color(0xFF9A4129)
)

// ── 4. Cobalt Slate ────────────────────────────────────────────────────────────
val CobaltLightColorScheme = lightColorScheme(
    primary = Color(0xFF1A5E9E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E4FF),
    onPrimaryContainer = Color(0xFF001C39),
    secondary = Color(0xFF4D6077),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD0E4FF),
    onSecondaryContainer = Color(0xFF081D31),
    tertiary = Color(0xFF754F6B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD7F2),
    onTertiaryContainer = Color(0xFF2C0E26),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF8F9FE),
    onBackground = Color(0xFF191C21),
    surface = Color(0xFFF8F9FE),
    onSurface = Color(0xFF191C21),
    surfaceVariant = Color(0xFFDFE3EC),
    onSurfaceVariant = Color(0xFF43474F),
    surfaceBright = Color(0xFFF8F9FE),
    surfaceDim = Color(0xFFD8DAE0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F4F9),
    surfaceContainer = Color(0xFFECEEF3),
    surfaceContainerHigh = Color(0xFFE6E8EE),
    surfaceContainerHighest = Color(0xFFE0E2E8),
    outline = Color(0xFF737780),
    outlineVariant = Color(0xFFC3C6D0),
    inverseSurface = Color(0xFF2E3136),
    inverseOnSurface = Color(0xFFEFF1F7),
    inversePrimary = Color(0xFFA2C9FF)
)

val CobaltDarkColorScheme = darkColorScheme(
    primary = Color(0xFFA2C9FF),
    onPrimary = Color(0xFF00315D),
    primaryContainer = Color(0xFF004884),
    onPrimaryContainer = Color(0xFFD3E4FF),
    secondary = Color(0xFFB5C8E3),
    onSecondary = Color(0xFF1F3247),
    secondaryContainer = Color(0xFF35485E),
    onSecondaryContainer = Color(0xFFD0E4FF),
    tertiary = Color(0xFFE4B6D6),
    onTertiary = Color(0xFF43223C),
    tertiaryContainer = Color(0xFF5C3853),
    onTertiaryContainer = Color(0xFFFFD7F2),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF111419),
    onBackground = Color(0xFFE0E2E8),
    surface = Color(0xFF111419),
    onSurface = Color(0xFFE0E2E8),
    surfaceVariant = Color(0xFF43474F),
    onSurfaceVariant = Color(0xFFC3C6D0),
    surfaceBright = Color(0xFF373A40),
    surfaceDim = Color(0xFF111419),
    surfaceContainerLowest = Color(0xFF0B0E13),
    surfaceContainerLow = Color(0xFF191C21),
    surfaceContainer = Color(0xFF1D2025),
    surfaceContainerHigh = Color(0xFF272A30),
    surfaceContainerHighest = Color(0xFF32353B),
    outline = Color(0xFF8D919A),
    outlineVariant = Color(0xFF43474F),
    inverseSurface = Color(0xFFE0E2E8),
    inverseOnSurface = Color(0xFF2E3136),
    inversePrimary = Color(0xFF1A5E9E)
)

/** Converts any dark scheme into pure-black OLED surfaces while preserving tonal container separation. */
fun ColorScheme.toAmoledBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0B0D),
    surfaceContainer = Color(0xFF121418),
    surfaceContainerHigh = Color(0xFF1A1D23),
    surfaceContainerHighest = Color(0xFF23272F),
    surfaceBright = Color(0xFF2B303A)
)

/** Swatches shown in Appearance settings so users can preview each static scheme. */
fun palettePreviewSwatches(palette: AccentPalette, dark: Boolean): Triple<Color, Color, Color> =
    when (palette) {
        AccentPalette.EMERALD_TEAL -> if (dark) {
            Triple(EmeraldDarkColorScheme.primary, EmeraldDarkColorScheme.primaryContainer, EmeraldDarkColorScheme.tertiaryContainer)
        } else {
            Triple(EmeraldLightColorScheme.primary, EmeraldLightColorScheme.primaryContainer, EmeraldLightColorScheme.tertiaryContainer)
        }
        AccentPalette.INDIGO_MINT -> if (dark) {
            Triple(IndigoDarkColorScheme.primary, IndigoDarkColorScheme.primaryContainer, IndigoDarkColorScheme.secondaryContainer)
        } else {
            Triple(IndigoLightColorScheme.primary, IndigoLightColorScheme.primaryContainer, IndigoLightColorScheme.secondaryContainer)
        }
        AccentPalette.TERRACOTTA_GOLD -> if (dark) {
            Triple(TerracottaDarkColorScheme.primary, TerracottaDarkColorScheme.primaryContainer, TerracottaDarkColorScheme.tertiaryContainer)
        } else {
            Triple(TerracottaLightColorScheme.primary, TerracottaLightColorScheme.primaryContainer, TerracottaLightColorScheme.tertiaryContainer)
        }
        AccentPalette.COBALT_SLATE -> if (dark) {
            Triple(CobaltDarkColorScheme.primary, CobaltDarkColorScheme.primaryContainer, CobaltDarkColorScheme.tertiaryContainer)
        } else {
            Triple(CobaltLightColorScheme.primary, CobaltLightColorScheme.primaryContainer, CobaltLightColorScheme.tertiaryContainer)
        }
    }

// ── Dynamic Wallpaper Fallback (Nothing OS / OEM monochrome fix) ───────────────
@Composable
internal fun rememberWallpaperColors(): WallpaperColors? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
    val context = LocalContext.current
    val manager = remember(context) { WallpaperManager.getInstance(context) }
    var colors by remember(manager) {
        mutableStateOf(runCatching { manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull())
    }
    DisposableEffect(manager) {
        val listener = WallpaperManager.OnColorsChangedListener { changed, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) colors = changed
        }
        runCatching {
            manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        }
        onDispose {
            runCatching { manager.removeOnColorsChangedListener(listener) }
        }
    }
    return colors
}

private class WallpaperTonalPalette(seed: Int, maxChroma: Double) {
    private val a: Double
    private val b: Double

    init {
        val lab = DoubleArray(3)
        ColorUtils.colorToLAB(seed, lab)
        val chroma = hypot(lab[1], lab[2])
        val scale = if (chroma > 0.001) minOf(1.0, maxChroma / chroma) else 0.0
        a = lab[1] * scale
        b = lab[2] * scale
    }

    fun tone(tone: Int): Color {
        val check = DoubleArray(3)
        var scale = 1.0
        while (true) {
            val argb = ColorUtils.LABToColor(tone.toDouble(), a * scale, b * scale)
            ColorUtils.colorToLAB(argb, check)
            if (abs(check[0] - tone) < 1.0 || scale < 0.05) return Color(argb)
            scale *= 0.85
        }
    }
}

internal fun wallpaperColorScheme(primary: Int, secondary: Int, tertiary: Int, dark: Boolean): ColorScheme {
    val p = WallpaperTonalPalette(primary, maxChroma = 48.0)
    val s = WallpaperTonalPalette(secondary, maxChroma = 32.0)
    val t = WallpaperTonalPalette(tertiary, maxChroma = 40.0)
    val n = WallpaperTonalPalette(primary, maxChroma = 6.0)
    val v = WallpaperTonalPalette(primary, maxChroma = 12.0)
    return if (dark) {
        darkColorScheme(
            primary = p.tone(80), onPrimary = p.tone(20),
            primaryContainer = p.tone(30), onPrimaryContainer = p.tone(90),
            secondary = s.tone(80), onSecondary = s.tone(20),
            secondaryContainer = s.tone(30), onSecondaryContainer = s.tone(90),
            tertiary = t.tone(80), onTertiary = t.tone(20),
            tertiaryContainer = t.tone(30), onTertiaryContainer = t.tone(90),
            surface = n.tone(6), onSurface = n.tone(90),
            surfaceVariant = v.tone(30), onSurfaceVariant = v.tone(80),
            surfaceContainerLowest = n.tone(4), surfaceContainerLow = n.tone(10),
            surfaceContainer = n.tone(12), surfaceContainerHigh = n.tone(17),
            surfaceContainerHighest = n.tone(22),
            surfaceBright = n.tone(24), surfaceDim = n.tone(6),
            background = n.tone(6), onBackground = n.tone(90),
            outline = v.tone(60), outlineVariant = v.tone(30),
            inverseSurface = n.tone(90), inverseOnSurface = n.tone(20),
            inversePrimary = p.tone(40)
        )
    } else {
        lightColorScheme(
            primary = p.tone(40), onPrimary = p.tone(100),
            primaryContainer = p.tone(90), onPrimaryContainer = p.tone(30),
            secondary = s.tone(40), onSecondary = s.tone(100),
            secondaryContainer = s.tone(90), onSecondaryContainer = s.tone(30),
            tertiary = t.tone(40), onTertiary = p.tone(100),
            tertiaryContainer = t.tone(90), onTertiaryContainer = t.tone(30),
            surface = n.tone(98), onSurface = n.tone(10),
            surfaceVariant = v.tone(90), onSurfaceVariant = v.tone(30),
            surfaceContainerLowest = n.tone(100), surfaceContainerLow = n.tone(96),
            surfaceContainer = n.tone(94), surfaceContainerHigh = n.tone(92),
            surfaceContainerHighest = n.tone(90),
            surfaceBright = n.tone(98), surfaceDim = n.tone(87),
            background = n.tone(98), onBackground = n.tone(10),
            outline = v.tone(50), outlineVariant = v.tone(80),
            inverseSurface = n.tone(20), inverseOnSurface = n.tone(95),
            inversePrimary = p.tone(80)
        )
    }
}

private fun isColourful(color: Color): Boolean {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    return hsv[1] >= 0.18f
}

internal fun pickColorScheme(
    context: Context,
    darkTheme: Boolean,
    dynamicColor: Boolean,
    accentPalette: AccentPalette,
    wallpaper: WallpaperColors?,
    amoledBlack: Boolean
): ColorScheme {
    val base = if (dynamicColor) {
        val dynamic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else null
        when {
            dynamic != null && isColourful(dynamic.primary) -> dynamic
            // WallpaperColors only exists on 8.1+ (rememberWallpaperColors returns null below that).
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && wallpaper != null && isColourful(Color(wallpaper.primaryColor.toArgb())) -> {
                val primary = wallpaper.primaryColor.toArgb()
                val secondary = wallpaper.secondaryColor?.toArgb() ?: primary
                val tertiary = wallpaper.tertiaryColor?.toArgb() ?: secondary
                wallpaperColorScheme(primary, secondary, tertiary, darkTheme)
            }
            else -> staticColorScheme(accentPalette, darkTheme)
        }
    } else {
        staticColorScheme(accentPalette, darkTheme)
    }
    return if (darkTheme && amoledBlack) base.toAmoledBlack() else base
}

internal fun staticColorScheme(palette: AccentPalette, darkTheme: Boolean): ColorScheme =
    when (palette) {
        AccentPalette.EMERALD_TEAL -> if (darkTheme) EmeraldDarkColorScheme else EmeraldLightColorScheme
        AccentPalette.INDIGO_MINT -> if (darkTheme) IndigoDarkColorScheme else IndigoLightColorScheme
        AccentPalette.TERRACOTTA_GOLD -> if (darkTheme) TerracottaDarkColorScheme else TerracottaLightColorScheme
        AccentPalette.COBALT_SLATE -> if (darkTheme) CobaltDarkColorScheme else CobaltLightColorScheme
    }

// ── Accessible Dynamic Financial Semantics (Stitch Design System, WCAG AA) ─────
val ColorScheme.success: Color
    get() = if (surface.luminance() > 0.5f) Color(0xFF145A3E) else Color(0xFF7CD4A7)

val ColorScheme.warning: Color
    get() = if (surface.luminance() > 0.5f) Color(0xFF875900) else Color(0xFFDFAD46)

val ColorScheme.financialPositive: Color
    get() = if (surface.luminance() > 0.5f) Color(0xFF145A3E) else Color(0xFF7CD4A7)

val ColorScheme.financialNegative: Color
    get() = if (surface.luminance() > 0.5f) Color(0xFFA62626) else Color(0xFFF28B82)

val ColorScheme.financialPositiveContainer: Color
    get() = if (surface.luminance() > 0.5f) Color(0xFFD8EFE2) else Color(0xFF184434)

val ColorScheme.financialNegativeContainer: Color
    get() = if (surface.luminance() > 0.5f) Color(0xFFF9E2E2) else Color(0xFF5C1B1B)
