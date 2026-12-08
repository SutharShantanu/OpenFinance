@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.CategoryBreakdownItem
import com.example.domain.engine.MonthlyCashFlowSummary
import com.example.domain.engine.NetWorthPoint
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.rememberReducedMotion
import kotlin.math.max
import kotlin.math.min

/** Money for chart readouts, or dots when balances are hidden. */
private fun chartMoney(paise: Long, masked: Boolean, compact: Boolean = false) = when {
    masked -> "••••"
    compact -> MoneyFormatter.formatCompactPaise(paise)
    else -> MoneyFormatter.formatPaise(paise)
}

private fun monthLabel(monthKey: String, withYear: Boolean = false): String = runCatching {
    val d = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.ROOT).parse(monthKey) ?: return@runCatching monthKey
    java.text.SimpleDateFormat(if (withYear) "MMM yyyy" else "MMM", java.util.Locale.getDefault()).format(d)
}.getOrDefault(monthKey)

/**
 * Touch selection for charts: tap picks the item under the finger (tap it again to clear), and
 * dragging sideways scrubs across items. [indexAt] maps an x position to an item index.
 */
private fun Modifier.chartSelection(
    count: Int,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    indexAt: (x: Float, width: Float) -> Int
): Modifier = this
    .pointerInput(count, selected) {
        detectTapGestures { pos ->
            val i = indexAt(pos.x, size.width.toFloat()).coerceIn(0, count - 1)
            onSelect(if (i == selected) null else i)
        }
    }
    .pointerInput(count) {
        detectHorizontalDragGestures(
            onDragStart = { pos -> onSelect(indexAt(pos.x, size.width.toFloat()).coerceIn(0, count - 1)) },
            onHorizontalDrag = { change, _ -> onSelect(indexAt(change.position.x, size.width.toFloat()).coerceIn(0, count - 1)) }
        )
    }

/** M3 plain tooltip (inverse surface) centred over [anchorX], kept inside the chart's width. */
@Composable
private fun ChartTooltip(anchorX: Float, title: String, lines: List<Pair<String, Color?>>) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 3.dp,
        modifier = Modifier.layout { measurable, constraints ->
            val p = measurable.measure(constraints.copy(minWidth = 0))
            layout(constraints.maxWidth, p.height) {
                p.place((anchorX - p.width / 2f).toInt().coerceIn(0, (constraints.maxWidth - p.width).coerceAtLeast(0)), 0)
            }
        }
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            lines.forEach { (text, dot) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (dot != null) Surface(shape = CircleShape, color = dot, modifier = Modifier.size(8.dp)) {}
                    Text(text, style = ExpressiveTextStyles.dataSmall)
                }
            }
        }
    }
}

