---
name: jarvis-apk-release
description: Prepare, build, verify, and package the OpenJarvis Android APK using the checked-in Gradle workflow.
---

# JARVIS APK release

Inspect `android/app/build.gradle.kts`, `android/build.gradle.kts`, `android/gradle/wrapper/gradle-wrapper.properties` if present, `.github/workflows/android-apk.yml` and status docs before release changes. Current config targets SDK 36, minimum API 33 and ARM64 (`arm64-v8a`); explain the API 33 constraint when publishing install requirements.

On a compatible host run the workflow's checks: `gradle -p android testDebugUnitTest lintDebug assembleDebug`. Verify the output exists and is non-empty, inspect package/application ID and SDK metadata, and preserve build reports. Do not claim an APK artifact exists until you have checked it. GitHub Actions may build and publish artifacts; it must not substitute for implementation or hide failing checks.

Release signing must use user-controlled secure CI secrets or a local protected keystore; never commit keys/passwords or place them in an APK/report. Do not configure paid model credentials in builds. Report debug versus signed release output distinctly, and require actual handset installation for device compatibility claims.
