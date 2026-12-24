package com.example.platform.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.OpenFinanceApp
import com.example.platform.schedule.ScheduledTask
import com.example.platform.schedule.finishTask
import kotlinx.coroutines.flow.first

/** Daily silent Drive backup once the user has backed up manually (which grants Drive access). */
class DriveBackupWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as OpenFinanceApp).container
        if (c.isDecoy) return Result.success()
        if (!c.preferencesRepository.preferences.first().driveBackupEnabled) return Result.success()
        val passphrase = c.preferencesRepository.getDriveBackupPassphrase() ?: return done(c, "needs a passphrase")
        val token = DriveBackup.silentToken(applicationContext) ?: return done(c, "needs Google access again")
        return runCatching {
            val stamp = DriveBackup.uploadEncrypted(token, c.financeRepository.exportJsonBackupString(), passphrase)
            c.preferencesRepository.setLastDriveBackup(stamp)
        }.fold(
            { done(c, "backed up") },
            { c.preferencesRepository.recordTaskRun(ScheduledTask.BACKUP, "failed, will retry"); Result.retry() }
        )
    }

    private suspend fun done(c: com.example.AppContainer, result: String): Result {
        finishTask(ScheduledTask.BACKUP, c.preferencesRepository, result)
        return Result.success()
    }
}
