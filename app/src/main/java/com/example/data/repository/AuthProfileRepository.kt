package com.example.data.repository

import android.net.Uri
import com.example.data.local.SecureSessionStore
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseHttpClient
import com.example.data.remote.SupabaseRealtimeClient
import com.example.data.remote.optAnyBool
import com.example.data.remote.optAnyInt
import com.example.data.remote.optAnyString
import com.example.data.remote.optNullableString
import com.example.data.remote.optStringList
import com.example.domain.AppConfig
import com.example.domain.AppResult
import com.example.domain.AuthSession
import com.example.domain.PrivacyScope
import com.example.domain.Profile
import com.example.domain.SavedAccountMeta
import com.example.domain.StoryPrivacy
import com.example.domain.UserRole
import com.example.domain.UserSettings
import com.example.domain.VerificationRequest
import com.example.domain.VerificationStatus
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class AuthProfileRepository(
    private val http: SupabaseHttpClient,
    private val realtime: SupabaseRealtimeClient,
    private val sessionStore: SecureSessionStore? = null,
) {
    val currentSession: AuthSession?
        get() = http.currentSession

    val currentUserId: String?
        get() = http.currentSession?.userId

    fun getSavedAccounts(): List<SavedAccountMeta> = sessionStore?.loadAccounts().orEmpty()

    suspend fun switchToAccount(userId: String): AppResult<AuthSession> {
        val store = sessionStore ?: return AppResult.Error("Multi-account storage unavailable.")
        val target = store.switchAccount(userId) ?: return AppResult.Error("Saved session not found.", 401)
        runCatching { realtime.disconnect() }
        http.setActiveSessionInMemory(target)
        return restoreSession()
    }

    suspend fun removeSavedAccount(userId: String): AuthSession? {
        val store = sessionStore ?: return null
        val isCurrent = currentUserId == userId
        if (isCurrent) {
            runCatching { http.authPost("logout", JSONObject(), useBearer = true) }
            runCatching { realtime.disconnect() }
        }
        val next = store.removeAccount(userId)
        if (isCurrent) {
            http.setActiveSessionInMemory(next)
            if (next != null) {
                runCatching { realtime.connect(next.userId) }
            }
        }
        return next
    }

    fun prepareAddAccount() {
        runCatching { realtime.disconnect() }
        http.setActiveSessionInMemory(null)
    }

    suspend fun restoreSession(): AppResult<AuthSession> {
        val existing = http.currentSession ?: return AppResult.Error("No saved session.", 401)
        return when (val userRes = http.authGet("user", useBearer = true)) {
            is AppResult.Success -> {
                val fresh = http.currentSession ?: existing
                realtime.connect(fresh.userId)
                AppResult.Success(fresh)
            }
            is AppResult.Error -> {
                if (userRes.code == 401 || userRes.code == 403) {
                    http.updateSession(null)
                    realtime.disconnect()
                }
                userRes
            }
        }
    }

    /**
     * Supports login with EITHER email OR @username via backend RPC `resolve_email_by_username`.
     */
    suspend fun signIn(identifier: String, password: String): AppResult<AuthSession> {
        val trimmed = identifier.trim()
        val emailToUse = if (looksLikeEmail(trimmed)) {
            trimmed.lowercase()
        } else {
            val cleanUsername = trimmed.removePrefix("@").lowercase()
            when (val resolved = resolveEmailByUsername(cleanUsername)) {
                is AppResult.Success -> resolved.data
                is AppResult.Error -> return resolved
            }
        }
        val payload = JSONObject()
            .put("email", emailToUse)
            .put("password", password)
        return when (val res = http.authPost("token?grant_type=password", payload)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val json = res.data
                val access = json.optString("access_token")
                val refresh = json.optString("refresh_token")
                val expiresIn = json.optLong("expires_in", 3600L)
                val userObj = json.optJSONObject("user")
                val userId = userObj?.optString("id").orEmpty()
                val userEmail = userObj?.optString("email").orEmpty().ifBlank { emailToUse }
                if (access.isBlank() || userId.isBlank()) {
                    AppResult.Error("Confirm your email before signing in.")
                } else {
                    val session = AuthSession(
                        accessToken = access,
                        refreshToken = refresh,
                        expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn,
                        userId = userId,
                        email = userEmail,
                    )
                    http.updateSession(session)
                    runCatching { realtime.connect(userId) }
                    AppResult.Success(session)
                }
            }
        }
    }

    private suspend fun resolveEmailByUsername(username: String): AppResult<String> {
        if (username.isBlank()) return AppResult.Error("Enter your email or username.")
        return when (val rpc = http.restRpcRaw("resolve_email_by_username", JSONObject().put("p_username", username), allowAnon = true)) {
            is AppResult.Error -> AppResult.Error("Username sign-in requires the latest database migration. Sign in with email for now.", rpc.code)
            is AppResult.Success -> {
                val clean = rpc.data.trim().trim('"')
                if (clean.isBlank() || clean == "null" || !looksLikeEmail(clean)) {
                    AppResult.Error("No account found for @$username.")
                } else {
                    AppResult.Success(clean.lowercase())
                }
            }
        }
    }

    suspend fun signUp(
        email: String,
        password: String,
        username: String,
        displayName: String,
    ): AppResult<SignUpOutcome> {
        val normalizedEmail = email.trim().lowercase()
        val cleanUsername = username.trim().removePrefix("@").lowercase()
        val cleanDisplay = displayName.trim().ifBlank { cleanUsername }
        val (firstName, lastName) = splitFullName(cleanDisplay)
        val metadata = JSONObject()
            .put("username", cleanUsername)
            .put("first_name", firstName)
            .put("last_name", lastName)
        val payload = JSONObject()
            .put("email", normalizedEmail)
            .put("password", password)
            .put("data", metadata)
        return when (val res = http.authPost("signup", payload)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val json = res.data
                val access = json.optString("access_token")
                val userObj = json.optJSONObject("user") ?: json
                val userId = userObj.optString("id")
                val identities = userObj.optJSONArray("identities")
                if (identities != null && identities.length() == 0) {
                    return AppResult.Error("Account already exists.")
                }
                if (access.isNotBlank() && userId.isNotBlank()) {
                    val session = AuthSession(
                        accessToken = access,
                        refreshToken = json.optString("refresh_token"),
                        expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + json.optLong("expires_in", 3600L),
                        userId = userId,
                        email = userObj.optString("email", normalizedEmail),
                    )
                    http.updateSession(session)
                    runCatching { ensureProfileRow(userId, cleanUsername, cleanDisplay) }
                    runCatching { realtime.connect(userId) }
                    AppResult.Success(SignUpOutcome.SignedIn(session))
                } else {
                    AppResult.Success(SignUpOutcome.EmailVerificationRequired)
                }
            }
        }
    }

    suspend fun resetPassword(email: String): AppResult<Unit> {
        val payload = JSONObject().put("email", email.trim().lowercase())
        return when (val res = http.authPost("recover", payload)) {
            is AppResult.Error -> res
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun changePassword(newPassword: String): AppResult<Unit> {
        if (newPassword.length < 6) return AppResult.Error("Password must be at least 6 characters.")
        return when (val res = http.authPut("user", JSONObject().put("password", newPassword))) {
            is AppResult.Error -> res
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun changeEmail(newEmail: String): AppResult<Unit> {
        val normalized = newEmail.trim().lowercase()
        if (!looksLikeEmail(normalized)) return AppResult.Error("Enter a valid email address.")
        return when (val res = http.authPut("user", JSONObject().put("email", normalized))) {
            is AppResult.Error -> res
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun signOutOtherDevices(): AppResult<Unit> =
        when (val res = http.authPost("logout?scope=others", JSONObject(), useBearer = true)) {
            is AppResult.Error -> res
            is AppResult.Success -> AppResult.Success(Unit)
        }

    suspend fun signOut() {
        runCatching { http.authPost("logout", JSONObject(), useBearer = true) }
        runCatching { realtime.disconnect() }
        http.updateSession(null)
    }

    suspend fun ensureProfileRowForCurrentUser(): AppResult<Profile> {
        val session = currentSession ?: return AppResult.Error("Please sign in first.", 401)
        val existing = getProfile(session.userId)
        if (existing is AppResult.Success) {
            sessionStore?.updateAccountMeta(
                existing.data.id,
                existing.data.username,
                existing.data.displayName,
                existing.data.avatarUrl,
            )
            return existing
        }

        val userMeta = (http.authGet("user", useBearer = true) as? AppResult.Success)?.data
            ?.optJSONObject("user_metadata")
        val baseUsername = userMeta?.optAnyString("username")
            ?.ifBlank { session.email.substringBefore("@") }
            ?.lowercase()
            ?.replace(Regex("[^a-z0-9_]"), "")
            ?.take(20)
            ?.ifBlank { "user" } ?: "user"
        val displayName = userMeta?.optAnyString("display_name", "full_name")
            ?.ifBlank { baseUsername } ?: baseUsername

        ensureProfileRow(session.userId, baseUsername, displayName)
        return getProfile(session.userId).also { res ->
            if (res is AppResult.Success) {
                sessionStore?.updateAccountMeta(res.data.id, res.data.username, res.data.displayName, res.data.avatarUrl)
            }
        }
    }

    private suspend fun ensureProfileRow(userId: String, username: String, displayName: String) {
        val existing = getProfile(userId)
        if (existing is AppResult.Success) return
        val cleanUser = username.trim().lowercase().replace(Regex("[^a-z0-9_]"), "").ifBlank { "user" }
        val (firstName, lastName) = splitFullName(displayName.trim().ifBlank { cleanUser })
        val body = JSONObject()
            .put("id", userId)
            .put("auth_uid", userId)
            .put("username", cleanUser)
            .put("first_name", firstName)
            .put("last_name", lastName)
        val res = http.restPost("profiles", body, prefer = "resolution=merge-duplicates,return=representation")
        if (res is AppResult.Error && res.code == 409) {
            val fallbackUser = "${cleanUser.take(18)}_${userId.take(4)}"
            val retryBody = JSONObject()
                .put("id", userId)
                .put("auth_uid", userId)
                .put("username", fallbackUser)
                .put("first_name", firstName)
                .put("last_name", lastName)
            http.restPost("profiles", retryBody, prefer = "resolution=merge-duplicates,return=representation")
        }
    }

    suspend fun getProfile(userId: String): AppResult<Profile> {
        val query = "id=eq.${SupabaseConfig.encodeQuery(userId)}&select=*"
        return when (val res = http.restGetArray("profiles", query)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                if (res.data.length() == 0) {
                    AppResult.Error("Profile not found.", 404)
                } else {
                    val profile = parseProfile(res.data.getJSONObject(0))
                    AppResult.Success(enrichProfileStats(profile))
                }
            }
        }
    }

    suspend fun getProfilesByIds(ids: Set<String>): Map<String, Profile> {
        val safeIds = ids.map { it.trim().replace(Regex("[^a-zA-Z0-9_-]"), "") }.filter { it.isNotBlank() }.distinct()
        if (safeIds.isEmpty()) return emptyMap()
        val map = mutableMapOf<String, Profile>()
        safeIds.chunked(50).forEach { chunk ->
            val joined = chunk.joinToString(",")
            val query = "id=in.(${SupabaseConfig.encodeQuery(joined)})&select=*"
            val res = http.restGetArray("profiles", query)
            if (res is AppResult.Success) {
                for (i in 0 until res.data.length()) {
                    val p = parseProfile(res.data.getJSONObject(i))
                    map[p.id] = p
                }
            }
        }
        return map
    }

    suspend fun searchProfiles(
        queryText: String,
        limit: Int = 50,
        includeSuspended: Boolean = false,
    ): AppResult<List<Profile>> {
        val safe = queryText.trim().removePrefix("@").replace(",", "").replace("(", "").replace(")", "")
        val query = if (safe.isBlank()) {
            "select=*&order=created_at.desc&limit=$limit"
        } else {
            val enc = SupabaseConfig.encodeQuery("*$safe*")
            "or=(username.ilike.$enc,first_name.ilike.$enc,last_name.ilike.$enc)&select=*&order=created_at.desc&limit=$limit"
        }
        return when (val res = http.restGetArray("profiles", query)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val list = mutableListOf<Profile>()
                for (i in 0 until res.data.length()) {
                    val profile = parseProfile(res.data.getJSONObject(i))
                    if (includeSuspended || !profile.isSuspended) {
                        list.add(profile)
                    }
                }
                AppResult.Success(sortDiscoverProfiles(list))
            }
        }
    }

    suspend fun updateProfile(
        firstName: String,
        lastName: String,
        username: String,
        bio: String,
        avatarUri: Uri? = null,
        coverUri: Uri? = null,
    ): AppResult<Profile> {
        val uid = currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        var avatarUrl: String? = null
        var coverUrl: String? = null

        if (avatarUri != null) {
            val path = "$uid/avatar_${UUID.randomUUID()}.jpg"
            when (val upload = http.uploadUri("avatars", path, avatarUri, "image/jpeg", maxBytes = 10L * 1024L * 1024L)) {
                is AppResult.Error -> return upload
                is AppResult.Success -> avatarUrl = upload.data
            }
        }
        if (coverUri != null) {
            val path = "$uid/cover_${UUID.randomUUID()}.jpg"
            when (val upload = http.uploadUri("avatars", path, coverUri, "image/jpeg", maxBytes = 15L * 1024L * 1024L)) {
                is AppResult.Error -> return upload
                is AppResult.Success -> coverUrl = upload.data
            }
        }

        val patch = JSONObject()
            .put("first_name", firstName.trim())
            .put("last_name", lastName.trim())
            .put("username", username.trim().removePrefix("@").lowercase())
            .put("bio", bio.trim())
        avatarUrl?.let { patch.put("avatar_url", it) }
        coverUrl?.let { patch.put("cover_url", it) }

        return when (val res = http.restPatch("profiles", "id=eq.${SupabaseConfig.encodeQuery(uid)}", patch)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val result = if (res.data.length() > 0) {
                    AppResult.Success(enrichProfileStats(parseProfile(res.data.getJSONObject(0))))
                } else getProfile(uid)
                if (result is AppResult.Success) {
                    sessionStore?.updateAccountMeta(result.data.id, result.data.username, result.data.displayName, result.data.avatarUrl)
                }
                result
            }
        }
    }

    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarUri: Uri? = null,
        coverUri: Uri? = null,
    ): AppResult<Profile> {
        val (first, last) = splitFullName(displayName)
        return updateProfile(first, last, username, bio, avatarUri, coverUri)
    }

    suspend fun updatePrivacyCalls(scope: PrivacyScope): AppResult<Unit> {
        val uid = currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val body = JSONObject().put("privacy_calls", scope.wireValue)
        return when (val r = http.restPatch("profiles", "id=eq.${SupabaseConfig.encodeQuery(uid)}", body)) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun toggleFollow(targetUserId: String, currentlyFollowing: Boolean): AppResult<Boolean> {
        val me = currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        if (me == targetUserId) return AppResult.Success(false)
        return if (currentlyFollowing) {
            val q = "follower_id=eq.${SupabaseConfig.encodeQuery(me)}&following_id=eq.${SupabaseConfig.encodeQuery(targetUserId)}"
            when (val r = http.restDelete("follows", q)) {
                is AppResult.Error -> r
                is AppResult.Success -> AppResult.Success(false)
            }
        } else {
            val body = JSONObject()
                .put("follower_id", me)
                .put("following_id", targetUserId)
            when (val r = http.restPost("follows", body)) {
                is AppResult.Error -> if (r.code == 409) AppResult.Success(true) else r
                is AppResult.Success -> AppResult.Success(true)
            }
        }
    }

    suspend fun getFollowersList(userId: String): AppResult<List<Profile>> {
        val q = "following_id=eq.${SupabaseConfig.encodeQuery(userId)}&select=follower_id"
        return loadProfilesFromFollowQuery(q, "follower_id")
    }

    suspend fun getFollowingList(userId: String): AppResult<List<Profile>> {
        val q = "follower_id=eq.${SupabaseConfig.encodeQuery(userId)}&select=following_id"
        return loadProfilesFromFollowQuery(q, "following_id")
    }

    private suspend fun loadProfilesFromFollowQuery(query: String, key: String): AppResult<List<Profile>> {
        return when (val res = http.restGetArray("follows", query)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val ids = mutableSetOf<String>()
                for (i in 0 until res.data.length()) {
                    val id = res.data.getJSONObject(i).optAnyString(key)
                    if (id.isNotBlank()) ids.add(id)
                }
                AppResult.Success(getProfilesByIds(ids).values.toList())
            }
        }
    }

    // ── Blocks (persistent server-backed) ─────────────────────────────────────

    suspend fun fetchBlockedUserIds(): Set<String> {
        val me = currentUserId ?: return emptySet()
        val res = http.restGetArray("blocks", "blocker_id=eq.${SupabaseConfig.encodeQuery(me)}&select=blocked_id")
        if (res !is AppResult.Success) return emptySet()
        val ids = mutableSetOf<String>()
        for (i in 0 until res.data.length()) {
            val id = res.data.getJSONObject(i).optAnyString("blocked_id")
            if (id.isNotBlank()) ids.add(id)
        }
        return ids
    }

    suspend fun fetchBlockedProfiles(): AppResult<List<Profile>> {
        val ids = fetchBlockedUserIds()
        if (ids.isEmpty()) return AppResult.Success(emptyList())
        return AppResult.Success(getProfilesByIds(ids).values.toList())
    }

    suspend fun toggleBlock(targetUserId: String, currentlyBlocked: Boolean): AppResult<Boolean> {
        val me = currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        if (me == targetUserId) return AppResult.Success(false)
        return if (currentlyBlocked) {
            val q = "blocker_id=eq.${SupabaseConfig.encodeQuery(me)}&blocked_id=eq.${SupabaseConfig.encodeQuery(targetUserId)}"
            when (val r = http.restDelete("blocks", q)) {
                is AppResult.Error -> r
                is AppResult.Success -> AppResult.Success(false)
            }
        } else {
            val body = JSONObject().put("blocker_id", me).put("blocked_id", targetUserId)
            when (val r = http.restPost("blocks", body)) {
                is AppResult.Error -> if (r.code == 409) AppResult.Success(true) else r
                is AppResult.Success -> AppResult.Success(true)
            }
        }
    }

    // ── Online Status & Privacy Settings ──────────────────────────────────────

    suspend fun setOnlineStatus(online: Boolean) {
        val uid = currentUserId ?: return
        val body = JSONObject().put("is_online", online)
        http.restPatch("profiles", "id=eq.${SupabaseConfig.encodeQuery(uid)}", body)
    }

    suspend fun setPrivateAccount(isPrivate: Boolean): AppResult<Unit> {
        val uid = currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val body = JSONObject().put("is_private", isPrivate)
        return when (val r = http.restPatch("profiles", "id=eq.${SupabaseConfig.encodeQuery(uid)}", body)) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun fetchUserSettings(): UserSettings? {
        val uid = currentUserId ?: return null
        val res = http.restGetArray("user_settings", "user_id=eq.${SupabaseConfig.encodeQuery(uid)}&select=*")
        if (res !is AppResult.Success || res.data.length() == 0) return null
        val o = res.data.getJSONObject(0)
        return UserSettings(
            allowMessagesFrom = PrivacyScope.fromWire(o.optAnyString("allow_messages_from")),
            defaultStoryPrivacy = StoryPrivacy.fromWire(o.optAnyString("default_story_privacy")),
            allowCommentsFrom = PrivacyScope.fromWire(o.optAnyString("allow_comments_from")),
            allowMentionsFrom = PrivacyScope.fromWire(o.optAnyString("allow_mentions_from")),
            showLastSeen = o.optAnyBool("show_last_seen", default = true),
            showOnlineStatus = o.optAnyBool("show_online_status", default = true),
            readReceiptsEnabled = o.optAnyBool("read_receipts_enabled", default = true),
            notifyMessages = o.optAnyBool("notify_messages", default = true),
            notifyCalls = o.optAnyBool("notify_calls", default = true),
            notifySocial = o.optAnyBool("notify_social", default = true),
            notifySystem = o.optAnyBool("notify_system", default = true),
            hiddenWords = o.optStringList("hidden_words"),
        )
    }

    suspend fun upsertUserSettings(settings: UserSettings): AppResult<Unit> {
        val uid = currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val words = JSONArray()
        settings.hiddenWords.forEach { words.put(it) }
        val body = JSONObject()
            .put("user_id", uid)
            .put("allow_messages_from", settings.allowMessagesFrom.wireValue)
            .put("default_story_privacy", settings.defaultStoryPrivacy.wireValue)
            .put("allow_comments_from", settings.allowCommentsFrom.wireValue)
            .put("allow_mentions_from", settings.allowMentionsFrom.wireValue)
            .put("show_last_seen", settings.showLastSeen)
            .put("show_online_status", settings.showOnlineStatus)
            .put("read_receipts_enabled", settings.readReceiptsEnabled)
            .put("notify_messages", settings.notifyMessages)
            .put("notify_calls", settings.notifyCalls)
            .put("notify_social", settings.notifySocial)
            .put("notify_system", settings.notifySystem)
            .put("hidden_words", words)
        return when (val r = http.restPost("user_settings", body, prefer = "resolution=merge-duplicates,return=minimal")) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    // ── Reports ───────────────────────────────────────────────────────────────

    suspend fun submitReport(targetType: String, targetId: String, reason: String, details: String = ""): AppResult<Unit> {
        val me = currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val body = JSONObject()
            .put("reporter_id", me)
            .put("target_type", targetType)
            .put("target_id", targetId)
            .put("reason", reason.trim())
            .put("details", details.trim())
        val res = http.restPost("reports", body)
        if (res is AppResult.Success) return AppResult.Success(Unit)
        // Graceful fallback aligned with live notifications schema (recipient_id, content)
        val fallback = JSONObject()
            .put("recipient_id", me)
            .put("type", "report")
            .put("content", "Report ($targetType): $targetId — ${reason.trim()}")
        return when (val r2 = http.restPost("notifications", fallback)) {
            is AppResult.Error -> res as AppResult.Error
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    // ── Verification Requests ─────────────────────────────────────────────────

    suspend fun submitVerificationRequest(
        category: String,
        reason: String,
        referenceUrl: String?,
    ): AppResult<VerificationRequest> {
        val me = currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val body = JSONObject()
            .put("user_id", me)
            .put("category", category.trim().ifBlank { "creator" })
            .put("reason", reason.trim())
        if (!referenceUrl.isNullOrBlank()) body.put("reference_url", referenceUrl.trim())
        return when (val res = http.restPost("verification_requests", body)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                if (res.data.length() > 0) AppResult.Success(parseVerificationRequest(res.data.getJSONObject(0)))
                else AppResult.Error("Unable to submit verification request.")
            }
        }
    }

    suspend fun fetchMyVerificationRequests(): AppResult<List<VerificationRequest>> {
        val me = currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val q = "user_id=eq.${SupabaseConfig.encodeQuery(me)}&select=*&order=created_at.desc&limit=10"
        return when (val res = http.restGetArray("verification_requests", q)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val list = buildList {
                    for (i in 0 until res.data.length()) {
                        add(parseVerificationRequest(res.data.getJSONObject(i)))
                    }
                }
                AppResult.Success(list)
            }
        }
    }

    // ── Remote App Config ─────────────────────────────────────────────────────

    suspend fun fetchAppConfig(): AppConfig? {
        val res = http.restGetArray("app_config", "id=eq.1&select=*")
        if (res !is AppResult.Success || res.data.length() == 0) return null
        val o = res.data.getJSONObject(0)
        return AppConfig(
            maintenanceMode = o.optAnyBool("maintenance_mode"),
            maintenanceMessage = o.optAnyString("maintenance_message"),
            minAndroidVersion = o.optAnyString("min_android_version").ifBlank { "1.0" },
            announcementBanner = o.optAnyString("announcement_banner"),
            storiesEnabled = o.optAnyBool("stories_enabled", default = true),
            callsEnabled = o.optAnyBool("calls_enabled", default = true),
            registrationsEnabled = o.optAnyBool("registrations_enabled", default = true),
        )
    }

    // ── Device Token Registration (graceful if FCM not configured) ────────────

    suspend fun registerDeviceToken(token: String, platform: String = "android"): AppResult<Unit> {
        val me = currentUserId ?: return AppResult.Error("Not signed in", 401)
        if (token.isBlank()) return AppResult.Error("Empty token")
        val body = JSONObject()
            .put("user_id", me)
            .put("token", token)
            .put("platform", platform)
        return when (val r = http.restPost("device_tokens", body, prefer = "resolution=merge-duplicates,return=minimal")) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    private suspend fun enrichProfileStats(profile: Profile): Profile {
        val me = currentUserId
        val encodedId = SupabaseConfig.encodeQuery(profile.id)
        val followersRes = http.restGetArray("follows", "following_id=eq.$encodedId&select=follower_id")
        val followingRes = http.restGetArray("follows", "follower_id=eq.$encodedId&select=following_id")
        val postsRes = http.restGetArray("posts", "user_id=eq.$encodedId&select=id")

        var isFollowing = profile.isFollowing
        val followersCount = if (followersRes is AppResult.Success) {
            if (!me.isNullOrBlank()) {
                for (i in 0 until followersRes.data.length()) {
                    if (followersRes.data.getJSONObject(i).optAnyString("follower_id") == me) {
                        isFollowing = true
                    }
                }
            }
            followersRes.data.length()
        } else profile.followersCount

        val followingCount = if (followingRes is AppResult.Success) followingRes.data.length() else profile.followingCount
        val postsCount = if (postsRes is AppResult.Success) postsRes.data.length() else profile.postsCount

        return profile.copy(
            followersCount = followersCount,
            followingCount = followingCount,
            postsCount = postsCount,
            isFollowing = isFollowing,
        )
    }

    companion object {
        fun looksLikeEmail(input: String): Boolean {
            val s = input.trim()
            return s.contains("@") && !s.startsWith("@") && s.substringAfter("@").contains(".")
        }

        fun splitFullName(fullName: String): Pair<String, String> {
            val cleaned = fullName.trim().replace(Regex("\\s+"), " ")
            if (cleaned.isBlank()) return "" to ""
            val spaceIdx = cleaned.indexOf(' ')
            return if (spaceIdx == -1) cleaned to ""
            else cleaned.substring(0, spaceIdx) to cleaned.substring(spaceIdx + 1).trim()
        }

        /**
         * Sorts discovered accounts strictly:
         * 1. Developers first
         * 2. Verified accounts second
         * 3. Newest (createdAt descending)
         * 4. Most active (postsCount + followersCount descending)
         */
        fun sortDiscoverProfiles(profiles: List<Profile>): List<Profile> =
            profiles
                .filterNot { it.isSuspended }
                .sortedWith(
                    compareByDescending<Profile> { it.isDeveloper }
                        .thenByDescending { it.isVerified }
                        .thenByDescending { it.createdAt }
                        .thenByDescending { it.postsCount + it.followersCount }
                )

        fun parseProfile(json: JSONObject): Profile {
            val username = json.optAnyString("username", "handle").ifBlank { "user" }
            val firstName = json.optAnyString("first_name")
            val lastName = json.optAnyString("last_name")
            val legacyDisplay = json.optAnyString("display_name", "full_name", "name")
            val resolvedDisplay = Profile.composeDisplayName(firstName, lastName, username)
                .ifBlank { legacyDisplay }
                .ifBlank { "SumerGram User" }
            val isDevFlag = json.optAnyBool("is_developer")
            val parsedRole = UserRole.fromWire(json.optNullableString("role")).let {
                if (isDevFlag) UserRole.DEVELOPER else it
            }
            return Profile(
                id = json.optAnyString("id", "user_id"),
                authUid = json.optNullableString("auth_uid"),
                autoCode = json.optNullableString("auto_code"),
                username = username,
                firstName = firstName,
                lastName = lastName,
                displayName = resolvedDisplay,
                bio = json.optAnyString("bio", "about"),
                avatarUrl = json.optNullableString("avatar_url", "photo_url", "profile_image_url"),
                coverUrl = json.optNullableString("cover_url", "banner_url", "cover_image_url"),
                isOnline = json.optAnyBool("is_online", "online"),
                isPrivate = json.optAnyBool("is_private", "private"),
                followersCount = json.optAnyInt("followers_count"),
                followingCount = json.optAnyInt("following_count"),
                postsCount = json.optAnyInt("posts_count"),
                role = parsedRole,
                isDeveloperFlag = isDevFlag,
                isVerified = json.optAnyBool("is_verified"),
                verifiedAt = json.optNullableString("verified_at"),
                verifiedStyle = json.optNullableString("verified_style"),
                verifiedColorKey = json.optNullableString("verified_color_key"),
                isSuspended = json.optAnyBool("is_suspended"),
                suspendReason = json.optNullableString("suspend_reason"),
                lastSeenAt = json.optNullableString("last_seen_at"),
                privacyCalls = PrivacyScope.fromWire(json.optNullableString("privacy_calls")),
                createdAt = json.optAnyString("created_at"),
            )
        }

        fun parseVerificationRequest(json: JSONObject): VerificationRequest = VerificationRequest(
            id = json.optAnyString("id"),
            userId = json.optAnyString("user_id"),
            category = json.optAnyString("category").ifBlank { "creator" },
            reason = json.optAnyString("reason"),
            referenceUrl = json.optNullableString("reference_url"),
            status = VerificationStatus.fromWire(json.optNullableString("status")),
            adminNote = json.optNullableString("admin_note"),
            createdAt = json.optAnyString("created_at"),
            reviewedAt = json.optNullableString("reviewed_at"),
        )
    }
}

sealed class SignUpOutcome {
    data class SignedIn(val session: AuthSession) : SignUpOutcome()
    data object EmailVerificationRequired : SignUpOutcome()
}
