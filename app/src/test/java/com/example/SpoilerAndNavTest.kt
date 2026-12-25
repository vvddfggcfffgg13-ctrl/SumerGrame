package com.example

import com.example.ui.components.SpoilerCodec
import com.example.ui.components.SpoilerSegment
import com.example.ui.screens.formatCompactTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpoilerAndNavTest {

    @Test
    fun spoilerCodec_detectsAndWrapsWholeText() {
        assertFalse(SpoilerCodec.hasSpoiler("hello world"))
        val wrapped = SpoilerCodec.wrapAsSpoiler("  secret message  ")
        assertEquals("||secret message||", wrapped)
        assertTrue(SpoilerCodec.hasSpoiler(wrapped))
        assertTrue(SpoilerCodec.isFullySpoiled(wrapped))
        // Prevent double wrapping
        assertEquals(wrapped, SpoilerCodec.wrapAsSpoiler(wrapped))
        assertEquals("secret message", SpoilerCodec.stripMarkers(wrapped))
    }

    @Test
    fun spoilerCodec_parsesMixedPlainAndInlineSegments() {
        val raw = "مرحبا ||هذا سر|| كيف ||حالك|| اليوم"
        val segments = SpoilerCodec.parseSegments(raw)
        assertEquals(
            listOf(
                SpoilerSegment("مرحبا ", false),
                SpoilerSegment("هذا سر", true),
                SpoilerSegment(" كيف ", false),
                SpoilerSegment("حالك", true),
                SpoilerSegment(" اليوم", false),
            ),
            segments,
        )
        assertFalse(SpoilerCodec.isFullySpoiled(raw))
        assertTrue(SpoilerCodec.hasSpoiler(raw))
    }

    @Test
    fun spoilerCodec_masksPreviewWithoutLeakingSecret() {
        val raw = "Check this: ||top secret code||"
        val masked = SpoilerCodec.maskPreview(raw, "Hidden")
        assertEquals("Check this: Hidden", masked)
        assertFalse(masked.contains("top secret code"))
    }

    @Test
    fun spoilerCodec_handlesEmptyAndUnclosedMarkersGracefully() {
        assertEquals("", SpoilerCodec.wrapAsSpoiler("   "))
        assertEquals(emptyList<SpoilerSegment>(), SpoilerCodec.parseSegments(""))
        assertFalse(SpoilerCodec.hasSpoiler("only || opening"))
        assertEquals(listOf(SpoilerSegment("only || opening", false)), SpoilerCodec.parseSegments("only || opening"))
    }

    @Test
    fun formatCompactTimestamp_parsesIsoAndHandlesBlank() {
        assertEquals("", formatCompactTimestamp(""))
        assertEquals("", formatCompactTimestamp("not-a-timestamp"))
        val formatted = formatCompactTimestamp("2025-03-14T10:30:00Z")
        assertTrue("Expected non-empty formatted date, got '$formatted'", formatted.isNotBlank())
    }
}
