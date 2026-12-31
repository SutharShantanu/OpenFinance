package com.example.platform.schedule

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.platform.backup.DriveBackupWorker
import com.example.platform.backup.LocalBackupWorker
import com.example.platform.email.GmailStatementWorker
import com.example.platform.notifications.AlertWorker
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Everything the app does in the background once a day, at a time the user can change. */
enum class ScheduledTask(
    val title: String,
    val description: String,
    val defaultMinutes: Int,
    internal val network: NetworkType,
    private val oldWorkName: String
) {
    GMAIL("Gmail statements", "Reads new card bills from Gmail", 12 * 60, NetworkType.CONNECTED, "openfinance_gmail_statements"),
    REMINDERS("Reminders", "Checks bills, EMIs and budgets, then notifies you", 9 * 60, NetworkType.NOT_REQUIRED, "openfinance_daily_alerts"),
    BACKUP("Google Drive backup", "Saves an encrypted backup over Wi-Fi", 2 * 60, NetworkType.UNMETERED, "openfinance_drive_backup"),
    LOCAL_BACKUP("Backup on this phone", "Saves an encrypted file when one is due", 3 * 60, NetworkType.NOT_REQUIRED, "openfinance_local_backup");

    internal val workName get() = "daily_${name.lowercase()}"
    internal val manualName get() = "${workName}_now"
    internal val oldName get() = oldWorkName
    internal val worker: Class<out CoroutineWorker>
        get() = when (this) {
            GMAIL -> GmailStatementWorker::class.java
            REMINDERS -> AlertWorker::class.java
            BACKUP -> DriveBackupWorker::class.java
            LOCAL_BACKUP -> LocalBackupWorker::class.java
        }

    /** Whether the feature behind this task is set up at all. */
    fun ready(prefs: UserPreferences): Boolean = when (this) {
        GMAIL -> prefs.gmailConnected
        REMINDERS -> true
        BACKUP -> prefs.driveBackupEnabled
        LOCAL_BACKUP -> prefs.localBackupDays > 0
    }
}

enum class TaskState { OFF, SCHEDULED, WAITING, RUNNING }

data class TaskStatus(val task: ScheduledTask, val state: TaskState, val nextRunMillis: Long?)

class TaskScheduler(private val context: Context, private val prefs: UserPreferencesRepository) {
    private val manager get() = WorkManager.getInstance(context)

    /** At app start: adds missing tasks and leaves existing ones alone, so a late run isn't pushed to tomorrow. */
    suspend fun ensureAll() {
        val p = prefs.preferences.first()
        ScheduledTask.entries.forEach {
            manager.cancelUniqueWork(it.oldName) // replaced by tasks with a fixed time
            if (it.name !in p.tasksOff) enqueue(it, p.minutesFor(it), ExistingPeriodicWorkPolicy.KEEP)
        }
    }

    /** After a time zone change: the chosen time means local time. A run that is already due stays due. */
    suspend fun moveToLocalTime() {
        val p = prefs.preferences.first()
        status().first().filter { it.state == TaskState.SCHEDULED && it.task.name !in p.tasksOff }
            .forEach { enqueue(it.task, p.minutesFor(it.task), ExistingPeriodicWorkPolicy.UPDATE) }
    }

    suspend fun setEnabled(task: ScheduledTask, enabled: Boolean) {
        prefs.setTaskEnabled(task, enabled)
        if (enabled) enqueue(task, prefs.preferences.first().minutesFor(task), ExistingPeriodicWorkPolicy.UPDATE)
        else manager.cancelUniqueWork(task.workName)
    }

    suspend fun setTime(task: ScheduledTask, minutes: Int) {
        prefs.setTaskMinutes(task, minutes)
        if (task.name !in prefs.preferences.first().tasksOff) enqueue(task, minutes, ExistingPeriodicWorkPolicy.UPDATE)
    }

    fun runNow(task: ScheduledTask) {
        val request = OneTimeWorkRequest.Builder(task.worker)
            .setConstraints(constraints(task))
            .setInputData(workDataOf(MANUAL to true))
            .build()
        manager.enqueueUniqueWork(task.manualName, ExistingWorkPolicy.KEEP, request)
    }

    fun status(): Flow<List<TaskStatus>> = combine(
        ScheduledTask.entries.map { task ->
            combine(manager.getWorkInfosForUniqueWorkFlow(task.workName), manager.getWorkInfosForUniqueWorkFlow(task.manualName)) { daily, manual ->
                statusOf(task, daily.lastOrNull(), manual.lastOrNull())
            }
        }
    ) { it.toList() }

    internal fun enqueue(task: ScheduledTask, minutes: Int, policy: ExistingPeriodicWorkPolicy) {
        val request = PeriodicWorkRequest.Builder(task.worker, 24, TimeUnit.HOURS)
            .setConstraints(constraints(task))
            .setNextScheduleTimeOverride(nextRunAt(minutes, System.currentTimeMillis()))
            .build()
        manager.enqueueUniquePeriodicWork(task.workName, policy, request)
    }

    private fun constraints(task: ScheduledTask) = Constraints.Builder().setRequiredNetworkType(task.network).build()

    companion object {
        internal const val MANUAL = "manual"

        /** The next time the clock shows [minutes] past midnight. */
        fun nextRunAt(minutes: Int, nowMillis: Long): Long = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, minutes / 60)
            set(Calendar.MINUTE, minutes % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis) add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis

        internal fun statusOf(task: ScheduledTask, daily: WorkInfo?, manual: WorkInfo?, nowMillis: Long = System.currentTimeMillis()): TaskStatus {
            val next = daily?.takeIf { !it.state.isFinished }?.nextScheduleTimeMillis?.takeIf { it in 1 until Long.MAX_VALUE }
            val state = when {
                daily?.state == WorkInfo.State.RUNNING || manual?.state == WorkInfo.State.RUNNING -> TaskState.RUNNING
                manual?.state == WorkInfo.State.ENQUEUED -> TaskState.WAITING
                daily == null || daily.state.isFinished -> TaskState.OFF
                next != null && next <= nowMillis -> TaskState.WAITING
                else -> TaskState.SCHEDULED
            }
            return TaskStatus(task, state, next)
        }
    }
}

/** Keeps "daily at 9:00" at nine o'clock where the phone is. */
class TimeZoneReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: android.content.Intent) {
        if (intent.action != android.content.Intent.ACTION_TIMEZONE_CHANGED) return
        val app = context.applicationContext as? com.example.OpenFinanceApp ?: return
        val done = goAsync()
        app.appScope.launch {
            try {
                runCatching { TaskScheduler(app, app.container.preferencesRepository).moveToLocalTime() }
                    .onFailure { android.util.Log.w("OpenFinance", "Could not move daily tasks to the new time zone", it) }
            } finally {
                done.finish()
            }
        }
    }
}

/** Records how a run went and, for the daily run, sets tomorrow's run back to the chosen time so it can't drift. */
internal suspend fun CoroutineWorker.finishTask(task: ScheduledTask, prefs: UserPreferencesRepository, result: String) {
    prefs.recordTaskRun(task, result)
    if (inputData.getBoolean(TaskScheduler.MANUAL, false)) return
    val p = prefs.preferences.first()
    if (task.name in p.tasksOff) return
    runCatching { TaskScheduler(applicationContext, prefs).enqueue(task, p.minutesFor(task), ExistingPeriodicWorkPolicy.UPDATE) }
        .onFailure { android.util.Log.w("OpenFinance", "Could not reschedule ${task.name}", it) }
}
