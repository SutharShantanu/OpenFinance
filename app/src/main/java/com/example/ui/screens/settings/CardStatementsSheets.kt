@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.platform.email.CachedCardStatement
import com.example.ui.components.AmountText
import com.example.ui.components.BadgeTone
import com.example.ui.components.DayBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.SectionHeader
import com.example.ui.components.SummaryList
import com.example.ui.components.SummaryRow
import com.example.ui.components.dueTone
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.ListStyle
import com.example.ui.theme.MoneyFontFamily
import com.example.ui.theme.appButtonShapes
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardStatementDetailSheet(
    cardLabel: String,
    last4: String,
    statement: CachedCardStatement,
    emiCount: Int,
    emiLeftPaise: Long,
    masked: Boolean,
    hasHistoryAction: Boolean,
    onOpenHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    fun money(p: Long) = if (masked) "••••" else MoneyFormatter.formatPaise(p)
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val monthFmt = remember(locale) { SimpleDateFormat("MMMM yyyy", locale) }
    val monthLabel = monthFmt.format(Date(statement.statementDateMillis))

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "STATEMENT · ••$last4 · ${monthLabel.uppercase(locale)}",
                    style = ExpressiveTextStyles.eyebrow,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(cardLabel, style = MaterialTheme.typography.titleLargeEmphasized)
                AmountText(
                    paise = statement.totalDuePaise,
                    masked = masked,
                    style = MaterialTheme.typography.displaySmallEmphasized
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DayBadge("Generated ${DateUtils.formatDayMonth(statement.statementDateMillis)}", BadgeTone.Done)
                statement.dueDateMillis?.let { due ->
                    val dueIn = DateUtils.daysUntil(due)
                    val tone = if (statement.totalDuePaise <= 0L) BadgeTone.Done else dueTone(dueIn)
                    DayBadge("Due ${DateUtils.formatDayMonth(due)}", tone)
                }
                DayBadge(statement.sourceLabel, BadgeTone.Neutral)
            }

            SummaryList {
                SummaryRow("Statement date", DateUtils.formatShortDate(statement.statementDateMillis))
                statement.minDuePaise?.let { SummaryRow("Minimum due", money(it)) }
                statement.dueDateMillis?.let { SummaryRow("Payment due date", DateUtils.formatShortDate(it)) }
                statement.creditLimitPaise?.takeIf { it > 0L }?.let { SummaryRow("Credit limit", money(it)) }
                if (emiCount > 0) {
                    SummaryRow("Active EMIs ($emiCount)", money(emiLeftPaise))
                }
                SummaryRow("Total bill due", money(statement.totalDuePaise), total = true)
            }

            val plans = statement.emis?.plans.orEmpty()
            if (plans.isNotEmpty()) {
                SectionHeader(title = "EMI plans in this statement")
                Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                    plans.forEachIndexed { idx, plan ->
                        ExpressiveSegmentedItem(
                            index = idx,
                            count = plans.size,
                            headline = plan.product.ifBlank { "Card EMI" },
                            supporting = "${plan.pending} of ${plan.tenure} left · EMI ${money(plan.emiPaise)}",
                            trailing = {
                                AmountText(
                                    paise = plan.outstandingPaise,
                                    masked = masked,
                                    style = MaterialTheme.typography.titleSmallEmphasized
                                )
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (hasHistoryAction) {
                    FilledTonalButton(
                        onClick = onOpenHistory,
                        shapes = appButtonShapes(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("History")
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    shapes = appButtonShapes(),
                    modifier = Modifier.weight(1f)
                ) { Text("Close") }
            }
        }
    }
}

@Composable
internal fun CardStatementHistorySheet(
    cardLabel: String,
    last4: String,
    statements: List<CachedCardStatement>,
    masked: Boolean,
    onSelectStatement: (CachedCardStatement) -> Unit,
    onDismiss: () -> Unit
) {
    fun money(p: Long) = if (masked) "••••" else MoneyFormatter.formatPaise(p)
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val monthFmt = remember(locale) { SimpleDateFormat("MMMM yyyy", locale) }
    val shortMonthFmt = remember(locale) { SimpleDateFormat("MMM", locale) }
    val shortYearFmt = remember(locale) { SimpleDateFormat("yy", locale) }
    val avgPaise = remember(statements) {
        if (statements.isEmpty()) 0L else statements.sumOf { it.totalDuePaise } / statements.size
    }
    val highestPaise = remember(statements) {
        statements.maxOfOrNull { it.totalDuePaise } ?: 0L
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "STATEMENT HISTORY · ••$last4",
                    style = ExpressiveTextStyles.eyebrow,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(cardLabel, style = MaterialTheme.typography.titleLargeEmphasized)
            }

            if (statements.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "No previous statements yet",
                    subtitle = "Connect Gmail Statements to keep monthly card bills here."
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatementStatTile(
                        label = "Statements",
                        value = "${statements.size}",
                        modifier = Modifier.weight(1f)
                    )
                    StatementStatTile(
                        label = "Monthly avg",
                        value = if (masked) "••••" else MoneyFormatter.formatCompactPaise(avgPaise),
                        modifier = Modifier.weight(1f)
                    )
                    StatementStatTile(
                        label = "Highest",
                        value = if (masked) "••••" else MoneyFormatter.formatCompactPaise(highestPaise),
                        modifier = Modifier.weight(1f)
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)
                ) {
                    items(statements.size, key = { statements[it].id }) { idx ->
                        val st = statements[idx]
                        val isLatest = idx == 0
                        val itemShape = ListItemDefaults.segmentedShapes(
                            index = idx,
                            count = statements.size
                        ).shape
                        val containerColor = if (isLatest) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        val badgeBg = if (isLatest) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                        val badgeFg = if (isLatest) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val dateObj = Date(st.statementDateMillis)
                        val meta = buildList {
                            add("Billed ${DateUtils.formatDayMonth(st.statementDateMillis)}")
                            st.dueDateMillis?.let { add("Due ${DateUtils.formatDayMonth(it)}") }
                        }.joinToString(" · ")

                        Surface(
                            onClick = { onSelectStatement(st) },
                            shape = itemShape,
                            color = containerColor,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = badgeBg,
                                    contentColor = badgeFg,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            shortMonthFmt.format(dateObj).uppercase(locale),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = MoneyFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Text(
                                            shortYearFmt.format(dateObj),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = MoneyFontFamily,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            monthFmt.format(dateObj),
                                            style = MaterialTheme.typography.titleSmallEmphasized,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isLatest) DayBadge("Latest", BadgeTone.Done)
                                    }
                                    Text(
                                        meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    st.minDuePaise?.let { minDue ->
                                        Text(
                                            "Min due ${money(minDue)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = MoneyFontFamily,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    AmountText(
                                        paise = st.totalDuePaise,
                                        masked = masked,
                                        style = MaterialTheme.typography.titleMediumEmphasized
                                    )
                                    Icon(
                                        Icons.Filled.ChevronRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = onDismiss,
                shapes = appButtonShapes(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Done") }
        }
    }
}

@Composable
private fun StatementStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = ExpressiveShapes.CardMedium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                value,
                style = MaterialTheme.typography.titleSmallEmphasized,
                fontFamily = MoneyFontFamily,
                maxLines = 1
            )
        }
    }
}
