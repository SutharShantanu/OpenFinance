package com.example.platform.detection

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.example.OpenFinanceApp
import com.example.domain.engine.SmsInsightEngine
import com.example.domain.engine.SmsMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object SmsInbox {

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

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
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // The new SMS may not be in the provider yet; include it explicitly.
                val live = SmsMessage(sender, parts.joinToString("") { it.messageBody.orEmpty() }, System.currentTimeMillis())
                app.container.financeRepository.syncFromSms(SmsInbox.readBankMessages(context) + live)
            } finally {
                pending.finish()
            }
        }
    }
}
