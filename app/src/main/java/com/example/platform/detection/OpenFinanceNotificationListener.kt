package com.example.platform.detection

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.AppContainer
import com.example.OpenFinanceApp
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.TransactionSource
import com.example.data.preferences.DEFAULT_SUPPORTED_APPS
import com.example.data.preferences.PendingWhatsAppBalance
import com.example.domain.engine.WhatsAppBalanceParser
import kotlinx.coroutines.CancellationException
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

        val app = applicationContext as? OpenFinanceApp ?: return
        if (app.container.isDecoy) return

        if (pkg in WHATSAPP_PACKAGES) {
            val candidates = buildList {
                bigText.takeIf { it.isNotBlank() }?.let(::add)
                text.takeIf { it.isNotBlank() }?.let(::add)
                extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                    ?.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) }
                    ?.let(::addAll)
            }.distinct()
            if (title.isBlank() || candidates.isEmpty()) return
            scope.launch {
                try {
                    for (candidate in candidates) {
                        if (ingestWhatsAppNotification(app.container, pkg, title, candidate, sbn.postTime, applicationContext)) {
                            break
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.e("OpenFinance", "WhatsApp balance ingestion failed", e)
                }
            }
            return
        }

        val combined = listOf(title, bigText.ifBlank { text }).filter { it.isNotBlank() }.joinToString(" — ")
        if (combined.length < 8) return
        // Strict package-level filtering: ignore all non-supported payment apps before launching IO work.
        if (DEFAULT_SUPPORTED_APPS.none { it.packageName == pkg }) return

        scope.launch {
            try {
                ingestNotification(app.container, pkg, combined, sbn.postTime)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("OpenFinance", "Notification ingestion failed", e)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    companion object {
        val WHATSAPP_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

        internal suspend fun ingestNotification(
            container: AppContainer,
            pkg: String,
            combined: String,
            postTimeMillis: Long
        ): Boolean {
            if (container.isDecoy) return false
            if (DEFAULT_SUPPORTED_APPS.none { it.packageName == pkg }) return false
            val label = DEFAULT_SUPPORTED_APPS.firstOrNull { it.packageName == pkg }?.appName ?: pkg
            container.financeRepository.ingestRawTextDetection(
                rawSource = TransactionSource.NOTIFICATION,
                sourceLabel = label,
                rawText = combined,
                timestampMillis = postTimeMillis
            )
            return true
        }

        /**
         * Captures a bank balance from a WhatsApp notification and queues it for user confirmation.
         * It never edits an account on its own: WhatsApp chat titles are user-controlled, so the
         * confirmation dialog is the trust boundary.
         */
        internal suspend fun ingestWhatsAppNotification(
            container: AppContainer,
            pkg: String,
            title: String,
            messageText: String,
            postTimeMillis: Long,
            context: Context? = null
        ): Boolean {
            if (container.isDecoy) return false
            if (pkg !in WHATSAPP_PACKAGES) return false
            if (!container.preferencesRepository.preferences.first().whatsappBalanceImportEnabled) return false
            val parsed = WhatsAppBalanceParser.parse(title, messageText) ?: return false
            val account = container.financeRepository.matchAccountForWhatsAppBalance(
                bankName = parsed.bankName,
                digits = parsed.accountDigits
            ) ?: return false
            container.preferencesRepository.addPendingWhatsAppBalance(
                PendingWhatsAppBalance(
                    accountId = account.id,
                    accountName = account.name,
                    bankName = parsed.bankName,
                    digits = parsed.accountDigits,
                    balancePaise = parsed.balancePaise,
                    receivedAtMillis = postTimeMillis
                )
            )
            context?.let { ctx ->
                com.example.platform.notifications.AlertNotificationHelper.showReminderNotification(
                    context = ctx,
                    notificationId = ("wa-balance-" + account.id).hashCode(),
                    title = "Confirm ${parsed.bankName} WhatsApp balance",
                    body = "${MoneyFormatter.formatPaise(parsed.balancePaise)} for ${account.name}. Tap to review before updating."
                )
            }
            return true
        }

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
