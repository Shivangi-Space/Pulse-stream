package com.pulsestream.app.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulsestream.app.data.streaming.ChatTurn
import com.pulsestream.app.data.streaming.LlmStreamingClient
import com.pulsestream.app.data.streaming.LocalMockSseClient
import com.pulsestream.app.data.streaming.OpenAiSseClient
import com.pulsestream.app.data.streaming.SourceCitation
import com.pulsestream.app.data.streaming.StreamEvent
import com.pulsestream.app.data.streaming.StreamRequest
import com.pulsestream.app.domain.markdown.IncrementalMarkdownParser
import com.pulsestream.app.telemetry.FrameJankTracker
import com.pulsestream.app.telemetry.FrameTracker
import com.pulsestream.app.telemetry.StreamMetrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

class ChatViewModel(
    private val mockClient: LlmStreamingClient = LocalMockSseClient(),
    private val liveClient: LlmStreamingClient = OpenAiSseClient(),
    private val frameTracker: FrameTracker = FrameJankTracker(),
    private val nanoTimeProvider: () -> Long = { System.nanoTime() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var streamingJob: Job? = null

    fun onComposerChanged(text: String) {
        _uiState.update { it.copy(composerText = text) }
    }

    fun updateSettings(newSettings: AppSettings) {
        _uiState.update { it.copy(settings = newSettings) }
    }

    fun clearBenchmarkHistory() {
        _uiState.update { it.copy(benchmarkHistory = emptyList()) }
    }

    fun sendPrompt(overridePrompt: String? = null) {
        val prompt = (overridePrompt ?: _uiState.value.composerText).trim()
        if (prompt.isEmpty() || _uiState.value.isStreaming) return

        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = MessageRole.USER,
            rawText = prompt,
            status = MessageStatus.COMPLETED
        )
        val assistantId = UUID.randomUUID().toString()
        val assistantMsg = ChatMessage(
            id = assistantId,
            role = MessageRole.ASSISTANT,
            rawText = "",
            status = MessageStatus.STREAMING
        )

        _uiState.update { state ->
            state.copy(
                composerText = if (overridePrompt == null) "" else state.composerText,
                messages = state.messages + userMsg + assistantMsg
            )
        }

        startStreamingForAssistant(assistantId)
    }

    fun cancelStreaming() {
        streamingJob?.cancel()
    }

    fun retryMessage(assistantMessageId: String) {
        if (_uiState.value.isStreaming) return
        val messages = _uiState.value.messages
        val targetIndex = messages.indexOfFirst { it.id == assistantMessageId }
        if (targetIndex == -1) return

        _uiState.update { state ->
            val updated = state.messages.toMutableList()
            updated[targetIndex] = updated[targetIndex].copy(
                rawText = "",
                blocks = emptyList(),
                citations = emptyList(),
                status = MessageStatus.STREAMING,
                errorMessage = null,
                metrics = null
            )
            state.copy(messages = updated)
        }

        startStreamingForAssistant(assistantMessageId)
    }

    private fun startStreamingForAssistant(assistantId: String) {
        val snapshot = _uiState.value
        val settings = snapshot.settings

        val historyTurns = snapshot.messages
            .takeWhile { it.id != assistantId }
            .filter { it.rawText.isNotBlank() }
            .map { msg ->
                ChatTurn(
                    role = if (msg.role == MessageRole.USER) "user" else "assistant",
                    content = msg.rawText
                )
            }

        val client = when (settings.mode) {
            StreamingMode.SIMULATED_SSE -> mockClient
            StreamingMode.LIVE_OPENAI -> liveClient
        }

        val request = StreamRequest(
            messages = historyTurns,
            baseUrl = settings.baseUrl,
            apiKey = settings.apiKey,
            model = settings.model,
            simulatedTtftMs = settings.simulatedTtftMs,
            simulatedTokenIntervalMs = settings.simulatedTokenIntervalMs
        )

        streamingJob?.cancel()
        streamingJob = viewModelScope.launch {
            frameTracker.start()
            val coalescing = settings.frameCoalescingEnabled
            val modeLabel = settings.mode.label

            var startedNanos = nanoTimeProvider()
            var firstTokenNanos: Long? = null
            var chunkCount = 0
            val accumulatedText = StringBuilder()
            val pendingDelta = StringBuilder()
            var citations: List<SourceCitation> = emptyList()
            var terminalStatus = MessageStatus.COMPLETED
            var terminalError: String? = null

            fun buildMetrics(finalized: Boolean): StreamMetrics {
                val now = nanoTimeProvider()
                val elapsedMs = ((now - startedNanos) / 1_000_000L).coerceAtLeast(1L)
                val ttftMs = firstTokenNanos?.let { ((it - startedNanos) / 1_000_000L).coerceAtLeast(0L) }
                val estTokens = (accumulatedText.length / 4).coerceAtLeast(chunkCount)
                val tokPerSec = if (elapsedMs > 0) estTokens * 1000.0 / elapsedMs else 0.0
                val frames = if (finalized) frameTracker.stop() else frameTracker.snapshot()
                return StreamMetrics(
                    ttftMs = ttftMs,
                    totalDurationMs = elapsedMs,
                    chunkCount = chunkCount,
                    estimatedTokens = estTokens,
                    tokensPerSecond = tokPerSec,
                    totalFrames = frames.totalFrames,
                    jankFrames = frames.jankFrames,
                    severeJankFrames = frames.severeJankFrames,
                    p95FrameMs = frames.p95FrameMs,
                    coalescingEnabled = coalescing,
                    modeLabel = modeLabel
                )
            }

            fun flushDeltaToUi(isStillStreaming: Boolean) {
                if (pendingDelta.isEmpty() && isStillStreaming) return
                if (pendingDelta.isNotEmpty()) {
                    accumulatedText.append(pendingDelta)
                    pendingDelta.clear()
                }
                val text = accumulatedText.toString()
                val parsedBlocks = IncrementalMarkdownParser.parse(text, isStreaming = isStillStreaming)
                val currentMetrics = buildMetrics(finalized = !isStillStreaming)

                _uiState.update { state ->
                    val updated = state.messages.map { msg ->
                        if (msg.id == assistantId) {
                            msg.copy(
                                rawText = text,
                                blocks = parsedBlocks,
                                citations = citations,
                                status = if (isStillStreaming) MessageStatus.STREAMING else terminalStatus,
                                errorMessage = terminalError,
                                metrics = if (isStillStreaming) null else currentMetrics
                            )
                        } else {
                            msg
                        }
                    }
                    state.copy(
                        messages = updated,
                        isStreaming = isStillStreaming,
                        activeMetrics = currentMetrics,
                        benchmarkHistory = if (!isStillStreaming) {
                            (state.benchmarkHistory + currentMetrics).takeLast(20)
                        } else {
                            state.benchmarkHistory
                        }
                    )
                }
            }

            // Optional 16ms frame-paced coalescer to avoid per-token Compose layout thrashing.
            val tickerJob = if (coalescing) {
                launch {
                    while (isActive) {
                        delay(16L)
                        if (pendingDelta.isNotEmpty()) {
                            flushDeltaToUi(isStillStreaming = true)
                        }
                    }
                }
            } else {
                null
            }

            _uiState.update {
                it.copy(
                    isStreaming = true,
                    activeMetrics = StreamMetrics(
                        coalescingEnabled = coalescing,
                        modeLabel = modeLabel
                    )
                )
            }

            try {
                client.streamCompletion(request).collect { event ->
                    when (event) {
                        is StreamEvent.Started -> {
                            startedNanos = event.startedAtNanos
                        }
                        is StreamEvent.Citations -> {
                            citations = event.sources
                        }
                        is StreamEvent.Delta -> {
                            if (firstTokenNanos == null && event.text.isNotEmpty()) {
                                firstTokenNanos = event.receivedAtNanos
                            }
                            chunkCount++
                            pendingDelta.append(event.text)
                            if (!coalescing) {
                                flushDeltaToUi(isStillStreaming = true)
                            }
                        }
                        is StreamEvent.Completed -> {
                            terminalStatus = MessageStatus.COMPLETED
                        }
                        is StreamEvent.Error -> {
                            terminalStatus = MessageStatus.ERROR
                            terminalError = event.message
                        }
                    }
                }
            } catch (ce: CancellationException) {
                terminalStatus = MessageStatus.CANCELLED
                throw ce
            } finally {
                tickerJob?.cancel()
                flushDeltaToUi(isStillStreaming = false)
            }
        }
    }

    override fun onCleared() {
        frameTracker.stop()
        super.onCleared()
    }
}
