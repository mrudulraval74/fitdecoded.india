package com.fitdecoded.india.util

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * Saves values together with an HMAC made with a key in the Android Keystore, which can't be read out of the phone.
 * Editing the app's saved settings (for example on a rooted phone) to switch Pro on, or copying them from another
 * phone, then fails the check and the value is ignored, as if it had never been saved.
 *
 * Values are stored as strings under their own names; use names that were never used with another type.
 */
class SealedPrefs(private val prefs: SharedPreferences) {
    private val key: SecretKey? by lazy { runCatching { loadKey() }.getOrNull() }

    private fun loadKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, KEYSTORE)
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).build())
        return gen.generateKey()
    }

    // Without a working keystore (very rare) values are kept unsigned rather than lost.
    private fun mac(name: String, value: String): String = key?.let { k ->
        Base64.encodeToString(Mac.getInstance("HmacSHA256").apply { init(k) }.doFinal("$name=$value".toByteArray()), Base64.NO_WRAP)
    } ?: ""

    /** The saved value, or null when there is none or it fails the check. */
    fun getString(name: String): String? {
        val value = runCatching { prefs.getString(name, null) }.getOrNull() ?: return null
        val sig = runCatching { prefs.getString(name + SIG, null) }.getOrNull() ?: return null
        return value.takeIf { MessageDigest.isEqual(sig.toByteArray(), mac(name, value).toByteArray()) }
    }

    fun getLong(name: String): Long? = getString(name)?.toLongOrNull()
    fun getBoolean(name: String): Boolean? = getString(name)?.toBooleanStrictOrNull()
    fun contains(name: String): Boolean = getString(name) != null

    fun putString(edit: SharedPreferences.Editor, name: String, value: String?): SharedPreferences.Editor =
        if (value == null) edit.remove(name).remove(name + SIG) else edit.putString(name, value).putString(name + SIG, mac(name, value))

    fun putLong(edit: SharedPreferences.Editor, name: String, value: Long?) = putString(edit, name, value?.toString())
    fun putBoolean(edit: SharedPreferences.Editor, name: String, value: Boolean?) = putString(edit, name, value?.toString())

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "fitdecoded_sealed_prefs"
        const val SIG = "__sig"
    }
}
