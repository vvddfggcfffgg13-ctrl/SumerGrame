package com.example.data.repository

import com.example.domain.MigrationFileType
import com.example.domain.PrivacyScope
import com.example.domain.Profile
import org.json.JSONArray
import org.json.JSONObject

/**
 * Schema-strict DTOs for the live SumerGram Supabase schema.
 *
 * Enforces the live column contract:
 * - `profiles`: `first_name`, `last_name`, `privacy_calls`, `is_developer`, `verified_style`,
 *   `verified_color_key` (never writes `display_name`).
 * - `conversations`: `user_a`, `user_b`, `created_by`, `last_message_at`, `updated_at`.
 * - `notifications`: `recipient_id`, `actor_id`, `type`, `reference_id`, `content`, `is_read`.
 * - `posts`: supports text-only (`media_url = ""`), `caption`/`content`, `visibility`, `is_spoiler`.
 * - `channels`: `name`, `username`, `description`, `visibility`, `is_private`.
 */
data class ProfilePatchDto(
    val firstName: String,
    val lastName: String,
    val bio: String,
    val username: String? = null,
    val privacyCalls: PrivacyScope? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("first_name", firstName.trim())
        put("last_name", lastName.trim())
        put("bio", bio.trim())
        if (!username.isNullOrBlank()) put("username", username.trim().lowercase())
        if (privacyCalls != null) put("privacy_calls", privacyCalls.name.lowercase())
    }
}

data class ConversationCreateDto(
    val userA: String,
    val userB: String,
    val createdBy: String,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("user_a", userA)
        .put("user_b", userB)
        .put("created_by", createdBy)
}

data class NotificationInsertDto(
    val recipientId: String,
    val actorId: String?,
    val type: String,
    val title: String,
    val content: String,
    val referenceId: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("recipient_id", recipientId)
        if (!actorId.isNullOrBlank()) put("actor_id", actorId)
        put("type", type)
        put("title", title)
        put("content", content)
        if (!referenceId.isNullOrBlank()) put("reference_id", referenceId)
    }
}

data class PostCreateDto(
    val userId: String,
    val ownerUsername: String,
    val text: String,
    val mediaUrl: String = "",
    val mediaUrls: List<String> = emptyList(),
    val mediaType: String = "text",
    val isVideo: Boolean = false,
    val durationSec: Int = 0,
    val visibility: String = "public",
    val isSpoiler: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("user_id", userId)
        put("owner_username", ownerUsername)
        put("caption", text)
        put("content", text)
        put("media_url", mediaUrl)
        put("media_urls", JSONArray(mediaUrls))
        put("media_type", mediaType)
        put("is_video", isVideo)
        put("duration_sec", durationSec.coerceAtLeast(0))
        put("visibility", visibility)
        put("is_archived", false)
        put("is_spoiler", isSpoiler)
    }
}

/**
 * Strict payload for inserting into the live `channels` table.
 * Sends ONLY: owner_id, name, username (null if blank), description,
 * avatar_url (null if blank), visibility ("public"|"private"), is_private.
 */
data class CreateChannelRequest(
    val ownerId: String,
    val name: String,
    val username: String? = null,
    val description: String = "",
    val avatarUrl: String? = null,
    val visibility: String = "public",
    val isPrivate: Boolean = false,
) {
    val cleanUsername: String? = username?.trim()?.removePrefix("@")?.lowercase()?.takeIf { it.isNotBlank() }
    val cleanAvatarUrl: String? = avatarUrl?.trim()?.takeIf { it.isNotBlank() }
    val resolvedVisibility: String = if (isPrivate || visibility.equals("private", ignoreCase = true)) "private" else "public"
    val resolvedIsPrivate: Boolean = resolvedVisibility == "private"

    fun toJson(): JSONObject = JSONObject()
        .put("owner_id", ownerId)
        .put("name", name.trim())
        .put("username", cleanUsername ?: JSONObject.NULL)
        .put("description", description.trim())
        .put("avatar_url", cleanAvatarUrl ?: JSONObject.NULL)
        .put("visibility", resolvedVisibility)
        .put("is_private", resolvedIsPrivate)
}

data class ChannelCreateDto(
    val ownerId: String,
    val name: String,
    val username: String?,
    val description: String,
    val avatarUrl: String? = null,
    val visibility: String = "public",
) {
    fun toJson(): JSONObject = CreateChannelRequest(
        ownerId = ownerId,
        name = name,
        username = username,
        description = description,
        avatarUrl = avatarUrl,
        visibility = visibility,
        isPrivate = visibility.equals("private", ignoreCase = true),
    ).toJson()
}

data class MigrationRequestDto(
    val fileName: String,
    val fileType: MigrationFileType,
    val content: String,
    val sizeBytes: Long,
    val dryRun: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("file_name", fileName)
        .put("file_type", fileType.name.lowercase())
        .put("size_bytes", sizeBytes)
        .put("dry_run", dryRun)
        .put("content", content)
}

fun List<Profile>.sortedForDiscover(): List<Profile> =
    AuthProfileRepository.sortDiscoverProfiles(this)
