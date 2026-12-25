package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import android.content.Intent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.Comment
import com.example.domain.MediaType
import com.example.domain.Post
import com.example.domain.Profile
import com.example.domain.Story
import com.example.media.Media3VideoPlayer
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassShimmerBox
import com.example.ui.components.GlassTextField
import com.example.ui.components.LiquidAvatar
import com.example.ui.components.NameWithBadge
import com.example.ui.components.RichSocialText
import com.example.ui.components.SGStatusPill
import com.example.ui.components.SpoilerMediaOverlay
import com.example.ui.components.SpoilerText
import com.example.ui.components.SumerGlassSpinner
import com.example.ui.components.SumerTopHeader
import com.example.ui.theme.SumerTheme
import com.example.ui.theme.bidiLtr
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.FeedUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    feedState: FeedUiState,
    myProfile: Profile?,
    unreadNotificationsCount: Int,
    comments: List<Comment>,
    commentsLoading: Boolean,
    blockedIds: Set<String>,
    hiddenWords: List<String> = emptyList(),
    announcementBanner: String = "",
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenCreateStory: () -> Unit,
    onOpenStory: (Story) -> Unit,
    onOpenUserProfile: (Profile) -> Unit = {},
    onLikePost: (Post) -> Unit,
    onSavePost: (Post) -> Unit,
    onOpenComments: (Post) -> Unit,
    onAddComment: (String, String) -> Unit,
    onDeleteComment: (Comment) -> Unit = {},
    onBlockUser: (String) -> Unit,
    onReportPost: (String, String) -> Unit,
    onEditPost: (Post, String) -> Unit = { _, _ -> },
    onDeletePost: (Post) -> Unit = {},
    onTogglePinPost: (Post) -> Unit = {},
    onNavigateExplore: () -> Unit,
    externalCommentPost: Post? = null,
    onExternalCommentHandled: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    contentBottomPadding: Dp = 100.dp,
) {
    if (onBack != null) BackHandler(onBack = onBack)
    val glass = SumerTheme.glass
    val listState = rememberLazyListState()
    var commentSheetPost by remember { mutableStateOf<Post?>(null) }
    var reportTargetPost by remember { mutableStateOf<Post?>(null) }
    var editTargetPost by remember { mutableStateOf<Post?>(null) }

    LaunchedEffect(externalCommentPost?.id) {
        externalCommentPost?.let { post ->
            commentSheetPost = post
            onExternalCommentHandled()
        }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= (feedState.posts.size - 3).coerceAtLeast(1)
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && feedState.hasMore && !feedState.isLoading) {
            onLoadMore()
        }
    }

    val visiblePosts = remember(feedState.posts, blockedIds, hiddenWords) {
        feedState.posts
            .filterNot { it.authorId in blockedIds }
            .filterNot { post ->
                hiddenWords.isNotEmpty() && hiddenWords.any { w ->
                    w.isNotBlank() && post.content.contains(w, ignoreCase = true)
                }
            }
            .sortedByDescending { it.isPinned }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
        SumerTopHeader(
            title = stringResource(R.string.app_name),
            leading = if (onBack != null) {
                {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = glass.textPrimary,
                        )
                    }
                }
            } else null,
            actions = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenNotifications)
                        .testTag("home_notifications_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(glass.surfaceMuted.copy(alpha = if (glass.isDark) 0.72f else 0.8f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = stringResource(R.string.notifications_title),
                            tint = glass.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (unreadNotificationsCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 7.dp, end = 7.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(glass.destructive)
                                .border(1.5.dp, glass.canvas, CircleShape)
                        )
                    }
                }
            },
        )

        PullToRefreshBox(
            isRefreshing = feedState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = contentBottomPadding, start = 14.dp, end = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (announcementBanner.isNotBlank()) {
                    item(key = "announcement_banner") {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp),
                            elevated = true,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SGStatusPill(text = stringResource(R.string.announcement_label), color = glass.accent)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = announcementBanner,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.textPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                item(key = "stories_strip") {
                    StoriesStrip(
                        myProfile = myProfile,
                        stories = feedState.stories.filterNot { it.authorId in blockedIds },
                        onAddStory = onOpenCreateStory,
                        onOpenStory = onOpenStory,
                        modifier = Modifier.widthIn(max = 600.dp),
                    )
                }

                if (!feedState.error.isNullOrBlank()) {
                    item(key = "feed_error") {
                        ErrorStateBanner(
                            message = feedState.error,
                            onRetry = onRefresh,
                            modifier = Modifier.widthIn(max = 600.dp),
                        )
                    }
                }

                if (feedState.isLoading) {
                    items(3) {
                        GlassCard(modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GlassShimmerBox(Modifier.size(40.dp), CircleShape)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    GlassShimmerBox(Modifier.width(130.dp).height(14.dp))
                                    Spacer(Modifier.height(6.dp))
                                    GlassShimmerBox(Modifier.width(80.dp).height(10.dp))
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            GlassShimmerBox(Modifier.fillMaxWidth().height(210.dp))
                        }
                    }
                } else if (visiblePosts.isEmpty()) {
                    item(key = "feed_empty") {
                        EmptyStateView(
                            icon = Icons.Outlined.PhotoLibrary,
                            title = stringResource(R.string.feed_empty_title),
                            body = stringResource(R.string.feed_empty_body),
                            actionLabel = stringResource(R.string.nav_explore),
                            onAction = onNavigateExplore,
                        )
                    }
                } else {
                    items(visiblePosts, key = { it.id }) { post ->
                        PostFeedCard(
                            post = post,
                            isOwnPost = post.authorId == myProfile?.id,
                            onAuthorClick = { post.author?.let(onOpenUserProfile) },
                            onLike = { onLikePost(post) },
                            onSave = { onSavePost(post) },
                            onComment = {
                                commentSheetPost = post
                                onOpenComments(post)
                            },
                            onReport = { reportTargetPost = post },
                            onBlock = { onBlockUser(post.authorId) },
                            onEdit = { editTargetPost = post },
                            onDelete = { onDeletePost(post) },
                            onTogglePin = { onTogglePinPost(post) },
                            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp),
                        )
                    }
                }
            }
        }
    }

    commentSheetPost?.let { post ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var draft by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { commentSheetPost = null },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.97f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.comments_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = glass.textPrimary,
                )
                Spacer(Modifier.height(12.dp))
                if (commentsLoading) {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        SumerGlassSpinner(size = 30.dp)
                    }
                } else if (comments.isEmpty()) {
                    Text(
                        text = stringResource(R.string.comments_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    comments.take(40).forEach { c ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LiquidAvatar(
                                imageUrl = c.author?.avatarUrl,
                                displayName = c.author?.displayName ?: "U",
                                size = 34.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { c.author?.let { commentSheetPost = null; onOpenUserProfile(it) } },
                            ) {
                                NameWithBadge(
                                    name = c.author?.resolvedFullName ?: "User",
                                    isVerified = c.author?.isVerified == true,
                                    verifiedStyle = c.author?.verifiedStyle,
                                    verifiedColorKey = c.author?.verifiedColorKey,
                                    isDeveloper = c.author?.isDeveloper == true,
                                    style = MaterialTheme.typography.labelLarge,
                                    badgeSize = 13.dp,
                                )
                                RichSocialText(
                                    text = c.content,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary,
                                )
                            }
                            if (c.authorId == myProfile?.id || post.authorId == myProfile?.id || myProfile?.isDeveloper == true) {
                                IconButton(
                                    onClick = { onDeleteComment(c) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = glass.textTertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = stringResource(R.string.comments_placeholder),
                        modifier = Modifier.weight(1f),
                        testTag = "comment_input",
                    )
                    Spacer(Modifier.width(8.dp))
                    GlassPrimaryButton(
                        text = stringResource(R.string.action_send),
                        onClick = {
                            if (draft.isNotBlank()) {
                                onAddComment(post.id, draft)
                                draft = ""
                            }
                        },
                        testTag = "comment_send_button",
                    )
                }
            }
        }
    }

    reportTargetPost?.let { post ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reportTargetPost = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.96f),
            title = { Text(stringResource(R.string.report_title), color = glass.textPrimary) },
            text = {
                GlassTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = stringResource(R.string.report_hint),
                    singleLine = false,
                    maxLines = 4,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onReportPost(post.id, reason.ifBlank { "Inappropriate content" })
                    reportTargetPost = null
                }) {
                    Text(stringResource(R.string.action_report), color = glass.destructive)
                }
            },
            dismissButton = {
                TextButton(onClick = { reportTargetPost = null }) {
                    Text(stringResource(R.string.action_cancel), color = glass.textSecondary)
                }
            },
        )
    }

    editTargetPost?.let { post ->
        var editedText by remember(post.id) { mutableStateOf(post.displayText) }
        AlertDialog(
            onDismissRequest = { editTargetPost = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.96f),
            title = { Text(stringResource(R.string.action_edit), color = glass.textPrimary) },
            text = {
                GlassTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    label = stringResource(R.string.create_caption_hint),
                    singleLine = false,
                    maxLines = 6,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (editedText.isNotBlank()) onEditPost(post, editedText)
                    editTargetPost = null
                }) {
                    Text(stringResource(R.string.profile_save_changes), color = glass.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { editTargetPost = null }) {
                    Text(stringResource(R.string.action_cancel), color = glass.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun StoriesStrip(
    myProfile: Profile?,
    stories: List<Story>,
    onAddStory: () -> Unit,
    onOpenStory: (Story) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = SumerTheme.glass
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "add_story") {
            Column(
                modifier = Modifier
                    .width(72.dp)
                    .clickable(onClick = onAddStory)
                    .testTag("story_add_button"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    LiquidAvatar(
                        imageUrl = myProfile?.avatarUrl,
                        displayName = myProfile?.displayName ?: "S",
                        size = 64.dp,
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(glass.accent)
                            .border(2.dp, glass.canvas, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.stories_your_story),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        items(stories, key = { it.id }) { story ->
            Column(
                modifier = Modifier
                    .width(72.dp)
                    .clickable { onOpenStory(story) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LiquidAvatar(
                    imageUrl = story.author?.avatarUrl ?: story.mediaUrl,
                    displayName = story.author?.displayName ?: "Story",
                    size = 64.dp,
                    hasStoryRing = true,
                    storySeen = story.isViewed,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = story.author?.username ?: "user",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (story.isViewed) glass.textTertiary else glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun PostFeedCard(
    post: Post,
    onLike: () -> Unit,
    onSave: () -> Unit,
    onComment: () -> Unit,
    onReport: () -> Unit,
    onBlock: () -> Unit,
    modifier: Modifier = Modifier,
    isOwnPost: Boolean = false,
    onAuthorClick: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
) {
    val glass = SumerTheme.glass
    val context = LocalContext.current
    val shareViaLabel = stringResource(R.string.share_via_label)
    var menuExpanded by remember { mutableStateOf(false) }
    var spoilerRevealed by remember(post.id) { mutableStateOf(!post.isSpoiler) }
    val likeScale by animateFloatAsState(
        targetValue = if (post.isLiked && !SumerTheme.reduceMotion) 1.18f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "like_scale",
    )
    val mediaList = remember(post.id, post.mediaUrl, post.mediaUrls) { post.allMediaUrls }
    val targetRatio = if (post.aspectRatio in 0.5f..2.2f) post.aspectRatio else 4f / 5f

    GlassCard(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp),
    ) {
        if (post.isPinned) {
            Row(
                modifier = Modifier.padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PushPin, contentDescription = null, tint = glass.accent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.post_pinned_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .then(if (onAuthorClick != null) Modifier.clickable(onClick = onAuthorClick) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidAvatar(
                    imageUrl = post.author?.avatarUrl,
                    displayName = post.author?.displayName ?: "User",
                    size = 40.dp,
                    showOnlineDot = post.author?.isOnline == true,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    NameWithBadge(
                        name = post.author?.resolvedFullName ?: post.ownerUsername.ifBlank { "SumerGram User" },
                        isVerified = post.author?.isVerified == true,
                        verifiedStyle = post.author?.verifiedStyle,
                        verifiedColorKey = post.author?.verifiedColorKey,
                        isDeveloper = post.author?.isDeveloper == true,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        badgeSize = 15.dp,
                    )
                    Text(
                        text = bidiLtr("@${post.author?.username?.ifBlank { post.ownerUsername } ?: post.ownerUsername.ifBlank { "member" }}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                    )
                }
            }
            Box {
                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.MoreHoriz, contentDescription = "More options", tint = glass.textSecondary)
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = glass.glassElevated.copy(alpha = 0.96f),
                ) {
                    if (isOwnPost) {
                        if (onTogglePin != null) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (post.isPinned) stringResource(R.string.post_unpin_label) else stringResource(R.string.post_pin_label),
                                        color = glass.textPrimary,
                                    )
                                },
                                onClick = { menuExpanded = false; onTogglePin() },
                            )
                        }
                        if (onEdit != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_edit), color = glass.textPrimary) },
                                onClick = { menuExpanded = false; onEdit() },
                            )
                        }
                        if (onDelete != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_delete), color = glass.destructive) },
                                onClick = { menuExpanded = false; onDelete() },
                            )
                        }
                    } else {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_report), color = glass.textPrimary) },
                            onClick = { menuExpanded = false; onReport() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_block), color = glass.destructive) },
                            onClick = { menuExpanded = false; onBlock() },
                        )
                    }
                }
            }
        }

        if (mediaList.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            SpoilerMediaOverlay(
                isSpoiler = post.isSpoiler,
                revealed = spoilerRevealed,
                onReveal = { spoilerRevealed = true },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)),
            ) {
                if (post.mediaType == MediaType.VIDEO) {
                    Media3VideoPlayer(videoUrl = mediaList.first(), aspectRatio = targetRatio)
                } else if (mediaList.size == 1) {
                    AsyncImage(
                        model = mediaList.first(),
                        contentDescription = post.displayText.ifBlank { "Post image" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(targetRatio)
                            .clip(RoundedCornerShape(18.dp))
                            .background(glass.canvas),
                    )
                } else {
                    val pagerState = rememberPagerState(pageCount = { mediaList.size })
                    Box(modifier = Modifier.fillMaxWidth()) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(targetRatio)
                                .clip(RoundedCornerShape(18.dp)),
                        ) { page ->
                            AsyncImage(
                                model = mediaList[page],
                                contentDescription = "Post image ${page + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().background(glass.canvas),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f))
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "${pagerState.currentPage + 1}/${mediaList.size}",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = Color.White,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.35f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            repeat(mediaList.size) { idx ->
                                val selected = pagerState.currentPage == idx
                                Box(
                                    modifier = Modifier
                                        .size(if (selected) 7.dp else 5.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) Color.White else Color.White.copy(alpha = 0.45f)),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (post.displayText.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            SpoilerText(
                text = post.displayText,
                forceSpoiler = post.isSpoiler,
                highlightSocialTokens = true,
                style = MaterialTheme.typography.bodyLarge,
                textColor = glass.textPrimary,
                accentColor = glass.accentSecondary,
                testTagPrefix = "post_caption_spoiler_${post.id}",
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val haptics = LocalHapticFeedback.current
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onLike()
                },
                modifier = Modifier.size(48.dp).scale(likeScale).testTag("post_like_${post.id}"),
            ) {
                Icon(
                    imageVector = if (post.isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = stringResource(R.string.action_like),
                    tint = if (post.isLiked) glass.destructive else glass.textPrimary,
                )
            }
            if (post.likesCount > 0) {
                Text("${post.likesCount}", style = MaterialTheme.typography.labelMedium.tabular(), color = glass.textSecondary)
                Spacer(Modifier.width(4.dp))
            }
            IconButton(onClick = onComment, modifier = Modifier.size(48.dp).testTag("post_comment_${post.id}")) {
                Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = stringResource(R.string.action_comment),
                    tint = glass.textPrimary,
                )
            }
            if (post.commentsCount > 0) {
                Text("${post.commentsCount}", style = MaterialTheme.typography.labelMedium.tabular(), color = glass.textSecondary)
                Spacer(Modifier.width(4.dp))
            }
            IconButton(
                modifier = Modifier.size(48.dp),
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, post.content.ifBlank { post.mediaUrl ?: "SumerGram post" })
                    }
                    val chooser = Intent.createChooser(shareIntent, shareViaLabel).apply {
                        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(chooser) }
                },
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = stringResource(R.string.action_share),
                    tint = glass.textPrimary,
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onSave, modifier = Modifier.size(48.dp).testTag("post_save_${post.id}")) {
                Icon(
                    imageVector = if (post.isSaved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = stringResource(R.string.action_save),
                    tint = if (post.isSaved) glass.accent else glass.textPrimary,
                )
            }
        }
    }
}
