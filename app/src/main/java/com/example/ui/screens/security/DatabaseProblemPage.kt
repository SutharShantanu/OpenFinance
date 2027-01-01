package com.example.ui.screens.security

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.DatabaseState
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.screens.data.MainButton
import com.example.ui.screens.data.QuietButton
import com.example.ui.screens.guide.FactRow
import com.example.ui.screens.guide.GuidePage
import com.example.ui.screens.guide.Opening
import com.example.ui.screens.salary.Note

/** Shown instead of the app when the records can't be opened. Nothing is deleted from here. */
@Composable
internal fun DatabaseProblemPage(problem: DatabaseState.Broken, error: String?, onTryAgain: () -> Unit, onSetAside: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    androidx.compose.material3.Surface(Modifier.padding(0.dp), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
        GuidePage("database_problem", {
            MainButton("Try again", "database_retry", onClick = onTryAgain)
            QuietButton("Start again and restore a backup", "database_aside") { asking = true }
        }) {
            item { Opening("Nothing was deleted", "Your records can't be opened", problem.reason.text) }
            item { FactRow("1. Try again", "Restart the phone if it doesn't help. Secure storage is sometimes not ready.") }
            item { FactRow("2. Start again and restore a backup", "OpenFinance opens empty, and you restore your .ofbak file from Backup & data. The old file stays on this phone, set aside.") }
            item { FactRow("Don't uninstall or clear storage", "That would delete the records and any backup kept inside the app.") }
            item { Note(error ?: "Technical detail: ${problem.reason.name}, ${problem.technical}", Modifier.padding(top = 12.dp)) }
        }
    }
    if (asking) ConfirmDestructiveDialog(
        "Start with an empty ledger?", "Do this only if you have a backup, or trying again doesn't help. The unreadable file is kept, but OpenFinance can't open it by itself later.",
        confirmLabel = "Start again", onConfirm = { asking = false; onSetAside() }, onDismiss = { asking = false }
    )
}
