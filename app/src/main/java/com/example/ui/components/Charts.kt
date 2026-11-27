@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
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

@Composable
fun IncomeExpenseBarChart(
    summaries: List<MonthlyCashFlowSummary>,
    masked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val finColors = LocalFinancialColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val maxVal = summaries.maxOfOrNull { max(it.incomePaise, it.expensePaise) }?.coerceAtLeast(1L) ?: 1L
    val chartDesc = if (summaries.isEmpty()) {
        "No monthly income or expense history available."
    } else if (masked) {
        "6-month income versus expense bar chart, amounts hidden."
    } else {
        "6-month income versus expense bar chart across ${summaries.size} months."
    }

    val reduced = rememberReducedMotion()
    val reveal by animateFloatAsState(
        targetValue = 1f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "bar_chart_reveal"
    )
    val k = if (reduced) 1f else reveal.coerceIn(0f, 1.08f)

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
                text = if (masked) "Peak hidden" else "Peak ${MoneyFormatter.formatCompactPaise(maxVal)}",
                style = ExpressiveTextStyles.dataSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
        ) {
            if (summaries.isEmpty()) return@Canvas
            val w = size.width
            val h = size.height
            drawLine(gridColor.copy(alpha = 0.45f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(0f, h - 1.dp.toPx()), Offset(w, h - 1.dp.toPx()), strokeWidth = 1.dp.toPx())

            val groupWidth = w / summaries.size.coerceAtLeast(1)
            val barWidth = (groupWidth * 0.28f).coerceAtLeast(8.dp.toPx())
            val gap = (barWidth * 0.25f).coerceAtLeast(3.dp.toPx())
            val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

            summaries.forEachIndexed { index, item ->
                val centerX = index * groupWidth + groupWidth / 2f
                val incH = ((item.incomePaise.toFloat() / maxVal.toFloat()) * (h - 14.dp.toPx()) * k).coerceAtLeast(if (item.incomePaise > 0) 4.dp.toPx() else 0f)
                val expH = ((item.expensePaise.toFloat() / maxVal.toFloat()) * (h - 14.dp.toPx()) * k).coerceAtLeast(if (item.expensePaise > 0) 4.dp.toPx() else 0f)

                if (incH > 0f) {
                    drawRoundRect(
                        color = finColors.income,
                        topLeft = Offset(centerX - barWidth - gap / 2f, h - incH),
                        size = Size(barWidth, incH),
                        cornerRadius = radius
                    )
                }
                if (expH > 0f) {
                    drawRoundRect(
                        color = finColors.expense,
                        topLeft = Offset(centerX + gap / 2f, h - expH),
                        size = Size(barWidth, expH),
                        cornerRadius = radius
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            summaries.forEach { item ->
                Text(
                    text = item.monthKey.takeLast(2),
                    style = ExpressiveTextStyles.dataSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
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
    val maxDay = dailySeries.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
    val peak = dailySeries.maxByOrNull { it.second }
    val chartDesc = if (dailySeries.none { it.second > 0L }) {
        "No daily spending recorded for this month."
    } else if (masked) {
        "Daily spending bar chart across ${dailySeries.size} days, amounts hidden."
    } else {
        "Daily spending bar chart across ${dailySeries.size} days. Peak spend ${MoneyFormatter.formatPaise(peak?.second ?: 0L)} on day ${peak?.first ?: 1}."
    }

    Column(modifier = modifier.fillMaxWidth().semantics { contentDescription = chartDesc }) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Daily Spend Pulse", style = MaterialTheme.typography.titleSmallEmphasized)
            Text(
                text = if (masked) "Max hidden" else "Max ${MoneyFormatter.formatCompactPaise(maxDay)}",
                style = ExpressiveTextStyles.dataSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(108.dp)
        ) {
            if (dailySeries.isEmpty()) return@Canvas
            val w = size.width
            val h = size.height
            drawLine(baselineColor, Offset(0f, h - 1.dp.toPx()), Offset(w, h - 1.dp.toPx()), strokeWidth = 1.dp.toPx())
            val slotW = w / dailySeries.size.coerceAtLeast(1)
            val barW = (slotW * 0.62f).coerceAtLeast(3.dp.toPx())
            val radius = CornerRadius(barW / 2f, barW / 2f)
            dailySeries.forEachIndexed { idx, (day, amount) ->
                val ratio = amount.toFloat() / maxDay.toFloat()
                val bh = (ratio * (h - 10.dp.toPx())).coerceAtLeast(if (amount > 0L) 3.dp.toPx() else 0f)
                if (bh > 0f) {
                    val x = idx * slotW + (slotW - barW) / 2f
                    drawRoundRect(
                        color = if (peak?.first == day) peakColor else barColor,
                        topLeft = Offset(x, h - bh),
                        size = Size(barW, bh),
                        cornerRadius = radius
                    )
                }
            }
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
        "Category spending breakdown. Top categories: $top."
    }

    Box(
        modifier = modifier
            .size(196.dp)
            .semantics { contentDescription = chartDesc },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(196.dp)) {
            val strokePx = 24.dp.toPx()
            val inset = strokePx / 2f + 4.dp.toPx()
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
                items.forEach { item ->
                    val rawSweep = (item.amountPaise.toFloat() / total.toFloat()) * 360f
                    val sweep = (rawSweep - gapDeg).coerceAtLeast(3f)
                    drawArc(
                        color = Color(item.colorHex),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    startAngle += rawSweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("TOTAL", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            AmountText(
                paise = if (items.isEmpty()) 0L else total,
                masked = masked,
                style = ExpressiveTextStyles.numeralMedium,
                compact = true
            )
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
    val chartDesc = if (points.isEmpty()) {
        "Net worth trajectory chart, no data."
    } else if (masked) {
        "Net worth trajectory chart across ${points.size} months, amounts hidden."
    } else {
        "Net worth trajectory across ${points.size} months. Latest ${MoneyFormatter.formatPaise(points.last().netWorthPaise)}."
    }

    Column(modifier = modifier.fillMaxWidth().semantics { contentDescription = chartDesc }) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
        ) {
            if (points.size < 2) return@Canvas
            val minV = points.minOf { it.netWorthPaise }.toFloat()
            val maxV = points.maxOf { it.netWorthPaise }.toFloat()
            val range = (maxV - minV).coerceAtLeast(1f)
            val w = size.width
            val h = size.height
            val padY = 16.dp.toPx()

            drawLine(gridColor.copy(alpha = 0.45f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1.dp.toPx())

            val coords = points.mapIndexed { idx, pt ->
                val x = (idx.toFloat() / (points.size - 1).toFloat()) * w
                val normY = (pt.netWorthPaise - minV) / range
                val y = (h - padY) - normY * (h - padY * 2)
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
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(listOf(fillColor, Color.Transparent))
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            coords.forEach { pt ->
                drawCircle(color = lineColor, radius = 4.5.dp.toPx(), center = pt)
                drawCircle(color = dotCenter, radius = 2.dp.toPx(), center = pt)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { pt ->
                Text(
                    text = pt.label,
                    style = ExpressiveTextStyles.dataSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
