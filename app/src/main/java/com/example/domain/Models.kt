package com.example.domain

sealed class AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>()
    data class Error(val message: String, val code: Int? = null) : AppResult<Nothing>()
}

enum class UserRole(val wireValue: String) {
    USER("user"),
    MODERATOR("moderator"),
    DEVELOPER("developer");

    companion object {
        fun fromWire(value: String?): UserRole = when (value?.lowercase()?.trim()) {
            "developer" -> DEVELOPER
            "moderator" -> MODERATOR
            else -> USER
        }
    }
}

enum class StoryPrivacy(val wireValue: String) {
    PUBLIC("public"),
    FOLLOWERS("followers"),
    SELECTED("selected"),
    HIDDEN("hidden");

    companion object {
        fun fromWire(value: String?): StoryPrivacy = when (value?.lowercase()?.trim()) {
            "followers" -> FOLLOWERS
            "selected" -> SELECTED
            "hidden" -> HIDDEN
            else -> PUBLIC
        }
    }
}

enum class PrivacyScope(val wireValue: String) {
    EVERYONE("everyone"),
    FOLLOWERS("followers"),
    NOBODY("nobody");

    companion object {
        fun fromWire(value: String?): PrivacyScope = when (value?.lowercase()?.trim()) {
            "followers" -> FOLLOWERS
            "nobody" -> NOBODY
            else -> EVERYONE
        }
    }
}

enum class MediaQuality(val wireValue: String, val maxWidthPx: Int, val jpegQuality: Int) {
    STANDARD("standard", 1080, 78),
    HIGH("high", 1440, 88),
    DATA_SAVER("data_saver", 720, 62);

    companion object {
        fun fromWire(value: String?): MediaQuality = when (value?.lowercase()?.trim()) {
            "high" -> HIGH
            "data_saver" -> DATA_SAVER
            else -> STANDARD
        }
    }
}

enum class CallType(val wireValue: String) {
    VOICE("voice"),
    VIDEO("video");

    companion object {
        fun fromWire(value: String?): CallType = when (value?.lowercase()?.trim()) {
            "video" -> VIDEO
            else -> VOICE
        }
    }
}

enum class VerificationStatus(val wireValue: String) {
    NONE("none"),
    PENDING("pending"),
    APPROVED("approved"),
    REJECTED("rejected"),
    REVOKED("revoked");

    companion object {
        fun fromWire(value: String?): VerificationStatus = when (value?.lowercase()?.trim()) {
            "pending" -> PENDING
            "approved" -> APPROVED
            "rejected" -> REJECTED
            "revoked" -> REVOKED
            else -> NONE
        }
    }
}

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSec: Long,
    val userId: String,
    val email: String,
)

data class SavedAccountMeta(
    val userId: String,
    val email: String,
    val username: String = "",
    val displayName: String = "",
    val avatarUrl: String? = null,
    val lastActiveAt: Long = 0L,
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
    val role: UserRole = UserRole.USER,
    val isVerified: Boolean = false,
    val verifiedAt: String? = null,
    val isSuspended: Boolean = false,
    val suspendReason: String? = null,
    val lastSeenAt: String? = null,
    val authUid: String? = null,
    val autoCode: String? = null,
    val firstName: String = "",
    val lastName: String = "",
    val isDeveloperFlag: Boolean = false,
    val verifiedStyle: String? = null,
    val verifiedColorKey: String? = null,
    val privacyCalls: PrivacyScope = PrivacyScope.EVERYONE,
    val createdAt: String = "",
) {
    val isDeveloper: Boolean
        get() = isDeveloperFlag || role == UserRole.DEVELOPER

    val resolvedFullName: String
        get() = composeDisplayName(firstName, lastName, username).ifBlank { displayName.ifBlank { username } }

    fun canReceiveCallFrom(callerIsFollower: Boolean): Boolean = when (privacyCalls) {
        PrivacyScope.EVERYONE -> true
        PrivacyScope.FOLLOWERS -> callerIsFollower || isFollowing
        PrivacyScope.NOBODY -> false
    }

    companion object {
        fun composeDisplayName(firstName: String?, lastName: String?, username: String?): String {
            val full = listOfNotNull(firstName?.trim()?.takeIf { it.isNotEmpty() }, lastName?.trim()?.takeIf { it.isNotEmpty() })
                .joinToString(" ")
            return full.ifBlank { username?.trim().orEmpty() }
        }
    }
}

