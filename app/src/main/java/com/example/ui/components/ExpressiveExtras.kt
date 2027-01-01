package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.MoneyFontFamily
import com.example.ui.theme.rememberHaptics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * Value with a direction arrow, coloured as a gain or a loss. The arrow always goes with the colour
 * so the meaning reads without colour. [good] says whether this direction is good news (spending
 * going up is not). [solid] is the filled pill for a row's trailing edge; otherwise it's an inline delta.
 */
@Composable
fun ValuePill(text: String, up: Boolean, good: Boolean = up, solid: Boolean = true, modifier: Modifier = Modifier) {
    val fin = LocalFinancialColors.current
    val tone = if (good) fin.income else fin.expense
    val label = "${if (up) "▲" else "▼"} $text"
    if (solid) {
        Surface(shape = MaterialTheme.shapes.small, color = tone.copy(alpha = 0.16f), contentColor = tone, modifier = modifier) {
            Text(label, style = ExpressiveTextStyles.dataSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
        }
    } else {
        Text(label, style = ExpressiveTextStyles.dataSmall, fontWeight = FontWeight.Bold, color = tone, modifier = modifier)
    }
}

enum class SummaryTone { Default, Positive, Error }

/** Receipt-style key/value rows in one rounded container; values right-aligned in tabular figures. */
@Composable
fun SummaryList(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    footnote: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(shape = RoundedCornerShape(20.dp), color = containerColor, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            content()
            if (footnote != null) Text(footnote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One row of a [SummaryList]. A [total] row sits under a divider in a stronger style. */
@Composable
fun SummaryRow(
    label: String,
    value: String,
    tone: SummaryTone = SummaryTone.Default,
    total: Boolean = false,
    badge: (@Composable () -> Unit)? = null
) {
    val fin = LocalFinancialColors.current
    val stacked = largeText()
    if (total) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            Text(
                label,
                style = if (total) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                maxLines = if (stacked) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                badge?.invoke()
                Text(
                    value,
                    style = if (total) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = MoneyFontFamily,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                    color = when (tone) {
                        SummaryTone.Positive -> fin.income
                        SummaryTone.Error -> fin.expense
                        SummaryTone.Default -> MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }
    ) { measurables, constraints ->
        val labelMeasurable = measurables[0]
        val valueMeasurable = measurables[1]
        if (stacked && constraints.hasBoundedWidth) {
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val top = labelMeasurable.measure(loose)
            val below = valueMeasurable.measure(loose)
            return@Layout layout(constraints.maxWidth, top.height + below.height) {
                top.placeRelative(0, 0)
                below.placeRelative(0, top.height)
            }
        }
        val gapPx = 12.dp.roundToPx()
        val maxW = if (constraints.hasBoundedWidth) constraints.maxWidth else {
            labelMeasurable.maxIntrinsicWidth(constraints.maxHeight) +
                gapPx +
                valueMeasurable.maxIntrinsicWidth(constraints.maxHeight)
        }
        val labelNatural = labelMeasurable.maxIntrinsicWidth(constraints.maxHeight)
        val valueNatural = valueMeasurable.maxIntrinsicWidth(constraints.maxHeight)
        val availableForContent = (maxW - gapPx).coerceAtLeast(0)
        // Guarantee the left label retains enough width so long values wrap/ellipsize instead of
        // crushing the label into single-character vertical lines.
        val minLabelShare = minOf(labelNatural, (availableForContent * 42) / 100)
        val labelBudget = if (labelNatural + valueNatural <= availableForContent) {
            labelNatural
        } else {
            minOf(labelNatural, maxOf(minLabelShare, availableForContent - valueNatural))
        }.coerceIn(0, availableForContent)
        val valueBudget = (availableForContent - labelBudget).coerceAtLeast(0)
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val labelPlaceable = labelMeasurable.measure(childConstraints.copy(maxWidth = labelBudget))
        val valuePlaceable = valueMeasurable.measure(childConstraints.copy(maxWidth = valueBudget))
        val rowHeight = maxOf(labelPlaceable.height, valuePlaceable.height)
        val width = maxOf(constraints.minWidth, maxW)
        layout(width, rowHeight) {
            labelPlaceable.placeRelative(0, (rowHeight - labelPlaceable.height) / 2)
            valuePlaceable.placeRelative(
                (width - valuePlaceable.width).coerceAtLeast(labelPlaceable.width + gapPx),
                (rowHeight - valuePlaceable.height) / 2
            )
        }
    }
}

/**
 * A drum you turn sideways to pick a whole number, for values that feel like a physical control
 * (a day of the month, a count). Graduations sit around a cylinder seen side-on, so they bunch at
 * the edges; the one at the centre is the handle, in primary. Each step past the centre ticks a
 * haptic; on release the drum carries the fling and settles on the nearest step with a spring.
 * The chosen value shows large above the drum.
 */
@Composable
fun RotaryDial(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    label: String,
    modifier: Modifier = Modifier,
    format: (Int) -> String = { it.toString() },
    majorEvery: Int = 5
) {
    val haptic = rememberHaptics()
    val scope = rememberCoroutineScope()
    val onChange by rememberUpdatedState(onValueChange)
    val drum = remember { Animatable(value.toFloat()) }
    var live by remember { mutableFloatStateOf(value.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    var reported by remember { mutableIntStateOf(value) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val settleSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant
    val handleColor = MaterialTheme.colorScheme.primary
    val angleStep = 0.09f // radians between neighbouring values on the drum

    // Re-seat only on a change that didn't come from this dial.
    LaunchedEffect(value) {
        if (value != reported) {
            reported = value
            drum.animateTo(value.toFloat(), settleSpec)
        }
    }

    fun report(v: Float) {
        val step = v.roundToInt().coerceIn(range)
        if (step != reported) {
            reported = step
            haptic(ExpressiveHaptic.Tick)
            onChange(step)
        }
    }

    fun pxPerStep() = (widthPx / 2f) * angleStep

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(format(value), style = ExpressiveTextStyles.numeralMedium, color = MaterialTheme.colorScheme.primary)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(trackColor)
                .onSizeChanged { widthPx = it.width.toFloat() }
                .semantics {
                    contentDescription = label
                    stateDescription = format(value)
                    progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat(), steps = (range.last - range.first - 1).coerceAtLeast(0))
                    setProgress { target ->
                        val step = target.roundToInt().coerceIn(range)
                        scope.launch { drum.animateTo(step.toFloat(), settleSpec) }
                        report(step.toFloat())
                        true
                    }
                }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { dx ->
                        // Dragging left turns the drum towards higher values.
                        live = (live - dx / pxPerStep()).coerceIn(range.first.toFloat(), range.last.toFloat())
                        report(live)
                    },
                    onDragStarted = {
                        drum.stop()
                        live = drum.value
                        dragging = true
                    },
                    onDragStopped = { velocity ->
                        drum.snapTo(live)
                        dragging = false
                        val stepsPerSec = -velocity / pxPerStep()
                        val target = (live + stepsPerSec * 0.1f).roundToInt().coerceIn(range)
                        report(target.toFloat())
                        drum.animateTo(target.toFloat(), settleSpec, initialVelocity = stepsPerSec)
                    }
                )
        ) {
            val pos = if (dragging) live else drum.value
            val cx = size.width / 2f
            val r = size.width / 2f - 6.dp.toPx()
            val reach = ((PI / 2) / angleStep).toInt() + 1
            for (i in (pos.roundToInt() - reach)..(pos.roundToInt() + reach)) {
                if (i !in range) continue
                val theta = (i - pos) * angleStep
                if (abs(theta) >= PI / 2) continue
                val depth = cos(theta)
                val major = (i - range.first) % majorEvery == 0
                val atCentre = abs(i - pos) < 0.5f
                val w = (1.2f + depth * (if (major) 2.4f else 1.4f)).dp.toPx()
                val h = size.height * (if (atCentre) 0.62f else if (major) 0.46f else 0.3f)
                drawRoundRect(
                    color = if (atCentre) handleColor else tickColor.copy(alpha = 0.15f + 0.7f * depth * depth),
                    topLeft = Offset(cx + r * sin(theta) - w / 2f, (size.height - h) / 2f),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(w / 2f)
                )
            }
        }
    }
}
