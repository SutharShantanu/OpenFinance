package com.example.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ExpressiveShapes

enum class BadgeTone { Urgent, Soon, Neutral, Done }

/** Small pill for "Due in 3 days"-style status; colour says how urgent it is. */
@Composable
fun DayBadge(text: String, tone: BadgeTone) {
    val (bg, fg) = when (tone) {
        BadgeTone.Urgent -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        BadgeTone.Soon -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        BadgeTone.Done -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        BadgeTone.Neutral -> MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurface
    }
    Surface(shape = ExpressiveShapes.CardCompact, color = bg, contentColor = fg) {
        Text(text, style = MaterialTheme.typography.labelMedium, fontFamily = com.example.ui.theme.MoneyFontFamily, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

fun days(n: Int) = if (n == 1) "1 day" else "$n days"

fun dueLabel(daysLeft: Int) = when {
    daysLeft < 0 -> "Overdue ${days(-daysLeft)}"
    daysLeft == 0 -> "Due today"
    daysLeft == 1 -> "Due tomorrow"
    else -> "Due in ${days(daysLeft)}"
}

fun dueTone(daysLeft: Int) = when {
    daysLeft <= 3 -> BadgeTone.Urgent
    daysLeft <= 7 -> BadgeTone.Soon
    else -> BadgeTone.Neutral
}
