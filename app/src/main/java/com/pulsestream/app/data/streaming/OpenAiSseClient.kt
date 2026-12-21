package com.pulsestream.app.data.streaming

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSource
import java.io.IOException
import java.util.concurrent.TimeUnit

@Serializable
private data class ChatCompletionBody(
    val model: String,
    val messages: List<ChatTurnDto>,
    val stream: Boolean
)

@Serializable
private data class ChatTurnDto(
    val role: String,
    val content: String
)

/**
 * Production OkHttp-backed SSE streaming client for OpenAI / Perplexity-compatible
 * `/chat/completions` endpoints.
 *
 * Cancelling the collecting coroutine immediately cancels the underlying OkHttp [Call].
 */
class OpenAiSseClient(
    private val okHttpClient: OkHttpClient = defaultClient(),
    private val json: Json = SseLineParser.defaultJson
) : LlmStreamingClient {

    override fun streamCompletion(request: StreamRequest): Flow<StreamEvent> = callbackFlow {
        val startedAt = System.nanoTime()
        trySend(StreamEvent.Started(startedAt))

        val trimmedBase = request.baseUrl.trim().trimEnd('/')
        val endpoint = if (trimmedBase.endsWith("/chat/completions")) {
            trimmedBase
        } else {
            "$trimmedBase/chat/completions"
        }

        val bodyObj = ChatCompletionBody(
            model = request.model.trim(),
            messages = buildList {
                add(
                    ChatTurnDto(
                        role = "system",
                        content = "You are a concise, accurate AI assistant. Format responses with clean Markdown and cite key claims inline as [1], [2] when applicable."
                    )
                )
                request.messages.forEach { add(ChatTurnDto(it.role, it.content)) }
            },
            stream = true
        )

        val payload = requestJson.encodeToString(ChatCompletionBody.serializer(), bodyObj)
        val httpRequest = Request.Builder()
            .url(endpoint)
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")
            .apply {
                if (request.apiKey.isNotBlank()) {
                    header("Authorization", "Bearer ${request.apiKey.trim()}")
                }
            }
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = okHttpClient.newCall(httpRequest)
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!call.isCanceled()) {
                    trySend(
                        StreamEvent.Error(
                            message = e.localizedMessage ?: "Network connection failed",
                            isRetryable = true
                        )
                    )
                }
                close()
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) {
                        val errorSnippet = res.body?.string()?.take(240).orEmpty()
                        val retryable = res.code >= 500 || res.code == 429
                        trySend(
                            StreamEvent.Error(
                                message = "HTTP ${res.code}: ${errorSnippet.ifBlank { res.message }}",
                                isRetryable = retryable
                            )
                        )
                        close()
                        return
                    }

                    val source = res.body?.source()
                    if (source == null) {
                        trySend(StreamEvent.Error("Empty response body", isRetryable = true))
                        close()
                        return
                    }

                    readSseStream(source, call)
                    close()
                }
            }

            private fun readSseStream(source: BufferedSource, call: Call) {
                val parser = SseLineParser(json)
                var sentCitations = false
                var finishReason: String? = null
                var emittedDeltas = 0
                var linesRead = 0

                try {
                    while (!call.isCanceled() && !source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        linesRead++
                        if (linesRead <= 5) {
                            Log.d(TAG, "SSE line #$linesRead: ${line.take(200)}")
                        }
                        when (val frame = parser.onLine(line)) {
                            is SseParsedFrame.DeltaText -> {
                                if (!sentCitations && frame.citations.isNotEmpty()) {
                                    sentCitations = true
                                    trySend(
                                        StreamEvent.Citations(
                                            frame.citations.mapIndexed { idx, url ->
                                                SourceCitation(
                                                    index = idx + 1,
                                                    title = extractHost(url),
                                                    url = url
                                                )
                                            }
                                        )
                                    )
                                }
                                if (frame.text.isNotEmpty()) {
                                    emittedDeltas++
                                    trySend(StreamEvent.Delta(frame.text, System.nanoTime()))
                                }
                                if (frame.finishReason != null) {
                                    finishReason = frame.finishReason
                                }
                            }
                            SseParsedFrame.Done -> {
                                Log.d(TAG, "SSE [DONE] after $emittedDeltas deltas ($linesRead lines)")
                                if (emittedDeltas == 0) {
                                    trySend(
                                        StreamEvent.Error(
                                            "Stream completed with 0 tokens (model: ${request.model.trim()}). Check Logcat tag $TAG.",
                                            isRetryable = true
                                        )
                                    )
                                } else {
                                    trySend(StreamEvent.Completed(finishReason))
                                }
                                return
                            }
                            is SseParsedFrame.StreamError -> {
                                Log.e(TAG, "SSE error frame: ${frame.message}")
                                trySend(StreamEvent.Error(frame.message, isRetryable = true))
                                return
                            }
                            null -> Unit
                        }
                    }

                    if (!call.isCanceled()) {
                        when (val trailing = parser.finish()) {
                            is SseParsedFrame.DeltaText -> {
                                if (trailing.text.isNotEmpty()) {
                                    emittedDeltas++
                                    trySend(StreamEvent.Delta(trailing.text, System.nanoTime()))
                                }
                                if (emittedDeltas == 0) {
                                    trySend(
                                        StreamEvent.Error(
                                            "Stream ended with 0 tokens (lines=$linesRead). Check Logcat tag $TAG.",
                                            isRetryable = true
                                        )
                                    )
                                } else {
                                    trySend(StreamEvent.Completed(trailing.finishReason ?: finishReason))
                                }
                            }
                            is SseParsedFrame.StreamError -> {
                                trySend(StreamEvent.Error(trailing.message, isRetryable = true))
                            }
                            SseParsedFrame.Done, null -> {
                                Log.d(TAG, "SSE EOF after $emittedDeltas deltas ($linesRead lines)")
                                if (emittedDeltas == 0) {
                                    trySend(
                                        StreamEvent.Error(
                                            "Stream ended with 0 tokens (lines=$linesRead). Check Logcat tag $TAG.",
                                            isRetryable = true
                                        )
                                    )
                                } else {
                                    trySend(StreamEvent.Completed(finishReason))
                                }
                            }
                        }
                    }
                } catch (io: IOException) {
                    if (!call.isCanceled()) {
                        trySend(
                            StreamEvent.Error(
                                message = io.localizedMessage ?: "Stream interrupted",
                                isRetryable = true
                            )
                        )
                    }
                }
            }
        })

        awaitClose {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    private fun extractHost(url: String): String {
        return runCatching {
            java.net.URI(url).host?.removePrefix("www.") ?: url
        }.getOrDefault(url)
    }

    companion object {
        private const val TAG = "PulseStreamSSE"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val requestJson = Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
