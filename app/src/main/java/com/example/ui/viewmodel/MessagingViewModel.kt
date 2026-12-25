package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.domain.AppResult
import com.example.domain.Channel
import com.example.domain.ChannelMember
import com.example.domain.ChannelMessage
import com.example.domain.ChannelRole
import com.example.domain.ChatMessage
import com.example.domain.Conversation
import com.example.domain.MediaType
import com.example.domain.Profile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class MessagingViewModel(private val container: AppContainer) : ViewModel() {
    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _channels = MutableStateFlow<List<Channel>>(emptyList())
    val channels: StateFlow<List<Channel>> = _channels.asStateFlow()

    private val _activeConversation = MutableStateFlow<Conversation?>(null)
    val activeConversation: StateFlow<Conversation?> = _activeConversation.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _activeChannel = MutableStateFlow<Channel?>(null)
    val activeChannel: StateFlow<Channel?> = _activeChannel.asStateFlow()

    private val _channelMessages = MutableStateFlow<List<ChannelMessage>>(emptyList())
    val channelMessages: StateFlow<List<ChannelMessage>> = _channelMessages.asStateFlow()

    private val _channelMembers = MutableStateFlow<List<ChannelMember>>(emptyList())
    val channelMembers: StateFlow<List<ChannelMember>> = _channelMembers.asStateFlow()

    private val _replyTarget = MutableStateFlow<ChatMessage?>(null)
    val replyTarget: StateFlow<ChatMessage?> = _replyTarget.asStateFlow()

    private val _editTarget = MutableStateFlow<ChatMessage?>(null)
    val editTarget: StateFlow<ChatMessage?> = _editTarget.asStateFlow()

    private val _peerTyping = MutableStateFlow(false)
    val peerTyping: StateFlow<Boolean> = _peerTyping.asStateFlow()

    private val _isRecordingVoice = MutableStateFlow(false)
    val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    private val _pendingVoicePreview = MutableStateFlow<Pair<File, Int>?>(null)
    val pendingVoicePreview: StateFlow<Pair<File, Int>?> = _pendingVoicePreview.asStateFlow()

    val recorderAmplitude: StateFlow<Float> = container.voiceRecorder.amplitude

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val recentEmojis: StateFlow<List<String>> = container.preferences.recentEmojisFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var recordJob: Job? = null
    private var typingClearJob: Job? = null
    private var lastTypingSentMs: Long = 0L

    init {
        viewModelScope.launch {
            container.realtimeClient.dbEvents.collect { evt ->
                when (evt.table) {
                    "chat_messages" -> {
                        val active = _activeConversation.value
                        if (active != null && evt.record.optString("conversation_id") == active.id) {
                            refreshActiveChat(active.id)
                        } else {
                            refreshInbox()
                        }
                    }
                    "conversations" -> refreshInbox()
                    "channel_messages" -> {
                        val active = _activeChannel.value
                        if (active != null && evt.record.optString("channel_id") == active.id) {
                            refreshActiveChannel(active.id)
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            container.realtimeClient.typingEvents.collect { evt ->
                val active = _activeConversation.value ?: return@collect
                val me = container.authProfileRepo.currentUserId
                if (evt.conversationId == active.id && evt.userId != me) {
                    _peerTyping.value = evt.isTyping
                    typingClearJob?.cancel()
                    if (evt.isTyping) {
                        typingClearJob = viewModelScope.launch {
                            delay(4000L)
                            _peerTyping.value = false
                        }
                    }
                }
            }
        }
    }

    fun refreshInbox() {
        viewModelScope.launch {
            _loading.value = true
            _error.value = null
            val prefs = container.preferences.preferencesFlow.firstOrNull()
            val convRes = container.messagingRepo.fetchConversations(
                pinnedIds = prefs?.pinnedConversationIds.orEmpty(),
                archivedIds = prefs?.archivedConversationIds.orEmpty(),
                mutedIds = prefs?.mutedConversationIds.orEmpty(),
            )
            val chanRes = container.messagingRepo.fetchChannels()
            if (convRes is AppResult.Success) _conversations.value = convRes.data
            if (chanRes is AppResult.Success) _channels.value = chanRes.data
            if (convRes is AppResult.Error && chanRes is AppResult.Error &&
                !com.example.data.remote.SupabaseConfig.isExpectedRlsOrMissing(convRes.code, convRes.message)
            ) {
                _error.value = convRes.message
            }
            _loading.value = false
        }
    }

    fun openConversation(conversation: Conversation) {
        _activeConversation.value = conversation
        _replyTarget.value = null
        _editTarget.value = null
        _peerTyping.value = false
        discardPendingVoicePreview()
        container.realtimeClient.subscribeTyping(conversation.id)
        refreshActiveChat(conversation.id)
    }

    fun openConversationWithPeer(peer: Profile, onReady: (Conversation) -> Unit) {
        viewModelScope.launch {
            when (val res = container.messagingRepo.getOrCreateConversation(peer.id)) {
                is AppResult.Success -> {
                    val conv = res.data.copy(peer = peer)
                    openConversation(conv)
                    onReady(conv)
                }
                is AppResult.Error -> _error.value = res.message
            }
        }
    }

    fun closeConversation() {
        cancelVoiceRecording()
        discardPendingVoicePreview()
        _activeConversation.value = null
        _chatMessages.value = emptyList()
        _peerTyping.value = false
    }

    fun notifyTyping(isTyping: Boolean) {
        val conv = _activeConversation.value ?: return
        val me = container.authProfileRepo.currentUserId ?: return
        val now = System.currentTimeMillis()
        if (isTyping && now - lastTypingSentMs < 1500L) return
        lastTypingSentMs = now
        container.realtimeClient.sendTypingBroadcast(conv.id, me, isTyping)
    }

    fun toggleConversationFlag(conversation: Conversation, flag: String) {
        val current = when (flag) {
            "pinned" -> conversation.isPinned
            "archived" -> conversation.isArchived
            "muted" -> conversation.isMuted
            else -> false
        }
        val next = !current
        _conversations.value = _conversations.value.map {
            if (it.id == conversation.id) {
                when (flag) {
                    "pinned" -> it.copy(isPinned = next)
                    "archived" -> it.copy(isArchived = next)
                    "muted" -> it.copy(isMuted = next)
                    else -> it
                }
            } else it
        }.sortedWith(compareByDescending<Conversation> { it.isPinned }.thenByDescending { it.lastMessageAt })

        viewModelScope.launch {
            container.preferences.setConversationFlag(flag, conversation.id, next)
        }
    }

    fun deleteConversation(conversation: Conversation) {
        _conversations.value = _conversations.value.filterNot { it.id == conversation.id }
        viewModelScope.launch {
            val res = container.messagingRepo.deleteConversation(conversation.id)
            if (res is AppResult.Error) {
                _error.value = res.message
                refreshInbox()
            }
        }
    }

    private fun refreshActiveChat(conversationId: String) {
        viewModelScope.launch {
            when (val res = container.messagingRepo.fetchMessages(conversationId)) {
                is AppResult.Success -> {
                    if (_activeConversation.value?.id != conversationId) return@launch
                    _chatMessages.value = res.data.distinctBy { it.id }
                    if (container.preferences.preferencesFlow.firstOrNull()?.readReceiptsEnabled != false) {
                        container.messagingRepo.markConversationRead(conversationId)
                    }
                }
                is AppResult.Error -> {
                    if (_activeConversation.value?.id == conversationId) _error.value = res.message
                }
            }
        }
    }

    fun clearError() {
        _error.value = null
    }

    fun recordRecentEmoji(emoji: String) {
        if (emoji.isBlank()) return
        viewModelScope.launch { container.preferences.recordRecentEmoji(emoji) }
    }

    fun setReplyTarget(msg: ChatMessage?) {
        _editTarget.value = null
        _replyTarget.value = msg
    }

    fun setEditTarget(msg: ChatMessage?) {
        _replyTarget.value = null
        _editTarget.value = msg
    }

    fun sendOrEditText(text: String) {
        val conv = _activeConversation.value ?: return
        if (text.isBlank()) return
        notifyTyping(false)
        val editing = _editTarget.value
        val replying = _replyTarget.value
        viewModelScope.launch {
            if (editing != null) {
                val res = container.messagingRepo.editMessage(editing.id, text)
                if (res is AppResult.Success) {
                    _chatMessages.value = _chatMessages.value.map {
                        if (it.id == editing.id) it.copy(content = text.trim(), isEdited = true) else it
                    }
                    _editTarget.value = null
                } else if (res is AppResult.Error) _error.value = res.message
            } else {
                when (val res = container.messagingRepo.sendTextMessage(conv.id, text, replying?.id)) {
                    is AppResult.Success -> {
                        _chatMessages.value = (_chatMessages.value + res.data).distinctBy { it.id }
                        updateConversationPreview(conv.id, text.trim())
                        _replyTarget.value = null
                        _error.value = null
                    }
                    is AppResult.Error -> _error.value = res.message
                }
            }
        }
    }

    fun forwardMessage(message: ChatMessage, targetConversation: Conversation) {
        viewModelScope.launch {
            val res = container.messagingRepo.sendTextMessage(
                conversationId = targetConversation.id,
                text = message.content,
                forwardedFromId = message.id,
            )
            if (res is AppResult.Success) {
                updateConversationPreview(targetConversation.id, message.content)
            } else if (res is AppResult.Error) {
                _error.value = res.message
            }
        }
    }

    fun toggleMessageReaction(message: ChatMessage, emoji: String) {
        val already = emoji in message.myReactions
        val nextCounts = message.reactions.toMutableMap()
        val nextMine = message.myReactions.toMutableSet()
        if (already) {
            nextMine.remove(emoji)
            val c = (nextCounts[emoji] ?: 1) - 1
            if (c <= 0) nextCounts.remove(emoji) else nextCounts[emoji] = c
        } else {
            nextMine.add(emoji)
            nextCounts[emoji] = (nextCounts[emoji] ?: 0) + 1
        }
        _chatMessages.value = _chatMessages.value.map {
            if (it.id == message.id) it.copy(reactions = nextCounts, myReactions = nextMine) else it
        }
        viewModelScope.launch {
            val res = container.messagingRepo.toggleMessageReaction(message.id, emoji, already)
            if (res is AppResult.Error) {
                _activeConversation.value?.let { refreshActiveChat(it.id) }
            }
        }
    }

    fun togglePinChatMessage(message: ChatMessage) {
        val next = !message.isPinned
        _chatMessages.value = _chatMessages.value.map {
            if (it.id == message.id) it.copy(isPinned = next) else it
        }
        viewModelScope.launch {
            val res = container.messagingRepo.togglePinMessage(message.id, next)
            if (res is AppResult.Error) {
                _chatMessages.value = _chatMessages.value.map {
                    if (it.id == message.id) message else it
                }
            }
        }
    }

    private fun updateConversationPreview(conversationId: String, preview: String) {
        _conversations.value = _conversations.value.map {
            if (it.id == conversationId) it.copy(lastMessage = preview.take(120)) else it
        }
    }

    fun sendAttachment(uri: Uri, mimeType: String, kind: MediaType) {
        val conv = _activeConversation.value ?: return
        viewModelScope.launch {
            when (val res = container.messagingRepo.sendMediaMessage(conv.id, uri, mimeType, kind)) {
                is AppResult.Success -> {
                    _chatMessages.value = (_chatMessages.value + res.data).distinctBy { it.id }
                    updateConversationPreview(conv.id, kind.name.lowercase().replaceFirstChar { it.uppercase() })
                    _error.value = null
                }
                is AppResult.Error -> _error.value = res.message
            }
        }
    }

    fun deleteMessageForMe(message: ChatMessage) {
        _chatMessages.value = _chatMessages.value.filterNot { it.id == message.id }
        viewModelScope.launch {
            val res = container.messagingRepo.deleteMessageForMe(message.id)
            if (res is AppResult.Error) _error.value = res.message
        }
    }

    fun deleteMessage(message: ChatMessage) {
        viewModelScope.launch {
            when (val res = container.messagingRepo.deleteMessageForEveryone(message.id)) {
                is AppResult.Success -> _chatMessages.value = _chatMessages.value.map {
                    if (it.id == message.id) it.copy(isDeleted = true, content = "") else it
                }
                is AppResult.Error -> _error.value = res.message
            }
        }
    }

    // ── Voice Note Recording with Preview Before Send ─────────────────────────

    fun startVoiceRecording() {
        discardPendingVoicePreview()
        val file = container.voiceRecorder.startRecording()
        if (file == null) {
            _error.value = "Unable to start microphone recorder."
            return
        }
        _isRecordingVoice.value = true
        _recordingSeconds.value = 0
        recordJob?.cancel()
        recordJob = viewModelScope.launch {
            var tick = 0
            while (isActive && _isRecordingVoice.value) {
                container.voiceRecorder.pollAmplitude()
                delay(120L)
                tick += 120
                if (tick >= 1000) {
                    _recordingSeconds.value += 1
                    tick = 0
                }
            }
        }
    }

    fun stopRecordingForPreview() {
        recordJob?.cancel()
        _isRecordingVoice.value = false
        val recorded = container.voiceRecorder.stopAndReturn() ?: return
        _pendingVoicePreview.value = recorded
    }

    fun sendPendingVoicePreview() {
        val conv = _activeConversation.value ?: return
        val recorded = _pendingVoicePreview.value ?: return
        _pendingVoicePreview.value = null
        viewModelScope.launch {
            when (val res = container.messagingRepo.sendVoiceFile(conv.id, recorded.first, recorded.second)) {
                is AppResult.Success -> {
                    _chatMessages.value = (_chatMessages.value + res.data).distinctBy { it.id }
                    updateConversationPreview(conv.id, "Voice message (${recorded.second}s)")
                    _error.value = null
                }
                is AppResult.Error -> _error.value = res.message
            }
            recorded.first.delete()
        }
    }

    fun discardPendingVoicePreview() {
        _pendingVoicePreview.value?.first?.delete()
        _pendingVoicePreview.value = null
    }

    fun stopAndSendVoiceRecording() {
        val conv = _activeConversation.value ?: return
        recordJob?.cancel()
        _isRecordingVoice.value = false
        val recorded = container.voiceRecorder.stopAndReturn() ?: return
        viewModelScope.launch {
            when (val res = container.messagingRepo.sendVoiceFile(conv.id, recorded.first, recorded.second)) {
                is AppResult.Success -> {
                    _chatMessages.value = (_chatMessages.value + res.data).distinctBy { it.id }
                    updateConversationPreview(conv.id, "Voice message (${recorded.second}s)")
                    _error.value = null
                }
                is AppResult.Error -> _error.value = res.message
            }
            recorded.first.delete()
        }
    }

    fun cancelVoiceRecording() {
        recordJob?.cancel()
        _isRecordingVoice.value = false
        _recordingSeconds.value = 0
        container.voiceRecorder.stopAndDiscard()
    }

    // ── Channels ───────────────────────────────────────────────────────────────

    fun openChannel(channel: Channel) {
        _activeChannel.value = channel
        refreshActiveChannel(channel.id)
        loadChannelMembers(channel.id)
    }

    fun closeChannel() {
        _activeChannel.value = null
        _channelMessages.value = emptyList()
        _channelMembers.value = emptyList()
    }

    private fun refreshActiveChannel(channelId: String) {
        viewModelScope.launch {
            when (val res = container.messagingRepo.fetchChannelMessages(channelId)) {
                is AppResult.Success -> if (_activeChannel.value?.id == channelId) {
                    _channelMessages.value = res.data.distinctBy { it.id }
                }
                is AppResult.Error -> if (_activeChannel.value?.id == channelId) _error.value = res.message
            }
        }
    }

    fun loadChannelMembers(channelId: String) {
        viewModelScope.launch {
            when (val res = container.messagingRepo.fetchChannelMembers(channelId)) {
                is AppResult.Success -> if (_activeChannel.value?.id == channelId) {
                    _channelMembers.value = res.data.distinctBy { it.userId }
                }
                is AppResult.Error -> Unit
            }
        }
    }

    fun sendChannelMessage(text: String, mediaUri: Uri? = null, isVideo: Boolean = false) {
        val channel = _activeChannel.value ?: return
        if (text.isBlank() && mediaUri == null) return
        viewModelScope.launch {
            when (val res = container.messagingRepo.sendChannelMessage(channel.id, text, mediaUri, isVideo)) {
                is AppResult.Success -> {
                    _channelMessages.value = (_channelMessages.value + res.data).distinctBy { it.id }
                    _error.value = null
                }
                is AppResult.Error -> _error.value = res.message
            }
        }
    }

    fun leaveActiveChannel(onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        val channel = _activeChannel.value ?: return
        viewModelScope.launch {
            when (val res = container.messagingRepo.leaveChannel(channel.id)) {
                is AppResult.Success -> {
                    _channels.value = _channels.value.filterNot { it.id == channel.id }
                    closeChannel()
                    onDone(true, null)
                }
                is AppResult.Error -> {
                    _error.value = res.message
                    onDone(false, res.message)
                }
            }
        }
    }

    fun togglePinMessage(msg: ChannelMessage) {
        viewModelScope.launch {
            val next = !msg.isPinned
            when (val res = container.messagingRepo.togglePinChannelMessage(msg.id, next)) {
                is AppResult.Success -> _channelMessages.value = _channelMessages.value.map {
                    if (it.id == msg.id) it.copy(isPinned = next) else it
                }
                is AppResult.Error -> _error.value = res.message
            }
        }
    }

    fun inviteMember(username: String, onDone: (Boolean, String?) -> Unit) {
        val channel = _activeChannel.value ?: return
        viewModelScope.launch {
            when (val res = container.messagingRepo.inviteMemberByUsername(channel.id, username)) {
                is AppResult.Error -> onDone(false, res.message)
                is AppResult.Success -> {
                    loadChannelMembers(channel.id)
                    onDone(true, null)
                }
            }
        }
    }

    fun updateMemberRole(member: ChannelMember, role: ChannelRole) {
        val channel = _activeChannel.value ?: return
        viewModelScope.launch {
            when (val res = container.messagingRepo.updateMemberRole(channel.id, member.userId, role)) {
                is AppResult.Success -> _channelMembers.value = _channelMembers.value.map {
                    if (it.userId == member.userId) it.copy(role = role) else it
                }
                is AppResult.Error -> _error.value = res.message
            }
        }
    }

    fun reset() {
        cancelVoiceRecording()
        discardPendingVoicePreview()
        typingClearJob?.cancel()
        _conversations.value = emptyList()
        _channels.value = emptyList()
        _activeConversation.value = null
        _chatMessages.value = emptyList()
        _activeChannel.value = null
        _channelMessages.value = emptyList()
        _channelMembers.value = emptyList()
        _replyTarget.value = null
        _editTarget.value = null
        _peerTyping.value = false
        _error.value = null
    }

    override fun onCleared() {
        super.onCleared()
        discardPendingVoicePreview()
        container.voiceRecorder.stopAndDiscard()
    }
}
