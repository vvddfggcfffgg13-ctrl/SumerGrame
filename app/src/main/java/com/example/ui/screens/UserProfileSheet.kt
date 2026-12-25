package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.Post
import com.example.domain.PrivacyScope
import com.example.domain.Profile
import com.example.ui.components.DeveloperBadge
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.LiquidAvatar
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.NameWithBadge
import com.example.ui.components.SGStatusPill
import com.example.ui.components.SumerTopHeader
import com.example.ui.components.glassSpecularRim
import com.example.ui.theme.SumerTheme
import com.example.ui.theme.bidiLtr
import com.example.ui.theme.tabular

/**
 * Full-screen other-user profile viewer in iOS Liquid Glass style.
 * Supports follow/unfollow, DM, voice/video calls, block/unblock, report, share, and viewing posts.
 */
@Composable
fun UserProfileOverlay(
    profile: Profile,
    posts: List<Post>,
    isOwnProfile: Boolean,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit,
    onMessage: (Profile) -> Unit,
    onVoiceCall: (Profile) -> Unit,
    onVideoCall: (Profile) -> Unit,
    onToggleBlock: (String) -> Unit,
    onReportUser: (String, String) -> Unit,
    onLikePost: (Post) -> Unit,
    onSavePost: (Post) -> Unit,
    onCommentPost: (Post) -> Unit,
    onReportPost: (String, String) -> Unit,
) {
    BackHandler { onBack() }
    val glass = SumerTheme.glass
    val context = LocalContext.current
    val shareViaLabel = stringResource(R.string.share_via_label)
    var menuOpen by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            SumerTopHeader(
                title = bidiLtr("@${profile.username}"),
                leading = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                    }
                },
                actions = {
                    IconButton(
                        modifier = Modifier.size(48.dp),
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "https://sumergram.app/@${profile.username}")
                            }
                            val chooser = Intent.createChooser(shareIntent, shareViaLabel).apply {
                                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(chooser) }
                        },
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.action_share), tint = glass.textPrimary)
                    }
                    if (!isOwnProfile) {
                        Box {
                            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Outlined.MoreHoriz, contentDescription = "Options", tint = glass.textPrimary)
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                containerColor = glass.glassElevated.copy(alpha = 0.96f),
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (profile.isBlocked) stringResource(R.string.action_unblock) else stringResource(R.string.action_block),
                                            color = glass.destructive,
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null, tint = glass.destructive) },
                                    onClick = { menuOpen = false; onToggleBlock(profile.id) },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_report), color = glass.textPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null, tint = glass.warning) },
                                    onClick = { menuOpen = false; showReportDialog = true },
                                )
                            }
                        }
                    }
                },
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                item {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (!profile.coverUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = profile.coverUrl,
                                contentDescription = "Cover image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(156.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(156.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, glass.canvas.copy(alpha = 0.55f))
                                        )
                                    )
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(142.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(glass.accent.copy(alpha = 0.22f), glass.surfaceMuted)
                                        )
                                    ),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .padding(start = 18.dp, top = 104.dp)
                                .clip(CircleShape)
                                .background(glass.canvas)
                                .border(1.2.dp, glassSpecularRim(glass), CircleShape)
                                .padding(4.dp),
                        ) {
                            LiquidAvatar(
                                imageUrl = profile.avatarUrl,
                                displayName = profile.resolvedFullName,
                                size = 84.dp,
                                showOnlineDot = profile.isOnline,
                            )
                        }
                    }

                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                        NameWithBadge(
                            name = profile.resolvedFullName,
                            isVerified = profile.isVerified,
                            verifiedStyle = profile.verifiedStyle,
                            verifiedColorKey = profile.verifiedColorKey,
                            isDeveloper = profile.isDeveloper,
                            style = MaterialTheme.typography.headlineSmall,
                            badgeSize = 20.dp,
                        )
                        Text(
                            text = bidiLtr("@${profile.username}"),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary,
                        )
                        if (profile.isDeveloper) {
                            Spacer(Modifier.height(4.dp))
                            DeveloperBadge()
                        }
                        if (profile.isSuspended) {
                            Spacer(Modifier.height(6.dp))
                            SGStatusPill(text = stringResource(R.string.user_suspended_badge), color = glass.destructive)
                        }
                        if (profile.bio.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(profile.bio, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                        }

                        Spacer(Modifier.height(14.dp))

                        GlassCard(
                            shape = RoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                ProfileMetric(stringResource(R.string.profile_posts), posts.size.coerceAtLeast(profile.postsCount))
                                ProfileMetric(stringResource(R.string.profile_followers), profile.followersCount)
                                ProfileMetric(stringResource(R.string.profile_following), profile.followingCount)
                            }
                        }

                        if (!isOwnProfile && !profile.isBlocked) {
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GlassPrimaryButton(
                                    text = if (profile.isFollowing) stringResource(R.string.action_following) else stringResource(R.string.action_follow),
                                    onClick = onToggleFollow,
                                    shape = CircleShape,
                                    containerColor = if (profile.isFollowing) glass.surfaceMuted else glass.accent,
                                    contentColor = if (profile.isFollowing) glass.textPrimary else Color.White,
                                    modifier = Modifier.weight(1f),
                                    testTag = "user_profile_follow",
                                )
                                GlassPrimaryButton(
                                    text = stringResource(R.string.profile_message),
                                    icon = Icons.Outlined.ChatBubbleOutline,
                                    onClick = { onMessage(profile) },
                                    shape = CircleShape,
                                    containerColor = glass.glassFill,
                                    contentColor = glass.textPrimary,
                                    modifier = Modifier.weight(1f),
                                    testTag = "user_profile_message",
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                GlassPrimaryButton(
                                    text = stringResource(R.string.profile_call),
                                    icon = Icons.Rounded.Phone,
                                    onClick = { onVoiceCall(profile) },
                                    shape = CircleShape,
                                    containerColor = glass.online.copy(alpha = 0.2f),
                                    contentColor = glass.online,
                                    modifier = Modifier.weight(1f),
                                )
                                GlassPrimaryButton(
                                    text = stringResource(R.string.call_video_label),
                                    icon = Icons.Rounded.Videocam,
                                    onClick = { onVideoCall(profile) },
                                    shape = CircleShape,
                                    containerColor = glass.accent.copy(alpha = 0.18f),
                                    contentColor = glass.accent,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (profile.privacyCalls != PrivacyScope.EVERYONE) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.call_blocked_privacy),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.textTertiary,
                                )
                            }
                        } else if (profile.isBlocked) {
                            Spacer(Modifier.height(14.dp))
                            GlassPrimaryButton(
                                text = stringResource(R.string.action_unblock),
                                icon = Icons.Rounded.Block,
                                shape = CircleShape,
                                containerColor = glass.surfaceMuted,
                                contentColor = glass.textPrimary,
                                onClick = { onToggleBlock(profile.id) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.profile_posts),
                                style = MaterialTheme.typography.titleMedium,
                                color = glass.textPrimary,
                            )
                            if (!profile.isBlocked && posts.isNotEmpty()) {
                                SGStatusPill(text = "${posts.size}", color = glass.accent)
                            }
                        }
                    }
                }

                if (profile.isBlocked) {
                    item {
                        EmptyStateView(
                            icon = Icons.Rounded.Block,
                            title = stringResource(R.string.blocked_profile_title),
                            body = stringResource(R.string.blocked_profile_body),
                        )
                    }
                } else if (posts.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Outlined.GridView,
                            title = stringResource(R.string.profile_posts),
                            body = stringResource(R.string.feed_empty_body),
                        )
                    }
                } else {
                    items(posts, key = { it.id }) { post ->
                        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            PostFeedCard(
                                post = post,
                                isOwnPost = isOwnProfile,
                                onLike = { onLikePost(post) },
                                onSave = { onSavePost(post) },
                                onComment = { onCommentPost(post) },
                                onReport = { onReportPost(post.id, "Reported from profile") },
                                onBlock = { onToggleBlock(post.authorId) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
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
                    onReportUser(profile.id, reason.ifBlank { "Account report" })
                    showReportDialog = false
                }) { Text(stringResource(R.string.action_report), color = glass.destructive) }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text(stringResource(R.string.action_cancel), color = glass.textSecondary) }
            },
        )
    }
}

@Composable
private fun ProfileMetric(label: String, count: Int) {
    val glass = SumerTheme.glass
    Column(
        modifier = Modifier.defaultMinSize(minWidth = 72.dp, minHeight = 48.dp).padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("$count", style = MaterialTheme.typography.titleLarge.tabular(), fontWeight = FontWeight.Bold, color = glass.textPrimary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = glass.textSecondary)
    }
}
