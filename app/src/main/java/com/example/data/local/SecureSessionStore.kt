package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.domain.AuthSession
import com.example.domain.SavedAccountMeta
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Multi-account encrypted session store backed by Android Keystore AES-GCM.
 * Each account's access/refresh JWTs are isolated under its userId key.
 * Passwords are never stored locally.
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
        saveAccount(
            session = session,
            meta = SavedAccountMeta(
                userId = session.userId,
                email = session.email,
                lastActiveAt = System.currentTimeMillis(),
            ),
            makeActive = true,
        )
    }

    fun saveAccount(
        session: AuthSession,
        meta: SavedAccountMeta? = null,
        makeActive: Boolean = true,
    ) {
        val payload = JSONObject()
            .put("access", session.accessToken)
            .put("refresh", session.refreshToken)
            .put("expiresAt", session.expiresAtEpochSec)
            .put("userId", session.userId)
            .put("email", session.email)
            .toString()
        val encPayload = encrypt(payload) ?: return

        val existingMetas = loadAccounts().toMutableList()
        val prev = existingMetas.firstOrNull { it.userId == session.userId }
        val mergedMeta = SavedAccountMeta(
            userId = session.userId,
            email = meta?.email?.takeIf { it.isNotBlank() } ?: prev?.email ?: session.email,
            username = meta?.username?.takeIf { it.isNotBlank() } ?: prev?.username.orEmpty(),
            displayName = meta?.displayName?.takeIf { it.isNotBlank() } ?: prev?.displayName.orEmpty(),
            avatarUrl = meta?.avatarUrl ?: prev?.avatarUrl,
            lastActiveAt = System.currentTimeMillis(),
        )
        existingMetas.removeAll { it.userId == session.userId }
        existingMetas.add(0, mergedMeta)

        val editor = prefs.edit()
            .putString(KEY_SESSION_PREFIX + session.userId, encPayload)
            .putString(KEY_ACCOUNTS_META, encodeMetas(existingMetas))
        if (makeActive) {
            editor.putString(KEY_ACTIVE_UID, session.userId)
            // Legacy fields kept synced for smooth upgrade compatibility
            editor.putString(KEY_LEGACY_ACCESS, encrypt(session.accessToken))
            editor.putString(KEY_LEGACY_REFRESH, encrypt(session.refreshToken))
            editor.putLong(KEY_LEGACY_EXPIRES_AT, session.expiresAtEpochSec)
            editor.putString(KEY_LEGACY_USER_ID, encrypt(session.userId))
            editor.putString(KEY_LEGACY_EMAIL, encrypt(session.email))
        }
        editor.apply()
    }

    fun updateAccountMeta(userId: String, username: String, displayName: String, avatarUrl: String?) {
        val metas = loadAccounts().map { meta ->
            if (meta.userId == userId) {
                meta.copy(
                    username = username,
                    displayName = displayName,
                    avatarUrl = avatarUrl,
                    lastActiveAt = System.currentTimeMillis(),
                )
            } else {
                meta
            }
        }
        prefs.edit().putString(KEY_ACCOUNTS_META, encodeMetas(metas)).apply()
    }

    fun loadAccounts(): List<SavedAccountMeta> = runCatching {
        val raw = prefs.getString(KEY_ACCOUNTS_META, null) ?: return emptyList()
        val decoded = decrypt(raw) ?: return emptyList()
        val arr = JSONArray(decoded)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val uid = obj.optString("userId")
                if (uid.isNotBlank() && prefs.contains(KEY_SESSION_PREFIX + uid)) {
                    add(
                        SavedAccountMeta(
                            userId = uid,
                            email = obj.optString("email"),
                            username = obj.optString("username"),
                            displayName = obj.optString("displayName"),
                            avatarUrl = obj.optString("avatarUrl").takeIf { it.isNotBlank() },
                            lastActiveAt = obj.optLong("lastActiveAt", 0L),
                        )
                    )
                }
            }
        }
    }.getOrDefault(emptyList())

    fun loadAccountSession(userId: String): AuthSession? = runCatching {
        val enc = prefs.getString(KEY_SESSION_PREFIX + userId, null) ?: return null
        val json = JSONObject(decrypt(enc) ?: return null)
        val access = json.optString("access")
        val refresh = json.optString("refresh")
        val uid = json.optString("userId")
        val email = json.optString("email")
        val expiresAt = json.optLong("expiresAt", 0L)
        if (access.isBlank() || uid.isBlank()) null
        else AuthSession(access, refresh, expiresAt, uid, email)
    }.getOrNull()

    fun switchAccount(userId: String): AuthSession? {
        val session = loadAccountSession(userId) ?: return null
        prefs.edit().putString(KEY_ACTIVE_UID, userId).apply()
        return session
    }

    fun removeAccount(userId: String): AuthSession? {
        val metas = loadAccounts().filterNot { it.userId == userId }
        val activeUid = prefs.getString(KEY_ACTIVE_UID, null)
        val editor = prefs.edit()
            .remove(KEY_SESSION_PREFIX + userId)
            .putString(KEY_ACCOUNTS_META, encodeMetas(metas))
        if (activeUid == userId) {
            val nextUid = metas.firstOrNull()?.userId
            if (nextUid != null) {
                editor.putString(KEY_ACTIVE_UID, nextUid)
            } else {
                editor.remove(KEY_ACTIVE_UID)
                editor.remove(KEY_LEGACY_ACCESS)
                editor.remove(KEY_LEGACY_REFRESH)
                editor.remove(KEY_LEGACY_EXPIRES_AT)
                editor.remove(KEY_LEGACY_USER_ID)
                editor.remove(KEY_LEGACY_EMAIL)
            }
        }
        editor.apply()
        val newActive = prefs.getString(KEY_ACTIVE_UID, null) ?: return null
        return loadAccountSession(newActive)
    }

    fun loadSession(): AuthSession? {
        val activeUid = prefs.getString(KEY_ACTIVE_UID, null)
        if (!activeUid.isNullOrBlank()) {
            loadAccountSession(activeUid)?.let { return it }
        }
        // Fallback migration from legacy single-session storage
        return runCatching {
            val access = prefs.getString(KEY_LEGACY_ACCESS, null)?.let(::decrypt) ?: return null
            val refresh = prefs.getString(KEY_LEGACY_REFRESH, null)?.let(::decrypt) ?: return null
            val userId = prefs.getString(KEY_LEGACY_USER_ID, null)?.let(::decrypt) ?: return null
            val email = prefs.getString(KEY_LEGACY_EMAIL, null)?.let(::decrypt).orEmpty()
            val expiresAt = prefs.getLong(KEY_LEGACY_EXPIRES_AT, 0L)
            if (access.isBlank() || userId.isBlank()) return null
            val session = AuthSession(access, refresh, expiresAt, userId, email)
            saveSession(session)
            session
        }.getOrElse {
            clearSession()
            null
        }
    }

    fun activeUserId(): String? = prefs.getString(KEY_ACTIVE_UID, null)

    fun clearSession() {
        val activeUid = prefs.getString(KEY_ACTIVE_UID, null)
        if (activeUid != null) {
            removeAccount(activeUid)
        } else {
            runCatching { prefs.edit().clear().apply() }
        }
    }

    fun clearAll() {
        runCatching { prefs.edit().clear().apply() }
    }

    private fun encodeMetas(metas: List<SavedAccountMeta>): String {
        val arr = JSONArray()
        metas.forEach { m ->
            arr.put(
                JSONObject()
                    .put("userId", m.userId)
                    .put("email", m.email)
                    .put("username", m.username)
                    .put("displayName", m.displayName)
                    .put("avatarUrl", m.avatarUrl ?: "")
                    .put("lastActiveAt", m.lastActiveAt)
            )
        }
        return encrypt(arr.toString()).orEmpty()
    }

    companion object {
        private const val PREFS_NAME = "sumergram_secure_session"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "sumergram_session_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_ACTIVE_UID = "active_uid"
        private const val KEY_ACCOUNTS_META = "enc_accounts_meta"
        private const val KEY_SESSION_PREFIX = "enc_session_"
        private const val KEY_LEGACY_ACCESS = "enc_access"
        private const val KEY_LEGACY_REFRESH = "enc_refresh"
        private const val KEY_LEGACY_EXPIRES_AT = "expires_at"
        private const val KEY_LEGACY_USER_ID = "enc_uid"
        private const val KEY_LEGACY_EMAIL = "enc_email"
    }
}
