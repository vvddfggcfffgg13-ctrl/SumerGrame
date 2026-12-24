package com.example

import com.example.data.remote.SupabaseConfig
import com.example.data.repository.SocialRepository
import com.example.domain.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SumerGramCoreTest {

    @Test
    fun safeHttpUrl_rejectsUnsafeSchemes() {
        assertTrue(SupabaseConfig.isSafeHttpUrl("https://ukpmzhnmahlwvixblqfr.supabase.co/storage/v1/object/public/post-media/a.jpg"))
        assertFalse(SupabaseConfig.isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(SupabaseConfig.isSafeHttpUrl("file:///etc/passwd"))
        assertFalse(SupabaseConfig.isSafeHttpUrl(""))
        assertFalse(SupabaseConfig.isSafeHttpUrl(null))
    }

    @Test
    fun parseMediaType_detectsVideoAudioDocumentImageText() {
        assertEquals(MediaType.VIDEO, SocialRepository.parseMediaType("", "https://example.com/clip.mp4"))
        assertEquals(MediaType.AUDIO, SocialRepository.parseMediaType("voice", "https://example.com/note.m4a"))
        assertEquals(MediaType.DOCUMENT, SocialRepository.parseMediaType("document", "https://example.com/doc.pdf"))
        assertEquals(MediaType.IMAGE, SocialRepository.parseMediaType("image", "https://example.com/pic.jpg"))
        assertEquals(MediaType.TEXT, SocialRepository.parseMediaType("text", null))
    }

    @Test
    fun encodeQuery_encodesSpecialCharactersSafely() {
        assertEquals("hello%20world".replace("%20", "+"), SupabaseConfig.encodeQuery("hello world"))
        assertTrue(SupabaseConfig.encodeQuery("a&b=c").contains("%26"))
    }

    @Test
    fun requiredBackendResources_matchExistingProjectSpec() {
        assertEquals(14, SupabaseConfig.REQUIRED_TABLES.size)
        assertEquals(4, SupabaseConfig.REQUIRED_BUCKETS.size)
        assertEquals(2, SupabaseConfig.REQUIRED_FUNCTIONS.size)
        assertTrue(SupabaseConfig.REQUIRED_FUNCTIONS.contains("livekit-token"))
        assertTrue(SupabaseConfig.REQUIRED_FUNCTIONS.contains("voice-call"))
    }
}
