package com.museai.assistant

import com.museai.assistant.data.remote.OfflineIntentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineIntentParserTest {
    @Test
    fun parsesHinglishOpenAppCommand() {
        val result = OfflineIntentParser.parse("YouTube kholo")
        assertNotNull(result)
        assertEquals("open_app", result?.action?.actionType)
        assertEquals("YouTube", result?.action?.target)
    }

    @Test
    fun answersCapabilitiesOfflineInHinglish() {
        val result = OfflineIntentParser.parse("tum kya kya kar sakti ho")
        assertNotNull(result)
        assertEquals("none", result?.action?.actionType)
        assertTrue(result?.spokenReply?.contains("offline", ignoreCase = true) == true)
    }

    @Test
    fun answersSimpleMathsOffline() {
        val result = OfflineIntentParser.parse("25 + 17 kitna hota hai")
        assertNotNull(result)
        assertTrue(result?.spokenReply?.contains("42") == true)
    }

    @Test
    fun fallbackReplyIsFriendlyHinglish() {
        val reply = OfflineIntentParser.fallbackReply("mujhe kuch batao")
        assertTrue(reply.contains("backend", ignoreCase = true))
        assertTrue(!reply.contains("127.0.0.1"))
    }

    @Test
    fun parsesCallWithConfirmationRequired() {
        val result = OfflineIntentParser.parse("Call Rahul")
        assertNotNull(result)
        assertEquals("make_call", result?.action?.actionType)
        assertTrue(result?.action?.requiresConfirmation == true)
    }
}
