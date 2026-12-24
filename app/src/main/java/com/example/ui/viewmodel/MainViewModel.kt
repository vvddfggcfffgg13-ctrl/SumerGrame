package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.UserPreferences
import com.example.data.remote.IncomingCallSignal
import com.example.data.remote.SupabaseConfig
import com.example.data.repository.SignUpOutcome
import com.example.domain.AppNotification
import com.example.domain.AppResult
import com.example.domain.CallPhase
import com.example.domain.DiagnosticItem
import com.example.domain.Profile
import com.example.domain.VoiceCallSession
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class AuthUiState(
    val isAuthenticated: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val infoMessage: String? = null,
    val keyConfigured: Boolean = true,
)

class MainViewModel(private val container: AppContainer) : ViewModel() {
    val preferences: StateFlow<UserPreferences> = container.preferences.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    private val _authState = MutableStateFlow(
        AuthUiState(
            isAuthenticated = container.authProfileRepo.currentSession != null,
            keyConfigured = SupabaseConfig.isConfigured,
        )
    )
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _myProfile = MutableStateFlow<Profile?>(null)
    val myProfile: StateFlow<Profile?> = _myProfile.asStateFlow()

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    private val _diagnostics = MutableStateFlow<List<DiagnosticItem>>(emptyList())
    val diagnostics: StateFlow<List<DiagnosticItem>> = _diagnostics.asStateFlow()

    private val _diagnosticsRunning = MutableStateFlow(false)
    val diagnosticsRunning: StateFlow<Boolean> = _diagnosticsRunning.asStateFlow()

    private val _blockedIds = MutableStateFlow<Set<String>>(emptySet())
    val blockedIds: StateFlow<Set<String>> = _blockedIds.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _callSession = MutableStateFlow(VoiceCallSession())
    val callSession: StateFlow<VoiceCallSession> = _callSession.asStateFlow()

    private var callTimerJob: Job? = null

    val realtimeConnected: StateFlow<Boolean> = container.realtimeClient.connected

    init {
        if (container.authProfileRepo.currentSession != null) {
            viewModelScope.launch {
                when (container.authProfileRepo.restoreSession()) {
                    is AppResult.Success -> {
                        _authState.value = AuthUiState(
                            isAuthenticated = true,
                            keyConfigured = SupabaseConfig.isConfigured,
                        )
                        refreshProfile()
                        refreshNotifications()
                    }
                    is AppResult.Error -> {
                        if (container.authProfileRepo.currentSession == null) {
                            _authState.value = AuthUiState(
                                isAuthenticated = false,
                                keyConfigured = SupabaseConfig.isConfigured,
                            )
                        } else {
                            refreshProfile()
                            refreshNotifications()
                        }
                    }
                }
            }
        }
        observeCallSignals()
        observeLiveKitState()
        observeRealtimeNotifications()
    }

    private fun observeRealtimeNotifications() {
        viewModelScope.launch {
            container.realtimeClient.dbEvents.collect { evt ->
                if (evt.table == "notifications" && _authState.value.isAuthenticated) {
                    refreshNotifications()
                }
            }
        }
    }

    private fun observeCallSignals() {
        viewModelScope.launch {
            container.realtimeClient.callSignals.collect { signal ->
                when (signal.action) {
                    "invite" -> {
                        if (_callSession.value.phase == CallPhase.IDLE) {
                            _callSession.value = VoiceCallSession(
                                callId = signal.callId,
                                roomName = signal.roomName,
                                peerId = signal.callerId,
                                peerName = signal.callerName.ifBlank { "SumerGram User" },
                                peerAvatarUrl = signal.callerAvatarUrl,
                                isIncoming = true,
                                phase = CallPhase.INCOMING_RINGING,
                            )
                        }
                    }
                    "accept" -> {
                        if (_callSession.value.callId == signal.callId && _callSession.value.phase == CallPhase.OUTGOING_RINGING) {
                            joinLiveKitAudio(_callSession.value.roomName)
                        }
                    }
                    "reject", "hangup" -> {
                        if (signal.callId.isNotBlank() && _callSession.value.callId == signal.callId) {
                            endVoiceCall(sendSignal = false)
                        }
                    }
                }
            }
        }
    }

