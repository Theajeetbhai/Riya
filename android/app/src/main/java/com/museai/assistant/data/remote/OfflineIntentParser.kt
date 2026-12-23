package com.museai.assistant.data.remote

import com.museai.assistant.data.model.DeviceActionPayload
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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


        // --- Offline conversation replies (no backend needed) ---
        fun replyOnly(hi: String, en: String) = OfflineParseResult(
            spokenReply = if (isHindi) hi else en,
            action = DeviceActionPayload(actionType = "none")
        )
        val lower = text.lowercase()
        if (Regex("(kya kya kar sakti|kya kar sakti|tum kya|aap kya|what can you do|your features|क्या कर सकती|क्या-क्या)").containsMatchIn(lower)) {
            return replyOnly(
                "Main offline me torch, volume, battery check, app kholna aur call confirm kar sakti hun. Backend online ho to sawalon ke jawab, mausam aur search bhi karungi. Boliye, kya karun?",
                "Offline I can control the torch and volume, check battery, open apps and confirm calls. With the backend online I can also answer questions, weather and search.")
        }
        if (Regex("(tum kaun|aap kaun|tumhara naam|your name|who are you|कौन हो|नाम क्या)").containsMatchIn(lower)) {
            return replyOnly("Main Muse hun, aapki personal AI assistant. Hindi, Hinglish aur English me baat kar sakti hun.",
                "I am Muse, your personal AI assistant.")
        }
        if (Regex("^(hi|hello|hey|namaste|namaskar|नमस्ते|हैलो)\\b").containsMatchIn(lower)) {
            return replyOnly("Namaste! Kaise ho? Boliye, kya madad karun?", "Hello! How can I help you?")
        }
        if (Regex("(kaise ho|kaisi ho|how are you|कैसे हो|कैसी हो)").containsMatchIn(lower)) {
            return replyOnly("Main theek hun, dhanyavaad! Aap batao, kya kaam hai?", "I am doing well, thank you! How can I help?")
        }
        if (Regex("(time|samay|baje|समय|बजे)").containsMatchIn(lower) && Regex("(kitna|kya|what|current)").containsMatchIn(lower)) {
            val t = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            return replyOnly("Abhi samay $t hai.", "The time is $t.")
        }
        if (Regex("(date|tarikh|aaj ka din|तारीख|आज का दिन)").containsMatchIn(lower)) {
            val d = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())
            return replyOnly("Aaj $d hai.", "Today is $d.")
        }
        if (Regex("(dhanyavaad|shukriya|thank|धन्यवाद|शुक्रिया)").containsMatchIn(lower)) {
            return replyOnly("Koi baat nahi, khushi hui madad karke!", "You are welcome!")
        }
        if (Regex("^(bye|alvida|goodbye|अलविदा)\\b").containsMatchIn(lower)) {
            return replyOnly("Alvida! Dhyaan rakhna, phir baat karenge.", "Goodbye! Take care.")
        }
        // Simple offline maths: "25 + 17", "kitna hota hai 9 guna 8"
        val math = Regex("(-?\\d+(?:\\.\\d+)?)\\s*(\\+|-|\\*|x|guna|गुणा|/|bhaag|भाग)\\s*(-?\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE).find(lower)
        if (math != null) {
            val a = math.groupValues[1].toDouble(); val b = math.groupValues[3].toDouble()
            val op = math.groupValues[2]
            if (!(op in listOf("/", "bhaag", "भाग") && b == 0.0)) {
                val r = when (op) { "+" -> a + b; "-" -> a - b; "*", "x", "guna", "गुणा" -> a * b; else -> a / b }
                val rs = if (r % 1.0 == 0.0) r.toLong().toString() else String.format(Locale.US, "%.2f", r)
                return replyOnly("Jawab hai $rs.", "The answer is $rs.")
            }
        }
        if (Regex("(weather|mausam|मौसम)").containsMatchIn(lower)) {
            return replyOnly("Mausam ke liye backend/internet chahiye, abhi offline hun. Backend online hote hi bata dungi.",
                "Weather needs the backend/internet, which is offline right now.")
        }

        return null
    }

    /** Friendly Hindi/Hinglish reply when backend is unreachable and no command matched. */
    fun fallbackReply(rawInput: String): String {
        val text = rawInput.trim()
        val isHindi = text.any { it in '\u0900'..'\u097F' } ||
            Regex("\\b(kya|kaise|karo|batao|hai|ho|mera|mujhe|tum|aap)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
        return if (isHindi) {
            "Abhi backend online nahi hai, isliye is sawal ka pura jawab nahi de pa rahi. " +
            "Offline me main torch, volume, battery, app kholna, time aur hisaab kar sakti hun — inme se kuch boliye, ya backend online karke phir poochhiye."
        } else {
            "The backend is offline right now, so I cannot answer that fully. " +
            "Offline I can handle torch, volume, battery, opening apps, time and maths."
        }
    }
}
