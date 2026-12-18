package com.openjarvis.android.intelligence

import kotlinx.coroutines.flow.Flow
import java.io.File

/** Runtime boundary: JARVIS owns orchestration; inference engines only generate tokens. */
interface InferenceRuntime {
    val isReady: Boolean
    val activeModelName: String?
    suspend fun load(model: File)
    suspend fun setSystemInstruction(instruction: String)
    fun generate(prompt: String, maxTokens: Int = 512): Flow<String>
    suspend fun unload()
    fun close()
}

data class RuntimeSnapshot(
    val ready: Boolean,
    val modelName: String?,
    val state: String,
    val detail: String = "",
)
