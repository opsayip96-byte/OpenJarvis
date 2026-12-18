package com.openjarvis.android

import org.json.JSONArray
import org.json.JSONObject
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

data class ImageAttachment(val mimeType: String, val bytes: ByteArray)

class AiClient(private val baseUrl: String, private val model: String, private val apiKey: String) {
    fun reply(prompt: String, history: List<ChatLine>, image: ImageAttachment? = null,
              onConnection: (HttpURLConnection) -> Unit = {}): String {
        require(baseUrl.startsWith("https://")) { "AI endpoint must use HTTPS." }
        require(model.isNotBlank() && apiKey.isNotBlank()) { "Configure the AI endpoint, model and API key in Settings." }
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content",
            "You are JARVIS, a capable and honest Android assistant. Be concise and helpful. " +
            "You cannot directly execute arbitrary shell commands or control the phone unless a supported app action is explicitly provided. " +
            "Never claim an action was completed when it was not."))
        history.takeLast(12).forEach { messages.put(JSONObject().put("role", it.role).put("content", it.body)) }
        val userContent: Any = if (image == null) prompt else JSONArray()
            .put(JSONObject().put("type", "text").put("text", prompt))
            .put(JSONObject().put("type", "image_url").put("image_url", JSONObject()
                .put("url", "data:${image.mimeType};base64,${Base64.encodeToString(image.bytes, Base64.NO_WRAP)}")))
        messages.put(JSONObject().put("role", "user").put("content", userContent))
        val payload = JSONObject().put("model", model).put("messages", messages).put("temperature", 0.6).put("max_tokens", 900)
        val connection = (URL(baseUrl.trimEnd('/') + "/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 15000; readTimeout = 90000; doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json")
        }
        onConnection(connection)
        try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException(safeProviderError(code))
            val body = connection.inputStream.use { it.readUtf8Limited(2 * 1024 * 1024) }
            val content = JSONObject(body).getJSONArray("choices").getJSONObject(0).getJSONObject("message").opt("content")
            return when (content) {
                is String -> content
                is JSONArray -> (0 until content.length()).mapNotNull { content.optJSONObject(it)?.optString("text") }.joinToString("\n")
                else -> "The AI provider returned an empty response."
            }.ifBlank { "The AI provider returned an empty response." }
        } finally { connection.disconnect() }
    }

    internal fun safeProviderError(code: Int): String = when (code) {
        401, 403 -> "The AI endpoint rejected these credentials (HTTP $code). Check the endpoint and key in Settings."
        404 -> "The configured AI endpoint or model was not found (HTTP 404). Check its URL and model ID."
        408, 504 -> "The AI endpoint timed out (HTTP $code). Try again when the connection is stable."
        429 -> "The AI endpoint rate limit was reached (HTTP 429). Wait and retry; JARVIS will not switch models automatically."
        in 500..599 -> "The AI endpoint is temporarily unavailable (HTTP $code). Try again later."
        else -> "The AI endpoint returned HTTP $code. Check its configuration and try again."
    }
}

private fun InputStream.readUtf8Limited(maxBytes: Int): String {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        require(output.size() + count <= maxBytes) { "AI response exceeded the 2 MB safety limit." }
        output.write(buffer, 0, count)
    }
    return output.toByteArray().toString(Charsets.UTF_8)
}
