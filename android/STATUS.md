# JARVIS Android feature status

This status records only the Android module in this repository. “Implemented” describes source behavior; this environment has no Android SDK, Gradle executable, Java runtime or connected handset, so no Android build or device behavior is claimed as verified here.

## Implemented in the current source

- Native launcher activity, dark dashboard, chat history, local SQLite notes/tasks/chat, battery status and supported app launching.
- HTTPS OpenAI-compatible text chat using a user-provided endpoint, model ID and API key. The key is encrypted with an Android Keystore AES-GCM key.
- Android speech recognition activity and TextToSpeech reply output, with installed TTS voice selection and speaking-rate settings.
- Android Storage Access Framework image/file picker, external camera intent, image-to-data-URL vision request, and bounded text/JSON/CSV extraction.
- Request cancellation by interrupting the worker and disconnecting the active HTTP connection.
- GitHub Actions debug APK build, unit-test/lint task invocation, non-empty APK check and build-report artifact upload.

## Implemented but not verified in this environment

- Kotlin compilation and Android lint.
- Provider compatibility for image inputs; the selected endpoint and model must support OpenAI-compatible image content blocks.
- File picker, camera result behavior, speech recognition and installed TTS voice enumeration on real devices.
- GitHub-hosted Android build and downloadable artifact.

## Partial or absent

- PDF/OCR and spreadsheet extraction, multiple image attachments, attachment preview/removal and persistent image storage.
- Dedicated Gemini, Groq, OpenRouter and NVIDIA provider adapters; model catalog, free-tier checking, provider routing/failover and streaming.
- Always-on wake word, foreground voice service, conversational listen/respond loop and imported custom voice assets.
- On-device LLM inference/model downloads, specialized agent orchestration, autonomous repository coding/self-repair, web research and astronomy.
- Android calendar, contacts, notifications, location, Bluetooth controls and broad device automation.
- Android automated test coverage. The workflow invokes the standard Gradle unit-test and lint tasks, but no Android test sources currently exist.

## External requirements

- A JDK, Android SDK platform 35/build tools 35 and Gradle 8.9 to build locally.
- A user-configured HTTPS OpenAI-compatible provider account, key and model. The app does not verify whether a model is free or paid; users must check provider terms and pricing.
- Device-installed speech recognition and TTS services for voice functionality.
