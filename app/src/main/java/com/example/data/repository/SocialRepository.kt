package com.example.data.repository

import android.net.Uri
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseHttpClient
import com.example.data.remote.optAnyInt
import com.example.data.remote.optAnyString
import com.example.data.remote.optNullableString
import com.example.domain.AppResult
import com.example.domain.Comment
import com.example.domain.MediaType
import com.example.domain.Post
import com.example.domain.Story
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
        onProgress: (Int) -> Unit = {},
    ): AppResult<Post> {
        val uid = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        var mediaUrl: String? = null
        var mediaType = "text"

        if (mediaUri != null) {
            val ext = if (isVideo) "mp4" else "jpg"
            val mime = if (isVideo) "video/mp4" else "image/jpeg"
            val path = "$uid/${UUID.randomUUID()}.$ext"
            when (val upload = http.uploadUri("post-media", path, mediaUri, mime, onProgress = onProgress)) {
                is AppResult.Error -> return upload
                is AppResult.Success -> {
                    mediaUrl = upload.data
                    mediaType = if (isVideo) "video" else "image"
                }
            }
        }

        val body = JSONObject()
            .put("user_id", uid)
            .put("content", caption.trim())
            .put("media_type", mediaType)
        mediaUrl?.let { body.put("media_url", it) }

        return when (val res = http.restPost("posts", body)) {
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
        return when (val res = http.restPost("stories", body)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val id = if (res.data.length() > 0) res.data.getJSONObject(0).optAnyString("id") else UUID.randomUUID().toString()
                AppResult.Success(
                    Story(
                        id = id,
                        authorId = uid,
                        mediaUrl = url,
                        mediaType = if (isVideo) MediaType.VIDEO else MediaType.IMAGE,
                        caption = caption.trim(),
                        createdAt = isoNow(),
                        expiresAt = expiresIso,
                    )
                )
            }
        }
    }

    suspend fun markStoryViewed(storyId: String, authorId: String = "") {
        val me = profiles.currentUserId ?: return
        if (authorId.isNotBlank() && authorId == me) return
        val body = JSONObject().put("story_id", storyId).put("viewer_id", me)
        http.restPost("story_views", body, prefer = "resolution=ignore-duplicates,return=minimal")
    }

    private fun parsePost(obj: JSONObject): Post {
        val url = obj.optNullableString("media_url", "image_url", "video_url")
        return Post(
            id = obj.optAnyString("id"),
            authorId = obj.optAnyString("user_id", "author_id"),
            content = obj.optAnyString("content", "caption", "body"),
            mediaUrl = url,
            mediaType = parseMediaType(obj.optAnyString("media_type"), url),
            likesCount = obj.optAnyInt("likes_count"),
            commentsCount = obj.optAnyInt("comments_count"),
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
        // Normalize space separator, +00:00 -> Z, and truncate micro/nanoseconds to 3ms digits for SimpleDateFormat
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
