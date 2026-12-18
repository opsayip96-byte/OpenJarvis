package com.openjarvis.android.intelligence

import android.content.Context
import com.arm.aichat.AiChat
import com.arm.aichat.InferenceEngine
import com.arm.aichat.isModelLoaded
import kotlinx.coroutines.flow.Flow
import java.io.File

/** GGUF inference backed by the Arm Android binding for llama.cpp. */
class LlamaCppRuntime(context: Context) : InferenceRuntime {
    private val appContext = context.applicationContext
    @Volatile private var engine: InferenceEngine? = null
    @Volatile private var modelName: String? = null

    override val isReady: Boolean
        get() = engine?.state?.value?.isModelLoaded == true
    override val activeModelName: String? get() = modelName

    override suspend fun load(model: File) {
        require(model.isFile && model.canRead()) { "Selected GGUF model is missing or unreadable." }
        val instance = engine ?: AiChat.getInferenceEngine(appContext).also { engine = it }
        instance.loadModel(model.absolutePath)
        modelName = model.name
    }

    override suspend fun setSystemInstruction(instruction: String) {
        checkNotNull(engine) { "Load a local model first." }.setSystemPrompt(instruction)
    }

    override fun generate(prompt: String, maxTokens: Int): Flow<String> {
        val instance = checkNotNull(engine) { "Load a local model first." }
        check(instance.state.value.isModelLoaded) { "The local model is not ready." }
        return instance.sendUserPrompt(prompt, maxTokens)
    }

    override suspend fun unload() {
        engine?.cleanUp()
        modelName = null
    }

    override fun close() {
        engine?.destroy()
        engine = null
        modelName = null
    }
}
