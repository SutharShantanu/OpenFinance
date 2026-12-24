@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.insights

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.platform.files.AttachedDocument
import com.example.platform.files.AttachedPhoto
import com.example.platform.files.DocumentText
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ExpressiveLoadingIndicator
import com.example.ui.components.ExpressiveShapeSeat
import com.example.R
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.FileProvider
import androidx.compose.ui.res.painterResource
import com.example.ui.components.MarkdownText
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.appButtonShapes
import com.example.ui.theme.rememberHaptics
import java.io.File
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
internal fun FloatingAiButton(
    loading: Boolean,
    hasConversation: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FloatingActionButton(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
        modifier = modifier.testTag("insights_ai_fab")
    ) {
        when {
            loading -> ExpressiveLoadingIndicator(size = 24.dp, contained = false)
            hasConversation -> BadgedBox(
                badge = {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_gemini),
                    tint = Color.Unspecified,
                    contentDescription = "Open AI assistant chat"
                )
            }
            else -> Icon(
                painter = painterResource(R.drawable.ic_gemini),
                    tint = Color.Unspecified,
                contentDescription = "Open AI assistant chat"
            )
        }
    }
}

@Composable
internal fun AiChatBottomSheet(
    state: InsightsUiState,
    onAskAi: (String, AttachedDocument?) -> Unit,
    readSplitup: suspend () -> AttachedDocument,
    onClearChat: () -> Unit,
    onDeleteTurn: (Long) -> Unit,
    onOpenAiSettings: () -> Unit,
    onDismiss: () -> Unit,
    onNewChat: () -> Unit = onClearChat,
    onSelectThread: (String) -> Unit = {},
    onDeleteThread: (String) -> Unit = {},
    onApplyAction: (Long, com.example.data.ai.AiProposedAction) -> Unit = { _, _ -> },
    onDismissAction: (Long, com.example.data.ai.AiProposedAction) -> Unit = { _, _ -> }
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
    var showAttachMenu by remember { mutableStateOf(false) }
    var deletingThread by remember { mutableStateOf<AiChatThread?>(null) }
    var showHistoryDrawer by remember { mutableStateOf(false) }
    var historySearchOpen by remember { mutableStateOf(false) }
    var historyQuery by remember { mutableStateOf("") }
    var copiedMessage by remember { mutableStateOf<String?>(null) }

    val aiReady = state.prefs.aiEnabled && state.prefs.hasAiKey

    fun startFreshChat() {
        haptic(ExpressiveHaptic.Tap)
        questionText = ""
        attachment = null
        attachError = null
        onNewChat()
        showHistoryDrawer = false
        copiedMessage = "New chat started"
    }

    BackHandler(enabled = showHistoryDrawer) {
        showHistoryDrawer = false
    }

    fun attach(read: suspend () -> AttachedDocument) {
        reading = true
        attachError = null
        scope.launch {
            try {
                attachment = withContext(Dispatchers.IO) { read() }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                attachError = e.message ?: "Couldn't read that"
            } finally {
                reading = false
            }
        }
    }

    val pickDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) attach { DocumentText.read(context, uri) }
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) attach { AttachedPhoto.read(context, uri) }
    }
    // The camera app writes here. The folder is also wiped at app start, so no photo is left behind.
    val cameraFile = remember { File(context.cacheDir, "receipt_preview/ai_camera.jpg") }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        if (saved) attach {
            try {
                AttachedPhoto.read(context, Uri.fromFile(cameraFile), "Camera photo")
            } finally {
                cameraFile.delete()
            }
        } else cameraFile.delete()
    }

    fun openPicker(launch: () -> Unit) {
        showAttachMenu = false
        haptic(ExpressiveHaptic.Tap)
        try {
            launch()
        } catch (_: ActivityNotFoundException) {
            attachError = "No app on this phone can do that"
        }
    }

    fun copyText(label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        copiedMessage = "Copied to clipboard"
        haptic(ExpressiveHaptic.Tap)
    }

    fun send(text: String, doc: AttachedDocument? = null) {
        val cleaned = text.trim().ifEmpty { if (doc != null) "What does this show?" else "" }
        if (cleaned.isEmpty() || state.aiLoading) return
        haptic(ExpressiveHaptic.Tap)
        onAskAi(cleaned, doc)
        questionText = ""
        attachment = null
    }

    /** Attachments aren't kept after sending, so a question that had one needs it attached again. */
    fun retry(turn: AiChatTurn) {
        if (state.aiLoading) return
        if (turn.attachmentName.isBlank()) {
            send(turn.question)
        } else {
            questionText = turn.question
            attachError = "Attach ${turn.attachmentName} again, then send"
        }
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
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
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            haptic(ExpressiveHaptic.Tap)
                            showHistoryDrawer = true
                        },
                        modifier = Modifier.testTag("ai_chat_history_button")
                    ) {
                        if (state.aiThreads.isNotEmpty()) {
                            BadgedBox(
                                badge = {
                                    Badge(containerColor = MaterialTheme.colorScheme.primary)
                                }
                            ) {
                                Icon(Icons.Filled.Menu, contentDescription = "Previous chats")
                            }
                        } else {
                            Icon(Icons.Filled.Menu, contentDescription = "Previous chats")
                        }
                    }
                    ExpressiveShapeSeat(
                        seed = "openfinance_bot",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        size = 38.dp
                    ) {
                        Icon(painterResource(R.drawable.ic_gemini), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(4.dp))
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
                                state.aiChat.isEmpty() && aiReady -> "New chat · ${state.prefs.aiProvider.label}"
                                aiReady -> "Private chat · ${state.prefs.aiProvider.label}"
                                else -> "API key needed · saved on device"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (copiedMessage != null) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (state.aiChat.isNotEmpty() || questionText.isNotBlank() || attachment != null || attachError != null) {
                        IconButton(
                            enabled = !state.aiLoading,
                            onClick = { startFreshChat() },
                            modifier = Modifier.testTag("ai_new_chat_button")
                        ) {
                            Icon(Icons.Filled.AddComment, contentDescription = "Start new chat")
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
                                Icon(painterResource(R.drawable.ic_gemini), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(30.dp))
                            }
                            Text(
                                "Ask anything about your money",
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                "Only summaries, and anything you attach, go to your AI provider. Add a photo, a PDF or a file with +. This chat stays saved on this phone.",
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
                                loading = state.aiLoading,
                                onCopy = { copyText("Question", turn.question) },
                                onEdit = {
                                    questionText = turn.question
                                    haptic(ExpressiveHaptic.Tap)
                                },
                                onRetry = { retry(turn) },
                                onDelete = { onDeleteTurn(turn.atMillis) }
                            )
                            BotChatMessageBubble(
                                turn = turn,
                                loading = state.aiLoading,
                                proposedActions = state.pendingAiActions[turn.atMillis].orEmpty(),
                                onCopy = { copyText("AI reply", turn.answer) },
                                onRetry = { retry(turn) },
                                onDelete = { onDeleteTurn(turn.atMillis) },
                                onApplyAction = { act ->
                                    haptic(ExpressiveHaptic.Confirm)
                                    onApplyAction(turn.atMillis, act)
                                    copiedMessage = "Action applied"
                                },
                                onDismissAction = { act -> onDismissAction(turn.atMillis, act) }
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
                                    painterResource(R.drawable.ic_gemini),
                                    contentDescription = null,
                                    tint = Color.Unspecified,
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
                                    if (doc.text.length < 1000) doc.name else "${doc.name} · ${doc.text.length / 1000}k chars",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(if (doc.imageJpeg != null) Icons.Filled.Image else Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp)) },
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
                            Text("Reading…", style = MaterialTheme.typography.bodySmall)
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
                                    attachment?.imageJpeg != null -> "Ask about this photo…"
                                    attachment != null -> "Ask about this…"
                                    state.aiChat.isEmpty() -> "Message OpenFinance Bot…"
                                    else -> "Ask a follow-up…"
                                }
                            )
                        },
                        leadingIcon = {
                            Box {
                                IconButton(
                                    onClick = { showAttachMenu = true },
                                    enabled = !state.aiLoading && !reading,
                                    modifier = Modifier.testTag("ai_attach_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Add photo or file")
                                }
                                DropdownMenu(
                                    expanded = showAttachMenu,
                                    onDismissRequest = { showAttachMenu = false },
                                    shape = RoundedCornerShape(28.dp),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.widthIn(min = 220.dp)
                                ) {
                                    AttachMenuItem("Camera", Icons.Filled.PhotoCamera) {
                                        openPicker {
                                            cameraFile.parentFile?.mkdirs()
                                            takePhoto.launch(FileProvider.getUriForFile(context, "${context.packageName}.updates", cameraFile))
                                        }
                                    }
                                    AttachMenuItem("Photos", Icons.Filled.Image) {
                                        openPicker { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                                    }
                                    AttachMenuItem("Files", Icons.Filled.AttachFile) {
                                        openPicker { pickDocument.launch(arrayOf("application/pdf", "text/*", "image/*")) }
                                    }
                                    if (state.prefs.hasSplitupToken) {
                                        AttachMenuItem("Splitup balances", Icons.Filled.Group) {
                                            openPicker { attach(readSplitup) }
                                        }
                                    }
                                }
                            }
                        },
                        trailingIcon = {
                            FilledIconButton(
                                onClick = { send(questionText, attachment) },
                                enabled = (questionText.isNotBlank() || attachment != null) && !state.aiLoading && !reading,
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

            // Scrim behind the previous-chats drawer
            androidx.compose.animation.AnimatedVisibility(
                visible = showHistoryDrawer,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.36f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showHistoryDrawer = false }
                )
            }

            // ChatGPT-style previous-chats drawer sliding in from the left
            androidx.compose.animation.AnimatedVisibility(
                visible = showHistoryDrawer,
                enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                AiChatHistoryDrawer(
                    threads = state.aiThreads,
                    activeThreadId = state.activeAiThreadId,
                    searchOpen = historySearchOpen,
                    query = historyQuery,
                    onToggleSearch = {
                        historySearchOpen = !historySearchOpen
                        if (!historySearchOpen) historyQuery = ""
                    },
                    onQueryChange = { historyQuery = it },
                    onSelectThread = { id ->
                        haptic(ExpressiveHaptic.Tap)
                        onSelectThread(id)
                        showHistoryDrawer = false
                    },
                    onDeleteThread = { thread -> deletingThread = thread },
                    onNewChat = { startFreshChat() },
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.82f)
                        .widthIn(max = 320.dp)
                )
            }
        }
    }

    deletingThread?.let { thread ->
        ConfirmDestructiveDialog(
            title = "Delete chat?",
            message = "This removes \"${thread.title}\" (${thread.turns.size} turn(s)) from this phone.",
            confirmLabel = "Delete",
            onConfirm = {
                deletingThread = null
                onDeleteThread(thread.id)
                copiedMessage = "Chat deleted"
            },
            onDismiss = { deletingThread = null }
        )
    }
}

