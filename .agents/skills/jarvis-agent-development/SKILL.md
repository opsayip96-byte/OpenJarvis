---
name: jarvis-agent-development
description: Build or change JARVIS task agents, planning loops, tool workflows, progress tracking, and safe coding actions.
---

# JARVIS agent development

Inspect existing agent systems before adding another: Android currently has a bounded `JarvisIntelligence` tool loop and keyword `AgentSpecialty` routing; the Python project has multiple agent implementations under `src/openjarvis/agents/`. These are separate runtimes. Reuse the appropriate one rather than duplicating it or implying cross-runtime support.

Agents should use shared, bounded context and registered tools. Persist task state and useful outcomes, expose progress/errors, support interruption, cap retries/steps, and return structured results. Model output is never authorization. Enforce tool permissions in the execution layer, not just in a prompt. Destructive, external, credential-sensitive or publishing actions require explicit approval.

For code changes, separate inspect, propose, review, apply and verify. Protect existing files, retain a change record, and only claim builds/tests passed when commands actually succeeded. Autonomous repair must operate within an explicit workspace and retry budget; it must not modify its own safeguards.

Test successful paths and denied actions, malformed output, unknown tools, cancellation, timeouts and bounded failure recovery. Avoid agent labels or dashboards that imply capabilities not implemented underneath.
