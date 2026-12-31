package com.example.ui.screens.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.largeText
import com.example.ui.screens.salary.Note
import com.example.ui.theme.LocalFinancialColors

/** Scrolling text with the main actions held at the bottom. Widths stay readable on a tablet. */
@Composable
internal fun GuidePage(tag: String, bottom: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit) = Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
    Column(Modifier.widthLimit().fillMaxSize()) {
        // With very large text the actions scroll along, so they can't cover half the page.
        val pinned = bottom != null && !largeText()
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag(tag), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp + if (pinned) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            content()
            if (bottom != null && !pinned) item { bottom() }
        }
        if (pinned) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 12.dp)) { bottom!!() }
    }
}

private fun Modifier.widthLimit() = this.then(Modifier.width(640.dp))

/** Small line, headline and explanation at the top of a page. */
@Composable
internal fun Opening(eyebrow: String?, title: String? = null, body: String, step: Int? = null, large: Boolean = false) = Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    step?.let { StepBar(it) }
    val mono = eyebrow != null && eyebrow == eyebrow.uppercase()
    if (eyebrow != null) Text(eyebrow, style = if (mono) StitchTextStyles.monoSm else StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = if (step != null) 12.dp else 0.dp))
    title?.let { Text(it, style = if (large) StitchTextStyles.displayMobile else StitchTextStyles.headlineLg, modifier = Modifier.padding(top = if (eyebrow == null) 12.dp else 0.dp).semantics { heading() }) }
    Text(body, style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun StepBar(step: Int) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
    Text("Step $step of 4", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        (1..4).forEach { Box(Modifier.width(if (it == step) 20.dp else 8.dp).height(3.dp).background(if (it <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)) }
    }
}

/** A statement with an optional icon and a word on the right. Not tappable. */
@Composable
internal fun FactRow(title: String, detail: String, tag: String? = null, tagColor: Color = LocalFinancialColors.current.income, icon: ImageVector? = null) = Column(Modifier.semantics(mergeDescendants = true) {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        icon?.let { Icon(it, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = StitchTextStyles.titleMd)
            Note(detail)
            if (tag != null && largeText()) StitchTag(tag, tagColor)
        }
        if (tag != null && !largeText()) StitchTag(tag, tagColor)
    }
    StitchHairline()
}

@Composable
internal fun Aside(title: String, body: String, tag: String? = null) = StitchTonalBand(Modifier.padding(top = 20.dp)) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = StitchTextStyles.titleMd, modifier = Modifier.weight(1f))
            tag?.let { StitchTag(it, MaterialTheme.colorScheme.primary) }
        }
        Note(body)
    }
}
