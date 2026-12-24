@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example.ui.screens.planning

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.TransactionEntity
import com.example.domain.engine.CreditCardSummary
import com.example.ui.components.AmountText
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ListStyle
import com.example.ui.theme.appButtonShapes

private val KNOWN_PAY_APPS = listOf(
    "CRED" to "com.dreamplug.androidapp",
    "GPay" to "com.google.android.apps.nbu.paisa.user",
    "PhonePe" to "com.phonepe.app",
    "Paytm" to "net.one97.paytm"
)

/**
 * Smart on-device card bill payment chooser: pick Statement / Min / Full / Custom amount,
 * optionally save the card's official bill-pay UPI ID for 1-tap `upi://pay` launch, or open
 * CRED / GPay / PhonePe / Paytm with the exact amount copied to clipboard — plus link existing SMS debit.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SmartPayCardSheet(
    summary: CreditCardSummary,
    savedUpiId: String,
    onSaveUpiId: (String) -> Unit,
    onLinkExistingPayment: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val card = summary.card
    val defaultAmount = summary.currentOutstandingPaise.takeIf { it > 0L }
        ?: card.statementBalancePaise.takeIf { it > 0L }
        ?: 0L
    var amountText by remember(card.id) { mutableStateOf(if (defaultAmount > 0L) MoneyFormatter.paiseToEditableString(defaultAmount) else "") }
    var upiText by remember(card.id, savedUpiId) { mutableStateOf(savedUpiId) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val installedApps = remember(context) {
        val pm = context.packageManager
        KNOWN_PAY_APPS.filter { (_, pkg) -> runCatching { pm.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false) }
    }

    fun copyAmount(paise: Long): String {
        val editable = MoneyFormatter.paiseToEditableString(paise)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Card bill amount", editable))
        return editable
    }

    fun currentPaiseOrError(): Long? {
        val p = MoneyFormatter.parsePositiveRupeesToPaise(amountText.replace(",", ""))
        if (p == null) errorMsg = "Enter a valid positive payment amount."
        return p
    }

    PlanningModalSheet(title = "Pay ${card.bankName} ••${card.lastFourDigits}", onDismiss = onDismiss) {
        val quickAmounts = buildList {
            if (summary.statementDuePaise > 0L) add("Statement" to summary.statementDuePaise)
            if (card.minimumDuePaise > 0L) add("Min due" to card.minimumDuePaise)
            if (summary.currentOutstandingPaise > 0L && summary.currentOutstandingPaise != summary.statementDuePaise) {
                add("Full due" to summary.currentOutstandingPaise)
            }
        }
        if (quickAmounts.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickAmounts.forEach { (label, paise) ->
                    val editable = MoneyFormatter.paiseToEditableString(paise)
                    FilterChip(
                        selected = amountText.replace(",", "") == editable,
                        onClick = { amountText = editable; errorMsg = null },
                        label = { Text("$label (${MoneyFormatter.formatCompactPaise(paise)})") }
                    )
                }
            }
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it; errorMsg = null },
            label = { Text("Payment amount (INR)") },
            prefix = { Text("₹ ") },
            trailingIcon = {
                IconButton(onClick = {
                    currentPaiseOrError()?.let { p ->
                        copyAmount(p)
                        Toast.makeText(context, "${MoneyFormatter.formatPaise(p)} copied", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy amount")
                }
            },
            isError = errorMsg != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = upiText,
            onValueChange = { upiText = it; errorMsg = null },
            label = { Text("Card bill-pay UPI ID (optional)") },
            placeholder = { Text("From your bank's bill-pay page") },
            supportingText = { Text("Saved on this device only to prefill any UPI app.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        SheetErrorText(errorMsg)

        val trimmedUpi = upiText.trim()
        val hasValidUpi = trimmedUpi.contains('@') && trimmedUpi.length >= 5
        Button(
            onClick = {
                val paise = currentPaiseOrError() ?: return@Button
                if (!hasValidUpi) {
                    errorMsg = "Enter a valid UPI ID (example@bank) or pick an app below."
                    return@Button
                }
                if (trimmedUpi != savedUpiId) onSaveUpiId(trimmedUpi)
                val amtStr = MoneyFormatter.paiseToEditableString(paise)
                val uri = Uri.Builder()
                    .scheme("upi")
                    .authority("pay")
                    .appendQueryParameter("pa", trimmedUpi)
                    .appendQueryParameter("pn", "${card.bankName} Card ${card.lastFourDigits}")
                    .appendQueryParameter("am", amtStr)
                    .appendQueryParameter("cu", "INR")
                    .appendQueryParameter("tn", "Credit Card Bill ${card.lastFourDigits}")
                    .build()
                val intent = Intent(Intent.ACTION_VIEW, uri)
                val started = runCatching {
                    context.startActivity(Intent.createChooser(intent, "Pay ${MoneyFormatter.formatPaise(paise)} via UPI"))
                }.isSuccess
                if (!started) {
                    errorMsg = "No UPI app found on this device."
                }
            },
            enabled = hasValidUpi,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
            Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Pay via UPI")
        }

        if (installedApps.isNotEmpty()) {
            Text(
                "Or copy amount & open app",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                installedApps.forEach { (label, pkg) ->
                    FilledTonalButton(
                        onClick = {
                            val paise = currentPaiseOrError() ?: return@FilledTonalButton
                            copyAmount(paise)
                            Toast.makeText(
                                context,
                                "${MoneyFormatter.formatPaise(paise)} copied — paste in $label",
                                Toast.LENGTH_LONG
                            ).show()
                            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                            if (launch != null) runCatching { context.startActivity(launch) }
                        },
                        shapes = appButtonShapes()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(label)
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        OutlinedButton(
            onClick = onLinkExistingPayment,
            shapes = appButtonShapes(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Already paid? Link payment SMS")
        }
    }
}

/** Payment history + Pause/Resume + Skip cycle controls for one recurring bill. */
@Composable
internal fun RecurringHistorySheet(
    bill: RecurringPaymentEntity,
    payments: List<TransactionEntity>,
    masked: Boolean,
    onTogglePause: () -> Unit,
    onSkipCycle: () -> Unit,
    onDismiss: () -> Unit
) {
    PlanningModalSheet(title = bill.title, onDismiss = onDismiss) {
        Surface(
            shape = ExpressiveShapes.CardCompact,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (bill.isActive) "Active · Next due ${DateUtils.formatDayMonth(bill.nextDueDateMillis)}"
                        else "Paused · history preserved",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        bill.frequency.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AmountText(paise = bill.amountPaise, masked = masked, style = MaterialTheme.typography.titleMediumEmphasized)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onTogglePause,
                shapes = appButtonShapes(),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    if (bill.isActive) Icons.Filled.PauseCircleOutline else Icons.Filled.PlayCircleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (bill.isActive) "Pause" else "Resume")
            }
            if (bill.isActive) {
                OutlinedButton(
                    onClick = onSkipCycle,
                    shapes = appButtonShapes(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Autorenew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Skip cycle")
                }
            }
        }

        Text("Recent matching payments", style = MaterialTheme.typography.titleSmallEmphasized)
        if (payments.isEmpty()) {
            Text(
                "No linked or matching payments yet. Tap Link on the bill row after a debit arrives.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                payments.forEachIndexed { idx, tx ->
                    ExpressiveSegmentedItem(
                        index = idx,
                        count = payments.size,
                        headline = tx.merchant,
                        supporting = DateUtils.formatShortDate(tx.timestampMillis),
                        trailing = {
                            AmountText(
                                paise = tx.amountPaise,
                                masked = masked,
                                style = MaterialTheme.typography.titleSmallEmphasized
                            )
                        }
                    )
                }
            }
        }
    }
}
