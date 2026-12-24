package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.sumerPrefsDataStore by preferencesDataStore(name = "sumergram_preferences")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val languageCode: String = "en",
    val readReceiptsEnabled: Boolean = true,
    val showOnlineStatus: Boolean = true,
    val privateAccount: Boolean = false,
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language_code")
        val READ_RECEIPTS = booleanPreferencesKey("read_receipts")
        val ONLINE_STATUS = booleanPreferencesKey("online_status")
        val PRIVATE_ACCOUNT = booleanPreferencesKey("private_account")
        val RECENT_EMOJIS = stringPreferencesKey("recent_emojis")
    }

    val preferencesFlow: Flow<UserPreferences> = context.sumerPrefsDataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
            UserPreferences(
                themeMode = runCatching {
                    ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
                }.getOrDefault(ThemeMode.DARK),
                languageCode = prefs[Keys.LANGUAGE] ?: "en",
                readReceiptsEnabled = prefs[Keys.READ_RECEIPTS] ?: true,
                showOnlineStatus = prefs[Keys.ONLINE_STATUS] ?: true,
                privateAccount = prefs[Keys.PRIVATE_ACCOUNT] ?: false,
            )
        }

    val recentEmojisFlow: Flow<List<String>> = context.sumerPrefsDataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
            prefs[Keys.RECENT_EMOJIS]
                ?.split(EMOJI_SEP)
                ?.filter { it.isNotBlank() }
                .orEmpty()
        }

    suspend fun recordRecentEmoji(emoji: String) {
        if (emoji.isBlank()) return
        context.sumerPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_EMOJIS]
                ?.split(EMOJI_SEP)
                ?.filter { it.isNotBlank() && it != emoji }
                .orEmpty()
            val updated = (listOf(emoji) + current).take(MAX_RECENTS)
            prefs[Keys.RECENT_EMOJIS] = updated.joinToString(EMOJI_SEP)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.sumerPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguage(code: String) {
        context.sumerPrefsDataStore.edit { it[Keys.LANGUAGE] = code }
    }

    suspend fun setReadReceipts(enabled: Boolean) {
        context.sumerPrefsDataStore.edit { it[Keys.READ_RECEIPTS] = enabled }
    }

    suspend fun setShowOnlineStatus(enabled: Boolean) {
        context.sumerPrefsDataStore.edit { it[Keys.ONLINE_STATUS] = enabled }
    }

    suspend fun setPrivateAccount(enabled: Boolean) {
        context.sumerPrefsDataStore.edit { it[Keys.PRIVATE_ACCOUNT] = enabled }
    }

    companion object {
        private const val EMOJI_SEP = "\u001F"
        private const val MAX_RECENTS = 24
    }
}
