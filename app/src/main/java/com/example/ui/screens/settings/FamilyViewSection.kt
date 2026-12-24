@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.util.MoneyFormatter
import com.example.data.preferences.UserPreferences
import com.example.domain.engine.FamilySnapshot
import com.example.domain.engine.FamilySnapshotEngine
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun FamilyViewSection(
    prefs: UserPreferences,
    onUpdateDisplayName: (String) -> Unit,
    buildMySnapshot: suspend (Boolean, Boolean) -> FamilySnapshot,
    onSaveImported: (FamilySnapshot) -> Unit,
    onRemoveMember: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val members = remember(prefs.familySnapshotsJson) {
        FamilySnapshotEngine.decodeSavedMembers(prefs.familySnapshotsJson)
    }
    var mySnapshot by remember { mutableStateOf<FamilySnapshot?>(null) }
    var displayNameText by remember(prefs.familyDisplayName) { mutableStateOf(prefs.familyDisplayName) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }

    LaunchedEffect(prefs.familyDisplayName, prefs.insurancePoliciesJson) {
        mySnapshot = withContext(Dispatchers.Default) { buildMySnapshot(true, true) }
    }

    val totals = mySnapshot?.let { FamilySnapshotEngine.computeHouseholdTotals(it, members) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = ExpressiveShapes.CardMedium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "FAMILY VIEW · TOTALS ONLY · ENCRYPTED",
                    style = ExpressiveTextStyles.eyebrow,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
                )
                if (totals != null) {
                    Text(
                        MoneyFormatter.formatCompactPaise(totals.netWorthPaise),
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        "Combined net worth across ${totals.memberCount} member${if (totals.memberCount == 1) "" else "s"} · Zero transactions shared",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SnapshotMiniStat("Cash", MoneyFormatter.formatCompactPaise(totals.liquidCashPaise), Modifier.weight(1f))
                        SnapshotMiniStat("Debt", MoneyFormatter.formatCompactPaise(totals.totalDebtPaise), Modifier.weight(1f))
                        SnapshotMiniStat("Month net", MoneyFormatter.formatCompactPaise(totals.monthlyNetPaise), Modifier.weight(1f))
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { showExportDialog = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Share mine")
                    }
                    OutlinedButton(onClick = { showImportDialog = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Import")
                    }
                }
            }
        }

        Card(
            shape = ExpressiveShapes.CardMedium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Your label in snapshots", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = displayNameText,
                        onValueChange = { displayNameText = it },
                        label = { Text("Display name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onUpdateDisplayName(displayNameText) }) { Text("Save") }
                }
            }
        }

        if (members.isEmpty()) {
            Card(
                shape = ExpressiveShapes.CardMedium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        "No family snapshots imported yet. Share your encrypted OFSNAP1 code or paste a partner's code to view combined totals without exposing transactions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            members.forEach { member ->
                Card(
                    shape = ExpressiveShapes.CardMedium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(member.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("Month ${member.monthKey}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onRemoveMember(member.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove ${member.displayName}")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SnapshotMiniStat("Cash", MoneyFormatter.formatCompactPaise(member.liquidCashPaise), Modifier.weight(1f))
                            SnapshotMiniStat("Debt", MoneyFormatter.formatCompactPaise(member.cardDebtPaise + member.loansLeftPaise), Modifier.weight(1f))
                            SnapshotMiniStat("Spent", MoneyFormatter.formatCompactPaise(member.monthlySpentPaise), Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showExportDialog) {
        ExportFamilySnapshotDialog(
            onDismiss = { showExportDialog = false },
            onGenerate = { pass, incInv, incIns ->
                scope.launch {
                    val snap = withContext(Dispatchers.Default) { buildMySnapshot(incInv, incIns) }
                    val code = withContext(Dispatchers.Default) { FamilySnapshotEngine.encryptSnapshot(snap, pass) }
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("OpenFinance family snapshot", code))
                    Toast.makeText(context, "Encrypted snapshot copied!", Toast.LENGTH_SHORT).show()
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, code)
                    }
                    runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share encrypted family snapshot")) }
                    showExportDialog = false
                }
            }
        )
    }

    if (showImportDialog) {
        ImportFamilySnapshotDialog(
            onDismiss = { showImportDialog = false },
            onImport = { code, pass ->
                runCatching { FamilySnapshotEngine.decryptSnapshot(code, pass) }
                    .onSuccess {
                        onSaveImported(it)
                        showImportDialog = false
                    }
                    .getOrElse { e -> return@ImportFamilySnapshotDialog e.message ?: "Could not decrypt snapshot." }
                null
            }
        )
    }
}

@Composable
private fun SnapshotMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(shape = ExpressiveShapes.CardCompact, color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f), modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ExportFamilySnapshotDialog(
    onDismiss: () -> Unit,
    onGenerate: (passphrase: String, includeInvestments: Boolean, includeInsurance: Boolean) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var includeInv by remember { mutableStateOf(true) }
    var includeIns by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share totals-only snapshot") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Only summary totals are encrypted with AES-256-GCM. No transactions, merchants, or account numbers are included.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it; error = null },
                    label = { Text("Shared passphrase (min 6 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includeInv, onCheckedChange = { includeInv = it })
                    Text("Include investments total", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includeIns, onCheckedChange = { includeIns = it })
                    Text("Include insurance cover total", style = MaterialTheme.typography.bodyMedium)
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (passphrase.length < 6) {
                    error = "Passphrase must be at least 6 characters."
                } else {
                    onGenerate(passphrase, includeInv, includeIns)
                }
            }) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Encrypt & share")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ImportFamilySnapshotDialog(
    onDismiss: () -> Unit,
    onImport: (code: String, passphrase: String) -> String?
) {
    var code by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import family snapshot") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it; error = null },
                    label = { Text("Paste OFSNAP1:... code") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it; error = null },
                    label = { Text("Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val err = onImport(code, passphrase)
                if (err != null) error = err
            }) { Text("Decrypt & add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
