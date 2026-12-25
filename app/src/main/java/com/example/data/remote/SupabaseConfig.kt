package com.example.data.remote

import com.example.BuildConfig

object SupabaseConfig {
    val supabaseUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trim('"', '\'').trimEnd('/')

    val liveKitUrl: String
        get() = BuildConfig.LIVEKIT_URL.trim().trim('"', '\'')

    val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY
            .trim()
            .trim('"', '\'')
            .replace("\r", "")
            .replace("\n", "")

    /**
     * Supports both legacy JWT anon keys (eyJ...) and newer Supabase publishable keys (sb_publishable_...).
     */
    val isLegacyJwtKey: Boolean
        get() = anonKey.startsWith("eyJ")

    val isConfigured: Boolean
        get() = anonKey.length >= 16 &&
            !anonKey.equals("MY_SUPABASE_ANON_KEY", ignoreCase = true) &&
            !anonKey.equals("YOUR_SUPABASE_ANON_KEY", ignoreCase = true) &&
            !anonKey.contains("MY_SUPABASE_", ignoreCase = true)

    val realtimeWebSocketUrl: String
        get() {
            val wsBase = supabaseUrl
                .replaceFirst("https://", "wss://")
                .replaceFirst("http://", "ws://")
            return "$wsBase/realtime/v1/websocket?apikey=${encodeQuery(anonKey)}&vsn=1.0.0"
        }

    fun isSafeHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.startsWith("https://") || url.startsWith("http://")
    }

    fun encodeQuery(value: String): String =
        java.net.URLEncoder.encode(value, Charsets.UTF_8.name())

    val REQUIRED_TABLES = listOf(
        "profiles",
        "posts",
        "post_likes",
        "comments",
        "follows",
        "saved_posts",
        "stories",
        "story_views",
        "conversations",
        "chat_messages",
        "channels",
        "channel_members",
        "channel_messages",
        "notifications",
    )

    val EXTENDED_TABLES = listOf(
        "user_settings",
        "blocks",
        "story_reactions",
        "message_reactions",
        "call_logs",
        "device_tokens",
        "reports",
        "verification_requests",
        "app_config",
        "admin_audit_logs",
    )

    val REQUIRED_BUCKETS = listOf(
        "avatars",
        "post-media",
        "story-media",
        "chat-media",
    )

    val REQUIRED_FUNCTIONS = listOf(
        "livekit-token",
        "voice-call",
    )

    /**
     * Identifies expected RLS / missing-optional-table responses so normal user screens
     * fail quietly instead of showing alarming permission or schema banners.
     */
    fun isExpectedRlsOrMissing(code: Int?, message: String): Boolean {
        if (code == 401 || code == 403 || code == 404) return true
        val lower = message.lowercase()
        return lower.contains("permission denied") ||
            lower.contains("row-level security") ||
            lower.contains("pgrst205") ||
            lower.contains("42p01") ||
            lower.contains("does not exist") ||
            lower.contains("not found")
    }
}

