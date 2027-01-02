package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.network.McpTool
import com.example.data.network.SplitupBalance
import com.example.data.network.SplitupMoney
import com.example.data.network.SplitupSnapshot
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.ExpressiveShapeSeat
import com.example.ui.components.HeaderButtonGroup
import com.example.ui.components.MenuAction
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.appButtonShapes

private fun SplitupMoney.text(hide: Boolean): String = when {
    currency == "INR" -> MoneyFormatter.formatPaise(kotlin.math.abs(minor), masked = hide)
    hide -> "•••"
    else -> formatted.removePrefix("-")
}

/** Positive: they owe the user. Negative: the user owes them. Zero: settled. */
private val SplitupBalance.direction: Int get() = net.firstOrNull { it.minor != 0L }?.minor?.compareTo(0L) ?: 0

@Composable
internal fun ConnectedAppsSection(viewModel: SettingsViewModel, connected: Boolean, hideBalances: Boolean, syncedMillis: Long, addOpen: Boolean, onAddClose: () -> Unit) {
    val prefs by viewModel.uiState.collectAsStateWithLifecycle()
    val servers by viewModel.mcpServers.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadMcpServers() }
    val state by viewModel.splitup.collectAsStateWithLifecycle()
    LaunchedEffect(connected) { if (connected && state.data == null) viewModel.refreshSplitup() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LocalMcpServerCard(viewModel = viewModel, prefs = prefs.prefs)
        SplitupCard(state, connected, hideBalances, syncedMillis, viewModel::connectSplitup, viewModel::refreshSplitup, viewModel::disconnectSplitup)
        servers.forEach { s ->
            key(s.server.id) {
                McpServerCard(s, onSync = { viewModel.syncMcp(s.server.id) }, onRemove = { viewModel.removeMcp(s.server.id) }, read = { viewModel.readMcp(s.server, it) })
            }
        }
    }
    if (addOpen) {
        val add by viewModel.mcpAdd.collectAsStateWithLifecycle()
        val close = { viewModel.resetMcpAdd(); onAddClose() }
        LaunchedEffect(add.done) { if (add.done) close() }
        AddMcpDialog(add, onAdd = viewModel::addMcp, onDismiss = close)
    }
}

/** Card frame shared by every connected app: name, status, sync and disconnect, then [content] when open. */
@Composable
private fun ConnectedAppCard(
    name: String,
    icon: ImageVector,
    status: String,
    loading: Boolean,
    error: String?,
    onSync: (() -> Unit)?,
    disconnectMessage: String,
    onDisconnect: () -> Unit,
    content: @Composable () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    var confirmDisconnect by remember { mutableStateOf(false) }
    var syncSpin by remember { mutableIntStateOf(0) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveShapes.CardLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (expanded) "Collapse" else "Expand") { expanded = !expanded }
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveShapeSeat(
                seed = name.lowercase(),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) { Icon(icon, contentDescription = null) }
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (loading) "Syncing…" else status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onSync != null) {
                HeaderButtonGroup(
                    actions = listOf(
                        MenuAction(
                            icon = Icons.Filled.Sync,
                            label = "Sync $name",
                            spinTrigger = syncSpin,
                            onClick = { if (!loading) { syncSpin++; onSync() } }
                        ),
                        MenuAction(icon = Icons.Filled.LinkOff, label = "Disconnect $name", destructive = true, onClick = { confirmDisconnect = true })
                    )
                )
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        AnimatedVisibility(expanded || error != null) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                content()
            }
        }
    }
    if (confirmDisconnect) {
        ConfirmDestructiveDialog(
            title = "Disconnect $name?",
            message = disconnectMessage,
            confirmLabel = "Disconnect",
            onConfirm = { confirmDisconnect = false; onDisconnect() },
            onDismiss = { confirmDisconnect = false }
        )
    }
}

