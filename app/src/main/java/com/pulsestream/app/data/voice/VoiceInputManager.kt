package com.pulsestream.app.data.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

sealed interface VoiceState {
    data object Idle : VoiceState
    data class Listening(
        val rmsDb: Float = 0f,
        val partialText: String = ""
    ) : VoiceState
    data class Error(val message: String) : VoiceState
}

/**
 * Lifecycle-aware wrapper around Android's native [SpeechRecognizer].
 *
 * All [SpeechRecognizer] calls must occur on the main thread. Partial transcripts
 * and RMS audio levels are exposed via [state] for real-time Compose UI feedback.
 */
class VoiceInputManager(context: Context) {

    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var latestRms: Float = 0f

    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening(
        onFinalResult: (String) -> Unit
    ) {
        if (!isAvailable()) {
            _state.value = VoiceState.Error(
                "No speech recognition service available on this device/emulator."
            )
            return
        }

        destroyRecognizer()
        latestRms = 0f
        _state.value = VoiceState.Listening(rmsDb = 0f, partialText = "")

        val instance = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer = instance

        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onRmsChanged(rmsdB: Float) {
                latestRms = rmsdB.coerceIn(0f, 12f)
                val current = _state.value
                if (current is VoiceState.Listening) {
                    _state.value = current.copy(rmsDb = latestRms)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    _state.value = VoiceState.Listening(
                        rmsDb = latestRms,
                        partialText = partial
                    )
                }
            }

            override fun onResults(results: Bundle?) {
                val finalText = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                    .trim()
                _state.value = VoiceState.Idle
                if (finalText.isNotEmpty()) {
                    onFinalResult(finalText)
                }
            }

            override fun onError(error: Int) {
                _state.value = VoiceState.Error(mapError(error))
            }

            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        instance.startListening(intent)
    }

    fun stopListening() {
        recognizer?.stopListening()
        _state.value = VoiceState.Idle
    }

    fun clearError() {
        if (_state.value is VoiceState.Error) {
            _state.value = VoiceState.Idle
        }
    }

    fun destroy() {
        destroyRecognizer()
        _state.value = VoiceState.Idle
    }

    private fun destroyRecognizer() {
        recognizer?.runCatching {
            cancel()
            destroy()
        }
        recognizer = null
    }

    private fun mapError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
        SpeechRecognizer.ERROR_CLIENT -> "Speech client error"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
        SpeechRecognizer.ERROR_NETWORK -> "Speech network error"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech network timeout"
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — try again"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer busy"
        SpeechRecognizer.ERROR_SERVER -> "Speech server error"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
        else -> "Speech recognition error ($code)"
    }
}
