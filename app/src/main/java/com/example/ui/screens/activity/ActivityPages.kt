package com.example.ui.screens.activity

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionType
import com.example.ui.components.CategoryPickerSheet
import com.example.ui.components.StitchChoiceTile
import com.example.ui.components.StitchDropdownField
import com.example.ui.components.StitchFormField
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPickerField
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchSearchField
import com.example.ui.components.StitchSubHeader
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.shortLabel

/** Pages that open on top of the Activity tabs. */
enum class ActivityPage { FILTERS, SOURCES, DUPLICATES }

internal fun ActivityFilterState.activeCount(): Int = listOf(
    searchQuery.isNotBlank(), typeFilter != null, accountFilterId != null, categoryFilterId != null, sourceFilter != null,
    tagFilter != null, uncategorizedOnly, minRupees.isNotBlank() || maxRupees.isNotBlank(), startDateMillis != null || endDateMillis != null
).count { it }

/** The preset ranges of the filter page, ending today. */
internal fun datePresets(now: Long = System.currentTimeMillis()): List<Pair<String, Pair<Long, Long>>> {
    fun startOfDay(daysAgo: Int) = DateUtils.utcDayToLocal(DateUtils.localDayToUtc(now) - daysAgo * 86_400_000L)
    val endOfToday = startOfDay(-1) - 1
    return listOf(
        "This month" to DateUtils.monthBounds(DateUtils.currentMonthKey(now)),
        "Last 7 days" to (startOfDay(6) to endOfToday),
        "Last 30 days" to (startOfDay(29) to endOfToday)
    )
}

@Composable
internal fun SearchFiltersPage(
    state: ActivityUiState,
    onChange: ((ActivityFilterState) -> ActivityFilterState) -> Unit,
    onClear: () -> Unit,
    onPickDates: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val f = state.filters
    var pickingCategory by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        StitchSubHeader("Search & filters", onBack) { StitchTextAction("Clear all", onClear, testTag = "filters_clear") }
        Column(
            modifier = Modifier
                .weight(1f)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("filters_page"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StitchSearchField(f.searchQuery, { q -> onChange { it.copy(searchQuery = q) } }, "Search merchant, UPI ref, or ₹ amount")
            FilterLabel("Date range")
            val presets = remember { datePresets() }
            val range = f.startDateMillis to f.endDateMillis
            fun togglePreset(r: Pair<Long, Long>) = onChange {
                if (range == r) it.copy(startDateMillis = null, endDateMillis = null) else it.copy(startDateMillis = r.first, endDateMillis = r.second)
            }
            val custom = f.startDateMillis != null && presets.none { it.second == range }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.take(2).forEach { (label, r) -> StitchChoiceTile(label, range == r, { togglePreset(r) }, Modifier.weight(1f)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.drop(2).forEach { (label, r) -> StitchChoiceTile(label, range == r, { togglePreset(r) }, Modifier.weight(1f)) }
                StitchChoiceTile(
                    if (custom) "${DateUtils.formatDayMonth(f.startDateMillis!!)} – ${f.endDateMillis?.let(DateUtils::formatDayMonth) ?: "now"}" else "Custom range",
                    custom, onPickDates, Modifier.weight(1f)
                )
            }
            FilterLabel("Type")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "All", TransactionType.EXPENSE to "Expense", TransactionType.INCOME to "Income", TransactionType.TRANSFER to "Transfer").forEach { (type, label) ->
                    StitchChoiceTile(label, f.typeFilter == type, { onChange { it.copy(typeFilter = type) } }, Modifier.weight(1f))
                }
            }
            StitchPickerField(
                "Category",
                if (f.uncategorizedOnly) "Needs category" else state.categories.firstOrNull { it.id == f.categoryFilterId }?.name ?: "All categories",
                { pickingCategory = true }, testTag = "filter_category"
            )
            StitchDropdownField(
                "Account",
                listOf<Pair<String?, String>>(null to "All accounts") + state.accounts.map { it.id to it.shortLabel() + if (it.isArchived) " (archived)" else "" },
                f.accountFilterId, { id -> onChange { it.copy(accountFilterId = id) } }
            )
            StitchDropdownField(
                "Source",
                listOf<Pair<TransactionSource?, String>>(null to "All sources") + TransactionSource.entries.map { it to it.label },
                f.sourceFilter, { src -> onChange { it.copy(sourceFilter = src) } }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val number = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                StitchFormField("Least (₹)", f.minRupees, { v -> onChange { it.copy(minRupees = v) } }, Modifier.weight(1f), "Any", keyboardOptions = number)
                StitchFormField("Most (₹)", f.maxRupees, { v -> onChange { it.copy(maxRupees = v) } }, Modifier.weight(1f), "Any", keyboardOptions = number)
            }
            StitchDropdownField(
                "Sort order", TransactionSortOption.entries.map { it to it.label },
                f.sortOption, { sort -> onChange { it.copy(sortOption = sort) } }
            )
            if (state.availableTags.isNotEmpty()) {
                FilterLabel("Tags")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.availableTags.forEach { tag ->
                        FilterChip(
                            selected = f.tagFilter == tag,
                            onClick = { onChange { it.copy(tagFilter = if (it.tagFilter == tag) null else tag) } },
                            label = { Text("#$tag") }
                        )
                    }
                }
            }
        }
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val active = f.activeCount()
            StitchTag(if (active == 1) "1 filter active" else "$active filters active", MaterialTheme.colorScheme.primary, Modifier.align(Alignment.End))
            val found = state.filteredConfirmed.size
            StitchPillButton(
                when (found) { 0 -> "No matching entries"; 1 -> "Show 1 matching entry"; else -> "Show $found matching entries" },
                onBack, Modifier.fillMaxWidth().testTag("filters_apply")
            )
        }
    }
    if (pickingCategory) CategoryPickerSheet(
        categories = state.categories.filter { !it.isArchived },
        selectedId = f.categoryFilterId,
        noneLabel = "All categories",
        onSelect = { cat -> onChange { it.copy(categoryFilterId = cat?.id, uncategorizedOnly = false) }; pickingCategory = false },
        onDismiss = { pickingCategory = false }
    )
}

