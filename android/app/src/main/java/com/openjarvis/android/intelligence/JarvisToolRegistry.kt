package com.openjarvis.android.intelligence

import org.json.JSONObject

enum class ToolRisk { READ_ONLY, LOCAL_WRITE, EXTERNAL_ACTION }
data class ToolResult(val status: String, val message: String)
enum class ToolValueType { STRING, NUMBER, BOOLEAN, OBJECT, ARRAY }
data class ToolParameter(val name: String, val type: ToolValueType, val required: Boolean = true, val maxLength: Int? = null)

interface JarvisTool {
    val name: String
    val description: String
    val risk: ToolRisk
    val parameters: List<ToolParameter>
    fun execute(arguments: JSONObject): ToolResult
}

/** Tool execution is allowlisted. Writes and external effects are rejected absent approval. */
class JarvisToolRegistry(private val isApproved: (String, JSONObject) -> Boolean = { _, _ -> false }) {
    private val tools = linkedMapOf<String, JarvisTool>()

    fun register(tool: JarvisTool) {
        require(tool.name.matches(Regex("[a-z][a-z0-9_]{1,40}"))) { "Invalid tool name." }
        require(tool.parameters.map { it.name }.distinct().size == tool.parameters.size) { "Tool parameter names must be unique." }
        require(tool.parameters.all { it.name.matches(Regex("[a-z][a-z0-9_]{0,40}")) && (it.maxLength == null || it.maxLength >= 0) }) {
            "Invalid tool parameter definition."
        }
        require(tools.putIfAbsent(tool.name, tool) == null) { "Tool already registered: ${tool.name}" }
    }

    fun descriptions(): List<String> = tools.values.map { tool ->
        val fields = tool.parameters.joinToString(", ") { p ->
            "${p.name}:${p.type.name.lowercase()}${if (p.required) " required" else " optional"}${p.maxLength?.let { " maxLength=$it" }.orEmpty()}"
        }
        "${tool.name}(${fields}): ${tool.description} [${tool.risk}]"
    }

    fun execute(name: String, arguments: JSONObject): ToolResult {
        val tool = tools[name] ?: return ToolResult("rejected", "Unknown tool. No action was taken.")
        val invalid = validate(tool, arguments)
        if (invalid != null) return ToolResult("invalid_input", "$invalid No action was taken.")
        if (tool.risk != ToolRisk.READ_ONLY && !isApproved(name, arguments)) {
            return ToolResult("approval_required", "This action needs explicit user approval. No action was taken.")
        }
        return try { tool.execute(arguments) }
        catch (error: Exception) { ToolResult("failed", error.message?.take(300) ?: "Tool execution failed.") }
    }

    private fun validate(tool: JarvisTool, arguments: JSONObject): String? {
        val parameters = tool.parameters.associateBy { it.name }
        val keys = arguments.keys().asSequence().toSet()
        val unknown = keys - parameters.keys
        if (unknown.isNotEmpty()) return "Unknown input field(s): ${unknown.joinToString()}."
        for (parameter in tool.parameters) {
            if (!arguments.has(parameter.name) || arguments.isNull(parameter.name)) {
                if (parameter.required) return "Required input '${parameter.name}' is missing."
                continue
            }
            val value = arguments.opt(parameter.name)
            val validType = when (parameter.type) {
                ToolValueType.STRING -> value is String
                ToolValueType.NUMBER -> value is Number
                ToolValueType.BOOLEAN -> value is Boolean
                ToolValueType.OBJECT -> value is JSONObject
                ToolValueType.ARRAY -> value is org.json.JSONArray
            }
            if (!validType) return "Input '${parameter.name}' must be ${parameter.type.name.lowercase()}."
            if (parameter.maxLength != null && value is String && value.length > parameter.maxLength)
                return "Input '${parameter.name}' exceeds ${parameter.maxLength} characters."
        }
        return null
    }
}

class FunctionalTool(
    override val name: String,
    override val description: String,
    override val risk: ToolRisk,
    override val parameters: List<ToolParameter> = emptyList(),
    private val action: (JSONObject) -> ToolResult,
) : JarvisTool {
    override fun execute(arguments: JSONObject): ToolResult = action(arguments)
}
