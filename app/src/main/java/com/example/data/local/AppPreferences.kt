package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.MediaQuality
import com.example.domain.PrivacyScope
import com.example.domain.StoryPrivacy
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
    val showLastSeen: Boolean = true,
    val privateAccount: Boolean = false,
    val fontScaleMultiplier: Float = 1.0f,
    val reduceMotion: Boolean = false,
    val reduceTransparency: Boolean = false,
    val appLockEnabled: Boolean = false,
    val mediaQuality: MediaQuality = MediaQuality.STANDARD,
    val notifyMessages: Boolean = true,
    val notifyCalls: Boolean = true,
    val notifySocial: Boolean = true,
    val notifySystem: Boolean = true,
    val allowMessagesFrom: PrivacyScope = PrivacyScope.EVERYONE,
    val defaultStoryPrivacy: StoryPrivacy = StoryPrivacy.PUBLIC,
    val allowCommentsFrom: PrivacyScope = PrivacyScope.EVERYONE,
    val allowMentionsFrom: PrivacyScope = PrivacyScope.EVERYONE,
    val privacyCalls: PrivacyScope = PrivacyScope.EVERYONE,
    val hiddenWords: List<String> = emptyList(),
    val pinnedConversationIds: Set<String> = emptySet(),
    val archivedConversationIds: Set<String> = emptySet(),
    val mutedConversationIds: Set<String> = emptySet(),
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language_code")
        val READ_RECEIPTS = booleanPreferencesKey("read_receipts")
        val ONLINE_STATUS = booleanPreferencesKey("online_status")
        val SHOW_LAST_SEEN = booleanPreferencesKey("show_last_seen")
        val PRIVATE_ACCOUNT = booleanPreferencesKey("private_account")
        val FONT_SCALE = floatPreferencesKey("font_scale_multiplier")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
        val APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        val MEDIA_QUALITY = stringPreferencesKey("media_quality")
        val NOTIFY_MESSAGES = booleanPreferencesKey("notify_messages")
        val NOTIFY_CALLS = booleanPreferencesKey("notify_calls")
        val NOTIFY_SOCIAL = booleanPreferencesKey("notify_social")
        val NOTIFY_SYSTEM = booleanPreferencesKey("notify_system")
        val ALLOW_MESSAGES = stringPreferencesKey("allow_messages_from")
        val DEFAULT_STORY_PRIVACY = stringPreferencesKey("default_story_privacy")
        val ALLOW_COMMENTS = stringPreferencesKey("allow_comments_from")
        val ALLOW_MENTIONS = stringPreferencesKey("allow_mentions_from")
        val PRIVACY_CALLS = stringPreferencesKey("privacy_calls")
        val HIDDEN_WORDS = stringPreferencesKey("hidden_words")
        val RECENT_EMOJIS = stringPreferencesKey("recent_emojis")
        val PINNED_CONVS = stringPreferencesKey("pinned_conversations")
        val ARCHIVED_CONVS = stringPreferencesKey("archived_conversations")
        val MUTED_CONVS = stringPreferencesKey("muted_conversations")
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
                showLastSeen = prefs[Keys.SHOW_LAST_SEEN] ?: true,
                privateAccount = prefs[Keys.PRIVATE_ACCOUNT] ?: false,
                fontScaleMultiplier = (prefs[Keys.FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.35f),
                reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
                reduceTransparency = prefs[Keys.REDUCE_TRANSPARENCY] ?: false,
                appLockEnabled = prefs[Keys.APP_LOCK] ?: false,
                mediaQuality = MediaQuality.fromWire(prefs[Keys.MEDIA_QUALITY]),
                notifyMessages = prefs[Keys.NOTIFY_MESSAGES] ?: true,
                notifyCalls = prefs[Keys.NOTIFY_CALLS] ?: true,
                notifySocial = prefs[Keys.NOTIFY_SOCIAL] ?: true,
                notifySystem = prefs[Keys.NOTIFY_SYSTEM] ?: true,
                allowMessagesFrom = PrivacyScope.fromWire(prefs[Keys.ALLOW_MESSAGES]),
                defaultStoryPrivacy = StoryPrivacy.fromWire(prefs[Keys.DEFAULT_STORY_PRIVACY]),
                allowCommentsFrom = PrivacyScope.fromWire(prefs[Keys.ALLOW_COMMENTS]),
                allowMentionsFrom = PrivacyScope.fromWire(prefs[Keys.ALLOW_MENTIONS]),
                privacyCalls = PrivacyScope.fromWire(prefs[Keys.PRIVACY_CALLS]),
                hiddenWords = prefs[Keys.HIDDEN_WORDS]
                    ?.split(WORD_SEP)
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty(),
                pinnedConversationIds = prefs[Keys.PINNED_CONVS]?.split(WORD_SEP)?.filter { it.isNotBlank() }?.toSet().orEmpty(),
                archivedConversationIds = prefs[Keys.ARCHIVED_CONVS]?.split(WORD_SEP)?.filter { it.isNotBlank() }?.toSet().orEmpty(),
                mutedConversationIds = prefs[Keys.MUTED_CONVS]?.split(WORD_SEP)?.filter { it.isNotBlank() }?.toSet().orEmpty(),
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

    suspend fun setShowLastSeen(enabled: Boolean) {
        context.sumerPrefsDataStore.edit { it[Keys.SHOW_LAST_SEEN] = enabled }
    }

    suspend fun setPrivateAccount(enabled: Boolean) {
        context.sumerPrefsDataStore.edit { it[Keys.PRIVATE_ACCOUNT] = enabled }
    }

    suspend fun setFontScaleMultiplier(scale: Float) {
        context.sumerPrefsDataStore.edit { it[Keys.FONT_SCALE] = scale.coerceIn(0.85f, 1.35f) }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        context.sumerPrefsDataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
    }

    suspend fun setReduceTransparency(enabled: Boolean) {
        context.sumerPrefsDataStore.edit { it[Keys.REDUCE_TRANSPARENCY] = enabled }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.sumerPrefsDataStore.edit { it[Keys.APP_LOCK] = enabled }
    }

    suspend fun setMediaQuality(quality: MediaQuality) {
        context.sumerPrefsDataStore.edit { it[Keys.MEDIA_QUALITY] = quality.wireValue }
    }

    suspend fun setNotifyMessages(enabled: Boolean) {
        context.sumerPrefsDataStore.edit { it[Keys.NOTIFY_MESSAGES] = enabled }
    }

    suspend fun setNotifyCalls(enabled: Boolean) {
        context.sumerPrefsDataStore.edit { it[Keys.NOTIFY_CALLS] = enabled }
    }

    suspend fun setNotifySocial(enabled: Boolean) {
        context.sumerPrefsDataStore.edit { it[Keys.NOTIFY_SOCIAL] = enabled }
    }

    suspend fun setNotifySystem(enabled: Boolean) {
        context.sumerPrefsDataStore.edit { it[Keys.NOTIFY_SYSTEM] = enabled }
    }

    suspend fun setAllowMessagesFrom(scope: PrivacyScope) {
        context.sumerPrefsDataStore.edit { it[Keys.ALLOW_MESSAGES] = scope.wireValue }
    }

    suspend fun setDefaultStoryPrivacy(privacy: StoryPrivacy) {
        context.sumerPrefsDataStore.edit { it[Keys.DEFAULT_STORY_PRIVACY] = privacy.wireValue }
    }

    suspend fun setAllowCommentsFrom(scope: PrivacyScope) {
        context.sumerPrefsDataStore.edit { it[Keys.ALLOW_COMMENTS] = scope.wireValue }
    }

    suspend fun setAllowMentionsFrom(scope: PrivacyScope) {
        context.sumerPrefsDataStore.edit { it[Keys.ALLOW_MENTIONS] = scope.wireValue }
    }

    suspend fun setPrivacyCalls(scope: PrivacyScope) {
        context.sumerPrefsDataStore.edit { it[Keys.PRIVACY_CALLS] = scope.wireValue }
    }

    suspend fun setConversationFlag(flag: String, conversationId: String, enabled: Boolean) {
        val key = when (flag) {
            "pinned" -> Keys.PINNED_CONVS
            "archived" -> Keys.ARCHIVED_CONVS
            "muted" -> Keys.MUTED_CONVS
            else -> return
        }
        context.sumerPrefsDataStore.edit { prefs ->
            val current = prefs[key]?.split(WORD_SEP)?.filter { it.isNotBlank() }?.toMutableSet() ?: mutableSetOf()
            if (enabled) current.add(conversationId) else current.remove(conversationId)
            prefs[key] = current.joinToString(WORD_SEP)
        }
    }

    suspend fun setHiddenWords(words: List<String>) {
        val cleaned = words.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        context.sumerPrefsDataStore.edit { it[Keys.HIDDEN_WORDS] = cleaned.joinToString(WORD_SEP) }
    }

    companion object {
        private const val EMOJI_SEP = "\u001F"
        private const val WORD_SEP = "\u001E"
        private const val MAX_RECENTS = 24
    }
}
