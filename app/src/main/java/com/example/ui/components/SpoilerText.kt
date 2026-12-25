package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.SumerTheme

/**
 * Pure Kotlin segment representation for spoiler text parsing.
 */
data class SpoilerSegment(
    val text: String,
    val isSpoiler: Boolean,
)

/**
 * Schema-safe inline spoiler codec compatible with live Supabase text columns.
 * Uses the widely supported `||secret||` markup so chat messages, channel posts,
 * and post captions require no unverified backend column migrations.
 */
object SpoilerCodec {
    private val SPOILER_REGEX = Regex("\\|\\|(.+?)\\|\\|", setOf(RegexOption.DOT_MATCHES_ALL))

    /** Returns true when [raw] contains at least one non-empty `||...||` spoiler span. */
    fun hasSpoiler(raw: String): Boolean = SPOILER_REGEX.containsMatchIn(raw)

    /** Returns true if the entire trimmed text is a single `||...||` spoiler block. */
    fun isFullySpoiled(raw: String): Boolean {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("||") || !trimmed.endsWith("||") || trimmed.length <= 4) return false
        val matches = SPOILER_REGEX.findAll(trimmed).toList()
        return matches.size == 1 && matches.first().range.first == 0 && matches.first().range.last == trimmed.lastIndex
    }

    /** Wraps [raw] in `||...||` markers while preserving leading/trailing trimming and preventing double wrapping. */
    fun wrapAsSpoiler(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (isFullySpoiled(trimmed)) trimmed else "||$trimmed||"
    }

    /** Strips all `||` spoiler delimiters for clean copy/share/edit display when needed. */
    fun stripMarkers(raw: String): String = SPOILER_REGEX.replace(raw) { it.groupValues[1] }

    /** Replaces spoiler spans with [maskedLabel] for safe single-line previews (inbox, quotes, pinned banners). */
    fun maskPreview(raw: String, maskedLabel: String): String {
        if (!hasSpoiler(raw)) return raw
        return SPOILER_REGEX.replace(raw, maskedLabel)
    }

    /** Splits [raw] into ordered plain and spoiler segments. */
    fun parseSegments(raw: String): List<SpoilerSegment> {
        if (raw.isEmpty()) return emptyList()
        val matches = SPOILER_REGEX.findAll(raw).toList()
        if (matches.isEmpty()) return listOf(SpoilerSegment(raw, isSpoiler = false))

        val segments = mutableListOf<SpoilerSegment>()
        var cursor = 0
        for (match in matches) {
            if (match.range.first > cursor) {
                segments.add(SpoilerSegment(raw.substring(cursor, match.range.first), isSpoiler = false))
            }
            val inner = match.groupValues[1]
            if (inner.isNotEmpty()) {
                segments.add(SpoilerSegment(inner, isSpoiler = true))
            }
            cursor = match.range.last + 1
        }
        if (cursor < raw.length) {
            segments.add(SpoilerSegment(raw.substring(cursor), isSpoiler = false))
        }
        return segments
    }
}

