package com.openjarvis.android.intelligence

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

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

    @Test fun toolParametersAreValidatedBeforeExecutionOrApproval() {
        var calls = 0
        var approvalCalls = 0
        val registry = JarvisToolRegistry { _, _ -> approvalCalls++; true }.apply {
            register(FunctionalTool("write_note", "Write a note", ToolRisk.LOCAL_WRITE,
                listOf(ToolParameter("text", ToolValueType.STRING, maxLength = 10))) {
                calls++
                ToolResult("ok", "written")
            })
        }

        assertEquals("invalid_input", registry.execute("write_note", JSONObject().put("text", 4)).status)
        assertEquals("invalid_input", registry.execute("write_note", JSONObject().put("text", "longer than ten")).status)
        assertEquals("invalid_input", registry.execute("write_note", JSONObject().put("text", "ok").put("extra", true)).status)
        assertEquals(0, approvalCalls)
        assertEquals(0, calls)
        assertEquals("ok", registry.execute("write_note", JSONObject().put("text", "safe")).status)
        assertEquals(1, approvalCalls)
        assertEquals(1, calls)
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
        assertFalse("Model-generated prose is not independently verified", result.verified)
        assertEquals(2, runtime.prompts.size)
        assertTrue(runtime.prompts.last().contains("12:30"))
    }

    @Test fun approvalDeniedIsPassedBackWithoutExecutingWrite() = runBlocking {
        var writes = 0
        val registry = JarvisToolRegistry().apply {
            register(FunctionalTool("write_note", "Write note", ToolRisk.LOCAL_WRITE) {
                writes++
                ToolResult("ok", "written")
            })
        }
        val runtime = FakeRuntime(listOf(
            "{\"type\":\"tool\",\"name\":\"write_note\",\"arguments\":{}}",
            "The note was not saved because approval was not granted."
        ))
        val result = JarvisIntelligence(runtime, registry, FakeMemory()).respond("Save this", {})

        assertEquals(0, writes)
        assertEquals(listOf("write_note"), result.toolActions)
        assertTrue(runtime.prompts.last().contains("approval_required"))
        assertFalse(result.verified)
    }

    @Test fun cancellationInterruptsTokenCollection() {
        val runtime = FakeRuntime(listOf("first"), chunkOutput = true)
        val checks = AtomicInteger()
        try {
            runBlocking {
                JarvisIntelligence(runtime, JarvisToolRegistry(), FakeMemory()).respond("cancel", {}, {
                    checks.incrementAndGet() >= 3
                })
            }
            fail("Expected cancellation")
        } catch (_: kotlinx.coroutines.CancellationException) {
            assertEquals(1, runtime.prompts.size)
        }
    }

    @Test fun malformedToolJsonIsReturnedAsUntrustedPlainText() = runBlocking {
        val raw = "This is malformed: {not a tool call}"
        val result = JarvisIntelligence(FakeRuntime(listOf(raw)), JarvisToolRegistry(), FakeMemory()).respond("Hi", {})
        assertEquals(raw, result.answer)
        assertTrue(result.toolActions.isEmpty())
        assertFalse(result.verified)
    }

    @Test fun approvedMemoryAndRecentContextAreIncludedInTheModelPrompt() = runBlocking {
        val runtime = FakeRuntime(listOf("I will keep it concise."))
        val memory = FakeMemory(
            context = listOf("user" to "Please be brief."),
            recalled = listOf("User prefers concise replies.")
        )
        JarvisIntelligence(runtime, JarvisToolRegistry(), memory).respond("Explain this", {})
        assertTrue(runtime.prompts.single().contains("Please be brief."))
        assertTrue(runtime.prompts.single().contains("User prefers concise replies."))
    }

    private class FakeRuntime(private val outputs: List<String>, private val chunkOutput: Boolean = false) : InferenceRuntime {
        var prompts = mutableListOf<String>()
        override val isReady = true
        override val activeModelName: String? = "test.gguf"
        override suspend fun load(model: File) = Unit
        override suspend fun setSystemInstruction(instruction: String) = Unit
        override fun generate(prompt: String, maxTokens: Int): Flow<String> {
            prompts += prompt
            val output = outputs[prompts.size - 1]
            return if (chunkOutput) flow { output.forEach { emit(it.toString()) } } else flowOf(output)
        }
        override suspend fun unload() = Unit
        override fun close() = Unit
    }

    private class FakeMemory(
        private val context: List<Pair<String, String>> = emptyList(),
        private val recalled: List<String> = emptyList(),
    ) : ConversationMemory {
        override fun recentContext(limit: Int) = context.takeLast(limit)
        override fun recall(query: String, limit: Int) = recalled.take(limit)
    }
}
