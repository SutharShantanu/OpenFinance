package com.example.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule

/** What is wrong for a screen reader or a finger on the page now shown: no heading, unnamed or small controls. */
fun ComposeContentTestRule.pageProblems(name: String, needsHeading: Boolean = true): List<String> = buildList {
    if (needsHeading && onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes().isEmpty()) add("$name has no heading")
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNodes().forEach { n ->
        val c = n.config
        val label = c.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty() + c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty() + c.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
        if (label.isBlank()) add("$name has an unnamed control")
        if (n.size.height < 47.5f * density.density) add("$name: '$label' is ${n.size.height / density.density}dp high")
    }
}
