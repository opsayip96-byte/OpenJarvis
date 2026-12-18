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
- Image attachment through Android's Storage Access Framework, camera capture and OpenAI-compatible vision request payloads. The selected provider/model must support image input.
- Text, JSON and CSV attachment extraction with a bounded file size; unsupported document formats are identified rather than misrepresented as analyzed.
- Request cancellation, installed Android TTS voice selection and speaking-rate control.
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

This is a native Android foundation, not a bundle of premium AI subscriptions. The app connects to one user-configured OpenAI-compatible endpoint at a time; it does not currently provide dedicated Gemini, Groq, OpenRouter or NVIDIA adapters, model discovery, free-tier verification, provider failover, or streaming. Provider access, model capability, pricing, limits and data handling depend on the user's account and settings. It does not silently switch models or providers.

Speech input uses Android's installed recognition activity and may require network access depending on the device. Replies use installed Android TextToSpeech voices. A custom voice can be selected after it is installed in Android's speech settings; importing arbitrary audio and cloning a voice are not supported. There is no always-listening wake word, foreground listening service, PDF/OCR extraction, offline language model, multi-agent coding workflow, repository editor, or general-purpose phone automation in this version. Local commands include notes, tasks, date/time, battery and supported app launching. External AI chat requires a separately configured endpoint and key.

The Android module has not been verified on a physical handset from this development environment. Build and device status should be confirmed through the Android APK workflow and a device installation before release.
