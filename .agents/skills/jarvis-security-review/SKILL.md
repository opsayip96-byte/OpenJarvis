---
name: jarvis-security-review
description: Review or harden JARVIS Android credentials, local data, permissions, model files, tool execution, networking, and logs.
---

# JARVIS security review

Inspect `SecretStore`, `LocalStore`, manifest permissions, networking, `JarvisToolRegistry`, SAF usage and any new data flow. Preserve Android Keystore-backed secret encryption and cleartext-traffic restrictions. Never put keys in source, build artifacts, logs, screenshots, diagnostics or test fixtures. Redact user content and credentials from errors/reports.

Treat model output, imported documents, model files and remote responses as untrusted. Validate paths, MIME types, sizes, JSON/schema inputs and download status. Keep filesystem access behind user-selected SAF URIs. Require explicit approval for writes and external effects; unknown tools and denied actions must produce no side effect. Use least-privilege Android permissions and explain protected operations.

Make narrowly scoped changes and verify security invariants with tests or static checks. Avoid collecting sensitive memories without explicit user approval. Report residual risks and what evidence was actually run; do not label a system secure based only on a review.
