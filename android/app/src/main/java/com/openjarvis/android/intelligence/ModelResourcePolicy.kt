package com.openjarvis.android.intelligence

/** Conservative device resource gates for on-device GGUF files. Values are estimates, not runtime guarantees. */
object ModelResourcePolicy {
    const val STORAGE_HEADROOM_BYTES = 512L * 1024 * 1024
    const val MAX_MODEL_BYTES = 4L * 1024 * 1024 * 1024
    private const val MIN_AVAILABLE_RAM_BYTES = 2_500L * 1024 * 1024

    fun storageIssue(modelBytes: Long, availableBytes: Long): String? {
        if (modelBytes <= 0) return "The model size is unknown or invalid."
        if (modelBytes > MAX_MODEL_BYTES) return "Models larger than 4 GB are not supported by this phone profile."
        if (availableBytes < modelBytes + STORAGE_HEADROOM_BYTES)
            return "Not enough free storage. Keep at least 512 MB free after adding the model."
        return null
    }

    fun loadIssue(modelBytes: Long, availableRamBytes: Long, lowMemory: Boolean, thermalStatus: Int): String? {
        if (modelBytes <= 0 || modelBytes > MAX_MODEL_BYTES) return "The model size is invalid or exceeds the 4 GB safety limit."
        if (thermalStatus >= 4) return "The device is too hot to load a local model. Let it cool and try again."
        if (lowMemory) return "Android reports low memory. Close other apps before loading this model."
        val requiredRam = maxOf(MIN_AVAILABLE_RAM_BYTES, modelBytes * 2)
        if (availableRamBytes < requiredRam)
            return "JARVIS estimates at least ${requiredRam / (1024 * 1024)} MB free RAM for this model; Android currently reports ${availableRamBytes / (1024 * 1024)} MB."
        return null
    }
}
