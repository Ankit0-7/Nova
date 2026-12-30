package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.local.VoiceLocaleOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "NovaVoice"

data class VoiceUiState(
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val speakingMessageId: String? = null,
    val ttsReady: Boolean = false,
    val lastError: String? = null,
)

class NovaVoiceController(context: Context) {
    private val appContext = context.applicationContext

    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                val ready = status == TextToSpeech.SUCCESS
                _state.value = _state.value.copy(ttsReady = ready)
                if (ready) {
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _state.value = _state.value.copy(speakingMessageId = utteranceId)
                        }

                        override fun onDone(utteranceId: String?) {
                            if (_state.value.speakingMessageId == utteranceId) {
                                _state.value = _state.value.copy(speakingMessageId = null)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (_state.value.speakingMessageId == utteranceId) {
                                _state.value = _state.value.copy(speakingMessageId = null)
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            if (_state.value.speakingMessageId == utteranceId) {
                                _state.value = _state.value.copy(speakingMessageId = null)
                            }
                        }
                    })
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
        }
    }

    fun isRecognitionAvailable(): Boolean =
        try {
            SpeechRecognizer.isRecognitionAvailable(appContext)
        } catch (e: Exception) {
            Log.e(TAG, "SpeechRecognizer check failed", e)
            false
        }

    fun speak(
        messageId: String,
        rawText: String,
        localeOption: VoiceLocaleOption,
        speechRate: Float,
    ) {
        val engine = tts ?: run {
            _state.value = _state.value.copy(lastError = "Text-to-speech is not ready on this device.")
            return
        }
        if (!_state.value.ttsReady) {
            _state.value = _state.value.copy(lastError = "Voice engine is still starting. Try again in a moment.")
            return
        }

        // Toggle off if the same message is already speaking
        if (_state.value.speakingMessageId == messageId) {
            stopSpeaking()
            return
        }

        val cleanText = stripMarkdownForSpeech(rawText)
        if (cleanText.isBlank()) return

        val resolvedLocale = resolveLocale(cleanText, localeOption)
        try {
            val langResult = engine.setLanguage(resolvedLocale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.ENGLISH)
            }
            engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.8f))
            _state.value = _state.value.copy(speakingMessageId = messageId, lastError = null)
            engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, messageId)
        } catch (e: Exception) {
            Log.e(TAG, "TTS speak failed", e)
            _state.value = _state.value.copy(
                speakingMessageId = null,
                lastError = "Could not read message aloud.",
            )
        }
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "TTS stop failed", e)
        }
        _state.value = _state.value.copy(speakingMessageId = null)
    }

    fun startListening(
        localeOption: VoiceLocaleOption,
        onResult: (String) -> Unit,
    ) {
        if (!isRecognitionAvailable()) {
            _state.value = _state.value.copy(
                isListening = false,
                lastError = "Voice recognition is not available on this device.",
            )
            return
        }

        stopSpeaking()
        stopListening()

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = _state.value.copy(
                        isListening = true,
                        partialTranscript = "",
                        lastError = null,
                    )
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    _state.value = _state.value.copy(isListening = false)
                }

                override fun onError(error: Int) {
                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap mic to try again."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap mic to try again."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network needed for voice recognition on this device."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                        else -> "Voice input stopped. Please try again."
                    }
                    _state.value = _state.value.copy(
                        isListening = false,
                        partialTranscript = "",
                        lastError = message,
                    )
                    cleanupRecognizer()
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                        .trim()
                    _state.value = _state.value.copy(
                        isListening = false,
                        partialTranscript = "",
                    )
                    cleanupRecognizer()
                    if (spoken.isNotEmpty()) {
                        onResult(spoken)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    _state.value = _state.value.copy(partialTranscript = partial)
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                val tag = localeOption.bcp47Tag.ifBlank { Locale.getDefault().toLanguageTag() }
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to NOVA…")
            }
            _state.value = _state.value.copy(isListening = true, partialTranscript = "", lastError = null)
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            _state.value = _state.value.copy(
                isListening = false,
                lastError = "Unable to start microphone input.",
            )
            cleanupRecognizer()
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (e: Exception) {
            Log.w(TAG, "stopListening error", e)
        }
        cleanupRecognizer()
        _state.value = _state.value.copy(isListening = false, partialTranscript = "")
    }

    fun clearError() {
        _state.value = _state.value.copy(lastError = null)
    }

    fun release() {
        stopListening()
        stopSpeaking()
        try {
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "TTS shutdown error", e)
        }
        tts = null
    }

    private fun cleanupRecognizer() {
        try {
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Recognizer destroy error", e)
        }
        speechRecognizer = null
    }

    private fun resolveLocale(text: String, option: VoiceLocaleOption): Locale {
        if (option != VoiceLocaleOption.AUTO && option.bcp47Tag.isNotBlank()) {
            return Locale.forLanguageTag(option.bcp47Tag)
        }
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        return if (hasDevanagari) {
            Locale.forLanguageTag("hi-IN")
        } else {
            Locale.forLanguageTag("en-IN")
        }
    }

    private fun stripMarkdownForSpeech(raw: String): String =
        raw
            .replace(Regex("```[\\s\\S]*?```"), " code block omitted. ")
            .replace(Regex("`([^`]*)`"), "$1")
            .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
            .replace(Regex("\\*([^*]+)\\*"), "$1")
            .replace(Regex("^#+\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("^>\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
