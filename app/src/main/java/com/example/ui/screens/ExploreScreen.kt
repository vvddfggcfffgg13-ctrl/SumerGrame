package com.example.ui.screens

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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.LiquidAvatar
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
    onQueryChange: (String) -> Unit,
    onToggleFollow: (Profile) -> Unit,
    onMessageUser: (Profile) -> Unit,
    onCallUser: (Profile) -> Unit,
    onJoinChannel: (Channel) -> Unit,
    onOpenChannel: (Channel) -> Unit,
    contentBottomPadding: Dp = 100.dp,
) {
    val glass = SumerTheme.glass
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedPost by remember { mutableStateOf<Post?>(null) }
    val tabs = listOf(
        stringResource(R.string.explore_tab_posts),
        stringResource(R.string.explore_tab_people),
        stringResource(R.string.explore_tab_channels),
    )

    Column(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
        SumerTopHeader(title = stringResource(R.string.nav_explore))

        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            GlassTextField(
                value = query,
                onValueChange = onQueryChange,
                label = stringResource(R.string.explore_search_hint),
                leadingIcon = Icons.Outlined.Search,
                testTag = "explore_search_input",
            )
            Spacer(Modifier.height(10.dp))
            SumerSegmentedControl(
                options = tabs,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                testTagPrefix = "explore_tab",
            )
        }

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                com.example.ui.components.SumerGlassSpinner(size = 34.dp)
            }
        } else {
            when (selectedTab) {
                0 -> {
                    if (posts.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Outlined.Search,
                            title = stringResource(R.string.explore_empty),
                            body = stringResource(R.string.explore_search_hint),
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = contentBottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(posts, key = { it.id }) { post ->
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(glass.glassFill.copy(alpha = 0.85f))
                                        .border(0.75.dp, glassSpecularRim(glass, subtle = true), RoundedCornerShape(16.dp))
                                        .clickable { selectedPost = post },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (!post.mediaUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = post.mediaUrl,
                                            contentDescription = post.content,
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
                                        }
                                    } else {
                                        Text(
                                            text = post.content,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = glass.textPrimary,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(10.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (people.isEmpty()) {
                        EmptyStateView(Icons.Outlined.Search, stringResource(R.string.explore_empty), "")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = contentBottomPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(people, key = { it.id }) { person ->
                                GlassCard(contentPadding = PaddingValues(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        LiquidAvatar(person.avatarUrl, person.displayName, size = 46.dp, showOnlineDot = person.isOnline)
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(person.displayName, style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                                            Text(bidiLtr("@${person.username}"), style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                                        }
                                        if (person.id != myUserId) {
                                            IconButton(onClick = { onMessageUser(person) }) {
                                                Icon(
                                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                                    contentDescription = stringResource(R.string.profile_message),
                                                    tint = glass.accent,
                                                )
                                            }
                                            IconButton(onClick = { onCallUser(person) }) {
                                                Icon(Icons.Rounded.Phone, contentDescription = stringResource(R.string.profile_call), tint = glass.online)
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
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(channel.name, style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                                                if (channel.isPrivate) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Icon(Icons.Rounded.Lock, contentDescription = "Private", tint = glass.textSecondary, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                            Text(
                                                text = channel.description.ifBlank { "${channel.membersCount} members" },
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
        ModalBottomSheet(
            onDismissRequest = { selectedPost = null },
            containerColor = glass.glassElevated.copy(alpha = 0.96f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiquidAvatar(post.author?.avatarUrl, post.author?.displayName ?: "S", size = 38.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(post.author?.displayName ?: "SumerGram User", style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                        Text(bidiLtr("@${post.author?.username ?: "member"}"), style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                    }
                }
                if (!post.mediaUrl.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    if (post.mediaType == MediaType.VIDEO) {
                        com.example.media.Media3VideoPlayer(videoUrl = post.mediaUrl, aspectRatio = 4f / 5f)
                    } else {
                        AsyncImage(
                            model = post.mediaUrl,
                            contentDescription = post.content,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 5f).clip(RoundedCornerShape(16.dp)),
                        )
                    }
                }
                if (post.content.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(post.content, style = MaterialTheme.typography.bodyLarge, color = glass.textPrimary)
                }
            }
        }
    }
}
