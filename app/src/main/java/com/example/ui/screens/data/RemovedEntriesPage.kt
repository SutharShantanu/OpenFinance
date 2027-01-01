package com.example.ui.screens.data

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.RemovedEntry
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchSectionHeader
import com.example.ui.screens.salary.Note
import com.example.ui.screens.salary.PageList

/** Entries that older versions may have deleted while reading messages. Nothing is picked beforehand, and nothing comes back by itself. */
@Composable
internal fun RemovedEntriesPage(
    found: List<RemovedEntry>?, restored: Int, places: List<ImportTarget>, masked: Boolean, onSeen: () -> Unit, onRestore: (Set<String>) -> Unit, onUndo: () -> Unit
) {
    LaunchedEffect(Unit) { onSeen() }
    var picked by rememberSaveable { mutableStateOf(listOf<String>()) }
    var asking by rememberSaveable { mutableStateOf(false) }
    val entries = found.orEmpty()
    val chosen = picked.filter { id -> entries.any { it.id == id } }.toSet()
    if (asking && chosen.isNotEmpty()) {
        val ticked = entries.filter { it.id in chosen }
        val twice = ticked.count { it.twin != null }
        val unsure = ticked.count { !it.certain }
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Restore ${plural(ticked.size, "entry", "entries")}?") },
            text = {
                Text(
                    listOfNotNull(
                        ticked.take(5).joinToString("\n") { "${it.title}, ${MoneyFormatter.formatPaise(it.amountPaise, masked)}" } + if (ticked.size > 5) "\nand ${ticked.size - 5} more" else "",
                        "${plural(twice, "entry", "entries")} may be in your ledger already and would count twice.".takeIf { twice > 0 },
                        "You may have deleted ${if (ticked.size == 1) "it" else if (unsure == 1) "one of them" else "$unsure of them"} yourself.".takeIf { unsure > 0 },
                        "Your totals update, and a balance that wasn't set right since moves too. You can undo this here."
                    ).joinToString("\n\n"),
                    Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = { TextButton(onClick = { asking = false; onRestore(chosen); picked = emptyList() }, modifier = Modifier.testTag("removed_confirm")) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { asking = false }, modifier = Modifier.testTag("removed_cancel")) { Text("Cancel") } }
        )
    }
    fun LazyListScope.group(title: String, note: String, list: List<RemovedEntry>) {
        if (list.isEmpty()) return
        item { StitchSectionHeader(title, modifier = Modifier.padding(top = 20.dp)); Note(note, Modifier.padding(bottom = 8.dp)); StitchHairline() }
        items(list, key = { it.id }) { e ->
            val place = places.firstOrNull { it.accountId == e.accountId && it.cardId == e.creditCardId && (e.accountId != null || e.creditCardId != null) }?.label
            TickRow(
                e.title,
                listOfNotNull(
                    (if (e.isLoan) "Card EMI loan, started " else "") + DateUtils.formatShortDate(e.atMillis),
                    place ?: "No account".takeIf { !e.isLoan }, e.description.takeIf { it.isNotBlank() && it != e.title }, "with receipt".takeIf { e.hasReceipt }
                ).joinToString(" · ") + "\nRemoved ${stamp(e.removedAtMillis)}" +
                    (e.twin?.let { if (e.isLoan) "\nYour statement's plan \"$it\" has the same amount. Restoring this counts both." else "\nMay be the same as \"$it\", which is in your ledger. Restoring this counts both." } ?: ""),
                e.id in chosen, "removed_${e.id}", trailing = MoneyFormatter.formatPaise(e.amountPaise, masked)
            ) { on -> picked = ArrayList(if (on) picked + e.id else picked - e.id) }
        }
    }
    PageList("removed_page") {
        item {
            Lead(
                "From version 1.0.52 and older", if (found != null && entries.isEmpty()) "Nothing left to check" else "Entries you may be missing",
                "Reading bank messages and card statements could delete entries you had typed. That is fixed. Choose what to bring back; nothing is restored by itself."
            )
        }
        group("Deleted by the fault", "The time of deletion proves it.", entries.filter { it.certain })
        group("Not certain", "These look the same as entries you deleted yourself, and OpenFinance can't tell which it was. Restore only what you miss.", entries.filter { !it.certain })
        item {
            if (entries.isNotEmpty()) MainButton(if (chosen.isEmpty()) "Choose entries to restore" else "Restore ${plural(chosen.size, "entry", "entries")}", "removed_restore", enabled = chosen.isNotEmpty()) { asking = true }
            if (restored > 0) QuietButton("Undo the last restore (${plural(restored, "entry", "entries")})", "removed_undo", onUndo)
        }
    }
}
