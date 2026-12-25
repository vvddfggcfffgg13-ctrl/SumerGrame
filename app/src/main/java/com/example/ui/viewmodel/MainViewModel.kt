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
import com.example.domain.AppConfig
import com.example.domain.AppNotification
import com.example.domain.AppResult
import com.example.domain.CallLogEntry
import com.example.domain.CallPhase
import com.example.domain.CallType
import com.example.domain.DiagnosticItem
import com.example.domain.MediaQuality
import com.example.domain.PrivacyScope
import com.example.domain.Profile
import com.example.domain.SavedAccountMeta
import com.example.domain.StoryPrivacy
import com.example.domain.UserSettings
import com.example.domain.VerificationRequest
import com.example.domain.VoiceCallSession
import com.example.media.CacheStorageHelper
import com.example.ui.theme.ThemeMode
import io.livekit.android.room.Room
import io.livekit.android.room.track.VideoTrack
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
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

    private val _savedAccounts = MutableStateFlow<List<SavedAccountMeta>>(container.authProfileRepo.getSavedAccounts())
    val savedAccounts: StateFlow<List<SavedAccountMeta>> = _savedAccounts.asStateFlow()

    private val _appConfig = MutableStateFlow(AppConfig())
    val appConfig: StateFlow<AppConfig> = _appConfig.asStateFlow()

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    private val _diagnostics = MutableStateFlow<List<DiagnosticItem>>(emptyList())
    val diagnostics: StateFlow<List<DiagnosticItem>> = _diagnostics.asStateFlow()

    private val _diagnosticsRunning = MutableStateFlow(false)
    val diagnosticsRunning: StateFlow<Boolean> = _diagnosticsRunning.asStateFlow()

    private val _blockedIds = MutableStateFlow<Set<String>>(emptySet())
    val blockedIds: StateFlow<Set<String>> = _blockedIds.asStateFlow()

    private val _blockedProfiles = MutableStateFlow<List<Profile>>(emptyList())
    val blockedProfiles: StateFlow<List<Profile>> = _blockedProfiles.asStateFlow()

    private val _myVerificationRequests = MutableStateFlow<List<VerificationRequest>>(emptyList())
    val myVerificationRequests: StateFlow<List<VerificationRequest>> = _myVerificationRequests.asStateFlow()

    private val _callLogs = MutableStateFlow<List<CallLogEntry>>(emptyList())
    val callLogs: StateFlow<List<CallLogEntry>> = _callLogs.asStateFlow()

    private val _cacheSizeFormatted = MutableStateFlow("0 B")
    val cacheSizeFormatted: StateFlow<String> = _cacheSizeFormatted.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _appUnlocked = MutableStateFlow(true)
    val appUnlocked: StateFlow<Boolean> = _appUnlocked.asStateFlow()

    private val _viewedProfile = MutableStateFlow<Profile?>(null)
    val viewedProfile: StateFlow<Profile?> = _viewedProfile.asStateFlow()

    private val _callSession = MutableStateFlow(VoiceCallSession())
    val callSession: StateFlow<VoiceCallSession> = _callSession.asStateFlow()

    private var callTimerJob: Job? = null

    val realtimeConnected: StateFlow<Boolean> = container.realtimeClient.connected
    val localVideoTrack: StateFlow<VideoTrack?> = container.liveKitManager.localVideoTrack
    val remoteVideoTrack: StateFlow<VideoTrack?> = container.liveKitManager.remoteVideoTrack
    val activeLiveKitRoom: Room?
        get() = container.liveKitManager.currentRoom

    init {
        refreshCacheSize()
        viewModelScope.launch {
            val prefs = container.preferences.preferencesFlow.firstOrNull()
            if (prefs?.appLockEnabled == true && container.authProfileRepo.currentSession != null) {
                _appUnlocked.value = false
            }
        }
        if (container.authProfileRepo.currentSession != null) {
            viewModelScope.launch {
                when (container.authProfileRepo.restoreSession()) {
                    is AppResult.Success -> {
                        _authState.value = AuthUiState(
                            isAuthenticated = true,
                            keyConfigured = SupabaseConfig.isConfigured,
                        )
                        loadUserScopedData()
                    }
                    is AppResult.Error -> {
                        if (container.authProfileRepo.currentSession == null) {
                            _authState.value = AuthUiState(
                                isAuthenticated = false,
                                keyConfigured = SupabaseConfig.isConfigured,
                            )
                        } else {
                            loadUserScopedData()
                        }
                    }
                }
            }
        } else {
            refreshAppConfig()
        }
        observeCallSignals()
        observeLiveKitState()
        observeRealtimeEvents()
    }

    private fun loadUserScopedData() {
        _savedAccounts.value = container.authProfileRepo.getSavedAccounts()
        refreshProfile()
        refreshNotifications()
        refreshBlockedUsers()
        refreshAppConfig()
        refreshMyVerifications()
        refreshCallLogs()
        syncSettingsFromServer()
    }

    fun unlockApp() {
        _appUnlocked.value = true
    }

    fun refreshAppConfig() {
        viewModelScope.launch {
            container.authProfileRepo.fetchAppConfig()?.let { _appConfig.value = it }
        }
    }

    private fun observeRealtimeEvents() {
        viewModelScope.launch {
            container.realtimeClient.dbEvents.collect { evt ->
                when (evt.table) {
                    "notifications" -> if (_authState.value.isAuthenticated) refreshNotifications()
                    "app_config" -> refreshAppConfig()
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
                                callType = signal.callType,
                                isCameraEnabled = signal.callType == CallType.VIDEO,
                                phase = CallPhase.INCOMING_RINGING,
                            )
                        }
                    }
                    "accept" -> {
                        if (_callSession.value.callId == signal.callId && _callSession.value.phase == CallPhase.OUTGOING_RINGING) {
                            joinLiveKitRoom(_callSession.value.roomName, _callSession.value.isVideoCall)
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

    fun signIn(identifier: String, password: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null, infoMessage = null)
            when (val res = container.authProfileRepo.signIn(identifier, password)) {
                is AppResult.Error -> _authState.value = _authState.value.copy(isLoading = false, error = res.message)
                is AppResult.Success -> {
                    _authState.value = AuthUiState(isAuthenticated = true, keyConfigured = SupabaseConfig.isConfigured)
                    _appUnlocked.value = true
                    loadUserScopedData()
                }
            }
        }
    }

    fun signUp(email: String, password: String, username: String, displayName: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null, infoMessage = null)
            when (val res = container.authProfileRepo.signUp(email, password, username, displayName)) {
                is AppResult.Error -> _authState.value = _authState.value.copy(isLoading = false, error = res.message)
                is AppResult.Success -> {
                    when (res.data) {
                        is SignUpOutcome.SignedIn -> {
                            _authState.value = AuthUiState(isAuthenticated = true, keyConfigured = SupabaseConfig.isConfigured)
                            _appUnlocked.value = true
                            loadUserScopedData()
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

    fun changePassword(newPassword: String, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            when (val res = container.authProfileRepo.changePassword(newPassword)) {
                is AppResult.Error -> onDone(false, res.message)
                is AppResult.Success -> onDone(true, null)
            }
        }
    }

    fun changeEmail(newEmail: String, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            when (val res = container.authProfileRepo.changeEmail(newEmail)) {
                is AppResult.Error -> onDone(false, res.message)
                is AppResult.Success -> onDone(true, null)
            }
        }
    }

    fun signOutOtherDevices(onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            when (val res = container.authProfileRepo.signOutOtherDevices()) {
                is AppResult.Error -> onDone(false, res.message)
                is AppResult.Success -> onDone(true, null)
            }
        }
    }

    // ── Multi-Account Switching (Strictly Isolated) ────────────────────────────

    fun prepareAddAccount(onResetCaches: () -> Unit) {
        endVoiceCall(sendSignal = false)
        onResetCaches()
        _myProfile.value = null
        _notifications.value = emptyList()
        _blockedIds.value = emptySet()
        _blockedProfiles.value = emptyList()
        _callLogs.value = emptyList()
        _myVerificationRequests.value = emptyList()
        container.authProfileRepo.prepareAddAccount()
        _authState.value = AuthUiState(isAuthenticated = false, keyConfigured = SupabaseConfig.isConfigured)
    }

    fun switchAccount(userId: String, onResetCaches: () -> Unit) {
        if (userId == container.authProfileRepo.currentUserId) return
        viewModelScope.launch {
            endVoiceCall(sendSignal = false)
            onResetCaches()
            _myProfile.value = null
            _notifications.value = emptyList()
            _blockedIds.value = emptySet()
            _blockedProfiles.value = emptyList()
            _callLogs.value = emptyList()
            _myVerificationRequests.value = emptyList()
            when (val res = container.authProfileRepo.switchToAccount(userId)) {
                is AppResult.Success -> {
                    _authState.value = AuthUiState(isAuthenticated = true, keyConfigured = SupabaseConfig.isConfigured)
                    loadUserScopedData()
                    _bannerMessage.value = "Switched account."
                }
                is AppResult.Error -> {
                    _savedAccounts.value = container.authProfileRepo.getSavedAccounts()
                    _bannerMessage.value = res.message
                    if (container.authProfileRepo.currentSession == null) {
                        _authState.value = AuthUiState(isAuthenticated = false, keyConfigured = SupabaseConfig.isConfigured)
                    }
                }
            }
        }
    }

    fun removeAccount(userId: String, onResetCaches: () -> Unit) {
        viewModelScope.launch {
            val isCurrent = userId == container.authProfileRepo.currentUserId
            if (isCurrent) {
                endVoiceCall(sendSignal = false)
                onResetCaches()
            }
            val next = container.authProfileRepo.removeSavedAccount(userId)
            _savedAccounts.value = container.authProfileRepo.getSavedAccounts()
            if (isCurrent) {
                _myProfile.value = null
                _notifications.value = emptyList()
                _blockedIds.value = emptySet()
                _blockedProfiles.value = emptyList()
                if (next != null) {
                    _authState.value = AuthUiState(isAuthenticated = true, keyConfigured = SupabaseConfig.isConfigured)
                    loadUserScopedData()
                } else {
                    _authState.value = AuthUiState(isAuthenticated = false, keyConfigured = SupabaseConfig.isConfigured)
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            endVoiceCall(sendSignal = false)
            container.authProfileRepo.signOut()
            _myProfile.value = null
            _notifications.value = emptyList()
            _blockedIds.value = emptySet()
            _blockedProfiles.value = emptyList()
            _callLogs.value = emptyList()
            _myVerificationRequests.value = emptyList()
            _savedAccounts.value = container.authProfileRepo.getSavedAccounts()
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
                is AppResult.Success -> {
                    _myProfile.value = res.data
                    _savedAccounts.value = container.authProfileRepo.getSavedAccounts()
                }
                is AppResult.Error -> {
                    if (_myProfile.value == null) {
                        val fallback = container.authProfileRepo.currentSession?.email?.substringBefore("@").orEmpty().ifBlank { "member" }
                        _myProfile.value = Profile(id = uid, username = fallback, displayName = fallback)
                    }
                }
            }
        }
    }

    fun openUserProfile(profile: Profile) {
        _viewedProfile.value = profile
        viewModelScope.launch {
            val res = container.authProfileRepo.getProfile(profile.id)
            if (res is AppResult.Success && _viewedProfile.value?.id == profile.id) {
                _viewedProfile.value = res.data.copy(isBlocked = profile.id in _blockedIds.value)
            }
        }
    }

    fun closeUserProfile() {
        _viewedProfile.value = null
    }

    fun toggleFollowViewedProfile() {
        val target = _viewedProfile.value ?: return
        val next = !target.isFollowing
        _viewedProfile.value = target.copy(
            isFollowing = next,
            followersCount = (target.followersCount + if (next) 1 else -1).coerceAtLeast(0),
        )
        viewModelScope.launch {
            val res = container.authProfileRepo.toggleFollow(target.id, target.isFollowing)
            if (res is AppResult.Error) _viewedProfile.value = target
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
                    _savedAccounts.value = container.authProfileRepo.getSavedAccounts()
                    onComplete(true, null)
                }
            }
        }
    }

    fun updateProfile(
        firstName: String,
        lastName: String,
        username: String,
        bio: String,
        avatarUri: Uri?,
        coverUri: Uri?,
        onComplete: (Boolean, String?) -> Unit,
    ) {
        viewModelScope.launch {
            when (val res = container.authProfileRepo.updateProfile(firstName, lastName, username, bio, avatarUri, coverUri)) {
                is AppResult.Error -> onComplete(false, res.message)
                is AppResult.Success -> {
                    _myProfile.value = res.data
                    _savedAccounts.value = container.authProfileRepo.getSavedAccounts()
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
            _notifications.value = _notifications.value.map { it.copy(isRead = true) }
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

    // ── Verification Requests ─────────────────────────────────────────────────

    fun refreshMyVerifications() {
        viewModelScope.launch {
            when (val res = container.authProfileRepo.fetchMyVerificationRequests()) {
                is AppResult.Success -> _myVerificationRequests.value = res.data
                is AppResult.Error -> Unit
            }
        }
    }

    fun submitVerificationRequest(category: String, reason: String, referenceUrl: String?, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            when (val res = container.authProfileRepo.submitVerificationRequest(category, reason, referenceUrl)) {
                is AppResult.Error -> onDone(false, res.message)
                is AppResult.Success -> {
                    refreshMyVerifications()
                    onDone(true, null)
                }
            }
        }
    }

    // ── Persistent Blocks ─────────────────────────────────────────────────────

    fun refreshBlockedUsers() {
        viewModelScope.launch {
            val ids = container.authProfileRepo.fetchBlockedUserIds()
            _blockedIds.value = ids
            if (ids.isNotEmpty()) {
                when (val r = container.authProfileRepo.fetchBlockedProfiles()) {
                    is AppResult.Success -> _blockedProfiles.value = r.data
                    is AppResult.Error -> Unit
                }
            } else {
                _blockedProfiles.value = emptyList()
            }
        }
    }

    fun toggleBlockUser(userId: String) {
        val currentlyBlocked = userId in _blockedIds.value
        viewModelScope.launch {
            when (val res = container.authProfileRepo.toggleBlock(userId, currentlyBlocked)) {
                is AppResult.Success -> {
                    val nowBlocked = res.data
                    _blockedIds.value = if (nowBlocked) _blockedIds.value + userId else _blockedIds.value - userId
                    _viewedProfile.value = _viewedProfile.value?.let {
                        if (it.id == userId) it.copy(isBlocked = nowBlocked) else it
                    }
                    _bannerMessage.value = if (nowBlocked) "User blocked." else "User unblocked."
                    refreshBlockedUsers()
                }
                is AppResult.Error -> _bannerMessage.value = res.message
            }
        }
    }

    fun submitReport(targetType: String, targetId: String, reason: String, details: String = "") {
        viewModelScope.launch {
            when (val res = container.authProfileRepo.submitReport(targetType, targetId, reason, details)) {
                is AppResult.Success -> _bannerMessage.value = "Report submitted for review."
                is AppResult.Error -> _bannerMessage.value = res.message
            }
        }
    }

    // ── Settings & Preferences (Local + Server Sync) ──────────────────────────

    private fun syncSettingsFromServer() {
        viewModelScope.launch {
            val remote = container.authProfileRepo.fetchUserSettings() ?: return@launch
            container.preferences.setAllowMessagesFrom(remote.allowMessagesFrom)
            container.preferences.setDefaultStoryPrivacy(remote.defaultStoryPrivacy)
            container.preferences.setAllowCommentsFrom(remote.allowCommentsFrom)
            container.preferences.setAllowMentionsFrom(remote.allowMentionsFrom)
            container.preferences.setShowLastSeen(remote.showLastSeen)
            container.preferences.setShowOnlineStatus(remote.showOnlineStatus)
            container.preferences.setReadReceipts(remote.readReceiptsEnabled)
            container.preferences.setNotifyMessages(remote.notifyMessages)
            container.preferences.setNotifyCalls(remote.notifyCalls)
            container.preferences.setNotifySocial(remote.notifySocial)
            container.preferences.setNotifySystem(remote.notifySystem)
            container.preferences.setHiddenWords(remote.hiddenWords)
        }
    }

    private fun pushSettingsToServer() {
        val p = preferences.value
        viewModelScope.launch {
            container.authProfileRepo.upsertUserSettings(
                UserSettings(
                    allowMessagesFrom = p.allowMessagesFrom,
                    defaultStoryPrivacy = p.defaultStoryPrivacy,
                    allowCommentsFrom = p.allowCommentsFrom,
                    allowMentionsFrom = p.allowMentionsFrom,
                    showLastSeen = p.showLastSeen,
                    showOnlineStatus = p.showOnlineStatus,
                    readReceiptsEnabled = p.readReceiptsEnabled,
                    notifyMessages = p.notifyMessages,
                    notifyCalls = p.notifyCalls,
                    notifySocial = p.notifySocial,
                    notifySystem = p.notifySystem,
                    hiddenWords = p.hiddenWords,
                )
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.preferences.setThemeMode(mode) }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch { container.preferences.setLanguage(code) }
    }

    fun setFontScaleMultiplier(scale: Float) {
        viewModelScope.launch { container.preferences.setFontScaleMultiplier(scale) }
    }

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setReduceMotion(enabled) }
    }

    fun setReduceTransparency(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setReduceTransparency(enabled) }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.setAppLockEnabled(enabled)
            if (!enabled) _appUnlocked.value = true
        }
    }

    fun setMediaQuality(quality: MediaQuality) {
        viewModelScope.launch { container.preferences.setMediaQuality(quality) }
    }

    fun setReadReceipts(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.setReadReceipts(enabled)
            pushSettingsToServer()
        }
    }

    fun setShowOnlineStatus(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.setShowOnlineStatus(enabled)
            container.authProfileRepo.setOnlineStatus(enabled)
            pushSettingsToServer()
        }
    }

    fun setShowLastSeen(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.setShowLastSeen(enabled)
            pushSettingsToServer()
        }
    }

    fun setPrivateAccount(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.setPrivateAccount(enabled)
            container.authProfileRepo.setPrivateAccount(enabled)
        }
    }

    fun setAllowMessagesFrom(scope: PrivacyScope) {
        viewModelScope.launch {
            container.preferences.setAllowMessagesFrom(scope)
            pushSettingsToServer()
        }
    }

    fun setDefaultStoryPrivacy(privacy: StoryPrivacy) {
        viewModelScope.launch {
            container.preferences.setDefaultStoryPrivacy(privacy)
            pushSettingsToServer()
        }
    }

    fun setAllowCommentsFrom(scope: PrivacyScope) {
        viewModelScope.launch {
            container.preferences.setAllowCommentsFrom(scope)
            pushSettingsToServer()
        }
    }

    fun setPrivacyCalls(scope: PrivacyScope) {
        viewModelScope.launch {
            container.preferences.setPrivacyCalls(scope)
            val res = container.authProfileRepo.updatePrivacyCalls(scope)
            if (res is AppResult.Success) {
                _myProfile.value = _myProfile.value?.copy(privacyCalls = scope)
            }
        }
    }

    fun setNotifyCategory(category: String, enabled: Boolean) {
        viewModelScope.launch {
            when (category) {
                "messages" -> container.preferences.setNotifyMessages(enabled)
                "calls" -> container.preferences.setNotifyCalls(enabled)
                "social" -> container.preferences.setNotifySocial(enabled)
                "system" -> container.preferences.setNotifySystem(enabled)
            }
            pushSettingsToServer()
        }
    }

    fun setHiddenWords(wordsCsv: String) {
        val list = wordsCsv.split(",", "\n", "،").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        viewModelScope.launch {
            container.preferences.setHiddenWords(list)
            pushSettingsToServer()
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { CacheStorageHelper.cacheSizeBytes(container.application) }
            _cacheSizeFormatted.value = CacheStorageHelper.formatBytes(bytes)
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            val remaining = withContext(Dispatchers.IO) { CacheStorageHelper.clearCache(container.application) }
            _cacheSizeFormatted.value = CacheStorageHelper.formatBytes(remaining)
            _bannerMessage.value = "Cache cleared."
        }
    }

    // ── LiveKit 1-to-1 Voice & Video Calls ────────────────────────────────────

    fun refreshCallLogs() {
        viewModelScope.launch {
            when (val res = container.messagingRepo.fetchCallLogs()) {
                is AppResult.Success -> _callLogs.value = res.data
                is AppResult.Error -> Unit
            }
        }
    }

    fun startVoiceCall(peer: Profile) = startCall(peer, CallType.VOICE)

    fun startVideoCall(peer: Profile) = startCall(peer, CallType.VIDEO)

    fun startCall(peer: Profile, callType: CallType) {
        val me = _myProfile.value ?: return
        if (peer.id == me.id) return
        if (!peer.canReceiveCallFrom(callerIsFollower = peer.isFollowing)) {
            _bannerMessage.value = when (peer.privacyCalls) {
                PrivacyScope.NOBODY -> "This user has disabled incoming calls."
                PrivacyScope.FOLLOWERS -> "This user only accepts calls from followers."
                PrivacyScope.EVERYONE -> "Unable to place call."
            }
            return
        }
        val callId = UUID.randomUUID().toString()
        val roomName = "sg_call_${minOf(me.id, peer.id).take(8)}_${maxOf(me.id, peer.id).take(8)}_${System.currentTimeMillis() % 10000}"
        val peerLabel = peer.resolvedFullName
        val myLabel = me.resolvedFullName
        _callSession.value = VoiceCallSession(
            callId = callId,
            roomName = roomName,
            peerId = peer.id,
            peerName = peerLabel,
            peerAvatarUrl = peer.avatarUrl,
            isIncoming = false,
            callType = callType,
            isCameraEnabled = callType == CallType.VIDEO,
            isSpeakerOn = callType == CallType.VIDEO,
            phase = CallPhase.OUTGOING_RINGING,
        )
        viewModelScope.launch {
            container.callDiagnosticsRepo.signalVoiceCall("invite", peer.id, roomName, callId, callType)
            container.realtimeClient.sendCallBroadcast(
                peer.id,
                IncomingCallSignal(callId, roomName, me.id, myLabel, me.avatarUrl, "invite", callType),
            )
            joinLiveKitRoom(roomName, callType == CallType.VIDEO)
        }
    }

    fun acceptIncomingCall() {
        val session = _callSession.value
        if (session.phase != CallPhase.INCOMING_RINGING) return
        val me = _myProfile.value ?: return
        viewModelScope.launch {
            container.callDiagnosticsRepo.signalVoiceCall("accept", session.peerId, session.roomName, session.callId, session.callType)
            container.realtimeClient.sendCallBroadcast(
                session.peerId,
                IncomingCallSignal(session.callId, session.roomName, me.id, me.displayName, me.avatarUrl, "accept", session.callType),
            )
            joinLiveKitRoom(session.roomName, session.isVideoCall)
        }
    }

    fun declineIncomingCall() {
        val session = _callSession.value
        val me = _myProfile.value
        viewModelScope.launch {
            container.callDiagnosticsRepo.signalVoiceCall("reject", session.peerId, session.roomName, session.callId, session.callType)
            if (me != null) {
                container.realtimeClient.sendCallBroadcast(
                    session.peerId,
                    IncomingCallSignal(session.callId, session.roomName, me.id, me.displayName, me.avatarUrl, "reject", session.callType),
                )
            }
            if (session.peerId.isNotBlank()) {
                container.messagingRepo.recordCallLog(session.peerId, session.callType, "declined", 0, isOutgoing = false)
                refreshCallLogs()
            }
            resetCallState()
        }
    }

    private fun joinLiveKitRoom(roomName: String, video: Boolean) {
        val activeCallId = _callSession.value.callId
        if (activeCallId.isBlank()) return
        viewModelScope.launch {
            _callSession.value = _callSession.value.copy(phase = CallPhase.CONNECTING, statusMessage = null)
            val displayName = _myProfile.value?.displayName ?: "SumerGram User"
            when (val tokenRes = container.callDiagnosticsRepo.fetchLiveKitToken(roomName, displayName, video = video)) {
                is AppResult.Error -> {
                    if (_callSession.value.callId == activeCallId && _callSession.value.phase != CallPhase.IDLE) {
                        _callSession.value = _callSession.value.copy(
                            phase = CallPhase.FAILED,
                            statusMessage = tokenRes.message,
                        )
                    }
                }
                is AppResult.Success -> {
                    if (_callSession.value.callId != activeCallId || _callSession.value.phase == CallPhase.IDLE) return@launch
                    val result = container.liveKitManager.connectRoom(tokenRes.data.url, tokenRes.data.token, enableVideo = video)
                    if (_callSession.value.callId != activeCallId || _callSession.value.phase == CallPhase.IDLE) {
                        container.liveKitManager.disconnect()
                        return@launch
                    }
                    if (result.isSuccess) {
                        _callSession.value = _callSession.value.copy(
                            phase = CallPhase.CONNECTED,
                            isCameraEnabled = video,
                            statusMessage = null,
                        )
                        startCallTimer()
                    } else {
                        _callSession.value = _callSession.value.copy(
                            phase = CallPhase.FAILED,
                            statusMessage = result.exceptionOrNull()?.message ?: "Call room failed.",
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

    fun toggleCallCamera() {
        val next = !_callSession.value.isCameraEnabled
        _callSession.value = _callSession.value.copy(isCameraEnabled = next)
        viewModelScope.launch { container.liveKitManager.setCameraEnabled(next) }
    }

    fun switchCallCamera() {
        val nextFront = !_callSession.value.isFrontCamera
        _callSession.value = _callSession.value.copy(isFrontCamera = nextFront)
        container.liveKitManager.switchCamera()
    }

    fun endVoiceCall(sendSignal: Boolean = true) {
        val session = _callSession.value
        val me = _myProfile.value
        callTimerJob?.cancel()
        container.liveKitManager.disconnect()
        if (session.peerId.isNotBlank()) {
            viewModelScope.launch {
                if (sendSignal) {
                    container.callDiagnosticsRepo.signalVoiceCall("hangup", session.peerId, session.roomName, session.callId, session.callType)
                    if (me != null) {
                        container.realtimeClient.sendCallBroadcast(
                            session.peerId,
                            IncomingCallSignal(session.callId, session.roomName, me.id, me.displayName, me.avatarUrl, "hangup", session.callType),
                        )
                    }
                }
                val status = if (session.durationSeconds > 0) "ended" else if (session.phase == CallPhase.FAILED) "failed" else "missed"
                container.messagingRepo.recordCallLog(session.peerId, session.callType, status, session.durationSeconds, !session.isIncoming)
                refreshCallLogs()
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
        modelClass.isAssignableFrom(AdminViewModel::class.java) -> AdminViewModel(container) as T
        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
