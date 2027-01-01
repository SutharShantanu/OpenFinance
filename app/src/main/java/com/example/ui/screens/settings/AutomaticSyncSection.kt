package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.util.DateUtils
import com.example.data.preferences.UserPreferences
import com.example.platform.schedule.ScheduledTask
import com.example.platform.schedule.TaskState
import com.example.platform.schedule.TaskStatus
import com.example.ui.components.BadgeTone
import com.example.ui.components.DayBadge
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.ExpressiveShapeSeat
import com.example.ui.components.ExpressiveSwitch
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.appButtonShapes
import java.util.Calendar
import java.util.Date

/** Shows every background job: when it runs next, how the last run went, and lets the user change it. */
@Composable
internal fun AutomaticSyncSection(
    prefs: UserPreferences,
    statuses: List<TaskStatus>,
    onEnabled: (ScheduledTask, Boolean) -> Unit,
    onTime: (ScheduledTask, Int) -> Unit,
    onRunNow: (ScheduledTask) -> Unit
) {
    var editing by remember { mutableStateOf<ScheduledTask?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScheduledTask.entries.forEach { task ->
            TaskCard(
                task, prefs, statuses.firstOrNull { it.task == task },
                onEnabled = { onEnabled(task, it) }, onEditTime = { editing = task }, onRunNow = { onRunNow(task) }
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val sms = if (BuildConfig.DIRECT) 1 else 0
            if (BuildConfig.DIRECT) ExpressiveSegmentedItem(index = 0, count = 3, headline = "Bank SMS", supporting = "Read as soon as each one arrives")
            ExpressiveSegmentedItem(index = sms, count = sms + 2, headline = "Gmail statements", supporting = "Also checked when you open the app, at most every 3 hours")
            ExpressiveSegmentedItem(index = sms + 1, count = sms + 2, headline = "Splitup", supporting = "Checked when you open the app, at most every 10 minutes")
        }
        Text(
            "Android may run these a little late to save battery, or when there is no internet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    editing?.let { task ->
        TimeDialog(task.title, prefs.minutesFor(task), onSave = { editing = null; onTime(task, it) }, onDismiss = { editing = null })
    }
}

@Composable
private fun TaskCard(
    task: ScheduledTask,
    prefs: UserPreferences,
    status: TaskStatus?,
    onEnabled: (Boolean) -> Unit,
    onEditTime: () -> Unit,
    onRunNow: () -> Unit
) {
    val enabled = task.name !in prefs.tasksOff
    val ready = task.ready(prefs)
    val state = status?.state
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveShapes.CardLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ExpressiveShapeSeat(
                    seed = task.name,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Icon(
                        when (task) {
                            ScheduledTask.GMAIL -> Icons.Filled.Email
                            ScheduledTask.REMINDERS -> Icons.Filled.Notifications
                            ScheduledTask.BACKUP, ScheduledTask.LOCAL_BACKUP -> Icons.Filled.Backup
                        },
                        contentDescription = null
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(task.title, style = MaterialTheme.typography.titleMedium)
                    Text(task.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ExpressiveSwitch(
                    checked = enabled && ready,
                    onCheckedChange = onEnabled,
                    enabled = ready,
                    modifier = Modifier.semantics { contentDescription = "Run ${task.title} daily" }.testTag("task_switch_${task.name}")
                )
            }
            if (!ready) {
                Text(
                    when (task) {
                        ScheduledTask.GMAIL -> "Connect Gmail in Gmail Statements first."
                        ScheduledTask.LOCAL_BACKUP -> "Choose weekly or monthly in Backup & data, Scheduled backups."
                        else -> "Turn on Drive backup in Security & Backups first."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        state == TaskState.RUNNING -> DayBadge("Running now", BadgeTone.Soon)
                        state == TaskState.WAITING -> DayBadge(if (task == ScheduledTask.BACKUP) "Queued, waiting for Wi-Fi" else "Queued", BadgeTone.Soon)
                        !enabled -> DayBadge("Off", BadgeTone.Neutral)
                        else -> DayBadge("Next: ${status?.nextRunMillis?.let { whenLabel(it) } ?: "scheduling…"}", BadgeTone.Done)
                    }
                }
                Text(
                    prefs.taskRuns[task.name]?.let { "Last run ${it.substringAfter('|')} · ${whenLabel(it.substringBefore('|').toLongOrNull() ?: 0L)}" } ?: "Not run yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onEditTime, enabled = enabled, shapes = appButtonShapes(), modifier = Modifier.testTag("task_time_${task.name}")) {
                        Text("Daily at ${clock(prefs.minutesFor(task))}")
                    }
                    FilledTonalButton(
                        onClick = onRunNow,
                        enabled = state != TaskState.RUNNING && state != TaskState.WAITING,
                        shapes = appButtonShapes(),
                        modifier = Modifier.testTag("task_run_${task.name}")
                    ) { Text("Run now") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, minutes: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(minutes / 60, minutes % 60, android.text.format.DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.Dialog,
        title = { Text("$title: run daily at") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimePicker(state) } },
        confirmButton = { TextButton(onClick = { onSave(state.hour * 60 + state.minute) }, shapes = appButtonShapes()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss, shapes = appButtonShapes()) { Text("Cancel") } }
    )
}

@Composable
private fun clock(minutes: Int): String {
    val time = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, minutes / 60); set(Calendar.MINUTE, minutes % 60) }.time
    return android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(time)
}

/** "today, 12:00 PM", "tomorrow, 9:00 AM" or a date. */
@Composable
private fun whenLabel(millis: Long): String {
    val time = android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(Date(millis))
    val day = DateUtils.formatShortDate(millis)
    val now = System.currentTimeMillis()
    return when (day) {
        DateUtils.formatShortDate(now) -> "today, $time"
        DateUtils.formatShortDate(now + 86_400_000L) -> "tomorrow, $time"
        DateUtils.formatShortDate(now - 86_400_000L) -> "yesterday, $time"
        else -> "$day, $time"
    }
}
