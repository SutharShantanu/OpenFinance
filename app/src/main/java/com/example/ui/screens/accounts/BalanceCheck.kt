package com.example.ui.screens.accounts

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.BuildConfig
import com.example.data.local.entity.AccountEntity

/** Returns the "check balance with the bank" action and hosts its confirmation. Banks without an enquiry channel just re-read SMS. */
@Composable
internal fun rememberBalanceCheck(onMessage: (String) -> Unit, onSyncSms: () -> Unit): (AccountEntity) -> Unit {
    val context = LocalContext.current
    var balanceCheckFor by remember { mutableStateOf<AccountEntity?>(null) }
    var pendingBalanceSms by remember { mutableStateOf<Pair<String, String>?>(null) }
    val sendSmsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val sms = pendingBalanceSms
        pendingBalanceSms = null
        if (BuildConfig.DIRECT && sms != null) onMessage(
            if (granted) sendBalanceSms(context, sms) else "SMS permission is needed to ask the bank for your balance."
        )
    }
    balanceCheckFor?.let { account ->
        val bank = account.institution.ifBlank { account.name }
        val wa = balanceWhatsApp(bank)
        val sms = if (BuildConfig.DIRECT) balanceSms(bank) else null
        val number = balanceEnquiryNumber(bank)
        val used = remember(account.id) { BalanceCheckLimit.recent(context, account.id) }
        val left = BalanceCheckLimit.MAX - used.size
        if (left <= 0) {
            val next = java.text.SimpleDateFormat("d MMM, h:mm a", androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
                .format(java.util.Date(used.min() + BalanceCheckLimit.WINDOW_MS))
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { balanceCheckFor = null },
                icon = { Icon(Icons.Filled.Info, contentDescription = null) },
                title = { Text("Daily limit reached") },
                text = { Text("You've checked ${account.name} ${BalanceCheckLimit.MAX} times in the last 24 hours. To avoid your bank flagging the account, the next check is available after $next.") },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { balanceCheckFor = null }) { Text("OK") } }
            )
        } else {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { balanceCheckFor = null },
                icon = { Icon(Icons.Filled.Sync, contentDescription = null) },
                title = { Text("Check ${account.name} balance?") },
                text = {
                    Text(
                        when {
                            wa != null -> "Opens WhatsApp with \"${wa.second}\" ready to send to +${wa.first}. Leave the chat after sending so OpenFinance auto-updates your balance from the reply."
                            sms != null -> "Sends \"${sms.second}\" by SMS to ${sms.first}. The bank replies with your balance by SMS."
                            else -> "Opens the dialer for a missed call to $number. The bank replies with your balance by SMS." + if (BuildConfig.DIRECT) "" else " Then enter it here yourself."
                        } + "\n\n$left of ${BalanceCheckLimit.MAX} checks left in the next 24 hours, to keep your account from being flagged."
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        balanceCheckFor = null
                        BalanceCheckLimit.record(context, account.id)
                        when {
                            wa != null -> onMessage(openBalanceWhatsApp(context, wa))
                            BuildConfig.DIRECT && sms != null && androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.SEND_SMS) ==
                                android.content.pm.PackageManager.PERMISSION_GRANTED -> onMessage(sendBalanceSms(context, sms))
                            BuildConfig.DIRECT && sms != null -> { pendingBalanceSms = sms; sendSmsPermission.launch(android.Manifest.permission.SEND_SMS) }
                            number != null -> {
                                context.startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:$number")))
                                onMessage(if (BuildConfig.DIRECT) "Give the missed call; the bank's balance SMS updates this account automatically." else "Give the missed call, then enter the balance from the bank's SMS.")
                            }
                        }
                    }) { Text(if (wa != null) "Open WhatsApp" else "Check balance") }
                },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { balanceCheckFor = null }) { Text("Cancel") } }
            )
        }
    }
    return { account ->
        val bank = account.institution.ifBlank { account.name }
        if (balanceWhatsApp(bank) == null && balanceSms(bank) == null && balanceEnquiryNumber(bank) == null) {
            if (BuildConfig.DIRECT) onSyncSms()
            onMessage(if (!BuildConfig.DIRECT) "This bank has no balance enquiry here. Enter the balance yourself." else "Reading your bank SMS for a newer balance.")
        } else {
            balanceCheckFor = account
        }
    }
}

