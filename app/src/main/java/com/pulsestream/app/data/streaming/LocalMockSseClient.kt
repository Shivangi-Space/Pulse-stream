package com.pulsestream.app.data.streaming

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Deterministic, zero-API-key simulated SSE engine.
 *
 * Streams realistic multi-block Markdown (headings, bold/inline code, fenced Kotlin blocks,
 * bulleted lists, blockquotes, and citations) at configurable TTFT and token cadence so
 * streaming UX, incremental Markdown parsing, cancellation, and frame-jank benchmarks can
 * be exercised reproducibly offline.
 */
class LocalMockSseClient : LlmStreamingClient {

    override fun streamCompletion(request: StreamRequest): Flow<StreamEvent> = flow {
        val startedAt = System.nanoTime()
        emit(StreamEvent.Started(startedAt))

        val prompt = request.messages.lastOrNull()?.content.orEmpty()
        delay(request.simulatedTtftMs.coerceAtLeast(20L))

        val (citations, markdown) = selectResponse(prompt)
        emit(StreamEvent.Citations(citations))

        val tokens = tokenize(markdown)
        for (token in tokens) {
            emit(StreamEvent.Delta(token, System.nanoTime()))
            delay(request.simulatedTokenIntervalMs.coerceAtLeast(4L))
        }

        emit(StreamEvent.Completed(finishReason = "stop"))
    }

    private fun tokenize(text: String): List<String> {
        // Chunk into 3..6 char subword-like pieces to mirror real BPE SSE token deltas.
        val result = ArrayList<String>(text.length / 4 + 1)
        var i = 0
        var stepToggle = 0
        while (i < text.length) {
            val size = when (stepToggle % 3) {
                0 -> 4
                1 -> 3
                else -> 5
            }
            stepToggle++
            val end = (i + size).coerceAtMost(text.length)
            result.add(text.substring(i, end))
            i = end
        }
        return result
    }

    private fun selectResponse(prompt: String): Pair<List<SourceCitation>, String> {
        val lower = prompt.lowercase()
        return when {
            "sse" in lower || "stream" in lower || "ttft" in lower -> {
                listOf(
                    SourceCitation(1, "developer.android.com", "https://developer.android.com/topic/performance/vitals/render"),
                    SourceCitation(2, "square.github.io/okhttp", "https://square.github.io/okhttp/"),
                    SourceCitation(3, "html.spec.whatwg.org", "https://html.spec.whatwg.org/multipage/server-sent-events.html")
                ) to STREAMING_ARCHITECTURE_ANSWER
            }
            "voice" in lower || "speech" in lower || "audio" in lower -> {
                listOf(
                    SourceCitation(1, "developer.android.com", "https://developer.android.com/reference/android/speech/SpeechRecognizer"),
                    SourceCitation(2, "kotlinlang.org", "https://kotlinlang.org/docs/flow.html")
                ) to VOICE_PIPELINE_ANSWER
            }
            else -> {
                listOf(
                    SourceCitation(1, "developer.android.com", "https://developer.android.com/develop/ui/compose/performance"),
                    SourceCitation(2, "developer.android.com", "https://developer.android.com/topic/performance/jankstats")
                ) to GENERAL_COMPOSE_ANSWER(prompt)
            }
        }
    }

    private companion object {
        val STREAMING_ARCHITECTURE_ANSWER = """
            ## Low-Latency SSE Streaming on Android

            Achieving **sub-200ms time-to-first-token (TTFT)** and **60/120fps** rendering during token-by-token streaming requires decoupling network I/O from Compose layout passes [1][3].

            ### 1. Chunked SSE Transport & Instant Cancellation
            Using `OkHttp` with `BufferedSource.readUtf8Line()` inside a `callbackFlow` avoids buffering the full HTTP body and lets coroutine cancellation immediately abort the socket [2]:

            ```kotlin
            awaitClose {
                call.cancel() // Aborts in-flight socket without waiting for [DONE]
            }
            ```

            ### 2. Frame-Paced Token Coalescing
            Dispatching a Compose state mutation on *every* 1-token SSE frame can trigger redundant recomposition and text measurement. Batching deltas on a **16ms frame cadence** preserves perceived responsiveness while cutting layout passes [1]:

            - **TTFT**: Measured from `System.nanoTime()` at request dispatch to the first non-empty delta.
            - **Stable Block Keys**: Completed Markdown blocks keep immutable `LazyColumn` keys so only the trailing active block recomposes.
            - **Graceful Partial Markdown**: Unclosed `**bold**` or fenced code blocks render cleanly mid-stream without syntax flicker.

            > Try toggling **Frame Coalescing** in Settings and inspecting the **Telemetry** sheet to compare dropped frames on your device.
        """.trimIndent()

        val VOICE_PIPELINE_ANSWER = """
            ## Native Voice Input Pipeline

            Wrapping Android's `SpeechRecognizer` in a lifecycle-aware `StateFlow` bridges callback-driven platform APIs with reactive Compose UI [1][2].

            ### Key Implementation Details
            - **Main-Looper Affinity**: `SpeechRecognizer` must be created and invoked on the main thread; state emissions flow cleanly to `ChatViewModel`.
            - **Live Partial Transcripts**: `onPartialResults` streams words into the composer before the user finishes speaking [1].
            - **RMS Audio Feedback**: `onRmsChanged` drives the animated mic ring without allocating per-frame objects.

            ```kotlin
            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                _state.update { VoiceState.Listening(rmsDb = lastRms, partialText = text) }
            }
            ```

            > Note: On Android 11+ (API 30+), `<queries>` for `android.speech.RecognitionService` is required in `AndroidManifest.xml` for `isRecognitionAvailable()` to return `true`.
        """.trimIndent()

        fun GENERAL_COMPOSE_ANSWER(prompt: String) = """
            ## Answer: ${prompt.take(60).ifBlank { "Compose Streaming Architecture" }}

            Here is a structured breakdown optimized for **incremental rendering** and **low frame jank** [1]:

            ### Core Principles
            1. **Incremental Block Splitting**: Only the trailing block changes as tokens arrive; earlier paragraphs, lists, and code blocks remain structurally identical.
            2. **Bounded Recomposition**: Each block in `LazyColumn` uses a deterministic key (`messageId_blockIndex`), keeping Compose's slot table stable [1].
            3. **Frame Budget Telemetry**: A `Choreographer.FrameCallback` records frame intervals (`>16.67ms` jank, `>33.33ms` severe jank) specifically during active streaming [2].

            ```kotlin
            val jankRate = if (totalFrames == 0) 0.0 else jankFrames * 100.0 / totalFrames
            ```

            - Use **Cancel** mid-stream to verify partial text preservation.
            - Use **Retry** or **Regenerate** to benchmark repeat TTFT.
        """.trimIndent()
    }
}
