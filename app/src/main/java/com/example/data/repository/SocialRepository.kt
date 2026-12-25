package com.example.data.repository

import android.net.Uri
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseHttpClient
import com.example.data.remote.optAnyBool
import com.example.data.remote.optAnyInt
import com.example.data.remote.optAnyString
import com.example.data.remote.optNullableString
import com.example.data.remote.optStringList
import com.example.domain.AppResult
import com.example.domain.Comment
import com.example.domain.MediaType
import com.example.domain.Post
import com.example.domain.Story
import com.example.domain.StoryPrivacy
import com.example.domain.StoryViewer
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class SocialRepository(
    private val http: SupabaseHttpClient,
    private val profiles: AuthProfileRepository,
) {
    suspend fun fetchFeedPosts(
        limit: Int = 20,
        offset: Int = 0,
        authorFilterId: String? = null,
        searchQuery: String? = null,
    ): AppResult<List<Post>> {
        val parts = mutableListOf("select=*", "order=created_at.desc", "limit=$limit", "offset=$offset")
        if (!authorFilterId.isNullOrBlank()) {
            parts.add("user_id=eq.${SupabaseConfig.encodeQuery(authorFilterId)}")
        }
        if (!searchQuery.isNullOrBlank()) {
            val safe = searchQuery.trim().replace(",", "")
            parts.add("content=ilike.${SupabaseConfig.encodeQuery("*$safe*")}")
        }
        return when (val res = http.restGetArray("posts", parts.joinToString("&"))) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val rawPosts = mutableListOf<Post>()
                val authorIds = mutableSetOf<String>()
                for (i in 0 until res.data.length()) {
                    val p = parsePost(res.data.getJSONObject(i))
                    if (p.isArchived) continue
                    rawPosts.add(p)
                    if (p.authorId.isNotBlank()) authorIds.add(p.authorId)
                }
                val profileMap = profiles.getProfilesByIds(authorIds)
                val me = profiles.currentUserId
                val likedIds = if (!me.isNullOrBlank()) fetchMyPostIds("post_likes", me) else emptySet()
                val savedIds = if (!me.isNullOrBlank()) fetchMyPostIds("saved_posts", me) else emptySet()

                val enriched = rawPosts.map { post ->
                    post.copy(
                        author = profileMap[post.authorId],
                        isLiked = post.id in likedIds,
                        isSaved = post.id in savedIds,
                    )
                }.let { list ->
                    if (!authorFilterId.isNullOrBlank()) {
                        list.sortedWith(compareByDescending<Post> { it.isPinned }.thenByDescending { it.createdAt })
                    } else list
                }
                AppResult.Success(enriched)
            }
        }
    }

    suspend fun fetchSavedPosts(): AppResult<List<Post>> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val savedIds = fetchMyPostIds("saved_posts", me)
        if (savedIds.isEmpty()) return AppResult.Success(emptyList())
        val safeIds = savedIds.map { it.trim().replace(Regex("[^a-zA-Z0-9_-]"), "") }.filter { it.isNotBlank() }.distinct()
        val rawPosts = mutableListOf<Post>()
        val authorIds = mutableSetOf<String>()
        for (chunk in safeIds.chunked(50)) {
            val joined = chunk.joinToString(",")
            val res = http.restGetArray("posts", "id=in.(${SupabaseConfig.encodeQuery(joined)})&select=*&order=created_at.desc")
            if (res is AppResult.Error) return res
            val arr = (res as AppResult.Success).data
            for (i in 0 until arr.length()) {
                val p = parsePost(arr.getJSONObject(i))
                rawPosts.add(p)
                if (p.authorId.isNotBlank()) authorIds.add(p.authorId)
            }
        }
        val profileMap = profiles.getProfilesByIds(authorIds)
        val likedIds = fetchMyPostIds("post_likes", me)
        return AppResult.Success(
            rawPosts
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt }
                .map { it.copy(author = profileMap[it.authorId], isSaved = true, isLiked = it.id in likedIds) }
        )
    }

    private suspend fun fetchMyPostIds(table: String, userId: String): Set<String> {
        val res = http.restGetArray(table, "user_id=eq.${SupabaseConfig.encodeQuery(userId)}&select=post_id")
        if (res !is AppResult.Success) return emptySet()
        val set = mutableSetOf<String>()
        for (i in 0 until res.data.length()) {
            val id = res.data.getJSONObject(i).optAnyString("post_id")
            if (id.isNotBlank()) set.add(id)
        }
        return set
    }

    suspend fun createPost(
        caption: String,
        mediaUri: Uri?,
        isVideo: Boolean,
        ownerUsername: String = "",
        visibility: String = "public",
        isSpoiler: Boolean = false,
        durationSec: Int = 0,
        onProgress: (Int) -> Unit = {},
    ): AppResult<Post> = createPostMulti(
        caption = caption,
        mediaItems = if (mediaUri != null) listOf(mediaUri to isVideo) else emptyList(),
        aspectRatio = 0f,
        ownerUsername = ownerUsername,
        visibility = visibility,
        isSpoiler = isSpoiler,
        durationSec = durationSec,
        onProgress = onProgress,
    )

    suspend fun createPostMulti(
        caption: String,
        mediaItems: List<Pair<Uri, Boolean>>,
        aspectRatio: Float = 0f,
        ownerUsername: String = "",
        visibility: String = "public",
        isSpoiler: Boolean = false,
        durationSec: Int = 0,
        onProgress: (Int) -> Unit = {},
    ): AppResult<Post> {
        val uid = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val uploadedUrls = mutableListOf<String>()
        var hasVideo = false

        mediaItems.forEachIndexed { idx, (uri, isVideo) ->
            if (isVideo) hasVideo = true
            val ext = if (isVideo) "mp4" else "jpg"
            val mime = if (isVideo) "video/mp4" else "image/jpeg"
            val path = "$uid/${UUID.randomUUID()}.$ext"
            val itemBase = (idx * 100) / mediaItems.size.coerceAtLeast(1)
            val itemSpan = 100 / mediaItems.size.coerceAtLeast(1)
            when (
                val upload = http.uploadUri("post-media", path, uri, mime) { pct ->
                    onProgress((itemBase + (pct * itemSpan) / 100).coerceIn(0, 99))
                }
            ) {
                is AppResult.Error -> return upload
                is AppResult.Success -> uploadedUrls.add(upload.data)
            }
        }
        onProgress(95)

        val trimmed = caption.trim()
        val resolvedVisibility = visibility.lowercase().trim().takeIf { it in setOf("public", "followers", "private") } ?: "public"
        val mediaType = when {
            uploadedUrls.isEmpty() -> "text"
            hasVideo -> "video"
            else -> "image"
        }
        val primaryUrl = uploadedUrls.firstOrNull().orEmpty()
        val body = JSONObject()
            .put("user_id", uid)
            .put("owner_username", ownerUsername.trim().removePrefix("@"))
            .put("caption", trimmed)
            .put("content", trimmed)
            .put("media_url", primaryUrl)
            .put("media_type", mediaType)
            .put("is_video", hasVideo)
            .put("duration_sec", durationSec.coerceAtLeast(0))
            .put("visibility", resolvedVisibility)
            .put("is_archived", false)
            .put("is_spoiler", isSpoiler)
        if (uploadedUrls.isNotEmpty()) {
            val arr = JSONArray()
            uploadedUrls.forEach { arr.put(it) }
            body.put("media_urls", arr)
        }
        if (aspectRatio > 0f) body.put("aspect_ratio", aspectRatio.toDouble())
        val hashtags = extractHashtags(trimmed)
        if (hashtags.isNotEmpty()) {
            val hArr = JSONArray()
            hashtags.forEach { hArr.put(it) }
            body.put("hashtags", hArr)
        }

        val res = http.restPost("posts", body)
        if (res is AppResult.Error && (res.code == 400 || res.message.contains("column", ignoreCase = true))) {
            // Live-schema fallback without optional extended columns (media_urls, aspect_ratio, hashtags)
            val liveCore = JSONObject()
                .put("user_id", uid)
                .put("owner_username", ownerUsername.trim().removePrefix("@"))
                .put("caption", trimmed)
                .put("content", trimmed)
                .put("media_url", primaryUrl)
                .put("media_type", mediaType)
                .put("is_video", hasVideo)
                .put("duration_sec", durationSec.coerceAtLeast(0))
                .put("visibility", resolvedVisibility)
                .put("is_archived", false)
                .put("is_spoiler", isSpoiler)
            val coreRes = http.restPost("posts", liveCore)
            if (coreRes is AppResult.Success) {
                onProgress(100)
                return if (coreRes.data.length() > 0) {
                    AppResult.Success(parsePost(coreRes.data.getJSONObject(0)).copy(mediaUrls = uploadedUrls))
                } else {
                    AppResult.Error("Post created but no record returned.")
                }
            }
            val legacy = JSONObject()
                .put("user_id", uid)
                .put("content", trimmed)
                .put("media_url", primaryUrl)
                .put("media_type", mediaType)
            val fallbackRes = http.restPost("posts", legacy)
            onProgress(100)
            return when (fallbackRes) {
                is AppResult.Error -> fallbackRes
                is AppResult.Success -> {
                    if (fallbackRes.data.length() > 0) AppResult.Success(parsePost(fallbackRes.data.getJSONObject(0)).copy(mediaUrls = uploadedUrls, isSpoiler = isSpoiler, visibility = resolvedVisibility))
                    else AppResult.Error("Post created but no record returned.")
                }
            }
        }
        onProgress(100)
        return when (res) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                if (res.data.length() > 0) AppResult.Success(parsePost(res.data.getJSONObject(0)))
                else AppResult.Error("Post created but no record returned.")
            }
        }
    }

    suspend fun updatePost(postId: String, newContent: String): AppResult<Post> {
        val body = JSONObject().put("content", newContent.trim())
        return when (val res = http.restPatch("posts", "id=eq.${SupabaseConfig.encodeQuery(postId)}", body)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                if (res.data.length() > 0) AppResult.Success(parsePost(res.data.getJSONObject(0)))
                else AppResult.Error("Unable to update post.")
            }
        }
    }

    suspend fun togglePinPost(postId: String, pinned: Boolean): AppResult<Unit> =
        when (val r = http.restPatch("posts", "id=eq.${SupabaseConfig.encodeQuery(postId)}", JSONObject().put("is_pinned", pinned))) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }

    suspend fun deletePost(postId: String): AppResult<Unit> =
        http.restDelete("posts", "id=eq.${SupabaseConfig.encodeQuery(postId)}")

    suspend fun toggleLike(postId: String, currentlyLiked: Boolean): AppResult<Boolean> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        return if (currentlyLiked) {
            val q = "post_id=eq.${SupabaseConfig.encodeQuery(postId)}&user_id=eq.${SupabaseConfig.encodeQuery(me)}"
            when (val r = http.restDelete("post_likes", q)) {
                is AppResult.Error -> r
                is AppResult.Success -> AppResult.Success(false)
            }
        } else {
            val body = JSONObject().put("post_id", postId).put("user_id", me)
            when (val r = http.restPost("post_likes", body)) {
                is AppResult.Error -> if (r.code == 409) AppResult.Success(true) else r
                is AppResult.Success -> AppResult.Success(true)
            }
        }
    }

    suspend fun toggleSave(postId: String, currentlySaved: Boolean): AppResult<Boolean> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        return if (currentlySaved) {
            val q = "post_id=eq.${SupabaseConfig.encodeQuery(postId)}&user_id=eq.${SupabaseConfig.encodeQuery(me)}"
            when (val r = http.restDelete("saved_posts", q)) {
                is AppResult.Error -> r
                is AppResult.Success -> AppResult.Success(false)
            }
        } else {
            val body = JSONObject().put("post_id", postId).put("user_id", me)
            when (val r = http.restPost("saved_posts", body)) {
                is AppResult.Error -> if (r.code == 409) AppResult.Success(true) else r
                is AppResult.Success -> AppResult.Success(true)
            }
        }
    }

    suspend fun fetchComments(postId: String): AppResult<List<Comment>> {
        val q = "post_id=eq.${SupabaseConfig.encodeQuery(postId)}&select=*&order=created_at.asc"
        return when (val res = http.restGetArray("comments", q)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val list = mutableListOf<Comment>()
                val authorIds = mutableSetOf<String>()
                for (i in 0 until res.data.length()) {
                    val obj = res.data.getJSONObject(i)
                    val authorId = obj.optAnyString("user_id", "author_id")
                    if (authorId.isNotBlank()) authorIds.add(authorId)
                    list.add(
                        Comment(
                            id = obj.optAnyString("id"),
                            postId = obj.optAnyString("post_id"),
                            authorId = authorId,
                            content = obj.optAnyString("content", "body", "text"),
                            createdAt = obj.optAnyString("created_at"),
                        )
                    )
                }
                val profileMap = profiles.getProfilesByIds(authorIds)
                AppResult.Success(list.map { it.copy(author = profileMap[it.authorId]) })
            }
        }
    }

    suspend fun addComment(postId: String, content: String): AppResult<Comment> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val body = JSONObject()
            .put("post_id", postId)
            .put("user_id", me)
            .put("content", content.trim())
        return when (val res = http.restPost("comments", body)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val obj = if (res.data.length() > 0) res.data.getJSONObject(0) else JSONObject()
                val myProfile = (profiles.getProfile(me) as? AppResult.Success)?.data
                AppResult.Success(
                    Comment(
                        id = obj.optAnyString("id").ifBlank { UUID.randomUUID().toString() },
                        postId = postId,
                        authorId = me,
                        author = myProfile,
                        content = content.trim(),
                        createdAt = obj.optAnyString("created_at"),
                    )
                )
            }
        }
    }

    suspend fun deleteComment(commentId: String): AppResult<Unit> =
        http.restDelete("comments", "id=eq.${SupabaseConfig.encodeQuery(commentId)}")

    // ── Stories ───────────────────────────────────────────────────────────────

    suspend fun fetchActiveStories(): AppResult<List<Story>> {
        val nowIso = isoNow()
        val q = "select=*&expires_at=gt.${SupabaseConfig.encodeQuery(nowIso)}&order=created_at.desc&limit=50"
        val res = when (val filtered = http.restGetArray("stories", q)) {
            is AppResult.Success -> filtered
            is AppResult.Error -> http.restGetArray("stories", "select=*&order=created_at.desc&limit=50")
        }
        return when (res) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val list = mutableListOf<Story>()
                val authorIds = mutableSetOf<String>()
                for (i in 0 until res.data.length()) {
                    val obj = res.data.getJSONObject(i)
                    val authorId = obj.optAnyString("user_id", "author_id")
                    val url = obj.optAnyString("media_url", "image_url", "video_url")
                    if (url.isBlank()) continue
                    if (authorId.isNotBlank()) authorIds.add(authorId)
                    val expiresAt = obj.optAnyString("expires_at")
                    val createdAt = obj.optAnyString("created_at")
                    if (isStoryExpired(expiresAt, createdAt)) continue
                    list.add(
                        Story(
                            id = obj.optAnyString("id"),
                            authorId = authorId,
                            mediaUrl = url,
                            mediaType = parseMediaType(obj.optAnyString("media_type"), url),
                            caption = obj.optAnyString("caption", "content"),
                            createdAt = createdAt,
                            expiresAt = expiresAt,
                            viewsCount = obj.optAnyInt("views_count"),
                            privacy = StoryPrivacy.fromWire(obj.optNullableString("privacy")),
                            allowedUserIds = obj.optStringList("allowed_user_ids"),
                            hiddenUserIds = obj.optStringList("hidden_user_ids"),
                            overlayJson = obj.optNullableString("overlay_json"),
                            durationSec = obj.optAnyInt("duration_sec", default = 5).coerceIn(3, 60),
                        )
                    )
                }
                val profileMap = profiles.getProfilesByIds(authorIds)
                val me = profiles.currentUserId
                val viewedIds = if (!me.isNullOrBlank()) fetchMyViewedStories(me) else emptySet()
                AppResult.Success(
                    list.map { it.copy(author = profileMap[it.authorId], isViewed = it.id in viewedIds) }
                )
            }
        }
    }

    private suspend fun fetchMyViewedStories(userId: String): Set<String> {
        val res = http.restGetArray("story_views", "viewer_id=eq.${SupabaseConfig.encodeQuery(userId)}&select=story_id")
        if (res !is AppResult.Success) return emptySet()
        val set = mutableSetOf<String>()
        for (i in 0 until res.data.length()) {
            val id = res.data.getJSONObject(i).optAnyString("story_id")
            if (id.isNotBlank()) set.add(id)
        }
        return set
    }

    suspend fun createStory(
        mediaUri: Uri,
        isVideo: Boolean,
        caption: String,
        privacy: StoryPrivacy = StoryPrivacy.PUBLIC,
        allowedUserIds: List<String> = emptyList(),
        hiddenUserIds: List<String> = emptyList(),
        overlayJson: String? = null,
        durationSec: Int = 5,
        onProgress: (Int) -> Unit = {},
    ): AppResult<Story> {
        val uid = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val ext = if (isVideo) "mp4" else "jpg"
        val mime = if (isVideo) "video/mp4" else "image/jpeg"
        val path = "$uid/story_${UUID.randomUUID()}.$ext"
        val url = when (val upload = http.uploadUri("story-media", path, mediaUri, mime, onProgress = onProgress)) {
            is AppResult.Error -> return upload
            is AppResult.Success -> upload.data
        }
        val expiresIso = isoAfterHours(24)
        val body = JSONObject()
            .put("user_id", uid)
            .put("media_url", url)
            .put("media_type", if (isVideo) "video" else "image")
            .put("caption", caption.trim())
            .put("expires_at", expiresIso)
            .put("privacy", privacy.wireValue)
            .put("duration_sec", durationSec.coerceIn(3, 60))
        if (allowedUserIds.isNotEmpty()) {
            body.put("allowed_user_ids", JSONArray().apply { allowedUserIds.forEach(::put) })
        }
        if (hiddenUserIds.isNotEmpty()) {
            body.put("hidden_user_ids", JSONArray().apply { hiddenUserIds.forEach(::put) })
        }
        if (!overlayJson.isNullOrBlank()) body.put("overlay_json", overlayJson)

        val res = http.restPost("stories", body)
        val finalRes = if (res is AppResult.Error && (res.code == 400 || res.message.contains("column", ignoreCase = true))) {
            // Backward compatible fallback
            val legacy = JSONObject()
                .put("user_id", uid)
                .put("media_url", url)
                .put("media_type", if (isVideo) "video" else "image")
                .put("caption", caption.trim())
                .put("expires_at", expiresIso)
            http.restPost("stories", legacy)
        } else res

        return when (finalRes) {
            is AppResult.Error -> finalRes
            is AppResult.Success -> {
                val id = if (finalRes.data.length() > 0) finalRes.data.getJSONObject(0).optAnyString("id") else UUID.randomUUID().toString()
                AppResult.Success(
                    Story(
                        id = id,
                        authorId = uid,
                        mediaUrl = url,
                        mediaType = if (isVideo) MediaType.VIDEO else MediaType.IMAGE,
                        caption = caption.trim(),
                        createdAt = isoNow(),
                        expiresAt = expiresIso,
                        privacy = privacy,
                        allowedUserIds = allowedUserIds,
                        hiddenUserIds = hiddenUserIds,
                        overlayJson = overlayJson,
                        durationSec = durationSec.coerceIn(3, 60),
                    )
                )
            }
        }
    }

    suspend fun deleteStory(storyId: String): AppResult<Unit> =
        http.restDelete("stories", "id=eq.${SupabaseConfig.encodeQuery(storyId)}")

    suspend fun markStoryViewed(storyId: String, authorId: String = "") {
        val me = profiles.currentUserId ?: return
        if (authorId.isNotBlank() && authorId == me) return
        val rpc = http.restRpcRaw("record_story_view", JSONObject().put("p_story_id", storyId))
        if (rpc is AppResult.Error) {
            val body = JSONObject().put("story_id", storyId).put("viewer_id", me)
            http.restPost("story_views", body, prefer = "resolution=ignore-duplicates,return=minimal")
        }
    }

    /**
     * Strictly owner-only: backend RPC `get_story_viewers` rejects non-owners.
     */
    suspend fun fetchStoryViewers(storyId: String, storyAuthorId: String): AppResult<List<StoryViewer>> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        if (me != storyAuthorId) return AppResult.Error("Only the story owner can view viewers.", 403)
        val rpc = http.restRpcArray("get_story_viewers", JSONObject().put("p_story_id", storyId))
        if (rpc is AppResult.Success) {
            val viewers = buildList {
                for (i in 0 until rpc.data.length()) {
                    val o = rpc.data.getJSONObject(i)
                    add(
                        StoryViewer(
                            viewerId = o.optAnyString("viewer_id"),
                            username = o.optAnyString("username").ifBlank { "user" },
                            displayName = o.optAnyString("display_name").ifBlank { "SumerGram User" },
                            avatarUrl = o.optNullableString("avatar_url"),
                            isVerified = o.optAnyBool("is_verified"),
                            viewedAt = o.optAnyString("viewed_at"),
                            reaction = o.optNullableString("reaction"),
                        )
                    )
                }
            }
            return AppResult.Success(viewers)
        }
        // Fallback direct query (still protected by owner-only RLS on story_views)
        val res = http.restGetArray("story_views", "story_id=eq.${SupabaseConfig.encodeQuery(storyId)}&select=viewer_id,created_at&order=created_at.desc")
        return when (res) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val ids = mutableSetOf<String>()
                val pairs = mutableListOf<Pair<String, String>>()
                for (i in 0 until res.data.length()) {
                    val o = res.data.getJSONObject(i)
                    val vid = o.optAnyString("viewer_id")
                    if (vid.isNotBlank() && vid != me) {
                        ids.add(vid)
                        pairs.add(vid to o.optAnyString("created_at"))
                    }
                }
                val profMap = profiles.getProfilesByIds(ids)
                AppResult.Success(
                    pairs.map { (vid, ts) ->
                        val p = profMap[vid]
                        StoryViewer(
                            viewerId = vid,
                            username = p?.username ?: "user",
                            displayName = p?.displayName ?: "SumerGram User",
                            avatarUrl = p?.avatarUrl,
                            isVerified = p?.isVerified ?: false,
                            viewedAt = ts,
                        )
                    }
                )
            }
        }
    }

    suspend fun reactToStory(storyId: String, emoji: String): AppResult<Unit> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val body = JSONObject()
            .put("story_id", storyId)
            .put("user_id", me)
            .put("emoji", emoji)
        return when (val r = http.restPost("story_reactions", body, prefer = "resolution=merge-duplicates,return=minimal")) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    private fun parsePost(obj: JSONObject): Post {
        val url = obj.optNullableString("media_url", "image_url", "video_url")
        val urls = obj.optStringList("media_urls").ifEmpty {
            if (!url.isNullOrBlank()) listOf(url) else emptyList()
        }
        val aspect = if (obj.has("aspect_ratio") && !obj.isNull("aspect_ratio")) {
            obj.optDouble("aspect_ratio", 0.0).toFloat()
        } else 0f
        val caption = obj.optAnyString("caption")
        val content = obj.optAnyString("content", "body").ifBlank { caption }
        val resolvedType = parseMediaType(obj.optAnyString("media_type"), url ?: urls.firstOrNull())
        val isVideo = obj.optAnyBool("is_video") || resolvedType == MediaType.VIDEO
        return Post(
            id = obj.optAnyString("id"),
            authorId = obj.optAnyString("user_id", "author_id"),
            ownerUsername = obj.optAnyString("owner_username"),
            caption = caption.ifBlank { content },
            content = content,
            mediaUrl = url ?: urls.firstOrNull(),
            mediaUrls = urls,
            mediaType = if (isVideo) MediaType.VIDEO else resolvedType,
            isVideo = isVideo,
            durationSec = obj.optAnyInt("duration_sec"),
            aspectRatio = aspect,
            likesCount = obj.optAnyInt("likes_count"),
            commentsCount = obj.optAnyInt("comments_count"),
            viewsCount = obj.optAnyInt("views_count"),
            isPinned = obj.optAnyBool("is_pinned"),
            isArchived = obj.optAnyBool("is_archived"),
            isSpoiler = obj.optAnyBool("is_spoiler"),
            visibility = obj.optAnyString("visibility").ifBlank { "public" },
            createdAt = obj.optAnyString("created_at"),
        )
    }

    private fun isoNow(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    private fun isStoryExpired(expiresAt: String, createdAt: String): Boolean {
        val nowMs = System.currentTimeMillis()
        val expMs = parseIsoMillis(expiresAt)
        if (expMs != null) return expMs <= nowMs
        val creMs = parseIsoMillis(createdAt)
        if (creMs != null) return (nowMs - creMs) >= 24L * 3600_000L
        return false
    }

    private fun parseIsoMillis(raw: String): Long? {
        if (raw.isBlank()) return null
        val cleaned = raw.trim()
            .replace(" ", "T")
            .replace(Regex("\\+00:00$"), "Z")
            .replace(Regex("(\\.\\d{3})\\d+"), "$1")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSX",
            "yyyy-MM-dd'T'HH:mm:ssX",
        )
        for (p in patterns) {
            val res = runCatching {
                SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(cleaned)?.time
            }.getOrNull()
            if (res != null) return res
        }
        return null
    }

    private fun isoAfterHours(hours: Int): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(System.currentTimeMillis() + hours * 3600_000L))
    }

    companion object {
        fun extractHashtags(text: String): List<String> =
            Regex("#([\\p{L}0-9_]+)")
                .findAll(text)
                .map { it.groupValues[1].lowercase() }
                .distinct()
                .take(15)
                .toList()

        fun parseMediaType(raw: String, url: String?): MediaType {
            val lower = raw.lowercase()
            val urlLower = url?.lowercase().orEmpty()
            return when {
                lower.contains("video") || urlLower.endsWith(".mp4") || urlLower.endsWith(".mov") || urlLower.endsWith(".webm") -> MediaType.VIDEO
                lower.contains("audio") || lower.contains("voice") || urlLower.endsWith(".m4a") || urlLower.endsWith(".aac") || urlLower.endsWith(".mp3") -> MediaType.AUDIO
                lower.contains("doc") || lower.contains("file") || urlLower.endsWith(".pdf") -> MediaType.DOCUMENT
                lower.contains("image") || lower.contains("photo") || !url.isNullOrBlank() -> MediaType.IMAGE
                else -> MediaType.TEXT
            }
        }
    }
}
