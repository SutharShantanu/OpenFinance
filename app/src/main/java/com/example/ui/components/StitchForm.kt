package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils

/**
 * Forms open full screen (M3: forms with keyboard input on compact screens), so a stray
 * swipe or scrim tap can't discard what was typed. Close (X) or back dismisses; Save lives in [content].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StitchFormSheet(
    title: String,
    onDismiss: () -> Unit,
    scrollableContent: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    StitchFullScreen(onDismiss) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                androidx.compose.material3.TopAppBar(
                    title = { Text(title, style = StitchTextStyles.headlineMd, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                    },
                    colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
                val baseModifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                Column(
                    modifier = if (scrollableContent) baseModifier.verticalScroll(rememberScrollState()) else baseModifier,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    content()
                }
            }
    }
}

/**
 * A page in its own window over the whole screen. A window takes over screenshot blocking only when it opens;
 * [secure] covers a page on which the user turns it on.
 */
@Composable
internal fun StitchFullScreen(onDismiss: () -> Unit, secure: Boolean = false, content: @Composable () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false,
            securePolicy = if (secure) androidx.compose.ui.window.SecureFlagPolicy.SecureOn else androidx.compose.ui.window.SecureFlagPolicy.Inherit)
    ) {
        // A dialog has its own window, so its status and navigation icons need the theme's contrast too.
        val view = androidx.compose.ui.platform.LocalView.current
        val lightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        androidx.compose.runtime.SideEffect {
            (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { window ->
                androidx.core.view.WindowCompat.getInsetsController(window, view).run {
                    isAppearanceLightStatusBars = lightSurface
                    isAppearanceLightNavigationBars = lightSurface
                }
            }
        }
        androidx.compose.material3.Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            content()
        }
    }
}

/** Label above a borderless text box, closed by a hairline. */
@Composable
fun StitchFormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    testTag: String? = null,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None
) {
    Column(modifier = modifier) {
        BasicTextField(
            visualTransformation = visualTransformation,
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 4,
            textStyle = StitchTextStyles.titleMd.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = keyboardOptions,
            // Merged so screen readers announce the label with the field.
            modifier = (if (testTag != null) Modifier.testTag(testTag) else Modifier).semantics(mergeDescendants = true) {}.fillMaxWidth(),
            decorationBox = { field ->
                Column(modifier = Modifier.heightIn(min = 64.dp).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StitchFieldLabel(label)
                    Box {
                        if (value.isEmpty()) Text(placeholder, style = StitchTextStyles.bodyLg, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        field()
                    }
                }
            }
        )
        StitchHairline()
    }
}

@Composable
private fun StitchFieldLabel(label: String) =
    Text(label, style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** A form row that opens something: label, current value and an icon. */
@Composable
fun StitchPickerField(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Filled.ExpandMore,
    testTag: String? = null
) {
    Column(modifier = modifier) {
        Row(
            modifier = (if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StitchFieldLabel(label)
                Text(value, style = StitchTextStyles.titleMd, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        StitchHairline()
    }
}

@Composable
fun <T> StitchDropdownField(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Choose",
    testTag: String? = null
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        StitchPickerField(label, options.firstOrNull { it.first == selected }?.second ?: placeholder, { open = true }, testTag = testTag)
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { onSelect(value); open = false })
            }
        }
    }
}

/** Picks a day no later than today and keeps the time of day in [millis]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StitchDateField(label: String, millis: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    StitchPickerField(label, DateUtils.formatShortDate(millis), { open = true }, modifier, Icons.Filled.CalendarMonth, "date_field")
    if (!open) return
    val lastDay = DateUtils.localDayToUtc(maxOf(millis, System.currentTimeMillis()))
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = DateUtils.localDayToUtc(millis),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= lastDay
        }
    )
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton(onClick = {
                picker.selectedDateMillis?.let { onChange(DateUtils.utcDayToLocal(it, timeOf = millis)) }
                open = false
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
    ) { DatePicker(state = picker) }
}

/** The large rupee entry at the top of money forms. */
@Composable
fun StitchAmountInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    testTag: String,
    footer: @Composable () -> Unit = {}
) {
    StitchTonalBand {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val style: TextStyle = StitchTextStyles.displayMobile
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().testTag(testTag).semantics(mergeDescendants = true) {},
                decorationBox = { field ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StitchFieldLabel(label)
                        Row {
                            Text("₹ ", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Box {
                                if (value.isEmpty()) Text("0", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                field()
                            }
                        }
                    }
                }
            )
            footer()
        }
    }
}

@Composable
fun StitchSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = StitchTextStyles.bodyLg, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Filled block used for single-choice filters. */
@Composable
fun StitchChoiceTile(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.primary else colors.surfaceContainerLow)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = StitchTextStyles.labelMd, color = if (selected) colors.onPrimary else colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One value over time, the latest point marked. Hidden balances draw no line, since its shape would give them away. */
@Composable
fun StitchTrendLine(values: List<Long>, masked: Boolean, description: String, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val dot = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
            .semantics { contentDescription = if (masked) "Balance chart, amounts hidden" else description }
    ) {
        val pad = 8.dp.toPx()
        listOf(0.25f, 0.75f).forEach { f -> drawLine(grid, Offset(0f, size.height * f), Offset(size.width, size.height * f), 1.dp.toPx()) }
        if (masked || values.size < 2) return@Canvas
        val low = values.min()
        val range = (values.max() - low).toFloat()
        val points = values.mapIndexed { i, v ->
            Offset(
                pad + (size.width - 2 * pad) * i / (values.size - 1),
                pad + (size.height - 2 * pad) * (if (range == 0f) 0.5f else 1f - (v - low) / range)
            )
        }
        points.zipWithNext { a, b -> drawLine(line, a, b, 2.dp.toPx(), StrokeCap.Round) }
        drawCircle(line, 5.dp.toPx(), points.last())
        drawCircle(dot, 3.dp.toPx(), points.last())
    }
}
