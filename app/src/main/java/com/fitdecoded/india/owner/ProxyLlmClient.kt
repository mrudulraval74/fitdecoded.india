package com.fitdecoded.india.owner

import com.fitdecoded.india.ai.AiException
import com.fitdecoded.india.ai.LlmClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * The app's built-in AI, through the owner's ai-proxy edge function. The Gemini key stays on the server, which
 * applies the owner's limits and logs usage. [fallback] (the build's own key, if any) is used only while the
 * proxy isn't deployed yet, so AI keeps working during setup.
 */
class ProxyLlmClient(
    private val owner: OwnerSync,
    private val feature: String,
    private val fallback: LlmClient?,
) : LlmClient {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun generate(system: String, prompt: String, imageJpegBase64: String?, json: Boolean): String {
        val body = buildJsonObject {
            put("device_id", owner.deviceId); put("feature", feature)
            put("system", system); put("prompt", prompt); put("json", json)
            if (imageJpegBase64 != null) put("image_base64", imageJpegBase64)
        }
        val (code, text) = try { owner.postAi(body) } catch (e: java.io.IOException) {
            throw AiException("Can't reach the AI service. Check your internet connection and try again.")
        }
        val o = runCatching { this.json.parseToJsonElement(text) as JsonObject }.getOrNull()
        val error = o?.get("error")?.jsonPrimitive?.contentOrNull
        val errCode = o?.get("code")?.jsonPrimitive?.contentOrNull
        if (code in 200..299) {
            return o?.get("text")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: throw AiException("The AI returned no answer")
        }
        // Function not deployed yet (gateway 404 has no "error" field), server key not set, or the server key's
        // Gemini credits are used up: use the build's key.
        val notReady = (code == 404 && error == null) || errCode == "not_configured" || errCode == "unknown_device" ||
            errCode == "provider_billing"
        if (notReady && fallback != null) {
            if (errCode == "unknown_device") owner.helloSoon({ null }, { null })
            return fallback.generate(system, prompt, imageJpegBase64, json)
        }
        throw AiException(error ?: "The AI service had a problem (error $code). Please try again.")
    }
}