@Composable
internal fun McpServerCard(state: McpUiState, onSync: () -> Unit, onRemove: () -> Unit, read: suspend (McpTool) -> String) {
    var open by remember { mutableStateOf<McpTool?>(null) }
    ConnectedAppCard(
        name = state.server.name,
        icon = Icons.Filled.Hub,
        status = state.server.host,
        loading = state.loading,
        error = state.error,
        onSync = onSync,
        disconnectMessage = "This removes its link and token from this phone. Nothing changes in ${state.server.name}.",
        onDisconnect = onRemove
    ) {
        state.tools?.let { list ->
            if (list.tools.isEmpty()) Text("Connected, but it has nothing this app can show.", style = MaterialTheme.typography.bodyMedium)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                list.tools.forEachIndexed { i, tool ->
                    ExpressiveSegmentedItem(
                        index = i, count = list.tools.size, headline = tool.title,
                        supporting = tool.description.lineSequence().firstOrNull()?.take(120)?.ifBlank { null },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        onClick = { open = tool }
                    )
                }
            }
            Text(
                "Read only. Tap an item to see its data." +
                    if (list.skipped > 0) " ${list.skipped} hidden: they can change data, aren't marked read only, or need input." else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    open?.let { tool ->
        val reply by produceState<Result<String>?>(null, tool) {
            value = try {
                Result.success(read(tool))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        AlertDialog(
            onDismissRequest = { open = null },
            shape = ExpressiveShapes.Dialog,
            title = { Text(tool.title) },
            text = {
                val r = reply
                if (r == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    SelectionContainer {
                        Text(
                            r.getOrElse { it.message ?: "Could not read that." },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (r.isSuccess) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = null }, shapes = appButtonShapes()) { Text("Close") } }
        )
    }
}

@Composable
internal fun AddMcpDialog(state: McpAddState, onAdd: (String, String, String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    // Plain remember: the token must not land in saved instance state.
    var token by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.Dialog,
        title = { Text("Add MCP app") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("mcp_name"))
                OutlinedTextField(
                    url, { url = it }, label = { Text("MCP link") }, placeholder = { Text("https://example.com/mcp") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth().testTag("mcp_url")
                )
                OutlinedTextField(
                    token, { token = it }, label = { Text("Access token (if needed)") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth().testTag("mcp_token")
                )
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                Text(
                    "Only add apps you trust. OpenFinance runs only what the app marks as read only, and stores the token encrypted on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = { onAdd(name, url, token) }, enabled = url.isNotBlank() && !state.loading, shapes = appButtonShapes(), modifier = Modifier.testTag("mcp_add")) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss, shapes = appButtonShapes()) { Text("Cancel") } }
    )
}

@Composable
internal fun SplitupCard(
    state: SplitupUiState,
    connected: Boolean,
    hideBalances: Boolean,
    syncedMillis: Long,
    onConnect: (String) -> Unit,
    onSync: () -> Unit,
    onDisconnect: () -> Unit
) {
    // Plain remember, not rememberSaveable: the token must not land in saved instance state.
    var token by remember { mutableStateOf("") }
    ConnectedAppCard(
        name = "Splitup",
        icon = Icons.Filled.Group,
        status = when {
            !connected -> "Shared expenses"
            syncedMillis > 0L -> DateUtils.formatFriendlyDateTime(syncedMillis)
            else -> "Connected"
        },
        loading = state.loading,
        error = state.error,
        onSync = onSync.takeIf { connected },
        disconnectMessage = "This removes its token and balances from this phone, and from your Home totals. Nothing changes in Splitup.",
        onDisconnect = { token = ""; onDisconnect() }
    ) {
        if (!connected) {
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text("Access token") },
                supportingText = { Text("From Splitup's Connections page. Stored encrypted on this phone.") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().testTag("splitup_token")
            )
            Button(
                onClick = { onConnect(token) },
                enabled = token.isNotBlank() && !state.loading,
                shapes = appButtonShapes(),
                modifier = Modifier.fillMaxWidth().testTag("btn_splitup_connect")
            ) { Text("Connect") }
        } else {
            state.data?.let { SplitupBalances(it, hideBalances) }
        }
        Text(
            "Read only. Rupee balances count in your net worth, and in Savings and debt on Home, so don't also mark the same payments as Money Lent.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SplitupBalances(data: SplitupSnapshot, hide: Boolean) {
    val fin = LocalFinancialColors.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val totals = data.inrTotals()

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TotalTile("Owed to you", data.owedToYou, hide, fin.income, Modifier.weight(1f))
        TotalTile("You owe", data.youOwe, hide, fin.expense, Modifier.weight(1f))
    }
    if (totals.owedPaise > 0L && totals.owePaise > 0L && !hide) {
        Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.weight(totals.owedPaise.toFloat()).height(8.dp).background(fin.income))
            Box(Modifier.weight(totals.owePaise.toFloat()).height(8.dp).background(fin.expense))
        }
    }
    val net = totals.owedPaise - totals.owePaise
    if (net != 0L) {
        Text(
            "Overall, ${if (net > 0L) "you get back" else "you owe"} ${MoneyFormatter.formatPaise(kotlin.math.abs(net), masked = hide)}",
            style = MaterialTheme.typography.titleSmall
        )
    }
    ExpressiveConnectedButtonGroup(
        options = listOf(
            ConnectedGroupOption(0, "People", Icons.Filled.Person, "splitup_tab_people"),
            ConnectedGroupOption(1, "Groups", Icons.Filled.Groups, "splitup_tab_groups")
        ),
        selected = tab,
        onSelect = { tab = it }
    )
    val rows = if (tab == 0) data.people else data.groups
    if (rows.isEmpty()) {
        Text(if (tab == 0) "No shared balances yet" else "No groups yet", style = MaterialTheme.typography.bodyMedium)
    }
    BalanceList(if (tab == 0) "Owe you" else "You get back", rows.filter { it.direction > 0 }, hide, fin.income)
    BalanceList("You owe", rows.filter { it.direction < 0 }, hide, fin.expense)
    BalanceList("Settled up", rows.filter { it.direction == 0 }, hide, MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun TotalTile(label: String, amounts: List<SplitupMoney>, hide: Boolean, color: Color, modifier: Modifier) {
    Surface(modifier, shape = ExpressiveShapes.CardMedium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                amounts.joinToString("\n") { it.text(hide) }.ifEmpty { "Nothing" },
                style = ExpressiveTextStyles.dataMedium.copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
    }
}

@Composable
private fun BalanceList(title: String, rows: List<SplitupBalance>, hide: Boolean, color: Color) {
    if (rows.isEmpty()) return
    val fin = LocalFinancialColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("$title (${rows.size})", style = MaterialTheme.typography.labelLarge, color = color, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        val sorted = rows.sortedByDescending { row -> row.net.maxOfOrNull { kotlin.math.abs(it.minor) } ?: 0L }
        sorted.forEachIndexed { i, row ->
            ExpressiveSegmentedItem(
                index = i, count = sorted.size, headline = row.name,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                trailing = {
                    Column(horizontalAlignment = Alignment.End) {
                        row.net.filter { it.minor != 0L }.forEach {
                            // Sign as well as colour, so the direction reads without colour vision.
                            Text(
                                (if (it.minor > 0L) "+" else "−") + it.text(hide),
                                style = ExpressiveTextStyles.dataMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (it.minor > 0L) fin.income else fin.expense,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            )
        }
    }
}
