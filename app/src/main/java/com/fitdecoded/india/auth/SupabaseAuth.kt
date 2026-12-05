package com.fitdecoded.india.auth

import com.fitdecoded.india.data.prefs.SecureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

class AuthException(message: String) : Exception(message)

@Serializable
data class Session(val accessToken: String, val refreshToken: String, val expiresAt: Long, val userId: String, val email: String?)

/**
 * Minimal Supabase Auth + Storage client over REST (no SDK). Optional: the app works fully without an account.
 * The publishable key is designed to ship in client apps; access is enforced by row-level security on the server.
 * The session is stored encrypted with the Android Keystore ([SecureStore]); passwords are never stored.
 */
class SupabaseAuth(private val baseUrl: String, private val apiKey: String, private val secure: SecureStore) {
    val configured: Boolean get() = baseUrl.startsWith("https://") && apiKey.isNotBlank()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS).build()
    private val jsonType = "application/json".toMediaType()
    private val refreshLock = Mutex()

    private val _session = MutableStateFlow(load())
    val session: StateFlow<Session?> = _session

    private fun load(): Session? = secure.get(KEY)?.let { runCatching { json.decodeFromString(Session.serializer(), it) }.getOrNull() }
    private fun save(s: Session?) { secure.put(KEY, s?.let { json.encodeToString(Session.serializer(), it) }); _session.value = s }

    sealed interface SignUpResult { data object SignedIn : SignUpResult; data object ConfirmEmail : SignUpResult }

    suspend fun signUp(email: String, password: String): SignUpResult {
        validate(email, password)
        val o = post("/auth/v1/signup", buildJsonObject { put("email", email.trim()); put("password", password) })
        return if (o["access_token"] != null) { save(parseSession(o)); SignUpResult.SignedIn } else SignUpResult.ConfirmEmail
    }

    suspend fun signIn(email: String, password: String) {
        validate(email, password)
        save(parseSession(post("/auth/v1/token?grant_type=password", buildJsonObject { put("email", email.trim()); put("password", password) })))
    }

    /** Exchanges a Google ID token (from Credential Manager) for a Supabase session. [rawNonce] is the un-hashed nonce. */
    suspend fun signInWithGoogle(idToken: String, rawNonce: String) {
        save(parseSession(post("/auth/v1/token?grant_type=id_token", buildJsonObject {
            put("provider", "google"); put("id_token", idToken); put("nonce", rawNonce)
        })))
    }

    suspend fun sendPasswordReset(email: String) {
        if (!EMAIL.matches(email.trim())) throw AuthException("Enter a valid email address")
        post("/auth/v1/recover", buildJsonObject { put("email", email.trim()) })
    }

    /** Returns a non-expired access token, refreshing it if needed. Signs out if the refresh token is rejected. */
    suspend fun accessToken(): String = refreshLock.withLock {
        val s = _session.value ?: throw AuthException("Please sign in first")
        if (s.expiresAt - 60 > System.currentTimeMillis() / 1000) return s.accessToken
        try {
            val fresh = parseSession(post("/auth/v1/token?grant_type=refresh_token", buildJsonObject { put("refresh_token", s.refreshToken) }))
            save(fresh); fresh.accessToken
        } catch (e: AuthException) {
            save(null); throw AuthException("Your session expired. Please sign in again.")
        }
    }

    suspend fun signOut() {
        runCatching { request(Request.Builder().url("$baseUrl/auth/v1/logout").post("{}".toRequestBody(jsonType)).bearer(accessToken()).build()) }
        save(null)
    }

    /** Deletes the cloud backup, then the account itself (server function `delete_user`, see docs/SUPABASE_SETUP.sql). */
    suspend fun deleteAccount() {
        val token = accessToken(); val uid = _session.value!!.userId
        runCatching { deleteObject(token, uid) }
        val resp = request(Request.Builder().url("$baseUrl/rest/v1/rpc/delete_user").post("{}".toRequestBody(jsonType)).bearer(token).build())
        if (resp.first == 404) throw AuthException("Account deletion isn't enabled on the server yet. Ask the developer to run the setup SQL.")
        if (resp.first !in 200..299) throw AuthException(errorText(resp.second) ?: "Couldn't delete the account (error ${resp.first})")
        save(null)
    }

    // ---------------- Cloud backup (Supabase Storage, private bucket "backups/<user id>/") ----------------
    data class CloudInfo(val sizeBytes: Long, val updatedAt: String)

    suspend fun uploadBackup(bytes: ByteArray) {
        val token = accessToken(); val uid = _session.value!!.userId
        val req = Request.Builder().url("$baseUrl/storage/v1/object/$BUCKET/$uid/$FILE")
            .header("x-upsert", "true").post(bytes.toRequestBody("application/octet-stream".toMediaType())).bearer(token).build()
        val (code, body) = request(req)
        if (code == 404 && body.contains("Bucket not found", true)) throw AuthException("Cloud backup isn't set up on the server yet (bucket missing).")
        if (code !in 200..299) throw AuthException(errorText(body) ?: "Upload failed (error $code)")
    }

    suspend fun downloadBackup(): ByteArray? {
        val token = accessToken(); val uid = _session.value!!.userId
        return withContext(Dispatchers.IO) {
            try {
                http.newCall(Request.Builder().url("$baseUrl/storage/v1/object/authenticated/$BUCKET/$uid/$FILE").get().bearer(token).build()).execute().use { r ->
                    when {
                        r.isSuccessful -> r.body?.bytes()
                        r.code == 400 || r.code == 404 -> null
                        else -> throw AuthException("Download failed (error ${r.code})")
                    }
                }
            } catch (e: IOException) { throw AuthException("No internet connection. Try again when you're online.") }
        }
    }

    suspend fun cloudInfo(): CloudInfo? {
        val token = accessToken(); val uid = _session.value!!.userId
        val body = buildJsonObject { put("prefix", uid); put("limit", 10) }
        val (code, text) = request(Request.Builder().url("$baseUrl/storage/v1/object/list/$BUCKET").post(body.toString().toRequestBody(jsonType)).bearer(token).build())
        if (code !in 200..299) return null
        val arr = runCatching { json.parseToJsonElement(text) as kotlinx.serialization.json.JsonArray }.getOrNull() ?: return null
        val o = arr.map { it.jsonObject }.firstOrNull { it["name"]?.jsonPrimitive?.content == FILE } ?: return null
        val size = o["metadata"]?.let { it as? JsonObject }?.get("size")?.jsonPrimitive?.longOrNull ?: 0
        return CloudInfo(size, o["updated_at"]?.jsonPrimitive?.content.orEmpty())
    }

    private suspend fun deleteObject(token: String, uid: String) {
        val body = buildJsonObject { put("prefixes", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("$uid/$FILE")) }) }
        request(Request.Builder().url("$baseUrl/storage/v1/object/$BUCKET").delete(body.toString().toRequestBody(jsonType)).bearer(token).build())
    }

    // ---------------- plumbing ----------------
    private fun Request.Builder.bearer(token: String) = header("Authorization", "Bearer $token")

    private suspend fun request(req: Request): Pair<Int, String> = withContext(Dispatchers.IO) {
        if (!configured) throw AuthException("Accounts aren't configured in this build.")
        try {
            http.newCall(req.newBuilder().header("apikey", apiKey).build()).execute().use { r: Response -> r.code to (r.body?.string().orEmpty()) }
        } catch (e: IOException) { throw AuthException("No internet connection. Try again when you're online.") }
    }

    private suspend fun post(path: String, body: JsonObject): JsonObject {
        val (code, text) = request(Request.Builder().url(baseUrl + path).post(body.toString().toRequestBody(jsonType)).build())
        if (code !in 200..299) throw AuthException(friendly(errorText(text), code))
        return runCatching { json.parseToJsonElement(text).jsonObject }.getOrElse { JsonObject(emptyMap()) }
    }

    private fun errorText(text: String): String? = runCatching {
        val o = json.parseToJsonElement(text).jsonObject
        (o["msg"] ?: o["error_description"] ?: o["message"] ?: o["error"])?.jsonPrimitive?.content
    }.getOrNull()

    private fun friendly(msg: String?, code: Int): String = when {
        msg == null -> "Something went wrong (error $code). Please try again."
        msg.contains("Invalid login credentials", true) -> "Wrong email or password."
        msg.contains("Email not confirmed", true) -> "Please confirm your email first. Check your inbox for the link."
        msg.contains("already registered", true) || msg.contains("already been registered", true) -> "An account with this email already exists. Try signing in."
        msg.contains("rate limit", true) || code == 429 -> "Too many attempts. Please wait a few minutes and try again."
        msg.contains("Password should be", true) -> msg
        msg.contains("provider is not enabled", true) || msg.contains("Unsupported provider", true) -> "Google sign-in isn't enabled on the server yet."
        else -> msg
    }

    private fun parseSession(o: JsonObject): Session {
        val token = o["access_token"]?.jsonPrimitive?.content ?: throw AuthException("Sign-in failed. Please try again.")
        val user = o["user"]?.jsonObject
        val expiresIn = o["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600
        return Session(token, o["refresh_token"]?.jsonPrimitive?.content.orEmpty(), System.currentTimeMillis() / 1000 + expiresIn,
            user?.get("id")?.jsonPrimitive?.content.orEmpty(), user?.get("email")?.jsonPrimitive?.content)
    }

    private fun validate(email: String, password: String) {
        if (!EMAIL.matches(email.trim())) throw AuthException("Enter a valid email address")
        if (password.length < 8) throw AuthException("Password must be at least 8 characters")
    }

    companion object {
        private const val KEY = "supabase_session"
        private const val BUCKET = "backups"
        private const val FILE = "fitdecoded.fdbackup"
        private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$")
    }
}
