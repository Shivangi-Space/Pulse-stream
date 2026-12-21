package com.pulsestream.app.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsestream.app.data.voice.VoiceInputManager
import com.pulsestream.app.data.voice.VoiceState
import com.pulsestream.app.ui.theme.PulseBg
import com.pulsestream.app.ui.theme.PulseBorder
import com.pulsestream.app.ui.theme.PulseError
import com.pulsestream.app.ui.theme.PulseSurface
import com.pulsestream.app.ui.theme.PulseSurfaceVariant
import com.pulsestream.app.ui.theme.PulseTeal
import com.pulsestream.app.ui.theme.PulseTealContainer
import com.pulsestream.app.ui.theme.PulseTextPrimary
import com.pulsestream.app.ui.theme.PulseTextSecondary
import com.pulsestream.app.ui.theme.PulseWarning
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val voiceManager = remember(context) { VoiceInputManager(context) }
    val voiceState by voiceManager.state.collectAsStateWithLifecycle()

    DisposableEffect(voiceManager) {
        onDispose { voiceManager.destroy() }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceManager.startListening { finalText ->
                viewModel.onComposerChanged(finalText)
            }
        }
    }

    var showSettings by remember { mutableStateOf(false) }
    var showTelemetry by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val isAtBottom by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            layout.totalItemsCount == 0 || lastVisible >= layout.totalItemsCount - 2
        }
    }

    LaunchedEffect(uiState.messages.size, uiState.messages.lastOrNull()?.rawText?.length) {
        if (uiState.messages.isNotEmpty() && isAtBottom) {
            listState.scrollToItem(uiState.messages.lastIndex)
        }
    }

    Scaffold(
        containerColor = PulseBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PulseBg,
                    titleContentColor = PulseTextPrimary
                ),
                title = {
                    Column {
                        Text(
                            text = "PulseStream",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = uiState.settings.mode.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = PulseTeal
                        )
                    }
                },
                actions = {
                    TelemetryPill(
                        ttftMs = uiState.activeMetrics.ttftMs,
                        jankPercent = uiState.activeMetrics.jankRatePercent,
                        onClick = { showTelemetry = true }
                    )
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = PulseTextSecondary
                        )
                    }
                }
            )
        },
        bottomBar = {
            ComposerBar(
                text = uiState.composerText,
                isStreaming = uiState.isStreaming,
                voiceState = voiceState,
                onTextChange = viewModel::onComposerChanged,
                onSend = { viewModel.sendPrompt() },
                onCancel = viewModel::cancelStreaming,
                onMicClick = {
                    voiceManager.clearError()
                    if (voiceState is VoiceState.Listening) {
                        voiceManager.stopListening()
                    } else {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            voiceManager.startListening { finalText ->
                                viewModel.onComposerChanged(finalText)
                            }
                        } else {
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.messages.isEmpty()) {
                EmptyWelcomeState(
                    onPromptSelected = { sample -> viewModel.sendPrompt(sample) }
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(
                        items = uiState.messages,
                        key = { it.id }
                    ) { message ->
                        MessageItem(
                            message = message,
                            onRetry = { viewModel.retryMessage(message.id) }
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = uiState.messages.isNotEmpty() && !isAtBottom,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        scope.launch {
                            listState.animateScrollToItem(uiState.messages.lastIndex)
                        }
                    },
                    containerColor = PulseSurfaceVariant,
                    contentColor = PulseTeal
                ) {
                    Text("↓", modifier = Modifier.padding(horizontal = 8.dp))
                }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            current = uiState.settings,
            onSave = viewModel::updateSettings,
            onDismiss = { showSettings = false }
        )
    }

    if (showTelemetry) {
        TelemetrySheet(
            activeMetrics = uiState.activeMetrics,
            history = uiState.benchmarkHistory,
            onClearHistory = viewModel::clearBenchmarkHistory,
            onDismiss = { showTelemetry = false }
        )
    }
}

@Composable
private fun TelemetryPill(
    ttftMs: Long?,
    jankPercent: Double,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(PulseSurfaceVariant)
            .border(1.dp, PulseBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Speed,
            contentDescription = "Telemetry",
            tint = PulseTeal,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = buildString {
                append(ttftMs?.let { "${it}ms" } ?: "TTFT")
                append(" · ")
                append(String.format(Locale.US, "%.1f%% jank", jankPercent))
            },
            style = MaterialTheme.typography.labelSmall,
            color = PulseTextPrimary
        )
    }
}

@Composable
private fun EmptyWelcomeState(
    onPromptSelected: (String) -> Unit
) {
    val samples = listOf(
        "Explain low-latency SSE streaming & TTFT on Android",
        "How does the native SpeechRecognizer voice pipeline work?",
        "Compare 16ms frame coalescing vs unbatched Compose updates"
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Ask anything.",
            style = MaterialTheme.typography.headlineSmall,
            color = PulseTextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Token-by-token SSE streaming, incremental Markdown, native voice input, and live frame-jank telemetry.",
            style = MaterialTheme.typography.bodyMedium,
            color = PulseTextSecondary
        )
        Spacer(modifier = Modifier.height(20.dp))
        samples.forEach { prompt ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clickable { onPromptSelected(prompt) },
                color = PulseSurface,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, PulseBorder)
            ) {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = PulseTextPrimary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
private fun MessageItem(
    message: ChatMessage,
    onRetry: () -> Unit
) {
    if (message.role == MessageRole.USER) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(PulseTealContainer)
                    .border(1.dp, PulseTeal.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = message.rawText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = PulseTextPrimary
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PulseSurface)
            .border(1.dp, PulseBorder, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (message.citations.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                message.citations.forEach { citation ->
                    AssistChip(
                        onClick = {},
                        label = {
                            Text(
                                text = "[${citation.index}] ${citation.title}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = PulseSurfaceVariant,
                            labelColor = PulseTeal
                        )
                    )
                }
            }
        }

        if (message.blocks.isNotEmpty()) {
            IncrementalMarkdownView(
                messageId = message.id,
                blocks = message.blocks,
                isStreaming = message.status == MessageStatus.STREAMING
            )
        } else if (message.status == MessageStatus.STREAMING) {
            Text(
                text = "Thinking…",
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTextSecondary
            )
        }

        if (message.status == MessageStatus.ERROR && message.errorMessage != null) {
            Text(
                text = message.errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = PulseError
            )
        }

        if (message.status != MessageStatus.STREAMING) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val footerText = buildString {
                    if (message.status == MessageStatus.CANCELLED) append("Stopped · ")
                    message.metrics?.let { m ->
                        append("TTFT ${m.ttftMs ?: "—"}ms · ")
                        append(String.format(Locale.US, "%.1f tok/s", m.tokensPerSecond))
                    }
                }
                Text(
                    text = footerText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (message.status == MessageStatus.CANCELLED) PulseWarning else PulseTextSecondary
                )
                TextButton(onClick = onRetry) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Retry",
                        modifier = Modifier.size(16.dp),
                        tint = PulseTeal
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Retry", color = PulseTeal)
                }
            }
        }
    }
}

