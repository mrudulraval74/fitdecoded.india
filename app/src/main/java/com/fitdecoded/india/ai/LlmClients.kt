package com.fitdecoded.india.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class AiException(message: String) : Exception(message)

/** Minimal provider-agnostic LLM interface. imageJpegBase64 is optional (vision). */
interface LlmClient {
    suspend fun generate(system: String, prompt: String, imageJpegBase64: String? = null, json: Boolean = false, maxOutputTokens: Int? = null): String
}

private val http = OkHttpClient.Builder()
    .connectTimeout(12, TimeUnit.SECONDS).readTimeout(75, TimeUnit.SECONDS).writeTimeout(30, TimeUnit.SECONDS).callTimeout(80, TimeUnit.SECONDS)
    .build()
private val JSON_MT = "application/json".toMediaType()
internal val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

/** Google Gemini REST API. The API key is sent only in a header, never logged. */
class GeminiClient(private val apiKey: String, private val model: String) : LlmClient {
    override suspend fun generate(system: String, prompt: String, imageJpegBase64: String?, json: Boolean, maxOutputTokens: Int?): String = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") { putJsonArray("parts") { add(buildJsonObject { put("text", system) }) } }
            putJsonArray("contents") {
                add(buildJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        if (imageJpegBase64 != null) add(buildJsonObject {
                            putJsonObject("inline_data") { put("mime_type", "image/jpeg"); put("data", imageJpegBase64) }
                        })
                        add(buildJsonObject { put("text", prompt) })
                    }
                })
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.3)
                maxOutputTokens?.let { put("maxOutputTokens", it.coerceIn(128, 8192)) }
                if (json) put("responseMimeType", "application/json")
            }
        }
        val payload = body.toString()
        // 5xx (usually 503 "model overloaded") is temporary on Google's side and often hits one model while others
        // are free: retry once, then move down a chain of capable flash models. Flash-lite is the last resort because
        // it is much weaker at recognising food in photos.
        val models = (listOf(model) + FALLBACK_CHAIN).distinct()
        var last: AiException? = null
        for (m in models) {
            for (attempt in 0 until 2) {
                if (attempt > 0) kotlinx.coroutines.delay(1200L)
                try {
                    return@withContext call(m, payload)
                } catch (e: Transient) {
                    last = AiException(e.message ?: "Gemini is busy right now")
                }
            }
        }
        throw last ?: AiException("Gemini is busy right now")
    }

    private class Transient(message: String) : Exception(message)

    private fun call(m: String, payload: String): String {
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toRequestBody(JSON_MT)).build()
        val resp = try { http.newCall(req).execute() } catch (e: java.io.IOException) {
            throw AiException("Can't reach Gemini. Check your internet connection and try again.")
        }
        resp.use {
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) when (resp.code) {
                400, 403 -> throw AiException("Gemini rejected the request. Check your API key in Settings › AI.")
                404 -> throw Transient("Gemini model \"$m\" isn't available.")
                429 -> throw AiException("Gemini rate limit reached. Try again in a minute.")
                in 500..599 -> throw Transient("Gemini is busy right now (error ${resp.code}). Please try again in a minute, or pick items from the food DB.")
                else -> throw AiException("Gemini error ${resp.code}")
            }
            val root = lenientJson.parseToJsonElement(text).jsonObject
            return root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
                ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() }
                ?.takeIf { it.isNotBlank() } ?: throw AiException("Gemini returned no answer")
        }
    }

    companion object {
        const val FALLBACK_MODEL = "gemini-flash-lite-latest"
        /** Tried in order after the user's chosen model when Google reports it busy or unavailable. */
        val FALLBACK_CHAIN = listOf("gemini-3.5-flash", "gemini-flash-latest", "gemini-3.8-flash", FALLBACK_MODEL)
    }
}

/** Ollama local server (/api/chat). Runs on the user's own computer/LAN, so data stays private. */
class OllamaClient(private val baseUrl: String, private val model: String) : LlmClient {
    companion object {
        /** Plain HTTP is only acceptable inside the user's own network. */
        fun isAllowedUrl(url: String): Boolean {
            val u = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
            val scheme = u.scheme?.lowercase() ?: return false
            if (scheme == "https") return true
            if (scheme != "http") return false
            val h = u.host?.lowercase() ?: return false
            return h == "localhost" || h.startsWith("10.") || h.startsWith("192.168.") || h.startsWith("127.") ||
                Regex("""^172\.(1[6-9]|2\d|3[01])\.""").containsMatchIn(h) || h.endsWith(".local")
        }
    }

    override suspend fun generate(system: String, prompt: String, imageJpegBase64: String?, json: Boolean, maxOutputTokens: Int?): String = withContext(Dispatchers.IO) {
        if (!isAllowedUrl(baseUrl)) throw AiException("For your privacy, Ollama over plain http:// is only allowed on your local network (e.g. 192.168.x.x). Use https:// for other hosts.")
        val body = buildJsonObject {
            put("model", model); put("stream", false)
            maxOutputTokens?.let { putJsonObject("options") { put("num_predict", it.coerceIn(128, 8192)) } }
            if (json) put("format", "json")
            putJsonArray("messages") {
                add(buildJsonObject { put("role", "system"); put("content", system) })
                add(buildJsonObject {
                    put("role", "user"); put("content", prompt)
                    if (imageJpegBase64 != null) put("images", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(imageJpegBase64)) })
                })
            }
        }
        val req = Request.Builder().url(baseUrl.trimEnd('/') + "/api/chat").post(body.toString().toRequestBody(JSON_MT)).build()
        try {
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw AiException("Ollama error ${resp.code}. Is the model \"$model\" pulled?")
                (lenientJson.parseToJsonElement(text) as JsonObject)["message"]?.jsonObject?.get("content")?.jsonPrimitive?.content
                    ?: throw AiException("Ollama returned no answer")
            }
        } catch (e: java.io.IOException) {
            throw AiException("Can't reach Ollama at $baseUrl. Check that it's running and reachable on your network.")
        }
    }
}
