package com.example.platform.email

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.OpenFinanceApp
import com.example.platform.schedule.ScheduledTask
import com.example.platform.schedule.finishTask
import com.example.syncEmailStatementsNow
import kotlinx.coroutines.flow.first

/** Daily: pull new card statements from Gmail when the user has connected it. */
class GmailStatementWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as OpenFinanceApp).container
        if (!container.preferencesRepository.preferences.first().gmailConnected) return Result.success()
        val status = container.syncEmailStatementsNow(applicationContext)
        if (status.startsWith("Gmail access")) {
            com.example.platform.notifications.AlertNotificationHelper.showReminderNotification(
                applicationContext, "gmail_access".hashCode(), "New card bills can't be read", "Gmail access ended. Open Settings, Gmail Statements and connect again."
            )
        }
        finishTask(ScheduledTask.GMAIL, container.preferencesRepository, status.substringBeforeLast(" · "))
        return Result.success()
    }
}
