package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.domain.AuthSession
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores Supabase session tokens (access/refresh JWTs) encrypted with Android Keystore AES-GCM.
 * Passwords are never stored locally.
 * Recovers gracefully if the Android Keystore entry is invalidated on device restore/upgrade.
 */
class SecureSessionStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = runCatching { keyStore.getKey(KEY_ALIAS, null) as? SecretKey }.getOrNull()
        if (existing != null) return existing
        return generateNewKey()
    }

    private fun generateNewKey(): SecretKey {
        runCatching {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrElse {
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, generateNewKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + encrypted.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun decrypt(encoded: String): String? = runCatching {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size < 2) return null
        val ivLen = combined[0].toInt() and 0xFF
        if (1 + ivLen >= combined.size) return null
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrNull()

    fun saveSession(session: AuthSession) {
        val encAccess = encrypt(session.accessToken) ?: return
        val encRefresh = encrypt(session.refreshToken) ?: return
        val encUid = encrypt(session.userId) ?: return
        val encEmail = encrypt(session.email) ?: return
        prefs.edit()
            .putString(KEY_ACCESS, encAccess)
            .putString(KEY_REFRESH, encRefresh)
            .putLong(KEY_EXPIRES_AT, session.expiresAtEpochSec)
            .putString(KEY_USER_ID, encUid)
            .putString(KEY_EMAIL, encEmail)
            .apply()
    }

    fun loadSession(): AuthSession? = runCatching {
        val access = prefs.getString(KEY_ACCESS, null)?.let(::decrypt) ?: return null
        val refresh = prefs.getString(KEY_REFRESH, null)?.let(::decrypt) ?: return null
        val userId = prefs.getString(KEY_USER_ID, null)?.let(::decrypt) ?: return null
        val email = prefs.getString(KEY_EMAIL, null)?.let(::decrypt).orEmpty()
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        if (access.isBlank() || userId.isBlank()) return null
        AuthSession(
            accessToken = access,
            refreshToken = refresh,
            expiresAtEpochSec = expiresAt,
            userId = userId,
            email = email,
        )
    }.getOrElse {
        clearSession()
        null
    }

    fun clearSession() {
        runCatching { prefs.edit().clear().apply() }
    }

    companion object {
        private const val PREFS_NAME = "sumergram_secure_session"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "sumergram_session_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_ACCESS = "enc_access"
        private const val KEY_REFRESH = "enc_refresh"
        private const val KEY_EXPIRES_AT = "expires_at"
        private const val KEY_USER_ID = "enc_uid"
        private const val KEY_EMAIL = "enc_email"
    }
}
