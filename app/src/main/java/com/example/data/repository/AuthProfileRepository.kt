package com.example.data.repository

import android.net.Uri
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseHttpClient
import com.example.data.remote.SupabaseRealtimeClient
import com.example.data.remote.optAnyBool
import com.example.data.remote.optAnyInt
import com.example.data.remote.optAnyString
import com.example.data.remote.optNullableString
import com.example.domain.AppResult
import com.example.domain.AuthSession
import com.example.domain.Profile
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class AuthProfileRepository(
    private val http: SupabaseHttpClient,
    private val realtime: SupabaseRealtimeClient,
) {
    val currentSession: AuthSession?
        get() = http.currentSession

    val currentUserId: String?
        get() = http.currentSession?.userId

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

    suspend fun signIn(email: String, password: String): AppResult<AuthSession> {
        val normalizedEmail = email.trim().lowercase()
        val payload = JSONObject()
            .put("email", normalizedEmail)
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
                val userEmail = userObj?.optString("email").orEmpty().ifBlank { normalizedEmail }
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

    suspend fun signUp(
        email: String,
        password: String,
        username: String,
        displayName: String,
    ): AppResult<SignUpOutcome> {
        val normalizedEmail = email.trim().lowercase()
        val cleanUsername = username.trim().lowercase()
        val cleanDisplay = displayName.trim().ifBlank { cleanUsername }
        val metadata = JSONObject()
            .put("username", cleanUsername)
            .put("display_name", cleanDisplay)
            .put("full_name", cleanDisplay)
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

    suspend fun signOut() {
        runCatching { http.authPost("logout", JSONObject(), useBearer = true) }
        runCatching { realtime.disconnect() }
        http.updateSession(null)
    }

    suspend fun ensureProfileRowForCurrentUser(): AppResult<Profile> {
        val session = currentSession ?: return AppResult.Error("Please sign in first.", 401)
        val existing = getProfile(session.userId)
        if (existing is AppResult.Success) return existing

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
        return getProfile(session.userId)
    }

    private suspend fun ensureProfileRow(userId: String, username: String, displayName: String) {
        val existing = getProfile(userId)
        if (existing is AppResult.Success) return
        val cleanUser = username.trim().lowercase().replace(Regex("[^a-z0-9_]"), "").ifBlank { "user" }
        val body = JSONObject()
            .put("id", userId)
            .put("username", cleanUser)
            .put("display_name", displayName.trim().ifBlank { cleanUser })
        val res = http.restPost("profiles", body, prefer = "resolution=merge-duplicates,return=representation")
        if (res is AppResult.Error && res.code == 409) {
            val fallbackUser = "${cleanUser.take(18)}_${userId.take(4)}"
            val retryBody = JSONObject()
                .put("id", userId)
                .put("username", fallbackUser)
                .put("display_name", displayName.trim().ifBlank { cleanUser })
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

    suspend fun searchProfiles(queryText: String, limit: Int = 25): AppResult<List<Profile>> {
        val safe = queryText.trim().replace(",", "").replace("(", "").replace(")", "")
        val query = if (safe.isBlank()) {
            "select=*&limit=$limit"
        } else {
            val enc = SupabaseConfig.encodeQuery("*$safe*")
            "or=(username.ilike.$enc,display_name.ilike.$enc)&select=*&limit=$limit"
        }
        return when (val res = http.restGetArray("profiles", query)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val list = mutableListOf<Profile>()
                for (i in 0 until res.data.length()) {
                    list.add(parseProfile(res.data.getJSONObject(i)))
                }
                AppResult.Success(list)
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
            .put("display_name", displayName.trim())
            .put("username", username.trim().lowercase())
            .put("bio", bio.trim())
        avatarUrl?.let { patch.put("avatar_url", it) }
        coverUrl?.let { patch.put("cover_url", it) }

        return when (val res = http.restPatch("profiles", "id=eq.${SupabaseConfig.encodeQuery(uid)}", patch)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                if (res.data.length() > 0) AppResult.Success(enrichProfileStats(parseProfile(res.data.getJSONObject(0))))
                else getProfile(uid)
            }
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

    suspend fun submitReport(targetType: String, targetId: String, reason: String): AppResult<Unit> {
        val me = currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val payload = JSONObject()
            .put("user_id", me)
            .put("type", "report")
            .put("title", "Report: $targetType")
            .put("body", "$targetId — ${reason.trim()}")
        return when (val res = http.restPost("notifications", payload)) {
            is AppResult.Error -> res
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
        fun parseProfile(json: JSONObject): Profile = Profile(
            id = json.optAnyString("id", "user_id"),
            username = json.optAnyString("username", "handle").ifBlank { "user" },
            displayName = json.optAnyString("display_name", "full_name", "name", "username").ifBlank { "SumerGram User" },
            bio = json.optAnyString("bio", "about"),
            avatarUrl = json.optNullableString("avatar_url", "photo_url", "profile_image_url"),
            coverUrl = json.optNullableString("cover_url", "banner_url", "cover_image_url"),
            isOnline = json.optAnyBool("is_online", "online"),
            isPrivate = json.optAnyBool("is_private", "private"),
            followersCount = json.optAnyInt("followers_count"),
            followingCount = json.optAnyInt("following_count"),
            postsCount = json.optAnyInt("posts_count"),
        )
    }
}

sealed class SignUpOutcome {
    data class SignedIn(val session: AuthSession) : SignUpOutcome()
    data object EmailVerificationRequired : SignUpOutcome()
}
