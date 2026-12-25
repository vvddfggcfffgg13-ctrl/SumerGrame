package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WifiCalling3
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.UserPreferences
import com.example.domain.AppNotification
import com.example.domain.MediaQuality
import com.example.domain.Post
import com.example.domain.PrivacyScope
import com.example.domain.Profile
import com.example.domain.SavedAccountMeta
import com.example.domain.StoryPrivacy
import com.example.ui.components.DeveloperBadge
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.IOSHairlineDivider
import com.example.ui.components.IOSSettingsGroup
import com.example.ui.components.IOSSettingsRow
import com.example.ui.components.IOSSettingsSectionHeader
import com.example.ui.components.IOSSwitch
import com.example.ui.components.LiquidAvatar
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.NameWithBadge
import com.example.ui.components.SumerSegmentedControl
import com.example.ui.components.SumerTopHeader
import com.example.ui.studio.MediaStudioScreen
import com.example.ui.studio.StudioMode
import com.example.ui.theme.SGColors
import com.example.ui.theme.SumerTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.bidiLtr
import com.example.ui.theme.tabular
import java.util.Locale

private val IosAccentBlue = Color(0xFF0A84FF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    profile: Profile?,
    myPosts: List<Post>,
    savedPosts: List<Post>,
    followList: List<Profile>,
    isRefreshing: Boolean = false,
    onRefreshProfile: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenVerification: () -> Unit = {},
    onOpenAdminDashboard: () -> Unit = {},
    onLoadFollowers: () -> Unit,
    onLoadFollowing: () -> Unit,
    onUpdateProfile: (String, String, String, Uri?, Uri?, (Boolean, String?) -> Unit) -> Unit,
    onUpdateProfileNames: ((String, String, String, String, Uri?, Uri?, (Boolean, String?) -> Unit) -> Unit)? = null,
    onLikePost: (Post) -> Unit,
    onSavePost: (Post) -> Unit,
    onCommentPost: (Post) -> Unit,
    onReportPost: (Post) -> Unit,
    onBlockUser: (String) -> Unit,
    onEditPost: (Post, String) -> Unit = { _, _ -> },
    onDeletePost: (Post) -> Unit = {},
    onTogglePinPost: (Post) -> Unit = {},
    onShowMessage: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    contentBottomPadding: Dp = 104.dp,
) {
    if (onBack != null) BackHandler(onBack = onBack)
    val glass = SumerTheme.glass
    var tab by remember { mutableIntStateOf(0) } // 0=Posts, 1=Media, 2=Saved
    var showEditSheet by remember { mutableStateOf(false) }
    var activeStudioMode by remember { mutableStateOf<StudioMode?>(null) }
    var pendingAvatarUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCoverUri by remember { mutableStateOf<Uri?>(null) }
    var followSheetTitle by remember { mutableStateOf<String?>(null) }
    var editTargetPost by remember { mutableStateOf<Post?>(null) }

    activeStudioMode?.let { sMode ->
        MediaStudioScreen(
            mode = sMode,
            onDismiss = { activeStudioMode = null },
            onConfirm = { result ->
                val uri = result.items.firstOrNull()?.activeUri
                if (sMode == StudioMode.AVATAR) pendingAvatarUri = uri
                else if (sMode == StudioMode.COVER) pendingCoverUri = uri
                activeStudioMode = null
            },
        )
        return
    }

    val mediaPosts = remember(myPosts) { myPosts.filter { it.allMediaUrls.isNotEmpty() } }

    Column(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
        SumerTopHeader(
            title = profile?.username?.let { bidiLtr("@$it") } ?: stringResource(R.string.nav_profile),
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
                if (profile?.isDeveloper == true) {
                    IconButton(onClick = onOpenAdminDashboard, modifier = Modifier.size(48.dp).testTag("profile_admin_button")) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = stringResource(R.string.admin_dashboard_title), tint = IosAccentBlue)
                    }
                }
                IconButton(onClick = onOpenNotifications, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.Notifications, contentDescription = stringResource(R.string.notifications_title), tint = glass.textPrimary)
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp).testTag("profile_settings_button")) {
                    Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings_title), tint = glass.textPrimary)
                }
            },
        )

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefreshProfile,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = contentBottomPadding),
                modifier = Modifier.fillMaxSize(),
            ) {
                item {
                    val coverUrl = profile?.coverUrl
                    if (!coverUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = coverUrl,
                            contentDescription = "Cover image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(128.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            IosAccentBlue.copy(alpha = if (glass.isDark) 0.24f else 0.14f),
                                            glass.accentSecondary.copy(alpha = if (glass.isDark) 0.16f else 0.10f),
                                            glass.surfaceMuted.copy(alpha = if (glass.isDark) 0.62f else 0.72f),
                                        )
                                    )
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(0.6.dp)
                                    .background(glass.hairline),
                            )
                        }
                    }

                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                        val followersTitle = stringResource(R.string.profile_followers)
                        val followingTitle = stringResource(R.string.profile_following)

                        // Instagram-style header row: avatar + posts + followers + following
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(glass.canvas)
                                    .padding(3.dp),
                            ) {
                                LiquidAvatar(profile?.avatarUrl, profile?.displayName ?: "S", size = 82.dp)
                            }
                            Spacer(Modifier.width(16.dp))
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                StatColumn(stringResource(R.string.profile_posts), myPosts.size)
                                StatColumn(followersTitle, profile?.followersCount ?: 0) {
                                    onLoadFollowers()
                                    followSheetTitle = followersTitle
                                }
                                StatColumn(followingTitle, profile?.followingCount ?: 0) {
                                    onLoadFollowing()
                                    followSheetTitle = followingTitle
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                NameWithBadge(
                                    name = profile?.resolvedFullName ?: "SumerGram Member",
                                    isVerified = profile?.isVerified == true,
                                    verifiedStyle = profile?.verifiedStyle,
                                    verifiedColorKey = profile?.verifiedColorKey,
                                    isDeveloper = profile?.isDeveloper == true,
                                    style = MaterialTheme.typography.titleLarge,
                                    badgeSize = 19.dp,
                                )
                                Text(
                                    text = bidiLtr("@${profile?.username ?: "member"}"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.textSecondary,
                                )
                                if (profile?.isDeveloper == true) {
                                    Spacer(Modifier.height(4.dp))
                                    DeveloperBadge()
                                }
                            }
                            GlassPrimaryButton(
                                text = stringResource(R.string.profile_edit),
                                onClick = { showEditSheet = true },
                                testTag = "profile_edit_button",
                            )
                        }

                        val bioText = profile?.bio
                        if (!bioText.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(bioText, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(CircleShape)
                                    .background(IosAccentBlue.copy(alpha = 0.14f))
                                    .border(0.75.dp, IosAccentBlue.copy(alpha = 0.35f), CircleShape)
                                    .clickable(onClick = onOpenVerification)
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("profile_verification_button"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Verified, contentDescription = null, tint = IosAccentBlue, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (profile?.isVerified == true) stringResource(R.string.verification_verified_label) else stringResource(R.string.verification_request_cta),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = IosAccentBlue,
                                )
                            }
                            if (profile?.isDeveloper == true) {
                                Row(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clip(CircleShape)
                                        .background(glass.accent.copy(alpha = 0.14f))
                                        .border(0.75.dp, glass.accent.copy(alpha = 0.35f), CircleShape)
                                        .clickable(onClick = onOpenAdminDashboard)
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = glass.accent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.admin_open_console),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = glass.accent,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        SumerSegmentedControl(
                            options = listOf(
                                stringResource(R.string.profile_posts),
                                stringResource(R.string.profile_media),
                                stringResource(R.string.profile_saved),
                            ),
                            icons = listOf(Icons.Outlined.GridView, Icons.Outlined.PhotoLibrary, Icons.Outlined.BookmarkBorder),
                            selectedIndex = tab,
                            onSelect = { tab = it },
                            testTagPrefix = "profile_tab",
                        )
                    }
                }

                val itemsList = when (tab) {
                    0 -> myPosts
                    1 -> mediaPosts
                    else -> savedPosts
                }
                if (itemsList.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = when (tab) {
                                0 -> Icons.Outlined.GridView
                                1 -> Icons.Outlined.PhotoLibrary
                                else -> Icons.Outlined.BookmarkBorder
                            },
                            title = when (tab) {
                                0 -> stringResource(R.string.profile_posts)
                                1 -> stringResource(R.string.profile_media)
                                else -> stringResource(R.string.profile_saved)
                            },
                            body = stringResource(R.string.feed_empty_body),
                        )
                    }
                } else {
                    items(itemsList, key = { it.id }) { post ->
                        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            PostFeedCard(
                                post = post,
                                isOwnPost = post.authorId == profile?.id,
                                onLike = { onLikePost(post) },
                                onSave = { onSavePost(post) },
                                onComment = { onCommentPost(post) },
                                onReport = { onReportPost(post) },
                                onBlock = { onBlockUser(post.authorId) },
                                onEdit = { editTargetPost = post },
                                onDelete = { onDeletePost(post) },
                                onTogglePin = { onTogglePinPost(post) },
                            )
                        }
                    }
                }
            }
        }
    }

    editTargetPost?.let { post ->
        var editedText by remember(post.id) { mutableStateOf(post.content) }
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
                    maxLines = 5,
                    testTag = "profile_edit_post_input",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = editedText.trim()
                    if (trimmed.isNotEmpty()) { onEditPost(post, trimmed); editTargetPost = null }
                }) { Text(stringResource(R.string.profile_save_changes), color = glass.accent) }
            },
            dismissButton = {
                TextButton(onClick = { editTargetPost = null }) { Text(stringResource(R.string.action_cancel), color = glass.textSecondary) }
            },
        )
    }

    if (showEditSheet && profile != null) {
        val initialFirst = remember(profile.id, profile.firstName, profile.displayName) {
            profile.firstName.ifBlank { profile.displayName.substringBefore(" ") }
        }
        val initialLast = remember(profile.id, profile.lastName, profile.displayName) {
            profile.lastName.ifBlank {
                if (profile.displayName.contains(" ")) profile.displayName.substringAfter(" ") else ""
            }
        }
        var firstName by remember { mutableStateOf(initialFirst) }
        var lastName by remember { mutableStateOf(initialLast) }
        var username by remember { mutableStateOf(profile.username) }
        var bio by remember { mutableStateOf(profile.bio) }
        var saving by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { showEditSheet = false },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.97f),
        ) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.profile_edit), style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = { activeStudioMode = StudioMode.AVATAR }) {
                        Text(if (pendingAvatarUri != null) "Avatar ready ✓" else stringResource(R.string.profile_change_avatar), color = glass.accent)
                    }
                    TextButton(onClick = { activeStudioMode = StudioMode.COVER }) {
                        Text(if (pendingCoverUri != null) "Cover ready ✓" else stringResource(R.string.profile_change_cover), color = glass.accent)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassTextField(firstName, { firstName = it }, stringResource(R.string.profile_first_name), modifier = Modifier.weight(1f))
                    GlassTextField(lastName, { lastName = it }, stringResource(R.string.profile_last_name), modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                GlassTextField(username, { username = it }, stringResource(R.string.auth_username))
                Spacer(Modifier.height(10.dp))
                GlassTextField(bio, { bio = it }, stringResource(R.string.profile_bio), singleLine = false, maxLines = 4)
                Spacer(Modifier.height(16.dp))
                GlassPrimaryButton(
                    text = stringResource(R.string.profile_save_changes),
                    loading = saving,
                    onClick = {
                        saving = true
                        val finish: (Boolean, String?) -> Unit = { ok, err ->
                            saving = false
                            if (ok) {
                                pendingAvatarUri = null
                                pendingCoverUri = null
                                showEditSheet = false
                            } else {
                                onShowMessage(err ?: "Update failed.")
                            }
                        }
                        if (onUpdateProfileNames != null) {
                            onUpdateProfileNames(firstName, lastName, username, bio, pendingAvatarUri, pendingCoverUri, finish)
                        } else {
                            val combined = listOf(firstName.trim(), lastName.trim()).filter { it.isNotEmpty() }.joinToString(" ")
                            onUpdateProfile(combined, username, bio, pendingAvatarUri, pendingCoverUri, finish)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    followSheetTitle?.let { title ->
        ModalBottomSheet(
            onDismissRequest = { followSheetTitle = null },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.97f),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                Spacer(Modifier.height(10.dp))
                if (followList.isEmpty()) {
                    Text("No accounts yet.", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                } else {
                    followList.forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            LiquidAvatar(p.avatarUrl, p.resolvedFullName, size = 40.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                NameWithBadge(
                                    name = p.resolvedFullName,
                                    isVerified = p.isVerified,
                                    verifiedStyle = p.verifiedStyle,
                                    verifiedColorKey = p.verifiedColorKey,
                                    isDeveloper = p.isDeveloper,
                                    badgeSize = 14.dp,
                                )
                                Text(bidiLtr("@${p.username}"), style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }
    }
}

private fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000f)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000f)
    else -> count.toString()
}

@Composable
private fun StatColumn(label: String, count: Int, onClick: (() -> Unit)? = null) {
    val glass = SumerTheme.glass
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = bidiLtr(formatCompactCount(count)),
            style = MaterialTheme.typography.titleMedium.tabular(),
            fontWeight = FontWeight.Bold,
            color = glass.textPrimary,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = glass.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun NotificationsOverlay(
    notifications: List<AppNotification>,
    onMarkAllRead: () -> Unit,
    onNotificationClick: (AppNotification) -> Unit = {},
    onClose: () -> Unit,
) {
    BackHandler { onClose() }
    val glass = SumerTheme.glass
    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
        SumerTopHeader(
            title = stringResource(R.string.notifications_title),
            leading = {
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                }
            },
            actions = {
                if (notifications.isNotEmpty()) {
                    TextButton(onClick = onMarkAllRead) {
                        Text(stringResource(R.string.notifications_mark_read), color = glass.accent)
                    }
                }
            },
        )
        if (notifications.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.Notifications,
                title = stringResource(R.string.notifications_title),
                body = stringResource(R.string.notifications_empty),
            )
        } else {
            val unreadList = remember(notifications) { notifications.filterNot { it.isRead } }
            val readList = remember(notifications) { notifications.filter { it.isRead } }
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (unreadList.isNotEmpty()) {
                    item(key = "notif_group_new") {
                        Column {
                            IOSSettingsSectionHeader(stringResource(R.string.notifications_group_new))
                            IOSSettingsGroup(elevated = true) {
                                unreadList.forEachIndexed { idx, n ->
                                    NotificationRow(n = n, onClick = { onNotificationClick(n) })
                                    if (idx < unreadList.lastIndex) IOSHairlineDivider(indented = true)
                                }
                            }
                        }
                    }
                }
                if (readList.isNotEmpty()) {
                    item(key = "notif_group_earlier") {
                        Column {
                            IOSSettingsSectionHeader(stringResource(R.string.notifications_group_earlier))
                            IOSSettingsGroup {
                                readList.forEachIndexed { idx, n ->
                                    NotificationRow(n = n, onClick = { onNotificationClick(n) })
                                    if (idx < readList.lastIndex) IOSHairlineDivider(indented = true)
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

@Composable
private fun NotificationRow(n: AppNotification, onClick: () -> Unit) {
    val glass = SumerTheme.glass
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .background(if (!n.isRead) glass.accent.copy(alpha = 0.06f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiquidAvatar(n.actor?.avatarUrl, n.actor?.displayName ?: n.title, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            NameWithBadge(
                name = n.title,
                isVerified = n.actor?.isVerified == true,
                verifiedStyle = n.actor?.verifiedStyle,
                verifiedColorKey = n.actor?.verifiedColorKey,
                isDeveloper = n.actor?.isDeveloper == true,
                badgeSize = 13.dp,
            )
            Text(
                text = n.body,
                style = MaterialTheme.typography.bodySmall,
                color = glass.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!n.isRead) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(8.dp).clip(CircleShape).background(glass.accent))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    currentUserId: String?,
    profile: Profile? = null,
    unreadNotificationsCount: Int = 0,
    showBackButton: Boolean = true,
    contentBottomPadding: Dp = 24.dp,
    savedAccounts: List<SavedAccountMeta> = emptyList(),
    blockedProfiles: List<Profile> = emptyList(),
    blockedCount: Int,
    cacheSizeFormatted: String = "0 B",
    isDeveloper: Boolean = false,
    onBack: () -> Unit,
    onOpenProfile: (() -> Unit)? = null,
    onOpenNotifications: (() -> Unit)? = null,
    onOpenVerification: (() -> Unit)? = null,
    onOpenAdminDashboard: () -> Unit = {},
    onSetTheme: (ThemeMode) -> Unit,
    onSetLanguage: (String) -> Unit,
    onSetFontScale: (Float) -> Unit = {},
    onSetReduceMotion: (Boolean) -> Unit = {},
    onSetReduceTransparency: (Boolean) -> Unit = {},
    onSetAppLock: (Boolean) -> Unit = {},
    onSetPrivate: (Boolean) -> Unit,
    onSetReadReceipts: (Boolean) -> Unit,
    onSetOnlineStatus: (Boolean) -> Unit,
    onSetShowLastSeen: (Boolean) -> Unit = {},
    onSetAllowMessagesFrom: (PrivacyScope) -> Unit = {},
    onSetDefaultStoryPrivacy: (StoryPrivacy) -> Unit = {},
    onSetAllowCommentsFrom: (PrivacyScope) -> Unit = {},
    onSetPrivacyCalls: (PrivacyScope) -> Unit = {},
    onSetHiddenWords: (String) -> Unit = {},
    onSetNotifyCategory: (String, Boolean) -> Unit = { _, _ -> },
    onSetMediaQuality: (MediaQuality) -> Unit = {},
    onClearCache: () -> Unit = {},
    onUnblockUser: (String) -> Unit = {},
    onAddAccount: () -> Unit = {},
    onSwitchAccount: (String) -> Unit = {},
    onRemoveAccount: (String) -> Unit = {},
    onChangeEmail: (String, (Boolean, String?) -> Unit) -> Unit = { _, _ -> },
    onChangePassword: (String, (Boolean, String?) -> Unit) -> Unit = { _, _ -> },
    onSignOutOtherDevices: ((Boolean, String?) -> Unit) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onSignOut: () -> Unit,
) {
    BackHandler(enabled = showBackButton) { onBack() }
    val glass = SumerTheme.glass
    var showBlockedSheet by remember { mutableStateOf(false) }
    var showChangeEmailDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var hiddenWordsDraft by remember(preferences.hiddenWords) { mutableStateOf(preferences.hiddenWords.joinToString(", ")) }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
        SumerTopHeader(
            title = stringResource(R.string.settings_title),
            leading = if (showBackButton) {
                {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                    }
                }
            } else null,
            actions = if (onOpenNotifications != null) {
                {
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.size(48.dp).testTag("settings_notifications_button"),
                    ) {
                        Box {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = stringResource(R.string.notifications_title),
                                tint = glass.textPrimary,
                            )
                            if (unreadNotificationsCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(glass.destructive)
                                        .border(1.dp, glass.canvas, CircleShape),
                                )
                            }
                        }
                    }
                }
            } else null,
        )
        LazyColumn(
            modifier = if (showBackButton) Modifier.windowInsetsPadding(WindowInsets.navigationBars) else Modifier,
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = contentBottomPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (profile != null && onOpenProfile != null) {
                item(key = "settings_profile_card") {
                    IOSSettingsGroup(elevated = true) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenProfile)
                                .testTag("settings_open_profile_card")
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LiquidAvatar(
                                imageUrl = profile.avatarUrl,
                                displayName = profile.resolvedFullName,
                                size = 58.dp,
                                showOnlineDot = profile.isOnline,
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                NameWithBadge(
                                    name = profile.resolvedFullName,
                                    isVerified = profile.isVerified,
                                    verifiedStyle = profile.verifiedStyle,
                                    verifiedColorKey = profile.verifiedColorKey,
                                    isDeveloper = profile.isDeveloper,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    badgeSize = 15.dp,
                                )
                                Text(
                                    text = bidiLtr("@${profile.username}"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.settings_open_profile),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.accent,
                                    maxLines = 1,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = glass.textTertiary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (onOpenVerification != null) {
                            IOSHairlineDivider(indented = true)
                            IOSSettingsRow(
                                title = stringResource(R.string.verification_title),
                                subtitle = if (profile.isVerified) stringResource(R.string.verification_verified_label) else stringResource(R.string.verification_request_cta),
                                icon = Icons.Rounded.Verified,
                                iconBackground = IosAccentBlue,
                                showChevron = true,
                                onClick = onOpenVerification,
                            )
                        }
                    }
                }
            }
            if (isDeveloper) {
                item {
                    IOSSettingsGroup(elevated = true) {
                        IOSSettingsRow(
                            title = stringResource(R.string.admin_dashboard_title),
                            subtitle = stringResource(R.string.admin_role_badge),
                            icon = Icons.Rounded.AdminPanelSettings,
                            iconBackground = SGColors.SubtlePurple,
                            showChevron = true,
                            onClick = onOpenAdminDashboard,
                        )
                    }
                }
            }

            item {
                GlassCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.settings_accounts), style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        TextButton(onClick = onAddAccount) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = glass.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.settings_add_account), color = glass.accent)
                        }
                    }
                    savedAccounts.forEach { acc ->
                        val isCurrent = acc.userId == currentUserId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable { if (!isCurrent) onSwitchAccount(acc.userId) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LiquidAvatar(acc.avatarUrl, acc.displayName.ifBlank { acc.email }, size = 36.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(acc.displayName.ifBlank { acc.username.ifBlank { acc.email } }, style = MaterialTheme.typography.labelLarge, color = glass.textPrimary)
                                Text(bidiLtr(acc.email), style = MaterialTheme.typography.bodySmall, color = glass.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (isCurrent) {
                                Icon(Icons.Rounded.Check, contentDescription = "Active", tint = glass.online)
                            }
                            IconButton(onClick = { onRemoveAccount(acc.userId) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove account", tint = glass.textTertiary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            item {
                Column {
                    IOSSettingsSectionHeader(stringResource(R.string.settings_appearance))
                    IOSSettingsGroup {
                        Column(Modifier.padding(14.dp)) {
                            val themeModes = listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM)
                            SumerSegmentedControl(
                                options = listOf(
                                    stringResource(R.string.settings_theme_dark),
                                    stringResource(R.string.settings_theme_light),
                                    stringResource(R.string.settings_theme_system),
                                ),
                                selectedIndex = themeModes.indexOf(preferences.themeMode).coerceAtLeast(0),
                                onSelect = { onSetTheme(themeModes[it]) },
                                testTagPrefix = "settings_theme",
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.labelLarge, color = glass.textSecondary)
                            Spacer(Modifier.height(6.dp))
                            val langCodes = listOf("en", "ar")
                            SumerSegmentedControl(
                                options = listOf(stringResource(R.string.settings_lang_en), stringResource(R.string.settings_lang_ar)),
                                selectedIndex = langCodes.indexOf(preferences.languageCode).coerceAtLeast(0),
                                onSelect = { onSetLanguage(langCodes[it]) },
                                testTagPrefix = "settings_lang",
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "${stringResource(R.string.settings_font_scale)}: ${"%.2f".format(preferences.fontScaleMultiplier)}x",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textSecondary,
                            )
                            Slider(
                                value = preferences.fontScaleMultiplier,
                                onValueChange = onSetFontScale,
                                valueRange = 0.85f..1.3f,
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = glass.accent),
                            )
                        }
                        IOSHairlineDivider(indented = false)
                        ToggleRow(
                            label = stringResource(R.string.settings_reduce_motion),
                            checked = preferences.reduceMotion,
                            onChange = onSetReduceMotion,
                            icon = Icons.Rounded.Palette,
                            iconBackground = SGColors.ElectricBlue,
                        )
                        IOSHairlineDivider(indented = true)
                        ToggleRow(
                            label = stringResource(R.string.settings_reduce_transparency),
                            checked = preferences.reduceTransparency,
                            onChange = onSetReduceTransparency,
                            icon = Icons.Rounded.Visibility,
                            iconBackground = SGColors.IceCyan,
                        )
                    }
                }
            }

            item {
                Column {
                    IOSSettingsSectionHeader(stringResource(R.string.settings_security))
                    IOSSettingsGroup {
                        ToggleRow(
                            label = stringResource(R.string.settings_app_lock),
                            checked = preferences.appLockEnabled,
                            onChange = onSetAppLock,
                            icon = Icons.Rounded.Lock,
                            iconBackground = SGColors.MintOnline,
                        )
                        IOSHairlineDivider(indented = true)
                        IOSSettingsRow(
                            title = stringResource(R.string.settings_change_email),
                            icon = Icons.Rounded.Translate,
                            iconBackground = SGColors.ElectricBlue,
                            showChevron = true,
                            onClick = { showChangeEmailDialog = true },
                        )
                        IOSHairlineDivider(indented = true)
                        IOSSettingsRow(
                            title = stringResource(R.string.settings_change_password),
                            icon = Icons.Rounded.Shield,
                            iconBackground = SGColors.SubtlePurple,
                            showChevron = true,
                            onClick = { showChangePasswordDialog = true },
                        )
                        IOSHairlineDivider(indented = true)
                        IOSSettingsRow(
                            title = stringResource(R.string.settings_sign_out_others),
                            titleColor = glass.warning,
                            showChevron = true,
                            onClick = {
                                onSignOutOtherDevices { ok, err ->
                                    onShowMessage(if (ok) "Signed out of other devices." else err ?: "Failed.")
                                }
                            },
                        )
                    }
                }
            }

            item {
                Column {
                    IOSSettingsSectionHeader(stringResource(R.string.settings_privacy))
                    IOSSettingsGroup {
                        ToggleRow(
                            label = stringResource(R.string.settings_private_account),
                            checked = preferences.privateAccount,
                            onChange = onSetPrivate,
                            icon = Icons.Rounded.Lock,
                            iconBackground = SGColors.ElectricBlue,
                        )
                        IOSHairlineDivider(indented = true)
                        ToggleRow(
                            label = stringResource(R.string.settings_read_receipts),
                            checked = preferences.readReceiptsEnabled,
                            onChange = onSetReadReceipts,
                        )
                        IOSHairlineDivider(indented = false)
                        ToggleRow(
                            label = stringResource(R.string.settings_online_status),
                            checked = preferences.showOnlineStatus,
                            onChange = onSetOnlineStatus,
                        )
                        IOSHairlineDivider(indented = false)
                        ToggleRow(
                            label = stringResource(R.string.settings_show_last_seen),
                            checked = preferences.showLastSeen,
                            onChange = onSetShowLastSeen,
                        )
                        IOSHairlineDivider(indented = false)
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            ScopeChipRow(stringResource(R.string.settings_who_messages), preferences.allowMessagesFrom, onSetAllowMessagesFrom)
                            Spacer(Modifier.height(6.dp))
                            ScopeChipRow(stringResource(R.string.settings_who_calls), preferences.privacyCalls, onSetPrivacyCalls)
                            Spacer(Modifier.height(6.dp))
                            ScopeChipRow(stringResource(R.string.settings_who_comments), preferences.allowCommentsFrom, onSetAllowCommentsFrom)
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.story_privacy_title), style = MaterialTheme.typography.labelLarge, color = glass.textSecondary)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(StoryPrivacy.entries) { p ->
                                    val spActive = preferences.defaultStoryPrivacy == p
                                    FilterChip(
                                        selected = spActive,
                                        onClick = { onSetDefaultStoryPrivacy(p) },
                                        label = { Text(p.wireValue.replaceFirstChar { it.uppercase() }) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = glass.accent.copy(alpha = 0.22f),
                                            selectedLabelColor = glass.accent,
                                            containerColor = glass.glassFill.copy(alpha = 0.72f),
                                            labelColor = glass.textSecondary,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = spActive,
                                            borderColor = glass.glassBorder,
                                            selectedBorderColor = glass.accent.copy(alpha = 0.55f),
                                        ),
                                        shape = CircleShape,
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            GlassTextField(
                                value = hiddenWordsDraft,
                                onValueChange = { hiddenWordsDraft = it },
                                label = stringResource(R.string.settings_hidden_words_hint),
                            )
                            TextButton(onClick = {
                                onSetHiddenWords(hiddenWordsDraft)
                                onShowMessage("Hidden words saved.")
                            }) { Text(stringResource(R.string.profile_save_changes), color = glass.accent) }
                        }
                        IOSHairlineDivider(indented = false)
                        IOSSettingsRow(
                            title = stringResource(R.string.settings_blocked_users),
                            trailingValue = "$blockedCount",
                            showChevron = true,
                            onClick = { showBlockedSheet = true },
                        )
                    }
                }
            }

            item {
                Column {
                    IOSSettingsSectionHeader(stringResource(R.string.notifications_title))
                    IOSSettingsGroup {
                        ToggleRow(
                            label = stringResource(R.string.notif_cat_messages),
                            checked = preferences.notifyMessages,
                            onChange = { onSetNotifyCategory("messages", it) },
                            icon = Icons.Rounded.Notifications,
                            iconBackground = SGColors.RoseDestructive,
                        )
                        IOSHairlineDivider(indented = true)
                        ToggleRow(
                            label = stringResource(R.string.notif_cat_calls),
                            checked = preferences.notifyCalls,
                            onChange = { onSetNotifyCategory("calls", it) },
                            icon = Icons.Rounded.WifiCalling3,
                            iconBackground = SGColors.MintOnline,
                        )
                        IOSHairlineDivider(indented = true)
                        ToggleRow(
                            label = stringResource(R.string.notif_cat_social),
                            checked = preferences.notifySocial,
                            onChange = { onSetNotifyCategory("social", it) },
                        )
                        IOSHairlineDivider(indented = false)
                        ToggleRow(
                            label = stringResource(R.string.notif_cat_system),
                            checked = preferences.notifySystem,
                            onChange = { onSetNotifyCategory("system", it) },
                        )
                    }
                }
            }

            item {
                Column {
                    IOSSettingsSectionHeader(stringResource(R.string.settings_storage))
                    IOSSettingsGroup {
                        IOSSettingsRow(
                            title = stringResource(R.string.settings_cache_size),
                            trailingValue = cacheSizeFormatted,
                            icon = Icons.Rounded.Storage,
                            iconBackground = SGColors.AmberWarning,
                        )
                        IOSHairlineDivider(indented = true)
                        IOSSettingsRow(
                            title = stringResource(R.string.settings_clear_cache),
                            titleColor = glass.accent,
                            onClick = onClearCache,
                        )
                        IOSHairlineDivider(indented = false)
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(stringResource(R.string.settings_media_quality), style = MaterialTheme.typography.labelLarge, color = glass.textSecondary)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(MediaQuality.entries) { q ->
                                    val mqActive = preferences.mediaQuality == q
                                    FilterChip(
                                        selected = mqActive,
                                        onClick = { onSetMediaQuality(q) },
                                        label = { Text(q.wireValue.replace("_", " ").replaceFirstChar { it.uppercase() }) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = glass.accent.copy(alpha = 0.22f),
                                            selectedLabelColor = glass.accent,
                                            containerColor = glass.glassFill.copy(alpha = 0.72f),
                                            labelColor = glass.textSecondary,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = mqActive,
                                            borderColor = glass.glassBorder,
                                            selectedBorderColor = glass.accent.copy(alpha = 0.55f),
                                        ),
                                        shape = CircleShape,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                IOSSettingsGroup {
                    IOSSettingsRow(
                        title = stringResource(R.string.settings_sign_out),
                        titleColor = glass.destructive,
                        icon = Icons.AutoMirrored.Rounded.Logout,
                        iconBackground = glass.destructive,
                        onClick = onSignOut,
                        modifier = Modifier.testTag("settings_sign_out_button"),
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    }

    if (showBlockedSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBlockedSheet = false },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.97f),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
                Text(stringResource(R.string.settings_blocked_users), style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                Spacer(Modifier.height(10.dp))
                if (blockedProfiles.isEmpty()) {
                    Text(stringResource(R.string.settings_no_blocked_users), color = glass.textSecondary, modifier = Modifier.padding(vertical = 16.dp))
                } else {
                    blockedProfiles.forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            LiquidAvatar(p.avatarUrl, p.displayName, size = 38.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.displayName, style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                                Text(bidiLtr("@${p.username}"), style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                            }
                            TextButton(onClick = { onUnblockUser(p.id) }) {
                                Text(stringResource(R.string.action_unblock), color = glass.accent)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showChangeEmailDialog) {
        var newEmail by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangeEmailDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.96f),
            title = { Text(stringResource(R.string.settings_change_email), color = glass.textPrimary) },
            text = { GlassTextField(newEmail, { newEmail = it }, stringResource(R.string.auth_email)) },
            confirmButton = {
                TextButton(onClick = {
                    onChangeEmail(newEmail.trim()) { ok, err ->
                        onShowMessage(if (ok) "Confirmation link sent to new email." else err ?: "Failed.")
                        if (ok) showChangeEmailDialog = false
                    }
                }) { Text(stringResource(R.string.action_send), color = glass.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showChangeEmailDialog = false }) { Text(stringResource(R.string.action_cancel), color = glass.textSecondary) }
            },
        )
    }

    if (showChangePasswordDialog) {
        var newPass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePasswordDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.96f),
            title = { Text(stringResource(R.string.settings_change_password), color = glass.textPrimary) },
            text = { GlassTextField(newPass, { newPass = it }, stringResource(R.string.auth_password)) },
            confirmButton = {
                TextButton(onClick = {
                    onChangePassword(newPass) { ok, err ->
                        onShowMessage(if (ok) "Password updated." else err ?: "Failed.")
                        if (ok) showChangePasswordDialog = false
                    }
                }) { Text(stringResource(R.string.profile_save_changes), color = glass.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showChangePasswordDialog = false }) { Text(stringResource(R.string.action_cancel), color = glass.textSecondary) }
            },
        )
    }
}

@Composable
private fun ScopeChipRow(label: String, selected: PrivacyScope, onSelect: (PrivacyScope) -> Unit) {
    val glass = SumerTheme.glass
    Text(label, style = MaterialTheme.typography.labelLarge, color = glass.textSecondary)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(PrivacyScope.entries) { s ->
            val scActive = selected == s
            FilterChip(
                selected = scActive,
                onClick = { onSelect(s) },
                label = { Text(s.wireValue.replaceFirstChar { it.uppercase() }) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = glass.accent.copy(alpha = 0.22f),
                    selectedLabelColor = glass.accent,
                    containerColor = glass.glassFill.copy(alpha = 0.72f),
                    labelColor = glass.textSecondary,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = scActive,
                    borderColor = glass.glassBorder,
                    selectedBorderColor = glass.accent.copy(alpha = 0.55f),
                ),
                shape = CircleShape,
            )
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    icon: ImageVector? = null,
    iconBackground: Color = SumerTheme.glass.accent,
    onChange: (Boolean) -> Unit,
) {
    IOSSettingsRow(
        title = label,
        icon = icon,
        iconBackground = iconBackground,
        trailing = {
            IOSSwitch(
                checked = checked,
                onCheckedChange = onChange,
            )
        },
    )
}
