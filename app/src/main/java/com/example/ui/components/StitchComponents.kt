package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.MonthlyCashFlowSummary
import com.example.ui.navigation.OpenFinanceRoute
import com.example.ui.navigation.TopLevelDestination
import com.example.ui.theme.BodyFontFamily
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.MoneyFontFamily

/**
 * OpenFinance Stitch design-system primitives.
 *
 * Editorial typography (Albert Sans display / Commissioner body / Source Code Pro telemetry),
 * warm flat surfaces, hairline dividers, 48dp minimum touch targets and restrained tonal bands.
 */
object StitchTextStyles {
    private fun style(
        family: FontFamily,
        weight: FontWeight,
        size: Int,
        line: Int,
        tracking: Double = 0.0,
        tnum: Boolean = false
    ) = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = tracking.sp,
        fontFeatureSettings = if (tnum) "tnum" else null
    )

    val displayMobile = style(DisplayFontFamily, FontWeight.Bold, 32, 38, -0.5, tnum = true)
    val headlineLg = style(DisplayFontFamily, FontWeight.SemiBold, 24, 30, -0.25)
    val headlineMd = style(DisplayFontFamily, FontWeight.SemiBold, 20, 26, -0.15)
    val titleLg = style(DisplayFontFamily, FontWeight.SemiBold, 18, 24)
    val wordmark = style(DisplayFontFamily, FontWeight.SemiBold, 16, 22)
    val titleMd = style(BodyFontFamily, FontWeight.SemiBold, 16, 22, tnum = true)
    val bodyLg = style(BodyFontFamily, FontWeight.Normal, 16, 24)
    val bodyMd = style(BodyFontFamily, FontWeight.Normal, 14, 20, 0.1)
    val bodySm = style(BodyFontFamily, FontWeight.Normal, 12, 16, 0.2)
    val labelLg = style(BodyFontFamily, FontWeight.SemiBold, 14, 20)
    val labelMd = style(BodyFontFamily, FontWeight.Medium, 12, 16, 0.3)
    val labelSm = style(BodyFontFamily, FontWeight.Medium, 12, 14, 0.3)
    val monoMd = style(MoneyFontFamily, FontWeight.Medium, 13, 18, tnum = true)
    val monoSm = style(MoneyFontFamily, FontWeight.Medium, 12, 14, tnum = true)
    val eyebrow = style(MoneyFontFamily, FontWeight.Medium, 12, 16, 1.1)
}

/** App-wide header actions supplied by the shell, so every primary route shows the same AI and theme buttons. */
@Immutable
data class StitchShellActions(
    val onOpenAi: (() -> Unit)? = null,
    val aiBusy: Boolean = false,
    val onToggleTheme: (() -> Unit)? = null
)

val LocalStitchShell = staticCompositionLocalOf { StitchShellActions() }

@Composable
fun StitchTopBar(
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val shell = LocalStitchShell.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "OpenFinance",
                style = StitchTextStyles.wordmark,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            trailing()
            shell.onOpenAi?.let { openAi ->
                StitchIconButton(
                    icon = Icons.Filled.AutoAwesome,
                    contentDescription = if (shell.aiBusy) "AI assistant is answering" else "Open AI assistant chat",
                    onClick = openAi,
                    tint = if (shell.aiBusy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    testTag = "stitch_ai_button"
                )
            }
            shell.onToggleTheme?.let { toggle ->
                StitchIconButton(
                    icon = Icons.Filled.Contrast,
                    contentDescription = "Switch light or dark theme",
                    onClick = toggle
                )
            }
        }
    }
}

/** Header for a page opened from one of the five primary routes. */
@Composable
fun StitchSubHeader(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(start = if (onBack != null) 4.dp else 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            StitchIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
                tint = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = title,
            style = StitchTextStyles.headlineMd,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
        )
        actions()
    }
}

