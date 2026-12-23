package com.museai.assistant.data.model

import kotlinx.serialization.Serializable

@Serializable
data class ChatRequestContext(
    val userName: String = "friend",
    val preferredLanguage: String = "auto",
    val batteryLevel: Int? = null,
    val activeApp: String? = null,
    val screenSummary: String? = null
)

@Serializable
data class ChatStreamRequest(
    val sessionId: String,
    val message: String,
    val context: ChatRequestContext = ChatRequestContext(),
    val preferences: Map<String, String> = emptyMap()
)

sealed interface StreamEvent {
    data class Token(val delta: String) : StreamEvent
    data class Action(val action: DeviceActionPayload) : StreamEvent
    data class Done(val reply: String, val mode: String) : StreamEvent
    data class Failure(val message: String) : StreamEvent
}
