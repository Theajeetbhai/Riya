package com.museai.assistant.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.museai.assistant.MuseApplication
import com.museai.assistant.automation.DeviceActionExecutor
import com.museai.assistant.automation.MuseAccessibilityService
import com.museai.assistant.data.model.AssistantOrbState
import com.museai.assistant.data.model.ChatMessage
import com.museai.assistant.data.model.ChatRequestContext
import com.museai.assistant.data.model.DeviceActionPayload
import com.museai.assistant.data.model.MuseSettings
import com.museai.assistant.data.model.PendingConfirmation
import com.museai.assistant.data.model.StreamEvent
import com.museai.assistant.data.remote.MuseBrainClient
import com.museai.assistant.data.remote.OfflineIntentParser
import com.museai.assistant.service.HeyMuseForegroundService
import com.museai.assistant.voice.MuseTtsManager
import com.museai.assistant.voice.SpeechPipelineManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class MuseViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MuseApplication
    private val memoryStore = app.memoryStore
    private val brainClient = MuseBrainClient()
    private val actionExecutor = DeviceActionExecutor(application)
    private val ttsManager = MuseTtsManager(application)

    private val _settings = MutableStateFlow(memoryStore.loadSettings())
    val settings: StateFlow<MuseSettings> = _settings.asStateFlow()

    private val _messages = MutableStateFlow(
        memoryStore.loadHistory().ifEmpty {
            listOf(
                ChatMessage(
                    id = "welcome",
                    role = "assistant",
                    content = "नमस्ते! मैं Muse हूँ—आपकी पर्सनल AI असिस्टेंट। बस बोलो या टाइप करो, क्या मदद करूँ?"
                )
            )
        }
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _orbState = MutableStateFlow(AssistantOrbState.IDLE)
    val orbState: StateFlow<AssistantOrbState> = _orbState.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val speechManager = SpeechPipelineManager(
        context = application,
        onPartialText = { _partialTranscript.value = it },
        onFinalText = { finalText ->
            _partialTranscript.value = ""
            resumeWakeWordIfEnabled()
            sendMessage(finalText)
        },
        onErrorMessage = { err ->
            _partialTranscript.value = ""
            _orbState.value = AssistantOrbState.IDLE
            resumeWakeWordIfEnabled()
            appendAssistantNote(err)
        }
    )

    val audioLevel: StateFlow<Float> = speechManager.rmsLevel
    val isMicListening: StateFlow<Boolean> = speechManager.isListening

    private var streamJob: Job? = null
    private var sessionId = memoryStore.getOrCreateSessionId()

    init {
        viewModelScope.launch {
            ttsManager.isSpeaking.collect { speaking ->
                if (speaking) {
                    _orbState.value = AssistantOrbState.SPEAKING
                } else if (_orbState.value == AssistantOrbState.SPEAKING) {
                    _orbState.value = AssistantOrbState.IDLE
                }
            }
        }
    }

    fun onOrbTapped() {
        when (_orbState.value) {
            AssistantOrbState.SPEAKING -> {
                // Barge-in interruption
                ttsManager.stop()
                startVoiceInput()
            }
            AssistantOrbState.LISTENING -> {
                speechManager.stopListening()
                _orbState.value = AssistantOrbState.IDLE
            }
            AssistantOrbState.THINKING -> {
                streamJob?.cancel()
                _orbState.value = AssistantOrbState.IDLE
            }
            else -> startVoiceInput()
        }
    }

    fun onMicPermissionDenied() {
        _orbState.value = AssistantOrbState.IDLE
        appendAssistantNote(
            "Mic permission nahi mili, isliye sun nahi pa rahi. " +
            "Phone Settings > Apps > Muse AI > Permissions me Microphone Allow karo, phir mic dabao. Tab tak type karke bhej sakte ho."
        )
    }

    private fun resumeWakeWordIfEnabled() {
        if (_settings.value.wakeWordEnabled) HeyMuseForegroundService.start(app)
    }

    fun startVoiceInput() {
        val granted = ContextCompat.checkSelfPermission(
            app, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            onMicPermissionDenied()
            return
        }
        ttsManager.stop()
        // Wake-word service holds the mic with AudioRecord; pause it so the
        // speech recognizer can actually hear, resume after result/error.
        HeyMuseForegroundService.stop(app)
        _partialTranscript.value = ""
        _orbState.value = AssistantOrbState.LISTENING
        speechManager.startListening(_settings.value.preferredLanguage)
    }

    fun stopAllListeningImmediately() {
        speechManager.stopListening()
        ttsManager.stop()
        _orbState.value = AssistantOrbState.IDLE
        if (_settings.value.wakeWordEnabled) {
            toggleWakeWord(false)
        }
        HeyMuseForegroundService.stop(app)
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        ttsManager.stop()
        streamJob?.cancel()

        val userMsg = ChatMessage(id = UUID.randomUUID().toString(), role = "user", content = text)
        appendMessage(userMsg)
        _orbState.value = AssistantOrbState.THINKING

        val assistantId = UUID.randomUUID().toString()
        val placeholder = ChatMessage(id = assistantId, role = "assistant", content = "")
        appendMessage(placeholder)

        val currentSettings = _settings.value
        val accessibility = MuseAccessibilityService.instance
        val ctx = ChatRequestContext(
            userName = currentSettings.userName,
            preferredLanguage = currentSettings.preferredLanguage,
            batteryLevel = actionExecutor.getBatteryPercentage(),
            activeApp = accessibility?.activePackageName
        )

        var accumulatedReply = ""
        val collectedBadges = mutableListOf<String>()

        streamJob = viewModelScope.launch {
            brainClient.streamChat(currentSettings, sessionId, text, ctx).collect { event ->
                when (event) {
                    is StreamEvent.Token -> {
                        accumulatedReply += event.delta
                        updateMessage(assistantId, accumulatedReply, collectedBadges.joinToString(" · ").ifEmpty { null })
                    }

                    is StreamEvent.Action -> {
                        val badge = handleIncomingAction(event.action)
                        collectedBadges.add(badge)
                        updateMessage(assistantId, accumulatedReply, collectedBadges.joinToString(" · "))
                    }

                    is StreamEvent.Done -> {
                        val finalContent = event.reply.ifBlank { accumulatedReply.ifBlank { "Done!" } }
                        updateMessage(
                            assistantId,
                            finalContent,
                            collectedBadges.joinToString(" · ").ifEmpty { null }
                        )
                        memoryStore.saveHistory(_messages.value)
                        _orbState.value = AssistantOrbState.IDLE
                        ttsManager.speak(
                            finalContent,
                            pitch = currentSettings.voicePitch,
                            rate = currentSettings.voiceRate
                        )
                    }

                    is StreamEvent.Failure -> {
                        // Backend unreachable: answer offline in Hindi/Hinglish
                        // instead of showing a raw connection error.
                        val offline = OfflineIntentParser.parse(text)
                        val reply = offline?.spokenReply ?: OfflineIntentParser.fallbackReply(text)
                        val badge = if (offline != null && offline.action.actionType != "none") {
                            "Offline · ${handleIncomingAction(offline.action)}"
                        } else "Offline"
                        updateMessage(assistantId, reply, badge)
                        memoryStore.saveHistory(_messages.value)
                        _orbState.value = AssistantOrbState.IDLE
                        ttsManager.speak(
                            reply,
                            pitch = currentSettings.voicePitch,
                            rate = currentSettings.voiceRate
                        )
                    }
                }
            }
        }
    }

    private fun handleIncomingAction(action: DeviceActionPayload): String {
        if (action.requiresConfirmation) {
            val label = action.actionType ?: action.operation ?: "Action"
            _pendingConfirmation.value = PendingConfirmation(
                title = "Confirm $label",
                description = "MUSE AI wants to perform '$label'${action.target?.let { " on $it" }.orEmpty()}${action.text?.let { ": \"$it\"" }.orEmpty()}. Proceed?",
                action = action
            )
            return "Awaiting confirmation"
        }
        val res = actionExecutor.execute(action)
        return res.summary.lines().firstOrNull() ?: if (res.success) "Done" else "Failed"
    }

    fun confirmPendingAction() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        val res = actionExecutor.execute(pending.action)
        appendAssistantNote(res.summary)
        ttsManager.speak(res.summary, pitch = _settings.value.voicePitch, rate = _settings.value.voiceRate)
    }

    fun dismissPendingAction() {
        _pendingConfirmation.value = null
        appendAssistantNote("Action cancelled.")
    }

    fun updateSettings(transform: (MuseSettings) -> MuseSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        memoryStore.saveSettings(updated)
    }

    fun toggleWakeWord(enabled: Boolean) {
        updateSettings { it.copy(wakeWordEnabled = enabled) }
        if (enabled) HeyMuseForegroundService.start(app) else HeyMuseForegroundService.stop(app)
    }

    fun clearAllMemory() {
        memoryStore.clearHistory()
        sessionId = memoryStore.resetSessionId()
        _messages.value = listOf(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                role = "assistant",
                content = "Encrypted conversation memory cleared."
            )
        )
    }

    private fun appendMessage(msg: ChatMessage) {
        _messages.update { it + msg }
    }

    private fun appendAssistantNote(text: String) {
        appendMessage(ChatMessage(id = UUID.randomUUID().toString(), role = "assistant", content = text))
        memoryStore.saveHistory(_messages.value)
    }

    private fun updateMessage(id: String, content: String, badge: String?) {
        _messages.update { list ->
            list.map { if (it.id == id) it.copy(content = content, actionBadge = badge) else it }
        }
    }

    override fun onCleared() {
        streamJob?.cancel()
        speechManager.stopListening()
        ttsManager.release()
        super.onCleared()
    }
}
