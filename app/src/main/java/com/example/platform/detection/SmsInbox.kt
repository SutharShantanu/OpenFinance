package com.example.platform.detection

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.example.AppContainer
import com.example.BuildConfig
import com.example.OpenFinanceApp
import com.example.data.repository.SmsSyncResult
import com.example.domain.engine.SmsInsightEngine
import com.example.domain.engine.SmsMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object SmsInbox {

    /** Always false in the Google Play build, which has no SMS access. */
    fun hasPermission(context: Context): Boolean =
        BuildConfig.DIRECT && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    /** Bank/lender SMS from the last [days] days. Empty without READ_SMS. */
    fun readBankMessages(context: Context, days: Int = 400): List<SmsMessage> {
        if (!hasPermission(context)) return emptyList()
        val since = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        val out = mutableListOf<SmsMessage>()
        runCatching {
            context.contentResolver.query(
                Uri.parse("content://sms/inbox"),
                arrayOf("address", "body", "date"),
                "date >= ?",
                arrayOf(since.toString()),
                "date DESC"
            )?.use { c ->
                val a = c.getColumnIndexOrThrow("address")
                val b = c.getColumnIndexOrThrow("body")
                val d = c.getColumnIndexOrThrow("date")
                while (c.moveToNext()) {
                    val sender = c.getString(a).orEmpty()
                    if (SmsInsightEngine.bankForSender(sender) == null) continue
                    out += SmsMessage(sender, c.getString(b).orEmpty(), c.getLong(d))
                }
            }
        }
        return out
    }
}

/** Re-syncs as soon as a bank SMS lands, so balances and bills stay current without opening the app. */
class BankSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val sender = parts.firstOrNull()?.originatingAddress.orEmpty()
        if (SmsInsightEngine.bankForSender(sender) == null) return
        val app = context.applicationContext as? OpenFinanceApp ?: return
        if (app.container.isDecoy) return

        val body = parts.joinToString("") { it.messageBody.orEmpty() }
        val pending = goAsync()
        var launched = false
        try {
            app.appScope.launch {
                try {
                    processIncomingSms(app.container, context, sender, body)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.e("OpenFinance", "Incoming SMS sync failed", e)
                } finally {
                    pending.finish()
                }
            }
            launched = true
        } finally {
            if (!launched) pending.finish()
        }
    }

    internal companion object {
        suspend fun processIncomingSms(
            container: AppContainer,
            context: Context,
            sender: String,
            body: String,
            nowMillis: Long = System.currentTimeMillis()
        ): SmsSyncResult? {
            if (container.isDecoy || SmsInsightEngine.bankForSender(sender) == null) return null
            // The new SMS may not be in the provider yet; include it explicitly.
            val live = SmsMessage(sender, body, nowMillis)
            val started = System.currentTimeMillis()
            val result = container.syncSmsMessages(listOf(live)) ?: return null
            // Rules and AI ran inside the sync; whatever is still uncategorised needs the user.
            container.financeRepository.uncategorizedSince(started).take(3).forEach { tx ->
                val amount = com.example.core.util.MoneyFormatter.formatPaise(tx.amountPaise)
                val verb = if (tx.type == com.example.data.local.entity.TransactionType.INCOME.name) "from" else "at"
                com.example.platform.notifications.AlertNotificationHelper.showReminderNotification(
                    context,
                    notificationId = ("uncat-" + tx.id).hashCode(),
                    title = "Which category is $amount $verb ${tx.merchant}?",
                    body = "OpenFinance couldn't tell what this was. Tap to pick a category; similar payments will follow it.",
                    hideAmounts = container.preferencesRepository.preferences.first().hideNotificationAmounts
                )
            }
            return result
        }
    }
}