@Composable
private fun AttachMenuItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
        onClick = onClick,
        leadingIcon = {
            Box(
                modifier = Modifier.size(40.dp).background(colors.surfaceContainerHighest, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(20.dp))
            }
        },
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AiChatHistoryDrawer(
    threads: List<AiChatThread>,
    activeThreadId: String?,
    searchOpen: Boolean,
    query: String,
    onToggleSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectThread: (String) -> Unit,
    onDeleteThread: (AiChatThread) -> Unit,
    onNewChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = rememberHaptics()
    val filtered = remember(threads, query) {
        val q = query.trim().lowercase(Locale.getDefault())
        if (q.isEmpty()) threads
        else threads.filter { t ->
            t.title.lowercase(Locale.getDefault()).contains(q) ||
                t.turns.any { it.question.lowercase(Locale.getDefault()).contains(q) }
        }
    }

    Surface(
        shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        modifier = modifier.testTag("ai_chat_history_drawer")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "OpenFinance Bot",
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onToggleSearch) {
                    Icon(
                        if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                        contentDescription = if (searchOpen) "Close search" else "Search chats"
                    )
                }
            }

            if (searchOpen) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search chats…", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(top = 6.dp)
            )

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (threads.isEmpty()) "Previous chats will appear here." else "No matching chats.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp, horizontal = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(filtered, key = { it.id }) { thread ->
                        val isActive = thread.id == activeThreadId
                        var menuOpen by remember { mutableStateOf(false) }
                        Box {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isActive) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = { onSelectThread(thread.id) },
                                        onLongClick = {
                                            haptic(ExpressiveHaptic.Tap)
                                            menuOpen = true
                                        }
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = thread.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isActive) MaterialTheme.colorScheme.onSecondaryContainer
                                            else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${thread.turns.size} ${if (thread.turns.size == 1) "turn" else "turns"} · ${formatChatDate(thread.updatedAtMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    if (isActive) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                                        )
                                    }
                                }
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Delete chat", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        menuOpen = false
                                        onDeleteThread(thread)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                FilledTonalButton(
                    onClick = onNewChat,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("ai_drawer_new_chat_button")
                ) {
                    Icon(Icons.Filled.AddComment, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("New chat", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UserChatMessageBubble(
    turn: AiChatTurn,
    loading: Boolean,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val haptic = rememberHaptics()
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End
    ) {
        Box {
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptic(ExpressiveHaptic.Tap)
                            menuExpanded = true
                        }
                    )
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
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Copy message") },
                    leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                    onClick = { menuExpanded = false; onCopy() }
                )
                DropdownMenuItem(
                    text = { Text("Edit & resend") },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    onClick = { menuExpanded = false; onEdit() }
                )
                DropdownMenuItem(
                    text = { Text("Retry") },
                    enabled = !loading,
                    leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                    onClick = { menuExpanded = false; onRetry() }
                )
                DropdownMenuItem(
                    text = { Text("Delete turn", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    onClick = { menuExpanded = false; onDelete() }
                )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BotChatMessageBubble(
    turn: AiChatTurn,
    loading: Boolean,
    proposedActions: List<com.example.data.ai.AiProposedAction> = emptyList(),
    onCopy: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onApplyAction: (com.example.data.ai.AiProposedAction) -> Unit = {},
    onDismissAction: (com.example.data.ai.AiProposedAction) -> Unit = {}
) {
    val haptic = rememberHaptics()
    var menuExpanded by remember { mutableStateOf(false) }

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
                painterResource(R.drawable.ic_gemini),
                contentDescription = null,
                tint = if (turn.isError) MaterialTheme.colorScheme.onErrorContainer else Color.Unspecified,
                modifier = Modifier.size(16.dp)
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp),
                color = if (turn.isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (turn.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptic(ExpressiveHaptic.Tap)
                            menuExpanded = true
                        }
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MarkdownText(turn.answer)
                    proposedActions.forEach { action ->
                        Surface(
                            shape = ExpressiveShapes.CardCompact,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    action.label,
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    action.summary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = { onApplyAction(action) },
                                        shapes = appButtonShapes()
                                    ) { Text("Apply") }
                                    TextButton(onClick = { onDismissAction(action) }) { Text("Dismiss") }
                                }
                            }
                        }
                    }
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
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Copy reply") },
                    leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                    onClick = { menuExpanded = false; onCopy() }
                )
                DropdownMenuItem(
                    text = { Text("Retry") },
                    enabled = !loading,
                    leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                    onClick = { menuExpanded = false; onRetry() }
                )
                DropdownMenuItem(
                    text = { Text("Delete turn", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    onClick = { menuExpanded = false; onDelete() }
                )
            }
        }
    }
}

private fun formatChatTime(millis: Long): String = runCatching {
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
}.getOrDefault("")

private fun formatChatDate(millis: Long): String = runCatching {
    if (millis <= 0L) "" else SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(millis))
}.getOrDefault("")
