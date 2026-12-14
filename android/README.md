# JARVIS for Android

Native Android app for the OpenJarvis project. This app is designed for Android 8.0+ and builds as a standard APK.

## Current features

- Native dark sci-fi dashboard with animated-style reactor graphic.
- Chat interface with local command routing.
- Local SQLite storage for notes, tasks and chat history.
- Battery status from Android system broadcasts.
- Launch supported installed apps (YouTube, Chrome, Settings, Maps, WhatsApp and Gmail).
- Android speech recognition and optional text-to-speech.
- Optional OpenAI-compatible AI chat endpoint over HTTPS.
- API key encrypted with Android Keystore AES-GCM and stored locally.
- AI is optional. Offline local tools work without an API key.

## Build

Requirements: JDK 17, Android SDK, Gradle 8.9.

```bash
cd android
gradle assembleDebug
```

APK output:

`app/build/outputs/apk/debug/app-debug.apk`

## Download from GitHub Actions

1. Open the repository's Actions tab.
2. Select **JARVIS Android APK**.
3. Run workflow manually, or push an Android source change.
4. Open a completed run and download **JARVIS-Android-debug-APK** under Artifacts.
5. Extract the ZIP and install `app-debug.apk` on the Android phone.

## Configure AI

Open JARVIS Settings and provide:
- HTTPS OpenAI-compatible API base URL, e.g. NVIDIA's `https://integrate.api.nvidia.com/v1`.
- Model ID enabled for your account.
- Your own API key.

The app never bundles API keys. Keys are encrypted using Android Keystore on the device. AI prompts are sent to the endpoint you configure. Provider costs, quotas, availability and data policies are controlled by that provider.

## Privacy

Notes, tasks and chat history are stored in the app's private SQLite database. Clearing app data removes this local data. API key storage uses an Android Keystore-backed AES-GCM key. No analytics or advertising SDK is included.

## Current limitations

This is the first native app release foundation. It does not yet provide an always-listening wake word, background agent service, unrestricted phone automation, or on-device large language model. Speech recognition uses Android's available recognition service and may require network access depending on the device. AI chat requires a separately configured provider.
