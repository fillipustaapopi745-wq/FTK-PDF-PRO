package com.example.data.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class VoiceCaptureState(
    val isListening: Boolean = false,
    val isAvailable: Boolean = true,
    val rmsNormalized: Float = 0f,
    val partialText: String = "",
    val transcript: String = "",
    val errorMessage: String? = null
)

class SpeechCaptureController(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null
    private val _state = MutableStateFlow(
        VoiceCaptureState(isAvailable = SpeechRecognizer.isRecognitionAvailable(context))
    )
    val state: StateFlow<VoiceCaptureState> = _state.asStateFlow()

    fun startListening(languageCode: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.update {
                it.copy(
                    isAvailable = false,
                    isListening = false,
                    errorMessage = "Speech recognition service is unavailable on this device. You can type or edit notes directly below."
                )
            }
            return
        }

        stopInternal()

        val sr = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (sr == null) {
            _state.update {
                it.copy(
                    isListening = false,
                    errorMessage = "Unable to initialize speech recognizer"
                )
            }
            return
        }

        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.update { it.copy(isListening = true, errorMessage = null, partialText = "") }
            }

            override fun onBeginningOfSpeech() {
                _state.update { it.copy(isListening = true, errorMessage = null) }
            }

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                _state.update { it.copy(rmsNormalized = normalized) }
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _state.update { it.copy(rmsNormalized = 0f) }
            }

            override fun onError(error: Int) {
                val message = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone access."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Network unavailable for speech recognition."
                    SpeechRecognizer.ERROR_NO_MATCH -> "No speech matched. Speak clearly and try again."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected before timeout."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Wait a moment and retry."
                    SpeechRecognizer.ERROR_CLIENT -> null
                    else -> "Speech recognition failed (code $error)."
                }
                _state.update {
                    it.copy(
                        isListening = false,
                        rmsNormalized = 0f,
                        partialText = "",
                        errorMessage = message
                    )
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull()?.trim().orEmpty()
                _state.update { current ->
                    val combined = when {
                        spoken.isEmpty() -> current.transcript
                        current.transcript.isBlank() -> spoken
                        else -> "${current.transcript.trimEnd()} $spoken"
                    }
                    current.copy(
                        isListening = false,
                        rmsNormalized = 0f,
                        partialText = "",
                        transcript = combined,
                        errorMessage = null
                    )
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim().orEmpty()
                _state.update { it.copy(partialText = partial) }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        recognizer = sr

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageCode)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        _state.update { it.copy(isListening = true, errorMessage = null, partialText = "") }
        runCatching {
            sr.startListening(intent)
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isListening = false,
                    errorMessage = "Could not start listening: ${err.message ?: "Unknown error"}"
                )
            }
        }
    }

    fun stopListening() {
        runCatching { recognizer?.stopListening() }
        _state.update { it.copy(isListening = false, rmsNormalized = 0f) }
    }

    fun updateTranscript(newText: String) {
        _state.update { it.copy(transcript = newText) }
    }

    fun clearTranscript() {
        _state.update { it.copy(transcript = "", partialText = "", errorMessage = null) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun stopInternal() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    fun release() {
        stopInternal()
    }
}
