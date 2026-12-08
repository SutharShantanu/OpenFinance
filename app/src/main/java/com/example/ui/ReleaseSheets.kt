package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.preferences.UserPreferencesRepository
import com.example.platform.update.GitHubReleases
import com.example.platform.update.Release
import com.example.ui.components.ExpressiveIndeterminateWavyProgressBar
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.MarkdownText
import com.example.ui.theme.ExpressiveTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface ReleaseSheet {
    data class WhatsNew(val releases: List<Release>) : ReleaseSheet
    data class UpdateAvailable(val release: Release) : ReleaseSheet
}

/**
 * Once per launch, checks GitHub releases. After the app was updated it shows what changed since the
 * version the user last opened; otherwise, when a newer release exists (and wasn't dismissed), it offers it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReleaseSheetsHost(prefs: UserPreferencesRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sheet by remember { mutableStateOf<ReleaseSheet?>(null) }
    val current = BuildConfig.VERSION_NAME

    LaunchedEffect(Unit) {
        val lastSeen = prefs.lastSeenVersion()
        val releases = runCatching { withContext(Dispatchers.IO) { GitHubReleases.fetch(10) } }.getOrDefault(emptyList())
        if (lastSeen != current) {
            prefs.setLastSeenVersion(current)
            // First install: nothing to compare against, so no "What's new".
            if (lastSeen.isNotBlank()) {
                val since = releases.filter {
                    GitHubReleases.isNewer(it.tag, lastSeen) && !GitHubReleases.isNewer(it.tag, current) && it.changes.isNotBlank()
                }
                if (since.isNotEmpty()) { sheet = ReleaseSheet.WhatsNew(since); return@LaunchedEffect }
            }
        }
        val newest = releases.firstOrNull()
        if (newest != null && GitHubReleases.isNewer(newest.tag, current) && newest.tag != prefs.dismissedUpdateTag()) {
            sheet = ReleaseSheet.UpdateAvailable(newest)
        }
    }

    val shown = sheet ?: return
    ModalBottomSheet(
        onDismissRequest = {
            (shown as? ReleaseSheet.UpdateAvailable)?.let { scope.launch { prefs.setDismissedUpdateTag(it.release.tag) } }
            sheet = null
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (shown) {
                is ReleaseSheet.WhatsNew -> {
                    Text("UPDATED TO $current", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                    Text("What's new", style = MaterialTheme.typography.headlineSmall)
                    shown.releases.forEach { r ->
                        Text("${r.name} · ${r.publishedAt}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        MarkdownText(r.changes)
                    }
                    Button(onClick = { sheet = null }, modifier = Modifier.fillMaxWidth()) { Text("Got it") }
                }
                is ReleaseSheet.UpdateAvailable -> {
                    val r = shown.release
                    Text("YOU HAVE $current", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                    Text("Update available: ${r.name}", style = MaterialTheme.typography.headlineSmall)
                    if (r.changes.isNotBlank()) MarkdownText(r.changes)
                    UpdateButton(r, Modifier.fillMaxWidth())
                    TextButton(
                        onClick = { scope.launch { prefs.setDismissedUpdateTag(r.tag) }; sheet = null },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Not now") }
                }
            }
        }
    }
}

/**
 * Downloads the release APK inside the app and opens Android's installer (asks once for the
 * "install unknown apps" permission). Falls back to the release page when there is no APK.
 */
@Composable
fun UpdateButton(release: Release, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var file by remember { mutableStateOf<java.io.File?>(null) }
    val apkUrl = release.apkUrl
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
            enabled = progress == null,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                error = null
                val stagedFile = file
                when {
                    apkUrl == null -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl)))
                    !com.example.platform.update.AppUpdater.canInstall(context) -> com.example.platform.update.AppUpdater.openInstallPermission(context)
                    stagedFile != null -> runCatching { com.example.platform.update.AppUpdater.install(context, stagedFile) }
                        .onFailure {
                            file = null
                            error = it.message ?: "Install failed"
                        }
                    else -> scope.launch {
                        progress = 0f
                        try {
                            val f = com.example.platform.update.AppUpdater.download(context, apkUrl, release.checksumUrl) { p -> progress = p }
                            file = f
                            try {
                                com.example.platform.update.AppUpdater.install(context, f)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                file = null
                                error = e.message ?: "Install failed"
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: "Download failed"
                        } finally {
                            progress = null
                        }
                    }
                }
            }
        ) {
            val activeProgress = progress
            Text(
                when {
                    apkUrl == null -> "Open release"
                    activeProgress != null -> if (activeProgress < 0) "Downloading…" else "Downloading ${(activeProgress * 100).toInt()}%"
                    !com.example.platform.update.AppUpdater.canInstall(context) -> "Allow installing updates"
                    file != null -> "Install update"
                    else -> "Download and install"
                }
            )
        }
        UpdateDownloadProgressBar(progress = progress, modifier = Modifier.fillMaxWidth())
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
internal fun UpdateDownloadProgressBar(progress: Float?, modifier: Modifier = Modifier) {
    val activeProgress = progress ?: return
    if (activeProgress >= 0f) {
        ExpressiveWavyProgressBar(
            progress = activeProgress,
            modifier = modifier.testTag("update_download_wavy_progress")
        )
    } else {
        ExpressiveIndeterminateWavyProgressBar(
            modifier = modifier.testTag("update_download_wavy_progress")
        )
    }
}
