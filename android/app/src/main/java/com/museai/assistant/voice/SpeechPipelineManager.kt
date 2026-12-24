package com.museai.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wraps Android's native SpeechRecognizer with streaming partial results,
 * Hindi/Hinglish/English language selection, and normalized RMS amplitude for UI waveforms.
 */
class SpeechPipelineManager(
    private val context: Context,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onErrorMessage: (String) -> Unit
) {
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private var recognizer: SpeechRecognizer? = null
    // Language fallback chain for recognizer server/language errors
    // (e.g. error 11 = speech server disconnected, often the hi-IN pack).
    private var languageAttempts: List<String?> = emptyList()
    private var attemptIndex = 0

    fun startListening(languageTag: String = "auto") {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onErrorMessage("Is phone par speech recognition available nahi hai. Type karke bhej dijiye.")
            return
        }
        val first = if (languageTag == "auto") "hi-IN" else languageTag
        // Try requested language, then English (India), then device default.
        languageAttempts = listOf(first, "en-IN", null).distinct()
        attemptIndex = 0
        startAttempt()
    }

    private fun startAttempt() {
        stopRecognizerOnly()
        val locale = languageAttempts.getOrNull(attemptIndex)
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _rmsLevel.value = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _isListening.value = false
                _rmsLevel.value = 0f
            }

            override fun onError(error: Int) {
                _isListening.value = false
                _rmsLevel.value = 0f
                // Server/language errors (11 = server disconnected,
                // 12/13 = language unsupported/unavailable, 4/5/8 similar):
                // silently retry with the next language instead of failing.
                val retryable = error in intArrayOf(
                    SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                    SpeechRecognizer.ERROR_SERVER,
                    SpeechRecognizer.ERROR_CLIENT,
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                )
                if (retryable && attemptIndex < languageAttempts.lastIndex) {
                    attemptIndex++
                    startAttempt()
                    return
                }
                val message = when (error) {
                    SpeechRecognizer.ERROR_AUDIO ->
                        "Mic se awaz nahi aa rahi. Mic permission check karke phir try karo, ya type kar do."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Speech ke liye internet nahi mil raha. Connection check karo, ya type karke bhej do."
                    SpeechRecognizer.ERROR_NO_MATCH ->
                        "Samajh nahi aaya, phir se bolo ya type kar do."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "Mic permission chahiye. Settings me Muse AI ko mic allow karo."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        "Kuch suna nahi. Mic dabakar phir bolo."
                    SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                        "Voice pehchan abhi kaam nahi kar rahi (language/server dikkat). Thodi der baad try karo, abhi type karke bhej do."
                    else -> "Voice me dikkat aayi, phir try karo ya type kar do."
                }
                onErrorMessage(message)
            }

            override fun onResults(results: Bundle?) {
                _isListening.value = false
                _rmsLevel.value = 0f
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!text.isNullOrEmpty()) {
                    onFinalText(text)
                } else {
                    onErrorMessage("Samajh nahi aaya, phir se bolo ya type kar do.")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!text.isNullOrEmpty()) {
                    onPartialText(text)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            if (locale != null) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale)
            }
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // Give the user time to start/finish speaking before timing out.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 3000)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { sr.startListening(intent) }
            .onFailure {
                if (attemptIndex < languageAttempts.lastIndex) {
                    attemptIndex++
                    startAttempt()
                } else {
                    onErrorMessage("Voice shuru nahi ho paayi, type karke bhej do.")
                }
            }
    }

    private fun stopRecognizerOnly() {
        // Cancel + destroy the previous recognizer so a new attempt can
        // start cleanly. (Previously this called itself recursively,
        // causing a StackOverflowError crash on every mic tap.)
        val old = recognizer
        recognizer = null
        if (old != null) {
            runCatching { old.cancel() }
            runCatching { old.destroy() }
        }
    }

    fun stopListening() {
        _isListening.value = false
        _rmsLevel.value = 0f
        stopRecognizerOnly()
    }
}
