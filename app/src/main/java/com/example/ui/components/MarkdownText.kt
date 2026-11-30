package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/** "**bold**" spans and `code` ticks to styled text. */
fun markdownSpans(s: String): AnnotatedString = buildAnnotatedString {
    s.replace("`", "").split("**").forEachIndexed { i, part ->
        if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
    }
}

/** Small markdown subset for AI answers and release notes: headings, "-"/"*" bullets, **bold**. */
@Composable
fun MarkdownText(text: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        text.lines().filter { it.isNotBlank() }.forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("#") -> Text(markdownSpans(line.trimStart('#').trim()), style = MaterialTheme.typography.titleSmall)
                line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    Text(markdownSpans(line.drop(2)), style = MaterialTheme.typography.bodyMedium)
                }
                else -> Text(markdownSpans(line), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
