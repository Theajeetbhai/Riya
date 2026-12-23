# MUSE AI

Advanced Personal AI Voice Assistant for Android (Hindi + Hinglish + English).

## Project Structure

- `backend/` — Secure Node.js AI reasoning & tool-calling proxy server (`OpenAI API` streaming + function calling + live weather/search/calculator + Hinglish offline fallback). Zero API keys are ever stored in the Android APK.
- `android/` — Native Android Kotlin + Jetpack Compose app featuring:
  - Animated AI Orb & real-time voice waveform (`Idle` / `Listening` / `Thinking` / `Speaking`)
  - Dark & Light Material 3 futuristic themes
  - Wake word engine & Foreground Service (`Hey Muse`) with mic privacy toggle
  - Real Android `SpeechRecognizer` (`hi-IN` / `en-IN`) + female `TextToSpeech` with barge-in interruption
  - Permission-based Android Phone Control (`DeviceActionExecutor`)
  - Universal App Assistant (`MuseAccessibilityService`) with sensitive-action confirmation guardrails
  - Notification reader (`MuseNotificationListener`)
  - Floating orb overlay (`FloatingOrbService`)
  - Encrypted local memory (`EncryptedMemoryStore` via `EncryptedSharedPreferences` AES256-GCM)

## Quick Start

See [SETUP.md](SETUP.md) for backend setup, Android Studio build instructions, permissions, and security notes.
