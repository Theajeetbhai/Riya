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
    fun parsesCallWithConfirmationRequired() {
        val result = OfflineIntentParser.parse("Call Rahul")
        assertNotNull(result)
        assertEquals("make_call", result?.action?.actionType)
        assertTrue(result?.action?.requiresConfirmation == true)
    }
}
