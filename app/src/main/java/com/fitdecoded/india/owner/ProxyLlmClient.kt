package com.fitdecoded.india.owner

import com.fitdecoded.india.ai.AiException
import com.fitdecoded.india.ai.LlmClient
import com.fitdecoded.india.domain.WebSources
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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

    /** The websites behind the last answer, when the server searched the internet for it ("food_web" only). */
    var lastWeb: WebSources? = null
        private set

    override suspend fun generate(system: String, prompt: String, imageJpegBase64: String?, json: Boolean, maxOutputTokens: Int?): String {
        lastWeb = null
        val body = buildJsonObject {
            put("device_id", owner.deviceId); put("feature", feature)
            put("system", system); put("prompt", prompt); put("json", json)
            if (imageJpegBase64 != null) put("image_base64", imageJpegBase64)
        }
        val (code, text) = try { owner.postAi(body) } catch (e: java.io.IOException) {
            android.util.Log.w("FD-AI", "ai-proxy request failed ($feature)", e)
            throw AiException(networkMessage(e))
        }
        val o = runCatching { this.json.parseToJsonElement(text) as JsonObject }.getOrNull()
        val error = o?.get("error")?.jsonPrimitive?.contentOrNull
        val errCode = o?.get("code")?.jsonPrimitive?.contentOrNull
        owner.updateAllowance(o?.get("allowance") as? JsonObject, o?.get("usage") as? JsonObject)
        if (code in 200..299) {
            lastWeb = webSources(o)
            return o?.get("text")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: throw AiException("The AI returned no answer")
        }
        // Function not deployed yet (gateway 404 has no "error" field), server key not set, or the server key's
        // Gemini credits are used up: use the build's key.
        val notReady = (code == 404 && error == null) || errCode == "not_configured" || errCode == "unknown_device" ||
            errCode == "provider_billing"
        if (notReady && fallback != null) {
            if (errCode == "unknown_device") owner.helloSoon({ null }, { null })
            return fallback.generate(system, prompt, imageJpegBase64, json, maxOutputTokens)
        }
        throw AiException(error ?: "The AI service had a problem (error $code). Please try again.")
    }
}

/** The "sources" and "search_html" of a server answer; null when it didn't search. Only https links are kept. */
internal fun webSources(o: JsonObject?): WebSources? {
    val list = (o?.get("sources") as? JsonArray).orEmpty().mapNotNull { el ->
        val s = el as? JsonObject ?: return@mapNotNull null
        val uri = (s["uri"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
        WebSources.Source((s["title"] as? JsonPrimitive)?.contentOrNull?.ifBlank { null } ?: "Website", uri)
    }
    if (list.isEmpty()) return null
    return WebSources(list, (o?.get("search_html") as? JsonPrimitive)?.contentOrNull?.ifBlank { null })
}

/** Says what went wrong with the connection to the AI service, so "can't reach" isn't a dead end. */
internal fun networkMessage(e: java.io.IOException): String = when (e) {
    is java.net.SocketTimeoutException, is java.io.InterruptedIOException ->
        "The AI took too long to answer. Please try again; a clearer or smaller photo is quicker."
    is java.net.UnknownHostException -> "No internet connection. Check Wi-Fi or mobile data and try again."
    is javax.net.ssl.SSLException -> "A secure connection to the AI service couldn't be made. If you're on public Wi-Fi, try mobile data."
    else -> "Can't reach the AI service (${e.javaClass.simpleName}). Check your internet connection and try again."
}
