package com.pulsestream.app.data.streaming

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

sealed interface SseParsedFrame {
    data class DeltaText(
        val text: String,
        val finishReason: String? = null,
        val citations: List<String> = emptyList()
    ) : SseParsedFrame

    data object Done : SseParsedFrame
    data class StreamError(val message: String) : SseParsedFrame
}

@Serializable
internal data class OpenAiChunkDto(
    val choices: List<ChoiceDto> = emptyList(),
    val citations: List<String> = emptyList(),
    val error: ErrorDto? = null
)

@Serializable
internal data class ChoiceDto(
    val delta: DeltaDto? = null,
    val message: DeltaDto? = null,
    @SerialName("finish_reason") val finishReason: String? = null
)

@Serializable
internal data class DeltaDto(
    val content: String? = null,
    val reasoning: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null
)

@Serializable
internal data class ErrorDto(
    val message: String? = null
)

/**
 * Stateful line-by-line Server-Sent Events (SSE) parser.
 *
 * Handles chunked boundaries, multi-line `data:` fields, `:keepalive` comments,
 * `[DONE]` sentinels, and OpenAI / Perplexity-compatible JSON deltas.
 */
class SseLineParser(
    private val json: Json = defaultJson
) {
    private val dataBuffer = StringBuilder()
    private var currentEvent: String? = null

    fun onLine(rawLine: String): SseParsedFrame? {
        val line = rawLine.trimEnd('\r')

        // Blank line dispatches the accumulated SSE event.
        if (line.isEmpty()) {
            return flush()
        }

        // SSE comment / heartbeat
        if (line.startsWith(":")) {
            return null
        }

        // Fallback: if a server ignores `stream: true` and returns a single JSON object.
        if (dataBuffer.isEmpty() && line.trimStart().startsWith("{")) {
            return parseJsonPayload(line.trim())
        }

        val colonIndex = line.indexOf(':')
        val field: String
        val value: String
        if (colonIndex == -1) {
            field = line
            value = ""
        } else {
            field = line.substring(0, colonIndex)
            val afterColon = line.substring(colonIndex + 1)
            value = if (afterColon.startsWith(" ")) afterColon.substring(1) else afterColon
        }

        when (field) {
            "data" -> {
                if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                dataBuffer.append(value)
            }
            "event" -> currentEvent = value
            // `id` and `retry` are valid SSE fields; ignored for stateless completion streams.
        }
        return null
    }

    /** Flushes any buffered event at EOF if the server closed without a trailing blank line. */
    fun finish(): SseParsedFrame? = flush()

    private fun flush(): SseParsedFrame? {
        if (dataBuffer.isEmpty()) {
            currentEvent = null
            return null
        }
        val payload = dataBuffer.toString().trim()
        dataBuffer.clear()
        val eventName = currentEvent
        currentEvent = null

        if (payload == "[DONE]") {
            return SseParsedFrame.Done
        }

        if (eventName == "error") {
            return SseParsedFrame.StreamError(payload)
        }

        return parseJsonPayload(payload)
    }

    private fun parseJsonPayload(payload: String): SseParsedFrame? {
        val chunk = runCatching {
            json.decodeFromString(OpenAiChunkDto.serializer(), payload)
        }.getOrNull() ?: return null

        chunk.error?.message?.let { errMsg ->
            return SseParsedFrame.StreamError(errMsg)
        }

        val choice = chunk.choices.firstOrNull()
        val payloadNode = choice?.delta ?: choice?.message
        val content = payloadNode?.content
            ?: payloadNode?.reasoning
            ?: payloadNode?.reasoningContent
            ?: ""
        val finishReason = choice?.finishReason
        if (content.isEmpty() && finishReason == null && chunk.citations.isEmpty()) {
            return null
        }
        return SseParsedFrame.DeltaText(
            text = content,
            finishReason = finishReason,
            citations = chunk.citations
        )
    }

    companion object {
        val defaultJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
    }
}