/** Page title with a small context line above it. */
@Composable
fun StitchMasthead(
    context: String,
    title: String,
    modifier: Modifier = Modifier,
    contextStyle: TextStyle = StitchTextStyles.bodySm,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = context, style = contextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                text = title,
                style = StitchTextStyles.headlineLg,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
        }
        trailing()
    }
}

/** Previous / next month arrows. */
@Composable
fun StitchMonthArrows(onPrev: () -> Unit, onNext: () -> Unit) {
    StitchIconButton(
        icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
        contentDescription = "Previous month",
        testTag = "month_prev_button",
        onClick = onPrev
    )
    StitchIconButton(
        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = "Next month",
        testTag = "month_next_button",
        onClick = onNext
    )
}

@Composable
fun StitchChevron() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp)
    )
}

/** Income (green) and expense (grey) lines over the given months. */
@Composable
fun StitchCashFlowLines(summaries: List<MonthlyCashFlowSummary>, masked: Boolean, modifier: Modifier = Modifier) {
    val income = LocalFinancialColors.current.income
    val expense = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val marker = MaterialTheme.colorScheme.tertiary
    val description = if (masked) "Cash flow chart, amounts hidden" else summaries.joinToString("; ") {
        "${it.monthKey}: income ${MoneyFormatter.formatCompactPaise(it.incomePaise)}, expenses ${MoneyFormatter.formatCompactPaise(it.expensePaise)}"
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
            .semantics { contentDescription = description }
    ) {
        val pad = 8.dp.toPx()
        listOf(0.1f, 0.5f, 1f).forEach { f ->
            val y = pad + (size.height - 2 * pad) * f
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        // Hidden balances: no lines, since their shape would still reveal how money moved.
        if (masked || summaries.size < 2) return@Canvas
        val max = summaries.maxOf { maxOf(it.incomePaise, it.expensePaise) }.coerceAtLeast(1L).toFloat()
        fun draw(color: Color, fill: Color, value: (MonthlyCashFlowSummary) -> Long) {
            val points = summaries.mapIndexed { i, m ->
                Offset(
                    pad + (size.width - 2 * pad) * i / (summaries.size - 1),
                    pad + (size.height - 2 * pad) * (1f - value(m) / max)
                )
            }
            points.zipWithNext { a, b -> drawLine(color, a, b, 2.dp.toPx(), StrokeCap.Round) }
            drawCircle(color, 5.dp.toPx(), points.last())
            drawCircle(fill, 3.dp.toPx(), points.last())
        }
        draw(expense, expense) { it.expensePaise }
        draw(income, marker) { it.incomePaise }
    }
}

@Composable
fun StitchIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    badgeCount: Int = 0,
    testTag: String? = null
) {
    val tagged = if (testTag != null) modifier.testTag(testTag) else modifier
    Box(
        modifier = tagged
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (badgeCount > 0) {
            BadgedBox(
                badge = {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ) {
                        Text(if (badgeCount > 9) "9+" else "$badgeCount", modifier = Modifier.semantics { this.contentDescription = "$badgeCount new" })
                    }
                }
            ) {
                Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(20.dp))
            }
        } else {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun StitchTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    testTag: String? = null
) {
    val tagged = if (testTag != null) modifier.testTag(testTag) else modifier
    Box(
        modifier = tagged
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = StitchTextStyles.labelMd,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StitchSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = StitchTextStyles.headlineMd,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (actionLabel != null && onActionClick != null) {
            StitchTextAction(text = actionLabel, onClick = onActionClick)
        }
    }
}

@Composable
fun StitchHairline(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.outlineVariant
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(color)
    )
}

@Composable
fun StitchVerticalHairline(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.outlineVariant
) {
    Box(
        modifier = modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(color)
    )
}

@Composable
fun StitchTonalBand(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
fun StitchListRow(
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    titleStyle: TextStyle = StitchTextStyles.titleMd,
    showTopDivider: Boolean = false,
    showBottomDivider: Boolean = false
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopDivider) StitchHairline()
        val rowBase = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(
                if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
            )
            .padding(vertical = 12.dp)
        Row(
            modifier = rowBase,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = titleStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (largeText()) 3 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!supporting.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = supporting,
                        style = StitchTextStyles.bodySm,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (largeText()) 6 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            }
        }
        if (showBottomDivider) StitchHairline()
    }
}

