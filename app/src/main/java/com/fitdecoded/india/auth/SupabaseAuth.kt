package com.fitdecoded.india.auth

import com.fitdecoded.india.domain.PasswordRules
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

open class AuthException(message: String) : Exception(message)

/** Sign-in was refused because the address hasn't been confirmed yet. */
class EmailNotConfirmedException : AuthException("Please confirm your email first. Check your inbox for the link.")

@Serializable
data class Session(val accessToken: String, val refreshToken: String, val expiresAt: Long, val userId: String, val email: String?)

/**
 * Minimal Supabase Auth + Storage client over REST (no SDK). Signing in is required to use the app; fitness data still lives on the phone.
 * The publishable key is designed to ship in client apps; access is enforced by row-level security on the server.
 * The session is stored encrypted with the Android Keystore ([SecureStore]); passwords are never stored.
 */
class SupabaseAuth(private val baseUrl: String, private val apiKey: String, private val secure: SecureStore) {
    /** False unless accounts are enabled for this build (local.properties: accounts.enabled=true) and Supabase is set. */
    val configured: Boolean get() = com.fitdecoded.india.BuildConfig.ACCOUNTS_ENABLED && baseUrl.startsWith("https://") && apiKey.isNotBlank()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    // The ping finds a connection that died while the app sat idle (mobile networks drop them silently); without it
    // the first sign-in after a while waited the whole read timeout and then said "No internet" (FIT-52, A-07).
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS).connectionPool(okhttp3.ConnectionPool(5, 60, TimeUnit.SECONDS)).build()
    /** Sign-in, sign-up and reset are small requests: answer within about 20 s instead of waiting two minutes. */
    private val quickHttp = http.newBuilder().readTimeout(20, TimeUnit.SECONDS).writeTimeout(20, TimeUnit.SECONDS).build()
    private val jsonType = "application/json".toMediaType()
    private val refreshLock = Mutex()

    /**
     * Every `container.repo` / `container.settings` asks for the data owner, and reading it from [secure] means a
     * Keystore decryption (slow, and on the main thread while a screen draws). It never changes once set, so it is
     * read once. A failed read isn't remembered: it is tried again next time.
     */
    @Volatile private var cachedOwner: String? = null

    private val _session = MutableStateFlow(load())
    val session: StateFlow<Session?> = _session

    private fun load(): Session? = secure.get(KEY)?.let { runCatching { json.decodeFromString(Session.serializer(), it) }.getOrNull() }
    private fun save(s: Session?) {
        secure.put(KEY, s?.let { json.encodeToString(Session.serializer(), it) })
        if (s != null && dataOwner() == null) claimData(s.userId)
        _session.value = s
    }

    /**
     * The first account that used this installation keeps using its original local files for backward compatibility.
     * Other accounts receive separate, account-scoped files. The owner marker remains until app data is erased.
     */
    fun dataOwner(): String? = cachedOwner ?: secure.get(OWNER_KEY)?.also { cachedOwner = it }
    fun claimData(userId: String) { secure.put(OWNER_KEY, userId); cachedOwner = userId }

    init { _session.value?.let { if (dataOwner() == null) claimData(it.userId) } }

    sealed interface SignUpResult { data object SignedIn : SignUpResult; data object ConfirmEmail : SignUpResult }

    /**
     * Result of opening an emailed link (fitdecoded://auth-callback). Kept until the auth screen has dealt
     * with it, so the sign-in screen shows even if the user skipped sign-in earlier.
     */
    sealed interface Callback {
        data class Notice(val email: String?, val message: String) : Callback
        data class Recovery(val accessToken: String, val email: String?) : Callback
        data class Failed(val message: String) : Callback
    }
    private val _callback = MutableStateFlow<Callback?>(null)
    val callback: StateFlow<Callback?> = _callback
    fun consumeCallback() { _callback.value = null }
    fun notice(email: String?, message: String) { _callback.value = Callback.Notice(email, message) }

    /**
     * Handles a confirmation or password-reset link. Supabase puts the outcome in the URL fragment.
     * A confirmed sign-up does not sign in: the user signs in with their password next, as intended.
     */
    fun handleCallback(uri: android.net.Uri): Boolean {
        if (uri.scheme != "fitdecoded" || uri.host != "auth-callback") return false
        val p = (uri.encodedFragment.orEmpty() + "&" + uri.encodedQuery.orEmpty()).split('&').mapNotNull {
            val i = it.indexOf('='); if (i <= 0) null else it.substring(0, i) to java.net.URLDecoder.decode(it.substring(i + 1), "UTF-8")
        }.toMap()
        val token = p["access_token"]
        _callback.value = when {
            p["error"] != null || p["error_code"] != null -> Callback.Failed(
                if (p["error_code"] == "otp_expired" || p["error_description"].orEmpty().contains("expired", true))
                    "That link has expired or was already used. Sign in below. If your email isn't confirmed yet, we'll offer to send a new link."
                else p["error_description"] ?: "That link didn't work. Please try again.")
            token != null && p["type"] == "recovery" -> Callback.Recovery(token, emailFromJwt(token))
            token != null -> Callback.Notice(emailFromJwt(token), "Email confirmed. Sign in to continue.")
            else -> return false
        }
        return true
    }

    private fun emailFromJwt(token: String): String? = runCatching {
        val payload = String(java.util.Base64.getUrlDecoder().decode(token.split('.')[1]))
        json.parseToJsonElement(payload).jsonObject["email"]?.jsonPrimitive?.content
    }.getOrNull()

    private fun withRedirect(path: String) = path + (if ('?' in path) "&" else "?") + "redirect_to=" + java.net.URLEncoder.encode(REDIRECT, "UTF-8")

    suspend fun signUp(email: String, password: String): SignUpResult {
        if (!EMAIL.matches(email.trim())) throw AuthException("Enter a valid email address")
        PasswordRules.problem(password, email)?.let { throw AuthException(it) }
        val o = post(withRedirect("/auth/v1/signup"), buildJsonObject { put("email", email.trim()); put("password", password) })
        if (o["access_token"] != null) { save(parseSession(o)); return SignUpResult.SignedIn }
        // With confirmation on, Supabase answers an already-registered address with a user that has no identities.
        val ids = (o["identities"] ?: o["user"]?.jsonObject?.get("identities")) as? kotlinx.serialization.json.JsonArray
        if (ids != null && ids.isEmpty()) throw AuthException("An account with this email already exists. Sign in, or use Forgot password.")
        return SignUpResult.ConfirmEmail
    }

    /** Sends the sign-up confirmation link again. */
    suspend fun resendConfirmation(email: String) {
        if (!EMAIL.matches(email.trim())) throw AuthException("Enter a valid email address")
        post(withRedirect("/auth/v1/resend"), buildJsonObject { put("type", "signup"); put("email", email.trim()) })
    }

    /** Sets a new password using the short-lived token from a password-reset link. */
    suspend fun updatePassword(recoveryToken: String, newPassword: String) {
        PasswordRules.problem(newPassword, emailFromJwt(recoveryToken).orEmpty())?.let { throw AuthException(it) }
        val body = buildJsonObject { put("password", newPassword) }.toString().toRequestBody(jsonType)
        val (code, text) = request(Request.Builder().url("$baseUrl/auth/v1/user").put(body).bearer(recoveryToken).build())
        if (code !in 200..299) throw AuthException(friendly(errorText(text), code))
        // Someone who knew the old password may still be signed in elsewhere, so every other session ends too.
        // The new password is already saved, so a failure here must not look like the change failed.
        runCatching { request(Request.Builder().url("$baseUrl/auth/v1/logout?scope=others").post("{}".toRequestBody(jsonType)).bearer(recoveryToken).build()) }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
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
        post(withRedirect("/auth/v1/recover"), buildJsonObject { put("email", email.trim()) })
    }

    /** Returns a non-expired access token, refreshing it if needed. Signs out if the refresh token is rejected. */
    suspend fun accessToken(): String = refreshLock.withLock {
        val s = _session.value ?: throw AuthException("Please sign in first")
        if (s.expiresAt - 60 > System.currentTimeMillis() / 1000) return s.accessToken
        // Offline, a timeout or a server hiccup must not sign the user out (that also switched the app to another
        // account's local data): only a refresh token the server rejects ends the session.
        val body = buildJsonObject { put("refresh_token", s.refreshToken) }.toString().toRequestBody(jsonType)
        val (code, text) = request(Request.Builder().url("$baseUrl/auth/v1/token?grant_type=refresh_token").post(body).build())
        if (code in 200..299) {
            val fresh = parseSession(runCatching { json.parseToJsonElement(text).jsonObject }.getOrElse { throw AuthException("Couldn't refresh the session. Try again.") })
            save(fresh); return fresh.accessToken
        }
        if (refreshRejected(code, text)) { save(null); throw AuthException("Your session expired. Please sign in again.") }
        throw AuthException("Couldn't reach the server (error $code). Try again shortly.")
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
        if (body.contains("Bucket not found", true)) throw AuthException("Cloud sync isn't set up on the server yet. The developer needs to run the Supabase setup script.")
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
        // Null means "no cloud copy yet" and lets sync upload over whatever is there, so a failed check must never
        // look like that: a server hiccup would have replaced another device's data with this phone's.
        if (text.contains("Bucket not found", true)) throw AuthException("Cloud sync isn't set up on the server yet. The developer needs to run the Supabase setup script.")
        if (code !in 200..299) throw AuthException("Couldn't check the cloud copy (error $code). Will try again shortly.")
        val arr = runCatching { json.parseToJsonElement(text) as kotlinx.serialization.json.JsonArray }.getOrNull()
            ?: throw AuthException("Couldn't check the cloud copy. Will try again shortly.")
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

    private suspend fun request(req: Request, quick: Boolean = false): Pair<Int, String> = withContext(Dispatchers.IO) {
        if (!configured) throw AuthException("Accounts aren't configured in this build.")
        try {
            (if (quick) quickHttp else http).newCall(req.newBuilder().header("apikey", apiKey).build()).execute().use { r: Response -> r.code to (r.body?.string().orEmpty()) }
        } catch (e: java.io.InterruptedIOException) {
            // A timeout: drop pooled connections so the next try opens a fresh one, and don't blame the user's internet.
            http.connectionPool.evictAll()
            throw AuthException("The server took too long to answer. Please try again.")
        } catch (e: IOException) {
            http.connectionPool.evictAll()
            throw AuthException("No internet connection. Try again when you're online.")
        }
    }

    private suspend fun post(path: String, body: JsonObject): JsonObject {
        val (code, text) = request(Request.Builder().url(baseUrl + path).post(body.toString().toRequestBody(jsonType)).build(), quick = true)
        if (code !in 200..299) {
            val msg = errorText(text)
            if (msg?.contains("Email not confirmed", true) == true || text.contains("email_not_confirmed")) throw EmailNotConfirmedException()
            throw AuthException(friendly(msg, code))
        }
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
        msg.contains("you can only request this after", true) -> "Please wait a minute, then try again. If you already got an email from us, open its link."
        msg.contains("rate limit", true) || code == 429 -> "Too many attempts. Please wait a few minutes and try again."
        msg.contains("Error sending recovery", true) -> "We couldn't send the reset email. Please try again in a few minutes."
        msg.contains("Error sending", true) -> "We couldn't send the email. Please try again in a few minutes."
        msg.contains("Password should be", true) -> msg
        // Leaked-password protection (Supabase checks HaveIBeenPwned): the password appeared in a data breach.
        msg.contains("known to be weak", true) || msg.contains("weak_password", true) ->
            "This password has appeared in a data breach elsewhere, so it isn't safe. Please choose a different one."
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
        if (password.isEmpty()) throw AuthException("Enter your password") // new-password rules don't apply to signing in
    }

    companion object {
        private const val KEY = "supabase_session"
        private const val OWNER_KEY = "local_data_owner"
        /** True when the server says the refresh token itself is no longer valid (not a network or server error). */
        internal fun refreshRejected(code: Int, body: String): Boolean =
            code == 401 || code == 403 || (code == 400 && (body.contains("invalid_grant") || body.contains("refresh_token_not_found") ||
                body.contains("refresh_token_already_used") || body.contains("Invalid Refresh Token", ignoreCase = true)))

        /** Must be listed under Supabase › Authentication › URL Configuration › Redirect URLs. */
        const val REDIRECT = "fitdecoded://auth-callback"
        private const val BUCKET = "backups"
        private const val FILE = "fitdecoded.fdbackup"
        private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$")
    }
}
