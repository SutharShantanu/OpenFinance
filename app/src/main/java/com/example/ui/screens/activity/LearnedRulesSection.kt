@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.screens.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.CategoryEntity
import com.example.domain.engine.PayeeRule
import com.example.domain.engine.PayeeRuleEngine
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles

@Composable
internal fun LearnedRulesSection(
    rulesJson: String,
    categories: List<CategoryEntity>,
    onSaveRule: (PayeeRule) -> Unit,
    onDeleteRule: (String) -> Unit
) {
    val rules = remember(rulesJson) {
        PayeeRuleEngine.decodeRules(rulesJson)
            .values
            .sortedWith(compareByDescending<PayeeRule> { it.isUpiRule }.thenByDescending { it.isUserRule }.thenByDescending { it.lastUsedAt })
    }
    val catsById = remember(categories) { categories.associateBy { it.id } }
    var query by remember { mutableStateOf("") }
    var editingRule by remember { mutableStateOf<PayeeRule?>(null) }

    val filtered = remember(rules, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) rules
        else rules.filter { r ->
            r.displayKey().lowercase().contains(q) ||
                r.displayName.orEmpty().lowercase().contains(q) ||
                r.tags.any { it.lowercase().contains(q) } ||
                catsById[r.categoryId]?.name.orEmpty().lowercase().contains(q)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "LEARNED UPI & MERCHANT RULES (${rules.size})",
            style = ExpressiveTextStyles.eyebrow,
            color = MaterialTheme.colorScheme.primary
        )
        if (rules.isEmpty()) {
            Card(
                shape = ExpressiveShapes.CardMedium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Pick a category or add tags on any transaction — OpenFinance remembers its UPI ID and merchant stem automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            if (rules.size >= 4) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    placeholder = { Text("Search UPI ID, merchant, or tag…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            filtered.take(40).forEach { rule ->
                Card(
                    shape = ExpressiveShapes.CardMedium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = ExpressiveShapes.CardCompact,
                                    color = if (rule.isUpiRule) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        if (rule.isUpiRule) "UPI" else "Merchant",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (rule.isUpiRule) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Surface(
                                    shape = ExpressiveShapes.CardCompact,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        if (rule.isUserRule) "You" else "AI",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                rule.displayName?.takeIf { it.isNotBlank() } ?: rule.displayKey(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (!rule.displayName.isNullOrBlank()) {
                                Text(rule.displayKey(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            val catName = catsById[rule.categoryId]?.name
                            val tagLine = rule.tags.joinToString(" ") { "#$it" }
                            val detail = listOfNotNull(catName, tagLine.takeIf { it.isNotBlank() }).joinToString(" · ")
                            if (detail.isNotBlank()) {
                                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Row {
                            IconButton(onClick = { editingRule = rule }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit rule for ${rule.displayName?.takeIf { it.isNotBlank() } ?: rule.displayKey()}", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteRule(rule.key) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete rule for ${rule.displayName?.takeIf { it.isNotBlank() } ?: rule.displayKey()}", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    editingRule?.let { rule ->
        EditPayeeRuleDialog(
            rule = rule,
            categories = categories.filter { !it.isDeleted && !it.isArchived },
            onDismiss = { editingRule = null },
            onSave = { updated ->
                onSaveRule(updated)
                editingRule = null
            }
        )
    }
}

@Composable
private fun EditPayeeRuleDialog(
    rule: PayeeRule,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (PayeeRule) -> Unit
) {
    var selectedCatId by remember(rule.key) { mutableStateOf(rule.categoryId) }
    var tagsText by remember(rule.key) { mutableStateOf(rule.tags.joinToString(", ")) }
    var aliasText by remember(rule.key) { mutableStateOf(rule.displayName.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit rule") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(rule.displayKey(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = aliasText,
                    onValueChange = { aliasText = it },
                    label = { Text("Clean merchant name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Auto-tags (comma separated)") },
                    placeholder = { Text("e.g. office-lunch, quick-commerce") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCatId == cat.id,
                            onClick = { selectedCatId = cat.id },
                            label = { Text(cat.name) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    rule.copy(
                        categoryId = selectedCatId,
                        tags = PayeeRuleEngine.normalizeTags(tagsText.split(',')),
                        displayName = aliasText.trim().takeIf { it.length >= 2 },
                        source = PayeeRule.SOURCE_USER,
                        lastUsedAt = System.currentTimeMillis()
                    )
                )
            }) { Text("Save rule") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
