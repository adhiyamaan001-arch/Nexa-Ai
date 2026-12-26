package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.core.ActivityLogRepository
import com.example.core.LogCategory
import com.example.core.PermissionManager
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class SttPhase(val label: String) {
    IDLE("Idle"),
    STARTING("Starting"),
    LISTENING("Listening"),
    PROCESSING("Processing"),
    ERROR("Error"),
    UNAVAILABLE("Unavailable"),
}

data class SttState(
    val isAvailableOnDevice: Boolean = false,
    val phase: SttPhase = SttPhase.IDLE,
    val rmsDb: Float = 0f,
    val partialTranscript: String = "",
    val finalTranscript: String = "",
    val confidence: Float? = null,
    val lastError: String? = null,
)

sealed interface SttStartResult {
    data object Started : SttStartResult
    data class Error(val code: String, val message: String) : SttStartResult
}

class SttEngine(
    private val context: Context,
    private val permissionManager: PermissionManager,
    private val logRepository: ActivityLogRepository,
    private val onTranscriptEvent: (isFinal: Boolean, text: String) -> Unit = { _, _ -> },
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(
        SttState(isAvailableOnDevice = checkAvailability()),
    )
    val state: StateFlow<SttState> = _state.asStateFlow()

    fun refreshAvailability(): Boolean {
        val available = checkAvailability()
        _state.update { current ->
            current.copy(
                isAvailableOnDevice = available,
                phase = if (!available && current.phase == SttPhase.IDLE) SttPhase.UNAVAILABLE else current.phase,
            )
        }
        return available
    }

    fun startListening(): SttStartResult {
        if (!permissionManager.isMicrophoneGranted()) {
            val msg = "Microphone permission (RECORD_AUDIO) is required before listening"
            _state.update { it.copy(phase = SttPhase.ERROR, lastError = msg) }
            logRepository.warn(LogCategory.STT, "SpeechRecognizer blocked: missing RECORD_AUDIO")
            return SttStartResult.Error("PERMISSION_DENIED", msg)
        }

        val available = refreshAvailability()
        if (!available) {
            val msg = "No SpeechRecognizer service is available on this device"
            _state.update { it.copy(phase = SttPhase.UNAVAILABLE, lastError = msg) }
            logRepository.warn(LogCategory.STT, msg)
            return SttStartResult.Error("STT_UNAVAILABLE", msg)
        }

        mainHandler.post {
            try {
                destroyInternal()
                val instance = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                recognizer = instance
                instance.setRecognitionListener(recognitionListener)

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                }

                _state.update {
                    it.copy(
                        phase = SttPhase.STARTING,
                        partialTranscript = "",
                        lastError = null,
                        rmsDb = 0f,
                    )
                }
                instance.startListening(intent)
                logRepository.info(LogCategory.STT, "SpeechRecognizer started")
            } catch (e: Exception) {
                val msg = e.message ?: "Failed to start SpeechRecognizer"
                _state.update { it.copy(phase = SttPhase.ERROR, lastError = msg) }
                logRepository.error(LogCategory.STT, "SpeechRecognizer start error", msg)
            }
        }
        return SttStartResult.Started
    }

    fun stopListening() {
        mainHandler.post {
            try {
                recognizer?.stopListening()
                _state.update {
                    it.copy(
                        phase = if (it.phase == SttPhase.LISTENING || it.phase == SttPhase.STARTING) {
                            SttPhase.PROCESSING
                        } else {
                            SttPhase.IDLE
                        },
                        rmsDb = 0f,
                    )
                }
                logRepository.info(LogCategory.STT, "SpeechRecognizer stop requested")
            } catch (e: Exception) {
                logRepository.warn(LogCategory.STT, "Error stopping SpeechRecognizer", e.message)
            }
        }
    }

    fun cancel() {
        mainHandler.post {
            try {
                recognizer?.cancel()
            } catch (_: Exception) {
                // Ignore
            }
            _state.update { it.copy(phase = SttPhase.IDLE, rmsDb = 0f) }
        }
    }

    fun release() {
        mainHandler.post {
            destroyInternal()
            _state.update { it.copy(phase = SttPhase.IDLE, rmsDb = 0f) }
        }
    }

    private fun destroyInternal() {
        try {
            recognizer?.destroy()
        } catch (_: Exception) {
            // Safe teardown
        } finally {
            recognizer = null
        }
    }

    private fun checkAvailability(): Boolean = try {
        SpeechRecognizer.isRecognitionAvailable(context.applicationContext)
    } catch (_: Exception) {
        false
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _state.update { it.copy(phase = SttPhase.LISTENING, lastError = null) }
            logRepository.info(LogCategory.STT, "SpeechRecognizer ready for audio input")
        }

        override fun onBeginningOfSpeech() {
            _state.update { it.copy(phase = SttPhase.LISTENING) }
        }

        override fun onRmsChanged(rmsdB: Float) {
            _state.update { it.copy(rmsDb = rmsdB) }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _state.update { it.copy(phase = SttPhase.PROCESSING, rmsDb = 0f) }
        }

        override fun onError(error: Int) {
            val message = mapSpeechError(error)
            _state.update {
                it.copy(
                    phase = SttPhase.ERROR,
                    rmsDb = 0f,
                    lastError = message,
                )
            }
            logRepository.warn(LogCategory.STT, "SpeechRecognizer error: $message", "code=$error")
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val confidences = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
            val topText = matches.firstOrNull().orEmpty()
            val topConfidence = confidences?.firstOrNull()?.takeIf { it >= 0f }

            _state.update {
                it.copy(
                    phase = SttPhase.IDLE,
                    rmsDb = 0f,
                    partialTranscript = "",
                    finalTranscript = topText,
                    confidence = topConfidence,
                    lastError = if (topText.isBlank()) "No speech recognized" else null,
                )
            }
            if (topText.isNotBlank()) {
                logRepository.info(
                    LogCategory.STT,
                    "Speech recognized (${topText.length} chars)",
                    "text=\"${topText.take(120)}\"",
                )
                onTranscriptEvent(true, topText)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (partial.isNotBlank()) {
                _state.update { it.copy(partialTranscript = partial) }
                onTranscriptEvent(false, partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun mapSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
        SpeechRecognizer.ERROR_CLIENT -> "Client-side recognition error"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient microphone permissions"
        SpeechRecognizer.ERROR_NETWORK -> "Network error during recognition"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network recognition timeout"
        SpeechRecognizer.ERROR_NO_MATCH -> "No speech match found"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy"
        SpeechRecognizer.ERROR_SERVER -> "Speech recognition server error"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input detected (timeout)"
        else -> "Speech recognition error ($code)"
    }
}
