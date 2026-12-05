package com.fitdecoded.india.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * "Continue with Google" via Android Credential Manager. Returns the Google ID token plus the raw nonce;
 * Google receives only the SHA-256 of the nonce, Supabase verifies it against the raw value.
 */
object GoogleSignIn {
    /** Null when sign-in was cancelled by the user. */
    suspend fun idToken(activityContext: Context, webClientId: String): Pair<String, String>? {
        val raw = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val hashed = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
        val option = GetSignInWithGoogleOption.Builder(webClientId).setNonce(hashed).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        return try {
            val cred = CredentialManager.create(activityContext).getCredential(activityContext, request).credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
                GoogleIdTokenCredential.createFrom(cred.data).idToken to raw
            else throw AuthException("Google returned an unexpected credential.")
        } catch (e: GetCredentialCancellationException) {
            null
        } catch (e: NoCredentialException) {
            throw AuthException("No Google account available on this phone. Add one in Settings › Accounts.")
        } catch (e: GetCredentialException) {
            throw AuthException("Google sign-in failed: ${e.message ?: e.type}")
        }
    }
}
