package com.example.ytaccount

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class YouTubeAccountSession(
    val cookieHeader: String,
    val sapisid: String,
    val accountName: String = "",
    val accountHandle: String = "",
    val accountAvatarUrl: String = "",
    val subscriptionsCount: Int = 0,
    val watchLaterCount: Int = 0,
    val historyCount: Int = 0,
    val playlistsCount: Int = 0,
    val lastSyncedAt: Long = 0L,
    val twoWaySyncEnabled: Boolean = true
)

/**
 * Isolated encrypted storage for the experimental YouTube WebView session.
 * Credentials are encrypted with an Android Keystore AES-GCM key and stored
 * strictly in app-private SharedPreferences without touching Room schemas.
 */
class YouTubeAuthStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _session = MutableStateFlow(loadFromPrefs())
    val session: StateFlow<YouTubeAccountSession?> = _session.asStateFlow()

    fun saveCredentials(cookieHeader: String, sapisid: String) {
        val current = _session.value
        val updated = YouTubeAccountSession(
            cookieHeader = cookieHeader,
            sapisid = sapisid,
            accountName = current?.accountName.orEmpty(),
            accountHandle = current?.accountHandle.orEmpty(),
            accountAvatarUrl = current?.accountAvatarUrl.orEmpty(),
            subscriptionsCount = current?.subscriptionsCount ?: 0,
            watchLaterCount = current?.watchLaterCount ?: 0,
            historyCount = current?.historyCount ?: 0,
            playlistsCount = current?.playlistsCount ?: 0,
            lastSyncedAt = current?.lastSyncedAt ?: 0L,
            twoWaySyncEnabled = current?.twoWaySyncEnabled ?: true
        )
        persist(updated)
        _session.value = updated
    }

    fun setTwoWaySyncEnabled(enabled: Boolean) {
        val current = _session.value ?: return
        val updated = current.copy(twoWaySyncEnabled = enabled)
        prefs.edit().putBoolean(KEY_TWO_WAY_SYNC, enabled).apply()
        _session.value = updated
    }

    fun updateSyncMetadata(
        accountName: String,
        accountHandle: String,
        accountAvatarUrl: String,
        subscriptionsCount: Int,
        watchLaterCount: Int,
        historyCount: Int,
        playlistsCount: Int,
        syncedAt: Long = System.currentTimeMillis()
    ) {
        val current = _session.value ?: return
        val updated = current.copy(
            accountName = accountName.ifBlank { current.accountName },
            accountHandle = accountHandle.ifBlank { current.accountHandle },
            accountAvatarUrl = accountAvatarUrl.ifBlank { current.accountAvatarUrl },
            subscriptionsCount = subscriptionsCount,
            watchLaterCount = watchLaterCount,
            historyCount = historyCount,
            playlistsCount = playlistsCount,
            lastSyncedAt = syncedAt
        )
        persist(updated)
        _session.value = updated
    }

    fun clear() {
        prefs.edit().clear().apply()
        _session.value = null
    }

    private fun persist(session: YouTubeAccountSession) {
        val encCookie = encryptSecret(session.cookieHeader)
        val encSapisid = encryptSecret(session.sapisid)
        prefs.edit()
            .putString(KEY_COOKIE_ENC, encCookie)
            .putString(KEY_SAPISID_ENC, encSapisid)
            .putString(KEY_NAME, session.accountName)
            .putString(KEY_HANDLE, session.accountHandle)
            .putString(KEY_AVATAR, session.accountAvatarUrl)
            .putInt(KEY_SUBS_COUNT, session.subscriptionsCount)
            .putInt(KEY_WL_COUNT, session.watchLaterCount)
            .putInt(KEY_HIST_COUNT, session.historyCount)
            .putInt(KEY_PL_COUNT, session.playlistsCount)
            .putLong(KEY_LAST_SYNC, session.lastSyncedAt)
            .putBoolean(KEY_TWO_WAY_SYNC, session.twoWaySyncEnabled)
            .apply()
    }

    private fun loadFromPrefs(): YouTubeAccountSession? {
        val encCookie = prefs.getString(KEY_COOKIE_ENC, null) ?: return null
        val encSapisid = prefs.getString(KEY_SAPISID_ENC, null) ?: return null
        val cookie = decryptSecret(encCookie) ?: return null
        val sapisid = decryptSecret(encSapisid) ?: return null
        if (cookie.isBlank() || sapisid.isBlank()) return null

        return YouTubeAccountSession(
            cookieHeader = cookie,
            sapisid = sapisid,
            accountName = prefs.getString(KEY_NAME, "") ?: "",
            accountHandle = prefs.getString(KEY_HANDLE, "") ?: "",
            accountAvatarUrl = prefs.getString(KEY_AVATAR, "") ?: "",
            subscriptionsCount = prefs.getInt(KEY_SUBS_COUNT, 0),
            watchLaterCount = prefs.getInt(KEY_WL_COUNT, 0),
            historyCount = prefs.getInt(KEY_HIST_COUNT, 0),
            playlistsCount = prefs.getInt(KEY_PL_COUNT, 0),
            lastSyncedAt = prefs.getLong(KEY_LAST_SYNC, 0L),
            twoWaySyncEnabled = prefs.getBoolean(KEY_TWO_WAY_SYNC, true)
        )
    }

    private fun getOrCreateKey(): SecretKey? = try {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) {
            existing
        } else {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            generator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            generator.generateKey()
        }
    } catch (_: Exception) {
        null
    }

    private fun encryptSecret(plainText: String): String {
        val key = getOrCreateKey() ?: return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + cipherBytes.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            ""
        }
    }

    private fun decryptSecret(encoded: String): String? {
        if (encoded.isBlank()) return null
        val key = getOrCreateKey() ?: return null
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 2) return null
            val ivLen = combined[0].toInt() and 0xFF
            if (combined.size <= 1 + ivLen) return null
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val PREFS_NAME = "neontube_yt_account_prefs"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "neontube_yt_session_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_LENGTH_BITS = 128

        const val KEY_COOKIE_ENC = "cookie_enc"
        const val KEY_SAPISID_ENC = "sapisid_enc"
        const val KEY_NAME = "account_name"
        const val KEY_HANDLE = "account_handle"
        const val KEY_AVATAR = "account_avatar"
        const val KEY_SUBS_COUNT = "subs_count"
        const val KEY_WL_COUNT = "wl_count"
        const val KEY_HIST_COUNT = "hist_count"
        const val KEY_PL_COUNT = "pl_count"
        const val KEY_LAST_SYNC = "last_sync"
        const val KEY_TWO_WAY_SYNC = "two_way_sync"
    }
}
