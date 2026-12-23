package com.museai.assistant.data.model

import kotlinx.serialization.Serializable

enum class AssistantOrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

@Serializable
data class ChatMessage(
    val id: String,
    val role: String, // "user" | "assistant" | "system"
    val content: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val actionBadge: String? = null
)

@Serializable
data class MuseSettings(
    val backendUrl: String = "https://muse-ai-backend-l67q.onrender.com",
    val clientToken: String = "",
    val preferredLanguage: String = "auto", // auto | hi-IN | en-IN | en-US
    val wakeWordEnabled: Boolean = false,
    val memoryEnabled: Boolean = true,
    val darkTheme: Boolean = true,
    val voicePitch: Float = 1.05f,
    val voiceRate: Float = 1.0f,
    val wakeSensitivity: Float = 0.65f,
    val userName: String = "friend"
)

@Serializable
data class DeviceActionPayload(
    val type: String = "android_action", // "android_action" | "accessibility_action"
    val actionType: String? = null,
    val operation: String? = null,
    val target: String? = null,
    val targetText: String? = null,
    val text: String? = null,
    val inputText: String? = null,
    val value: Double? = null,
    val extra: Double? = null,
    val requiresConfirmation: Boolean = false
)

data class PendingConfirmation(
    val title: String,
    val description: String,
    val action: DeviceActionPayload
)

data class ActionResult(
    val success: Boolean,
    val summary: String,
    val requiresPermission: String? = null
)