val VERIFIED_BADGE_STYLES = listOf("seal", "check", "developer")
val VERIFIED_BADGE_COLORS = listOf("blue", "gold", "purple", "emerald", "rose", "silver")

enum class MediaType { TEXT, IMAGE, VIDEO, AUDIO, DOCUMENT }

data class Post(
    val id: String,
    val authorId: String,
    val author: Profile? = null,
    val ownerUsername: String = "",
    val caption: String = "",
    val content: String = "",
    val mediaUrl: String? = null,
    val mediaUrls: List<String> = emptyList(),
    val mediaType: MediaType = MediaType.TEXT,
    val isVideo: Boolean = false,
    val durationSec: Int = 0,
    val aspectRatio: Float = 0f,
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val viewsCount: Int = 0,
    val isLiked: Boolean = false,
    val isSaved: Boolean = false,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isSpoiler: Boolean = false,
    val visibility: String = "public",
    val createdAt: String = "",
) {
    val allMediaUrls: List<String>
        get() = when {
            mediaUrls.isNotEmpty() -> mediaUrls
            !mediaUrl.isNullOrBlank() -> listOf(mediaUrl)
            else -> emptyList()
        }

    val displayText: String
        get() = content.ifBlank { caption }
}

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
    val privacy: StoryPrivacy = StoryPrivacy.PUBLIC,
    val allowedUserIds: List<String> = emptyList(),
    val hiddenUserIds: List<String> = emptyList(),
    val overlayJson: String? = null,
    val durationSec: Int = 5,
)

data class StoryViewer(
    val viewerId: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val isVerified: Boolean = false,
    val viewedAt: String = "",
    val reaction: String? = null,
)

data class StoryReaction(
    val id: String,
    val storyId: String,
    val userId: String,
    val emoji: String,
    val createdAt: String = "",
)

data class Conversation(
    val id: String,
    val peerId: String,
    val peer: Profile? = null,
    val lastMessage: String = "",
    val lastMessageAt: String = "",
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isMuted: Boolean = false,
)

data class MessageReaction(
    val messageId: String,
    val userId: String,
    val emoji: String,
)

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val content: String = "",
    val mediaUrl: String? = null,
    val mediaType: MediaType = MediaType.TEXT,
    val replyToId: String? = null,
    val forwardedFromId: String? = null,
    val isEdited: Boolean = false,
    val isDeleted: Boolean = false,
    val isPinned: Boolean = false,
    val isRead: Boolean = false,
    val durationSec: Int = 0,
    val createdAt: String = "",
    val reactions: Map<String, Int> = emptyMap(),
    val myReactions: Set<String> = emptySet(),
)

enum class ChannelRole { OWNER, ADMIN, MODERATOR, MEMBER }

data class Channel(
    val id: String,
    val name: String,
    val username: String = "",
    val description: String = "",
    val avatarUrl: String? = null,
    val visibility: String = "public",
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

enum class NotificationKind { LIKE, COMMENT, FOLLOW, MESSAGE, CHANNEL, CALL, VERIFICATION, SYSTEM }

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
    val callType: CallType = CallType.VOICE,
    val phase: CallPhase = CallPhase.IDLE,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraEnabled: Boolean = false,
    val isFrontCamera: Boolean = true,
    val durationSeconds: Int = 0,
    val statusMessage: String? = null,
) {
    val isVideoCall: Boolean
        get() = callType == CallType.VIDEO
}

