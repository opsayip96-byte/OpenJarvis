---
name: jarvis-android-engineering
description: Implement or maintain the native OpenJarvis Android application, its Android APIs, persistence, and build configuration.
---

# JARVIS Android engineering

Work in `android/` unless the request explicitly spans other modules. First inspect the current source, `android/README.md`, `android/STATUS.md`, Gradle configuration and workflow. Preserve working behavior.

The Android app is Kotlin with a native `Activity` and platform views; it is not yet a Compose application. `MainActivity` currently hosts most UI and coordination, `LocalStore` is SQLite, `SecretStore` handles encrypted settings, and the `intelligence/` package separates runtime, tools, memory and orchestration. Prefer incremental extraction into these boundaries; don't port Python/Rust modules by assumption.

Current local runtime dependency is Arm's `com.arm:ai-chat` llama.cpp binding. It requires Android API 33 and the APK is ARM64-only. Verify actual dependency APIs from source or resolved artifacts before calling them. Keep optional remote endpoints optional and local tools usable offline.

Wire every visible action to a real Android API or clearly disabled/error state. Use SAF for user files, runtime permission checks for protected APIs, background work off the main thread, cancellation, lifecycle cleanup and accessible labels. Never claim unrestricted device control.

After changes, run relevant tests and Android checks where the host supports them. The Gradle workflow targets x86_64 hosted runners; this ARM64 PRoot environment cannot run Google's x86_64 AAPT2. Report that limitation precisely, distinguish source compilation from a full APK build, and never infer physical-device behavior without testing a device.
