package com.example.ui.screens.planning

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchDot
import com.example.ui.components.StitchGroupLabel
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchMonthArrows
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.theme.LocalFinancialColors
import java.util.Calendar

internal fun monthIndex(monthKey: String): Int = monthKey.take(4).toInt() * 12 + monthKey.takeLast(2).toInt() - 1

/** Days in [monthKey] on which [bill] falls, counted in whole cycles from its next due date. */
internal fun billDaysInMonth(bill: RecurringPaymentEntity, monthKey: String): List<Int> {
    val lastDay = DateUtils.daysInMonth(monthKey)
    val interval = runCatching { RecurrenceFrequency.valueOf(bill.frequency) }.getOrDefault(RecurrenceFrequency.MONTHLY).monthsInterval
    if (interval == 0) {
        // Weekly: step by calendar days, so daylight saving can't move a bill to another date.
        val day = Calendar.getInstance().apply { timeInMillis = bill.nextDueDateMillis }
        val months = monthIndex(monthKey) - monthIndex(DateUtils.monthKeyFromMillis(bill.nextDueDateMillis))
        val step = if (months < 0) -7 else 7
        while (monthIndex(DateUtils.monthKeyFromMillis(day.timeInMillis)) != monthIndex(monthKey)) day.add(Calendar.DAY_OF_YEAR, step)
        val anchor = (day.get(Calendar.DAY_OF_MONTH) - 1) % 7 + 1
        return (anchor..lastDay step 7).toList()
    }
    val months = monthIndex(monthKey) - monthIndex(DateUtils.monthKeyFromMillis(bill.nextDueDateMillis))
    return if (months.mod(interval) == 0) listOf(DateUtils.dayOfMonth(bill.nextDueDateMillis).coerceAtMost(lastDay)) else emptyList()
}

