package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.MediaType
import com.example.domain.Story
import com.example.domain.StoryViewer
import com.example.media.Media3VideoPlayer
import com.example.ui.components.GlassTextField
import com.example.ui.components.LiquidAvatar
import com.example.ui.components.NameWithBadge
import com.example.ui.components.SGStatusPill
import com.example.ui.components.SumerGlassSpinner
import com.example.ui.theme.SumerTheme
import com.example.ui.theme.bidiLtr
import com.example.ui.theme.tabular
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryViewerOverlay(
    stories: List<Story>,
    initialStoryId: String,
    myUserId: String,
    storyViewers: List<StoryViewer> = emptyList(),
    storyViewersLoading: Boolean = false,
    onStoryViewed: (Story) -> Unit,
    onLoadViewers: (Story) -> Unit = {},
    onReactToStory: (Story, String) -> Unit = { _, _ -> },
    onReplyToStory: (Story, String) -> Unit = { _, _ -> },
    onDeleteStory: (Story) -> Unit = {},
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    val glass = SumerTheme.glass
    val startIndex = remember(initialStoryId, stories) {
        stories.indexOfFirst { it.id == initialStoryId }.coerceAtLeast(0)
    }
    var currentIndex by remember { mutableIntStateOf(startIndex) }
    var progress by remember { mutableFloatStateOf(0f) }
    var paused by remember { mutableStateOf(false) }
    var videoBuffering by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var showViewersSheet by remember { mutableStateOf(false) }
    var confirmDeleteStory by remember { mutableStateOf<Story?>(null) }
    var replyText by remember { mutableStateOf("") }
    var lastReactionFlash by remember { mutableStateOf<String?>(null) }

    val story = stories.getOrNull(currentIndex) ?: run {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val isOwner = myUserId.isNotBlank() && story.authorId == myUserId
    val durationMs = (story.durationSec.coerceIn(3, 30) * 1000L)
    val isTypingReply = !isOwner && replyText.isNotBlank()
    val overlayBlocking = paused || videoBuffering || showViewersSheet || confirmDeleteStory != null || isTypingReply

    LaunchedEffect(story.id) {
        progress = 0f
        replyText = ""
        lastReactionFlash = null
        confirmDeleteStory = null
        if (!isOwner) onStoryViewed(story)
        val stepMs = 80L
        val delta = stepMs.toFloat() / durationMs.toFloat()
        while (progress < 1f) {
            if (!overlayBlocking) {
                progress = (progress + delta).coerceAtMost(1f)
            }
            delay(stepMs)
        }
        if (currentIndex < stories.lastIndex) {
            currentIndex += 1
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(lastReactionFlash) {
        if (lastReactionFlash != null) {
            delay(900L)
            lastReactionFlash = null
        }
    }

    val quickReactions = remember { listOf("❤️", "🔥", "😂", "👏", "😮", "😢") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .imePadding(),
    ) {
        if (story.mediaType == MediaType.VIDEO) {
            Media3VideoPlayer(
                videoUrl = story.mediaUrl,
                aspectRatio = 9f / 16f,
                paused = overlayBlocking,
                externalMuted = muted,
                showMuteButton = false,
                onBufferingChanged = { videoBuffering = it },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AsyncImage(
                model = story.mediaUrl,
                contentDescription = story.caption.ifBlank { "Story" },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Top & Bottom Scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.66f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.78f),
                        )
                    )
                )
        )

        // Press-and-hold pause + tap prev/next navigation surface
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(currentIndex, stories.size) {
                    detectTapGestures(
                        onPress = {
                            paused = true
                            tryAwaitRelease()
                            paused = false
                        },
                        onTap = { offset ->
                            val third = size.width / 3f
                            when {
                                offset.x < third -> if (currentIndex > 0) currentIndex -= 1
                                offset.x > third * 2f -> if (currentIndex < stories.lastIndex) currentIndex += 1 else onDismiss()
                            }
                        },
                    )
                }
        )

        // Reaction flash feedback
        lastReactionFlash?.let { emoji ->
            Text(
                text = emoji,
                fontSize = 68.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(14.dp),
        ) {
            // Segmented progress bars
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                stories.forEachIndexed { idx, _ ->
                    val target = when {
                        idx < currentIndex -> 1f
                        idx == currentIndex -> progress
                        else -> 0f
                    }
                    val anim by animateFloatAsState(target, label = "story_prog")
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.8.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.3f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(anim)
                                .height(2.8.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidAvatar(story.author?.avatarUrl, story.author?.displayName ?: "S", size = 38.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    NameWithBadge(
                        name = story.author?.displayName ?: "SumerGram User",
                        isVerified = story.author?.isVerified == true,
                        verifiedStyle = story.author?.verifiedStyle,
                        verifiedColorKey = story.author?.verifiedColorKey,
                        isDeveloper = story.author?.isDeveloper == true,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        badgeSize = 14.dp,
                    )
                    Text(
                        text = bidiLtr("@${story.author?.username ?: "member"}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.74f),
                    )
                }
                if (paused || isTypingReply) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.48f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.story_paused_label), style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                }
                if (story.mediaType == MediaType.VIDEO) {
                    IconButton(onClick = { muted = !muted }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (muted) "Unmute" else "Mute",
                            tint = Color.White,
                        )
                    }
                }
                if (isOwner) {
                    IconButton(
                        onClick = { confirmDeleteStory = story },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.action_delete), tint = Color.White)
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close), tint = Color.White)
                }
            }

            Spacer(Modifier.weight(1f))

            if (story.caption.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.36f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = story.caption,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                    )
                }
            }

            if (isOwner) {
                // Strictly owner-only Viewers & Reactions pill (Telegram-style bottom sheet)
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                        .clickable {
                            onLoadViewers(story)
                            showViewersSheet = true
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.story_views_label, story.viewsCount),
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = Color.White,
                    )
                }
            } else {
                // Non-owner quick emoji reactions + reply input (never shows viewers list)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.32f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    quickReactions.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable {
                                    lastReactionFlash = emoji
                                    onReactToStory(story, emoji)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(emoji, fontSize = 21.sp)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        label = stringResource(R.string.story_reply_hint),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            val clean = replyText.trim()
                            if (clean.isNotEmpty()) {
                                onReplyToStory(story, clean)
                                replyText = ""
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (replyText.isNotBlank()) glass.accent else Color.White.copy(alpha = 0.22f)),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = stringResource(R.string.action_send), tint = Color.White)
                    }
                }
            }
        }
    }

    // Confirm delete owner's story
    confirmDeleteStory?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeleteStory = null },
            containerColor = glass.glassElevated.copy(alpha = 0.96f),
            title = { Text(stringResource(R.string.action_delete), color = glass.textPrimary) },
            text = { Text(stringResource(R.string.story_delete_confirm), color = glass.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteStory = null
                    onDeleteStory(target)
                    if (stories.size <= 1) {
                        onDismiss()
                    } else if (currentIndex >= stories.lastIndex) {
                        currentIndex = (currentIndex - 1).coerceAtLeast(0)
                    }
                }) {
                    Text(stringResource(R.string.action_delete), color = glass.destructive)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteStory = null }) {
                    Text(stringResource(R.string.action_cancel), color = glass.textSecondary)
                }
            },
        )
    }

    // Strictly owner-only Viewers & Reactions Modal Sheet
    if (showViewersSheet && isOwner) {
        val reactionsCount = remember(storyViewers) {
            storyViewers.count { !it.reaction.isNullOrBlank() }
        }
        ModalBottomSheet(
            onDismissRequest = { showViewersSheet = false },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.97f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, tint = glass.accent, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.story_viewers_title, storyViewers.size.coerceAtLeast(story.viewsCount)),
                            style = MaterialTheme.typography.titleLarge.tabular(),
                            color = glass.textPrimary,
                        )
                    }
                    if (reactionsCount > 0) {
                        SGStatusPill(text = "$reactionsCount", color = glass.accentSecondary)
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (storyViewersLoading) {
                    Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
                        SumerGlassSpinner(size = 28.dp)
                    }
                } else if (storyViewers.isEmpty()) {
                    Text(
                        text = stringResource(R.string.story_viewers_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(storyViewers, key = { it.viewerId }) { viewer ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LiquidAvatar(viewer.avatarUrl, viewer.displayName, size = 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    NameWithBadge(
                                        name = viewer.displayName,
                                        isVerified = viewer.isVerified,
                                        style = MaterialTheme.typography.titleSmall,
                                        badgeSize = 14.dp,
                                    )
                                    Text(
                                        text = bidiLtr("@${viewer.username}"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = glass.textSecondary,
                                    )
                                }
                                if (!viewer.reaction.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(glass.surfaceMuted.copy(alpha = 0.7f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Text(viewer.reaction, fontSize = 18.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
