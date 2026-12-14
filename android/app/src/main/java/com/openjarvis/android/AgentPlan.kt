package com.openjarvis.android

/**
 * Deterministic parser for explicitly requested, bounded local action sequences.
 * Arbitrary model output is never converted into device actions.
 */
object AgentPlan {
    private const val MAX_STEPS = 4
    private const val MAX_TEXT_LENGTH = 500
    private val supportedApps = setOf("youtube", "chrome", "browser", "settings", "maps", "whatsapp", "gmail")

    /**
     * Returns null for ordinary chat, an empty list for malformed plans,
     * or a validated list of local commands.
     * Example: agent: note add remember this then task add review notes
     */
    fun parse(input: String): List<String>? {
        val trimmed = input.trim()
        if (!trimmed.startsWith("agent:", ignoreCase = true)) return null
        val body = trimmed.substringAfter(':').trim()
        if (body.isEmpty()) return emptyList()

        val steps = body.split(Regex("\\s+then\\s+", RegexOption.IGNORE_CASE)).map { it.trim() }
        if (steps.isEmpty() || steps.size > MAX_STEPS || steps.any { !isAllowed(it) }) return emptyList()
        return steps
    }

    private fun isAllowed(step: String): Boolean {
        val command = step.lowercase()
        return when {
            command == "battery" || command == "time" || command == "date" ||
                command == "notes" || command == "tasks" -> true
            command.startsWith("note add ") -> step.substring(9).trim().length in 1..MAX_TEXT_LENGTH
            command.startsWith("task add ") -> step.substring(9).trim().length in 1..MAX_TEXT_LENGTH
            command.startsWith("open ") -> command.substringAfter("open ").trim() in supportedApps
            else -> false
        }
    }
}
