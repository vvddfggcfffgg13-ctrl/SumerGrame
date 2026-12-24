package com.example.domain

sealed class AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>()
    data class Error(val message: String, val code: Int? = null) : AppResult<Nothing>()
}

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSec: Long,
    val userId: String,
    val email: String,
)

data class Profile(
    val id: String,
    val username: String,
    val displayName: String,
    val bio: String = "",
    val avatarUrl: String? = null,
    val coverUrl: String? = null,
    val isOnline: Boolean = false,
    val isPrivate: Boolean = false,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val postsCount: Int = 0,
    val isFollowing: Boolean = false,
    val isBlocked: Boolean = false,
)

enum class MediaType { TEXT, IMAGE, VIDEO, AUDIO, DOCUMENT }

data class Post(
    val id: String,
    val authorId: String,
    val author: Profile? = null,
    val content: String = "",
    val mediaUrl: String? = null,
    val mediaType: MediaType = MediaType.TEXT,
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val isLiked: Boolean = false,
    val isSaved: Boolean = false,
    val createdAt: String = "",
)

data class Comment(
    val id: String,
    val postId: String,
    val authorId: String,
    val author: Profile? = null,
    val content: String,
    val createdAt: String = "",
)

data class Story(
    val id: String,
    val authorId: String,
    val author: Profile? = null,
    val mediaUrl: String,
    val mediaType: MediaType = MediaType.IMAGE,
    val caption: String = "",
    val createdAt: String = "",
    val expiresAt: String = "",
    val viewsCount: Int = 0,
    val isViewed: Boolean = false,
)

data class Conversation(
    val id: String,
    val peerId: String,
    val peer: Profile? = null,
    val lastMessage: String = "",
    val lastMessageAt: String = "",
    val unreadCount: Int = 0,
)

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val content: String = "",
    val mediaUrl: String? = null,
    val mediaType: MediaType = MediaType.TEXT,
    val replyToId: String? = null,
    val isEdited: Boolean = false,
    val isDeleted: Boolean = false,
    val isRead: Boolean = false,
    val durationSec: Int = 0,
    val createdAt: String = "",
)

enum class ChannelRole { OWNER, ADMIN, MODERATOR, MEMBER }

data class Channel(
    val id: String,
    val name: String,
    val description: String = "",
    val avatarUrl: String? = null,
    val isPrivate: Boolean = false,
    val ownerId: String = "",
    val membersCount: Int = 0,
    val myRole: ChannelRole? = null,
    val isMember: Boolean = false,
    val lastMessage: String = "",
    val createdAt: String = "",
)

data class ChannelMember(
    val channelId: String,
    val userId: String,
    val profile: Profile? = null,
    val role: ChannelRole = ChannelRole.MEMBER,
)

data class ChannelMessage(
    val id: String,
    val channelId: String,
    val senderId: String,
    val sender: Profile? = null,
    val content: String = "",
    val mediaUrl: String? = null,
    val mediaType: MediaType = MediaType.TEXT,
    val isPinned: Boolean = false,
    val createdAt: String = "",
)

enum class NotificationKind { LIKE, COMMENT, FOLLOW, MESSAGE, CHANNEL, CALL }

data class AppNotification(
    val id: String,
    val kind: NotificationKind,
    val title: String,
    val body: String,
    val actorId: String? = null,
    val actor: Profile? = null,
    val referenceId: String? = null,
    val isRead: Boolean = false,
    val createdAt: String = "",
)

enum class CallPhase {
    IDLE, OUTGOING_RINGING, INCOMING_RINGING, CONNECTING, CONNECTED, RECONNECTING, ENDED, FAILED
}

data class VoiceCallSession(
    val callId: String = "",
    val roomName: String = "",
    val peerId: String = "",
    val peerName: String = "",
    val peerAvatarUrl: String? = null,
    val isIncoming: Boolean = false,
    val phase: CallPhase = CallPhase.IDLE,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val durationSeconds: Int = 0,
    val statusMessage: String? = null,
)

enum class DiagnosticStatus { PASS, WARN, FAIL }

data class DiagnosticItem(
    val category: String,
    val name: String,
    val status: DiagnosticStatus,
    val detail: String,
)