    private fun observeLiveKitState() {
        viewModelScope.launch {
            container.liveKitManager.reconnecting.collect { reconnecting ->
                if (reconnecting && _callSession.value.phase == CallPhase.CONNECTED) {
                    _callSession.value = _callSession.value.copy(phase = CallPhase.RECONNECTING)
                } else if (!reconnecting && _callSession.value.phase == CallPhase.RECONNECTING) {
                    _callSession.value = _callSession.value.copy(phase = CallPhase.CONNECTED)
                }
            }
        }
        viewModelScope.launch {
            container.liveKitManager.error.collect { err ->
                if (!err.isNullOrBlank() && _callSession.value.phase != CallPhase.IDLE) {
                    _callSession.value = _callSession.value.copy(phase = CallPhase.FAILED, statusMessage = err)
                }
            }
        }
    }

    fun showBanner(message: String?) {
        _bannerMessage.value = message
    }

    fun clearAuthFeedback() {
        _authState.value = _authState.value.copy(error = null, infoMessage = null)
    }

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null, infoMessage = null)
            when (val res = container.authProfileRepo.signIn(email, password)) {
                is AppResult.Error -> {
                    _authState.value = _authState.value.copy(isLoading = false, error = res.message)
                }
                is AppResult.Success -> {
                    _authState.value = AuthUiState(isAuthenticated = true, keyConfigured = SupabaseConfig.isConfigured)
                    refreshProfile()
                    refreshNotifications()
                }
            }
        }
    }

    fun signUp(email: String, password: String, username: String, displayName: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null, infoMessage = null)
            when (val res = container.authProfileRepo.signUp(email, password, username, displayName)) {
                is AppResult.Error -> {
                    _authState.value = _authState.value.copy(isLoading = false, error = res.message)
                }
                is AppResult.Success -> {
                    when (res.data) {
                        is SignUpOutcome.SignedIn -> {
                            _authState.value = AuthUiState(isAuthenticated = true, keyConfigured = SupabaseConfig.isConfigured)
                            refreshProfile()
                            refreshNotifications()
                        }
                        SignUpOutcome.EmailVerificationRequired -> {
                            _authState.value = _authState.value.copy(
                                isLoading = false,
                                infoMessage = "Verification email sent. Confirm your address, then sign in.",
                            )
                        }
                    }
                }
            }
        }
    }

    fun resetPassword(email: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null, infoMessage = null)
            when (val res = container.authProfileRepo.resetPassword(email)) {
                is AppResult.Error -> _authState.value = _authState.value.copy(isLoading = false, error = res.message)
                is AppResult.Success -> _authState.value = _authState.value.copy(
                    isLoading = false,
                    infoMessage = "Password reset link sent to your email.",
                )
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            endVoiceCall(sendSignal = false)
            container.authProfileRepo.signOut()
            _myProfile.value = null
            _notifications.value = emptyList()
            _authState.value = AuthUiState(isAuthenticated = false, keyConfigured = SupabaseConfig.isConfigured)
        }
    }

    fun refreshProfile() {
        val uid = container.authProfileRepo.currentUserId ?: return
        viewModelScope.launch {
            val res = when (val first = container.authProfileRepo.getProfile(uid)) {
                is AppResult.Success -> first
                is AppResult.Error -> {
                    if (first.code == 404) container.authProfileRepo.ensureProfileRowForCurrentUser()
                    else first
                }
            }
            when (res) {
                is AppResult.Success -> _myProfile.value = res.data
                is AppResult.Error -> {
                    if (_myProfile.value == null) {
                        val fallback = container.authProfileRepo.currentSession?.email?.substringBefore("@").orEmpty().ifBlank { "member" }
                        _myProfile.value = Profile(id = uid, username = fallback, displayName = fallback)
                    }
                }
            }
        }
    }

    fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarUri: Uri?,
        coverUri: Uri?,
        onComplete: (Boolean, String?) -> Unit,
    ) {
        viewModelScope.launch {
            when (val res = container.authProfileRepo.updateProfile(displayName, username, bio, avatarUri, coverUri)) {
                is AppResult.Error -> onComplete(false, res.message)
                is AppResult.Success -> {
                    _myProfile.value = res.data
                    onComplete(true, null)
                }
            }
        }
    }

    fun refreshNotifications() {
        viewModelScope.launch {
            when (val res = container.messagingRepo.fetchNotifications()) {
                is AppResult.Success -> _notifications.value = res.data
                is AppResult.Error -> Unit
            }
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            val before = _notifications.value
            _notifications.value = before.map { it.copy(isRead = true) }
            container.messagingRepo.markAllNotificationsRead()
        }
    }

    fun runDiagnostics() {
        viewModelScope.launch {
            _diagnosticsRunning.value = true
            _diagnostics.value = container.callDiagnosticsRepo.runLiveDiagnostics()
            _diagnosticsRunning.value = false
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.preferences.setThemeMode(mode) }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch { container.preferences.setLanguage(code) }
    }

    fun setReadReceipts(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setReadReceipts(enabled) }
    }

    fun setShowOnlineStatus(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.setShowOnlineStatus(enabled)
            container.authProfileRepo.setOnlineStatus(enabled)
        }
    }

    fun setPrivateAccount(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.setPrivateAccount(enabled)
            container.authProfileRepo.setPrivateAccount(enabled)
        }
    }

    fun toggleBlockUser(userId: String) {
        val current = _blockedIds.value
        _blockedIds.value = if (userId in current) current - userId else current + userId
        _bannerMessage.value = if (userId in _blockedIds.value) "User blocked locally." else "User unblocked."
    }

    fun submitReport(targetType: String, targetId: String, reason: String) {
        viewModelScope.launch {
            when (val res = container.authProfileRepo.submitReport(targetType, targetId, reason)) {
                is AppResult.Success -> _bannerMessage.value = "Report submitted for review."
                is AppResult.Error -> _bannerMessage.value = res.message
            }
        }
    }

    // ── LiveKit 1-to-1 Voice Calls ─────────────────────────────────────────────

    fun startVoiceCall(peer: Profile) {
        val me = _myProfile.value ?: return
        val callId = UUID.randomUUID().toString()
        val roomName = "sg_call_${minOf(me.id, peer.id).take(8)}_${maxOf(me.id, peer.id).take(8)}_${System.currentTimeMillis() % 10000}"
        _callSession.value = VoiceCallSession(
            callId = callId,
            roomName = roomName,
            peerId = peer.id,
            peerName = peer.displayName,
            peerAvatarUrl = peer.avatarUrl,
            isIncoming = false,
            phase = CallPhase.OUTGOING_RINGING,
        )
        viewModelScope.launch {
            container.callDiagnosticsRepo.signalVoiceCall("invite", peer.id, roomName, callId)
            container.realtimeClient.sendCallBroadcast(
                peer.id,
                IncomingCallSignal(callId, roomName, me.id, me.displayName, me.avatarUrl, "invite"),
            )
            joinLiveKitAudio(roomName)
        }
    }

    fun acceptIncomingCall() {
        val session = _callSession.value
        if (session.phase != CallPhase.INCOMING_RINGING) return
        val me = _myProfile.value ?: return
        viewModelScope.launch {
            container.callDiagnosticsRepo.signalVoiceCall("accept", session.peerId, session.roomName, session.callId)
            container.realtimeClient.sendCallBroadcast(
                session.peerId,
                IncomingCallSignal(session.callId, session.roomName, me.id, me.displayName, me.avatarUrl, "accept"),
            )
            joinLiveKitAudio(session.roomName)
        }
    }

    fun declineIncomingCall() {
        val session = _callSession.value
        val me = _myProfile.value
        viewModelScope.launch {
            container.callDiagnosticsRepo.signalVoiceCall("reject", session.peerId, session.roomName, session.callId)
            if (me != null) {
                container.realtimeClient.sendCallBroadcast(
                    session.peerId,
                    IncomingCallSignal(session.callId, session.roomName, me.id, me.displayName, me.avatarUrl, "reject"),
                )
            }
            resetCallState()
        }
    }

    private fun joinLiveKitAudio(roomName: String) {
        val activeCallId = _callSession.value.callId
        if (activeCallId.isBlank()) return
        viewModelScope.launch {
            _callSession.value = _callSession.value.copy(phase = CallPhase.CONNECTING, statusMessage = null)
            val displayName = _myProfile.value?.displayName ?: "SumerGram User"
            when (val tokenRes = container.callDiagnosticsRepo.fetchLiveKitToken(roomName, displayName)) {
                is AppResult.Error -> {
                    if (_callSession.value.callId == activeCallId && _callSession.value.phase != CallPhase.IDLE) {
                        _callSession.value = _callSession.value.copy(
                            phase = CallPhase.FAILED,
                            statusMessage = tokenRes.message,
                        )
                    }
                }
                is AppResult.Success -> {
                    if (_callSession.value.callId != activeCallId || _callSession.value.phase == CallPhase.IDLE) {
                        return@launch
                    }
                    val result = container.liveKitManager.connectAudioRoom(tokenRes.data.url, tokenRes.data.token)
                    if (_callSession.value.callId != activeCallId || _callSession.value.phase == CallPhase.IDLE) {
                        container.liveKitManager.disconnect()
                        return@launch
                    }
                    if (result.isSuccess) {
                        _callSession.value = _callSession.value.copy(phase = CallPhase.CONNECTED, statusMessage = null)
                        startCallTimer()
                    } else {
                        _callSession.value = _callSession.value.copy(
                            phase = CallPhase.FAILED,
                            statusMessage = result.exceptionOrNull()?.message ?: "Audio room failed.",
                        )
                    }
                }
            }
        }
    }

    fun toggleCallMute() {
        val next = !_callSession.value.isMuted
        _callSession.value = _callSession.value.copy(isMuted = next)
        viewModelScope.launch { container.liveKitManager.setMuted(next) }
    }

    fun toggleCallSpeaker() {
        val next = !_callSession.value.isSpeakerOn
        _callSession.value = _callSession.value.copy(isSpeakerOn = next)
        container.liveKitManager.setSpeakerEnabled(next)
    }

    fun endVoiceCall(sendSignal: Boolean = true) {
        val session = _callSession.value
        val me = _myProfile.value
        callTimerJob?.cancel()
        container.liveKitManager.disconnect()
        if (sendSignal && session.peerId.isNotBlank()) {
            viewModelScope.launch {
                container.callDiagnosticsRepo.signalVoiceCall("hangup", session.peerId, session.roomName, session.callId)
                if (me != null) {
                    container.realtimeClient.sendCallBroadcast(
                        session.peerId,
                        IncomingCallSignal(session.callId, session.roomName, me.id, me.displayName, me.avatarUrl, "hangup"),
                    )
                }
            }
        }
        resetCallState()
    }

    private fun startCallTimer() {
        callTimerJob?.cancel()
        callTimerJob = viewModelScope.launch {
            while (isActive && _callSession.value.phase != CallPhase.IDLE) {
                delay(1000L)
                _callSession.value = _callSession.value.copy(
                    durationSeconds = _callSession.value.durationSeconds + 1
                )
            }
        }
    }

    private fun resetCallState() {
        callTimerJob?.cancel()
        _callSession.value = VoiceCallSession()
    }

    override fun onCleared() {
        super.onCleared()
        container.liveKitManager.disconnect()
    }
}

class MainViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(MainViewModel::class.java) -> MainViewModel(container) as T
        modelClass.isAssignableFrom(SocialViewModel::class.java) -> SocialViewModel(container) as T
        modelClass.isAssignableFrom(MessagingViewModel::class.java) -> MessagingViewModel(container) as T
        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
