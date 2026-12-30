package com.example.platform.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.OpenFinanceApp
import com.example.platform.schedule.ScheduledTask
import com.example.platform.schedule.TaskScheduler
import com.example.platform.schedule.finishTask

/** Looks once a day whether a weekly or monthly backup to this phone is due. */
class LocalBackupWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as OpenFinanceApp).container
        if (c.isDecoy) return Result.success()
        val result = try {
            val made = c.localBackups.runScheduled(
                c.preferencesRepository.getDriveBackupPassphrase(),
                force = inputData.getBoolean(TaskScheduler.MANUAL, false)
            )
            if (made == null) "checked, nothing due" else "backed up ${made.records} records"
        } catch (e: BackupProblem) {
            "failed: ${e.message}"
        }
        finishTask(ScheduledTask.LOCAL_BACKUP, c.preferencesRepository, result)
        return Result.success()
    }
}