@Composable
fun StitchDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .background(color, CircleShape)
    )
}

@Composable
fun StitchPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.semantics { role = Role.Button }.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text = text, style = StitchTextStyles.labelLg, maxLines = 1)
        }
    }
}

@Composable
fun StitchProgressTrack(
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    height: Dp = 6.dp
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(activeColor, RoundedCornerShape(50))
        )
    }
}

data class StitchTab(
    val label: String,
    val testTag: String? = null
)

@Composable
fun StitchUnderlineTabs(
    tabs: List<StitchTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    fillWidth: Boolean = true
) {
    Row(
        modifier = (if (fillWidth) modifier.fillMaxWidth() else modifier)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.Start
    ) {
        tabs.forEachIndexed { index, tab ->
            val selected = index == selectedIndex
            val tagged = if (tab.testTag != null) Modifier.testTag(tab.testTag) else Modifier
            Column(
                modifier = Modifier
                    .then(tagged)
                    .width(IntrinsicSize.Max)
                    .height(48.dp)
                    .selectable(selected = selected, role = Role.Tab) { onSelect(index) }
                    .padding(horizontal = if (compact) 6.dp else 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = StitchTextStyles.labelMd,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                )
            }
        }
    }
}

@Composable
fun StitchSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val tagged = if (testTag != null) modifier.testTag(testTag) else modifier
    Surface(
        modifier = tagged
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = StitchTextStyles.bodyMd,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clearAndSetSemantics { }
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = StitchTextStyles.bodyMd.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = placeholder }
                )
            }
            if (value.isNotEmpty()) {
                StitchIconButton(
                    icon = Icons.Filled.Close,
                    contentDescription = "Clear search",
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(Modifier.width(12.dp))
            }
        }
    }
}

@Composable
fun StitchAmount(
    paise: Long,
    masked: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = StitchTextStyles.titleMd,
    color: Color = MaterialTheme.colorScheme.onSurface,
    compact: Boolean = false,
    showPlusForPositive: Boolean = false,
    absolute: Boolean = false
) {
    val fin = LocalFinancialColors.current
    val resolvedColor = when {
        masked -> MaterialTheme.colorScheme.onSurfaceVariant
        showPlusForPositive && paise > 0L -> fin.income
        !absolute && paise < 0L -> fin.expense
        else -> color
    }
    val formatted = remember(paise, masked, compact, showPlusForPositive) {
        when {
            masked -> "₹ •••••"
            compact -> MoneyFormatter.formatCompactPaise(paise, masked = false)
            else -> MoneyFormatter.formatPaise(paise, masked = false, showPlusSign = showPlusForPositive && paise > 0L)
        }
    }
    val a11y = if (masked) "Amount hidden" else formatted
    Text(
        text = formatted,
        style = style,
        color = resolvedColor,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { contentDescription = a11y }
    )
}

