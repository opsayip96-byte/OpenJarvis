---
name: jarvis-premium-ui-design
description: Redesign or refine JARVIS Android screens, interaction flows, visual system, accessibility, and responsive behavior.
---

# JARVIS premium Android UI

Inspect the existing `MainActivity` and actual screen flows before changing them. The current Android UI uses native platform views in a Kotlin `Activity`; Compose has not been adopted. A migration may be appropriate when requested, but keep it incremental and preserve existing chat, attachment, camera, voice, notes, tasks, settings and model actions.

Use a restrained dark graphite/cyan JARVIS visual language with legible typography, clear hierarchy, consistent spacing and purposeful motion. Design small and large phone layouts, keyboard/insets, touch targets, TalkBack labels, contrast, loading, empty, permission-denied and failure states. Avoid decorative controls without a working action.

Keep screen state separate from AI logic. Streaming and long operations must remain responsive and cancellable. Pair each visible capability with a real API and permission flow, or state clearly why it is unavailable. Test UI navigation and interactions where the project setup allows; do not claim visual/device validation without evidence.
