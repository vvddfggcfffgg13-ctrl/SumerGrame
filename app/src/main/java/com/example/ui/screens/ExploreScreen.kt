package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.Channel
import com.example.domain.MediaType
import com.example.domain.Post
import com.example.domain.Profile
import com.example.media.Media3VideoPlayer
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.IOSBadgePill
import com.example.ui.components.IOSSearchBar
import com.example.ui.components.LiquidAvatar
import com.example.ui.components.NameWithBadge
import com.example.ui.components.RichSocialText
import com.example.ui.components.SpoilerMediaOverlay
import com.example.ui.components.SpoilerText
import com.example.ui.components.SumerGlassSpinner
import com.example.ui.components.SumerSegmentedControl
import com.example.ui.components.SumerTopHeader
import com.example.ui.components.glassSpecularRim
import com.example.ui.theme.SumerTheme
import com.example.ui.theme.bidiLtr

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    query: String,
    posts: List<Post>,
    people: List<Profile>,
    channels: List<Channel>,
    loading: Boolean,
    myUserId: String?,
    blockedIds: Set<String> = emptySet(),
    onQueryChange: (String) -> Unit,
    onToggleFollow: (Profile) -> Unit,
    onOpenUserProfile: (Profile) -> Unit = {},
    onMessageUser: (Profile) -> Unit,
    onCallUser: (Profile) -> Unit,
    onVideoCallUser: (Profile) -> Unit = onCallUser,
    onJoinChannel: (Channel) -> Unit,
    onOpenChannel: (Channel) -> Unit,
    onAutoLoad: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    contentBottomPadding: Dp = 100.dp,
) {
    if (onBack != null) BackHandler(onBack = onBack)
    val glass = SumerTheme.glass
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedPost by remember { mutableStateOf<Post?>(null) }
    val tabs = listOf(
        stringResource(R.string.explore_tab_people),
        stringResource(R.string.explore_tab_posts),
        stringResource(R.string.explore_tab_channels),
    )
    val hashtagSuggestions = remember { listOf("#sumergram", "#design", "#baghdad", "#tech", "#photography") }

    LaunchedEffect(Unit) {
        if (people.isEmpty() && posts.isEmpty() && channels.isEmpty() && query.isBlank()) {
            onAutoLoad()
        }
    }

    val filteredPosts = remember(posts, blockedIds) { posts.filterNot { it.authorId in blockedIds } }
    val filteredPeople = remember(people, blockedIds) { people.filterNot { it.id in blockedIds || it.isSuspended } }

    Column(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
        SumerTopHeader(
            title = stringResource(R.string.nav_explore),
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
        )

        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            IOSSearchBar(
                value = query,
                onValueChange = onQueryChange,
                placeholder = stringResource(R.string.explore_search_hint),
                testTag = "explore_search_input",
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(hashtagSuggestions) { tag ->
                    val active = query.equals(tag, ignoreCase = true)
                    FilterChip(
                        selected = active,
                        onClick = { onQueryChange(if (active) "" else tag) },
                        label = { Text(tag, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = glass.accent.copy(alpha = 0.2f),
                            selectedLabelColor = glass.accent,
                            containerColor = glass.glassFill.copy(alpha = 0.72f),
                            labelColor = glass.textSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = active,
                            borderColor = glass.glassBorder,
                            selectedBorderColor = glass.accent.copy(alpha = 0.55f),
                        ),
                        shape = CircleShape,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            SumerSegmentedControl(
                options = tabs,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                testTagPrefix = "explore_tab",
            )
        }

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                SumerGlassSpinner(size = 34.dp)
            }
        } else {
            when (selectedTab) {
                0 -> {
                    if (filteredPeople.isEmpty()) {
                        EmptyStateView(Icons.Outlined.Search, stringResource(R.string.explore_empty), "")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = contentBottomPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(filteredPeople, key = { it.id }) { person ->
                                GlassCard(
                                    onClick = { onOpenUserProfile(person) },
                                    contentPadding = PaddingValues(12.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        LiquidAvatar(person.avatarUrl, person.resolvedFullName, size = 46.dp, showOnlineDot = person.isOnline)
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            NameWithBadge(
                                                name = person.resolvedFullName,
                                                isVerified = person.isVerified,
                                                verifiedStyle = person.verifiedStyle,
                                                verifiedColorKey = person.verifiedColorKey,
                                                isDeveloper = person.isDeveloper,
                                                style = MaterialTheme.typography.titleSmall,
                                                badgeSize = 14.dp,
                                            )
                                            Text(
                                                text = bidiLtr("@${person.username}"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = glass.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (person.id != myUserId) {
                                            IconButton(onClick = { onMessageUser(person) }, modifier = Modifier.size(48.dp)) {
                                                Icon(
                                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                                    contentDescription = stringResource(R.string.profile_message),
                                                    tint = glass.accent,
                                                )
                                            }
                                            IconButton(onClick = { onCallUser(person) }, modifier = Modifier.size(48.dp)) {
                                                Icon(Icons.Rounded.Phone, contentDescription = stringResource(R.string.profile_call), tint = glass.online)
                                            }
                                            IconButton(onClick = { onVideoCallUser(person) }, modifier = Modifier.size(48.dp)) {
                                                Icon(Icons.Rounded.Videocam, contentDescription = stringResource(R.string.profile_video_call), tint = glass.accentSecondary)
                                            }
                                            GlassPrimaryButton(
                                                text = if (person.isFollowing) stringResource(R.string.action_following) else stringResource(R.string.action_follow),
                                                onClick = { onToggleFollow(person) },
                                                containerColor = if (person.isFollowing) glass.surfaceMuted else glass.accent,
                                                contentColor = if (person.isFollowing) glass.textPrimary else Color.White,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (filteredPosts.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Outlined.Search,
                            title = stringResource(R.string.explore_empty),
                            body = stringResource(R.string.explore_search_hint),
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = contentBottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(filteredPosts, key = { it.id }) { post ->
                                val urls = post.allMediaUrls
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(glass.glassFill.copy(alpha = 0.85f))
                                        .border(0.6.dp, glassSpecularRim(glass, subtle = true), RoundedCornerShape(12.dp))
                                        .clickable { selectedPost = post },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (post.isSpoiler) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                                            Icon(Icons.Rounded.VisibilityOff, contentDescription = stringResource(R.string.spoiler_badge_label), tint = glass.textSecondary, modifier = Modifier.size(22.dp))
                                            Spacer(Modifier.height(4.dp))
                                            Text(stringResource(R.string.spoiler_badge_label), style = MaterialTheme.typography.labelSmall, color = glass.textSecondary)
                                        }
                                    } else if (urls.isNotEmpty()) {
                                        AsyncImage(
                                            model = urls.first(),
                                            contentDescription = post.displayText,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        if (post.mediaType == MediaType.VIDEO) {
                                            Icon(
                                                imageVector = Icons.Outlined.PlayCircleOutline,
                                                contentDescription = "Video",
                                                tint = Color.White,
                                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp),
                                            )
                                        } else if (urls.size > 1) {
                                            Icon(
                                                imageVector = Icons.Outlined.Collections,
                                                contentDescription = "Carousel",
                                                tint = Color.White,
                                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp),
                                            )
                                        }
                                    } else {
                                        RichSocialText(
                                            text = post.displayText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = glass.textPrimary,
                                            modifier = Modifier.padding(10.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (channels.isEmpty()) {
                        EmptyStateView(Icons.Outlined.Groups, stringResource(R.string.explore_empty), "")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = contentBottomPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(channels, key = { it.id }) { channel ->
                                GlassCard(
                                    onClick = { if (channel.isMember || !channel.isPrivate) onOpenChannel(channel) },
                                    contentPadding = PaddingValues(14.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        LiquidAvatar(channel.avatarUrl, channel.name, size = 46.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(channel.name, style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                                                IOSBadgePill(
                                                    text = if (channel.isPrivate) stringResource(R.string.channel_private_badge) else stringResource(R.string.channel_public_badge),
                                                    color = if (channel.isPrivate) glass.warning else glass.online,
                                                    icon = if (channel.isPrivate) Icons.Rounded.Lock else Icons.Rounded.Public,
                                                )
                                            }
                                            val subtitle = buildString {
                                                if (channel.username.isNotBlank()) append("${bidiLtr("@${channel.username}")} · ")
                                                append(channel.description.ifBlank { "${channel.membersCount} members" })
                                            }
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = glass.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (!channel.isMember && !channel.isPrivate) {
                                            GlassPrimaryButton(
                                                text = stringResource(R.string.action_join),
                                                onClick = { onJoinChannel(channel) },
                                            )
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

    selectedPost?.let { post ->
        var modalRevealed by remember(post.id) { mutableStateOf(!post.isSpoiler) }
        ModalBottomSheet(
            onDismissRequest = { selectedPost = null },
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            post.author?.let {
                                selectedPost = null
                                onOpenUserProfile(it)
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LiquidAvatar(post.author?.avatarUrl, post.author?.resolvedFullName ?: "S", size = 38.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        NameWithBadge(
                            name = post.author?.resolvedFullName ?: post.ownerUsername.ifBlank { "SumerGram User" },
                            isVerified = post.author?.isVerified == true,
                            verifiedStyle = post.author?.verifiedStyle,
                            verifiedColorKey = post.author?.verifiedColorKey,
                            isDeveloper = post.author?.isDeveloper == true,
                            style = MaterialTheme.typography.titleSmall,
                            badgeSize = 14.dp,
                        )
                        Text(bidiLtr("@${post.author?.username ?: post.ownerUsername.ifBlank { "member" }}"), style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                    }
                }
                val previewUrl = post.allMediaUrls.firstOrNull()
                if (!previewUrl.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    SpoilerMediaOverlay(
                        isSpoiler = post.isSpoiler,
                        revealed = modalRevealed,
                        onReveal = { modalRevealed = true },
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)),
                    ) {
                        if (post.mediaType == MediaType.VIDEO) {
                            Media3VideoPlayer(videoUrl = previewUrl, aspectRatio = 4f / 5f)
                        } else {
                            AsyncImage(
                                model = previewUrl,
                                contentDescription = post.displayText,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().aspectRatio(4f / 5f).clip(RoundedCornerShape(16.dp)),
                            )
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
                        testTagPrefix = "explore_caption_spoiler_${post.id}",
                    )
                }
            }
        }
    }
}
