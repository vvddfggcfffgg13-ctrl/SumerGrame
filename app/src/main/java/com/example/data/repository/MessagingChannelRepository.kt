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

    suspend fun fetchConversations(): AppResult<List<Conversation>> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val enc = SupabaseConfig.encodeQuery(me)
        val query = "or=(user1_id.eq.$enc,user2_id.eq.$enc,participant_one.eq.$enc,participant_two.eq.$enc)&select=*&order=updated_at.desc"
        val res = when (val filtered = http.restGetArray("conversations", query)) {
            is AppResult.Success -> filtered
            is AppResult.Error -> http.restGetArray("conversations", "select=*&order=updated_at.desc&limit=40")
        }
        return when (res) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val peerIds = mutableSetOf<String>()
                val raw = mutableListOf<Conversation>()
                for (i in 0 until res.data.length()) {
                    val obj = res.data.getJSONObject(i)
                    val u1 = obj.optAnyString("user1_id", "participant_one", "sender_id", "created_by")
                    val u2 = obj.optAnyString("user2_id", "participant_two", "receiver_id", "peer_id")
                    if (u1.isNotBlank() && u2.isNotBlank() && u1 != me && u2 != me) continue
                    val isU1 = u1 == me
                    val peerId = if (isU1) u2 else u1
                    if (peerId.isNotBlank()) peerIds.add(peerId)
                    raw.add(
                        Conversation(
                            id = obj.optAnyString("id"),
                            peerId = peerId,
                            lastMessage = obj.optAnyString("last_message", "last_message_text"),
                            lastMessageAt = obj.optAnyString("last_message_at", "updated_at", "created_at"),
                            unreadCount = obj.optAnyInt("unread_count"),
                            isPinned = if (isU1) obj.optAnyBool("pinned_by_u1") else obj.optAnyBool("pinned_by_u2"),
                            isArchived = if (isU1) obj.optAnyBool("archived_by_u1") else obj.optAnyBool("archived_by_u2"),
                            isMuted = if (isU1) obj.optAnyBool("muted_by_u1") else obj.optAnyBool("muted_by_u2"),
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

        val body = JSONObject()
            .put("user1_id", me)
            .put("user2_id", peerId)
        return when (val res = http.restPost("conversations", body)) {
            is AppResult.Error -> {
                if (res.code == 409) {
                    val retry = (fetchConversations() as? AppResult.Success)?.data
                        ?.firstOrNull { it.peerId == peerId }
                    if (retry != null) AppResult.Success(retry) else res
                } else res
            }
            is AppResult.Success -> {
                val id = if (res.data.length() > 0) res.data.getJSONObject(0).optAnyString("id") else UUID.randomUUID().toString()
                val peer = (profiles.getProfile(peerId) as? AppResult.Success)?.data
                AppResult.Success(Conversation(id = id, peerId = peerId, peer = peer))
            }
        }
    }

    suspend fun updateConversationFlag(conversationId: String, flagPrefix: String, value: Boolean): AppResult<Unit> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val convRes = http.restGetArray("conversations", "id=eq.${SupabaseConfig.encodeQuery(conversationId)}&select=user1_id,user2_id")
        if (convRes !is AppResult.Success || convRes.data.length() == 0) {
            return AppResult.Error("Conversation not found.")
        }
        val u1 = convRes.data.getJSONObject(0).optAnyString("user1_id")
        val col = if (u1 == me) "${flagPrefix}_by_u1" else "${flagPrefix}_by_u2"
        return when (val r = http.restPatch("conversations", "id=eq.${SupabaseConfig.encodeQuery(conversationId)}", JSONObject().put(col, value))) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun deleteConversation(conversationId: String): AppResult<Unit> =
        http.restDelete("conversations", "id=eq.${SupabaseConfig.encodeQuery(conversationId)}")

    private suspend fun touchConversationLastMessage(conversationId: String, preview: String) {
        val patch = JSONObject()
            .put("last_message", preview.take(120))
            .put("updated_at", isoNow())
        http.restPatch("conversations", "id=eq.${SupabaseConfig.encodeQuery(conversationId)}", patch)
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
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun fetchCallLogs(): AppResult<List<CallLogEntry>> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val enc = SupabaseConfig.encodeQuery(me)
        val q = "or=(caller_id.eq.$enc,callee_id.eq.$enc)&select=*&order=started_at.desc&limit=40"
        return when (val res = http.restGetArray("call_logs", q)) {
            is AppResult.Error -> res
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
            val safe = searchQuery.trim().replace(",", "")
            "name=ilike.${SupabaseConfig.encodeQuery("*$safe*")}&select=*&limit=50"
        }
        return when (val res = http.restGetArray("channels", query)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val me = profiles.currentUserId
                val membershipMap = if (!me.isNullOrBlank()) fetchMyChannelRoles(me) else emptyMap()
                val list = mutableListOf<Channel>()
                for (i in 0 until res.data.length()) {
                    val obj = res.data.getJSONObject(i)
                    val id = obj.optAnyString("id")
                    val role = membershipMap[id]
                    val isPrivate = obj.optAnyBool("is_private", "private")
                    val ownerId = obj.optAnyString("owner_id", "created_by")
                    if (isPrivate && role == null && ownerId != me) continue
                    list.add(
                        Channel(
                            id = id,
                            name = obj.optAnyString("name", "title").ifBlank { "Channel" },
                            description = obj.optAnyString("description", "bio"),
                            avatarUrl = obj.optNullableString("avatar_url", "image_url"),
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

    suspend fun createChannel(name: String, description: String, isPrivate: Boolean): AppResult<Channel> {
        val me = profiles.currentUserId ?: return AppResult.Error("Please sign in first.", 401)
        val body = JSONObject()
            .put("name", name.trim())
            .put("description", description.trim())
            .put("is_private", isPrivate)
            .put("owner_id", me)
        return when (val res = http.restPost("channels", body)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val obj = if (res.data.length() > 0) res.data.getJSONObject(0) else JSONObject()
                val channelId = obj.optAnyString("id")
                if (channelId.isNotBlank()) {
                    val memberRes = http.restPost(
                        "channel_members",
                        JSONObject().put("channel_id", channelId).put("user_id", me).put("role", "owner"),
                    )
                    if (memberRes is AppResult.Error && memberRes.code != 409) {
                        return memberRes
                    }
                }
                AppResult.Success(
                    Channel(
                        id = channelId,
                        name = name.trim(),
                        description = description.trim(),
                        isPrivate = isPrivate,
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
        val q = "user_id=eq.${SupabaseConfig.encodeQuery(me)}&select=*&order=created_at.desc&limit=60"
        return when (val res = http.restGetArray("notifications", q)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val actorIds = mutableSetOf<String>()
                val list = mutableListOf<AppNotification>()
                for (i in 0 until res.data.length()) {
                    val obj = res.data.getJSONObject(i)
                    val actorId = obj.optNullableString("actor_id", "sender_id")
                    if (!actorId.isNullOrBlank()) actorIds.add(actorId)
                    list.add(
                        AppNotification(
                            id = obj.optAnyString("id"),
                            kind = parseNotificationKind(obj.optAnyString("type", "kind")),
                            title = obj.optAnyString("title").ifBlank { "SumerGram" },
                            body = obj.optAnyString("body", "message", "content"),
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
        http.restPatch("notifications", "user_id=eq.${SupabaseConfig.encodeQuery(me)}", JSONObject().put("is_read", true))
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