@Composable
internal fun CalendarPage(
    state: PlanningUiState,
    onShiftMonth: (Int) -> Unit,
    onOpenEvent: (CalendarEventUi) -> Unit
) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val month = state.selectedMonthKey
    val daysInMonth = DateUtils.daysInMonth(month)
    val eventsByDay = remember(state.calendarEvents) { state.calendarEvents.groupBy { it.dayOfMonth } }
    val txByDay = remember(state.monthTransactions) {
        state.monthTransactions
            .filter { !it.isDeleted && it.status == TransactionStatus.CONFIRMED.name }
            .groupBy { DateUtils.dayOfMonth(it.timestampMillis) }
    }
    val spendByDay = remember(txByDay) {
        txByDay.mapValues { (_, list) -> list.filter { it.type == TransactionType.EXPENSE.name }.sumOf { it.amountPaise } }
    }
    val today = if (month == DateUtils.currentMonthKey()) DateUtils.dayOfMonth(System.currentTimeMillis()) else 0
    var selected by rememberSaveable(month) { mutableIntStateOf(today.coerceAtLeast(1)) }

    fun kindColor(kind: String) = when (kind) {
        "Salary" -> fin.income
        "Card" -> fin.expense
        "EMI" -> fin.warning
        else -> fin.transfer
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("calendar_page"),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(DateUtils.formatMonthLabel(month), style = StitchTextStyles.labelLg, modifier = Modifier.weight(1f))
                StitchMonthArrows(onPrev = { onShiftMonth(-1) }, onNext = { onShiftMonth(1) })
            }
        }
        item {
            StitchTonalBand {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.clearAndSetSemantics { }) {
                        listOf("S", "M", "T", "W", "T", "F", "S").forEach {
                            Text(
                                it, style = StitchTextStyles.monoSm, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    val offset = DateUtils.firstDayOfWeekOffset(month)
                    val peak = (spendByDay.values.maxOrNull() ?: 0L).coerceAtLeast(1L)
                    for (row in 0 until (offset + daysInMonth + 6) / 7) Row {
                        for (col in 0 until 7) {
                            val day = row * 7 + col - offset + 1
                            if (day !in 1..daysInMonth) {
                                Spacer(Modifier.weight(1f).height(48.dp))
                                continue
                            }
                            val events = eventsByDay[day].orEmpty()
                            val spent = spendByDay[day] ?: 0L
                            // Shading shows how much was spent, so it goes when balances are hidden.
                            val shade = if (spent > 0L && !masked) 0.10f + 0.35f * (spent.toFloat() / peak) else 0f
                            val description = buildString {
                                append("$day ${DateUtils.formatMonthLabel(month)}")
                                if (events.isNotEmpty()) append(", ${events.size} due")
                                if (spent > 0L && !masked) append(", spent ${MoneyFormatter.formatPaise(spent)}")
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (day == selected) MaterialTheme.colorScheme.primary else fin.expense.copy(alpha = shade))
                                    .then(
                                        if (day == today) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier
                                    )
                                    .selectable(selected = day == selected, role = Role.Button) { selected = day }
                                    .semantics { contentDescription = description },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    "$day",
                                    style = StitchTextStyles.labelLg,
                                    color = if (day == selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.clearAndSetSemantics { }
                                )
                                Box(
                                    Modifier
                                        .height(6.dp)
                                        .padding(top = 1.dp)
                                ) {
                                    if (events.isNotEmpty()) StitchDot(
                                        if (day == selected) MaterialTheme.colorScheme.onPrimary else kindColor(events.first().kind),
                                        size = 5.dp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        val dayEvents = eventsByDay[selected].orEmpty()
        val dayTxs = txByDay[selected].orEmpty()
        item {
            StitchGroupLabel(
                "$selected ${DateUtils.formatMonthLabel(month)}" +
                    (spendByDay[selected]?.takeIf { it > 0L }?.let { " · Spent ${MoneyFormatter.formatPaise(it, masked)}" }.orEmpty()),
                modifier = Modifier.padding(top = 24.dp)
            )
        }
        if (dayEvents.isEmpty() && dayTxs.isEmpty()) item {
            Text(
                "Nothing due or recorded on this day.",
                style = StitchTextStyles.bodyMd,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }
        items(dayEvents, key = { "day-${it.id}" }) { EventRow(it, month, masked, kindColor(it.kind)) { onOpenEvent(it) } }
        items(dayTxs, key = { "tx-${it.id}" }) { tx ->
            val out = tx.type == TransactionType.EXPENSE.name
            StitchListRow(
                title = tx.merchant.ifBlank { tx.type.lowercase().replaceFirstChar(Char::uppercase) },
                supporting = DateUtils.formatFriendlyDateTime(tx.timestampMillis),
                trailing = {
                    StitchAmount(
                        if (out) -tx.amountPaise else tx.amountPaise, masked,
                        showPlusForPositive = tx.type == TransactionType.INCOME.name || tx.type == TransactionType.REFUND.name
                    )
                },
                showBottomDivider = true
            )
        }
        item { StitchGroupLabel("All events in ${DateUtils.formatMonthLabel(month)}", modifier = Modifier.padding(top = 24.dp)) }
        if (state.calendarEvents.isEmpty()) item {
            Text(
                "Card due dates, EMIs, bills and salary appear here once you add them.",
                style = StitchTextStyles.bodyMd,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }
        items(state.calendarEvents, key = { it.id }) { EventRow(it, month, masked, kindColor(it.kind)) { onOpenEvent(it) } }
    }
}

@Composable
private fun EventRow(event: CalendarEventUi, month: String, masked: Boolean, color: Color, onClick: () -> Unit) = StitchListRow(
    title = event.title,
    supporting = "${event.dayOfMonth} ${DateUtils.formatMonthLabel(month)} · ${event.kind}",
    leading = { StitchDot(color) },
    onClick = onClick,
    trailing = { StitchAmount(event.amountPaise, masked, showPlusForPositive = event.kind == "Salary") },
    showBottomDivider = true
)
