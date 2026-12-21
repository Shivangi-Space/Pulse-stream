package com.pulsestream.app.ui.chat

import com.pulsestream.app.BuildConfig
import com.pulsestream.app.data.streaming.SourceCitation
import com.pulsestream.app.domain.markdown.MarkdownBlock
import com.pulsestream.app.telemetry.StreamMetrics

enum class MessageRole {
    USER,
    ASSISTANT
}

enum class MessageStatus {
    STREAMING,
    COMPLETED,
    CANCELLED,
    ERROR
}

data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val rawText: String,
    val blocks: List<MarkdownBlock> = emptyList(),
    val citations: List<SourceCitation> = emptyList(),
    val status: MessageStatus = MessageStatus.COMPLETED,
    val errorMessage: String? = null,
    val metrics: StreamMetrics? = null
)

enum class StreamingMode(val label: String) {
    SIMULATED_SSE("Simulated SSE"),
    LIVE_OPENAI("Live API")
}

data class AppSettings(
    val mode: StreamingMode = if (BuildConfig.LLM_API_KEY.isNotBlank()) {
        StreamingMode.LIVE_OPENAI
    } else {
        StreamingMode.SIMULATED_SSE
    },
    val baseUrl: String = BuildConfig.LLM_BASE_URL,
    val apiKey: String = BuildConfig.LLM_API_KEY,
    val model: String = BuildConfig.LLM_MODEL,
    val frameCoalescingEnabled: Boolean = true,
    val simulatedTtftMs: Long = 160L,
    val simulatedTokenIntervalMs: Long = 20L
)

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val composerText: String = "",
    val isStreaming: Boolean = false,
    val activeMetrics: StreamMetrics = StreamMetrics(),
    val benchmarkHistory: List<StreamMetrics> = emptyList(),
    val settings: AppSettings = AppSettings()
)