/**
 * Opens an installed UPI app (chooser when several). The balance check itself, and the UPI PIN,
 * happen in that app: NPCI only lets registered UPI apps run a balance enquiry.
 */
internal fun openUpiApp(context: android.content.Context): Boolean {
    val pm = context.packageManager
    val launches = pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("upi://pay")), 0)
        .map { it.activityInfo.packageName }.distinct()
        .mapNotNull { pm.getLaunchIntentForPackage(it) }
    if (launches.isEmpty()) return false
    context.startActivity(
        if (launches.size == 1) launches[0]
        else Intent.createChooser(launches[0], "Check balance with").putExtra(Intent.EXTRA_INITIAL_INTENTS, launches.drop(1).toTypedArray())
    )
    return true
}

/**
 * At most [MAX] manual balance checks per account in any 24 hours, so repeated enquiry SMS or
 * missed calls don't get the account flagged by the bank. Kept per device in SharedPreferences.
 */
private object BalanceCheckLimit {
    const val MAX = 2
    const val WINDOW_MS = 24 * 60 * 60 * 1000L
    private fun prefs(context: android.content.Context) = context.getSharedPreferences("balance_checks", android.content.Context.MODE_PRIVATE)

    fun recent(context: android.content.Context, accountId: String, now: Long = System.currentTimeMillis()): List<Long> =
        prefs(context).getString(accountId, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.filter { now - it < WINDOW_MS }

    fun record(context: android.content.Context, accountId: String, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putString(accountId, (recent(context, accountId, now) + now).joinToString(",")).apply()
    }
}

/**
 * Official WhatsApp banking balance query (international number without '+' to pre-filled message).
 * Used where SMS balance enquiry is no longer supported (e.g. ICICI Bank "IBAL").
 */
private fun balanceWhatsApp(bank: String): Pair<String, String>? {
    val b = bank.lowercase()
    return when {
        "icici" in b -> "918640086400" to "Balance"
        else -> null
    }
}

/** Opens the bank's official WhatsApp chat with the balance query pre-filled. */
private fun openBalanceWhatsApp(context: android.content.Context, wa: Pair<String, String>): String = runCatching {
    val uri = android.net.Uri.parse("https://wa.me/${wa.first}?text=${android.net.Uri.encode(wa.second)}")
    val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
    "Send the message in WhatsApp, then leave the chat so your balance updates automatically."
}.getOrElse { "Couldn't open WhatsApp: ${it.message ?: "WhatsApp not available"}" }

/**
 * Balance-enquiry SMS (number to text): sent from the bank-registered SIM, the bank replies with
 * the balance, and that reply updates the account like any bank SMS.
 * ponytail: SBI and HDFC only; ICICI uses WhatsApp banking; other banks fall back to the missed call.
 */
private fun balanceSms(bank: String): Pair<String, String>? {
    val b = bank.lowercase()
    return when {
        "state bank" in b || b.startsWith("sbi") -> "09223766666" to "BAL"
        "hdfc" in b -> "7308080808" to "Balance"
        else -> null
    }
}

/** Sends the balance-enquiry SMS. Returns a status line for the user. */
private fun sendBalanceSms(context: android.content.Context, sms: Pair<String, String>): String = runCatching {
    val manager = if (android.os.Build.VERSION.SDK_INT >= 31) context.getSystemService(android.telephony.SmsManager::class.java)
    else @Suppress("DEPRECATION") android.telephony.SmsManager.getDefault()
    manager.sendTextMessage(sms.first, null, sms.second, null, null)
    "Balance request sent. The bank's reply SMS updates this account in a minute or so."
}.getOrElse { "Couldn't send the balance SMS: ${it.message ?: "SMS failed"}" }

/**
 * Bank balance-enquiry missed-call numbers: the bank replies with a balance SMS, which the app reads.
 * ponytail: hard-coded public numbers for major banks; unknown banks fall back to an SMS re-scan.
 */
private fun balanceEnquiryNumber(bank: String): String? {
    val b = bank.lowercase()
    return when {
        "state bank" in b || b.startsWith("sbi") -> "09223766666"
        "hdfc" in b -> "18002703333"
        "icici" in b -> "9594612612"
        "axis" in b -> "18004195959"
        "kotak" in b -> "18002740110"
        "yes bank" in b -> "09223920000"
        "punjab national" in b || "pnb" in b -> "18001802223"
        "baroda" in b -> "8468001111"
        "idfc" in b -> "18002700720"
        "indusind" in b -> "9212299955"
        else -> null
    }
}
