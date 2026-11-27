package com.example.platform.detection

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.OpenFinanceApp
import com.example.data.local.entity.TransactionSource
import com.example.data.preferences.DEFAULT_SUPPORTED_APPS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class OpenFinanceNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return // Never inspect our own reminder notifications

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val combined = listOf(title, bigText.ifBlank { text }).filter { it.isNotBlank() }.joinToString(" — ")
        if (combined.length < 8) return

        val app = applicationContext as? OpenFinanceApp ?: return
        scope.launch {
            val prefs = app.container.preferencesRepository.preferences.first()
            // Strict package-level filtering: ignore all non-enabled apps immediately
            if (com.example.data.preferences.DEFAULT_SUPPORTED_APPS.none { it.packageName == pkg }) return@launch // every supported payment app is read

            val label = DEFAULT_SUPPORTED_APPS.firstOrNull { it.packageName == pkg }?.appName ?: pkg
            app.container.financeRepository.ingestRawTextDetection(
                rawSource = TransactionSource.NOTIFICATION,
                sourceLabel = label,
                rawText = combined,
                timestampMillis = sbn.postTime
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    companion object {
        fun isNotificationAccessEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val component = ComponentName(context, OpenFinanceNotificationListener::class.java)
            return flat.split(":").any {
                ComponentName.unflattenFromString(it) == component
            }
        }
    }
}
