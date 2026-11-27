package com.example.platform.email

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.OpenFinanceApp
import com.example.syncEmailStatementsNow
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** Daily: pull new card statements from Gmail when the user has connected it. */
class GmailStatementWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as OpenFinanceApp).container
        if (!container.preferencesRepository.preferences.first().gmailConnected) return Result.success()
        container.syncEmailStatementsNow(applicationContext)
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<GmailStatementWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            runCatching {
                WorkManager.getInstance(context)
                    .enqueueUniquePeriodicWork("openfinance_gmail_statements", ExistingPeriodicWorkPolicy.KEEP, req)
            }
        }
    }
}
