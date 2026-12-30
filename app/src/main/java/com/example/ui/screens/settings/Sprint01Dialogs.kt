package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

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
