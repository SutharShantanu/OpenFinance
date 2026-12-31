package com.example.ui.screens.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.largeText
import com.example.ui.screens.data.MainButton
import com.example.ui.screens.data.good
import com.example.ui.screens.salary.LinkRow
import com.example.ui.screens.salary.Note

@Composable
internal fun HelpPage(go: (String) -> Unit) = GuidePage("guide_help") {
    item { Opening("OFFLINE GUIDES", "Learn how OpenFinance works", "Replay the introduction, look up a term, or see how your data is kept."); StitchHairline() }
    item { LinkRow("Getting started checklist", "Optional first steps", "help_checklist") { go("checklist") } }
    item { LinkRow("Financial terminology guide", "Net worth, cash flow, budgets, card usage and more", "help_terms") { go("terms") } }
    item { LinkRow("How local storage works", "Encryption on the phone, and backups", "help_storage") { go("storage") } }
    item { LinkRow("Offline capabilities", "What needs internet and what doesn't", "help_offline") { go("offline") } }
    item { LinkRow("Privacy & data ownership", "Who can see what, and your choices", "help_privacy") { go("privacy") } }
    item { LinkRow("Setup progress", "What is set up so far", "help_progress") { go("progress") } }
    item { LinkRow("Replay the introduction", "Four short pages. Nothing is reset", "help_intro") { go("welcome") } }
}

@Composable
internal fun TermsPage(go: (String) -> Unit) = GuidePage("guide_terms") {
    item { Opening("GLOSSARY", "Plain-language definitions for your ledger", "Open a guide to see how OpenFinance works each figure out from your own records."); StitchHairline() }
    items(LESSONS) { l -> LinkRow(l.title, l.summary, "lesson_${l.id}") { go("lesson:${l.id}") } }
    item { StitchSectionHeader("Terms in short", modifier = Modifier.padding(top = 16.dp)); StitchHairline() }
    items(TERMS) { (term, meaning) -> FactRow(term, meaning) }
}

@Composable
internal fun LessonPage(id: String, go: (String) -> Unit, onDone: () -> Unit) {
    val at = LESSONS.indexOfFirst { it.id == id }
    val l = LESSONS.getOrNull(at)
    if (l == null) { GuidePage("guide_lesson") { item { Note("This guide isn't available.") } }; return }
    val next = LESSONS.getOrNull(at + 1)
    GuidePage("guide_lesson") {
        item { Opening(l.eyebrow, l.headline, l.body) }
        item {
            StitchTonalBand {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    l.facts.forEachIndexed { i, (name, detail, tone) ->
                        if (i > 0) StitchHairline()
                        val color = when (tone) { Tone.GOOD -> good(); Tone.BAD -> MaterialTheme.colorScheme.error; Tone.PLAIN -> MaterialTheme.colorScheme.onSurface }
                        if (largeText()) Column(Modifier.semantics(mergeDescendants = true) {}.padding(vertical = 12.dp)) { Text(name, style = StitchTextStyles.titleMd, color = color); Note(detail) }
                        else Row(Modifier.semantics(mergeDescendants = true) {}.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(name, style = StitchTextStyles.titleMd, color = color)
                            Text(detail, style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        item { StitchSectionHeader("How OpenFinance counts it", modifier = Modifier.padding(top = 16.dp)); StitchHairline() }
        items(l.rules) { (title, detail) -> FactRow(title, detail) }
        item { if (next != null) MainButton("Next: ${next.title.removePrefix("Understanding ").replaceFirstChar { it.uppercase() }}", "lesson_next") { go("lesson:${next.id}") } else MainButton("Back to the guides", "lesson_done", onClick = onDone) }
    }
}