@Composable
private fun ComposerBar(
    text: String,
    isStreaming: Boolean,
    voiceState: VoiceState,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onCancel: () -> Unit,
    onMicClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PulseBg)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (voiceState is VoiceState.Listening) {
            Text(
                text = if (voiceState.partialText.isNotBlank()) {
                    "Listening: ${voiceState.partialText}"
                } else {
                    "Listening… speak now"
                },
                style = MaterialTheme.typography.labelMedium,
                color = PulseTeal,
                modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)
            )
        } else if (voiceState is VoiceState.Error) {
            Text(
                text = voiceState.message,
                style = MaterialTheme.typography.labelMedium,
                color = PulseError,
                modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val micScale by animateFloatAsState(
                targetValue = if (voiceState is VoiceState.Listening) {
                    1f + (voiceState.rmsDb / 24f).coerceIn(0f, 0.35f)
                } else {
                    1f
                },
                label = "micScale"
            )

            IconButton(
                onClick = onMicClick,
                modifier = Modifier
                    .size(44.dp)
                    .scale(micScale)
                    .clip(CircleShape)
                    .background(
                        if (voiceState is VoiceState.Listening) PulseTealContainer else PulseSurfaceVariant
                    )
            ) {
                Icon(
                    imageVector = if (voiceState is VoiceState.Listening) {
                        Icons.Outlined.Stop
                    } else {
                        Icons.Outlined.Mic
                    },
                    contentDescription = "Voice input",
                    tint = if (voiceState is VoiceState.Listening) PulseTeal else PulseTextSecondary
                )
            }

            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                placeholder = { Text("Ask PulseStream…", color = PulseTextSecondary) },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = PulseSurface,
                    unfocusedContainerColor = PulseSurface,
                    focusedBorderColor = PulseTeal,
                    unfocusedBorderColor = PulseBorder,
                    focusedTextColor = PulseTextPrimary,
                    unfocusedTextColor = PulseTextPrimary
                ),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = { if (isStreaming) onCancel() else onSend() },
                enabled = isStreaming || text.isNotBlank(),
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isStreaming -> PulseError.copy(alpha = 0.2f)
                            text.isNotBlank() -> PulseTeal
                            else -> PulseSurfaceVariant
                        }
                    )
            ) {
                Icon(
                    imageVector = if (isStreaming) {
                        Icons.Outlined.StopCircle
                    } else {
                        Icons.AutoMirrored.Filled.Send
                    },
                    contentDescription = if (isStreaming) "Stop streaming" else "Send",
                    tint = when {
                        isStreaming -> PulseError
                        text.isNotBlank() -> PulseBg
                        else -> PulseTextSecondary
                    }
                )
            }
        }
    }
}
