package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.data.repository.BackupRestorePreview

/**
 * Displays verified `.ofbak` archive metadata, entity counts, conflict counts, and
 * Merge vs Replace conflict resolution before touching the local database.
 */
@Composable
fun OfbakRestorePreviewDialog(
    preview: BackupRestorePreview,
    onConfirmRestore: (replaceExisting: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var replaceExisting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
        title = { Text("Restore .ofbak preview") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Archive verified with AES-256-GCM and ${preview.header.kdf} " +
                        "(${preview.header.iterations} iterations).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Created: ${DateUtils.formatShortDate(preview.exportedAtMillis)} · " +
                        "Payload schema v${preview.header.payloadSchemaVersion} · DB v${preview.header.dbSchemaVersion}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                PreviewCountRow("Accounts", "${preview.accountCount} (${preview.conflictingAccountCount} matching local)")
                PreviewCountRow("Transactions", "${preview.transactionCount} (${preview.conflictingTransactionCount} matching local)")
                PreviewCountRow("Credit cards", "${preview.creditCardCount}")
                PreviewCountRow("Loans", "${preview.loanCount}")
                PreviewCountRow("Salary records", "${preview.salaryRecordCount}")
                PreviewCountRow("Income sources / entries", "${preview.incomeSourceCount} / ${preview.incomeEntryCount}")
                PreviewCountRow("Payslips / EPF months", "${preview.payslipCount} / ${preview.epfContributionCount}")
                if (preview.hasPfAccount) PreviewCountRow("PF account details", "Included")
                PreviewCountRow("Budgets / Goals", "${preview.budgetCount} / ${preview.goalCount}")
                PreviewCountRow("Recurring / Investments", "${preview.recurringCount} / ${preview.investmentCount}")
                HorizontalDivider()
                Text("Conflict resolution", style = MaterialTheme.typography.labelLarge)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    RadioButton(selected = !replaceExisting, onClick = { replaceExisting = false })
                    Column {
                        Text("Merge (recommended)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Keeps whichever record is newer by updated timestamp and revision.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    RadioButton(selected = replaceExisting, onClick = { replaceExisting = true })
                    Column {
                        Text("Replace local data", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Atomically replaces local records. External .ofbak files are never deleted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmRestore(replaceExisting) },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (replaceExisting) "Replace & Restore" else "Merge & Restore")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun PreviewCountRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Explicit SMS consent dialog shown before launching Android's READ_SMS / RECEIVE_SMS prompt.
 * Clearly discloses on-device processing, OTP/promo exclusion, user review, and manual fallback.
 */
@Composable
fun SmsConsentDialog(
    onGrantConsent: () -> Unit,
    onDecline: () -> Unit,
    errorHint: String? = null
) {
    AlertDialog(
        onDismissRequest = onDecline,
        icon = { Icon(Icons.Outlined.Sms, contentDescription = null) },
        title = { Text("Allow on-device bank SMS reading?") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "OpenFinance reads financial SMS strictly on your device to help track accounts, balances, card bills, EMIs, and transactions.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "• Processed: financial sender headers, amounts, dates, merchant names, and masked account references.\n" +
                        "• Excluded: OTPs, verification codes, personal chats, and promotional messages.\n" +
                        "• Review first: ambiguous transactions are never inserted into your ledger without your approval.\n" +
                        "• Private: raw SMS content never leaves your device and is not retained unnecessarily.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "You can decline or revoke SMS access anytime. Manual transaction entry and CSV/statement imports remain fully available.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (errorHint != null) {
                    Text(
                        errorHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onGrantConsent,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("I consent — continue")
            }
        },
        dismissButton = {
            TextButton(onClick = onDecline, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Continue manually")
            }
        }
    )
}