/**
 * Interactive blur-on-tap spoiler text renderer.
 * - Supports whole-text spoiler (`forceSpoiler = true`) and inline `||secret||` segments.
 * - Uses smooth animated blur (API 31+) PLUS an optical frosted veil & alpha animation
 *   so hidden content remains genuinely obscured on every Android version (API 24–37).
 * - Tapping toggles between blurred/hidden and revealed; tapping again re-hides it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpoilerText(
    text: String,
    modifier: Modifier = Modifier,
    forceSpoiler: Boolean = false,
    onLightBubble: Boolean = false,
    textColor: Color = if (onLightBubble) Color.White else SumerTheme.glass.textPrimary,
    accentColor: Color = if (onLightBubble) Color.White else SumerTheme.glass.accentSecondary,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    highlightSocialTokens: Boolean = false,
    testTagPrefix: String = "spoiler_text",
) {
    val hasMarkup = remember(text) { SpoilerCodec.hasSpoiler(text) }

    // Whole text forced as spoiler (e.g. Post.isSpoiler or single wrapped message)
    if (forceSpoiler || remember(text) { SpoilerCodec.isFullySpoiled(text) }) {
        val cleanText = remember(text) { SpoilerCodec.stripMarkers(text) }
        var revealed by remember(text, forceSpoiler) { mutableStateOf(false) }
        SpoilerBlock(
            text = cleanText,
            revealed = revealed,
            onToggle = { revealed = !revealed },
            onLightBubble = onLightBubble,
            textColor = textColor,
            accentColor = accentColor,
            style = style,
            highlightSocialTokens = highlightSocialTokens,
            modifier = modifier.testTag(testTagPrefix),
        )
        return
    }

    // No spoilers at all — fast plain or social-highlighted render
    if (!hasMarkup) {
        if (highlightSocialTokens) {
            RichSocialText(text = text, style = style, color = textColor, accentColor = accentColor, modifier = modifier)
        } else {
            Text(text = text, style = style, color = textColor, modifier = modifier)
        }
        return
    }

    // Mixed plain + inline spoiler segments
    val segments = remember(text) { SpoilerCodec.parseSegments(text) }
    val revealedMap = remember(text) { mutableStateMapOf<Int, Boolean>() }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        segments.forEachIndexed { index, segment ->
            if (!segment.isSpoiler) {
                val trimmedLine = segment.text.trim()
                if (trimmedLine.isNotEmpty()) {
                    if (highlightSocialTokens) {
                        RichSocialText(
                            text = trimmedLine,
                            style = style,
                            color = textColor,
                            accentColor = accentColor,
                        )
                    } else {
                        Text(
                            text = trimmedLine,
                            style = style,
                            color = textColor,
                        )
                    }
                }
            } else {
                val isRevealed = revealedMap[index] == true
                SpoilerInlineChip(
                    text = segment.text,
                    revealed = isRevealed,
                    onToggle = { revealedMap[index] = !isRevealed },
                    onLightBubble = onLightBubble,
                    textColor = textColor,
                    accentColor = accentColor,
                    style = style,
                    highlightSocialTokens = highlightSocialTokens,
                    testTag = "${testTagPrefix}_$index",
                )
            }
        }
    }
}

@Composable
private fun SpoilerBlock(
    text: String,
    revealed: Boolean,
    onToggle: () -> Unit,
    onLightBubble: Boolean,
    textColor: Color,
    accentColor: Color,
    style: TextStyle,
    highlightSocialTokens: Boolean,
    modifier: Modifier = Modifier,
) {
    val glass = SumerTheme.glass
    val reduceMotion = SumerTheme.reduceMotion
    val haptics = LocalHapticFeedback.current
    val revealLabel = stringResource(R.string.spoiler_tap_to_reveal)
    val hideLabel = stringResource(R.string.spoiler_tap_to_hide)

    val blurRadius by animateDpAsState(
        targetValue = if (revealed) 0.dp else 16.dp,
        animationSpec = if (reduceMotion) tween(1) else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "spoiler_blur",
    )
    val textAlpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0.14f,
        animationSpec = if (reduceMotion) tween(1) else tween(220),
        label = "spoiler_alpha",
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = if (revealed) 0f else 1f,
        animationSpec = if (reduceMotion) tween(1) else tween(180),
        label = "spoiler_overlay_alpha",
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            revealed && onLightBubble -> Color.White.copy(alpha = 0.12f)
            revealed -> glass.accent.copy(alpha = 0.08f)
            onLightBubble -> Color.Black.copy(alpha = 0.24f)
            glass.isDark -> Color.White.copy(alpha = 0.11f)
            else -> glass.accent.copy(alpha = 0.10f)
        },
        animationSpec = if (reduceMotion) tween(1) else tween(200),
        label = "spoiler_container",
    )
    val borderColor = if (onLightBubble) {
        Color.White.copy(alpha = if (revealed) 0.22f else 0.36f)
    } else {
        glass.accent.copy(alpha = if (revealed) 0.22f else 0.38f)
    }
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp)
            .clip(shape)
            .background(containerColor)
            .border(0.75.dp, borderColor, shape)
            .semantics { contentDescription = if (revealed) hideLabel else revealLabel }
            .clickable(
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = if (onLightBubble) Color.White.copy(alpha = 0.2f) else glass.accent.copy(alpha = 0.16f)),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggle()
                },
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Underlying text with animated blur & alpha mask (works on all API levels)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(textAlpha)
                .then(if (blurRadius > 0.dp) Modifier.blur(blurRadius) else Modifier),
        ) {
            if (highlightSocialTokens) {
                RichSocialText(text = text, style = style, color = textColor, accentColor = accentColor)
            } else {
                Text(text = text, style = style, color = textColor)
            }
        }

        // Frosted glass veil with clear eye-off icon & hint while hidden
        if (overlayAlpha > 0.02f) {
            val veilBrush = remember(glass.isDark, onLightBubble) {
                val base = when {
                    onLightBubble -> Color.White.copy(alpha = 0.22f)
                    glass.isDark -> Color.White.copy(alpha = 0.14f)
                    else -> glass.glassElevated.copy(alpha = 0.72f)
                }
                val edge = when {
                    onLightBubble -> Color.Black.copy(alpha = 0.18f)
                    glass.isDark -> Color.White.copy(alpha = 0.06f)
                    else -> glass.accent.copy(alpha = 0.08f)
                }
                Brush.horizontalGradient(listOf(base, edge, base))
            }
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .alpha(overlayAlpha)
                    .clip(RoundedCornerShape(10.dp))
                    .background(veilBrush)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                val hintColor = if (onLightBubble) Color.White else glass.textPrimary
                Icon(
                    imageVector = Icons.Rounded.VisibilityOff,
                    contentDescription = null,
                    tint = hintColor,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = revealLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = hintColor,
                    maxLines = 1,
                )
            }
        } else {
            // Subtle hint icon at end so user knows tapping re-hides the spoiler
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(start = 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Visibility,
                    contentDescription = hideLabel,
                    tint = (if (onLightBubble) Color.White else glass.textTertiary).copy(alpha = 0.55f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun SpoilerInlineChip(
    text: String,
    revealed: Boolean,
    onToggle: () -> Unit,
    onLightBubble: Boolean,
    textColor: Color,
    accentColor: Color,
    style: TextStyle,
    highlightSocialTokens: Boolean,
    testTag: String,
) {
    val glass = SumerTheme.glass
    val reduceMotion = SumerTheme.reduceMotion
    val haptics = LocalHapticFeedback.current
    val revealLabel = stringResource(R.string.spoiler_tap_to_reveal)
    val hideLabel = stringResource(R.string.spoiler_tap_to_hide)

    val blurRadius by animateDpAsState(
        targetValue = if (revealed) 0.dp else 12.dp,
        animationSpec = if (reduceMotion) tween(1) else tween(200),
        label = "inline_spoiler_blur",
    )
    val textAlpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0.12f,
        animationSpec = if (reduceMotion) tween(1) else tween(180),
        label = "inline_spoiler_alpha",
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            revealed && onLightBubble -> Color.White.copy(alpha = 0.14f)
            revealed -> glass.accent.copy(alpha = 0.10f)
            onLightBubble -> Color.Black.copy(alpha = 0.28f)
            glass.isDark -> Color.White.copy(alpha = 0.16f)
            else -> glass.accent.copy(alpha = 0.14f)
        },
        animationSpec = if (reduceMotion) tween(1) else tween(180),
        label = "inline_spoiler_bg",
    )
    val shape = RoundedCornerShape(10.dp)

    Box(
        modifier = Modifier
            .clip(shape)
            .background(bgColor)
            .border(
                width = 0.65.dp,
                color = if (onLightBubble) Color.White.copy(alpha = 0.30f) else glass.accent.copy(alpha = 0.35f),
                shape = shape,
            )
            .semantics { contentDescription = if (revealed) hideLabel else revealLabel }
            .clickable(
                role = Role.Button,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggle()
                },
            )
            .testTag(testTag)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .alpha(textAlpha)
                .then(if (blurRadius > 0.dp) Modifier.blur(blurRadius) else Modifier),
        ) {
            if (highlightSocialTokens) {
                RichSocialText(text = text, style = style, color = textColor, accentColor = accentColor)
            } else {
                Text(text = text, style = style, color = textColor)
            }
        }
        if (!revealed) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                val hintColor = if (onLightBubble) Color.White else glass.textPrimary
                Icon(
                    imageVector = Icons.Rounded.VisibilityOff,
                    contentDescription = null,
                    tint = hintColor,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = revealLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = hintColor,
                    maxLines = 1,
                )
            }
        }
    }
}
