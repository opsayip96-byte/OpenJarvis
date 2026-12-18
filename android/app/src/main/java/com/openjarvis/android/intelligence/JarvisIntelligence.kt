package com.openjarvis.android.intelligence

import kotlinx.coroutines.flow.collect
import org.json.JSONObject

data class IntelligenceResult(
    val answer: String,
    val confidence: Double?,
    val agent: String,
    val toolActions: List<String>,
    val verified: Boolean,
)

/** Owns JARVIS identity, context policy, tool orchestration and bounded recovery. */
class JarvisIntelligence(
    private val runtime: InferenceRuntime,
    private val tools: JarvisToolRegistry,
    private val memory: ConversationMemory,
) {
    val systemInstruction: String
        get() = """
            You are JARVIS, a local-first personal intelligence system. Be accurate, transparent about uncertainty,
            and never claim a tool action succeeded unless its result confirms it. The current specialist is selected
            by JARVIS. Registered tools: ${tools.descriptions().joinToString("; ")}.
            You may use registered tools only. To request one, output exactly one JSON object:
            {"type":"tool","name":"registered_name","arguments":{}}.
            Otherwise answer the user directly in plain text and state uncertainty explicitly.
            Do not invent tools, permissions, current facts, or results. Ask for clarification when needed.
        """.trimIndent()

    suspend fun respond(
        userText: String,
        emit: (String) -> Unit,
        isCancelled: () -> Boolean = { false },
    ): IntelligenceResult {
        require(userText.isNotBlank())
        check(runtime.isReady) { "Choose and load a local model to enable offline JARVIS intelligence." }
        val history = memory.recentContext(8)
        val recalled = memory.recall(userText, 3)
        val specialist = AgentSpecialty.route(userText)
        val transcript = buildString {
            append("Recent conversation:\n")
            history.forEach { append(it.first.uppercase()).append(": ").append(it.second).append('\n') }
            if (recalled.isNotEmpty()) {
                append("User-approved memories (use only when relevant):\n")
                recalled.forEach { append("- ").append(it).append('\n') }
            }
            append("Current request: ").append(userText)
        }
        val usedTools = mutableListOf<String>()
        var prompt = transcript
        var answer = ""
        var confidence: Double? = null
        var verified = false

        for (step in 0..MAX_TOOL_STEPS) {
            check(!isCancelled()) { "Request cancelled." }
            val raw = StringBuilder()
            runtime.generate(prompt, MAX_OUTPUT_TOKENS).collect { token ->
                if (isCancelled()) throw kotlinx.coroutines.CancellationException("Request cancelled")
                raw.append(token)
                emit(token)
            }
            val directive = parseDirective(raw.toString())
            if (directive == null || directive.optString("type") != "tool") {
                answer = directive?.optString("answer")?.ifBlank { raw.toString().trim() } ?: raw.toString().trim()
                confidence = directive?.takeIf { it.has("confidence") }?.optDouble("confidence")?.coerceIn(0.0, 1.0)
                // Generation alone is not independent verification. Callers may label the response complete,
                // but must not present it as checked until a verifier exists and has run.
                verified = false
                break
            }
            if (step >= MAX_TOOL_STEPS) {
                answer = "I could not finish safely within the tool-step limit. I completed: ${usedTools.joinToString()}"
                confidence = 0.25
                break
            }
            val name = directive.optString("name")
            val args = directive.optJSONObject("arguments") ?: JSONObject()
            val result = tools.execute(name, args)
            usedTools += name
            emit("\n\n[JARVIS tool: $name — ${result.status}]\n")
            prompt = "Previous request: $userText\nTool '$name' result (${result.status}): ${result.message}\nContinue the task and answer the user in plain text."
            answer = ""
        }
        if (answer.isBlank()) answer = "I could not produce a verified answer. Please try a narrower request."
        memory.rememberTurn(userText, answer)
        return IntelligenceResult(answer, confidence, specialist.displayName, usedTools, verified)
    }

    private fun parseDirective(text: String): JSONObject? {
        val candidate = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val first = candidate.indexOf('{')
        val last = candidate.lastIndexOf('}')
        if (first < 0 || last <= first) return null
        return try { JSONObject(candidate.substring(first, last + 1)) } catch (_: Exception) { null }
    }

    companion object {
        const val MAX_TOOL_STEPS = 3
        const val MAX_OUTPUT_TOKENS = 512
    }
}

enum class AgentSpecialty(val displayName: String) {
    PERSONAL_ASSISTANT("Personal Assistant"), SOFTWARE_ENGINEER("Software Engineer"), DEBUGGER("Debugging Agent"),
    RESEARCHER("Research Agent"), FILE_ANALYST("File Analysis Agent"), SCIENCE("Science Agent");

    companion object {
        fun route(text: String): AgentSpecialty {
            val q = text.lowercase()
            return when {
                listOf("stack trace", "exception", "crash", "debug", "error").any(q::contains) -> DEBUGGER
                listOf("code", "program", "function", "class ", "refactor", "compile").any(q::contains) -> SOFTWARE_ENGINEER
                listOf("research", "sources", "compare studies", "latest").any(q::contains) -> RESEARCHER
                listOf("file", "document", "attachment", "pdf").any(q::contains) -> FILE_ANALYST
                listOf("space", "astronomy", "physics", "science").any(q::contains) -> SCIENCE
                else -> PERSONAL_ASSISTANT
            }
        }
    }
}
