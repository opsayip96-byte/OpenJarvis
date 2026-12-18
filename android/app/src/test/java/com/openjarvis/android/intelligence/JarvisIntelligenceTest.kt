package com.openjarvis.android.intelligence

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class JarvisIntelligenceTest {
    @Test fun routesCommonTaskTypesToSpecialists() {
        assertEquals(AgentSpecialty.DEBUGGER, AgentSpecialty.route("Explain this stack trace"))
        assertEquals(AgentSpecialty.SOFTWARE_ENGINEER, AgentSpecialty.route("Refactor this Kotlin class"))
        assertEquals(AgentSpecialty.SCIENCE, AgentSpecialty.route("Tell me about astronomy"))
        assertEquals(AgentSpecialty.PERSONAL_ASSISTANT, AgentSpecialty.route("What time is it?"))
    }

    @Test fun unknownToolsAndUnapprovedWritesDoNotExecute() {
        var writeCount = 0
        val registry = JarvisToolRegistry().apply {
            register(FunctionalTool("write_note", "Write a note", ToolRisk.LOCAL_WRITE) { writeCount++; ToolResult("ok", "written") })
        }
        assertEquals("rejected", registry.execute("shell", JSONObject()).status)
        assertEquals("approval_required", registry.execute("write_note", JSONObject()).status)
        assertEquals(0, writeCount)
    }

    @Test fun toolResultsAreFedBackAndFinalResponseIsReported() = runBlocking {
        val runtime = FakeRuntime(listOf(
            "{\"type\":\"tool\",\"name\":\"clock\",\"arguments\":{}}",
            "The clock tool returned 12:30."
        ))
        val registry = JarvisToolRegistry().apply {
            register(FunctionalTool("clock", "Read the test clock", ToolRisk.READ_ONLY) { ToolResult("ok", "12:30") })
        }
        val memory = FakeMemory()
        val result = JarvisIntelligence(runtime, registry, memory).respond("What time is it?", {})
        assertEquals("The clock tool returned 12:30.", result.answer)
        assertEquals(listOf("clock"), result.toolActions)
        assertTrue(result.verified)
        assertEquals(2, runtime.prompts.size)
        assertTrue(runtime.prompts.last().contains("12:30"))
    }

    private class FakeRuntime(private val outputs: List<String>) : InferenceRuntime {
        var prompts = mutableListOf<String>()
        override val isReady = true
        override val activeModelName: String? = "test.gguf"
        override suspend fun load(model: File) = Unit
        override suspend fun setSystemInstruction(instruction: String) = Unit
        override fun generate(prompt: String, maxTokens: Int): Flow<String> {
            prompts += prompt
            return flowOf(outputs[prompts.size - 1])
        }
        override suspend fun unload() = Unit
        override fun close() = Unit
    }

    private class FakeMemory : ConversationMemory {
        override fun recentContext(limit: Int) = emptyList<Pair<String, String>>()
        override fun recall(query: String, limit: Int) = emptyList<String>()
        override fun rememberTurn(user: String, assistant: String) = Unit
    }
}
