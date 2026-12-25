package com.example

import com.example.data.remote.SupabaseConfig
import com.example.data.repository.AuthProfileRepository
import com.example.data.repository.SocialRepository
import com.example.domain.CallType
import com.example.domain.MediaQuality
import com.example.domain.MigrationFileType
import com.example.domain.PrivacyScope
import com.example.domain.Profile
import com.example.domain.StoryPrivacy
import com.example.domain.UserRole
import com.example.domain.VerificationStatus
import com.example.media.CacheStorageHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SumerGramUpgradeTest {

    @Test
    fun looksLikeEmail_distinguishesEmailFromUsername() {
        assertTrue(AuthProfileRepository.looksLikeEmail("alice@sumergram.app"))
        assertTrue(AuthProfileRepository.looksLikeEmail("  bob.smith@example.org  "))
        assertFalse(AuthProfileRepository.looksLikeEmail("@alice"))
        assertFalse(AuthProfileRepository.looksLikeEmail("alice_username"))
        assertFalse(AuthProfileRepository.looksLikeEmail("alice@localhost"))
        assertFalse(AuthProfileRepository.looksLikeEmail(""))
    }

    @Test
    fun extractHashtags_handlesArabicAndLatinAndDeduplicates() {
        val tags = SocialRepository.extractHashtags(
            "مرحباً #بغداد #SumerGram #Baghdad #baghdad #التصميم_الحديث #ios26",
        )
        assertEquals(
            listOf("بغداد", "sumergram", "baghdad", "التصميم_الحديث", "ios26"),
            tags,
        )
    }

    @Test
    fun extractHashtags_capsAtFifteen() {
        val many = (1..25).joinToString(" ") { "#tag$it" }
        assertEquals(15, SocialRepository.extractHashtags(many).size)
    }

    @Test
    fun wireEnums_mapAndFallbackSafely() {
        assertEquals(UserRole.DEVELOPER, UserRole.fromWire("DEVELOPER"))
        assertEquals(UserRole.MODERATOR, UserRole.fromWire("moderator"))
        assertEquals(UserRole.USER, UserRole.fromWire("unknown"))

        assertEquals(StoryPrivacy.PUBLIC, StoryPrivacy.fromWire(null))
        assertEquals(StoryPrivacy.FOLLOWERS, StoryPrivacy.fromWire("followers"))
        assertEquals(StoryPrivacy.SELECTED, StoryPrivacy.fromWire("selected"))
        assertEquals(StoryPrivacy.HIDDEN, StoryPrivacy.fromWire("hidden"))

        assertEquals(PrivacyScope.EVERYONE, PrivacyScope.fromWire("invalid"))
        assertEquals(PrivacyScope.FOLLOWERS, PrivacyScope.fromWire("followers"))
        assertEquals(PrivacyScope.NOBODY, PrivacyScope.fromWire("nobody"))

        assertEquals(MediaQuality.HIGH, MediaQuality.fromWire("high"))
        assertEquals(MediaQuality.DATA_SAVER, MediaQuality.fromWire("data_saver"))
        assertEquals(MediaQuality.STANDARD, MediaQuality.fromWire(null))

        assertEquals(CallType.VIDEO, CallType.fromWire("video"))
        assertEquals(CallType.VOICE, CallType.fromWire("voice"))
        assertEquals(CallType.VOICE, CallType.fromWire(null))

        assertEquals(VerificationStatus.PENDING, VerificationStatus.fromWire("pending"))
        assertEquals(VerificationStatus.APPROVED, VerificationStatus.fromWire("approved"))
        assertEquals(VerificationStatus.REJECTED, VerificationStatus.fromWire("rejected"))
        assertEquals(VerificationStatus.REVOKED, VerificationStatus.fromWire("revoked"))
        assertEquals(VerificationStatus.NONE, VerificationStatus.fromWire("other"))
    }

    @Test
    fun formatBytes_scalesReadableUnits() {
        assertEquals("0 B", CacheStorageHelper.formatBytes(0))
        assertEquals("512 B", CacheStorageHelper.formatBytes(512))
        assertEquals("1.0 KB", CacheStorageHelper.formatBytes(1024))
        assertEquals("2.5 KB", CacheStorageHelper.formatBytes(2560))
        assertEquals("1.5 MB", CacheStorageHelper.formatBytes((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun composeDisplayName_joinsNamesAndFallsBackToUsername() {
        assertEquals("Ali Hassan", Profile.composeDisplayName("Ali", "Hassan", "ali_h"))
        assertEquals("Ali", Profile.composeDisplayName("  Ali ", "", "ali_h"))
        assertEquals("Hassan", Profile.composeDisplayName(null, "Hassan", "ali_h"))
        assertEquals("ali_h", Profile.composeDisplayName(" ", null, "ali_h"))
        assertEquals("", Profile.composeDisplayName(null, null, null))
    }

    @Test
    fun canReceiveCallFrom_enforcesPrivacyScope() {
        val everyone = Profile(id = "1", username = "a", displayName = "A", privacyCalls = PrivacyScope.EVERYONE)
        assertTrue(everyone.canReceiveCallFrom(callerIsFollower = false))
        assertTrue(everyone.canReceiveCallFrom(callerIsFollower = true))

        val followersOnly = Profile(id = "2", username = "b", displayName = "B", privacyCalls = PrivacyScope.FOLLOWERS)
        assertFalse(followersOnly.canReceiveCallFrom(callerIsFollower = false))
        assertTrue(followersOnly.canReceiveCallFrom(callerIsFollower = true))

        val followersViaFlag = Profile(id = "3", username = "c", displayName = "C", privacyCalls = PrivacyScope.FOLLOWERS, isFollowing = true)
        assertTrue(followersViaFlag.canReceiveCallFrom(callerIsFollower = false))

        val nobody = Profile(id = "4", username = "d", displayName = "D", privacyCalls = PrivacyScope.NOBODY, isFollowing = true)
        assertFalse(nobody.canReceiveCallFrom(callerIsFollower = true))
    }

    @Test
    fun sortDiscoverProfiles_prioritizesDevVerifiedNewestActiveAndExcludesSuspended() {
        val dev = Profile(id = "dev", username = "dev", displayName = "Dev", role = UserRole.DEVELOPER, createdAt = "2024-01-01T00:00:00Z")
        val verifiedOld = Profile(id = "v_old", username = "v_old", displayName = "V Old", isVerified = true, createdAt = "2024-02-01T00:00:00Z")
        val verifiedNew = Profile(id = "v_new", username = "v_new", displayName = "V New", isVerified = true, createdAt = "2025-02-01T00:00:00Z")
        val regularLow = Profile(id = "r_low", username = "r_low", displayName = "R Low", createdAt = "2026-01-01T00:00:00Z", postsCount = 1, followersCount = 2)
        val regularHigh = Profile(id = "r_high", username = "r_high", displayName = "R High", createdAt = "2026-01-01T00:00:00Z", postsCount = 5, followersCount = 10)
        val suspended = Profile(id = "ban", username = "ban", displayName = "Ban", isVerified = true, isSuspended = true, createdAt = "2026-12-01T00:00:00Z")

        val sorted = AuthProfileRepository.sortDiscoverProfiles(
            listOf(regularLow, suspended, verifiedOld, regularHigh, dev, verifiedNew)
        )
        assertEquals(
            listOf("dev", "v_new", "v_old", "r_high", "r_low"),
            sorted.map { it.id },
        )
    }

    @Test
    fun isExpectedRlsOrMissing_distinguishesExpectedFromServerErrors() {
        assertTrue(SupabaseConfig.isExpectedRlsOrMissing(401, "Unauthorized"))
        assertTrue(SupabaseConfig.isExpectedRlsOrMissing(403, "Forbidden"))
        assertTrue(SupabaseConfig.isExpectedRlsOrMissing(404, "Not found"))
        assertTrue(SupabaseConfig.isExpectedRlsOrMissing(400, "PGRST205 Could not find table"))
        assertTrue(SupabaseConfig.isExpectedRlsOrMissing(400, "ERROR: 42P01 relation does not exist"))
        assertTrue(SupabaseConfig.isExpectedRlsOrMissing(null, "permission denied for table call_logs"))
        assertFalse(SupabaseConfig.isExpectedRlsOrMissing(500, "Internal server error"))
        assertFalse(SupabaseConfig.isExpectedRlsOrMissing(503, "Service temporarily unavailable"))
    }

    @Test
    fun migrationFileType_classifiesSupportedAndUnsupportedFiles() {
        assertEquals(MigrationFileType.SQL_SCHEMA, MigrationFileType.classify("schema.sql", "CREATE TABLE t();"))
        assertEquals(MigrationFileType.CSV_DATA, MigrationFileType.classify("users.CSV", "id,username"))
        assertEquals(MigrationFileType.APP_CONFIG, MigrationFileType.classify("app_config.json", "{}"))
        assertEquals(MigrationFileType.APP_CONFIG, MigrationFileType.classify("settings.json", "{\"maintenance_mode\":false}"))
        assertEquals(MigrationFileType.JSON_DATA, MigrationFileType.classify("posts.json", "[{\"id\":\"1\"}]"))
        assertEquals(MigrationFileType.UNSUPPORTED, MigrationFileType.classify("archive.zip", "PK"))
    }

    @Test
    fun createChannelRequest_normalizesNullableFieldsAndVisibility() {
        val req = com.example.data.repository.CreateChannelRequest(
            ownerId = "owner-123",
            name = "  Sumer News  ",
            username = "   ",
            description = "Official updates",
            avatarUrl = "",
            visibility = "public",
            isPrivate = true,
        )
        assertEquals(null, req.cleanUsername)
        assertEquals(null, req.cleanAvatarUrl)
        assertEquals("private", req.resolvedVisibility)
        assertTrue(req.resolvedIsPrivate)

        val publicReq = com.example.data.repository.CreateChannelRequest(
            ownerId = "owner-123",
            name = "Design",
            username = " @My_Channel ",
            description = "UI",
            avatarUrl = "https://example.com/a.png",
            visibility = "public",
            isPrivate = false,
        )
        assertEquals("my_channel", publicReq.cleanUsername)
        assertEquals("https://example.com/a.png", publicReq.cleanAvatarUrl)
        assertEquals("public", publicReq.resolvedVisibility)
        assertFalse(publicReq.resolvedIsPrivate)
    }
}
