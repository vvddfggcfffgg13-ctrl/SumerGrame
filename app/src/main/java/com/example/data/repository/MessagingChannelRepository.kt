package com.example.data.repository

import android.net.Uri
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseHttpClient
import com.example.data.remote.optAnyBool
import com.example.data.remote.optAnyInt
import com.example.data.remote.optAnyString
import com.example.data.remote.optNullableString
import com.example.data.remote.optStringList
import com.example.domain.AppNotification
import com.example.domain.AppResult
import com.example.domain.CallLogEntry
import com.example.domain.CallType
import com.example.domain.Channel
import com.example.domain.ChannelMember
import com.example.domain.ChannelMessage
import com.example.domain.ChannelRole
import com.example.domain.ChatMessage
import com.example.domain.Conversation
import com.example.domain.MediaType
import com.example.domain.NotificationKind
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class MessagingChannelRepository(
    private val http: SupabaseHttpClient,
    private val profiles: AuthProfileRepository,
) {
    // ── Direct Messaging ────────────────────────────────────────────────────────

    suspend fun fetchConversations(
        pinnedIds: Set<String> = emptySet(),
        archivedIds: Set<String> = emptySet(),
        mutedIds: Set<String> = emptySet(),
    ): AppResult<List<Conversation>> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val enc = SupabaseConfig.encodeQuery(me)
        val primaryQuery = "or=(user_a.eq.$enc,user_b.eq.$enc)&select=*&order=last_message_at.desc"
        val res = when (val primary = http.restGetArray("conversations", primaryQuery)) {
            is AppResult.Success -> primary
            is AppResult.Error -> {
                val updatedOrder = http.restGetArray(
                    "conversations",
                    "or=(user_a.eq.$enc,user_b.eq.$enc)&select=*&order=updated_at.desc",
                )
                if (updatedOrder is AppResult.Success) updatedOrder
                else http.restGetArray("conversations", "select=*&order=created_at.desc&limit=40")
            }
        }
        return when (res) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val peerIds = mutableSetOf<String>()
                val raw = mutableListOf<Conversation>()
                for (i in 0 until res.data.length()) {
                    val obj = res.data.getJSONObject(i)
                    val id = obj.optAnyString("id")
                    val uA = obj.optAnyString("user_a", "user1_id", "participant_one", "created_by")
                    val uB = obj.optAnyString("user_b", "user2_id", "participant_two", "peer_id")
                    if (uA.isNotBlank() && uB.isNotBlank() && uA != me && uB != me) continue
                    val peerId = if (uA == me) uB else uA
                    if (peerId.isNotBlank()) peerIds.add(peerId)
                    raw.add(
                        Conversation(
                            id = id,
                            peerId = peerId,
                            lastMessage = obj.optAnyString("last_message", "last_message_text"),
                            lastMessageAt = obj.optAnyString("last_message_at", "updated_at", "created_at"),
                            unreadCount = obj.optAnyInt("unread_count"),
                            isPinned = id in pinnedIds,
                            isArchived = id in archivedIds,
                            isMuted = id in mutedIds,
                        )
                    )
                }
                val profileMap = profiles.getProfilesByIds(peerIds)
                AppResult.Success(
                    raw.distinctBy { it.id }
                        .map { it.copy(peer = profileMap[it.peerId]) }
                        .sortedWith(compareByDescending<Conversation> { it.isPinned }.thenByDescending { it.lastMessageAt })
                )
            }
        }
    }

    suspend fun getOrCreateConversation(peerId: String): AppResult<Conversation> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val existing = (fetchConversations() as? AppResult.Success)?.data
            ?.firstOrNull { it.peerId == peerId }
        if (existing != null) return AppResult.Success(existing)

        val now = isoNow()
        val body = JSONObject()
            .put("user_a", me)
            .put("user_b", peerId)
            .put("created_by", me)
            .put("last_message_at", now)
        val res = http.restPost("conversations", body)
        val finalRes = if (res is AppResult.Error && (res.code == 400 || res.message.contains("column", ignoreCase = true))) {
            val minimal = JSONObject()
                .put("user_a", me)
                .put("user_b", peerId)
                .put("created_by", me)
            http.restPost("conversations", minimal)
        } else res
        return when (finalRes) {
            is AppResult.Error -> {
                if (finalRes.code == 409) {
                    val retry = (fetchConversations() as? AppResult.Success)?.data
                        ?.firstOrNull { it.peerId == peerId }
                    if (retry != null) AppResult.Success(retry) else finalRes
                } else finalRes
            }
            is AppResult.Success -> {
                val id = if (finalRes.data.length() > 0) finalRes.data.getJSONObject(0).optAnyString("id") else UUID.randomUUID().toString()
                val peer = (profiles.getProfile(peerId) as? AppResult.Success)?.data
                AppResult.Success(Conversation(id = id, peerId = peerId, peer = peer, lastMessageAt = now))
            }
        }
    }

    /**
     * Conversation pin/archive/mute flags are persisted locally via AppPreferences
     * because the live `conversations` table only stores user_a/user_b/created_by/timestamps.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun updateConversationFlag(conversationId: String, flagPrefix: String, value: Boolean): AppResult<Unit> =
        AppResult.Success(Unit)

    suspend fun deleteConversation(conversationId: String): AppResult<Unit> =
        http.restDelete("conversations", "id=eq.${SupabaseConfig.encodeQuery(conversationId)}")

    private suspend fun touchConversationLastMessage(conversationId: String, preview: String) {
        val now = isoNow()
        val patch = JSONObject()
            .put("last_message_at", now)
            .put("updated_at", now)
        val res = http.restPatch("conversations", "id=eq.${SupabaseConfig.encodeQuery(conversationId)}", patch)
        if (res is AppResult.Error) {
            http.restPatch(
                "conversations",
                "id=eq.${SupabaseConfig.encodeQuery(conversationId)}",
                JSONObject().put("updated_at", now),
            )
        }
    }

    private fun isoNow(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    suspend fun fetchMessages(conversationId: String): AppResult<List<ChatMessage>> {
        val me = profiles.currentUserId
        val q = "conversation_id=eq.${SupabaseConfig.encodeQuery(conversationId)}&select=*&order=created_at.asc&limit=180"
        return when (val res = http.restGetArray("chat_messages", q)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val list = mutableListOf<ChatMessage>()
                for (i in 0 until res.data.length()) {
                    val obj = res.data.getJSONObject(i)
                    val deletedFor = obj.optStringList("deleted_for")
                    if (!me.isNullOrBlank() && me in deletedFor) continue
                    list.add(parseChatMessage(obj))
                }
                val enriched = attachMessageReactions(list, me)
                AppResult.Success(enriched)
            }
        }
    }

    private suspend fun attachMessageReactions(messages: List<ChatMessage>, me: String?): List<ChatMessage> {
        if (messages.isEmpty()) return messages
        val ids = messages.map { it.id }.filter { it.isNotBlank() }.distinct()
        if (ids.isEmpty()) return messages
        val countsByMsg = mutableMapOf<String, MutableMap<String, Int>>()
        val mineByMsg = mutableMapOf<String, MutableSet<String>>()
        ids.chunked(60).forEach { chunk ->
            val joined = chunk.joinToString(",")
            val res = http.restGetArray("message_reactions", "message_id=in.(${SupabaseConfig.encodeQuery(joined)})&select=message_id,user_id,emoji")
            if (res is AppResult.Success) {
                for (i in 0 until res.data.length()) {
                    val o = res.data.getJSONObject(i)
                    val mid = o.optAnyString("message_id")
                    val uid = o.optAnyString("user_id")
                    val emoji = o.optAnyString("emoji")
                    if (mid.isNotBlank() && emoji.isNotBlank()) {
                        val map = countsByMsg.getOrPut(mid) { mutableMapOf() }
                        map[emoji] = (map[emoji] ?: 0) + 1
                        if (!me.isNullOrBlank() && uid == me) {
                            mineByMsg.getOrPut(mid) { mutableSetOf() }.add(emoji)
                        }
                    }
                }
            }
        }
        return messages.map { m ->
            m.copy(
                reactions = countsByMsg[m.id].orEmpty(),
                myReactions = mineByMsg[m.id].orEmpty(),
            )
        }
    }

    suspend fun toggleMessageReaction(messageId: String, emoji: String, alreadyReacted: Boolean): AppResult<Unit> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        return if (alreadyReacted) {
            val q = "message_id=eq.${SupabaseConfig.encodeQuery(messageId)}&user_id=eq.${SupabaseConfig.encodeQuery(me)}&emoji=eq.${SupabaseConfig.encodeQuery(emoji)}"
            http.restDelete("message_reactions", q)
        } else {
            val body = JSONObject().put("message_id", messageId).put("user_id", me).put("emoji", emoji)
            when (val r = http.restPost("message_reactions", body, prefer = "resolution=ignore-duplicates,return=minimal")) {
                is AppResult.Error -> r
                is AppResult.Success -> AppResult.Success(Unit)
            }
        }
    }

    suspend fun sendTextMessage(
        conversationId: String,
        text: String,
        replyToId: String? = null,
        forwardedFromId: String? = null,
    ): AppResult<ChatMessage> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val body = JSONObject()
            .put("conversation_id", conversationId)
            .put("sender_id", me)
            .put("content", text.trim())
            .put("media_type", "text")
        replyToId?.let { body.put("reply_to_id", it) }
        forwardedFromId?.let { body.put("forwarded_from_id", it) }
        return when (val res = http.restPost("chat_messages", body)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val msg = if (res.data.length() > 0) parseChatMessage(res.data.getJSONObject(0))
                else ChatMessage(id = UUID.randomUUID().toString(), conversationId = conversationId, senderId = me, content = text.trim(), createdAt = isoNow())
                touchConversationLastMessage(conversationId, text.trim())
                AppResult.Success(msg)
            }
        }
    }

    suspend fun sendMediaMessage(
        conversationId: String,
        uri: Uri,
        mimeType: String,
        mediaKind: MediaType,
        caption: String = "",
    ): AppResult<ChatMessage> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val ext = when (mediaKind) {
            MediaType.VIDEO -> "mp4"
            MediaType.AUDIO -> "m4a"
            MediaType.DOCUMENT -> "pdf"
            else -> "jpg"
        }
        val path = "$conversationId/${UUID.randomUUID()}.$ext"
        val url = when (val upload = http.uploadUri("chat-media", path, uri, mimeType)) {
            is AppResult.Error -> return upload
            is AppResult.Success -> upload.data
        }
        val body = JSONObject()
            .put("conversation_id", conversationId)
            .put("sender_id", me)
            .put("content", caption.trim())
            .put("media_url", url)
            .put("media_type", mediaKind.name.lowercase())
        return when (val res = http.restPost("chat_messages", body)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val msg = if (res.data.length() > 0) parseChatMessage(res.data.getJSONObject(0))
                else ChatMessage(id = UUID.randomUUID().toString(), conversationId = conversationId, senderId = me, mediaUrl = url, mediaType = mediaKind, createdAt = isoNow())
                touchConversationLastMessage(conversationId, caption.trim().ifBlank { mediaKind.name.lowercase().replaceFirstChar { it.uppercase() } })
                AppResult.Success(msg)
            }
        }
    }

    suspend fun sendVoiceFile(
        conversationId: String,
        audioFile: File,
        durationSec: Int,
    ): AppResult<ChatMessage> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val bytes = runCatching { audioFile.readBytes() }.getOrElse {
            return AppResult.Error("Failed to read recorded voice message.")
        }
        val path = "$conversationId/voice_${UUID.randomUUID()}.m4a"
        val url = when (val upload = http.uploadBytes("chat-media", path, bytes, "audio/mp4")) {
            is AppResult.Error -> return upload
            is AppResult.Success -> upload.data
        }
        val body = JSONObject()
            .put("conversation_id", conversationId)
            .put("sender_id", me)
            .put("content", "Voice message (${durationSec}s)")
            .put("media_url", url)
            .put("media_type", "audio")
            .put("duration_sec", durationSec)
        return when (val res = http.restPost("chat_messages", body)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val msg = if (res.data.length() > 0) parseChatMessage(res.data.getJSONObject(0))
                else ChatMessage(id = UUID.randomUUID().toString(), conversationId = conversationId, senderId = me, mediaUrl = url, mediaType = MediaType.AUDIO, durationSec = durationSec, createdAt = isoNow())
                touchConversationLastMessage(conversationId, "Voice message (${durationSec}s)")
                AppResult.Success(msg)
            }
        }
    }

    suspend fun editMessage(messageId: String, newContent: String): AppResult<Unit> {
        val body = JSONObject().put("content", newContent.trim()).put("is_edited", true)
        return when (val r = http.restPatch("chat_messages", "id=eq.${SupabaseConfig.encodeQuery(messageId)}", body)) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun togglePinMessage(messageId: String, pinned: Boolean): AppResult<Unit> {
        return when (val r = http.restPatch("chat_messages", "id=eq.${SupabaseConfig.encodeQuery(messageId)}", JSONObject().put("is_pinned", pinned))) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun deleteMessageForEveryone(messageId: String): AppResult<Unit> {
        val body = JSONObject().put("is_deleted", true).put("content", "")
        val patch = http.restPatch("chat_messages", "id=eq.${SupabaseConfig.encodeQuery(messageId)}", body)
        return if (patch is AppResult.Success) AppResult.Success(Unit)
        else http.restDelete("chat_messages", "id=eq.${SupabaseConfig.encodeQuery(messageId)}")
    }

    suspend fun deleteMessageForMe(messageId: String): AppResult<Unit> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val existingRes = http.restGetArray("chat_messages", "id=eq.${SupabaseConfig.encodeQuery(messageId)}&select=deleted_for")
        val existing = if (existingRes is AppResult.Success && existingRes.data.length() > 0) {
            existingRes.data.getJSONObject(0).optStringList("deleted_for")
        } else emptyList()
        val updated = (existing + me).distinct()
        val arr = JSONArray().apply { updated.forEach { put(it) } }
        return when (val r = http.restPatch("chat_messages", "id=eq.${SupabaseConfig.encodeQuery(messageId)}", JSONObject().put("deleted_for", arr))) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun deleteMessage(messageId: String): AppResult<Unit> =
        http.restDelete("chat_messages", "id=eq.${SupabaseConfig.encodeQuery(messageId)}")

    suspend fun markConversationRead(conversationId: String) {
        val me = profiles.currentUserId ?: return
        val q = "conversation_id=eq.${SupabaseConfig.encodeQuery(conversationId)}&sender_id=neq.${SupabaseConfig.encodeQuery(me)}"
        http.restPatch("chat_messages", q, JSONObject().put("is_read", true))
    }

    // ── Call Logs ───────────────────────────────────────────────────────────────

    suspend fun recordCallLog(
        peerId: String,
        callType: CallType,
        status: String,
        durationSec: Int,
        isOutgoing: Boolean,
    ): AppResult<Unit> {
        val me = profiles.currentUserId ?: return AppResult.Error("Not signed in", 401)
        val callerId = if (isOutgoing) me else peerId
        val calleeId = if (isOutgoing) peerId else me
        val body = JSONObject()
            .put("caller_id", callerId)
            .put("callee_id", calleeId)
            .put("call_type", callType.wireValue)
            .put("status", status)
            .put("duration_sec", durationSec.coerceAtLeast(0))
        return when (val r = http.restPost("call_logs", body)) {
            is AppResult.Error -> if (SupabaseConfig.isExpectedRlsOrMissing(r.code, r.message)) AppResult.Success(Unit) else r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun fetchCallLogs(): AppResult<List<CallLogEntry>> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val enc = SupabaseConfig.encodeQuery(me)
        val q = "or=(caller_id.eq.$enc,callee_id.eq.$enc)&select=*&order=started_at.desc&limit=40"
        return when (val res = http.restGetArray("call_logs", q)) {
            is AppResult.Error -> {
                if (SupabaseConfig.isExpectedRlsOrMissing(res.code, res.message)) AppResult.Success(emptyList())
                else res
            }
            is AppResult.Success -> {
                val peerIds = mutableSetOf<String>()
                val raw = mutableListOf<CallLogEntry>()
                for (i in 0 until res.data.length()) {
                    val o = res.data.getJSONObject(i)
                    val callerId = o.optAnyString("caller_id")
                    val calleeId = o.optAnyString("callee_id")
                    val peerId = if (callerId == me) calleeId else callerId
                    if (peerId.isNotBlank()) peerIds.add(peerId)
                    raw.add(
                        CallLogEntry(
                            id = o.optAnyString("id"),
                            callerId = callerId,
                            calleeId = calleeId,
                            callType = CallType.fromWire(o.optNullableString("call_type")),
                            status = o.optAnyString("status").ifBlank { "ended" },
                            durationSec = o.optAnyInt("duration_sec"),
                            startedAt = o.optAnyString("started_at", "created_at"),
                        )
                    )
                }
                val profMap = profiles.getProfilesByIds(peerIds)
                AppResult.Success(raw.map { entry ->
                    val pid = if (entry.callerId == me) entry.calleeId else entry.callerId
                    entry.copy(peer = profMap[pid])
                })
            }
        }
    }

    // ── Channels & Roles ────────────────────────────────────────────────────────

    suspend fun fetchChannels(searchQuery: String? = null): AppResult<List<Channel>> {
        val query = if (searchQuery.isNullOrBlank()) {
            "select=*&order=created_at.desc&limit=50"
        } else {
            val safe = searchQuery.trim().removePrefix("@").replace(",", "")
            val enc = SupabaseConfig.encodeQuery("*$safe*")
            "or=(name.ilike.$enc,username.ilike.$enc)&select=*&limit=50"
        }
        val res = when (val primary = http.restGetArray("channels", query)) {
            is AppResult.Success -> primary
            is AppResult.Error -> {
                if (!searchQuery.isNullOrBlank()) {
                    val safe = searchQuery.trim().replace(",", "")
                    http.restGetArray("channels", "name=ilike.${SupabaseConfig.encodeQuery("*$safe*")}&select=*&limit=50")
                } else primary
            }
        }
        return when (res) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val me = profiles.currentUserId
                val membershipMap = if (!me.isNullOrBlank()) fetchMyChannelRoles(me) else emptyMap()
                val list = mutableListOf<Channel>()
                for (i in 0 until res.data.length()) {
                    val obj = res.data.getJSONObject(i)
                    val id = obj.optAnyString("id")
                    val role = membershipMap[id]
                    val visibility = obj.optAnyString("visibility").ifBlank {
                        if (obj.optAnyBool("is_private", "private")) "private" else "public"
                    }
                    val isPrivate = obj.optAnyBool("is_private", "private") || visibility.equals("private", ignoreCase = true)
                    val ownerId = obj.optAnyString("owner_id", "created_by")
                    if (isPrivate && role == null && ownerId != me) continue
                    list.add(
                        Channel(
                            id = id,
                            name = obj.optAnyString("name", "title").ifBlank { "Channel" },
                            username = obj.optAnyString("username"),
                            description = obj.optAnyString("description", "bio"),
                            avatarUrl = obj.optNullableString("avatar_url", "image_url"),
                            visibility = visibility,
                            isPrivate = isPrivate,
                            ownerId = ownerId,
                            membersCount = obj.optAnyInt("members_count"),
                            myRole = role,
                            isMember = role != null,
                            createdAt = obj.optAnyString("created_at"),
                        )
                    )
                }
                AppResult.Success(list.distinctBy { it.id })
            }
        }
    }

    private suspend fun fetchMyChannelRoles(userId: String): Map<String, ChannelRole> {
        val res = http.restGetArray("channel_members", "user_id=eq.${SupabaseConfig.encodeQuery(userId)}&select=channel_id,role")
        if (res !is AppResult.Success) return emptyMap()
        val map = mutableMapOf<String, ChannelRole>()
        for (i in 0 until res.data.length()) {
            val obj = res.data.getJSONObject(i)
            val cid = obj.optAnyString("channel_id")
            if (cid.isNotBlank()) map[cid] = parseRole(obj.optAnyString("role"))
        }
        return map
    }

    suspend fun createChannel(
        name: String,
        description: String,
        isPrivate: Boolean,
        username: String = "",
        visibility: String = if (isPrivate) "private" else "public",
        avatarUrl: String? = null,
    ): AppResult<Channel> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val request = CreateChannelRequest(
            ownerId = me,
            name = name,
            username = username.ifBlank { null },
            description = description,
            avatarUrl = avatarUrl,
            visibility = visibility,
            isPrivate = isPrivate,
        )
        val body = request.toJson()
        runCatching { android.util.Log.d("SumerGramChannel", "POST channels payload=$body") }
        return when (val res = http.restPost("channels", body)) {
            is AppResult.Error -> {
                runCatching { android.util.Log.e("SumerGramChannel", "POST channels failed HTTP=${res.code} error=${res.message}") }
                res
            }
            is AppResult.Success -> {
                val obj = if (res.data.length() > 0) res.data.getJSONObject(0) else JSONObject()
                val channelId = obj.optAnyString("id")
                if (channelId.isNotBlank()) {
                    val memberBody = JSONObject()
                        .put("channel_id", channelId)
                        .put("user_id", me)
                        .put("role", "owner")
                    val memberRes = http.restPost("channel_members", memberBody)
                    if (memberRes is AppResult.Error) {
                        val isDuplicate = memberRes.code == 409 ||
                            memberRes.message.contains("23505") ||
                            memberRes.message.contains("duplicate", ignoreCase = true)
                        if (!isDuplicate) {
                            runCatching { android.util.Log.e("SumerGramChannel", "POST channel_members failed HTTP=${memberRes.code} error=${memberRes.message}") }
                            return memberRes
                        }
                    }
                }
                AppResult.Success(
                    Channel(
                        id = channelId,
                        name = request.name.trim(),
                        username = request.cleanUsername.orEmpty(),
                        description = request.description.trim(),
                        avatarUrl = request.cleanAvatarUrl,
                        visibility = request.resolvedVisibility,
                        isPrivate = request.resolvedIsPrivate,
                        ownerId = me,
                        membersCount = 1,
                        myRole = ChannelRole.OWNER,
                        isMember = true,
                    )
                )
            }
        }
    }

    suspend fun joinChannel(channelId: String): AppResult<Unit> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val body = JSONObject().put("channel_id", channelId).put("user_id", me).put("role", "member")
        return when (val r = http.restPost("channel_members", body)) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun leaveChannel(channelId: String): AppResult<Unit> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val q = "channel_id=eq.${SupabaseConfig.encodeQuery(channelId)}&user_id=eq.${SupabaseConfig.encodeQuery(me)}"
        return http.restDelete("channel_members", q)
    }

    suspend fun inviteMemberByUsername(channelId: String, username: String): AppResult<Unit> {
        val clean = username.trim().removePrefix("@")
        if (clean.isBlank()) return AppResult.Error("Enter a valid username.")
        val found = (profiles.searchProfiles(clean, limit = 15) as? AppResult.Success)?.data
            ?.firstOrNull { it.username.equals(clean, ignoreCase = true) }
            ?: return AppResult.Error("User '@$clean' not found.")
        val body = JSONObject().put("channel_id", channelId).put("user_id", found.id).put("role", "member")
        return when (val r = http.restPost("channel_members", body)) {
            is AppResult.Error -> if (r.code == 409) AppResult.Success(Unit) else r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun fetchChannelMembers(channelId: String): AppResult<List<ChannelMember>> {
        val q = "channel_id=eq.${SupabaseConfig.encodeQuery(channelId)}&select=*"
        return when (val res = http.restGetArray("channel_members", q)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val ids = mutableSetOf<String>()
                val raw = mutableListOf<ChannelMember>()
                for (i in 0 until res.data.length()) {
                    val obj = res.data.getJSONObject(i)
                    val uid = obj.optAnyString("user_id")
                    if (uid.isNotBlank()) ids.add(uid)
                    raw.add(
                        ChannelMember(
                            channelId = channelId,
                            userId = uid,
                            role = parseRole(obj.optAnyString("role")),
                        )
                    )
                }
                val profileMap = profiles.getProfilesByIds(ids)
                AppResult.Success(raw.map { it.copy(profile = profileMap[it.userId]) })
            }
        }
    }

    suspend fun updateMemberRole(channelId: String, userId: String, role: ChannelRole): AppResult<Unit> {
        val q = "channel_id=eq.${SupabaseConfig.encodeQuery(channelId)}&user_id=eq.${SupabaseConfig.encodeQuery(userId)}"
        return when (val r = http.restPatch("channel_members", q, JSONObject().put("role", role.name.lowercase()))) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun fetchChannelMessages(channelId: String): AppResult<List<ChannelMessage>> {
        val q = "channel_id=eq.${SupabaseConfig.encodeQuery(channelId)}&select=*&order=created_at.asc&limit=150"
        return when (val res = http.restGetArray("channel_messages", q)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val senderIds = mutableSetOf<String>()
                val raw = mutableListOf<ChannelMessage>()
                for (i in 0 until res.data.length()) {
                    val obj = res.data.getJSONObject(i)
                    val senderId = obj.optAnyString("sender_id", "user_id")
                    if (senderId.isNotBlank()) senderIds.add(senderId)
                    val url = obj.optNullableString("media_url")
                    raw.add(
                        ChannelMessage(
                            id = obj.optAnyString("id"),
                            channelId = channelId,
                            senderId = senderId,
                            content = obj.optAnyString("content", "body"),
                            mediaUrl = url,
                            mediaType = SocialRepository.parseMediaType(obj.optAnyString("media_type"), url),
                            isPinned = obj.optAnyBool("is_pinned", "pinned"),
                            createdAt = obj.optAnyString("created_at"),
                        )
                    )
                }
                val profileMap = profiles.getProfilesByIds(senderIds)
                AppResult.Success(raw.map { it.copy(sender = profileMap[it.senderId]) })
            }
        }
    }

    suspend fun sendChannelMessage(channelId: String, text: String, mediaUri: Uri? = null, isVideo: Boolean = false): AppResult<ChannelMessage> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        var mediaUrl: String? = null
        if (mediaUri != null) {
            val ext = if (isVideo) "mp4" else "jpg"
            val mime = if (isVideo) "video/mp4" else "image/jpeg"
            when (val u = http.uploadUri("chat-media", "channels/$channelId/${UUID.randomUUID()}.$ext", mediaUri, mime)) {
                is AppResult.Error -> return u
                is AppResult.Success -> mediaUrl = u.data
            }
        }
        val body = JSONObject()
            .put("channel_id", channelId)
            .put("sender_id", me)
            .put("content", text.trim())
            .put("media_type", if (mediaUrl == null) "text" else if (isVideo) "video" else "image")
        mediaUrl?.let { body.put("media_url", it) }
        return when (val res = http.restPost("channel_messages", body)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val id = if (res.data.length() > 0) res.data.getJSONObject(0).optAnyString("id") else UUID.randomUUID().toString()
                AppResult.Success(
                    ChannelMessage(
                        id = id,
                        channelId = channelId,
                        senderId = me,
                        content = text.trim(),
                        mediaUrl = mediaUrl,
                        mediaType = if (mediaUrl == null) MediaType.TEXT else if (isVideo) MediaType.VIDEO else MediaType.IMAGE,
                        createdAt = isoNow(),
                    )
                )
            }
        }
    }

    suspend fun togglePinChannelMessage(messageId: String, pinned: Boolean): AppResult<Unit> {
        val q = "id=eq.${SupabaseConfig.encodeQuery(messageId)}"
        return when (val r = http.restPatch("channel_messages", q, JSONObject().put("is_pinned", pinned))) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    // ── Notifications ───────────────────────────────────────────────────────────

    suspend fun fetchNotifications(): AppResult<List<AppNotification>> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val q = "recipient_id=eq.${SupabaseConfig.encodeQuery(me)}&select=*&order=created_at.desc&limit=60"
        return when (val res = http.restGetArray("notifications", q)) {
            is AppResult.Error -> {
                if (SupabaseConfig.isExpectedRlsOrMissing(res.code, res.message)) AppResult.Success(emptyList())
                else res
            }
            is AppResult.Success -> {
                val actorIds = mutableSetOf<String>()
                val list = mutableListOf<AppNotification>()
                for (i in 0 until res.data.length()) {
                    val obj = res.data.getJSONObject(i)
                    val actorId = obj.optNullableString("actor_id", "sender_id")
                    if (!actorId.isNullOrBlank()) actorIds.add(actorId)
                    val kind = parseNotificationKind(obj.optAnyString("type", "kind"))
                    val fallbackTitle = when (kind) {
                        NotificationKind.LIKE -> "Like"
                        NotificationKind.COMMENT -> "Comment"
                        NotificationKind.FOLLOW -> "Follower"
                        NotificationKind.CALL -> "Call"
                        NotificationKind.VERIFICATION -> "Verification"
                        NotificationKind.CHANNEL -> "Channel"
                        NotificationKind.SYSTEM -> "SumerGram"
                        NotificationKind.MESSAGE -> "Message"
                    }
                    list.add(
                        AppNotification(
                            id = obj.optAnyString("id"),
                            kind = kind,
                            title = obj.optAnyString("title").ifBlank { fallbackTitle },
                            body = obj.optAnyString("content", "body", "message"),
                            actorId = actorId,
                            referenceId = obj.optNullableString("reference_id", "entity_id"),
                            isRead = obj.optAnyBool("is_read", "read"),
                            createdAt = obj.optAnyString("created_at"),
                        )
                    )
                }
                val profileMap = profiles.getProfilesByIds(actorIds)
                AppResult.Success(list.map { it.copy(actor = it.actorId?.let(profileMap::get)) })
            }
        }
    }

    suspend fun markAllNotificationsRead() {
        val me = profiles.currentUserId ?: return
        http.restPatch("notifications", "recipient_id=eq.${SupabaseConfig.encodeQuery(me)}", JSONObject().put("is_read", true))
    }

    private fun parseChatMessage(obj: JSONObject): ChatMessage {
        val url = obj.optNullableString("media_url", "attachment_url", "file_url")
        return ChatMessage(
            id = obj.optAnyString("id"),
            conversationId = obj.optAnyString("conversation_id"),
            senderId = obj.optAnyString("sender_id", "user_id"),
            content = obj.optAnyString("content", "body", "text"),
            mediaUrl = url,
            mediaType = SocialRepository.parseMediaType(obj.optAnyString("media_type"), url),
            replyToId = obj.optNullableString("reply_to_id"),
            forwardedFromId = obj.optNullableString("forwarded_from_id"),
            isEdited = obj.optAnyBool("is_edited"),
            isDeleted = obj.optAnyBool("is_deleted"),
            isPinned = obj.optAnyBool("is_pinned"),
            isRead = obj.optAnyBool("is_read", "read"),
            durationSec = obj.optAnyInt("duration_sec", "duration"),
            createdAt = obj.optAnyString("created_at"),
        )
    }

    private fun parseRole(raw: String): ChannelRole = when (raw.lowercase()) {
        "owner" -> ChannelRole.OWNER
        "admin", "administrator" -> ChannelRole.ADMIN
        "moderator", "mod" -> ChannelRole.MODERATOR
        else -> ChannelRole.MEMBER
    }

    private fun parseNotificationKind(raw: String): NotificationKind = when (raw.lowercase()) {
        "like" -> NotificationKind.LIKE
        "comment" -> NotificationKind.COMMENT
        "follow" -> NotificationKind.FOLLOW
        "channel" -> NotificationKind.CHANNEL
        "call", "voice_call", "video_call" -> NotificationKind.CALL
        "verification" -> NotificationKind.VERIFICATION
        "system", "announcement" -> NotificationKind.SYSTEM
        else -> NotificationKind.MESSAGE
    }
}
