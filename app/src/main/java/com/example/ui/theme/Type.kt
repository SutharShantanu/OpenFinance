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

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun albertSansFont(weight: FontWeight) = Font(
    resId = R.font.albert_sans,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun commissionerFont(weight: FontWeight) = Font(
    resId = R.font.commissioner,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun sourceCodeProFont(weight: FontWeight) = Font(
    resId = R.font.source_code_pro,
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

/** Official OpenFinance Stitch display family (Albert Sans, SIL OFL, bundled offline). */
val AlbertSansFamily = FontFamily(supportedWeights.map { albertSansFont(it) })

/** Official OpenFinance Stitch body & UI label family (Commissioner, SIL OFL, bundled offline). */
val CommissionerFamily = FontFamily(supportedWeights.map { commissionerFont(it) })

/** Official OpenFinance Stitch monospace/telemetry family (Source Code Pro, SIL OFL, bundled offline). */
val SourceCodeProFamily = FontFamily(supportedWeights.map { sourceCodeProFont(it) })

/** Google Sans Flex family preserved for users who select the legacy font choice in Appearance settings. */
val GoogleSansFlexFamily = FontFamily(supportedWeights.map { flexFont(it) })

/** Body, navigation, and controls use Commissioner (Stitch design system). */
val BodyFontFamily = CommissionerFamily

/** Headlines, titles, and screen headings use Albert Sans (Stitch design system). */
val DisplayFontFamily = AlbertSansFamily

/** Hero balance headers use Albert Sans with tabular numerals. */
val DisplayWideFontFamily = AlbertSansFamily

/** JetBrains Mono preserved as an optional choice and legacy alias. */
val JetBrainsMonoFamily = FontFamily(supportedWeights.map { monoFont(it) })

/** Identifiers, UPI refs, masked account numbers, and financial figures use Source Code Pro. */
val MoneyFontFamily = SourceCodeProFamily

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

/**
 * M3 type scale (sizes, line heights, tracking from the spec). Baseline display/headline/body are
 * Regular and title/label Medium; each emphasized style keeps the same size and font family and is
 * only heavier, so emphasis marks the exception instead of being the default.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val OpenFinanceTypography = Typography(
    displayLarge = textStyle(DisplayWideFontFamily, FontWeight.Normal, 57, 64, -0.25, noFontPad = true, featureSettings = "tnum"),
    displayMedium = textStyle(DisplayWideFontFamily, FontWeight.Normal, 45, 52, 0.0, noFontPad = true, featureSettings = "tnum"),
    displaySmall = textStyle(DisplayWideFontFamily, FontWeight.Normal, 36, 44, 0.0, featureSettings = "tnum"),
    headlineLarge = textStyle(DisplayFontFamily, FontWeight.Normal, 32, 40, 0.0),
    headlineMedium = textStyle(DisplayFontFamily, FontWeight.Normal, 28, 36, 0.0),
    headlineSmall = textStyle(DisplayFontFamily, FontWeight.Normal, 24, 32, 0.0),
    titleLarge = textStyle(BodyFontFamily, FontWeight.Normal, 22, 28, 0.0),
    titleMedium = textStyle(BodyFontFamily, FontWeight.Medium, 16, 24, 0.15),
    titleSmall = textStyle(BodyFontFamily, FontWeight.Medium, 14, 20, 0.1),
    bodyLarge = textStyle(BodyFontFamily, FontWeight.Normal, 16, 24, 0.5),
    bodyMedium = textStyle(BodyFontFamily, FontWeight.Normal, 14, 20, 0.25),
    bodySmall = textStyle(BodyFontFamily, FontWeight.Normal, 12, 16, 0.4),
    labelLarge = textStyle(BodyFontFamily, FontWeight.Medium, 14, 20, 0.1),
    labelMedium = textStyle(BodyFontFamily, FontWeight.Medium, 12, 16, 0.5),
    labelSmall = textStyle(BodyFontFamily, FontWeight.Medium, 12, 16, 0.4),

    displayLargeEmphasized = textStyle(DisplayWideFontFamily, FontWeight.SemiBold, 57, 64, -0.25, noFontPad = true, featureSettings = "tnum"),
    displayMediumEmphasized = textStyle(DisplayWideFontFamily, FontWeight.SemiBold, 45, 52, 0.0, noFontPad = true, featureSettings = "tnum"),
    displaySmallEmphasized = textStyle(DisplayWideFontFamily, FontWeight.SemiBold, 36, 44, 0.0, featureSettings = "tnum"),
    headlineLargeEmphasized = textStyle(DisplayFontFamily, FontWeight.SemiBold, 32, 40, 0.0),
    headlineMediumEmphasized = textStyle(DisplayFontFamily, FontWeight.SemiBold, 28, 36, 0.0),
    headlineSmallEmphasized = textStyle(DisplayFontFamily, FontWeight.SemiBold, 24, 32, 0.0),
    titleLargeEmphasized = textStyle(BodyFontFamily, FontWeight.SemiBold, 22, 28, 0.0),
    titleMediumEmphasized = textStyle(BodyFontFamily, FontWeight.Bold, 16, 24, 0.15),
    titleSmallEmphasized = textStyle(BodyFontFamily, FontWeight.Bold, 14, 20, 0.1),
    bodyLargeEmphasized = textStyle(BodyFontFamily, FontWeight.Medium, 16, 24, 0.5),
    bodyMediumEmphasized = textStyle(BodyFontFamily, FontWeight.Medium, 14, 20, 0.25),
    bodySmallEmphasized = textStyle(BodyFontFamily, FontWeight.Medium, 12, 16, 0.4),
    labelLargeEmphasized = textStyle(BodyFontFamily, FontWeight.Bold, 14, 20, 0.1),
    labelMediumEmphasized = textStyle(BodyFontFamily, FontWeight.Bold, 12, 16, 0.5),
    labelSmallEmphasized = textStyle(BodyFontFamily, FontWeight.Bold, 12, 16, 0.4)
)

val FontChoices: List<Triple<String, String, FontFamily>> by lazy {
    listOf(
        Triple("default", "Albert Sans & Commissioner", BodyFontFamily),
        Triple("google_sans_flex", "Google Sans Flex", GoogleSansFlexFamily),
        Triple("mono", "Source Code Pro", SourceCodeProFamily),
        Triple("jetbrains_mono", "JetBrains Mono", JetBrainsMonoFamily)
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
        fontFamily = SourceCodeProFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    )
    val numeralSmall = TextStyle(
        fontFamily = SourceCodeProFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    )
    val eyebrow = TextStyle(
        fontFamily = SourceCodeProFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.8.sp
    )
    val dataMedium = TextStyle(
        fontFamily = SourceCodeProFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
    )
    val dataSmall = TextStyle(
        fontFamily = SourceCodeProFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    )
}
