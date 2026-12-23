package com.museai.assistant.data.remote

import com.museai.assistant.data.model.DeviceActionPayload

data class OfflineParseResult(
    val spokenReply: String,
    val action: DeviceActionPayload
)

/**
 * Local offline command parser supporting Hindi, Hinglish, and English voice commands
 * when the device has no internet connection or the backend is unreachable.
 */
object OfflineIntentParser {

    private val appAliases = listOf(
        Regex("\\b(youtube|यूट्यूब)\\b", RegexOption.IGNORE_CASE) to "YouTube",
        Regex("\\b(instagram|इंस्टाग्राम|insta)\\b", RegexOption.IGNORE_CASE) to "Instagram",
        Regex("\\b(whatsapp|व्हाट्सएप|वॉट्सएप)\\b", RegexOption.IGNORE_CASE) to "WhatsApp",
        Regex("\\b(settings|सेटिंग्स|सेटिंग)\\b", RegexOption.IGNORE_CASE) to "Settings",
        Regex("\\b(camera|कैमरा)\\b", RegexOption.IGNORE_CASE) to "Camera",
        Regex("\\b(chrome|क्रोम)\\b", RegexOption.IGNORE_CASE) to "Chrome",
        Regex("\\b(maps|मैप्स)\\b", RegexOption.IGNORE_CASE) to "Maps"
    )

    fun parse(rawInput: String): OfflineParseResult? {
        val text = rawInput.trim()
        if (text.isEmpty()) return null
        val isHindi = text.any { it in '\u0900'..'\u097F' } ||
            Regex("\\b(kholo|karo|batao|band|chalu|awaz|batti|kitni)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(text)

        // Flashlight
        if (Regex("\\b(flashlight|torch|फ्लैशलाइट|टॉर्च)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            val turnOff = Regex("\\b(off|band|बंद|close)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
            return OfflineParseResult(
                spokenReply = if (turnOff) {
                    if (isHindi) "ठीक है, टॉर्च बंद कर रही हूँ।" else "Turning off the flashlight."
                } else {
                    if (isHindi) "जी, टॉर्च ऑन कर रही हूँ।" else "Turning on the flashlight."
                },
                action = DeviceActionPayload(
                    actionType = if (turnOff) "flashlight_off" else "flashlight_on"
                )
            )
        }

        // Volume
        if (Regex("\\b(volume|awaz|आवाज़|sound)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            val down = Regex("\\b(down|kam|low|decrease|कम|धीमा)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
            return OfflineParseResult(
                spokenReply = if (down) {
                    if (isHindi) "आवाज़ कम कर रही हूँ।" else "Lowering the volume."
                } else {
                    if (isHindi) "आवाज़ बढ़ा रही हूँ।" else "Turning the volume up."
                },
                action = DeviceActionPayload(
                    actionType = if (down) "volume_down" else "volume_up"
                )
            )
        }

        // Battery
        if (Regex("\\b(battery|बैटरी|charge)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            return OfflineParseResult(
                spokenReply = if (isHindi) "बैटरी चेक कर रही हूँ।" else "Checking your battery level.",
                action = DeviceActionPayload(actionType = "check_battery")
            )
        }

        // Media playback
        if (Regex("\\b(pause|play|music|गाना|रोको|चलाओ)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) &&
            !Regex("\\b(youtube|instagram)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
        ) {
            return OfflineParseResult(
                spokenReply = if (isHindi) "मीडिया प्ले/पॉज़ कर रही हूँ।" else "Toggling media playback.",
                action = DeviceActionPayload(actionType = "media_play_pause")
            )
        }

        // Open apps
        if (Regex("\\b(open|kholo|launch|start|खोलो|खोल)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            for ((regex, appName) in appAliases) {
                if (regex.containsMatchIn(text)) {
                    val isSettings = appName == "Settings"
                    return OfflineParseResult(
                        spokenReply = if (isHindi) "$appName खोल रही हूँ।" else "Opening $appName.",
                        action = DeviceActionPayload(
                            actionType = if (isSettings) "open_settings" else "open_app",
                            target = appName
                        )
                    )
                }
            }
        }

        // Call (always requires confirmation)
        val callRegex = Regex("\\b(?:call|कॉल)\\s+([A-Za-z\\u0900-\\u097F\\s]{2,30})", RegexOption.IGNORE_CASE)
        callRegex.find(text)?.let { match ->
            val target = match.groupValues[1].trim()
            return OfflineParseResult(
                spokenReply = if (isHindi) {
                    "क्या मैं $target को कॉल लगाऊँ? कृपया कन्फर्म करें।"
                } else {
                    "Should I call $target? Please confirm."
                },
                action = DeviceActionPayload(
                    actionType = "make_call",
                    target = target,
                    requiresConfirmation = true
                )
            )
        }

        return null
    }
}
