@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.preferences.UserPreferences
import com.example.domain.engine.InsuranceEngine
import com.example.domain.engine.InsurancePolicy
import com.example.domain.engine.InsurancePolicyType
import com.example.platform.files.DocumentText
import com.example.ui.components.largeText
import com.example.ui.components.tabLeaves
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun InsuranceVaultSection(
    prefs: UserPreferences,
    onSavePolicy: (InsurancePolicy) -> Unit,
    onDeletePolicy: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val policies = remember(prefs.insurancePoliciesJson) {
        InsuranceEngine.decodePolicies(prefs.insurancePoliciesJson)
    }
    var editorDraft by remember { mutableStateOf<InsurancePolicy?>(null) }
    var importBusy by remember { mutableStateOf(false) }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importBusy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val doc = DocumentText.read(context, uri)
                    InsuranceEngine.parsePolicyFromPdfText(doc.text, doc.name)
                }
            }
            importBusy = false
            result.onSuccess { draft ->
                editorDraft = draft
            }.onFailure { e ->
                Toast.makeText(context, e.message ?: "Could not read policy PDF.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val totalHealthCover = InsuranceEngine.totalHealthCoverPaise(policies)
    val totalPremium = InsuranceEngine.totalAnnualPremiumPaise(policies)
    val dueSoonCount = InsuranceEngine.upcomingRenewals(policies, System.currentTimeMillis(), withinDays = 30).size

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = ExpressiveShapes.CardMedium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "INSURANCE VAULT · ON-DEVICE",
                    style = ExpressiveTextStyles.eyebrow,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                )
                Text(
                    MoneyFormatter.formatCompactPaise(totalHealthCover),
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    "Health cover · ${policies.size} polic${if (policies.size == 1) "y" else "ies"} · " +
                        "${MoneyFormatter.formatCompactPaise(totalPremium)}/yr" +
                        if (dueSoonCount > 0) " · $dueSoonCount renewing soon" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { editorDraft = InsurancePolicy(insurerName = "", policyName = "") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Add policy")
                    }
                    OutlinedButton(
                        onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                        enabled = !importBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (importBusy) "Reading…" else "Import PDF")
                    }
                }
            }
        }

        if (policies.isEmpty()) {
            Card(
                shape = ExpressiveShapes.CardMedium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.HealthAndSafety, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("No policies saved yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "Add health, super top-up, term life, or motor policies to track sum insured, TPA helpline, exclusions, and renewal reminders privately on this phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            policies.forEach { policy ->
                PolicyCard(
                    policy = policy,
                    context = context,
                    onEdit = { editorDraft = policy },
                    onDelete = { onDeletePolicy(policy.id) }
                )
            }
        }
    }

    editorDraft?.let { draft ->
        InsurancePolicyEditorDialog(
            initial = draft,
            onDismiss = { editorDraft = null },
            onSave = { saved ->
                onSavePolicy(saved)
                editorDraft = null
            }
        )
    }
}

