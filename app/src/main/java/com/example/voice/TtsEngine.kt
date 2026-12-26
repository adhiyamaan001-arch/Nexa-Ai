package com.example.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.core.ActivityLogRepository
import com.example.core.LogCategory
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class TtsReadiness(val label: String) {
    INITIALIZING("Initializing"),
    READY("Ready"),
    UNAVAILABLE("Unavailable"),
    ERROR("Error"),
}

data class TtsState(
    val readiness: TtsReadiness = TtsReadiness.INITIALIZING,
    val isSpeaking: Boolean = false,
    val engineName: String = "System TTS",
    val activeLocale: String = Locale.getDefault().toLanguageTag(),
    val lastSpokenText: String = "",
    val lastError: String? = null,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
)

sealed interface TtsSpeakResult {
    data class Started(val utteranceId: String) : TtsSpeakResult
    data class Error(val code: String, val message: String) : TtsSpeakResult
}

class TtsEngine(
    private val context: Context,
    private val logRepository: ActivityLogRepository,
) {
    private var tts: TextToSpeech? = null
    private val _state = MutableStateFlow(TtsState())
    val state: StateFlow<TtsState> = _state.asStateFlow()

    @Volatile
    private var isInitialized = false

    fun initialize() {
        if (tts != null) return
        _state.update { it.copy(readiness = TtsReadiness.INITIALIZING, lastError = null) }
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val instance = tts
                    if (instance == null) {
                        markError("TTS instance released during initialization")
                        return@TextToSpeech
                    }
                    val langResult = instance.setLanguage(Locale.getDefault())
                    if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                        langResult == TextToSpeech.LANG_NOT_SUPPORTED
                    ) {
                        val fallback = instance.setLanguage(Locale.US)
                        if (fallback == TextToSpeech.LANG_MISSING_DATA ||
                            fallback == TextToSpeech.LANG_NOT_SUPPORTED
                        ) {
                            markError("Default and en-US TTS voice data are unavailable on this device")
                            return@TextToSpeech
                        }
                    }

                    instance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = true, lastError = null) }
                        }

                        override fun onDone(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = false) }
                            logRepository.info(LogCategory.TTS, "Speech utterance completed", "id=$utteranceId")
                        }

                        @Deprecated("Deprecated in Android API")
                        override fun onError(utteranceId: String?) {
                            _state.update {
                                it.copy(isSpeaking = false, lastError = "TTS playback error (utterance=$utteranceId)")
                            }
                            logRepository.error(LogCategory.TTS, "TTS playback error", "id=$utteranceId")
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            val label = mapErrorCode(errorCode)
                            _state.update { it.copy(isSpeaking = false, lastError = label) }
                            logRepository.error(LogCategory.TTS, "TTS synthesis failed: $label", "code=$errorCode")
                        }
                    })

                    val defaultEngine = try {
                        instance.defaultEngine ?: "System TTS"
                    } catch (_: Exception) {
                        "System TTS"
                    }
                    val activeLocale = try {
                        instance.voice?.locale?.toLanguageTag() ?: Locale.getDefault().toLanguageTag()
                    } catch (_: Exception) {
                        Locale.getDefault().toLanguageTag()
                    }

                    isInitialized = true
                    _state.update {
                        it.copy(
                            readiness = TtsReadiness.READY,
                            engineName = defaultEngine,
                            activeLocale = activeLocale,
                            lastError = null,
                        )
                    }
                    logRepository.info(
                        LogCategory.TTS,
                        "TextToSpeech engine ready",
                        "engine=$defaultEngine, locale=$activeLocale",
                    )
                } else {
                    isInitialized = false
                    _state.update {
                        it.copy(
                            readiness = TtsReadiness.UNAVAILABLE,
                            isSpeaking = false,
                            lastError = "System TextToSpeech initialization failed (status=$status)",
                        )
                    }
                    logRepository.warn(
                        LogCategory.TTS,
                        "TextToSpeech unavailable",
                        "initStatus=$status",
                    )
                }
            }
        } catch (e: Exception) {
            markError("Failed to bind TextToSpeech: ${e.message ?: e::class.simpleName}")
        }
    }

    fun updateSpeechRate(rate: Float) {
        _state.update { it.copy(speechRate = rate.coerceIn(0.5f, 2.0f)) }
    }

    fun updatePitch(pitch: Float) {
        _state.update { it.copy(pitch = pitch.coerceIn(0.5f, 1.5f)) }
    }

    fun speak(
        text: String,
        rate: Float = _state.value.speechRate,
        pitch: Float = _state.value.pitch,
    ): TtsSpeakResult {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            return TtsSpeakResult.Error("INVALID_PAYLOAD", "Speech text must not be empty")
        }
        val instance = tts
        if (!isInitialized || instance == null || _state.value.readiness != TtsReadiness.READY) {
            val message = _state.value.lastError ?: "TextToSpeech engine is not ready yet"
            logRepository.warn(LogCategory.TTS, "Speak rejected: engine not ready", message)
            return TtsSpeakResult.Error("TTS_UNAVAILABLE", message)
        }

        val clampedRate = rate.coerceIn(0.5f, 2.0f)
        val clampedPitch = pitch.coerceIn(0.5f, 1.5f)
        val utteranceId = "nexa-tts-${UUID.randomUUID()}"

        return try {
            instance.setSpeechRate(clampedRate)
            instance.setPitch(clampedPitch)
            val params = Bundle()
            val queueResult = instance.speak(cleaned, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            if (queueResult == TextToSpeech.SUCCESS) {
                _state.update {
                    it.copy(
                        isSpeaking = true,
                        speechRate = clampedRate,
                        pitch = clampedPitch,
                        lastSpokenText = cleaned,
                        lastError = null,
                    )
                }
                logRepository.info(
                    LogCategory.TTS,
                    "Started speaking (${cleaned.length} chars)",
                    "rate=$clampedRate, pitch=$clampedPitch, id=$utteranceId",
                )
                TtsSpeakResult.Started(utteranceId)
            } else {
                val msg = "TextToSpeech rejected speak request (result=$queueResult)"
                _state.update { it.copy(isSpeaking = false, lastError = msg) }
                logRepository.error(LogCategory.TTS, msg)
                TtsSpeakResult.Error("TTS_QUEUE_FAILED", msg)
            }
        } catch (e: Exception) {
            val msg = e.message ?: "Unexpected TextToSpeech error"
            _state.update { it.copy(isSpeaking = false, lastError = msg) }
            logRepository.error(LogCategory.TTS, "TTS speak exception", msg)
            TtsSpeakResult.Error("TTS_ERROR", msg)
        }
    }

    fun stop() {
        try {
            tts?.stop()
            _state.update { it.copy(isSpeaking = false) }
            logRepository.info(LogCategory.TTS, "TextToSpeech stopped")
        } catch (e: Exception) {
            logRepository.warn(LogCategory.TTS, "Error stopping TTS", e.message)
        }
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
            // Safe teardown
        } finally {
            tts = null
            isInitialized = false
            _state.update { it.copy(isSpeaking = false, readiness = TtsReadiness.INITIALIZING) }
        }
    }

    private fun markError(message: String) {
        isInitialized = false
        _state.update { it.copy(readiness = TtsReadiness.ERROR, isSpeaking = false, lastError = message) }
        logRepository.error(LogCategory.TTS, message)
    }

    private fun mapErrorCode(errorCode: Int): String = when (errorCode) {
        TextToSpeech.ERROR_INVALID_REQUEST -> "Invalid request"
        TextToSpeech.ERROR_NETWORK -> "Network error"
        TextToSpeech.ERROR_NETWORK_TIMEOUT -> "Network timeout"
        TextToSpeech.ERROR_NOT_INSTALLED_YET -> "Voice data not installed"
        TextToSpeech.ERROR_OUTPUT -> "Output device error"
        TextToSpeech.ERROR_SERVICE -> "TTS service error"
        TextToSpeech.ERROR_SYNTHESIS -> "Speech synthesis failed"
        else -> "Unknown TTS error ($errorCode)"
    }
}
