# JARVIS Android status

Status is split by evidence level. A successful x86_64 Gradle build is verified through GitHub Actions; physical device behavior is not verified.

## Implemented in source

- Native Android application identity, launcher, local SQLite conversation sessions/chat/notes/tasks, settings and existing device/voice actions are preserved. Session create/select/delete and version 1 transcript migration have Robolectric coverage.
- First-party local intelligence interfaces separate orchestration, inference, tools and memory.
- Local inference adapter uses Arm's Android llama.cpp binding and accepts GGUF files. An opt-in Qwen2.5 1.5B Q4_K_M starter entry and explicit import/download controls are present; no model is bundled or downloaded automatically.
- Model import/download reserves 512 MiB of storage, caps accepted models at 4 GiB and streams imports with a size limit. Loading is blocked for Android low-memory state, severe thermal state, or less than the conservative estimated free-RAM requirement. These are safeguards, not proof the model will fit or run well on a device.
- Bounded local tool orchestration, specialist routing, cancellation checks, lexical recall, explicit user-approved memories and persistent agent run states are implemented.
- Registered local tools include time, battery, note search and approval-gated note creation.
- Coding workspace can inspect bounded small text files, draft new files, and propose full-file edits. Existing-file edits require two explicit approvals, are rejected if the source changed during review, and create a sibling timestamped backup before writing. No build/test execution is implied.
- Tool declarations carry typed parameter schemas. Unknown fields, missing values, type mismatches and oversized strings are rejected before approval or execution.
- Optional remote provider error messages omit response bodies and successful response bodies are limited to 2 MB to reduce credential disclosure and memory exhaustion risk.
- Selected DOCX attachments are extracted offline using bounded ZIP/XML parsing; XML document type processing is disabled. Tests cover paragraph order, malformed input, missing content and external-entity non-expansion.
- XLSX first conventional worksheet extraction handles shared and inline strings, booleans and cached cell values, without formula recalculation. ZIP expansion and result size are bounded.
- Offline PDF text extraction is implemented with PDFBox Android, capped at 5 MB, 200 pages and 120,000 output characters; scanned-page OCR is explicitly unavailable. Extraction and page/output-limit tests passed in CI run `50361053505`.
- Generated-PDF extraction, malformed-PDF rejection and extraction bounds passed in runs `50359892801` and `50361053505`.
- Tests cover session management, database migration, tool schemas, cancellation, GGUF header sanity, DOCX extraction, XLSX values, ZIP expansion, PDF extraction/limits and provider error redaction. Run `50361053505` passed 21 tests.
- The UI exposes model management, intelligence status, agent activity, memory management, voice settings, coding workspace, image/file selection and camera launch.
- Pending image attachments show a downsampled preview, file attachments show extracted-content size, and REMOVE clears the pending attachment. Thumbnail decoding runs off the UI thread.
- Current conversation export is user-initiated through Android's share sheet and includes at most 100 recent saved messages.
- Optional remote endpoint remains opt-in; it is not the JARVIS identity or required for offline local tools. Offline GGUF runtime currently handles text only; image requests are not falsely analyzed locally.
- Unit tests cover agent routing, registry approvals and tool-result continuation.
- GitHub Actions tested, linted, built, verified and uploaded an ARM64 debug APK on runner `50361053505`. The downloaded artifact is 27 MB and passed ZIP integrity validation; APK metadata/alignment/signature checks are part of that workflow. Optional release signing requires user-managed secrets and was not enabled.

## Implemented but not verified

- Main Kotlin compilation passed with `:app:compileDebugKotlin -x :app:processDebugResources`. Full verification came from run `50359892801`: 20 unit tests, lint with 0 errors/54 warnings, APK build and metadata/alignment/signature checks. APK was downloaded and ZIP-validated locally. ARM64 PRoot cannot run the x86_64 AAPT2.
- Model resource safeguards compile in the local Kotlin-only task. Their new unit tests await the next x86_64 CI run; real memory/thermal behavior is not device-tested.
- Arm llama.cpp model loading and token streaming on supported physical ARM64 Android devices.
- Model download behavior, SAF import, camera result, speech recognition and TTS on a device.

## Partial

- Conversation orchestration is bounded and single-agent at a time; planning is prompt-guided and specialist routing is keyword based. It is not frontier-level autonomous reasoning or a reliable multi-agent dependency graph.
- Coding can inspect bounded individual files, create new files and apply reviewed edits with backup. It does not run shell commands/builds/tests, create commits or self-repair projects.
- Memory recall is lexical. Sharing saved memories and exporting recent conversations are implemented; memory import, semantic retrieval/embeddings and database backup are absent.
- Image analysis is only sent to an explicitly enabled user-configured compatible remote endpoint. No local vision model or OCR pipeline is installed.
- File input supports bounded text, JSON/CSV, DOCX, first conventional XLSX worksheet and PDF text extraction. XLSX cached formula values are read without recalculation. Audio/video analysis is absent.
- Voice uses Android's installed speech recognizer and TTS. Custom voice asset import, cloned voices, a wake-word service and continuous conversational voice loop are absent.
- UI is still implemented with Android platform views. It has gained functional model, coding and memory surfaces but is not yet the requested full premium redesign and does not use Compose.

## Known constraints

- Minimum supported Android version is API 33 because the selected Arm inference library declares API 33. This excludes Android 8–12.
- The 1.5B model is a small local model and will not match frontier subscription systems. Storage and load checks are conservative estimates; actual latency, memory and thermal behavior need handset testing.
- There is no attached Android handset or emulator, so no installation, runtime, accessibility, battery or thermal testing is claimed.
- Local full APK build stops before Kotlin compilation because AAPT2 cannot execute on the ARM64 PRoot host. The separate Kotlin-only task passed with resource processing skipped. See `PROJECT_PROGRESS.md` for exact commands and current state.
