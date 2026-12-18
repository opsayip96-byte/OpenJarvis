---
name: jarvis-ai-architecture
description: Design or extend JARVIS intelligence, inference, context, memory, tool, and optional provider boundaries.
---

# JARVIS AI architecture

Treat JARVIS as a first-party, local-first system. External models are adapters and remain opt-in; do not make provider keys, billing or network access required for local operation. Never claim this project trained a foundation model or that a small local model matches frontier subscriptions.

In Android, use the boundaries in `android/app/src/main/java/com/openjarvis/android/intelligence/`: `InferenceRuntime`, `JarvisIntelligence`, `JarvisToolRegistry`, `ConversationMemory`, and the llama.cpp adapter. Keep provider/runtime-specific code behind interfaces and keep Android UI out of inference logic. The Python/Rust engine in `src/openjarvis/` is a separate, richer implementation; do not assume its APIs can be called from the Android app.

Make context, cancellation, limits, errors and uncertainty explicit. Treat model outputs as untrusted data, validate structured actions against registered schemas and user permissions, and report whether an answer came from actual tool output. Keep remote fallback opt-in and never silently choose a paid model.

Add tests around routing, state transitions, tool errors, cancellation, fallback and memory boundaries. Verify behavior against the implemented runtime rather than documenting speculative capabilities.
