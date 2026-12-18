package com.openjarvis.android.intelligence

data class ModelDescriptor(
    val id: String,
    val title: String,
    val repository: String,
    val filename: String,
    val downloadUrl: String,
    val estimatedBytes: Long,
    val format: String,
    val license: String,
    val notes: String,
)

/** Curated opt-in starter; model files are never bundled in the APK or downloaded automatically. */
object ModelCatalog {
    val starter = ModelDescriptor(
        id = "qwen2.5-1.5b-instruct-q4km",
        title = "Qwen2.5 1.5B Instruct · Q4_K_M",
        repository = "Qwen/Qwen2.5-1.5B-Instruct-GGUF",
        filename = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
        downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf?download=true",
        estimatedBytes = 1_120_000_000L,
        format = "GGUF · Q4_K_M · 1.5B parameters",
        license = "Apache-2.0",
        notes = "About 1.12 GB download. Reserve at least 3 GB free storage and expect several GB of RAM use depending on context and device. Small local model quality is below frontier services.",
    )
}
