@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.UserPreferences
import com.example.platform.mcp.LocalMcpServerProtocol
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles

@Composable
internal fun LocalMcpServerCard(
    viewModel: SettingsViewModel,
    prefs: UserPreferences
) {
    val context = LocalContext.current
    val status by viewModel.localMcpStatus.collectAsStateWithLifecycle()
    val token by viewModel.localMcpToken.collectAsStateWithLifecycle()
    var showToken by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.loadLocalMcpToken() }

    val displayIp = remember(status.running, status.hostIp) {
        if (status.running) status.hostIp else LocalMcpServerProtocol.findLocalWifiIp()
    }
    val endpointUrl = "http://$displayIp:${prefs.localMcpPort}/mcp"

    fun copy(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    Card(
        shape = ExpressiveShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Router, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            "Share with AI apps (Local MCP)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (status.running) "Listening on port ${status.port} · ${status.requestCount} call(s)"
                            else "Stopped · Read-only Wi-Fi server",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (status.running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    modifier = Modifier.semantics { contentDescription = "Local server" },
                    checked = status.running,
                    onCheckedChange = { on ->
                        if (on) viewModel.startLocalMcp() else viewModel.stopLocalMcp()
                    }
                )
            }

            status.lastError?.let { err ->
                Surface(shape = ExpressiveShapes.CardCompact, color = MaterialTheme.colorScheme.errorContainer) {
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(10.dp))
                }
            }

            Text("READ-ONLY SCOPES", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = prefs.localMcpAllowBalances,
                    onClick = { viewModel.setLocalMcpScopes(!prefs.localMcpAllowBalances, prefs.localMcpAllowTransactions, prefs.localMcpAllowBills) },
                    label = { Text("Balances & cards") }
                )
                FilterChip(
                    selected = prefs.localMcpAllowTransactions,
                    onClick = { viewModel.setLocalMcpScopes(prefs.localMcpAllowBalances, !prefs.localMcpAllowTransactions, prefs.localMcpAllowBills) },
                    label = { Text("Transactions") }
                )
                FilterChip(
                    selected = prefs.localMcpAllowBills,
                    onClick = { viewModel.setLocalMcpScopes(prefs.localMcpAllowBalances, prefs.localMcpAllowTransactions, !prefs.localMcpAllowBills) },
                    label = { Text("Budgets, bills & cover") }
                )
            }

            Surface(shape = ExpressiveShapes.CardCompact, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Endpoint URL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(endpointUrl, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                    IconButton(onClick = { copy("MCP URL", endpointUrl) }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy MCP URL")
                    }
                }
            }

            if (token.isNotEmpty()) {
                Surface(shape = ExpressiveShapes.CardCompact, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bearer token", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                if (showToken) token else "ofm_••••••••••••••••••••",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Toggle token")
                        }
                        IconButton(onClick = { copy("Bearer token", token) }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy token")
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = {
                        val activeToken = token.ifEmpty { "<turn-on-server-to-generate>" }
                        copy("MCP config", LocalMcpServerProtocol.buildClientConfigJson(endpointUrl, activeToken))
                    },
                    enabled = token.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Copy config")
                }
                OutlinedButton(
                    onClick = { viewModel.rotateLocalMcpToken() },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("New token")
                }
            }

            Text(
                "Zero writes · Requires Bearer token · Local Wi-Fi / loopback only · Stops when OpenFinance closes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
