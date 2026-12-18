# JARVIS Android completion tracker

This is the working acceptance checklist for the Android deliverable. “Partial” means source exists but the listed acceptance work remains; it is not a claim of a working feature. Update each row only after running its check. The companion status file is [android/STATUS.md](android/STATUS.md).

## Repository audit

- [x] Confirm branch `jarvis-complete-development`, preserve prior commits, and inspect Android Gradle/workflow, manifest, README/status, launcher/activity, persistence, secrets, HTTP client, and the new intelligence/runtime/test code.
- [x] Read all nine repository skills in `.agents/skills/` and map them to Android engineering, architecture, agents, UI, runtime, multimodal, testing, security and release work.
- [x] Inventory broader architecture: Python packages under `src/openjarvis/` include agents, engine, intelligence, tools, memory, security, sandbox, skills, speech, connectors and tests; Rust/native and React/Tauri components also exist. Android does not currently call those runtimes.
- [ ] Complete file-level review of every non-Android subsystem before any cross-runtime integration; use only the modules required by a concrete Android feature.

## Feature acceptance checklist

| Area | Current state | Acceptance still required |
|---|---|---|
| Native app identity and launch | Partial: Kotlin `Activity`, platform Views, JARVIS launcher, API 33 minimum | Verify install/launch on API 33+ ARM64; add lifecycle/error tests |
| Core conversation | Partial: SQLite transcript with persistent sessions, titles, new/select/delete/history, user-initiated share export, single worker and stop action | Verify session/export UI, network errors, cancellation, streaming and no duplicate history on device |
| First-party intelligence | Partial: runtime interface, local llama.cpp wrapper, bounded tool loop and keyword specialties | Add typed request/result contracts, planning/task state, confidence policy, context compaction, runtime selection and mocked tests |
| Local inference/model vault | Partial: Arm `ai-chat` GGUF, one opt-in Qwen starter, SAF import, DownloadManager, header check, 4 GiB input cap, 512 MiB storage headroom and low-memory/severe-thermal/free-RAM load gates | Run new resource policy tests in CI; test valid/incompatible/corrupt files, checksum/metadata, download cancellation, model unload and real phone inference |
| External models/providers | Optional OpenAI-compatible endpoint only; default fallback off | Keep optional; add adapter contract only if needed. Never auto-route to paid models. Test invalid endpoint/auth/rate-limit/error redaction |
| Tools and Android integrations | Partial: time, battery, note search, approved note write and app intents; typed schemas reject invalid inputs pre-execution | Verify schema tests in CI; add execution logging and supported Android actions with permission/confirmation |
| Memory | Partial: explicit approved memories, edit/delete UI, share export and lexical matching; Robolectric coverage for recall/edit/delete and v1 migration | Add indexing, import, encrypted backup, semantic retrieval and retention controls |
| Agents | Partial: specialty labels and one bounded tool cycle, persisted run display | Implement real agent/task state machine, dependencies, progress, retry caps, cancellation and failure tests; no unsupported autonomous claims |
| Software engineer | Partial: SAF folder selection, 12 KB text inspection, review-gated new-file generation and existing-file edits with a timestamped backup and concurrent-change check | Add visible diff, protected command runner or isolated execution, test/build logs, git checkpointing and verified self-repair tests |
| Voice input/output | Partial: Android recognition activity and installed TTS voice/rate controls | Test English/Malayalam available locales, errors, interruption, voice selection and device behavior |
| Wake word / continuous voice | Not implemented | Implement opt-in permissioned foreground service with persistent notification, screen/background limits, sensitivity, battery handling and service tests; handset test required |
| Images/camera/vision | Partial: SAF image/camera, downsampled attachment preview and remove control; remote image only if explicitly enabled; GGUF is text-only | Verify attachment UI and picker on device; add multiple images and local vision/OCR or clearly expose remote-only support |
| Audio/video | Not implemented | Add real import/recording, metadata, extraction/transcription/frame sampling, compatible inference and playback with cancellation/privacy tests |
| Documents/files | Partial: bounded TXT/JSON/CSV, DOCX, first conventional XLSX worksheet and offline PDF text extraction; generated PDF extraction and invalid-PDF rejection passed in CI | Verify new PDF page/output limits; continue attachment UX/device verification, summaries/search/export and malformed-file tests |
| Web/science/research | Not implemented | Add a free/user-authorized public retrieval layer with citations/timestamps, timeouts and source tests; offline mode must explain unavailable live facts |
| UI redesign | Partial: existing HUD dashboard plus added dialogs/actions; still platform Views | Implement complete accessible responsive screen structure and refined design; every control functional; add navigation/UI tests and handset review |
| Security/privacy | Partial: Keystore AES-GCM API key, HTTPS-only optional endpoint, error-body redaction, bounded provider response/attachment/document reads, tool input validation and approval for local writes | Run new provider-error tests in CI; audit all data flows, model URLs, backup policy, least privilege and secret scans |
| Reliability/performance | Partial: worker thread, request disconnect/cancel, bounded media/document/provider inputs, local-model storage/RAM/thermal gates | Add bounded retry/backoff, lifecycle disposal, cache rules and offline recovery; verify resource behavior on hardware |
| Automated tests | 21 unit tests pass in x86_64 CI run `50361053505`, including orchestration, schema/approval, store migration/sessions, GGUF header, DOCX, XLSX, ZIP expansion, PDF limits and provider-error redaction | Add UI/instrumentation, provider/network integration, Android runtime and device tests; run new local-model resource policy unit tests |
| CI/APK | Debug APK built and uploaded by x86_64 CI run `50361053505`; metadata, alignment, signature and artifact ZIP integrity verified | Keep CI green for later changes; optional signed release requires user-managed signing secrets |
| Physical device | Not tested: no attached handset/emulator | Install the artifact on API 33+ ARM64 device; verify permissions, model, voice, camera, UI, memory, temperature and battery |

