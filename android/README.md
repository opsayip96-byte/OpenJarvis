# JARVIS for Android

Native Android application for JARVIS. The local inference runtime currently requires Android 13+ (API 33) on ARM64.

Repository-scoped Codex workflows for this app are documented in [Android Codex skills](../docs/ANDROID_CODEX_SKILLS.md).

## Current features

- Native dark sci-fi dashboard with animated-style reactor graphic.
- Chat interface with local command routing.
- Local SQLite storage for notes, tasks and chat history.
- Battery status from Android system broadcasts.
- Launch supported installed apps (YouTube, Chrome, Settings, Maps, WhatsApp and Gmail).
- Android speech recognition and optional text-to-speech.
- Optional OpenAI-compatible AI chat endpoint over HTTPS.
- Image attachment through Android's Storage Access Framework, camera capture and OpenAI-compatible vision request payloads. The selected provider/model must support image input.
- Selected images show a sampled local preview; supported files show extracted-content size. REMOVE clears a pending attachment before sending.
- Text, JSON, CSV and DOCX attachment extraction with bounded input and secure XML parsing; unsupported document formats are identified rather than misrepresented as analyzed.
- DOCX extraction is offline, limits ZIP/XML expansion and disables XML document type processing.
- PDF text extraction runs offline and is bounded by file size, page count and extracted text. Scanned-image OCR is not provided.
- XLSX first worksheet cell extraction reads shared strings, inline strings, booleans and cached formula values. It does not recalculate formulas.
- Request cancellation, installed Android TTS voice selection and speaking-rate control.
- API key encrypted with Android Keystore AES-GCM and stored locally.
- Provider error bodies are not included in user-facing errors; successful response reading is capped at 2 MB.
- Conversation sessions can be created, resumed and deleted independently in the local SQLite store.
- Conversations can be exported through Android's share sheet after an explicit user action (latest 100 saved messages).
- Coding workspace inspects bounded small files, drafts new files and proposes edits to existing small files with two approvals, a timestamped backup and a check that the source has not changed since review.
- AI is optional. Offline local tools work without an API key.
- First-party local intelligence orchestration and GGUF model management backed by the Arm Android llama.cpp binding.
- Models are user-selected, downloaded/imported on demand, and kept outside the APK. A small Qwen2.5 1.5B Q4_K_M starter is listed with size and storage estimates; it is not automatically downloaded. Imports are streamed, capped at 4 GB and require 512 MB of free-space headroom. Loading is paused when Android reports low memory, severe thermal stress or insufficient estimated free RAM. These estimates cannot guarantee a model will fit or perform well on a particular handset.
- Local specialist routing, bounded tool calls, SQLite conversation context, explicit user-approved memory and agent-run history.
- SAF project workspace can inspect bounded text files, draft new files and propose edits to existing files with explicit review, backup and concurrent-change checks. Generation is not a build or test.

## Build

Requirements: JDK 17, Android SDK platform/build-tools 36, Gradle 8.13. Build on x86_64 Linux/macOS/Windows with Android SDK host tools installed.

```bash
gradle -p android testDebugUnitTest lintDebug assembleDebug
```

APK output:

`app/build/outputs/apk/debug/app-debug.apk`

## Download from GitHub Actions

1. Open the repository's Actions tab.
2. Select **JARVIS Android APK**.
3. Run workflow manually, or push an Android source change.
4. Open a completed run and download **JARVIS-Android-debug-APK** under Artifacts.
5. Extract the ZIP and install `app-debug.apk` on Android 13+ ARM64.

The workflow also builds and uploads `JARVIS-Android-release-APK` when all four signing secrets are configured: `ANDROID_RELEASE_KEYSTORE_BASE64`, `ANDROID_RELEASE_KEYSTORE_PASSWORD`, `ANDROID_RELEASE_KEY_ALIAS`, and `ANDROID_RELEASE_KEY_PASSWORD`. Without them, only the debug APK is built. Signing material is never committed.

## Configure AI

Open JARVIS Settings and provide:
- HTTPS OpenAI-compatible API base URL, e.g. NVIDIA's `https://integrate.api.nvidia.com/v1`.
- Model ID enabled for your account.
- Your own API key.

The app never bundles API keys. Keys are encrypted using Android Keystore on the device. AI prompts are sent to the endpoint you configure. Provider costs, quotas, availability and data policies are controlled by that provider.

## Privacy

Notes, tasks and chat history are stored in the app's private SQLite database. Clearing app data removes this local data. API key storage uses an Android Keystore-backed AES-GCM key. No analytics or advertising SDK is included.

## Current limitations

The app's identity is its local-first JARVIS intelligence system, not a bundle of paid chatbot integrations. A small on-device model does not match frontier subscription services. Optional remote OpenAI-compatible chat remains available only when configured and explicitly enabled; no automatic provider/model switch or paid fallback occurs.

Speech input uses Android's installed recognizer and may require network access; replies use installed Android TextToSpeech voices. No wake word or arbitrary voice cloning is provided. Local GGUF is text-only in this implementation. PDF/spreadsheet parsing, OCR, audio/video, semantic embeddings, arbitrary phone automation, shell execution, running project tests and build self-repair are not implemented. Coding workspace does not execute generated code or claim that it compiles. See [STATUS.md](STATUS.md) and [../PROJECT_PROGRESS.md](../PROJECT_PROGRESS.md) for evidence and limits.

This source tree has not yet produced a locally verified APK in the ARM64 PRoot environment: AGP's AAPT2 host executable is x86_64. Run the included workflow or build on an x86_64 host, then install on Android 13+ ARM64 hardware before release. No physical-device testing is claimed.
