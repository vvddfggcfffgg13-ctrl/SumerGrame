package com.example

import com.example.data.repository.AuthProfileRepository
import com.example.data.repository.SocialRepository
import com.example.domain.CallType
import com.example.domain.MediaQuality
import com.example.domain.PrivacyScope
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
}
