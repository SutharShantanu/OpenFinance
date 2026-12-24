package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.MoneyFormatter
import com.example.data.network.SplitupBalance
import com.example.data.network.SplitupMoney
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.appButtonShapes

private fun SplitupMoney.text(hide: Boolean): String = when {
    currency == "INR" -> MoneyFormatter.formatPaise(kotlin.math.abs(minor), masked = hide)
    hide -> "•••"
    else -> formatted.removePrefix("-")
}

private fun List<SplitupMoney>.describe(hide: Boolean): String =
    filter { it.minor != 0L }.joinToString(" · ") { (if (it.minor > 0) "owes you " else "you owe ") + it.text(hide) }
        .ifEmpty { "Settled up" }

@Composable
internal fun ConnectedAppsSection(viewModel: SettingsViewModel, connected: Boolean, hideBalances: Boolean) {
    val state by viewModel.splitup.collectAsStateWithLifecycle()
    // Plain remember, not rememberSaveable: the token must not land in saved instance state.
    var token by remember { mutableStateOf("") }
    LaunchedEffect(connected) { if (connected && state.data == null) viewModel.refreshSplitup() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = ExpressiveShapes.CardLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Splitup", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Adds your rupee balances to Lent out and what you owe on Home. Don't also mark the same payments as Money Lent, or they count twice. Read only: OpenFinance never changes anything in Splitup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                        onClick = { viewModel.connectSplitup(token) },
                        enabled = token.isNotBlank() && !state.loading,
                        shapes = appButtonShapes(),
                        modifier = Modifier.fillMaxWidth().testTag("btn_splitup_connect")
                    ) { Text("Connect") }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(viewModel::refreshSplitup, enabled = !state.loading, shapes = appButtonShapes()) { Text("Refresh") }
                        OutlinedButton(viewModel::disconnectSplitup, shapes = appButtonShapes()) { Text("Disconnect") }
                    }
                }
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                state.data?.takeIf { connected }?.let { d ->
                    fun total(m: List<SplitupMoney>) = m.joinToString(" · ") { it.text(hideBalances) }.ifEmpty { "Nothing" }
                    Text("Owed to you: ${total(d.owedToYou)}", style = MaterialTheme.typography.titleSmall)
                    Text("You owe: ${total(d.youOwe)}", style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        state.data?.takeIf { connected }?.let { d ->
            BalanceList("People", d.people, hideBalances)
            BalanceList("Groups", d.groups, hideBalances)
        }
    }
}

@Composable
private fun BalanceList(title: String, rows: List<SplitupBalance>, hide: Boolean) {
    if (rows.isEmpty()) return
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { i, row ->
            val text = row.net.describe(hide)
            ExpressiveSegmentedItem(
                index = i, count = rows.size, headline = row.name,
                supporting = if (title == "Groups") text.replace("owes you", "you get back") else text
            )
        }
    }
}