/** Monthly expenses, one bar per month, the last one highlighted. */
@Composable
fun StitchSixMonthBars(
    summaries: List<MonthlyCashFlowSummary>,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    if (summaries.isEmpty()) return
    val max = summaries.maxOf { it.expensePaise }.coerceAtLeast(1L)
    val description = if (masked) "Monthly expenses chart, amounts hidden" else "Monthly expenses: " + summaries.joinToString {
        "${DateUtils.formatShortMonth(it.monthKey)} ${MoneyFormatter.formatCompactPaise(it.expensePaise)}"
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.Bottom
    ) {
        summaries.forEachIndexed { idx, summary ->
            val isLast = idx == summaries.lastIndex
            // Hidden balances: equal bars, since their heights would still reveal spending.
            val fraction = if (masked) 0.5f else (summary.expensePaise.toFloat() / max).coerceIn(0.03f, 1f)
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (isLast) {
                    StitchDot(color = MaterialTheme.colorScheme.tertiary, size = 6.dp)
                    Spacer(Modifier.height(4.dp))
                }
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(64.dp * fraction)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = DateUtils.formatShortMonth(summary.monthKey).substringBefore(" "),
                    style = StitchTextStyles.monoSm,
                    color = if (isLast) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Five labels share one row, so they stop growing at 140% text size instead of being cut off. The icons and the spoken name carry the rest. */
@Composable
private fun NavLabel(text: String, color: Color) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, minOf(d.fontScale, 1.4f))) {
        Text(text, style = StitchTextStyles.labelSm, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}

@Composable
fun StitchBottomNav(
    items: List<TopLevelDestination>,
    selectedRoute: OpenFinanceRoute?,
    pendingDetectionCount: Int,
    onSelect: (OpenFinanceRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            StitchHairline()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { dest ->
                    val selected = dest.route == selectedRoute
                    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    val showBadge = dest.route == OpenFinanceRoute.Activity && pendingDetectionCount > 0
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag(dest.testTag)
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(selected = selected, role = Role.Tab) { onSelect(dest.route) }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        BadgedBox(
                            badge = {
                                if (showBadge) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ) {
                                        Text(if (pendingDetectionCount > 9) "9+" else "$pendingDetectionCount", modifier = Modifier.semantics { contentDescription = "$pendingDetectionCount to review" })
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        NavLabel(dest.label, color)
                    }
                }
            }
        }
    }
}

@Composable
fun StitchSideRail(
    items: List<TopLevelDestination>,
    selectedRoute: OpenFinanceRoute?,
    pendingDetectionCount: Int,
    onSelect: (OpenFinanceRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(modifier = Modifier.fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .width(104.dp)
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 20.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StitchDot(color = MaterialTheme.colorScheme.primary, size = 8.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "OF",
                        style = StitchTextStyles.wordmark,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                items.forEach { dest ->
                    val selected = dest.route == selectedRoute
                    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    val showBadge = dest.route == OpenFinanceRoute.Activity && pendingDetectionCount > 0
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .testTag(dest.testTag)
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(selected = selected, role = Role.Tab) { onSelect(dest.route) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        BadgedBox(
                            badge = {
                                if (showBadge) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ) {
                                        Text(if (pendingDetectionCount > 9) "9+" else "$pendingDetectionCount", modifier = Modifier.semantics { contentDescription = "$pendingDetectionCount to review" })
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        NavLabel(dest.label, color)
                    }
                }
            }
            StitchVerticalHairline()
        }
    }
}

/** Small label above a list, with the hairline that starts it. */
@Composable
fun StitchGroupLabel(text: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text,
            style = StitchTextStyles.labelMd,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp).semantics { heading() }
        )
        StitchHairline()
    }
}

/** Monospace status word, such as "Exceeded" or "82% used". */
@Composable
fun StitchTag(text: String, color: Color, modifier: Modifier = Modifier) =
    Text(text, style = StitchTextStyles.monoSm, color = color, maxLines = 1, modifier = modifier)

@Composable
fun StitchFigure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = StitchTextStyles.titleMd, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun StitchFigure(label: String, paise: Long, masked: Boolean, modifier: Modifier = Modifier) =
    StitchFigure(label, MoneyFormatter.formatPaise(paise, masked), modifier)

/** True from 140% text size on, where side-by-side values no longer fit and amounts would break mid-number. */
@Composable
fun largeText(): Boolean = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.4f

/** One fact in a list: label on the left, value on the right; stacked at large text sizes. */
@Composable
fun StitchKeyValue(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        if (largeText()) Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Text(label, style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = StitchTextStyles.labelLg, color = color)
        } else Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(label, style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = StitchTextStyles.labelLg, color = color, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
        StitchHairline()
    }
}

@Composable
fun StitchKeyValue(label: String, paise: Long, masked: Boolean, color: Color = MaterialTheme.colorScheme.onSurface) =
    StitchKeyValue(label, MoneyFormatter.formatPaise(paise, masked), color)
