package com.pulsestream.app.data.streaming

/**
 * Events emitted during an LLM SSE streaming session.
 */
sealed interface StreamEvent {
    /** Emitted once when the network request is dispatched. */
    data class Started(val startedAtNanos: Long) : StreamEvent

    /** Incremental text token or chunk received from the stream. */
    data class Delta(
        val text: String,
        val receivedAtNanos: Long
    ) : StreamEvent

    /** Optional source citations returned by answer-engine APIs (e.g. Perplexity). */
    data class Citations(val sources: List<SourceCitation>) : StreamEvent

    /** Stream finished cleanly. */
    data class Completed(val finishReason: String? = null) : StreamEvent

    /** Stream terminated with an error. */
    data class Error(
        val message: String,
        val isRetryable: Boolean = true
    ) : StreamEvent
}

data class SourceCitation(
    val index: Int,
    val title: String,
    val url: String
)

data class ChatTurn(
    val role: String,
    val content: String
)

data class StreamRequest(
    val messages: List<ChatTurn>,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val simulatedTtftMs: Long = 180L,
    val simulatedTokenIntervalMs: Long = 22L
)
