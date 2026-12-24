package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.UserPreferences
import com.example.domain.AppNotification
import com.example.domain.DiagnosticItem
import com.example.domain.DiagnosticStatus
import com.example.domain.Post
import com.example.domain.Profile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.LiquidAvatar
import com.example.ui.components.SumerSegmentedControl
import com.example.ui.components.SumerTopHeader
import com.example.ui.theme.SumerTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.bidiLtr
import com.example.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    profile: Profile?,
    myPosts: List<Post>,
    savedPosts: List<Post>,
    followList: List<Profile>,
    onOpenSettings: () -> Unit,
    onOpenNotifications: () -> Unit,
    onLoadFollowers: () -> Unit,
    onLoadFollowing: () -> Unit,
    onUpdateProfile: (String, String, String, Uri?, Uri?, (Boolean, String?) -> Unit) -> Unit,
    onLikePost: (Post) -> Unit,
    onSavePost: (Post) -> Unit,
    onCommentPost: (Post) -> Unit,
    onReportPost: (Post) -> Unit,
    onBlockUser: (String) -> Unit,
    onEditPost: (Post, String) -> Unit = { _, _ -> },
    onDeletePost: (Post) -> Unit = {},
    onShowMessage: (String) -> Unit,
    contentBottomPadding: Dp = 100.dp,
) {
    val glass = SumerTheme.glass
    var tab by remember { mutableIntStateOf(0) }
    var showEditSheet by remember { mutableStateOf(false) }
    var followSheetTitle by remember { mutableStateOf<String?>(null) }
    var editTargetPost by remember { mutableStateOf<Post?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
        SumerTopHeader(
            title = profile?.username?.let { bidiLtr("@$it") } ?: stringResource(R.string.nav_profile),
            actions = {
                IconButton(onClick = onOpenNotifications) {
                    Icon(Icons.Outlined.Notifications, contentDescription = stringResource(R.string.notifications_title), tint = glass.textPrimary)
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("profile_settings_button")) {
                    Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings_title), tint = glass.textPrimary)
                }
            },
        )

        LazyColumn(
            contentPadding = PaddingValues(bottom = contentBottomPadding),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                // Cover + Avatar Header
                Box(modifier = Modifier.fillMaxWidth()) {
                    val coverUrl = profile?.coverUrl
                    if (!coverUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = coverUrl,
                            contentDescription = "Cover image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(150.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(144.dp)
                                .background(glass.surfaceMuted),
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
                    Box(
                        modifier = Modifier
                            .padding(start = 18.dp, top = 106.dp)
                            .clip(CircleShape)
                            .background(glass.canvas)
                            .padding(4.dp),
                    ) {
                        LiquidAvatar(profile?.avatarUrl, profile?.displayName ?: "S", size = 84.dp)
                    }
                }

                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = profile?.displayName ?: "SumerGram Member",
                                style = MaterialTheme.typography.headlineSmall,
                                color = glass.textPrimary,
                            )
                            Text(
                                text = bidiLtr("@${profile?.username ?: "member"}"),
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textSecondary,
                            )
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

                    Spacer(Modifier.height(14.dp))

                    val followersTitle = stringResource(R.string.profile_followers)
                    val followingTitle = stringResource(R.string.profile_following)
                    GlassCard(contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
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

                    Spacer(Modifier.height(14.dp))
                    SumerSegmentedControl(
                        options = listOf(
                            stringResource(R.string.profile_posts),
                            stringResource(R.string.profile_saved),
                        ),
                        icons = listOf(Icons.Outlined.GridView, Icons.Outlined.BookmarkBorder),
                        selectedIndex = tab,
                        onSelect = { tab = it },
                        testTagPrefix = "profile_tab",
                    )
                }
            }

            val itemsList = if (tab == 0) myPosts else savedPosts
            if (itemsList.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = if (tab == 0) Icons.Outlined.GridView else Icons.Outlined.BookmarkBorder,
                        title = if (tab == 0) stringResource(R.string.profile_posts) else stringResource(R.string.profile_saved),
                        body = if (tab == 0) stringResource(R.string.feed_empty_body) else "Saved posts appear here.",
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
                        )
                    }
                }
            }
        }
    }

    editTargetPost?.let { post ->
        var editedText by remember(post.id) { mutableStateOf(post.content) }
        AlertDialog(
            onDismissRequest = { editTargetPost = null },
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
                TextButton(
                    onClick = {
                        val trimmed = editedText.trim()
                        if (trimmed.isNotEmpty()) {
                            onEditPost(post, trimmed)
                            editTargetPost = null
                        }
                    },
                ) { Text(stringResource(R.string.profile_save_changes), color = glass.accent) }
            },
            dismissButton = {
                TextButton(onClick = { editTargetPost = null }) {
                    Text(stringResource(R.string.action_cancel), color = glass.textSecondary)
                }
            },
        )
    }

    if (showEditSheet && profile != null) {
        var displayName by remember { mutableStateOf(profile.displayName) }
        var username by remember { mutableStateOf(profile.username) }
        var bio by remember { mutableStateOf(profile.bio) }
        var avatarUri by remember { mutableStateOf<Uri?>(null) }
        var coverUri by remember { mutableStateOf<Uri?>(null) }
        var saving by remember { mutableStateOf(false) }

        val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) avatarUri = it }
        val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) coverUri = it }

        ModalBottomSheet(onDismissRequest = { showEditSheet = false }, containerColor = glass.glassElevated.copy(alpha = 0.97f)) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.profile_edit), style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("Change avatar", color = glass.accent)
                    }
                    TextButton(onClick = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("Change cover", color = glass.accent)
                    }
                }
                GlassTextField(displayName, { displayName = it }, stringResource(R.string.auth_display_name))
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
                        onUpdateProfile(displayName, username, bio, avatarUri, coverUri) { ok, err ->
                            saving = false
                            if (ok) showEditSheet = false else onShowMessage(err ?: "Update failed.")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    followSheetTitle?.let { title ->
        ModalBottomSheet(onDismissRequest = { followSheetTitle = null }, containerColor = glass.glassElevated.copy(alpha = 0.97f)) {
            Column(Modifier.padding(16.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                Spacer(Modifier.height(10.dp))
                if (followList.isEmpty()) {
                    Text("No accounts yet.", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                } else {
                    followList.forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            LiquidAvatar(p.avatarUrl, p.displayName, size = 40.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(p.displayName, style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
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

@Composable
private fun StatColumn(label: String, count: Int, onClick: (() -> Unit)? = null) {
    val glass = SumerTheme.glass
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 72.dp, minHeight = 48.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("$count", style = MaterialTheme.typography.titleLarge.tabular(), fontWeight = FontWeight.Bold, color = glass.textPrimary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = glass.textSecondary)
    }
}

@Composable
fun NotificationsOverlay(
    notifications: List<AppNotification>,
    onMarkAllRead: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler { onClose() }
    val glass = SumerTheme.glass
    Column(modifier = Modifier.fillMaxSize().background(glass.canvas)) {
        SumerTopHeader(
            title = stringResource(R.string.notifications_title),
            leading = {
                IconButton(onClick = onClose) {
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
            LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(notifications, key = { it.id }) { n ->
                    GlassCard(
                        elevated = !n.isRead,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LiquidAvatar(n.actor?.avatarUrl, n.actor?.displayName ?: n.title, size = 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(n.title, style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                                Text(n.body, style = MaterialTheme.typography.bodySmall, color = glass.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (!n.isRead) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(glass.accent))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    diagnostics: List<DiagnosticItem>,
    diagnosticsRunning: Boolean,
    blockedCount: Int,
    onBack: () -> Unit,
    onSetTheme: (ThemeMode) -> Unit,
    onSetLanguage: (String) -> Unit,
    onSetPrivate: (Boolean) -> Unit,
    onSetReadReceipts: (Boolean) -> Unit,
    onSetOnlineStatus: (Boolean) -> Unit,
    onRunDiagnostics: () -> Unit,
    onSignOut: () -> Unit,
) {
    BackHandler { onBack() }
    val glass = SumerTheme.glass
    Column(modifier = Modifier.fillMaxSize().background(glass.canvas)) {
        SumerTopHeader(
            title = stringResource(R.string.settings_title),
            leading = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                }
            },
        )
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Theme Mode
            item {
                GlassCard {
                    Text(stringResource(R.string.settings_appearance), style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                    Spacer(Modifier.height(10.dp))
                    val themeModes = listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM)
                    val themeLabels = listOf(
                        stringResource(R.string.settings_theme_dark),
                        stringResource(R.string.settings_theme_light),
                        stringResource(R.string.settings_theme_system),
                    )
                    SumerSegmentedControl(
                        options = themeLabels,
                        selectedIndex = themeModes.indexOf(preferences.themeMode).coerceAtLeast(0),
                        onSelect = { onSetTheme(themeModes[it]) },
                        testTagPrefix = "settings_theme",
                    )
                }
            }

            // Language (EN / Arabic RTL)
            item {
                GlassCard {
                    Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                    Spacer(Modifier.height(10.dp))
                    val langCodes = listOf("en", "ar")
                    val langLabels = listOf(
                        stringResource(R.string.settings_lang_en),
                        stringResource(R.string.settings_lang_ar),
                    )
                    SumerSegmentedControl(
                        options = langLabels,
                        selectedIndex = langCodes.indexOf(preferences.languageCode).coerceAtLeast(0),
                        onSelect = { onSetLanguage(langCodes[it]) },
                        testTagPrefix = "settings_lang",
                    )
                }
            }

            // Privacy & Safety
            item {
                GlassCard {
                    Text(stringResource(R.string.settings_privacy), style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    ToggleRow(stringResource(R.string.settings_private_account), preferences.privateAccount, onSetPrivate)
                    ToggleRow(stringResource(R.string.settings_read_receipts), preferences.readReceiptsEnabled, onSetReadReceipts)
                    ToggleRow(stringResource(R.string.settings_online_status), preferences.showOnlineStatus, onSetOnlineStatus)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${stringResource(R.string.settings_blocked_users)}: $blockedCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                    )
                }
            }

            // Live Backend Diagnostics
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_diagnostics), style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                            Text(stringResource(R.string.diagnostics_subtitle), style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    GlassPrimaryButton(
                        text = stringResource(R.string.settings_run_checks),
                        loading = diagnosticsRunning,
                        onClick = onRunDiagnostics,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "settings_run_diagnostics",
                    )
                    if (diagnostics.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        diagnostics.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = when (item.status) {
                                        DiagnosticStatus.PASS -> Icons.Rounded.CheckCircle
                                        DiagnosticStatus.WARN -> Icons.Rounded.WarningAmber
                                        DiagnosticStatus.FAIL -> Icons.Rounded.ErrorOutline
                                    },
                                    contentDescription = item.status.name,
                                    tint = when (item.status) {
                                        DiagnosticStatus.PASS -> glass.online
                                        DiagnosticStatus.WARN -> glass.warning
                                        DiagnosticStatus.FAIL -> glass.destructive
                                    },
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("${item.category} · ${item.name}", style = MaterialTheme.typography.labelLarge, color = glass.textPrimary)
                                    Text(item.detail, style = MaterialTheme.typography.bodySmall, color = glass.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            // Sign Out
            item {
                GlassPrimaryButton(
                    text = stringResource(R.string.settings_sign_out),
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    containerColor = glass.destructive,
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "settings_sign_out_button",
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val glass = SumerTheme.glass
    Row(
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = glass.textPrimary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = glass.accent),
        )
    }
}
