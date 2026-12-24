package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.LiquidAvatar
import com.example.ui.components.SumerSegmentedControl
import com.example.ui.components.SumerTopHeader
import com.example.ui.theme.SumerTheme
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsInboxScreen(
    conversations: List<Conversation>,
    channels: List<Channel>,
    loading: Boolean,
    error: String?,
    realtimeConnected: Boolean = false,
    onRefresh: () -> Unit,
    onOpenConversation: (Conversation) -> Unit,
    onOpenChannel: (Channel) -> Unit,
    contentBottomPadding: Dp = 100.dp,
) {
    val glass = SumerTheme.glass
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf(stringResource(R.string.chats_tab_messages), stringResource(R.string.chats_tab_channels))

    Column(modifier = Modifier.fillMaxSize().background(glass.canvas)) {
        SumerTopHeader(
            title = stringResource(R.string.chats_title),
            actions = {
                Box(
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (realtimeConnected) glass.online else glass.textTertiary.copy(alpha = 0.45f)),
                )
            },
        )

        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            SumerSegmentedControl(
                options = tabs,
                selectedIndex = tab,
                onSelect = { tab = it },
                testTagPrefix = "chats_tab",
            )
        }

        PullToRefreshBox(isRefreshing = loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = contentBottomPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (!error.isNullOrBlank()) {
                    item { ErrorStateBanner(error, onRetry = onRefresh) }
                }
                if (tab == 0) {
                    if (conversations.isEmpty() && !loading) {
                        item {
                            EmptyStateView(
                                icon = Icons.Outlined.ChatBubbleOutline,
                                title = stringResource(R.string.chats_title),
                                body = stringResource(R.string.chats_empty),
                            )
                        }
                    } else {
                        items(conversations, key = { it.id }) { conv ->
                            GlassCard(onClick = { onOpenConversation(conv) }, contentPadding = PaddingValues(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    LiquidAvatar(
                                        imageUrl = conv.peer?.avatarUrl,
                                        displayName = conv.peer?.displayName ?: "User",
                                        size = 48.dp,
                                        showOnlineDot = conv.peer?.isOnline == true,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = conv.peer?.displayName ?: "Conversation",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = glass.textPrimary,
                                        )
                                        Text(
                                            text = conv.lastMessage.ifBlank { "Tap to chat" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = glass.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (conv.unreadCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(glass.accent),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text("${conv.unreadCount}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (channels.isEmpty() && !loading) {
                        item {
                            EmptyStateView(
                                icon = Icons.Outlined.Groups,
                                title = stringResource(R.string.chats_tab_channels),
                                body = stringResource(R.string.channels_empty),
                            )
                        }
                    } else {
                        items(channels, key = { it.id }) { channel ->
                            GlassCard(onClick = { onOpenChannel(channel) }, contentPadding = PaddingValues(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    LiquidAvatar(channel.avatarUrl, channel.name, size = 48.dp)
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
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectChatScreen(
    conversation: Conversation,
    messages: List<ChatMessage>,
    myUserId: String,
    replyTarget: ChatMessage?,
    editTarget: ChatMessage?,
    isRecording: Boolean,
    recordingSeconds: Int,
    recorderAmplitude: Float,
    onBack: () -> Unit,
    onStartVoiceCall: (Profile) -> Unit,
    onSendOrEditText: (String) -> Unit,
    onSendAttachment: (Uri, String, MediaType) -> Unit,
    onReply: (ChatMessage?) -> Unit,
    onEdit: (ChatMessage?) -> Unit,
    onDelete: (ChatMessage) -> Unit,
    onStartVoiceRecord: () -> Unit,
    onStopAndSendVoiceRecord: () -> Unit,
    onCancelVoiceRecord: () -> Unit,
    onPermissionDeniedMessage: (String) -> Unit,
    error: String? = null,
) {
    BackHandler { onBack() }
    val glass = SumerTheme.glass
    val context = LocalContext.current
    var draft by remember(editTarget?.id) { mutableStateOf(editTarget?.content.orEmpty()) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val micDeniedMsg = stringResource(R.string.chat_voice_permission_needed)

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStartVoiceRecord() else onPermissionDeniedMessage(micDeniedMsg)
    }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val kind = if (mime.startsWith("video/")) MediaType.VIDEO else MediaType.IMAGE
            onSendAttachment(uri, mime.ifBlank { "image/jpeg" }, kind)
        }
    }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "application/pdf"
            onSendAttachment(uri, mime, MediaType.DOCUMENT)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(glass.canvas)
            .imePadding(),
    ) {
        SumerTopHeader(
            title = conversation.peer?.displayName ?: "Chat",
            leading = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                }
            },
            actions = {
                conversation.peer?.let { peer ->
                    IconButton(
                        onClick = { onStartVoiceCall(peer) },
                        modifier = Modifier.testTag("chat_voice_call_button"),
                    ) {
                        Icon(Icons.Rounded.Phone, contentDescription = stringResource(R.string.profile_call), tint = glass.online)
                    }
                }
            },
        )

        if (!error.isNullOrBlank()) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                ErrorStateBanner(error)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == myUserId
                var menuOpen by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                ) {
                    Box {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 280.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isMine) glass.accent else glass.surfaceMuted)
                                .border(0.5.dp, if (isMine) Color.Transparent else glass.hairline, RoundedCornerShape(18.dp))
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { menuOpen = true },
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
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
                                        text = quoted.content.ifBlank { "Media" },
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
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(docUrl)))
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
                                Text(
                                    text = if (msg.isDeleted) stringResource(R.string.chat_deleted_label) else msg.content,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isMine) Color.White else glass.textPrimary,
                                )
                            }
                            Row(
                                modifier = Modifier.align(Alignment.End),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (msg.isEdited) {
                                    Text(
                                        text = stringResource(R.string.chat_edited_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = (if (isMine) Color.White else glass.textSecondary).copy(alpha = 0.72f),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                if (isMine && msg.isRead) {
                                    Icon(Icons.Rounded.DoneAll, contentDescription = "Read", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(14.dp))
                                }
                            }
                        }

                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_reply)) },
                                onClick = { menuOpen = false; onReply(msg) },
                            )
                            if (isMine) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_edit)) },
                                    onClick = { menuOpen = false; onEdit(msg) },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_delete), color = glass.destructive) },
                                    onClick = { menuOpen = false; onDelete(msg) },
                                )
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
                    text = if (editTarget != null) "${stringResource(R.string.action_edit)}: ${editTarget.content}"
                    else "${stringResource(R.string.action_reply)}: ${replyTarget?.content.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.accentSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onReply(null); onEdit(null); draft = "" }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = glass.textSecondary)
                }
            }
        }

        // Composer Hairline Divider
        Box(modifier = Modifier.fillMaxWidth().height(0.6.dp).background(glass.hairline))

        // Composer Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(glass.glassElevated.copy(alpha = 0.92f))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isRecording) {
                IconButton(onClick = onCancelVoiceRecord) {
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
                            String.format(Locale.US, "%d:%02d", recordingSeconds / 60, recordingSeconds % 60),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textPrimary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .width((60.dp * recorderAmplitude).coerceAtLeast(10.dp))
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(glass.accent),
                    )
                }
                IconButton(onClick = onStopAndSendVoiceRecord, modifier = Modifier.testTag("chat_voice_send_button")) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Send voice note", tint = glass.accent)
                }
            } else {
                IconButton(onClick = { showEmojiPicker = true }, modifier = Modifier.testTag("chat_emoji_button")) {
                    Icon(Icons.Outlined.SentimentSatisfied, contentDescription = stringResource(R.string.emoji_picker_title), tint = glass.textSecondary)
                }
                IconButton(onClick = { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Send media", tint = glass.textSecondary)
                }
                IconButton(onClick = { docPicker.launch(arrayOf("application/pdf", "text/plain", "*/*")) }) {
                    Icon(Icons.Outlined.AttachFile, contentDescription = "Attach document", tint = glass.textSecondary)
                }
                GlassTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = stringResource(R.string.chat_message_hint),
                    modifier = Modifier.weight(1f),
                    testTag = "chat_composer_input",
                )
                Spacer(Modifier.width(4.dp))
                if (draft.isBlank()) {
                    IconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (granted) onStartVoiceRecord() else audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.testTag("chat_voice_record_button"),
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Record voice note", tint = glass.accent)
                    }
                } else {
                    IconButton(
                        onClick = {
                            onSendOrEditText(draft)
                            draft = ""
                        },
                        modifier = Modifier.testTag("chat_send_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = stringResource(R.string.action_send), tint = glass.accent)
                    }
                }
            }
        }
    }

    if (showEmojiPicker) {
        ModalBottomSheet(
            onDismissRequest = { showEmojiPicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            EmojiPickerSheetContent(
                onSelectEmoji = { emoji ->
                    draft += emoji
                },
            )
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
    var showMembersSheet by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(glass.canvas)
            .imePadding(),
    ) {
        SumerTopHeader(
            title = channel.name,
            leading = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                }
            },
            actions = {
                if (canModerate) {
                    IconButton(onClick = { showInviteDialog = true }) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = stringResource(R.string.chat_invite_title), tint = glass.accent)
                    }
                }
                IconButton(onClick = { showMembersSheet = true }) {
                    Icon(Icons.Outlined.Groups, contentDescription = stringResource(R.string.chat_members_title), tint = glass.textPrimary)
                }
            },
        )

        if (!error.isNullOrBlank()) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                ErrorStateBanner(error)
            }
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
                    text = "${stringResource(R.string.chat_pinned_label)}: ${pinnedMessage.content}",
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
                        Text(
                            text = msg.sender?.displayName ?: "Member",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = glass.accentSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        if (canModerate) {
                            IconButton(onClick = { onTogglePin(msg) }) {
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
                        Text(msg.content, style = MaterialTheme.typography.bodyMedium, color = glass.textPrimary)
                    }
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
            IconButton(onClick = { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }) {
                Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Attach media", tint = glass.textSecondary)
            }
            GlassTextField(
                value = draft,
                onValueChange = { draft = it },
                label = stringResource(R.string.chat_message_hint),
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = {
                if (draft.isNotBlank()) {
                    onSendMessage(draft, null, false)
                    draft = ""
                }
            }) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = stringResource(R.string.action_send), tint = glass.accent)
            }
        }
    }

    if (showMembersSheet) {
        ModalBottomSheet(onDismissRequest = { showMembersSheet = false }, containerColor = glass.glassElevated.copy(alpha = 0.96f)) {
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
                            Text(member.profile?.displayName ?: "Member", style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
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
                            }) {
                                Text("Role", color = glass.accent)
                            }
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
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            tint = glass.destructive,
                            modifier = Modifier.size(18.dp),
                        )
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
            containerColor = glass.glassElevated.copy(alpha = 0.96f),
            title = { Text(stringResource(R.string.chat_invite_title), color = glass.textPrimary) },
            text = {
                Column {
                    GlassTextField(
                        value = username,
                        onValueChange = { username = it; feedback = null },
                        label = stringResource(R.string.chat_invite_hint),
                    )
                    feedback?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = glass.accentSecondary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onInviteMember(username) { ok, err ->
                        if (ok) showInviteDialog = false else feedback = err
                    }
                }) { Text(stringResource(R.string.action_send), color = glass.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showInviteDialog = false }) { Text(stringResource(R.string.action_cancel), color = glass.textSecondary) }
            },
        )
    }
}

