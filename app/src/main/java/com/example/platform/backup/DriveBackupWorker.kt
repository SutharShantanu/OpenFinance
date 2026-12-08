package com.example.platform.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.OpenFinanceApp
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/** Daily silent Drive backup once the user has backed up manually (which grants Drive access). */
class DriveBackupWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as OpenFinanceApp).container
        if (c.isDecoy) return Result.success()
        if (!c.preferencesRepository.preferences.first().driveBackupEnabled) return Result.success()
        val passphrase = c.preferencesRepository.getDriveBackupPassphrase() ?: return Result.success()
        val token = DriveBackup.silentToken(applicationContext) ?: return Result.success()
        return runCatching {
            val stamp = DriveBackup.uploadEncrypted(token, c.financeRepository.exportJsonBackupString(), passphrase)
            c.preferencesRepository.setLastDriveBackup(stamp)
        }.fold({ Result.success() }, { Result.retry() })
    }

    companion object {
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<DriveBackupWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .build()
            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork("openfinance_drive_backup", ExistingPeriodicWorkPolicy.KEEP, req)
            }
        }
    }
}
