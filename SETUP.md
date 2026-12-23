# MUSE AI — Setup & Build Guide

## 1. Backend Setup (OpenAI Proxy)

```bash
cd backend
cp .env.example .env
# Edit .env and add your OPENAI_API_KEY (and optional MUSE_CLIENT_TOKEN)
pnpm start
```

Run automated tests:

```bash
cd backend
pnpm test
```

Default endpoints:
- `GET /health` — Server status & whether OpenAI API key is configured
- `POST /v1/chat/stream` — SSE streaming chat + tool calls (`execute_android_action`, `inspect_or_act_on_screen`, `get_weather`, `web_search`, `calculate`)
- `GET /v1/tools/weather?city=Delhi` — Live weather via Open-Meteo
- `GET /v1/tools/search?q=India` — Web research via DuckDuckGo / Wikipedia
- `POST /v1/tools/calculate` — Safe arithmetic evaluation
- `DELETE /v1/sessions/:id` — Clear conversation history on server

Without `OPENAI_API_KEY`, the backend automatically runs in Hindi/Hinglish/English fallback mode so device commands, math, and weather still work.

## 2. Android Build (Android Studio)

1. Open `muse-ai/android` in **Android Studio** (Ladybug or newer, JDK 17+).
2. Let Gradle sync using `gradle/libs.versions.toml`.
3. Connect an Android device (API 26+) or start an emulator.
4. Build & run the `app` configuration.
5. In MUSE AI → **Settings**, set your backend URL:
   - Android Emulator: `http://10.0.2.2:8787`
   - Real Phone (same Wi-Fi): `http://<YOUR_PC_OR_PHONE_LAN_IP>:8787`
   - Production: Use HTTPS (`https://...`) and set `MUSE_CLIENT_TOKEN`.

## 3. Permissions & Security

Enable only what you need from **Permissions** inside the app:
- **Microphone**: Real-time voice commands & `"Hey Muse"` wake-word detection
- **Notifications**: Foreground service listening indicator & reading notifications (Notification Access)
- **Overlay (`SYSTEM_ALERT_WINDOW`)**: Floating Muse Orb across apps
- **Accessibility Service**: Universal App Assistant (reading screen content, filling forms, navigating UI)
- **Contacts / Call / SMS**: Contact lookup & calls/messages (always asks confirmation before sensitive actions)

## 4. Wake Word Notes

`WakeWordEngine.kt` ships with an on-device PCM `AudioRecord` ring buffer, adaptive energy VAD, and zero-crossing spectral gate designed to plug directly into **Vosk** (`org.vosk:vosk-android`) or **Picovoice Porcupine** for high-accuracy `"Hey Muse"` keyword spotting without sending idle audio to the cloud.