## Audit notes

- Android sources: `MainActivity.kt`, `LocalStore.kt`, `SecretStore.kt`, `AiClient.kt`, and `intelligence/` runtime, tool, memory, model and orchestrator files.
- Build: Android Gradle plugin 8.11.1, Kotlin 2.2.20, compile/target SDK 36/35, min SDK 33, ARM64 ABI; workflow in `.github/workflows/android-apk.yml`.
- Python/Rust/web modules are separate products. Reuse their concepts and tests only after reading the target interfaces; do not import or claim Android compatibility by name.
- The nine JARVIS skills are documented in [docs/ANDROID_CODEX_SKILLS.md](docs/ANDROID_CODEX_SKILLS.md).

## Verification log

- [x] Installed JDK 17, Gradle 8.13, SDK platform 36 and build tools in `/tmp`.
- [x] Gradle dependency resolution and manifest merge ran. The Arm library requires API 33, so older Android support was removed with that dependency.
- [x] Main Kotlin source task passed using `:app:compileDebugKotlin -x :app:processDebugResources`. This is a Kotlin-only check and does not validate Android resources, tests or an APK.
- [x] Kotlin-only compilation passed again after adding bounded, review-gated edits, voice-language selection and tool parameter validation. Resource processing remained excluded.
- [ ] Full local build is blocked at `processDebugResources`: Google AAPT2 is x86_64 and cannot execute in this ARM64 PRoot. Ubuntu ARM `aapt` is not an AAPT2 replacement.
- [x] GitHub x86_64 run `50347092395` compiled sources, passed the initial 3 unit tests, and ran `assembleDebug`; `lintDebug` found a `WrongConstant` SAF grant issue.
- [x] GitHub run `50347931246` compiled the 9 then-current tests; 8 passed, and the cancellation test failed because its fake emitted a single token. The test fixture now emits chunks. `lintDebug` and final artifact verification did not run in that attempt.
- [x] GitHub run `50359892801` for commit `7e3a2976` passed 20 unit tests, lint (0 errors, 54 warnings), full debug APK build, package metadata, API 33 minimum, ARM64 ABI, alignment and signature verification. Downloaded APK is 27,280,717 bytes, ZIP validation passed, SHA-256 `6d0d276150949072d3dd1b40ba66c1fdee604df950e5bed7425af8ee79937e59`.
- [ ] Run tests/build for provider error redaction and bounded responses; latest source code is not verified by the prior APK.
- [x] Kotlin-only compilation after conversation-session and schema changes passed (`:app:compileDebugKotlin -x :app:processDebugResources`; Android resource processing excluded).
- [x] GitHub run `50351429660` succeeded on x86_64: 13 unit tests, lint (0 errors, 45 warnings), debug APK assembled, metadata verified (package `com.openjarvis.android.debug`, min SDK 33, ABI `arm64-v8a`), zipalign/apksigner checks passed and artifact uploaded/downloaded. Downloaded APK size: 13,856,301 bytes; local ZIP integrity check passed; SHA-256 `0c438d4b249c516e6d32c079781a2f0fbcda0d49c638e6fb7852a15499be724c`.
- [x] Run CI after adding DOCX and XLSX extraction/tests; run `50357250963` passed and its artifact was downloaded and verified.
- [x] DOCX initial CI run `50352758082` caught two unresolved XML factory constants before tests/resource packaging. Replaced that implementation with Android's streaming XML pull parser and bounded input; Kotlin-only compilation now passes. DOCX tests and packaging still require the next CI run.
- [x] CI retry `50353436204` compiled the corrected parser and ran 16 tests; 15 passed, while one failed because the new parser test lacked Robolectric. Added the Android test runner to that test; rerun pending.
- [x] CI run `50354781117` ran 16 tests; malformed/unsafe XML tests passed, but the content test exposed that the pull-parser factory defaults to namespace-unaware. Explicitly enabled namespace awareness; rerun pending.
- [x] Run expanded tests, lint and full APK build on x86_64 (18 tests; run `50357250963`).
- [x] Run CI after provider error redaction/response bounding changes in commit `587e3b99`; run `50357790408` passed and artifact was downloaded/verified.
- [x] Run CI after asynchronous image preview/removal UI and PDF extraction; run `50359892801` passed.
- [x] CI run `50361053505` passed 21 tests after adding PDF page/output-bound tests and Maven Central mirror settings. APK is 27 MB, downloaded and ZIP-validated; CI verified metadata/signature/alignment.
- [ ] Run CI after current-conversation share export in the history dialog; the Activity's Kotlin-only compile passed.
- [x] Model storage/RAM/thermal policy compiles locally: model import is streamed and capped at 4 GiB, storage headroom is reserved, and local model loading is gated on current Android memory/thermal status. The two added policy tests still require CI verification.
- [x] GitHub workflow run `50359229165` stopped during dependency resolution because Maven Central returned HTTP 429. Added Google's documented Maven Central mirror ahead of Central in Gradle plugin and dependency repositories; verify in the next CI run.
- [ ] No emulator or physical Android device is attached.

## Execution order

1. Continue PDF/XLSX/audio/video pipelines with bounded parsing and tests; implement memory export/indexing and tool boundaries.
3. Finish real coding workspace and approved execution/verification.
4. Build accessible multi-screen Android UI while preserving working controls.
5. Implement media/document pipelines one format at a time with real processing and tests.
6. Implement permissioned conversational voice and optional foreground wake-word service; validate on hardware.
7. Finish security, thermal/memory/reliability checks, then run full CI and physical-device acceptance.

## Honest capability boundary

This is not a frontier foundation model and no model was trained here. The local Qwen starter is small and does not equal paid frontier services. Current JARVIS work remains a partial Android implementation: no full agent swarm, safe shell-based self-repair, local vision/audio/video, live research/science, wake word, complete UI redesign, or device validation is implemented. The latest verified debug APK artifact is from CI run `50361053505`; the current share export and local model resource safeguard changes are newer than that artifact. No API spend or provider fallback is configured by default.
