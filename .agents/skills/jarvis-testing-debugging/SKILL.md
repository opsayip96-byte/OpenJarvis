---
name: jarvis-testing-debugging
description: Diagnose JARVIS Android or intelligence failures, add focused tests, and verify fixes with reproducible commands.
---

# JARVIS testing and debugging

Read the complete error, identify the owning layer and reproduce with the narrowest relevant command. Android builds use JDK 17, Gradle 8.13, AGP 8.11.1, Kotlin 2.2.20, SDK 36 and API 33 minimum. The checked-in Gradle workflow is the reference for a full build on an x86_64 hosted runner.

Use unit tests for inference fakes, tool registry approvals, memory and orchestration; add Android/UI tests only for actual platform behavior. Run targeted tests first, then relevant lint/build checks. Include the command and exit status in reports. Distinguish source compilation from resource processing, APK assembly and device testing. Do not say tests passed if the test task did not execute.

This ARM64 PRoot environment cannot execute Google's x86_64 AAPT2; a Kotlin compile can be attempted with resource processing excluded, but it does not validate an APK. Prefer a supported x86_64 runner for full tests/build. Do not mask a failure by skipping the task being claimed as verified.
