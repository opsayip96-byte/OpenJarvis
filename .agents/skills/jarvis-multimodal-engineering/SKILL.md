---
name: jarvis-multimodal-engineering
description: Implement or extend real JARVIS Android image, audio, video, camera, speech, or document processing pipelines.
---

# JARVIS multimodal engineering

Inspect existing Android attachment code and `android/STATUS.md` first. The app currently has SAF image/file selection, a camera intent, bounded text extraction, Android speech recognition/TTS and an optional remote image request. The local GGUF adapter is text-only; there is no implemented local vision, OCR, PDF/DOCX, audio-file, or video analysis pipeline.

Use Android SAF/URI permissions and bounded streaming reads. For each media type, implement actual decode/preprocess/inference and cleanup; include cancellation, size/type validation, privacy disclosure, and useful errors. Never replace analysis with a canned response, pretend progress, or report unsupported files as understood. A remote endpoint is usable only when explicitly configured/enabled and compatible with the payload.

Keep sensitive media local when possible; if it leaves device, disclose destination and require the user's configured action. Test supported/unsupported formats, invalid or large files, permission loss, cancellation and inference errors. Device camera/microphone behavior requires a real device test.
