package com.museai.assistant.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Natural bilingual (Hindi / English / Hinglish) TextToSpeech engine with
 * preferred female voice selection and instant barge-in interruption support.
 */
class MuseTtsManager(context: Context) {
    private var tts: TextToSpeech? = null
    private var isReady = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            isReady = (status == TextToSpeech.SUCCESS)
            if (isReady) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }
                })
                selectBestVoice(Locale("hi", "IN"))
            }
        }
    }

    fun speak(
        text: String,
        pitch: Float = 1.05f,
        rate: Float = 1.0f,
        interrupt: Boolean = true
    ) {
        if (!isReady || text.isBlank()) return
        // Strip markdown so TTS does not read symbols aloud.
        val cleanText = text
            .replace(Regex("[*_#`>]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isBlank()) return
        val hasDevanagari = cleanText.any { it in '\u0900'..'\u097F' }
        // Roman Hinglish reads most naturally with an Indian (en-IN)
        // voice; Devanagari uses Hindi (hi-IN). Both are Indian voices.
        val locale = if (hasDevanagari) Locale("hi", "IN") else Locale("en", "IN")
        selectBestVoice(locale)

        tts?.setPitch(pitch.coerceIn(0.6f, 1.5f))
        // Slightly slower than default for natural Indian Hinglish flow.
        tts?.setSpeechRate((rate * 0.95f).coerceIn(0.6f, 1.5f))

        val queueMode = if (interrupt) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts?.speak(cleanText, queueMode, null, UUID.randomUUID().toString())
    }

    /**
     * Immediately cuts off current speech for natural user barge-in.
     */
    fun stop() {
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    fun release() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
    }

    private fun selectBestVoice(targetLocale: Locale) {
        val engine = tts ?: return
        engine.language = targetLocale
        val voices = engine.voices ?: return
        val femaleHints = listOf("female", "hia", "hib", "sfg", "ene", "iog", "kor")
        val matching = voices
            .filter { it.locale.language == targetLocale.language }
            .sortedByDescending { v ->
                val name = v.name.lowercase(Locale.ROOT)
                var score = 0
                if (v.locale.country == targetLocale.country) score += 4
                if (!v.isNetworkConnectionRequired) score += 2
                if (femaleHints.any { name.contains(it) }) score += 5
                score
            }
        matching.firstOrNull()?.let { engine.voice = it }
    }
}