@Composable
private fun FilterLabel(text: String) =
    Text(text, style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))

/** Where entries come from, with this month's count for each source. */
@Composable
internal fun TransactionSourcesPage(
    state: ActivityUiState,
    onShowSource: (TransactionSource) -> Unit,
    onReview: () -> Unit,
    onPasteSms: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val month = DateUtils.currentMonthKey()
    val (from, to) = DateUtils.monthBounds(month)
    val counts = state.allTransactions.filter { !it.isDeleted && it.timestampMillis in from..to }.groupingBy { it.source }.eachCount()
    val waiting = state.pendingDetections.groupingBy { it.rawSource }.eachCount()
    Column(modifier = Modifier.fillMaxSize()) {
        StitchSubHeader("Transaction sources", onBack)
        LazyColumn(modifier = Modifier.fillMaxSize().testTag("sources_page"), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp)) {
            item {
                Text("Every entry is read and stored on this device.", style = StitchTextStyles.headlineMd, modifier = Modifier.padding(bottom = 20.dp))
            }
            items(TransactionSource.entries) { source ->
                val count = counts[source.name] ?: 0
                val pending = waiting[source.name] ?: 0
                StitchListRow(
                    title = source.label,
                    supporting = when (source) {
                        TransactionSource.MANUAL -> "Recorded by you in the app."
                        TransactionSource.SMS_INBOX -> "Read from bank SMS on this phone."
                        TransactionSource.SMS_PASTE -> "Read from bank messages you pasted."
                        TransactionSource.NOTIFICATION -> "Read from UPI and bank notifications."
                        TransactionSource.CSV_IMPORT -> "Imported from a statement file."
                    } + " $count ${if (count == 1) "entry" else "entries"} in ${DateUtils.formatMonthLabel(month).substringBefore(' ')}.",
                    showTopDivider = source == TransactionSource.entries.first(),
                    showBottomDivider = true,
                    onClick = { onShowSource(source) },
                    trailing = { if (pending > 0) StitchTag("$pending to review", MaterialTheme.colorScheme.primary) }
                )
            }
            item {
                Column(modifier = Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.pendingDetections.isNotEmpty()) StitchPillButton("Review ${state.pendingDetections.size} waiting", onReview, Modifier.fillMaxWidth())
                    StitchTextAction("Paste a bank SMS", onPasteSms, Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
    }
}

/** Detected entries that look like something already in the ledger. */
@Composable
internal fun DuplicateReviewPage(
    state: ActivityUiState,
    onSkip: (DetectionRecordEntity) -> Unit,
    onAddAnyway: (DetectionRecordEntity) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val duplicates = state.pendingDetections.filter { it.matchedDuplicateTxId != null }
    Column(modifier = Modifier.fillMaxSize()) {
        StitchSubHeader("Duplicate review", onBack)
        LazyColumn(modifier = Modifier.fillMaxSize().testTag("duplicates_page"), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp)) {
            item {
                Text(
                    when (duplicates.size) { 0 -> "No possible duplicates"; 1 -> "1 possible duplicate"; else -> "${duplicates.size} possible duplicates" },
                    style = StitchTextStyles.titleMd
                )
                Text(
                    "Matched by amount and time. Skip one to keep it from being counted twice.",
                    style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 20.dp)
                )
            }
            items(duplicates, key = { it.id }) { det ->
                val match = state.allTransactions.firstOrNull { it.id == det.matchedDuplicateTxId }
                val where = match?.let { m -> state.accounts.firstOrNull { it.id == m.accountId }?.shortLabel() ?: state.creditCards.firstOrNull { it.id == m.creditCardId }?.shortLabel() }
                Column {
                    StitchListRow(
                        title = "${det.merchant} · ${DateUtils.formatShortDate(det.timestampMillis)}",
                        supporting = (if (match != null) "Already in ${where ?: "your ledger"} as ${match.merchant}, ${DateUtils.formatFriendlyDateTime(match.timestampMillis)}" else "The same alert was already read") +
                            " · ${MoneyFormatter.formatPaise(det.amountPaise, state.prefs.hideBalances)}",
                        showTopDivider = det == duplicates.first()
                    )
                    Row {
                        StitchTextAction("Skip", { onSkip(det) })
                        StitchTextAction("Add anyway", { onAddAnyway(det) }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    com.example.ui.components.StitchHairline()
                }
            }
            if (duplicates.size > 1) item {
                StitchPillButton("Skip all ${duplicates.size}", { duplicates.forEach(onSkip) }, Modifier.fillMaxWidth().padding(top = 24.dp))
            }
        }
    }
}
