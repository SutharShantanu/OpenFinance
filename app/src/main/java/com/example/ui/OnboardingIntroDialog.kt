@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.appButtonShapes

private data class OnboardingStep(
    val eyebrow: String,
    val title: String,
    val body: String,
    val icon: ImageVector
)

private val onboardingSteps = listOf(
    OnboardingStep(
        eyebrow = "STEP 1 OF 4 · PRIVACY",
        title = "Your money stays on your device",
        body = "OpenFinance stores your financial ledger inside an encrypted SQLCipher database locked with Android Keystore. No cloud account or server is required.",
        icon = Icons.Filled.Lock
    ),
    OnboardingStep(
        eyebrow = "STEP 2 OF 4 · INPUT",
        title = "Optional SMS import or manual entry",
        body = "You can grant SMS permission later from Settings → Permissions with explicit consent, or keep everything manual and use CSV/PDF imports at any time.",
        icon = Icons.Filled.Sms
    ),
    OnboardingStep(
        eyebrow = "STEP 3 OF 4 · SAFETY",
        title = "4-digit App Lock & encrypted .ofbak backups",
        body = "Protect the app with a 4-digit PIN (plus optional biometrics) and create device-independent .ofbak backups protected with PBKDF2-HMAC-SHA256 + AES-256-GCM.",
        icon = Icons.Filled.AccountBalanceWallet
    ),
    OnboardingStep(
        eyebrow = "STEP 4 OF 4 · READY",
        title = "Start with honest zero balances",
        body = "OpenFinance never fabricates history or scores. Add your first bank account, card, salary record, or transaction whenever you're ready.",
        icon = Icons.Filled.CheckCircle
    )
)

/**
 * Concise, Stitch-aligned 4-step first-run onboarding guide.
 * Shown automatically only on fresh empty installs; re-openable anytime from Settings.
 */
@Composable
fun OnboardingIntroDialog(
    onOpenAccountsOrSettings: () -> Unit,
    onComplete: () -> Unit
) {
    var index by remember { mutableIntStateOf(0) }
    val step = onboardingSteps[index]
    val isLast = index == onboardingSteps.lastIndex

    AlertDialog(
        onDismissRequest = onComplete,
        icon = {
            Icon(
                imageVector = step.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(step.eyebrow, style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                Text(step.title, style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(step.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LinearProgressIndicator(
                    progress = { (index + 1).toFloat() / onboardingSteps.size.toFloat() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isLast) onComplete() else index += 1
                },
                shapes = appButtonShapes(),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (isLast) "Open dashboard" else "Next")
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isLast) {
                    TextButton(onClick = { onComplete(); onOpenAccountsOrSettings() }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Set up accounts")
                    }
                } else {
                    TextButton(onClick = onComplete, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Skip")
                    }
                }
            }
        }
    )
}
