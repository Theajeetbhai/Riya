import { evaluateMathExpression } from "../tools/calculatorTool.mjs";
import { fetchWeather } from "../tools/weatherTool.mjs";

const APP_ALIASES = [
  { regex: /\b(youtube|यूट्यूब)\b/i, target: "YouTube" },
  { regex: /\b(instagram|इंस्टाग्राम|insta)\b/i, target: "Instagram" },
  { regex: /\b(whatsapp|व्हाट्सएप|वॉट्सएप)\b/i, target: "WhatsApp" },
  { regex: /\b(settings|सेटिंग्स|सेटिंग)\b/i, target: "Settings" },
  { regex: /\b(camera|कैमरा)\b/i, target: "Camera" },
  { regex: /\b(chrome|क्रोम)\b/i, target: "Chrome" },
  { regex: /\b(maps|मैप्स)\b/i, target: "Maps" },
];

function detectHindiOrHinglish(text) {
  if (/[\u0900-\u097F]/.test(text)) return "hi";
  if (/\b(karo|kholo|batao|mera|meri|chalu|band|kitna|kya|kaise|bhai|yaar|hain|hai|please)\b/i.test(text)) {
    return "hinglish";
  }
  return "en";
}

/**
 * Provides genuine tool-backed fallback responses in Hindi, Hinglish, or English
 * when OPENAI_API_KEY is not configured or the upstream LLM is temporarily unavailable.
 */
export async function runOfflineFallback({ message, context = {}, fetchImpl = fetch }) {
  const text = (message || "").trim();
  const lang = detectHindiOrHinglish(text);
  const actions = [];

  // Flashlight
  if (/\b(flashlight|torch|फ्लैशलाइट|टॉर्च)\b/i.test(text)) {
    const turnOff = /\b(off|band|बंद|close)\b/i.test(text);
    const actionType = turnOff ? "flashlight_off" : "flashlight_on";
    actions.push({ type: "android_action", actionType, requiresConfirmation: false });
    return {
      reply: turnOff
        ? lang === "en"
          ? "Turning off the flashlight."
          : "ठीक है, टॉर्च बंद कर रही हूँ।"
        : lang === "en"
          ? "Turning on the flashlight."
          : "जी, फ्लैशलाइट ऑन कर रही हूँ।",
      actions,
      mode: "fallback",
    };
  }

  // Volume control
  if (/\b(volume|awaz|आवाज़|साउंड|sound)\b/i.test(text)) {
    const isDown = /\b(down|kam|low|decrease|कम|धीमा)\b/i.test(text);
    const actionType = isDown ? "volume_down" : "volume_up";
    actions.push({ type: "android_action", actionType, requiresConfirmation: false });
    return {
      reply: isDown
        ? lang === "en"
          ? "Lowering the volume."
          : "आवाज़ कम कर रही हूँ।"
        : lang === "en"
          ? "Turning the volume up."
          : "आवाज़ बढ़ा रही हूँ।",
      actions,
      mode: "fallback",
    };
  }

  // Battery
  if (/\b(battery|बैटरी|charge)\b/i.test(text)) {
    actions.push({ type: "android_action", actionType: "check_battery", requiresConfirmation: false });
    const level = context.batteryLevel;
    return {
      reply:
        level !== null && level !== undefined
          ? lang === "en"
            ? `Your battery is currently at ${level}%.`
            : `आपके फोन की बैटरी अभी ${level}% है।`
          : lang === "en"
            ? "Checking your battery level now."
            : "अभी बैटरी स्टेटस चेक कर रही हूँ।",
      actions,
      mode: "fallback",
    };
  }

  // Open apps / settings
  if (/\b(open|kholo|launch|start|खोलो|खोल|चलाओ)\b/i.test(text)) {
    for (const app of APP_ALIASES) {
      if (app.regex.test(text)) {
        const isSettings = app.target === "Settings";
        actions.push({
          type: "android_action",
          actionType: isSettings ? "open_settings" : "open_app",
          target: app.target,
          requiresConfirmation: false,
        });
        return {
          reply:
            lang === "en"
              ? `Opening ${app.target}.`
              : `${app.target} खोल रही हूँ।`,
          actions,
          mode: "fallback",
        };
      }
    }
  }

  // Weather
  const weatherMatch = text.match(/(?:weather|मौसम)\s+(?:in|of|at|का|में)?\s*([A-Za-z\u0900-\u097F\s]{2,30})/i);
  if (weatherMatch) {
    const city = weatherMatch[1].trim();
    try {
      const w = await fetchWeather(city, fetchImpl);
      if (w.found) {
        return {
          reply:
            lang === "en"
              ? `Right now in ${w.location}, it's ${w.temperatureC}°C (${w.condition}) with ${w.humidityPercent}% humidity.`
              : `${w.location} में अभी तापमान ${w.temperatureC}°C है और मौसम ${w.condition} है।`,
          actions,
          mode: "fallback",
        };
      }
    } catch {
      // Fall through cleanly
    }
  }

  // Math calculation
  const mathCandidate = text.replace(/^(calculate|solve|what is|कितना होगा|हिसाब)\s*/i, "").trim();
  if (/^[0-9+\-*/%^().\s×÷]+$/.test(mathCandidate) && /\d/.test(mathCandidate)) {
    try {
      const calc = evaluateMathExpression(mathCandidate);
      return {
        reply:
          lang === "en"
            ? `${calc.expression} equals ${calc.result}.`
            : `${calc.expression} का जवाब ${calc.result} है।`,
        actions,
        mode: "fallback",
      };
    } catch {
      // Fall through cleanly
    }
  }

  // Calls (always require confirmation)
  const callMatch = text.match(/\b(?:call|कॉल)\s+([A-Za-z\u0900-\u097F\s]{2,30})/i);
  if (callMatch) {
    const target = callMatch[1].trim();
    actions.push({
      type: "android_action",
      actionType: "make_call",
      target,
      requiresConfirmation: true,
    });
    return {
      reply:
        lang === "en"
          ? `Should I call ${target}? Please confirm.`
          : `क्या मैं ${target} को कॉल लगाऊँ? कृपया कन्फर्म करें।`,
      actions,
      mode: "fallback",
    };
  }

  return {
    reply:
      lang === "en"
        ? "I'm running in local fallback mode right now because the OpenAI API key isn't configured on the backend yet. I can still open apps, control flashlight or volume, check battery, do math, or check weather—or add OPENAI_API_KEY in backend/.env for full AI conversation."
        : "मैं अभी लोकल मोड में हूँ क्योंकि सर्वर पर OpenAI API की सेट नहीं की गई है। फिर भी मैं ऐप्स खोल सकती हूँ, टॉर्च, वॉल्यूम, बैटरी, मौसम या हिसाब में मदद कर सकती हूँ—पूरी AI बातचीत के लिए `backend/.env` में `OPENAI_API_KEY` जोड़ें।",
    actions,
    mode: "fallback",
  };
}
