package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.CategoryBreakdownItem
import com.example.domain.engine.MonthlyCashFlowSummary
import com.example.domain.engine.NetWorthPoint
import com.example.ui.theme.LocalFinancialColors
import kotlin.math.max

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
        val latest = summaries.last()
        "Income versus expense chart across ${summaries.size} months. Latest month ${DateUtils.formatShortMonth(latest.monthKey)}: income ${MoneyFormatter.formatCompactPaise(latest.incomePaise)}, expense ${MoneyFormatter.formatCompactPaise(latest.expensePaise)}."
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = chartDesc }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
        ) {
            if (summaries.isEmpty()) return@Canvas
            val barGroupWidth = size.width / summaries.size.toFloat()
            val barWidth = (barGroupWidth * 0.28f).coerceAtMost(28.dp.toPx())
            val chartHeight = size.height - 8.dp.toPx()

            // Subtle baseline & midpoint guides
            drawLine(
                color = gridColor,
                start = Offset(0f, chartHeight),
                end = Offset(size.width, chartHeight),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = gridColor.copy(alpha = 0.5f),
                start = Offset(0f, chartHeight / 2f),
                end = Offset(size.width, chartHeight / 2f),
                strokeWidth = 1.dp.toPx()
            )

            summaries.forEachIndexed { index, item ->
                val centerX = (index + 0.5f) * barGroupWidth
                val incHeight = (item.incomePaise.toFloat() / maxVal.toFloat()) * (chartHeight - 8.dp.toPx())
                val expHeight = (item.expensePaise.toFloat() / maxVal.toFloat()) * (chartHeight - 8.dp.toPx())

                drawRoundRect(
                    color = finColors.income,
                    topLeft = Offset(centerX - barWidth - 2.dp.toPx(), chartHeight - incHeight),
                    size = Size(barWidth, incHeight.coerceAtLeast(2.dp.toPx())),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRoundRect(
                    color = finColors.expense,
                    topLeft = Offset(centerX + 2.dp.toPx(), chartHeight - expHeight),
                    size = Size(barWidth, expHeight.coerceAtLeast(2.dp.toPx())),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            summaries.forEach { item ->
                Text(
                    text = DateUtils.formatShortMonth(item.monthKey).substringBefore(" "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun DailySpendingChart(
    dailySeries: List<Pair<Int, Long>>,
    masked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val barColor = MaterialTheme.colorScheme.primary
    val baselineColor = MaterialTheme.colorScheme.outlineVariant
    val maxDay = dailySeries.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
    val peak = dailySeries.maxByOrNull { it.second }
    val chartDesc = if (dailySeries.none { it.second > 0L }) {
        "No daily spending recorded for this month."
    } else if (masked) {
        "Daily spending bar chart across ${dailySeries.size} days, amounts hidden."
    } else {
        val total = dailySeries.sumOf { it.second }
        "Daily spending chart totaling ${MoneyFormatter.formatCompactPaise(total)}." +
            if (peak != null && peak.second > 0L) " Highest spend day ${peak.first} with ${MoneyFormatter.formatCompactPaise(peak.second)}." else ""
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(110.dp)
            .semantics { contentDescription = chartDesc }
    ) {
        if (dailySeries.isEmpty()) return@Canvas
        val slotWidth = size.width / dailySeries.size.toFloat()
        val barWidth = (slotWidth * 0.62f).coerceAtLeast(2.dp.toPx())
        val baseY = size.height - 4.dp.toPx()

        drawLine(
            color = baselineColor,
            start = Offset(0f, baseY),
            end = Offset(size.width, baseY),
            strokeWidth = 1.dp.toPx()
        )

        dailySeries.forEachIndexed { idx, (_, amt) ->
            val h = (amt.toFloat() / maxDay.toFloat()) * (baseY - 6.dp.toPx())
            if (amt > 0L) {
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(idx * slotWidth + (slotWidth - barWidth) / 2f, baseY - h),
                    size = Size(barWidth, h.coerceAtLeast(3.dp.toPx())),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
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
    val emptyRingColor = MaterialTheme.colorScheme.surfaceVariant
    val total = items.sumOf { it.amountPaise }.coerceAtLeast(1L)
    val chartDesc = if (items.isEmpty()) {
        "Category spending donut chart, no expenses recorded."
    } else if (masked) {
        "Category spending donut chart across ${items.size} categories, amounts hidden."
    } else {
        val top = items.take(3).joinToString(", ") { "${it.categoryName} ${it.sharePercent} percent" }
        "Category spending donut chart. Top categories: $top."
    }

    Canvas(
        modifier = modifier
            .size(148.dp)
            .semantics { contentDescription = chartDesc }
    ) {
        val stroke = 22.dp.toPx()
        val diameter = size.minDimension - stroke
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)

        if (items.isEmpty()) {
            drawArc(
                color = emptyRingColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke)
            )
            return@Canvas
        }

        var startAngle = -90f
        items.take(7).forEach { item ->
            val sweep = (item.amountPaise.toFloat() / total.toFloat()) * 360f
            if (sweep > 1f) {
                drawArc(
                    color = Color(item.colorHex),
                    startAngle = startAngle,
                    sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Butt)
                )
                startAngle += sweep
            }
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
    val fillColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val chartDesc = if (points.isEmpty()) {
        "Net worth trajectory chart, no data."
    } else if (masked) {
        "Net worth trajectory chart across ${points.size} months, amounts hidden."
    } else {
        val first = points.first()
        val last = points.last()
        "Net worth trajectory from ${first.label} (${MoneyFormatter.formatCompactPaise(first.netWorthPaise)}) to ${last.label} (${MoneyFormatter.formatCompactPaise(last.netWorthPaise)})."
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = chartDesc }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            if (points.size < 2) return@Canvas
            val minVal = points.minOf { it.netWorthPaise }
            val maxVal = points.maxOf { it.netWorthPaise }
            val span = (maxVal - minVal).coerceAtLeast(1L)
            val padY = 12.dp.toPx()
            val usableH = size.height - padY * 2

            drawLine(
                color = gridColor,
                start = Offset(0f, size.height - padY),
                end = Offset(size.width, size.height - padY),
                strokeWidth = 1.dp.toPx()
            )

            val stepX = size.width / (points.size - 1).toFloat()
            val coords = points.mapIndexed { idx, pt ->
                val norm = (pt.netWorthPaise - minVal).toFloat() / span.toFloat()
                Offset(idx * stepX, size.height - padY - norm * usableH)
            }

            val areaPath = Path().apply {
                moveTo(coords.first().x, size.height - padY)
                coords.forEach { lineTo(it.x, it.y) }
                lineTo(coords.last().x, size.height - padY)
                close()
            }
            drawPath(path = areaPath, color = fillColor)

            for (i in 0 until coords.lastIndex) {
                drawLine(
                    color = lineColor,
                    start = coords[i],
                    end = coords[i + 1],
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            coords.forEach { pt ->
                drawCircle(
                    color = lineColor,
                    radius = 4.dp.toPx(),
                    center = pt
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun HealthScoreGauge(
    score: Int,
    gradeLabel: String,
    modifier: Modifier = Modifier
) {
    val finColors = LocalFinancialColors.current
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeColor = when {
        score >= 80 -> finColors.income
        score >= 60 -> finColors.warning
        else -> finColors.expense
    }

    Box(
        modifier = modifier
            .size(132.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Financial health score $score out of 100, $gradeLabel"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val diameter = size.minDimension - stroke
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)

            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = activeColor,
                startAngle = 135f,
                sweepAngle = 270f * (score.coerceIn(0, 100) / 100f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = gradeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = activeColor
            )
        }
    }
}
