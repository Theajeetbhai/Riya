package com.museai.assistant.data.remote

import com.museai.assistant.data.model.ChatRequestContext
import com.museai.assistant.data.model.ChatStreamRequest
import com.museai.assistant.data.model.DeviceActionPayload
import com.museai.assistant.data.model.MuseSettings
import com.museai.assistant.data.model.StreamEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit

/**
 * Streaming SSE client connecting MUSE AI Android to the secure backend proxy.
 * Zero OpenAI API keys are ever stored in the client APK.
 */
class MuseBrainClient {
    private val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun streamChat(
        settings: MuseSettings,
        sessionId: String,
        message: String,
        context: ChatRequestContext
    ): Flow<StreamEvent> = callbackFlow {
        val baseUrl = settings.backendUrl.trimEnd('/')
        val payload = ChatStreamRequest(
            sessionId = sessionId,
            message = message,
            context = context
        )
        val body = json.encodeToString(payload)
            .toRequestBody("application/json; charset=utf-8".toMediaType())

        val reqBuilder = Request.Builder()
            .url("$baseUrl/v1/chat/stream")
            .post(body)
            .header("Accept", "text/event-stream")

        if (settings.clientToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${settings.clientToken.trim()}")
        }

        val listener = object : EventSourceListener() {
            override fun onEvent(
                eventSource: EventSource,
                id: String?,
                type: String?,
                data: String
            ) {
                when (type) {
                    "token" -> {
                        runCatching {
                            val delta = json.parseToJsonElement(data).jsonObject["delta"]
                                ?.jsonPrimitive?.content.orEmpty()
                            if (delta.isNotEmpty()) trySend(StreamEvent.Token(delta))
                        }
                    }

                    "action" -> {
                        runCatching {
                            val action = json.decodeFromString<DeviceActionPayload>(data)
                            trySend(StreamEvent.Action(action))
                        }
                    }

                    "done" -> {
                        runCatching {
                            val obj = json.parseToJsonElement(data).jsonObject
                            val reply = obj["reply"]?.jsonPrimitive?.content.orEmpty()
                            val mode = obj["mode"]?.jsonPrimitive?.content ?: "openai"
                            trySend(StreamEvent.Done(reply = reply, mode = mode))
                        }
                        close()
                    }

                    "error" -> {
                        val msg = runCatching {
                            json.parseToJsonElement(data).jsonObject["message"]
                                ?.jsonPrimitive?.content
                        }.getOrNull() ?: "Backend stream error"
                        trySend(StreamEvent.Failure(msg))
                        close()
                    }
                }
            }

            override fun onFailure(
                eventSource: EventSource,
                t: Throwable?,
                response: Response?
            ) {
                val msg = when {
                    response != null -> "Server returned HTTP ${response.code}"
                    t != null -> t.localizedMessage ?: "Network error"
                    else -> "Connection interrupted"
                }
                trySend(StreamEvent.Failure(msg))
                close()
            }
        }

        val eventSource = EventSources.createFactory(client)
            .newEventSource(reqBuilder.build(), listener)

        awaitClose { eventSource.cancel() }
    }
}
