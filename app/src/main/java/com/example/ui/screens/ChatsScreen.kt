package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.CallLogEntry
import com.example.domain.CallType
import com.example.domain.Channel
import com.example.domain.ChannelMember
import com.example.domain.ChannelMessage
import com.example.domain.ChannelRole
import com.example.domain.ChatMessage
import com.example.domain.Conversation
import com.example.domain.MediaType
import com.example.domain.Profile
import com.example.media.Media3VideoPlayer
import com.example.media.VoiceMessagePlayer
import androidx.compose.material.icons.rounded.Public
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.ui.components.EmojiPickerSheetContent
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassTextField
import com.example.ui.components.IOSBadgePill
import com.example.ui.components.IOSComposerPill
import com.example.ui.components.IOSHairlineDivider
import com.example.ui.components.IOSSearchBar
import com.example.ui.components.IOSSettingsGroup
import com.example.ui.components.LiquidAvatar
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.NameWithBadge
import com.example.ui.components.SpoilerCodec
import com.example.ui.components.SpoilerText
import com.example.ui.components.SumerTopHeader
import com.example.ui.components.iosMessageBubbleShape
import com.example.ui.studio.MediaStudioScreen
import com.example.ui.studio.StudioMode
import com.example.ui.theme.SumerTheme
import com.example.ui.theme.bidiLtr
import com.example.ui.theme.tabular
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsInboxScreen(
    conversations: List<Conversation>,
    channels: List<Channel>,
    callLogs: List<CallLogEntry> = emptyList(),
    loading: Boolean,
    error: String?,
    realtimeConnected: Boolean = false,
    onRefresh: () -> Unit,
    onOpenConversation: (Conversation) -> Unit,
    onOpenChannel: (Channel) -> Unit,
    onToggleConversationFlag: (Conversation, String) -> Unit = { _, _ -> },
    onDeleteConversation: (Conversation) -> Unit = {},
    onCallFromLog: (Profile, CallType) -> Unit = { _, _ -> },
    onOpenFeed: (() -> Unit)? = null,
    contentBottomPadding: Dp = 100.dp,
) {
    val glass = SumerTheme.glass
    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=Unread, 2=Channels, 3=Archived
    var searchQuery by remember { mutableStateOf("") }
    var showCallLogs by remember { mutableStateOf(false) }
    val hiddenPreviewLabel = stringResource(R.string.spoiler_hidden_preview)
    val tapToChatLabel = stringResource(R.string.chats_tap_to_chat)

    val filterLabels = listOf(
        stringResource(R.string.chats_filter_all),
        stringResource(R.string.chats_filter_unread),
        stringResource(R.string.chats_tab_channels),
        stringResource(R.string.chats_filter_archived),
    )

    val filteredConversations = remember(conversations, filterTab, searchQuery) {
        conversations.filter { conv ->
            val matchesQuery = searchQuery.isBlank() ||
                conv.peer?.displayName?.contains(searchQuery, ignoreCase = true) == true ||
                conv.peer?.username?.contains(searchQuery, ignoreCase = true) == true ||
                conv.lastMessage.contains(searchQuery, ignoreCase = true)
            val matchesTab = when (filterTab) {
                0 -> !conv.isArchived
                1 -> !conv.isArchived && conv.unreadCount > 0
                3 -> conv.isArchived
                else -> false
            }
            matchesQuery && matchesTab
        }.sortedByDescending { it.isPinned }
    }

    val filteredChannels = remember(channels, searchQuery) {
        channels.filter { ch ->
            searchQuery.isBlank() || ch.name.contains(searchQuery, ignoreCase = true) || ch.description.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
        SumerTopHeader(
            title = stringResource(R.string.chats_title),
            actions = {
                if (onOpenFeed != null) {
                    IconButton(
                        onClick = onOpenFeed,
                        modifier = Modifier.size(48.dp).testTag("chats_open_feed_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DynamicFeed,
                            contentDescription = stringResource(R.string.chats_open_feed),
                            tint = glass.textPrimary,
                        )
                    }
                }
                IconButton(onClick = { showCallLogs = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.History, contentDescription = stringResource(R.string.call_logs_title), tint = glass.textPrimary)
                }
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (realtimeConnected) glass.online else glass.textTertiary.copy(alpha = 0.45f)),
                )
            },
        )

        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            IOSSearchBar(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = stringResource(R.string.chats_search_hint),
                testTag = "chats_search_input",
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filterLabels.size) { idx ->
                    val active = filterTab == idx
                    FilterChip(
                        selected = active,
                        onClick = { filterTab = idx },
                        label = { Text(filterLabels[idx], style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = glass.accent.copy(alpha = 0.22f),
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
        }

        PullToRefreshBox(isRefreshing = loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = contentBottomPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (!error.isNullOrBlank()) {
                    item { ErrorStateBanner(error, onRetry = onRefresh) }
                }
                if (filterTab == 2) {
                    if (filteredChannels.isEmpty() && !loading) {
                        item {
                            EmptyStateView(
                                icon = Icons.Outlined.Groups,
                                title = stringResource(R.string.chats_tab_channels),
                                body = stringResource(R.string.channels_empty),
                            )
                        }
                    } else {
                        items(filteredChannels, key = { it.id }) { channel ->
                            GlassCard(onClick = { onOpenChannel(channel) }, contentPadding = PaddingValues(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    LiquidAvatar(channel.avatarUrl, channel.name, size = 48.dp)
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
                                        Text(
                                            text = channel.myRole?.name?.lowercase()?.replaceFirstChar { it.uppercase() }
                                                ?: channel.description.ifBlank { "${channel.membersCount} members" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = glass.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (filteredConversations.isEmpty() && !loading) {
                        item {
                            EmptyStateView(
                                icon = Icons.Outlined.ChatBubbleOutline,
                                title = stringResource(R.string.chats_title),
                                body = stringResource(R.string.chats_empty),
                            )
                        }
                    } else {
                        item(key = "conversations_group") {
                            IOSSettingsGroup {
                                filteredConversations.forEachIndexed { idx, conv ->
                                    var convMenu by remember(conv.id) { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenConversation(conv) }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        LiquidAvatar(
                                            imageUrl = conv.peer?.avatarUrl,
                                            displayName = conv.peer?.resolvedFullName ?: "User",
                                            size = 52.dp,
                                            showOnlineDot = conv.peer?.isOnline == true,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                NameWithBadge(
                                                    name = conv.peer?.resolvedFullName ?: "Conversation",
                                                    isVerified = conv.peer?.isVerified == true,
                                                    verifiedStyle = conv.peer?.verifiedStyle,
                                                    verifiedColorKey = conv.peer?.verifiedColorKey,
                                                    isDeveloper = conv.peer?.isDeveloper == true,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    badgeSize = 14.dp,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                                if (conv.isPinned) {
                                                    Spacer(Modifier.width(4.dp))
                                                    Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = glass.accent, modifier = Modifier.size(13.dp))
                                                }
                                                if (conv.isMuted) {
                                                    Spacer(Modifier.width(4.dp))
                                                    Icon(Icons.AutoMirrored.Rounded.VolumeOff, contentDescription = "Muted", tint = glass.textTertiary, modifier = Modifier.size(13.dp))
                                                }
                                                Spacer(Modifier.weight(1f))
                                                val timeLabel = formatCompactTimestamp(conv.lastMessageAt)
                                                if (timeLabel.isNotEmpty()) {
                                                    Text(
                                                        text = timeLabel,
                                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                                        color = if (conv.unreadCount > 0) glass.accent else glass.textTertiary,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(3.dp))
                                            val isLastSpoiler = SpoilerCodec.hasSpoiler(conv.lastMessage)
                                            val previewText = when {
                                                conv.lastMessage.isBlank() -> tapToChatLabel
                                                isLastSpoiler -> SpoilerCodec.maskPreview(conv.lastMessage, hiddenPreviewLabel)
                                                else -> conv.lastMessage
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (isLastSpoiler) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.VisibilityOff,
                                                        contentDescription = null,
                                                        tint = glass.accent,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                }
                                                Text(
                                                    text = previewText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (conv.unreadCount > 0) glass.textPrimary else glass.textSecondary,
                                                    fontWeight = if (conv.unreadCount > 0) FontWeight.Medium else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                if (conv.unreadCount > 0) {
                                                    Spacer(Modifier.width(8.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                                                            .clip(CircleShape)
                                                            .background(glass.accent)
                                                            .padding(horizontal = 6.dp),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = if (conv.unreadCount > 99) "99+" else "${conv.unreadCount}",
                                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color.White,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Box {
                                            IconButton(onClick = { convMenu = true }, modifier = Modifier.size(48.dp)) {
                                                Icon(Icons.Outlined.MoreVert, contentDescription = "Conversation actions", tint = glass.textTertiary)
                                            }
                                            DropdownMenu(
                                                expanded = convMenu,
                                                onDismissRequest = { convMenu = false },
                                                containerColor = glass.glassElevated.copy(alpha = 0.96f),
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text(if (conv.isPinned) stringResource(R.string.action_unpin) else stringResource(R.string.action_pin)) },
                                                    onClick = { convMenu = false; onToggleConversationFlag(conv, "pinned") },
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (conv.isArchived) stringResource(R.string.action_unarchive) else stringResource(R.string.action_archive)) },
                                                    onClick = { convMenu = false; onToggleConversationFlag(conv, "archived") },
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (conv.isMuted) stringResource(R.string.action_unmute) else stringResource(R.string.call_mute)) },
                                                    onClick = { convMenu = false; onToggleConversationFlag(conv, "muted") },
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(stringResource(R.string.action_delete), color = glass.destructive) },
                                                    onClick = { convMenu = false; onDeleteConversation(conv) },
                                                )
                                            }
                                        }
                                    }
                                    if (idx < filteredConversations.lastIndex) {
                                        IOSHairlineDivider(indented = true)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCallLogs) {
        ModalBottomSheet(
            onDismissRequest = { showCallLogs = false },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.97f),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
                Text(stringResource(R.string.call_logs_title), style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                Spacer(Modifier.height(10.dp))
                if (callLogs.isEmpty()) {
                    Text(stringResource(R.string.call_logs_empty), style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary, modifier = Modifier.padding(vertical = 18.dp))
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(callLogs, key = { it.id }) { log ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                LiquidAvatar(log.peer?.avatarUrl, log.peer?.displayName ?: "C", size = 40.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    NameWithBadge(
                                        name = log.peer?.resolvedFullName ?: "User",
                                        isVerified = log.peer?.isVerified == true,
                                        verifiedStyle = log.peer?.verifiedStyle,
                                        verifiedColorKey = log.peer?.verifiedColorKey,
                                        isDeveloper = log.peer?.isDeveloper == true,
                                        badgeSize = 13.dp,
                                    )
                                    Text(
                                        text = "${log.callType.wireValue.uppercase()} · ${log.status} · ${log.durationSec}s",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = glass.textSecondary,
                                    )
                                }
                                log.peer?.let { p ->
                                    IconButton(onClick = { showCallLogs = false; onCallFromLog(p, log.callType) }, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            if (log.callType == CallType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Phone,
                                            contentDescription = "Call back",
                                            tint = glass.online,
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DirectChatScreen(
    conversation: Conversation,
    conversations: List<Conversation> = emptyList(),
    messages: List<ChatMessage>,
    myUserId: String,
    peerTyping: Boolean = false,
    replyTarget: ChatMessage?,
    editTarget: ChatMessage?,
    isRecording: Boolean,
    recordingSeconds: Int,
    recorderAmplitude: Float,
    pendingVoicePreview: Pair<File, Int>? = null,
    recentEmojis: List<String> = emptyList(),
    onEmojiUsed: (String) -> Unit = {},
    onTyping: (Boolean) -> Unit = {},
    onBack: () -> Unit,
    onOpenPeerProfile: (Profile) -> Unit = {},
    onStartVoiceCall: (Profile) -> Unit,
    onStartVideoCall: (Profile) -> Unit = {},
    onSendOrEditText: (String) -> Unit,
    onSendAttachment: (Uri, String, MediaType) -> Unit,
    onReply: (ChatMessage?) -> Unit,
    onEdit: (ChatMessage?) -> Unit,
    onTogglePin: (ChatMessage) -> Unit = {},
    onToggleReaction: (ChatMessage, String) -> Unit = { _, _ -> },
    onForwardMessage: (ChatMessage, Conversation) -> Unit = { _, _ -> },
    onDeleteForMe: (ChatMessage) -> Unit = {},
    onDelete: (ChatMessage) -> Unit,
    onStartVoiceRecord: () -> Unit,
    onStopRecordingForPreview: () -> Unit = {},
    onSendPendingVoicePreview: () -> Unit = {},
    onDiscardPendingVoicePreview: () -> Unit = {},
    onCancelVoiceRecord: () -> Unit,
    onPermissionDeniedMessage: (String) -> Unit,
    error: String? = null,
) {
    BackHandler { onBack() }
    val glass = SumerTheme.glass
    val context = LocalContext.current
    var draft by remember(editTarget?.id) { mutableStateOf(editTarget?.content.orEmpty()) }
    var sendAsSpoiler by remember(editTarget?.id) { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showMediaStudio by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var inChatQuery by remember { mutableStateOf("") }
    var forwardTarget by remember { mutableStateOf<ChatMessage?>(null) }
    val listState = rememberLazyListState()
    val micDeniedMsg = stringResource(R.string.chat_voice_permission_needed)
    val hiddenPreviewLabel = stringResource(R.string.spoiler_hidden_preview)

    if (showMediaStudio) {
        MediaStudioScreen(
            mode = StudioMode.CHAT_MESSAGE,
            onDismiss = { showMediaStudio = false },
            onConfirm = { result ->
                showMediaStudio = false
                result.items.forEach { item ->
                    val kind = if (item.isVideo) MediaType.VIDEO else MediaType.IMAGE
                    onSendAttachment(item.activeUri, item.mimeType, kind)
                }
            },
        )
        return
    }

    val visibleMessages = remember(messages, inChatQuery) {
        if (inChatQuery.isBlank()) messages
        else messages.filter { it.content.contains(inChatQuery, ignoreCase = true) }
    }
    val pinnedChatMessage = remember(messages) { messages.lastOrNull { it.isPinned && !it.isDeleted } }

    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isNotEmpty() && inChatQuery.isBlank()) {
            listState.animateScrollToItem(visibleMessages.lastIndex)
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStartVoiceRecord() else onPermissionDeniedMessage(micDeniedMsg)
    }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "application/pdf"
            onSendAttachment(uri, mime, MediaType.DOCUMENT)
        }
    }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
        SumerTopHeader(
            title = conversation.peer?.displayName ?: "Chat",
            leading = {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                }
            },
            actions = {
                IconButton(onClick = { showSearchBar = !showSearchBar; if (!showSearchBar) inChatQuery = "" }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.Search, contentDescription = "Search in chat", tint = glass.textPrimary)
                }
                conversation.peer?.let { peer ->
                    IconButton(
                        onClick = { onStartVoiceCall(peer) },
                        modifier = Modifier.size(48.dp).testTag("chat_voice_call_button"),
                    ) {
                        Icon(Icons.Rounded.Phone, contentDescription = stringResource(R.string.profile_call), tint = glass.online)
                    }
                    IconButton(
                        onClick = { onStartVideoCall(peer) },
                        modifier = Modifier.size(48.dp).testTag("chat_video_call_button"),
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = stringResource(R.string.call_video_label), tint = glass.accent)
                    }
                }
            },
        )

        if (peerTyping) {
            Text(
                text = stringResource(R.string.chat_typing_indicator),
                style = MaterialTheme.typography.labelSmall,
                color = glass.accentSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        if (showSearchBar) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                IOSSearchBar(
                    value = inChatQuery,
                    onValueChange = { inChatQuery = it },
                    placeholder = stringResource(R.string.chats_search_hint),
                )
            }
        }

        if (pinnedChatMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glass.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PushPin, contentDescription = null, tint = glass.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${stringResource(R.string.chat_pinned_label)}: ${SpoilerCodec.maskPreview(pinnedChatMessage.content, hiddenPreviewLabel)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (!error.isNullOrBlank()) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) { ErrorStateBanner(error) }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(visibleMessages, key = { it.id }) { msg ->
                val isMine = msg.senderId == myUserId
                var menuOpen by remember { mutableStateOf(false) }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                ) {
                    Box {
                        val bubbleShape = iosMessageBubbleShape(isMine = isMine)
                        Column(
                            modifier = Modifier
                                .widthIn(max = 285.dp)
                                .clip(bubbleShape)
                                .background(if (isMine) glass.accent else glass.surfaceMuted.copy(alpha = if (glass.isDark) 0.88f else 0.96f))
                                .border(0.7.dp, if (isMine) Color.White.copy(alpha = 0.16f) else glass.glassBorder, bubbleShape)
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { menuOpen = true },
                                )
                                .padding(horizontal = 13.dp, vertical = 9.dp),
                        ) {
                            if (msg.forwardedFromId != null) {
                                Text(
                                    text = stringResource(R.string.chat_forwarded_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = (if (isMine) Color.White else glass.accentSecondary).copy(alpha = 0.8f),
                                )
                            }
                            val quoted = msg.replyToId?.let { rid -> messages.firstOrNull { it.id == rid } }
                            if (quoted != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 6.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background((if (isMine) Color.Black else glass.accent).copy(alpha = 0.16f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = SpoilerCodec.maskPreview(quoted.content.ifBlank { "Media" }, hiddenPreviewLabel),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = (if (isMine) Color.White else glass.textSecondary).copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            when {
                                msg.mediaType == MediaType.AUDIO && !msg.mediaUrl.isNullOrBlank() -> {
                                    VoiceMessagePlayer(
                                        audioUrl = msg.mediaUrl,
                                        durationSec = msg.durationSec.coerceAtLeast(1),
                                        onLightBubble = isMine,
                                    )
                                }
                                msg.mediaType == MediaType.VIDEO && !msg.mediaUrl.isNullOrBlank() -> {
                                    Media3VideoPlayer(videoUrl = msg.mediaUrl, aspectRatio = 4f / 3f, autoPlay = false)
                                }
                                msg.mediaType == MediaType.IMAGE && !msg.mediaUrl.isNullOrBlank() -> {
                                    AsyncImage(
                                        model = msg.mediaUrl,
                                        contentDescription = "Attachment",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)),
                                    )
                                }
                                msg.mediaType == MediaType.DOCUMENT && !msg.mediaUrl.isNullOrBlank() -> {
                                    val docUrl = msg.mediaUrl
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background((if (isMine) Color.Black else glass.accent).copy(alpha = 0.14f))
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clickable {
                                                if (docUrl.startsWith("https://", ignoreCase = true)) {
                                                    runCatching {
                                                        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(docUrl)).apply {
                                                            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        }
                                                        context.startActivity(viewIntent)
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Description,
                                            contentDescription = stringResource(R.string.document_open_label),
                                            tint = if (isMine) Color.White else glass.accent,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = msg.content.ifBlank { stringResource(R.string.document_open_label) },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isMine) Color.White else glass.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (msg.content.isNotBlank() && msg.mediaType != MediaType.AUDIO) {
                                if (msg.isDeleted) {
                                    Text(
                                        text = stringResource(R.string.chat_deleted_label),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = (if (isMine) Color.White else glass.textSecondary).copy(alpha = 0.72f),
                                    )
                                } else {
                                    SpoilerText(
                                        text = msg.content,
                                        onLightBubble = isMine,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textColor = if (isMine) Color.White else glass.textPrimary,
                                        accentColor = if (isMine) Color.White else glass.accentSecondary,
                                        testTagPrefix = "chat_msg_spoiler_${msg.id}",
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (msg.isPinned) {
                                    Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(11.dp))
                                    Spacer(Modifier.width(4.dp))
                                }
                                if (msg.isEdited) {
                                    Text(
                                        text = stringResource(R.string.chat_edited_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = (if (isMine) Color.White else glass.textSecondary).copy(alpha = 0.72f),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                val msgTime = formatCompactTimestamp(msg.createdAt)
                                if (msgTime.isNotEmpty()) {
                                    Text(
                                        text = msgTime,
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = (if (isMine) Color.White else glass.textTertiary).copy(alpha = 0.74f),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                if (isMine && msg.isRead) {
                                    Icon(Icons.Rounded.DoneAll, contentDescription = "Read", tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(14.dp))
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            containerColor = glass.glassElevated.copy(alpha = 0.96f),
                        ) {
                            // Quick reactions row
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf("❤️", "😂", "👍", "🔥", "😮").forEach { emoji ->
                                    Text(
                                        text = emoji,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                menuOpen = false
                                                onToggleReaction(msg, emoji)
                                            }
                                            .padding(4.dp),
                                    )
                                }
                            }
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_reply)) }, onClick = { menuOpen = false; onReply(msg) })
                            if (msg.content.isNotBlank()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_copy)) },
                                    onClick = {
                                        menuOpen = false
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("SumerGram", msg.content))
                                    },
                                )
                            }
                            if (conversations.size > 1 && msg.content.isNotBlank()) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_forward)) }, onClick = { menuOpen = false; forwardTarget = msg })
                            }
                            DropdownMenuItem(
                                text = { Text(if (msg.isPinned) stringResource(R.string.action_unpin) else stringResource(R.string.action_pin)) },
                                onClick = { menuOpen = false; onTogglePin(msg) },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_delete_for_me), color = glass.warning) },
                                onClick = { menuOpen = false; onDeleteForMe(msg) },
                            )
                            if (isMine) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_edit)) }, onClick = { menuOpen = false; onEdit(msg) })
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.chat_delete_for_everyone), color = glass.destructive) },
                                    onClick = { menuOpen = false; onDelete(msg) },
                                )
                            }
                        }
                    }

                    // Reactions strip under bubble
                    if (msg.reactions.isNotEmpty()) {
                        Row(
                            modifier = Modifier.padding(top = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            msg.reactions.forEach { (emoji, count) ->
                                val mine = emoji in msg.myReactions
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (mine) glass.accent.copy(alpha = 0.22f) else glass.glassFill)
                                        .border(0.6.dp, if (mine) glass.accent else glass.glassBorder, CircleShape)
                                        .clickable { onToggleReaction(msg, emoji) }
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("$emoji $count", style = MaterialTheme.typography.labelSmall, color = glass.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Reply / Edit Strip
        if (replyTarget != null || editTarget != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glass.glassElevated)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (editTarget != null) "${stringResource(R.string.action_edit)}: ${SpoilerCodec.maskPreview(editTarget.content, hiddenPreviewLabel)}"
                    else "${stringResource(R.string.action_reply)}: ${SpoilerCodec.maskPreview(replyTarget?.content.orEmpty(), hiddenPreviewLabel)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.accentSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onReply(null); onEdit(null); draft = ""; sendAsSpoiler = false }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = glass.textSecondary)
                }
            }
        }

        // Spoiler composer active strip
        if (sendAsSpoiler && !isRecording && pendingVoicePreview == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glass.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = glass.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.spoiler_composer_active),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { sendAsSpoiler = false }) {
                    Text(stringResource(R.string.action_cancel), color = glass.accent)
                }
            }
        }

        // Voice recording preview bar before sending
        if (pendingVoicePreview != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glass.glassElevated)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDiscardPendingVoicePreview, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Discard voice note", tint = glass.destructive)
                }
                Box(Modifier.weight(1f)) {
                    VoiceMessagePlayer(
                        audioUrl = Uri.fromFile(pendingVoicePreview.first).toString(),
                        durationSec = pendingVoicePreview.second,
                        onLightBubble = false,
                    )
                }
                IconButton(onClick = onSendPendingVoicePreview, modifier = Modifier.size(48.dp).testTag("chat_voice_confirm_send")) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send voice note", tint = glass.accent)
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth().height(0.6.dp).background(glass.hairline))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glass.glassElevated.copy(alpha = 0.92f))
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isRecording) {
                    IconButton(onClick = onCancelVoiceRecord, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Cancel recording", tint = glass.destructive)
                    }
                    Row(
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(glass.destructive))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                R.string.chat_voice_recording,
                                bidiLtr(String.format(Locale.US, "%d:%02d", recordingSeconds / 60, recordingSeconds % 60)),
                            ),
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = glass.textPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .width((56.dp * recorderAmplitude).coerceAtLeast(10.dp))
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(glass.accent),
                        )
                    }
                    IconButton(onClick = onStopRecordingForPreview, modifier = Modifier.size(48.dp).testTag("chat_voice_send_button")) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Preview voice note", tint = glass.accent)
                    }
                } else {
                    val haptics = LocalHapticFeedback.current
                    IconButton(onClick = { showEmojiPicker = true }, modifier = Modifier.size(48.dp).testTag("chat_emoji_button")) {
                        Icon(Icons.Outlined.SentimentSatisfied, contentDescription = stringResource(R.string.emoji_picker_title), tint = glass.textSecondary)
                    }
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            sendAsSpoiler = !sendAsSpoiler
                        },
                        modifier = Modifier.size(48.dp).testTag("chat_spoiler_toggle_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (sendAsSpoiler) glass.accent.copy(alpha = 0.22f) else Color.Transparent)
                                .border(
                                    width = if (sendAsSpoiler) 0.9.dp else 0.dp,
                                    color = if (sendAsSpoiler) glass.accent else Color.Transparent,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VisibilityOff,
                                contentDescription = stringResource(R.string.spoiler_toggle_composer),
                                tint = if (sendAsSpoiler) glass.accent else glass.textSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    IconButton(onClick = { showMediaStudio = true }, modifier = Modifier.size(48.dp).testTag("chat_studio_button")) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = stringResource(R.string.studio_title), tint = glass.accent)
                    }
                    IconButton(onClick = { docPicker.launch(arrayOf("application/pdf", "text/plain", "*/*")) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.AttachFile, contentDescription = "Attach document", tint = glass.textSecondary)
                    }
                    IOSComposerPill(
                        value = draft,
                        onValueChange = {
                            draft = it
                            onTyping(it.isNotBlank())
                        },
                        placeholder = stringResource(R.string.chat_message_hint),
                        modifier = Modifier.weight(1f).padding(vertical = 2.dp),
                        testTag = "chat_composer_input",
                    )
                    if (draft.isBlank()) {
                        IconButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) onStartVoiceRecord() else audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            modifier = Modifier.size(48.dp).testTag("chat_voice_record_button"),
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = "Record voice note", tint = glass.accent)
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val outgoing = if (sendAsSpoiler) SpoilerCodec.wrapAsSpoiler(draft) else draft
                                    onSendOrEditText(outgoing)
                                    draft = ""
                                    sendAsSpoiler = false
                                }
                                .testTag("chat_send_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(glass.accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.action_send),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showEmojiPicker) {
        ModalBottomSheet(
            onDismissRequest = { showEmojiPicker = false },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.97f),
        ) {
            EmojiPickerSheetContent(
                recentEmojis = recentEmojis,
                onPick = { emoji ->
                    draft += emoji
                    onEmojiUsed(emoji)
                },
            )
        }
    }

    forwardTarget?.let { msg ->
        ModalBottomSheet(
            onDismissRequest = { forwardTarget = null },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.97f),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Text(stringResource(R.string.action_forward), style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                Spacer(Modifier.height(10.dp))
                conversations.filter { it.id != conversation.id }.forEach { target ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable {
                                onForwardMessage(msg, target)
                                forwardTarget = null
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiquidAvatar(target.peer?.avatarUrl, target.peer?.displayName ?: "U", size = 38.dp)
                        Spacer(Modifier.width(10.dp))
                        NameWithBadge(
                            name = target.peer?.resolvedFullName ?: "Conversation",
                            isVerified = target.peer?.isVerified == true,
                            verifiedStyle = target.peer?.verifiedStyle,
                            verifiedColorKey = target.peer?.verifiedColorKey,
                            isDeveloper = target.peer?.isDeveloper == true,
                            badgeSize = 13.dp,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelRoomScreen(
    channel: Channel,
    messages: List<ChannelMessage>,
    members: List<ChannelMember>,
    myUserId: String,
    onBack: () -> Unit,
    onSendMessage: (String, Uri?, Boolean) -> Unit,
    onTogglePin: (ChannelMessage) -> Unit,
    onInviteMember: (String, (Boolean, String?) -> Unit) -> Unit,
    onUpdateRole: (ChannelMember, ChannelRole) -> Unit,
    onLeaveChannel: () -> Unit = {},
    error: String? = null,
) {
    BackHandler { onBack() }
    val glass = SumerTheme.glass
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    var sendAsSpoiler by remember { mutableStateOf(false) }
    var showMembersSheet by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val hiddenPreviewLabel = stringResource(R.string.spoiler_hidden_preview)

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val canModerate = channel.myRole in setOf(ChannelRole.OWNER, ChannelRole.ADMIN, ChannelRole.MODERATOR) ||
        channel.ownerId == myUserId

    val pinnedMessage = remember(messages) { messages.lastOrNull { it.isPinned } }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val isVid = context.contentResolver.getType(uri).orEmpty().startsWith("video/")
            onSendMessage(draft, uri, isVid)
            draft = ""
        }
    }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
        SumerTopHeader(
            title = channel.name,
            leading = {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                }
            },
            actions = {
                if (canModerate) {
                    IconButton(onClick = { showInviteDialog = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = stringResource(R.string.chat_invite_title), tint = glass.accent)
                    }
                }
                IconButton(onClick = { showMembersSheet = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.Groups, contentDescription = stringResource(R.string.chat_members_title), tint = glass.textPrimary)
                }
            },
        )

        if (!error.isNullOrBlank()) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) { ErrorStateBanner(error) }
        }

        if (pinnedMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glass.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PushPin, contentDescription = null, tint = glass.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${stringResource(R.string.chat_pinned_label)}: ${SpoilerCodec.maskPreview(pinnedMessage.content, hiddenPreviewLabel)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(messages, key = { it.id }) { msg ->
                GlassCard(contentPadding = PaddingValues(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LiquidAvatar(msg.sender?.avatarUrl, msg.sender?.displayName ?: "M", size = 32.dp)
                        Spacer(Modifier.width(8.dp))
                        NameWithBadge(
                            name = msg.sender?.resolvedFullName ?: "Member",
                            isVerified = msg.sender?.isVerified == true,
                            verifiedStyle = msg.sender?.verifiedStyle,
                            verifiedColorKey = msg.sender?.verifiedColorKey,
                            isDeveloper = msg.sender?.isDeveloper == true,
                            color = glass.accentSecondary,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            badgeSize = 13.dp,
                            modifier = Modifier.weight(1f),
                        )
                        if (canModerate) {
                            IconButton(onClick = { onTogglePin(msg) }, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    Icons.Rounded.PushPin,
                                    contentDescription = if (msg.isPinned) stringResource(R.string.action_unpin) else stringResource(R.string.action_pin),
                                    tint = if (msg.isPinned) glass.accent else glass.textTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    if (!msg.mediaUrl.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        if (msg.mediaType == MediaType.VIDEO) {
                            Media3VideoPlayer(videoUrl = msg.mediaUrl, aspectRatio = 16f / 9f, autoPlay = false)
                        } else {
                            AsyncImage(
                                model = msg.mediaUrl,
                                contentDescription = "Channel media",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)),
                            )
                        }
                    }
                    if (msg.content.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        SpoilerText(
                            text = msg.content,
                            style = MaterialTheme.typography.bodyMedium,
                            textColor = glass.textPrimary,
                            accentColor = glass.accentSecondary,
                            highlightSocialTokens = true,
                            testTagPrefix = "channel_msg_spoiler_${msg.id}",
                        )
                    }
                }
            }
        }

        if (sendAsSpoiler) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glass.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = glass.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.spoiler_composer_active),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { sendAsSpoiler = false }) {
                    Text(stringResource(R.string.action_cancel), color = glass.accent)
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(0.6.dp).background(glass.hairline))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(glass.glassElevated.copy(alpha = 0.92f))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Attach media", tint = glass.textSecondary)
            }
            IconButton(
                onClick = { sendAsSpoiler = !sendAsSpoiler },
                modifier = Modifier.size(48.dp).testTag("channel_spoiler_toggle_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VisibilityOff,
                    contentDescription = stringResource(R.string.spoiler_toggle_composer),
                    tint = if (sendAsSpoiler) glass.accent else glass.textSecondary,
                )
            }
            IOSComposerPill(
                value = draft,
                onValueChange = { draft = it },
                placeholder = stringResource(R.string.chat_message_hint),
                modifier = Modifier.weight(1f).padding(vertical = 2.dp),
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable {
                        if (draft.isNotBlank()) {
                            val outgoing = if (sendAsSpoiler) SpoilerCodec.wrapAsSpoiler(draft) else draft
                            onSendMessage(outgoing, null, false)
                            draft = ""
                            sendAsSpoiler = false
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (draft.isNotBlank()) glass.accent else glass.surfaceMuted),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.action_send),
                        tint = if (draft.isNotBlank()) Color.White else glass.textTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
    }

    if (showMembersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMembersSheet = false },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.97f),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.chat_members_title), style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
                Spacer(Modifier.height(10.dp))
                members.forEach { member ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiquidAvatar(member.profile?.avatarUrl, member.profile?.displayName ?: "M", size = 38.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            NameWithBadge(
                                name = member.profile?.resolvedFullName ?: "Member",
                                isVerified = member.profile?.isVerified == true,
                                verifiedStyle = member.profile?.verifiedStyle,
                                verifiedColorKey = member.profile?.verifiedColorKey,
                                isDeveloper = member.profile?.isDeveloper == true,
                                badgeSize = 13.dp,
                            )
                            Text(member.role.name, style = MaterialTheme.typography.labelSmall, color = glass.accentSecondary)
                        }
                        if (channel.ownerId == myUserId && member.userId != myUserId) {
                            TextButton(onClick = {
                                val next = when (member.role) {
                                    ChannelRole.MEMBER -> ChannelRole.MODERATOR
                                    ChannelRole.MODERATOR -> ChannelRole.ADMIN
                                    else -> ChannelRole.MEMBER
                                }
                                onUpdateRole(member, next)
                            }) { Text("Role", color = glass.accent) }
                        }
                    }
                }
                if (channel.ownerId != myUserId) {
                    Spacer(Modifier.height(10.dp))
                    Box(modifier = Modifier.fillMaxWidth().height(0.6.dp).background(glass.hairline))
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            showMembersSheet = false
                            onLeaveChannel()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("channel_leave_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = glass.destructive, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_leave_channel), color = glass.destructive)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showInviteDialog) {
        var username by remember { mutableStateOf("") }
        var feedback by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.96f),
            title = { Text(stringResource(R.string.chat_invite_title), color = glass.textPrimary) },
            text = {
                Column {
                    GlassTextField(value = username, onValueChange = { username = it; feedback = null }, label = stringResource(R.string.chat_invite_hint))
                    feedback?.let { Spacer(Modifier.height(6.dp)); Text(it, style = MaterialTheme.typography.bodySmall, color = glass.accentSecondary) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onInviteMember(username) { ok, err -> if (ok) showInviteDialog = false else feedback = err }
                }) { Text(stringResource(R.string.action_send), color = glass.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showInviteDialog = false }) { Text(stringResource(R.string.action_cancel), color = glass.textSecondary) }
            },
        )
    }
}
