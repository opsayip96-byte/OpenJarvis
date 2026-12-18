# Repository Codex skills for JARVIS Android

These skills live in `.agents/skills/` and are scoped to this repository. Invoke one explicitly in a Codex request with its `$skill-name` form. Codex may also select them automatically when a matching task is detected.

| Skill | Invoke | Use for |
|---|---|---|
| Android engineering | `$jarvis-android-engineering` | Native Android implementation, lifecycle, permissions, persistence and build configuration |
| AI architecture | `$jarvis-ai-architecture` | Inference, orchestration, memory, tools and optional provider boundaries |
| Agent development | `$jarvis-agent-development` | Planning loops, tool workflows, progress, approvals and coding actions |
| Premium UI design | `$jarvis-premium-ui-design` | Android screen redesign, interaction, accessibility and responsive layouts |
| Local AI runtime | `$jarvis-local-ai-runtime` | llama.cpp, GGUF model management, inference and offline constraints |
| Multimodal engineering | `$jarvis-multimodal-engineering` | Real image, audio, video, camera, speech and document pipelines |
| Testing and debugging | `$jarvis-testing-debugging` | Reproduction, focused tests, Android build diagnostics and evidence-based reporting |
| Security review | `$jarvis-security-review` | Credentials, data flows, permissions, tool safety, networking and logging |
| APK release | `$jarvis-apk-release` | Build, verify and package Android APKs and workflow artifacts |

The skills reflect the current tree, not aspirational features. In particular, Android currently uses a Kotlin platform `Activity`, SQLite and an Arm llama.cpp adapter; the Python/Rust engine is a separate runtime. Android local inference requires API 33+ ARM64, is text-only in the current implementation, and has not been device-verified. See [Android status](../android/STATUS.md) and [project progress](../PROJECT_PROGRESS.md).
