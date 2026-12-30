package dev.benderapps.oralboardsai.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TAG = "ProgramTokenStore"

/**
 * The program session token, encrypted with a key that never leaves the Android
 * Keystore. The file is excluded from backups. The password is never stored.
 */
class ProgramTokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("program_session", Context.MODE_PRIVATE)

    fun read(): String? {
        val stored = prefs.getString(KEY_TOKEN, null) ?: return null
        return try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
        } catch (e: Exception) {
            // Unreadable (for example the key was lost): the resident signs in again.
            Log.w(TAG, "Stored program token could not be read", e)
            clear()
            null
        }
    }

    /** The resident's name as sent at sign-in; the server doesn't send it again. */
    fun readDisplayName(): String? = prefs.getString(KEY_DISPLAY_NAME, null)

    /** The last `getProfile` result, so the specialty is known at launch and offline. */
    fun readProfile(): String? = prefs.getString(KEY_PROFILE, null)

    fun writeProfile(json: String) {
        prefs.edit().putString(KEY_PROFILE, json).apply()
    }

    fun write(token: String, displayName: String?) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val bytes = cipher.iv + cipher.doFinal(token.toByteArray())
        prefs.edit()
            .putString(KEY_TOKEN, Base64.encodeToString(bytes, Base64.NO_WRAP))
            .putString(KEY_DISPLAY_NAME, displayName)
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            generateKey()
        }
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "program_session_token"
        const val KEY_TOKEN = "token"
        const val KEY_DISPLAY_NAME = "display_name"
        const val KEY_PROFILE = "profile"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
