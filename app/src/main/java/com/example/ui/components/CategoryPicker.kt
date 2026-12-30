package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.CategoryEntity

/** Full-screen category list with search. [noneLabel] adds a row that clears the category. */
@Composable
fun CategoryPickerSheet(
    categories: List<CategoryEntity>,
    selectedId: String?,
    onSelect: (CategoryEntity?) -> Unit,
    onDismiss: () -> Unit,
    noneLabel: String? = null,
    onCreate: ((String) -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    val matches = remember(categories, query) { categories.filter { it.name.contains(query.trim(), ignoreCase = true) } }
    StitchFormSheet(title = "Select category", onDismiss = onDismiss, scrollableContent = false) {
        StitchSearchField(query, { query = it }, "Search categories", testTag = "category_search")
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f).testTag("category_list")) {
            if (noneLabel != null && query.isBlank()) item {
                StitchListRow(
                    title = noneLabel, onClick = { onSelect(null) }, showBottomDivider = true,
                    trailing = { if (selectedId == null) SelectedCheck() }
                )
            }
            groupCategories(matches).forEach { (name, list) ->
                item { StitchGroupLabel(name, modifier = Modifier.padding(top = 20.dp)) }
                items(list, key = { it.id }) { cat ->
                    StitchListRow(
                        title = cat.name,
                        onClick = { onSelect(cat) },
                        showBottomDivider = true,
                        leading = {
                            Icon(
                                categoryIconForName(cat.iconName), contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)
                            )
                        },
                        trailing = { if (cat.id == selectedId) SelectedCheck() }
                    )
                }
            }
            if (matches.isEmpty()) item {
                Text(
                    "No category matches “${query.trim()}”.",
                    style = StitchTextStyles.bodyMd,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            }
            if (onCreate != null && query.isNotBlank() && categories.none { it.name.equals(query.trim(), ignoreCase = true) }) item {
                Row(horizontalArrangement = Arrangement.Start) {
                    StitchTextAction("+ Add “${query.trim()}”", onClick = { onCreate(query.trim()) }, testTag = "category_create")
                }
            }
        }
    }
}

@Composable
private fun SelectedCheck() = Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
