package com.openjarvis.android.intelligence

import org.json.JSONObject

enum class ToolRisk { READ_ONLY, LOCAL_WRITE, EXTERNAL_ACTION }
data class ToolResult(val status: String, val message: String)

interface JarvisTool {
    val name: String
    val description: String
    val risk: ToolRisk
    fun execute(arguments: JSONObject): ToolResult
}

/** Tool execution is allowlisted. Writes and external effects are rejected absent approval. */
class JarvisToolRegistry(private val isApproved: (String, JSONObject) -> Boolean = { _, _ -> false }) {
    private val tools = linkedMapOf<String, JarvisTool>()

    fun register(tool: JarvisTool) {
        require(tool.name.matches(Regex("[a-z][a-z0-9_]{1,40}"))) { "Invalid tool name." }
        require(tools.putIfAbsent(tool.name, tool) == null) { "Tool already registered: ${tool.name}" }
    }

    fun descriptions(): List<String> = tools.values.map { "${it.name}: ${it.description} [${it.risk}]" }

    fun execute(name: String, arguments: JSONObject): ToolResult {
        val tool = tools[name] ?: return ToolResult("rejected", "Unknown tool. No action was taken.")
        if (tool.risk != ToolRisk.READ_ONLY && !isApproved(name, arguments)) {
            return ToolResult("approval_required", "This action needs explicit user approval. No action was taken.")
        }
        return try { tool.execute(arguments) }
        catch (error: Exception) { ToolResult("failed", error.message?.take(300) ?: "Tool execution failed.") }
    }
}

class FunctionalTool(
    override val name: String,
    override val description: String,
    override val risk: ToolRisk,
    private val action: (JSONObject) -> ToolResult,
) : JarvisTool {
    override fun execute(arguments: JSONObject): ToolResult = action(arguments)
}