private val EMOJI_CATEGORIES = listOf(
    "Smileys" to listOf(
        "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣",
        "😊", "😇", "🙂", "😉", "😌", "😍", "🥰", "😘",
        "😋", "😎", "🤩", "🥳", "😏", "🤔", "🤗", "🤭",
        "😐", "😴", "😔", "🥺", "😢", "😭", "😤", "😡",
    ),
    "Gestures" to listOf(
        "👍", "👎", "👏", "🙌", "🤝", "🙏", "✌️", "🤞",
        "👌", "🤌", "💪", "👋", "🫶", "❤️", "🧡", "💛",
        "💚", "💙", "💜", "🖤", "🤍", "🔥", "✨", "⭐",
        "💯", "🎉", "🎊", "🚀", "💎", "🌙", "☀️", "⚡",
    ),
    "Media" to listOf(
        "📷", "🎥", "🎙️", "🎧", "🎵", "🎶", "📞", "💬",
        "📝", "📌", "📎", "📁", "🔗", "🔒", "🔔", "⏰",
        "☕", "🍵", "🍕", "🍔", "🍰", "🌹", "🌿", "🌊",
    ),
)

@Composable
private fun EmojiPickerSheetContent(
    onSelectEmoji: (String) -> Unit,
) {
    val glass = SumerTheme.glass
    var selectedCategory by remember { mutableIntStateOf(0) }
    val emojis = EMOJI_CATEGORIES[selectedCategory].second

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.emoji_picker_title),
            style = MaterialTheme.typography.titleMedium,
            color = glass.textPrimary,
        )
        Spacer(Modifier.height(10.dp))
        SumerSegmentedControl(
            options = EMOJI_CATEGORIES.map { it.first },
            selectedIndex = selectedCategory,
            onSelect = { selectedCategory = it },
            testTagPrefix = "emoji_cat",
        )
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(8),
            modifier = Modifier.fillMaxWidth().height(216.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            gridItems(emojis) { emoji ->
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectEmoji(emoji) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = emoji,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
        }
    }
}
