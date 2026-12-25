package com.example.data.repository

import com.example.data.remote.SupabaseConfig
import com.example.domain.AppNotification
import com.example.domain.AppResult
import com.example.domain.Channel
import com.example.domain.Conversation
import com.example.domain.MigrationPreview
import com.example.domain.MigrationReport
import com.example.domain.Post
import com.example.domain.Profile

/**
 * Unified lowercase-packaged repository facade over SumerGram's live-schema repositories.
 *
 * Keeps all LiveKit / voice-call signaling untouched inside [CallDiagnosticsRepository]
 * while providing a single entry point for:
 * - Explore discovery sorting (developers -> verified -> newest -> active, excluding suspended)
 * - Schema-aligned conversations (`user_a`/`user_b`), notifications (`recipient_id`),
 *   text-friendly posts, and channels (`username`/`visibility`)
 * - Quiet handling of expected RLS / missing optional table responses
 * - Server-side `db-migration-runner` invocation with `dry_run` support
 */
class SumerGramRepository(
    val authProfile: AuthProfileRepository,
    val social: SocialRepository,
    val messagingChannels: MessagingChannelRepository,
    val admin: AdminRepository,
    val calls: CallDiagnosticsRepository,
) {

    suspend fun discoverPeople(query: String = ""): AppResult<List<Profile>> =
        when (val res = authProfile.searchProfiles(query)) {
            is AppResult.Success -> AppResult.Success(res.data.sortedForDiscover())
            is AppResult.Error -> quietIfRls(res, emptyList())
        }

    suspend fun loadConversations(
        pinnedIds: Set<String> = emptySet(),
        archivedIds: Set<String> = emptySet(),
        mutedIds: Set<String> = emptySet(),
    ): AppResult<List<Conversation>> =
        when (val res = messagingChannels.fetchConversations(pinnedIds, archivedIds, mutedIds)) {
            is AppResult.Success -> res
            is AppResult.Error -> quietIfRls(res, emptyList())
        }

    suspend fun loadFeedPosts(
        limit: Int = 20,
        offset: Int = 0,
        authorFilterId: String? = null,
        searchQuery: String? = null,
    ): AppResult<List<Post>> =
        when (val res = social.fetchFeedPosts(limit, offset, authorFilterId, searchQuery)) {
            is AppResult.Success -> res
            is AppResult.Error -> quietIfRls(res, emptyList())
        }

    suspend fun loadChannels(searchQuery: String? = null): AppResult<List<Channel>> =
        when (val res = messagingChannels.fetchChannels(searchQuery)) {
            is AppResult.Success -> res
            is AppResult.Error -> quietIfRls(res, emptyList())
        }

    suspend fun createChannel(request: CreateChannelRequest): AppResult<Channel> =
        messagingChannels.createChannel(
            name = request.name,
            description = request.description,
            isPrivate = request.resolvedIsPrivate,
            username = request.cleanUsername.orEmpty(),
            visibility = request.resolvedVisibility,
            avatarUrl = request.cleanAvatarUrl,
        )

    suspend fun loadNotifications(): AppResult<List<AppNotification>> =
        when (val res = messagingChannels.fetchNotifications()) {
            is AppResult.Success -> res
            is AppResult.Error -> quietIfRls(res, emptyList())
        }

    fun inspectMigration(fileName: String, content: String, sizeBytes: Long): MigrationPreview =
        admin.inspectMigrationFile(fileName, content, sizeBytes)

    suspend fun runMigration(request: MigrationRequestDto): AppResult<MigrationReport> =
        admin.submitDatabaseMigration(
            fileName = request.fileName,
            content = request.content,
            fileType = request.fileType,
            sizeBytes = request.sizeBytes,
            dryRun = request.dryRun,
        )

    private fun <T> quietIfRls(error: AppResult.Error, fallback: T): AppResult<T> =
        if (SupabaseConfig.isExpectedRlsOrMissing(error.code, error.message)) {
            AppResult.Success(fallback)
        } else {
            error
        }
}
