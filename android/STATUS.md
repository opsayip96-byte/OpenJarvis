# JARVIS Android status

Status is split by evidence level. A successful Gradle build and physical device behavior are not currently verified.

## Implemented in source

- Native Android application identity, launcher, local SQLite chat/notes/tasks, settings and existing device/voice actions are preserved.
- First-party local intelligence interfaces separate orchestration, inference, tools and memory.
- Local inference adapter uses Arm's Android llama.cpp binding and accepts GGUF files. An opt-in Qwen2.5 1.5B Q4_K_M starter entry and explicit import/download controls are present; no model is bundled or downloaded automatically.
- Bounded local tool orchestration, specialist routing, cancellation checks, lexical recall, explicit user-approved memories and persistent agent run states are implemented.
- Registered local tools include time, battery, note search and approval-gated note creation.
- Coding workspace can inspect small text files and draft a new source file for explicit review and save approval. It refuses to replace existing files and reports that it did not build or test the draft.
- The UI exposes model management, intelligence status, agent activity, memory management, voice settings, coding workspace, image/file selection and camera launch.
- Optional remote endpoint remains opt-in; it is not the JARVIS identity or required for offline local tools. Offline GGUF runtime currently handles text only; image requests are not falsely analyzed locally.
- Unit tests cover agent routing, registry approvals and tool-result continuation.
- GitHub Actions builds, tests, lints, verifies and uploads a debug APK on GitHub-hosted x86_64 runners.

## Implemented but not verified

- Main Kotlin source compilation passed with `:app:compileDebugKotlin -x :app:processDebugResources`; this skips Android resource processing and is not an APK build. Unit-test source compilation, Gradle lint, APK packaging and package metadata remain unverified. The ARM64 PRoot host has no runnable Android AAPT2: Google distributes the required host binary as x86_64; Ubuntu ARM packages provide AAPT v1, not a drop-in replacement. The workflow targets an x86_64 GitHub runner but has not been executed here.
- Arm llama.cpp model loading and token streaming on supported physical ARM64 Android devices.
- Model download behavior, SAF import, camera result, speech recognition and TTS on a device.

## Partial

- Conversation orchestration is bounded and single-agent at a time; planning is prompt-guided and specialist routing is keyword based. It is not frontier-level autonomous reasoning or a reliable multi-agent dependency graph.
- Coding can inspect bounded individual files and create new files with confirmation. It does not edit existing files, run shell commands/builds/tests, create commits or self-repair projects.
- Memory recall is lexical. Embeddings, semantic retrieval, import/export and backup are absent.
- Image analysis is only sent to an explicitly enabled user-configured compatible remote endpoint. No local vision model or OCR pipeline is installed.
- File input supports bounded text extraction. PDF/DOCX/spreadsheet parsing and audio/video processing are absent.
- Voice uses Android's installed speech recognizer and TTS. Custom voice asset import, cloned voices, a wake-word service and continuous conversational voice loop are absent.
- UI is still implemented with Android platform views. It has gained functional model, coding and memory surfaces but is not yet the requested full premium redesign and does not use Compose.

## Known constraints

- Minimum supported Android version is API 33 because the selected Arm inference library declares API 33. This excludes Android 8–12.
- The 1.5B model is a small local model and will not match frontier subscription systems. Reserve about 3 GB storage and several GB RAM; actual latency/thermal behavior needs handset testing.
- There is no attached Android handset or emulator, so no installation, runtime, accessibility, battery or thermal testing is claimed.
- Local full APK build stops before Kotlin compilation because AAPT2 cannot execute on the ARM64 PRoot host. The separate Kotlin-only task passed with resource processing skipped. See `PROJECT_PROGRESS.md` for exact commands and current state.