@Composable
private fun PolicyCard(
    policy: InsurancePolicy,
    context: Context,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val now = System.currentTimeMillis()
    val daysToRenewal = policy.renewalDateMillis?.let { DateUtils.daysUntil(it, now) }
    Card(
        shape = ExpressiveShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(policy.type.label.uppercase(Locale.ROOT), style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                    Text(policy.policyName.ifBlank { policy.insurerName }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        listOfNotNull(
                            policy.insurerName.takeIf { it.isNotBlank() },
                            policy.maskedPolicyNumber().takeIf { it.isNotBlank() }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit ${policy.policyName.ifBlank { policy.insurerName }}") }
                    IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete ${policy.policyName.ifBlank { policy.insurerName }}") }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = if (largeText()) 1 else 3, modifier = Modifier.fillMaxWidth()
            ) {
                Surface(shape = ExpressiveShapes.CardCompact, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Cover", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f))
                        Text(MoneyFormatter.formatCompactPaise(policy.sumInsuredPaise), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
                Surface(shape = ExpressiveShapes.CardCompact, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Premium", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(MoneyFormatter.formatCompactPaise(policy.annualPremiumPaise) + "/yr", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
                Surface(
                    shape = ExpressiveShapes.CardCompact,
                    color = if (daysToRenewal != null && daysToRenewal in 0..30) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Renewal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            policy.renewalDateMillis?.let { DateUtils.formatDayMonth(it) } ?: "—",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (policy.coveredMembers.isNotBlank()) {
                Text("Covered: ${policy.coveredMembers}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (policy.exclusions.isNotBlank()) {
                Text("Exclusions / waiting: ${policy.exclusions}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (policy.tpaHelpline.isNotBlank()) {
                FilledTonalButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${policy.tpaHelpline}")))
                        }.onFailure {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Helpline", policy.tpaHelpline))
                            Toast.makeText(context, "Helpline copied: ${policy.tpaHelpline}", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("TPA / Helpline: ${policy.tpaHelpline}")
                }
            }
        }
    }
}

@Composable
private fun InsurancePolicyEditorDialog(
    initial: InsurancePolicy,
    onDismiss: () -> Unit,
    onSave: (InsurancePolicy) -> Unit
) {
    var type by remember(initial.id) { mutableStateOf(initial.type) }
    var insurer by remember(initial.id) { mutableStateOf(initial.insurerName) }
    var name by remember(initial.id) { mutableStateOf(initial.policyName) }
    var number by remember(initial.id) { mutableStateOf(initial.policyNumber) }
    var coverText by remember(initial.id) { mutableStateOf(if (initial.sumInsuredPaise > 0L) MoneyFormatter.paiseToEditableString(initial.sumInsuredPaise) else "") }
    var premiumText by remember(initial.id) { mutableStateOf(if (initial.annualPremiumPaise > 0L) MoneyFormatter.paiseToEditableString(initial.annualPremiumPaise) else "") }
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH) }
    var renewalText by remember(initial.id) { mutableStateOf(initial.renewalDateMillis?.let { dateFmt.format(Date(it)) }.orEmpty()) }
    var helpline by remember(initial.id) { mutableStateOf(initial.tpaHelpline) }
    var members by remember(initial.id) { mutableStateOf(initial.coveredMembers) }
    var exclusions by remember(initial.id) { mutableStateOf(initial.exclusions) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.insurerName.isBlank()) "Add insurance policy" else "Review policy details") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    InsurancePolicyType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                OutlinedTextField(value = insurer, onValueChange = { insurer = it; error = null }, label = { Text("Insurer") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Policy name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = number, onValueChange = { number = it }, label = { Text("Policy number (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = coverText, onValueChange = { coverText = it }, label = { Text("Sum insured (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = premiumText, onValueChange = { premiumText = it }, label = { Text("Premium/yr (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = renewalText, onValueChange = { renewalText = it }, label = { Text("Renewal date (DD/MM/YYYY)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = helpline, onValueChange = { helpline = it }, label = { Text("TPA / cashless helpline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = members, onValueChange = { members = it }, label = { Text("Covered members") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = exclusions, onValueChange = { exclusions = it }, label = { Text("Key exclusions / waiting period") }, maxLines = 3, modifier = Modifier.fillMaxWidth().tabLeaves())
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (insurer.isBlank()) {
                    error = "Enter an insurer name."
                    return@Button
                }
                val renewalMillis = renewalText.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                    runCatching { SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).apply { isLenient = false }.parse(raw)?.time }.getOrNull()
                }
                if (renewalText.isNotBlank() && renewalMillis == null) {
                    error = "Use DD/MM/YYYY for renewal date."
                    return@Button
                }
                onSave(
                    initial.copy(
                        type = type,
                        insurerName = insurer.trim(),
                        policyName = name.trim().ifBlank { "${insurer.trim()} ${type.label}" },
                        policyNumber = number.trim(),
                        sumInsuredPaise = coverText.replace(",", "").takeIf { it.isNotBlank() }?.let(MoneyFormatter::parsePositiveRupeesToPaise) ?: 0L,
                        annualPremiumPaise = premiumText.replace(",", "").takeIf { it.isNotBlank() }?.let(MoneyFormatter::parsePositiveRupeesToPaise) ?: 0L,
                        renewalDateMillis = renewalMillis,
                        tpaHelpline = helpline.trim(),
                        coveredMembers = members.trim(),
                        exclusions = exclusions.trim()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