data class CallLogEntry(
    val id: String,
    val callerId: String,
    val calleeId: String,
    val peer: Profile? = null,
    val callType: CallType = CallType.VOICE,
    val status: String = "ended",
    val durationSec: Int = 0,
    val startedAt: String = "",
)

data class UserSettings(
    val allowMessagesFrom: PrivacyScope = PrivacyScope.EVERYONE,
    val defaultStoryPrivacy: StoryPrivacy = StoryPrivacy.PUBLIC,
    val allowCommentsFrom: PrivacyScope = PrivacyScope.EVERYONE,
    val allowMentionsFrom: PrivacyScope = PrivacyScope.EVERYONE,
    val showLastSeen: Boolean = true,
    val showOnlineStatus: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    val notifyMessages: Boolean = true,
    val notifyCalls: Boolean = true,
    val notifySocial: Boolean = true,
    val notifySystem: Boolean = true,
    val hiddenWords: List<String> = emptyList(),
)

data class VerificationRequest(
    val id: String,
    val userId: String,
    val profile: Profile? = null,
    val category: String = "creator",
    val reason: String = "",
    val referenceUrl: String? = null,
    val status: VerificationStatus = VerificationStatus.PENDING,
    val adminNote: String? = null,
    val createdAt: String = "",
    val reviewedAt: String? = null,
)

data class ReportItem(
    val id: String,
    val reporterId: String,
    val targetType: String,
    val targetId: String,
    val reason: String,
    val details: String = "",
    val status: String = "pending",
    val resolutionNote: String? = null,
    val createdAt: String = "",
)

data class AppConfig(
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val minAndroidVersion: String = "1.0",
    val announcementBanner: String = "",
    val storiesEnabled: Boolean = true,
    val callsEnabled: Boolean = true,
    val registrationsEnabled: Boolean = true,
)

data class AdminStats(
    val totalUsers: Int = 0,
    val totalPosts: Int = 0,
    val totalStories: Int = 0,
    val totalMessages: Int = 0,
    val verifiedUsers: Int = 0,
    val suspendedUsers: Int = 0,
    val pendingReports: Int = 0,
    val pendingVerifications: Int = 0,
)

data class AuditLogEntry(
    val id: String,
    val adminId: String,
    val action: String,
    val targetType: String? = null,
    val targetId: String? = null,
    val details: String = "",
    val createdAt: String = "",
)

enum class DiagnosticStatus { PASS, WARN, FAIL }

data class DiagnosticItem(
    val category: String,
    val name: String,
    val status: DiagnosticStatus,
    val detail: String,
)

enum class MigrationFileType(val label: String) {
    SQL_SCHEMA("SQL Schema"),
    JSON_DATA("JSON Data"),
    CSV_DATA("CSV Data"),
    APP_CONFIG("App Config JSON"),
    UNSUPPORTED("Unsupported");

    companion object {
        fun classify(fileName: String, contentPreview: String): MigrationFileType {
            val lower = fileName.lowercase().trim()
            return when {
                lower.endsWith(".sql") -> SQL_SCHEMA
                lower.endsWith(".csv") -> CSV_DATA
                lower.endsWith(".json") -> {
                    val trimmed = contentPreview.trim()
                    if (lower.contains("config") ||
                        (trimmed.startsWith("{") && (trimmed.contains("maintenance_mode") || trimmed.contains("stories_enabled")))
                    ) APP_CONFIG else JSON_DATA
                }
                else -> UNSUPPORTED
            }
        }
    }
}

data class MigrationPreview(
    val fileName: String,
    val fileType: MigrationFileType,
    val sizeBytes: Long,
    val lineCount: Int,
    val hasDestructiveOps: Boolean,
    val summary: String,
    val detectedEntities: List<String> = emptyList(),
)

data class MigrationReport(
    val id: String,
    val fileName: String,
    val fileType: MigrationFileType,
    val executed: Boolean,
    val message: String,
    val timestampIso: String,
    val affectedItems: List<String> = emptyList(),
    val rawJson: String = "",
)

