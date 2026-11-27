package com.example.ui.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

private const val GoogleSansFlexRoundness = 100f

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun flexFont(
    weight: FontWeight,
    width: Float = 100f,
    round: Float = GoogleSansFlexRoundness
) = Font(
    resId = R.font.google_sans_flex,
    weight = weight,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight.weight),
        FontVariation.width(width),
        FontVariation.Setting("ROND", round)
    )
)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun monoFont(weight: FontWeight) = Font(
    resId = R.font.jetbrains_mono,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

private val supportedWeights = listOf(
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.SemiBold,
    FontWeight.Bold,
    FontWeight.ExtraBold
)

/** Google Sans Flex standard cut for readable body, navigation, and controls. */
val BodyFontFamily = FontFamily(supportedWeights.map { flexFont(it) })

/** Slightly wider Google Sans Flex optical cut for Pixel/M3E titles & hero headlines. */
val DisplayFontFamily = FontFamily(supportedWeights.map { flexFont(it, width = 112f) })

/** Wide Google Sans Flex display cut for Hero balance headers. */
val DisplayWideFontFamily = FontFamily(supportedWeights.map { flexFont(it, width = 122f) })

/** JetBrains Mono variable font for tabular financial figures, eyebrows, and receipts. */
val JetBrainsMonoFamily = FontFamily(supportedWeights.map { monoFont(it) })

val MoneyFontFamily = JetBrainsMonoFamily

private fun textStyle(
    family: FontFamily,
    weight: FontWeight,
    size: Int,
    lineHeight: Int,
    letterSpacing: Double = 0.0,
    noFontPad: Boolean = false,
    featureSettings: String? = null
) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = letterSpacing.sp,
    fontFeatureSettings = featureSettings,
    platformStyle = if (noFontPad) PlatformTextStyle(includeFontPadding = false) else null
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val OpenFinanceTypography = Typography(
    displayLarge = textStyle(DisplayWideFontFamily, FontWeight.Bold, 54, 60, -0.4, noFontPad = true, featureSettings = "tnum"),
    displayMedium = textStyle(DisplayWideFontFamily, FontWeight.Bold, 42, 48, -0.25, noFontPad = true, featureSettings = "tnum"),
    displaySmall = textStyle(DisplayFontFamily, FontWeight.Bold, 34, 42, -0.15, featureSettings = "tnum"),
    headlineLarge = textStyle(DisplayFontFamily, FontWeight.Bold, 30, 38, -0.1),
    headlineMedium = textStyle(DisplayFontFamily, FontWeight.Bold, 26, 34, -0.05),
    headlineSmall = textStyle(DisplayFontFamily, FontWeight.SemiBold, 22, 30, 0.0),
    titleLarge = textStyle(BodyFontFamily, FontWeight.SemiBold, 20, 26, 0.0),
    titleMedium = textStyle(BodyFontFamily, FontWeight.SemiBold, 16, 22, 0.1),
    titleSmall = textStyle(BodyFontFamily, FontWeight.SemiBold, 14, 20, 0.1),
    bodyLarge = textStyle(BodyFontFamily, FontWeight.Normal, 16, 24, 0.15),
    bodyMedium = textStyle(BodyFontFamily, FontWeight.Normal, 14, 20, 0.2),
    bodySmall = textStyle(BodyFontFamily, FontWeight.Normal, 12, 16, 0.25),
    labelLarge = textStyle(BodyFontFamily, FontWeight.SemiBold, 14, 20, 0.1),
    labelMedium = textStyle(BodyFontFamily, FontWeight.SemiBold, 12, 16, 0.4),
    labelSmall = textStyle(BodyFontFamily, FontWeight.SemiBold, 11, 16, 0.45),

    // M3 Expressive emphasized scale (heavier optical cuts & tighter tracking)
    displayLargeEmphasized = textStyle(DisplayWideFontFamily, FontWeight.ExtraBold, 54, 60, -0.5, noFontPad = true, featureSettings = "tnum"),
    displayMediumEmphasized = textStyle(DisplayWideFontFamily, FontWeight.ExtraBold, 42, 48, -0.3, noFontPad = true, featureSettings = "tnum"),
    displaySmallEmphasized = textStyle(DisplayWideFontFamily, FontWeight.ExtraBold, 34, 42, -0.2, featureSettings = "tnum"),
    headlineLargeEmphasized = textStyle(DisplayWideFontFamily, FontWeight.ExtraBold, 30, 38, -0.2),
    headlineMediumEmphasized = textStyle(DisplayFontFamily, FontWeight.ExtraBold, 26, 34, -0.15),
    headlineSmallEmphasized = textStyle(DisplayFontFamily, FontWeight.Bold, 22, 30, -0.1),
    titleLargeEmphasized = textStyle(DisplayFontFamily, FontWeight.Bold, 20, 26, -0.05),
    titleMediumEmphasized = textStyle(BodyFontFamily, FontWeight.Bold, 16, 22, 0.05),
    titleSmallEmphasized = textStyle(BodyFontFamily, FontWeight.Bold, 14, 20, 0.05),
    bodyLargeEmphasized = textStyle(BodyFontFamily, FontWeight.Medium, 16, 24, 0.1),
    bodyMediumEmphasized = textStyle(BodyFontFamily, FontWeight.Medium, 14, 20, 0.15),
    bodySmallEmphasized = textStyle(BodyFontFamily, FontWeight.Medium, 12, 16, 0.2),
    labelLargeEmphasized = textStyle(BodyFontFamily, FontWeight.Bold, 14, 20, 0.1),
    labelMediumEmphasized = textStyle(BodyFontFamily, FontWeight.Bold, 12, 16, 0.35),
    labelSmallEmphasized = textStyle(BodyFontFamily, FontWeight.Bold, 11, 16, 0.4)
)

val FontChoices: List<Triple<String, String, FontFamily>> by lazy {
    listOf(
        Triple("default", "Google Sans Flex", BodyFontFamily),
        Triple("mono", "JetBrains Mono", JetBrainsMonoFamily)
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun openFinanceTypography(fontChoice: String): Typography {
    if (fontChoice == "default") return OpenFinanceTypography
    val family = FontChoices.firstOrNull { it.first == fontChoice }?.third ?: return OpenFinanceTypography
    fun TextStyle.withFamily() = copy(fontFamily = family)
    return with(OpenFinanceTypography) {
        Typography(
            displayLarge = displayLarge.withFamily(),
            displayMedium = displayMedium.withFamily(),
            displaySmall = displaySmall.withFamily(),
            headlineLarge = headlineLarge.withFamily(),
            headlineMedium = headlineMedium.withFamily(),
            headlineSmall = headlineSmall.withFamily(),
            titleLarge = titleLarge.withFamily(),
            titleMedium = titleMedium.withFamily(),
            titleSmall = titleSmall.withFamily(),
            bodyLarge = bodyLarge.withFamily(),
            bodyMedium = bodyMedium.withFamily(),
            bodySmall = bodySmall.withFamily(),
            labelLarge = labelLarge.withFamily(),
            labelMedium = labelMedium.withFamily(),
            labelSmall = labelSmall.withFamily(),
            displayLargeEmphasized = displayLargeEmphasized.withFamily(),
            displayMediumEmphasized = displayMediumEmphasized.withFamily(),
            displaySmallEmphasized = displaySmallEmphasized.withFamily(),
            headlineLargeEmphasized = headlineLargeEmphasized.withFamily(),
            headlineMediumEmphasized = headlineMediumEmphasized.withFamily(),
            headlineSmallEmphasized = headlineSmallEmphasized.withFamily(),
            titleLargeEmphasized = titleLargeEmphasized.withFamily(),
            titleMediumEmphasized = titleMediumEmphasized.withFamily(),
            titleSmallEmphasized = titleSmallEmphasized.withFamily(),
            bodyLargeEmphasized = bodyLargeEmphasized.withFamily(),
            bodyMediumEmphasized = bodyMediumEmphasized.withFamily(),
            bodySmallEmphasized = bodySmallEmphasized.withFamily(),
            labelLargeEmphasized = labelLargeEmphasized.withFamily(),
            labelMediumEmphasized = labelMediumEmphasized.withFamily(),
            labelSmallEmphasized = labelSmallEmphasized.withFamily()
        )
    }
}

object ExpressiveTextStyles {
    val numeralLarge = TextStyle(
        fontFamily = DisplayWideFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )
    val numeralMedium = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    )
    val numeralSmall = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    )
    val eyebrow = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.1.sp
    )
    val dataMedium = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
    )
    val dataSmall = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontFeatureSettings = "tnum"
    )
}
