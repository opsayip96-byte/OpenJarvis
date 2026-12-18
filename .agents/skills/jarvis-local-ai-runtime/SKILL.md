---
name: jarvis-local-ai-runtime
description: Integrate, configure, download, load, benchmark, or troubleshoot offline Android inference and GGUF models.
---

# JARVIS local AI runtime

Inspect `InferenceRuntime`, `LlamaCppRuntime`, `ModelCatalog`, `ModelVault`, Android Gradle settings and the resolved Arm `ai-chat` artifact before changing runtime code. The current integration wraps Arm's llama.cpp Android binding and consumes GGUF. Check library source/API for the exact version instead of guessing symbols.

Models are opt-in and must stay out of the APK. Show model origin, license, file size, storage/RAM expectations and limitations before download; provide progress, cancellation, cleanup and validation. Do not claim a header check proves full model integrity. Keep model choice explicit and never download large weights automatically.

Protect the UI from inference work; stream output when supported, handle unload/cancel/errors, and guard memory/thermal conditions. Report accelerator support only when the runtime actually exposes and uses it. The current local path is text-only: route images/audio/video to a real compatible pipeline or explain the limitation. Small models do not equal frontier hosted systems.

Test model selection and validation without weights where possible, plus lifecycle, cancellation, malformed files and runtime failures. Physical model loading, speed and thermal behavior require handset evidence.
