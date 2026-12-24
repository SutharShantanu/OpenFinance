@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example.ui.screens.planning

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.CreditHealthSnapshot
import com.example.domain.engine.CreditScoreEngine
import com.example.domain.engine.CreditScoreEntry
import com.example.platform.files.DocumentText
import com.example.ui.components.BadgeTone
import com.example.ui.components.DayBadge
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.ListStyle
import com.example.ui.theme.MoneyFontFamily
import com.example.ui.theme.appButtonShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CreditScoreSummaryCard(
    latest: CreditScoreEntry?,
    snapshot: CreditHealthSnapshot,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = ExpressiveShapes.CardLarge,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = ExpressiveShapes.Badge,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.12f),
                modifier = Modifier.size(46.dp)
            ) {
                Icon(
                    Icons.Filled.Speed,
                    contentDescription = null,
                    modifier = Modifier.padding(10.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "CREDIT SCORE · ON-DEVICE",
                    style = ExpressiveTextStyles.eyebrow,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                )
                Text(
                    text = if (latest != null) "${latest.score} · ${CreditScoreEngine.bandFor(latest.score)}"
                    else "Track score & simulator",
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    fontFamily = if (latest != null) MoneyFontFamily else null
                )
                Text(
                    text = if (latest != null) "${latest.bureau} · ${DateUtils.formatShortDate(latest.recordedAtMillis)} · Util ${snapshot.utilizationPercent}%"
                    else "Log manually or import PDF · Util ${snapshot.utilizationPercent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                )
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null)
        }
    }
}

@Composable
internal fun CreditScoreDetailSheet(
    entries: List<CreditScoreEntry>,
    snapshot: CreditHealthSnapshot,
    onAddEntry: (CreditScoreEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showLogDialog by remember { mutableStateOf(false) }
    var scoreInput by remember { mutableStateOf("") }
    var selectedBureau by remember { mutableStateOf(CreditScoreEngine.BUREAUS.first()) }
    var paydownFraction by remember { mutableFloatStateOf(0f) }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    runCatching {
                        val doc = DocumentText.read(context, uri)
                        CreditScoreEngine.parseScoreFromPdfText(doc.text)
                    }.getOrNull()
                }
                if (parsed != null) {
                    onAddEntry(parsed)
                    Toast.makeText(context, "Imported ${parsed.bureau}: ${parsed.score}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Couldn't find a 300–900 score in that PDF.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val latest = entries.firstOrNull()
    val maxPaydownPaise = snapshot.totalUsedPaise.coerceAtLeast(0L)
    val paydownPaise = (maxPaydownPaise * paydownFraction).toLong()
    val simulatedUtil = CreditScoreEngine.simulateUtilization(snapshot.totalUsedPaise, snapshot.totalLimitPaise, paydownPaise)

    PlanningModalSheet(title = "Credit Score & Health", onDismiss = onDismiss) {
        Surface(
            shape = ExpressiveShapes.CardCompact,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            latest?.let { "${it.score}" } ?: "—",
                            style = MaterialTheme.typography.displaySmallEmphasized,
                            fontFamily = MoneyFontFamily
                        )
                        Text(
                            latest?.let { "${it.bureau} · ${CreditScoreEngine.bandFor(it.score)}" }
                                ?: "No score logged yet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    latest?.let {
                        val tone = when {
                            it.score >= 750 -> BadgeTone.Done
                            it.score >= 680 -> BadgeTone.Soon
                            else -> BadgeTone.Urgent
                        }
                        DayBadge(CreditScoreEngine.bandFor(it.score), tone)
                    }
                }
                if (entries.size >= 2) {
                    val ordered = entries.sortedBy { it.recordedAtMillis }
                    val minS = (ordered.minOf { it.score } - 20).coerceAtLeast(300)
                    val maxS = (ordered.maxOf { it.score } + 20).coerceAtMost(900)
                    val range = (maxS - minS).coerceAtLeast(1)
                    val lineColor = MaterialTheme.colorScheme.primary
                    Canvas(modifier = Modifier.fillMaxWidth().height(54.dp)) {
                        val stepX = if (ordered.size == 1) 0f else size.width / (ordered.size - 1)
                        val pts = ordered.mapIndexed { idx, e ->
                            val yFrac = (e.score - minS).toFloat() / range.toFloat()
                            Offset(idx * stepX, size.height - (yFrac * size.height))
                        }
                        for (i in 0 until pts.lastIndex) {
                            drawLine(lineColor, pts[i], pts[i + 1], strokeWidth = 5f, cap = StrokeCap.Round)
                        }
                        pts.forEach { drawCircle(lineColor, radius = 7f, center = it) }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { showLogDialog = true },
                shapes = appButtonShapes(),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Log score")
            }
            OutlinedButton(
                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                shapes = appButtonShapes(),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import PDF")
            }
        }

        if (snapshot.totalLimitPaise > 0L && snapshot.totalUsedPaise > 0L) {
            Surface(
                shape = ExpressiveShapes.CardCompact,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Utilization simulator", style = MaterialTheme.typography.titleSmallEmphasized)
                    Text(
                        "Paying down ${MoneyFormatter.formatCompactPaise(paydownPaise)} drops utilization from ${snapshot.utilizationPercent}% → $simulatedUtil%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = paydownFraction,
                        onValueChange = { paydownFraction = it }
                    )
                }
            }
        }

        Text("Live credit factors", style = MaterialTheme.typography.titleSmallEmphasized)
        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
            snapshot.factors.forEachIndexed { i, f ->
                val tone = when (f.status) {
                    "Excellent", "Good" -> BadgeTone.Done
                    "Watch", "Fair" -> BadgeTone.Soon
                    else -> BadgeTone.Urgent
                }
                ExpressiveSegmentedItem(
                    index = i,
                    count = snapshot.factors.size,
                    headline = f.label,
                    supporting = "${f.value} · ${f.weightHint}",
                    trailing = { DayBadge(f.status, tone) }
                )
            }
        }

        if (entries.isNotEmpty()) {
            Text("Saved history (${entries.size})", style = MaterialTheme.typography.titleSmallEmphasized)
            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                entries.take(8).forEachIndexed { i, e ->
                    ExpressiveSegmentedItem(
                        index = i,
                        count = entries.take(8).size,
                        headline = "${e.score} · ${e.bureau}",
                        supporting = "${DateUtils.formatShortDate(e.recordedAtMillis)} · ${if (e.source == "pdf") "PDF report" else "Manual"}",
                        trailing = {
                            IconButton(onClick = { onDeleteEntry(e.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete score")
                            }
                        }
                    )
                }
            }
        }
    }

    if (showLogDialog) {
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            title = { Text("Log credit score") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CreditScoreEngine.BUREAUS.forEach { b ->
                            FilterChip(
                                selected = selectedBureau == b,
                                onClick = { selectedBureau = b },
                                label = { Text(b) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = scoreInput,
                        onValueChange = { scoreInput = it.filter(Char::isDigit).take(3) },
                        label = { Text("Score (300–900)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val s = scoreInput.toIntOrNull()
                    if (s != null && s in 300..900) {
                        onAddEntry(
                            CreditScoreEntry(
                                id = java.util.UUID.randomUUID().toString(),
                                score = s,
                                bureau = selectedBureau,
                                recordedAtMillis = System.currentTimeMillis(),
                                source = "manual"
                            )
                        )
                        scoreInput = ""
                        showLogDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showLogDialog = false }) { Text("Cancel") } }
        )
    }
}
