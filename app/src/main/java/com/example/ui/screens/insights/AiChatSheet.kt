@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.insights

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.platform.files.AttachedDocument
import com.example.platform.files.DocumentText
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ExpressiveLoadingIndicator
import com.example.ui.components.ExpressiveShapeSeat
import com.example.ui.components.MarkdownText
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.appButtonShapes
import com.example.ui.theme.rememberHaptics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val QUICK_PROMPTS = listOf(
    "Where can I trim 15% this month?",
    "Compare my in-hand vs CTC & EPFO growth",
    "How fast can I clear my debts?",
    "Am I saving enough against my EMIs?"
)

@Composable
internal fun AiChatBottomSheet(
    state: InsightsUiState,
    onAskAi: (String, AttachedDocument?) -> Unit,
    onClearChat: () -> Unit,
    onDeleteTurn: (Long) -> Unit,
    onOpenAiSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    val listState = rememberLazyListState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var questionText by remember { mutableStateOf("") }
    var attachment by remember { mutableStateOf<AttachedDocument?>(null) }
    var attachError by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var copiedMessage by remember { mutableStateOf<String?>(null) }

    val aiReady = state.prefs.aiEnabled && state.prefs.hasAiKey

    val pickDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            reading = true
            attachError = null
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching { DocumentText.read(context, uri) }
                }
                res.onSuccess { attachment = it }
                    .onFailure { attachError = it.message ?: "Couldn't read that file" }
                reading = false
            }
        }
    }

    fun copyText(label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        copiedMessage = "Copied to clipboard"
        haptic(ExpressiveHaptic.Tap)
    }

    fun send(text: String, doc: AttachedDocument? = null) {
        val cleaned = text.trim()
        if (cleaned.isEmpty() || state.aiLoading) return
        haptic(ExpressiveHaptic.Tap)
        onAskAi(cleaned, doc)
        questionText = ""
        attachment = null
    }

    LaunchedEffect(state.aiChat.size, state.aiLoading) {
        val total = (state.aiChat.size * 2) + (if (state.aiLoading) 1 else 0)
        if (total > 0) {
            runCatching { listState.animateScrollToItem(total - 1) }
        }
    }

    LaunchedEffect(copiedMessage) {
        if (copiedMessage != null) {
            kotlinx.coroutines.delay(1500)
            copiedMessage = null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        dragHandle = null,
        modifier = Modifier.testTag("ai_chat_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Sheet drag pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(width = 36.dp, height = 4.dp)
                ) {}
            }

            // Chat header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveShapeSeat(
                    seed = "openfinance_bot",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    size = 40.dp
                ) {
                    Icon(Icons.Filled.SmartToy, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "OpenFinance Bot",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            copiedMessage != null -> copiedMessage!!
                            state.aiLoading -> "Analyzing your numbers…"
                            aiReady -> "Private chat · ${state.prefs.aiProvider.label}"
                            else -> "API key needed · saved on device"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (copiedMessage != null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.aiChat.isNotEmpty()) {
                    IconButton(onClick = { confirmClear = true }) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear chat")
                    }
                }
                IconButton(onClick = {
                    onDismiss()
                    onOpenAiSettings()
                }) {
                    Icon(Icons.Filled.Settings, contentDescription = "AI settings")
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close chat")
                }
            }

            if (!aiReady) {
                Surface(
                    shape = ExpressiveShapes.CardCompact,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Connect your own AI key (Gemini, Groq, or OpenRouter) to chat privately with your numbers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                onDismiss()
                                onOpenAiSettings()
                            },
                            shapes = appButtonShapes()
                        ) {
                            Text("Configure")
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Message thread
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.aiChat.isEmpty() && !state.aiLoading) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 28.dp, bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ExpressiveShapeSeat(
                                seed = "bot_welcome",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                size = 64.dp
                            ) {
                                Icon(Icons.Filled.SmartToy, contentDescription = null, modifier = Modifier.size(30.dp))
                            }
                            Text(
                                "Ask anything about your money",
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                "Only sanitized summaries leave your phone. Attach a PDF statement or ask follow-ups — this chat stays saved on-device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(max = 300.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                QUICK_PROMPTS.forEach { prompt ->
                                    SuggestionChip(
                                        onClick = {
                                            if (aiReady) send(prompt) else questionText = prompt
                                        },
                                        label = {
                                            Text(prompt, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = state.aiChat,
                        key = { idx, turn -> "${turn.atMillis}_$idx" }
                    ) { _, turn ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            UserChatMessageBubble(
                                turn = turn,
                                onCopy = { copyText("Question", turn.question) },
                                onDelete = { onDeleteTurn(turn.atMillis) }
                            )
                            BotChatMessageBubble(
                                turn = turn,
                                onCopy = { copyText("AI reply", turn.answer) },
                                onRetry = { if (!state.aiLoading) send(turn.question) }
                            )
                        }
                    }
                }

                if (state.aiLoading) {
                    item(key = "typing") {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.SmartToy,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ExpressiveLoadingIndicator(size = 20.dp, contained = false)
                                    Text(
                                        "Thinking with your numbers…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Composer
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.aiChat.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Explain in 3 bullets", "Any hidden risks?", "What should I do next?").forEach { chip ->
                                SuggestionChip(
                                    onClick = { if (aiReady) send(chip) else questionText = chip },
                                    label = { Text(chip, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                    attachment?.let { doc ->
                        InputChip(
                            selected = true,
                            onClick = { attachment = null },
                            label = {
                                Text(
                                    "${doc.name} · ${doc.text.length / 1000}k chars",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Remove ${doc.name}", modifier = Modifier.size(18.dp)) }
                        )
                    }
                    if (reading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            ExpressiveLoadingIndicator(size = 18.dp, contained = false)
                            Text("Reading document…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    attachError?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                    OutlinedTextField(
                        value = questionText,
                        onValueChange = { questionText = it },
                        placeholder = {
                            Text(
                                when {
                                    attachment != null -> "Ask about this document…"
                                    state.aiChat.isEmpty() -> "Message OpenFinance Bot…"
                                    else -> "Ask a follow-up…"
                                }
                            )
                        },
                        leadingIcon = {
                            IconButton(
                                onClick = { pickDocument.launch(arrayOf("application/pdf", "text/*")) },
                                enabled = !state.aiLoading && !reading
                            ) {
                                Icon(Icons.Filled.AttachFile, contentDescription = "Attach PDF or text document")
                            }
                        },
                        trailingIcon = {
                            FilledIconButton(
                                onClick = { send(questionText, attachment) },
                                enabled = questionText.isNotBlank() && !state.aiLoading,
                                modifier = Modifier.padding(end = 4.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message")
                            }
                        },
                        shape = RoundedCornerShape(26.dp),
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_chat_input")
                    )
                }
            }
        }
    }

    if (confirmClear) {
        ConfirmDestructiveDialog(
            title = "Clear chat history?",
            message = "This removes all ${state.aiChat.size} saved conversation turn(s) from this phone.",
            onConfirm = {
                confirmClear = false
                onClearChat()
            },
            onDismiss = { confirmClear = false }
        )
    }
}

@Composable
private fun UserChatMessageBubble(
    turn: AiChatTurn,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (turn.attachmentName.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text(turn.attachmentName, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Text(turn.question, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(top = 2.dp, end = 2.dp)
        ) {
            if (turn.atMillis > 0L) {
                Text(
                    formatChatTime(turn.atMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onCopy, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy message", modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete turn", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun BotChatMessageBubble(
    turn: AiChatTurn,
    onCopy: () -> Unit,
    onRetry: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .background(
                    if (turn.isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.SmartToy,
                contentDescription = null,
                tint = if (turn.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp),
                color = if (turn.isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (turn.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MarkdownText(turn.answer)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (turn.isError) "Couldn't get an answer"
                            else listOf(turn.modelUsed, "Estimate · verify key numbers").filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (turn.isError) MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (turn.isError) {
                                TextButton(
                                    onClick = onRetry,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Retry", style = MaterialTheme.typography.labelSmall)
                                }
                            } else {
                                IconButton(onClick = onCopy, modifier = Modifier.size(26.dp)) {
                                    Icon(
                                        Icons.Filled.ContentCopy,
                                        contentDescription = "Copy reply",
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatChatTime(millis: Long): String = runCatching {
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
}.getOrDefault("")