/** Keeps the selected index stable while the data still has it, and gives a light tick on change. */
@Composable
private fun rememberChartSelection(count: Int): Pair<Int?, (Int?) -> Unit> {
    var selected by remember(count) { mutableStateOf<Int?>(null) }
    val haptic = LocalHapticFeedback.current
    return selected to { i: Int? ->
        if (i != selected) {
            if (i != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            selected = i
        }
    }
}

@Composable
fun IncomeExpenseBarChart(
    summaries: List<MonthlyCashFlowSummary>,
    masked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val finColors = LocalFinancialColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val maxVal = summaries.maxOfOrNull { max(it.incomePaise, it.expensePaise) }?.coerceAtLeast(1L) ?: 1L
    val chartDesc = if (summaries.isEmpty()) {
        "No monthly income or expense history available."
    } else if (masked) {
        "Income versus expense bar chart across ${summaries.size} months, amounts hidden."
    } else {
        "Income versus expense bar chart across ${summaries.size} months. Tap a month to see its figures."
    }
    val (selected, select) = rememberChartSelection(summaries.size)

    val reduced = rememberReducedMotion()
    val reveal by animateFloatAsState(
        targetValue = 1f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "bar_chart_reveal"
    )
    val k = if (reduced) 1f else reveal.coerceIn(0f, 1.08f)
    val textMeasurer = rememberTextMeasurer()
    val axisStyle = ExpressiveTextStyles.dataSmall.copy(color = labelColor)

    Column(modifier = modifier.fillMaxWidth().semantics { contentDescription = chartDesc }) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LegendChip("Income", finColors.income)
                LegendChip("Expense", finColors.expense)
            }
            Text(
                text = if (selected == null) "Tap a month" else "Tap again to clear",
                style = MaterialTheme.typography.labelSmall,
                color = labelColor
            )
        }
        Spacer(Modifier.height(8.dp))
        var widthPx by remember { mutableStateOf(0f) }
        Box(Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 56.dp)
                    .height(156.dp)
                    .onSizeChanged { widthPx = it.width.toFloat() }
                    .chartSelection(summaries.size, selected, select) { x, w -> (x / w * summaries.size).toInt() }
            ) {
                if (summaries.isEmpty()) return@Canvas
                val w = size.width
                val h = size.height
                val top = 14.dp.toPx()
                // Gridlines at 0, half and peak, with compact labels on the left.
                listOf(0f, 0.5f, 1f).forEach { f ->
                    val y = h - (h - top) * f
                    drawLine(gridColor.copy(alpha = if (f == 0f) 1f else 0.4f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                    if (f > 0f && !masked) drawText(
                        textMeasurer, MoneyFormatter.formatCompactPaise((maxVal * f).toLong()), Offset(0f, y - 14.dp.toPx()), axisStyle
                    )
                }
                val groupWidth = w / summaries.size.coerceAtLeast(1)
                val barWidth = (groupWidth * 0.26f).coerceAtLeast(8.dp.toPx())
                val gap = (barWidth * 0.25f).coerceAtLeast(3.dp.toPx())
                val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
                summaries.forEachIndexed { index, item ->
                    val centerX = index * groupWidth + groupWidth / 2f
                    val dim = if (selected != null && selected != index) 0.32f else 1f
                    if (selected == index) drawRoundRect(
                        color = gridColor.copy(alpha = 0.35f),
                        topLeft = Offset(index * groupWidth + 2.dp.toPx(), 0f),
                        size = Size(groupWidth - 4.dp.toPx(), h),
                        cornerRadius = CornerRadius(12.dp.toPx())
                    )
                    val incH = ((item.incomePaise.toFloat() / maxVal) * (h - top) * k).coerceAtLeast(if (item.incomePaise > 0) 4.dp.toPx() else 0f)
                    val expH = ((item.expensePaise.toFloat() / maxVal) * (h - top) * k).coerceAtLeast(if (item.expensePaise > 0) 4.dp.toPx() else 0f)
                    if (incH > 0f) drawRoundRect(
                        color = finColors.income.copy(alpha = dim),
                        topLeft = Offset(centerX - barWidth - gap / 2f, h - incH),
                        size = Size(barWidth, incH),
                        cornerRadius = radius
                    )
                    if (expH > 0f) drawRoundRect(
                        color = finColors.expense.copy(alpha = dim),
                        topLeft = Offset(centerX + gap / 2f, h - expH),
                        size = Size(barWidth, expH),
                        cornerRadius = radius
                    )
                }
            }
            val sel = selected?.let { summaries.getOrNull(it) }
            if (sel != null && widthPx > 0f) {
                val groupWidth = widthPx / summaries.size
                val net = sel.incomePaise - sel.expensePaise
                ChartTooltip(
                    anchorX = selected * groupWidth + groupWidth / 2f,
                    title = monthLabel(sel.monthKey, withYear = true),
                    lines = listOf(
                        "Income ${chartMoney(sel.incomePaise, masked)}" to finColors.income,
                        "Spent  ${chartMoney(sel.expensePaise, masked)}" to finColors.expense,
                        "Net    ${if (masked) "••••" else (if (net >= 0) "+" else "−") + MoneyFormatter.formatPaise(kotlin.math.abs(net))}" to null
                    )
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            summaries.forEachIndexed { i, item ->
                Text(
                    text = monthLabel(item.monthKey),
                    style = ExpressiveTextStyles.dataSmall,
                    color = if (selected == i) MaterialTheme.colorScheme.onSurface else labelColor,
                    fontWeight = if (selected == i) FontWeight.Bold else null,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LegendChip(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(shape = CircleShape, color = color, modifier = Modifier.size(10.dp)) {}
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun DailySpendingChart(
    dailySeries: List<Pair<Int, Long>>,
    masked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val barColor = MaterialTheme.colorScheme.primary
    val peakColor = MaterialTheme.colorScheme.tertiary
    val baselineColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val maxDay = dailySeries.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
    val peak = dailySeries.maxByOrNull { it.second }
    val spendDays = dailySeries.filter { it.second > 0L }
    val average = if (spendDays.isEmpty()) 0L else spendDays.sumOf { it.second } / spendDays.size
    val chartDesc = if (spendDays.isEmpty()) {
        "No daily spending recorded for this month."
    } else if (masked) {
        "Daily spending bar chart across ${dailySeries.size} days, amounts hidden."
    } else {
        "Daily spending bar chart across ${dailySeries.size} days. Peak spend ${MoneyFormatter.formatPaise(peak?.second ?: 0L)} on day ${peak?.first ?: 1}."
    }
    val (selected, select) = rememberChartSelection(dailySeries.size)

    Column(modifier = modifier.fillMaxWidth().semantics { contentDescription = chartDesc }) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Daily spend pulse", style = MaterialTheme.typography.titleSmallEmphasized)
            Text(
                text = "Max ${chartMoney(maxDay, masked, compact = true)} · Avg ${chartMoney(average, masked, compact = true)}",
                style = ExpressiveTextStyles.dataSmall,
                color = labelColor
            )
        }
        Spacer(Modifier.height(8.dp))
        var widthPx by remember { mutableStateOf(0f) }
        Box(Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 44.dp)
                    .height(108.dp)
                    .onSizeChanged { widthPx = it.width.toFloat() }
                    .chartSelection(dailySeries.size, selected, select) { x, w -> (x / w * dailySeries.size).toInt() }
            ) {
                if (dailySeries.isEmpty()) return@Canvas
                val w = size.width
                val h = size.height
                val top = 10.dp.toPx()
                drawLine(baselineColor, Offset(0f, h - 1.dp.toPx()), Offset(w, h - 1.dp.toPx()), strokeWidth = 1.dp.toPx())
                // Average spend line (dashed).
                if (average > 0L) {
                    val y = h - (average.toFloat() / maxDay) * (h - top)
                    drawLine(
                        labelColor.copy(alpha = 0.6f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                    )
                }
                val slotW = w / dailySeries.size.coerceAtLeast(1)
                val barW = (slotW * 0.62f).coerceAtLeast(3.dp.toPx())
                val radius = CornerRadius(barW / 2f, barW / 2f)
                dailySeries.forEachIndexed { idx, (day, amount) ->
                    val bh = ((amount.toFloat() / maxDay) * (h - top)).coerceAtLeast(if (amount > 0L) 3.dp.toPx() else 0f)
                    val dim = if (selected != null && selected != idx) 0.35f else 1f
                    if (bh > 0f) drawRoundRect(
                        color = (if (peak?.first == day) peakColor else barColor).copy(alpha = dim),
                        topLeft = Offset(idx * slotW + (slotW - barW) / 2f, h - bh),
                        size = Size(barW, bh),
                        cornerRadius = radius
                    )
                }
            }
            val sel = selected?.let { dailySeries.getOrNull(it) }
            if (sel != null && widthPx > 0f) {
                val slotW = widthPx / dailySeries.size
                ChartTooltip(
                    anchorX = selected * slotW + slotW / 2f,
                    title = "Day ${sel.first}",
                    lines = listOf(
                        (if (sel.second == 0L) "No spending" else "Spent ${chartMoney(sel.second, masked)}") to barColor,
                        (if (masked || average == 0L || sel.second == 0L) "" else
                            if (sel.second >= average) "${MoneyFormatter.formatCompactPaise(sel.second - average)} above avg"
                            else "${MoneyFormatter.formatCompactPaise(average - sel.second)} below avg") to null
                    ).filter { it.first.isNotBlank() }
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOfNotNull(dailySeries.firstOrNull()?.first, dailySeries.getOrNull(dailySeries.size / 2)?.first, dailySeries.lastOrNull()?.first)
                .forEach { Text("$it", style = ExpressiveTextStyles.dataSmall, color = labelColor) }
        }
    }
}

@Composable
fun CategoryDonutChart(
    items: List<CategoryBreakdownItem>,
    masked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val emptyRingColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val total = items.sumOf { it.amountPaise }.coerceAtLeast(1L)
    val chartDesc = if (items.isEmpty()) {
        "Category spending donut chart, no expenses recorded."
    } else if (masked) {
        "Category spending donut chart across ${items.size} categories, amounts hidden."
    } else {
        val top = items.take(3).joinToString(", ") { "${it.categoryName} ${it.sharePercent} percent" }
        "Category spending breakdown. Top categories: $top. Tap a slice for details."
    }
    val (selected, select) = rememberChartSelection(items.size)

    Box(
        modifier = modifier
            .size(196.dp)
            .semantics { contentDescription = chartDesc }
            .pointerInput(items, selected) {
                detectTapGestures { pos ->
                    if (items.isEmpty()) return@detectTapGestures
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = (pos - c).getDistance()
                    // Only the ring is tappable; the centre clears the selection.
                    if (r < size.width * 0.28f) { select(null); return@detectTapGestures }
                    var deg = Math.toDegrees(kotlin.math.atan2((pos.y - c.y).toDouble(), (pos.x - c.x).toDouble())).toFloat() + 90f
                    if (deg < 0f) deg += 360f
                    var acc = 0f
                    val hit = items.indexOfFirst { acc += it.amountPaise.toFloat() / total * 360f; deg <= acc }
                    select(if (hit == selected) null else hit.takeIf { it >= 0 })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(196.dp)) {
            val strokePx = 24.dp.toPx()
            val inset = strokePx / 2f + 6.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            if (items.isEmpty()) {
                drawArc(
                    color = emptyRingColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            } else {
                var startAngle = -90f
                val gapDeg = if (items.size > 1) 4f else 0f
                items.forEachIndexed { i, item ->
                    val rawSweep = (item.amountPaise.toFloat() / total.toFloat()) * 360f
                    val sweep = (rawSweep - gapDeg).coerceAtLeast(3f)
                    val isSel = selected == i
                    drawArc(
                        color = Color(item.colorHex).copy(alpha = if (selected == null || isSel) 1f else 0.3f),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = if (isSel) strokePx * 1.35f else strokePx, cap = StrokeCap.Round)
                    )
                    startAngle += rawSweep
                }
            }
        }
        val sel = selected?.let { items.getOrNull(it) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(120.dp)) {
            Text(
                sel?.categoryName?.uppercase() ?: "TOTAL",
                style = ExpressiveTextStyles.eyebrow,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            AmountText(
                paise = sel?.amountPaise ?: if (items.isEmpty()) 0L else total,
                masked = masked,
                style = ExpressiveTextStyles.numeralMedium,
                compact = true
            )
            if (sel != null) Text("${sel.sharePercent}% of spend", style = ExpressiveTextStyles.dataSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun NetWorthLineChart(
    points: List<NetWorthPoint>,
    masked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val fillColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val dotCenter = MaterialTheme.colorScheme.surfaceContainerLow
    val finColors = LocalFinancialColors.current
    val chartDesc = if (points.isEmpty()) {
        "Net worth trajectory chart, no data."
    } else if (masked) {
        "Net worth trajectory chart across ${points.size} months, amounts hidden."
    } else {
        "Net worth trajectory across ${points.size} months. Latest ${MoneyFormatter.formatPaise(points.last().netWorthPaise)}. Drag across to see each month."
    }
    val (selected, select) = rememberChartSelection(points.size)
    val last = (points.size - 1).coerceAtLeast(1)

    Column(modifier = modifier.fillMaxWidth().semantics { contentDescription = chartDesc }) {
        var widthPx by remember { mutableStateOf(0f) }
        Box(Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 60.dp)
                    .height(152.dp)
                    .onSizeChanged { widthPx = it.width.toFloat() }
                    .chartSelection(points.size, selected, select) { x, w -> kotlin.math.round(x / w * last).toInt() }
            ) {
                if (points.size < 2) return@Canvas
                val minV = points.minOf { it.netWorthPaise }.toFloat()
                val maxV = points.maxOf { it.netWorthPaise }.toFloat()
                val range = (maxV - minV).coerceAtLeast(1f)
                val w = size.width
                val h = size.height
                val padY = 16.dp.toPx()
                val padX = 6.dp.toPx()

                drawLine(gridColor.copy(alpha = 0.45f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1.dp.toPx())
                val coords = points.mapIndexed { idx, pt ->
                    val x = padX + (idx.toFloat() / last) * (w - padX * 2)
                    val y = (h - padY) - ((pt.netWorthPaise - minV) / range) * (h - padY * 2)
                    Offset(x, y)
                }
                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) {
                        val prev = coords[i - 1]
                        val curr = coords[i]
                        val midX = (prev.x + curr.x) / 2f
                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                    }
                }
                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, h)
                    lineTo(coords.first().x, h)
                    close()
                }
                drawPath(path = fillPath, brush = Brush.verticalGradient(listOf(fillColor, Color.Transparent)))
                drawPath(path = linePath, color = lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                selected?.let { i ->
                    val pt = coords[i]
                    drawLine(
                        lineColor.copy(alpha = 0.5f), Offset(pt.x, 0f), Offset(pt.x, h), strokeWidth = 1.5.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                    )
                }
                coords.forEachIndexed { i, pt ->
                    val big = selected == i
                    drawCircle(color = lineColor, radius = (if (big) 7f else 4.5f).dp.toPx(), center = pt)
                    drawCircle(color = dotCenter, radius = (if (big) 3f else 2f).dp.toPx(), center = pt)
                }
            }
            val sel = selected?.let { points.getOrNull(it) }
            if (sel != null && widthPx > 0f) {
                val padX = with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.toPx() }
                val prev = selected.takeIf { it > 0 }?.let { points[it - 1].netWorthPaise }
                ChartTooltip(
                    anchorX = padX + (selected.toFloat() / last) * (widthPx - padX * 2),
                    title = sel.label,
                    lines = listOfNotNull(
                        "Net worth ${chartMoney(sel.netWorthPaise, masked)}" to lineColor,
                        "Assets ${chartMoney(sel.assetsPaise, masked, compact = true)} · Owed ${chartMoney(sel.liabilitiesPaise, masked, compact = true)}" to null,
                        prev?.takeIf { !masked }?.let { p ->
                            val d = sel.netWorthPaise - p
                            "${if (d >= 0) "▲" else "▼"} ${MoneyFormatter.formatCompactPaise(kotlin.math.abs(d))} vs last month" to (if (d >= 0) finColors.income else finColors.expense)
                        }
                    )
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            points.forEachIndexed { i, pt ->
                Text(
                    text = pt.label,
                    style = ExpressiveTextStyles.dataSmall,
                    color = if (selected == i) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (selected == i) FontWeight.Bold else null,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}

/**
 * Financial Health gauge built directly on official Material 3 1.5.0 CircularWavyProgressIndicator
 * with a Cookie9Sided MaterialShapes focal badge inside.
 */
@Composable
fun HealthScoreGauge(
    score: Int,
    gradeLabel: String,
    modifier: Modifier = Modifier
) {
    val finColors = LocalFinancialColors.current
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val activeColor = when {
        score >= 80 -> finColors.income
        score >= 60 -> finColors.warning
        else -> finColors.expense
    }
    val clamped = score.coerceIn(0, 100)

    Box(
        modifier = modifier
            .size(164.dp)
            .semantics { contentDescription = "Financial health score $clamped out of 100, grade $gradeLabel" },
        contentAlignment = Alignment.Center
    ) {
        ExpressiveCircularWavyProgress(
            progress = clamped / 100f,
            activeColor = activeColor,
            trackColor = trackColor,
            strokeWidth = 10.dp,
            modifier = Modifier.size(164.dp)
        )
        ExpressiveShapeSeat(
            seed = "health_score_$gradeLabel",
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = activeColor,
            size = 112.dp
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$clamped",
                    style = ExpressiveTextStyles.numeralLarge,
                    color = activeColor
                )
                Text(
                    text = gradeLabel,
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
