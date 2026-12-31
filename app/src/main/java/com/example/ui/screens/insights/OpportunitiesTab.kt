package com.example.ui.screens.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.domain.engine.OpportunityKind
import com.example.platform.notifications.AlertNotificationHelper
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.largeText
import com.example.ui.screens.data.Lead
import com.example.ui.screens.data.good
import com.example.ui.screens.salary.Note

private fun action(kind: OpportunityKind) = when (kind) {
    OpportunityKind.BUDGET -> "Open budgets"
    OpportunityKind.UNUSUAL -> "Review spending"
    OpportunityKind.CARD, OpportunityKind.LOAN -> "Open cards and loans"
    OpportunityKind.CASH -> "View cash flow"
    OpportunityKind.PAYSLIP -> "Open payslips"
}

@Composable
internal fun OpportunitiesTab(state: InsightsUiState, onOpen: (OpportunityKind) -> Unit) {
    val masked = state.prefs.hideBalances
    fun text(s: String) = if (masked) AlertNotificationHelper.withoutAmounts(s) else s
    LazyColumn(Modifier.fillMaxSize().testTag("opportunities"), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            val n = state.opportunities.size
            Lead("From your records · ${DateUtils.formatMonthLabel(state.selectedMonthKey)}", if (n == 0) "Nothing needs a look" else if (n == 1) "1 thing worth a look" else "$n things worth a look",
                "Worked out on this phone from your own entries. No product suggestions, and not financial advice.")
        }
        if (state.opportunities.isEmpty()) item { Note("Budgets, card usage, loans, cash and payslips are checked each time you open this. Something appears here only when your records show it.", Modifier.padding(top = 16.dp)) }
        else item { StitchSectionHeader("Worth reviewing"); StitchHairline() }
        items(state.opportunities) { o ->
            val urgent = o.kind == OpportunityKind.BUDGET || o.kind == OpportunityKind.UNUSUAL || o.kind == OpportunityKind.CASH
            val color = if (urgent) MaterialTheme.colorScheme.error else good()
            Column(Modifier.fillMaxWidth().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (largeText()) { Text(o.kind.label, style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.primary); StitchTag(text(o.figure), color) }
                else Row { Text(o.kind.label, style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f)); StitchTag(text(o.figure), color) }
                Text(text(o.title), style = StitchTextStyles.titleMd)
                Note(text(o.why))
                StitchTextAction(action(o.kind), { onOpen(o.kind) }, testTag = "opportunity_${o.kind.name}")
                StitchHairline()
            }
        }
    }
}
