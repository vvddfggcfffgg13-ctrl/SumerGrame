package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.CallPhase
import com.example.domain.CallType
import com.example.domain.NotificationKind
import com.example.domain.Post
import com.example.domain.Profile
import com.example.domain.Story
import com.example.ui.components.BiometricLockOverlay
import com.example.ui.components.GlassBottomNavBar
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.NavTabItem
import com.example.ui.components.SumerGramSplashOverlay
import com.example.ui.components.SumerTelegramShell
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.ChannelRoomScreen
import com.example.ui.screens.ChatsInboxScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.CreateScreen
import com.example.ui.screens.DirectChatScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotificationsOverlay
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StoryViewerOverlay
import com.example.ui.screens.UserProfileOverlay
import com.example.ui.screens.VerificationRequestSheet
import com.example.ui.screens.VoiceCallOverlay
import com.example.ui.theme.SGMotion
import com.example.ui.theme.SumerGramTheme
import com.example.ui.theme.SumerTheme
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.MainViewModelFactory
import com.example.ui.viewmodel.MessagingViewModel
import com.example.ui.viewmodel.SocialViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private object Routes {
    const val CONTACTS = "contacts"
    const val CALLS = "calls"
    const val CREATE = "create"
    const val CHATS = "chats"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SumerGramApp).container
        setContent {
            val factory = remember { MainViewModelFactory(container) }
            val mainVm: MainViewModel = viewModel(factory = factory)
            val socialVm: SocialViewModel = viewModel(factory = factory)
            val messagingVm: MessagingViewModel = viewModel(factory = factory)
            val adminVm: AdminViewModel = viewModel(factory = factory)

            val prefs by mainVm.preferences.collectAsStateWithLifecycle()
            val isArabic = prefs.languageCode == "ar"

            val baseContext = LocalContext.current
            val localizedContext = remember(baseContext, prefs.languageCode) {
                val locale = Locale.forLanguageTag(prefs.languageCode)
                Locale.setDefault(locale)
                val config = Configuration(baseContext.resources.configuration).apply {
                    setLocale(locale)
                    setLayoutDirection(locale)
                }
                baseContext.createConfigurationContext(config)
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity,
                LocalLifecycleOwner provides this@MainActivity,
                LocalViewModelStoreOwner provides this@MainActivity,
            ) {
                SumerGramTheme(
                    themeMode = prefs.themeMode,
                    isArabic = isArabic,
                    reduceMotion = prefs.reduceMotion,
                    reduceTransparency = prefs.reduceTransparency,
                    fontScaleMultiplier = prefs.fontScaleMultiplier,
                ) {
                    var showSplash by remember { mutableStateOf(true) }
                    var useTelegramGlassShell by remember { mutableStateOf(true) }

                    Box(modifier = Modifier.fillMaxSize()) {
                        if (useTelegramGlassShell) {
                            SumerTelegramShell(
                                onPublishPost = { caption ->
                                    mainVm.showBanner("تم تجهيز المنشور: $caption")
                                    useTelegramGlassShell = false
                                }
                            )
                        } else {
                            SumerGramRoot(
                                mainVm = mainVm,
                                socialVm = socialVm,
                                messagingVm = messagingVm,
                                adminVm = adminVm,
                            )
                        }

                        SumerGramSplashOverlay(
                            visible = showSplash,
                            onFinished = { showSplash = false },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SumerGramRoot(
    mainVm: MainViewModel,
    socialVm: SocialViewModel,
    messagingVm: MessagingViewModel,
    adminVm: AdminViewModel,
) {
    val authState by mainVm.authState.collectAsStateWithLifecycle()
    val prefs by mainVm.preferences.collectAsStateWithLifecycle()
    val myProfile by mainVm.myProfile.collectAsStateWithLifecycle()
    val savedAccounts by mainVm.savedAccounts.collectAsStateWithLifecycle()
    val appConfig by mainVm.appConfig.collectAsStateWithLifecycle()
    val appUnlocked by mainVm.appUnlocked.collectAsStateWithLifecycle()
    val viewedProfile by mainVm.viewedProfile.collectAsStateWithLifecycle()
    val notifications by mainVm.notifications.collectAsStateWithLifecycle()
    val diagnostics by mainVm.diagnostics.collectAsStateWithLifecycle()
    val diagnosticsRunning by mainVm.diagnosticsRunning.collectAsStateWithLifecycle()
    val blockedIds by mainVm.blockedIds.collectAsStateWithLifecycle()
    val blockedProfiles by mainVm.blockedProfiles.collectAsStateWithLifecycle()
    val myVerifications by mainVm.myVerificationRequests.collectAsStateWithLifecycle()
    val callLogs by mainVm.callLogs.collectAsStateWithLifecycle()
    val cacheSizeFormatted by mainVm.cacheSizeFormatted.collectAsStateWithLifecycle()
    val bannerMessage by mainVm.bannerMessage.collectAsStateWithLifecycle()
    val callSession by mainVm.callSession.collectAsStateWithLifecycle()
    val localVideoTrack by mainVm.localVideoTrack.collectAsStateWithLifecycle()
    val remoteVideoTrack by mainVm.remoteVideoTrack.collectAsStateWithLifecycle()
    val realtimeConnected by mainVm.realtimeConnected.collectAsStateWithLifecycle()

    val feedState by socialVm.feedState.collectAsStateWithLifecycle()
    val comments by socialVm.comments.collectAsStateWithLifecycle()
    val commentsLoading by socialVm.commentsLoading.collectAsStateWithLifecycle()
    val storyViewers by socialVm.storyViewers.collectAsStateWithLifecycle()
    val storyViewersLoading by socialVm.storyViewersLoading.collectAsStateWithLifecycle()
    val exploreQuery by socialVm.exploreQuery.collectAsStateWithLifecycle()
    val explorePosts by socialVm.explorePosts.collectAsStateWithLifecycle()
    val explorePeople by socialVm.explorePeople.collectAsStateWithLifecycle()
    val exploreChannels by socialVm.exploreChannels.collectAsStateWithLifecycle()
    val exploreLoading by socialVm.exploreLoading.collectAsStateWithLifecycle()
    val myPosts by socialVm.myPosts.collectAsStateWithLifecycle()
    val userProfilePosts by socialVm.userProfilePosts.collectAsStateWithLifecycle()
    val savedPosts by socialVm.savedPosts.collectAsStateWithLifecycle()
    val followList by socialVm.followList.collectAsStateWithLifecycle()
    val isPublishing by socialVm.isPublishing.collectAsStateWithLifecycle()
    val uploadProgress by socialVm.uploadProgress.collectAsStateWithLifecycle()

    val conversations by messagingVm.conversations.collectAsStateWithLifecycle()
    val channels by messagingVm.channels.collectAsStateWithLifecycle()
    val activeConversation by messagingVm.activeConversation.collectAsStateWithLifecycle()
    val chatMessages by messagingVm.chatMessages.collectAsStateWithLifecycle()
    val activeChannel by messagingVm.activeChannel.collectAsStateWithLifecycle()
    val channelMessages by messagingVm.channelMessages.collectAsStateWithLifecycle()
    val channelMembers by messagingVm.channelMembers.collectAsStateWithLifecycle()
    val peerTyping by messagingVm.peerTyping.collectAsStateWithLifecycle()
    val replyTarget by messagingVm.replyTarget.collectAsStateWithLifecycle()
    val editTarget by messagingVm.editTarget.collectAsStateWithLifecycle()
    val isRecordingVoice by messagingVm.isRecordingVoice.collectAsStateWithLifecycle()
    val recordingSeconds by messagingVm.recordingSeconds.collectAsStateWithLifecycle()
    val recorderAmplitude by messagingVm.recorderAmplitude.collectAsStateWithLifecycle()
    val pendingVoicePreview by messagingVm.pendingVoicePreview.collectAsStateWithLifecycle()
    val inboxLoading by messagingVm.loading.collectAsStateWithLifecycle()
    val inboxError by messagingVm.error.collectAsStateWithLifecycle()
    val recentEmojis by messagingVm.recentEmojis.collectAsStateWithLifecycle()

    val adminStats by adminVm.stats.collectAsStateWithLifecycle()
    val adminUsers by adminVm.users.collectAsStateWithLifecycle()
    val adminVerifications by adminVm.verifications.collectAsStateWithLifecycle()
    val adminReports by adminVm.reports.collectAsStateWithLifecycle()
    val adminAuditLogs by adminVm.auditLogs.collectAsStateWithLifecycle()
    val adminLoading by adminVm.loading.collectAsStateWithLifecycle()
    val adminMessage by adminVm.message.collectAsStateWithLifecycle()
    val migrationPreview by adminVm.migrationPreview.collectAsStateWithLifecycle()
    val migrationReport by adminVm.migrationReport.collectAsStateWithLifecycle()
    val migrationRunning by adminVm.migrationRunning.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()
    val appContext = LocalContext.current
    val micDeniedMsg = stringResource(R.string.chat_voice_permission_needed)
    var pendingCall by remember { mutableStateOf<Pair<Profile, CallType>?>(null) }
    var isRefreshingProfile by remember { mutableStateOf(false) }

    val callPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val pending = pendingCall
        pendingCall = null
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micOk && pending != null) {
            mainVm.startCall(pending.first, pending.second)
        } else if (!micOk) {
            mainVm.showBanner(micDeniedMsg)
        }
    }

    val startCallChecked: (Profile, CallType) -> Unit = { peer, callType ->
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (callType == CallType.VIDEO && ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            mainVm.startCall(peer, callType)
        } else {
            pendingCall = peer to callType
            callPermLauncher.launch(needed.toTypedArray())
        }
    }

    var currentRoute by remember { mutableStateOf(Routes.CHATS) }
    var createInitialTab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var showProfileOverlay by remember { mutableStateOf(false) }
    var showFeedOverlay by remember { mutableStateOf(false) }
    var showExploreOverlay by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var showVerificationSheet by remember { mutableStateOf(false) }
    var showAdminDashboard by remember { mutableStateOf(false) }
    var activeStory by remember { mutableStateOf<Story?>(null) }
    var pendingCommentPost by remember { mutableStateOf<Post?>(null) }
    var callsRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(bannerMessage) {
        bannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            mainVm.showBanner(null)
        }
    }

    LaunchedEffect(authState.isAuthenticated) {
        if (authState.isAuthenticated) {
            socialVm.refreshFeed()
            socialVm.searchExplore()
            messagingVm.refreshInbox()
            mainVm.refreshCallLogs()
        } else {
            socialVm.reset()
            messagingVm.reset()
            currentRoute = Routes.CHATS
            showSettings = false
            showProfileOverlay = false
            showFeedOverlay = false
            showExploreOverlay = false
            showNotifications = false
            showVerificationSheet = false
            showAdminDashboard = false
            activeStory = null
            pendingCommentPost = null
            mainVm.closeUserProfile()
        }
    }

    LaunchedEffect(myProfile?.id) {
        myProfile?.id?.let { uid ->
            socialVm.loadProfilePosts(uid)
            socialVm.loadSavedPosts()
        }
    }

    LaunchedEffect(viewedProfile?.id) {
        viewedProfile?.id?.let { uid ->
            socialVm.loadOtherUserPosts(uid)
        }
    }

    val glass = SumerTheme.glass

    if (!authState.isAuthenticated) {
        AuthScreen(
            state = authState,
            onSignIn = mainVm::signIn,
            onSignUp = mainVm::signUp,
            onResetPassword = mainVm::resetPassword,
            onClearFeedback = mainVm::clearAuthFeedback,
        )
        return
    }

    if (prefs.appLockEnabled && !appUnlocked) {
        BiometricLockOverlay(onUnlocked = mainVm::unlockApp)
        return
    }

    if (appConfig.maintenanceMode && myProfile?.isDeveloper != true) {
        LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Rounded.Construction, contentDescription = null, tint = glass.warning, modifier = Modifier.size(54.dp))
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.maintenance_title), style = MaterialTheme.typography.headlineSmall, color = glass.textPrimary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = appConfig.maintenanceMessage.ifBlank { stringResource(R.string.maintenance_default_body) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(22.dp))
                GlassPrimaryButton(text = stringResource(R.string.action_retry), onClick = mainVm::refreshAppConfig)
            }
        }
        return
    }

    val resetCaches = {
        socialVm.reset()
        messagingVm.reset()
    }

    val navItems = listOf(
        NavTabItem(
            Routes.CONTACTS,
            stringResource(R.string.nav_contacts),
            Icons.Rounded.Contacts,
            Icons.Outlined.Contacts,
            testTag = "nav_contacts",
        ),
        NavTabItem(
            Routes.CALLS,
            stringResource(R.string.nav_calls),
            Icons.Rounded.Call,
            Icons.Outlined.Call,
            testTag = "nav_calls",
        ),
        NavTabItem(
            Routes.CREATE,
            stringResource(R.string.nav_post),
            Icons.Rounded.Add,
            Icons.Rounded.Add,
            testTag = "nav_create",
            isProminentCenter = true,
        ),
        NavTabItem(
            Routes.CHATS,
            stringResource(R.string.nav_chats),
            Icons.Rounded.ChatBubble,
            Icons.Outlined.ChatBubbleOutline,
            badgeCount = conversations.sumOf { it.unreadCount },
            testTag = "nav_chats",
        ),
        NavTabItem(
            Routes.SETTINGS,
            stringResource(R.string.nav_settings),
            Icons.Rounded.Settings,
            Icons.Outlined.Settings,
            testTag = "nav_settings",
        ),
    )

    val saveableStateHolder = rememberSaveableStateHolder()

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 840.dp

            val reduceMotion = SumerTheme.reduceMotion
            val mainContent: @Composable () -> Unit = {
                AnimatedContent(
                    targetState = currentRoute,
                    transitionSpec = {
                        SGMotion.fadeTween<Float>(reduceMotion, 180).let { spec ->
                            fadeIn(spec) togetherWith fadeOut(spec)
                        }
                    },
                    label = "main_tabs",
                ) { route ->
                    saveableStateHolder.SaveableStateProvider(route) {
                        when (route) {
                            Routes.CONTACTS -> ContactsScreen(
                                query = exploreQuery,
                                people = explorePeople,
                                loading = exploreLoading,
                                myUserId = myProfile?.id,
                                blockedIds = blockedIds,
                                onQueryChange = socialVm::searchExplore,
                                onRefresh = { socialVm.searchExplore(exploreQuery) },
                                onOpenUserProfile = mainVm::openUserProfile,
                                onMessageUser = { user ->
                                    messagingVm.openConversationWithPeer(user) { currentRoute = Routes.CHATS }
                                },
                                onCallUser = { user -> startCallChecked(user, CallType.VOICE) },
                                onVideoCallUser = { user -> startCallChecked(user, CallType.VIDEO) },
                                onToggleFollow = socialVm::toggleFollow,
                                onOpenFeed = { showFeedOverlay = true },
                                onOpenExplore = { showExploreOverlay = true },
                                contentBottomPadding = if (isExpanded) 24.dp else 108.dp,
                            )
                            Routes.CALLS -> CallsScreen(
                                callLogs = callLogs,
                                conversations = conversations,
                                myUserId = myProfile?.id,
                                refreshing = callsRefreshing,
                                onRefresh = {
                                    uiScope.launch {
                                        callsRefreshing = true
                                        try {
                                            mainVm.refreshCallLogs()
                                            delay(300)
                                        } finally {
                                            callsRefreshing = false
                                        }
                                    }
                                },
                                onStartVoiceCall = { peer -> startCallChecked(peer, CallType.VOICE) },
                                onStartVideoCall = { peer -> startCallChecked(peer, CallType.VIDEO) },
                                onOpenUserProfile = mainVm::openUserProfile,
                                contentBottomPadding = if (isExpanded) 24.dp else 108.dp,
                            )
                            Routes.CREATE -> CreateScreen(
                                isPublishing = isPublishing,
                                uploadProgress = uploadProgress,
                                initialTab = createInitialTab,
                                defaultStoryPrivacy = prefs.defaultStoryPrivacy,
                                onPublishPostMulti = { caption, items, aspect, visibility, isSpoiler, done ->
                                    socialVm.publishPostMulti(
                                        caption = caption,
                                        mediaItems = items,
                                        aspectRatio = aspect,
                                        ownerUsername = myProfile?.username.orEmpty(),
                                        visibility = visibility,
                                        isSpoiler = isSpoiler,
                                        onDone = done,
                                    )
                                },
                                onPublishStory = socialVm::publishStory,
                                onCreateChannel = { name, username, desc, isPrivate, done ->
                                    socialVm.createChannel(
                                        name = name,
                                        description = desc,
                                        isPrivate = isPrivate,
                                        username = username,
                                        visibility = if (isPrivate) "private" else "public",
                                        onDone = done,
                                    )
                                },
                                onCancelUpload = socialVm::cancelUpload,
                                onShowMessage = mainVm::showBanner,
                                onSuccessNavigateHome = {
                                    createInitialTab = 0
                                    currentRoute = Routes.CHATS
                                    showFeedOverlay = true
                                },
                                contentBottomPadding = if (isExpanded) 24.dp else 108.dp,
                            )
                            Routes.CHATS -> ChatsInboxScreen(
                                conversations = conversations,
                                channels = channels,
                                callLogs = callLogs,
                                loading = inboxLoading,
                                error = inboxError,
                                realtimeConnected = realtimeConnected,
                                onRefresh = { messagingVm.refreshInbox(); mainVm.refreshCallLogs() },
                                onOpenConversation = messagingVm::openConversation,
                                onOpenChannel = messagingVm::openChannel,
                                onToggleConversationFlag = messagingVm::toggleConversationFlag,
                                onDeleteConversation = messagingVm::deleteConversation,
                                onCallFromLog = startCallChecked,
                                onOpenFeed = { showFeedOverlay = true },
                                contentBottomPadding = if (isExpanded) 24.dp else 108.dp,
                            )
                            Routes.SETTINGS -> SettingsScreen(
                                preferences = prefs,
                                currentUserId = myProfile?.id,
                                profile = myProfile,
                                unreadNotificationsCount = notifications.count { !it.isRead },
                                showBackButton = false,
                                contentBottomPadding = if (isExpanded) 24.dp else 112.dp,
                                savedAccounts = savedAccounts,
                                blockedProfiles = blockedProfiles,
                                blockedCount = blockedIds.size,
                                cacheSizeFormatted = cacheSizeFormatted,
                                isDeveloper = myProfile?.isDeveloper == true,
                                onBack = {},
                                onOpenProfile = {
                                    mainVm.refreshCacheSize()
                                    showProfileOverlay = true
                                },
                                onOpenNotifications = { mainVm.refreshNotifications(); showNotifications = true },
                                onOpenVerification = { mainVm.refreshMyVerifications(); showVerificationSheet = true },
                                onOpenAdminDashboard = { showAdminDashboard = true },
                                onSetTheme = mainVm::setThemeMode,
                                onSetLanguage = mainVm::setLanguage,
                                onSetFontScale = mainVm::setFontScaleMultiplier,
                                onSetReduceMotion = mainVm::setReduceMotion,
                                onSetReduceTransparency = mainVm::setReduceTransparency,
                                onSetAppLock = mainVm::setAppLockEnabled,
                                onSetPrivate = mainVm::setPrivateAccount,
                                onSetReadReceipts = mainVm::setReadReceipts,
                                onSetOnlineStatus = mainVm::setShowOnlineStatus,
                                onSetShowLastSeen = mainVm::setShowLastSeen,
                                onSetAllowMessagesFrom = mainVm::setAllowMessagesFrom,
                                onSetDefaultStoryPrivacy = mainVm::setDefaultStoryPrivacy,
                                onSetAllowCommentsFrom = mainVm::setAllowCommentsFrom,
                                onSetPrivacyCalls = mainVm::setPrivacyCalls,
                                onSetHiddenWords = mainVm::setHiddenWords,
                                onSetNotifyCategory = mainVm::setNotifyCategory,
                                onSetMediaQuality = mainVm::setMediaQuality,
                                onClearCache = mainVm::clearCache,
                                onUnblockUser = mainVm::toggleBlockUser,
                                onAddAccount = { mainVm.prepareAddAccount(resetCaches) },
                                onSwitchAccount = { uid -> mainVm.switchAccount(uid, resetCaches) },
                                onRemoveAccount = { uid -> mainVm.removeAccount(uid, resetCaches) },
                                onChangeEmail = mainVm::changeEmail,
                                onChangePassword = mainVm::changePassword,
                                onSignOutOtherDevices = mainVm::signOutOtherDevices,
                                onShowMessage = mainVm::showBanner,
                                onSignOut = {
                                    resetCaches()
                                    mainVm.signOut()
                                },
                            )
                        }
                    }
                }
            }

            if (isExpanded) {
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = glass.glassFill,
                        contentColor = glass.textPrimary,
                        modifier = Modifier.fillMaxHeight().width(86.dp),
                    ) {
                        Spacer(Modifier.height(20.dp))
                        navItems.forEach { item ->
                            NavigationRailItem(
                                selected = currentRoute == item.route,
                                onClick = {
                                    if (item.route == Routes.CREATE) createInitialTab = 0
                                    currentRoute = item.route
                                },
                                icon = {
                                    Icon(
                                        if (currentRoute == item.route) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                    )
                                },
                                label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = glass.accent,
                                    selectedTextColor = glass.accent,
                                    unselectedIconColor = glass.textSecondary,
                                    unselectedTextColor = glass.textSecondary,
                                    indicatorColor = glass.accent.copy(alpha = 0.14f),
                                ),
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) { mainContent() }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    mainContent()
                    GlassBottomNavBar(
                        items = navItems,
                        currentRoute = currentRoute,
                        onSelect = {
                            if (it.route == Routes.CREATE) createInitialTab = 0
                            currentRoute = it.route
                        },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }

            if (showFeedOverlay) {
                LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
                    HomeScreen(
                        feedState = feedState,
                        myProfile = myProfile,
                        unreadNotificationsCount = notifications.count { !it.isRead },
                        comments = comments,
                        commentsLoading = commentsLoading,
                        blockedIds = blockedIds,
                        hiddenWords = prefs.hiddenWords,
                        announcementBanner = appConfig.announcementBanner,
                        onRefresh = { socialVm.refreshFeed(silent = true); mainVm.refreshAppConfig() },
                        onLoadMore = socialVm::loadMorePosts,
                        onOpenNotifications = { mainVm.refreshNotifications(); showNotifications = true },
                        onOpenCreateStory = {
                            showFeedOverlay = false
                            createInitialTab = 1
                            currentRoute = Routes.CREATE
                        },
                        onOpenStory = { activeStory = it },
                        onOpenUserProfile = mainVm::openUserProfile,
                        onLikePost = socialVm::toggleLike,
                        onSavePost = socialVm::toggleSave,
                        onOpenComments = { socialVm.openComments(it.id) },
                        onAddComment = { postId, text ->
                            socialVm.addComment(postId, text, onError = { err -> mainVm.showBanner(err) })
                        },
                        onDeleteComment = socialVm::deleteComment,
                        onBlockUser = mainVm::toggleBlockUser,
                        onReportPost = { postId, reason -> mainVm.submitReport("post", postId, reason) },
                        onEditPost = { post, newText ->
                            socialVm.updatePost(post.id, newText) { ok, err ->
                                mainVm.showBanner(if (ok) "Post updated" else err)
                            }
                        },
                        onDeletePost = { post ->
                            socialVm.deletePost(post.id) { ok, err ->
                                mainVm.showBanner(if (ok) "Post deleted" else err)
                            }
                        },
                        onTogglePinPost = { post ->
                            socialVm.togglePinPost(post) { ok, err ->
                                mainVm.showBanner(if (ok) "Updated pin state" else err)
                            }
                        },
                        onNavigateExplore = {
                            showFeedOverlay = false
                            showExploreOverlay = true
                        },
                        externalCommentPost = pendingCommentPost,
                        onExternalCommentHandled = { pendingCommentPost = null },
                        onBack = { showFeedOverlay = false },
                        contentBottomPadding = 32.dp,
                    )
                }
            }

            if (showExploreOverlay) {
                LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
                    ExploreScreen(
                        query = exploreQuery,
                        posts = explorePosts,
                        people = explorePeople,
                        channels = exploreChannels,
                        loading = exploreLoading,
                        myUserId = myProfile?.id,
                        blockedIds = blockedIds,
                        onQueryChange = socialVm::searchExplore,
                        onToggleFollow = socialVm::toggleFollow,
                        onOpenUserProfile = mainVm::openUserProfile,
                        onMessageUser = { user ->
                            showExploreOverlay = false
                            messagingVm.openConversationWithPeer(user) { currentRoute = Routes.CHATS }
                        },
                        onCallUser = { user -> startCallChecked(user, CallType.VOICE) },
                        onVideoCallUser = { user -> startCallChecked(user, CallType.VIDEO) },
                        onAutoLoad = { socialVm.searchExplore("") },
                        onJoinChannel = { channel ->
                            socialVm.joinChannel(channel) { ok, err ->
                                mainVm.showBanner(if (ok) "Joined ${channel.name}" else err)
                                if (ok) messagingVm.refreshInbox()
                            }
                        },
                        onOpenChannel = { channel ->
                            showExploreOverlay = false
                            messagingVm.openChannel(channel)
                            currentRoute = Routes.CHATS
                        },
                        onBack = { showExploreOverlay = false },
                        contentBottomPadding = 32.dp,
                    )
                }
            }

            if (showProfileOverlay) {
                LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
                    ProfileScreen(
                        profile = myProfile,
                        myPosts = myPosts,
                        savedPosts = savedPosts,
                        followList = followList,
                        isRefreshing = isRefreshingProfile,
                        onRefreshProfile = {
                            uiScope.launch {
                                isRefreshingProfile = true
                                try {
                                    mainVm.refreshAppConfig()
                                    myProfile?.id?.let { uid ->
                                        socialVm.loadProfilePosts(uid)
                                        socialVm.loadSavedPosts()
                                    }
                                    delay(350)
                                } finally {
                                    isRefreshingProfile = false
                                }
                            }
                        },
                        onOpenSettings = { showProfileOverlay = false; currentRoute = Routes.SETTINGS },
                        onOpenNotifications = { mainVm.refreshNotifications(); showNotifications = true },
                        onOpenVerification = { mainVm.refreshMyVerifications(); showVerificationSheet = true },
                        onOpenAdminDashboard = { showAdminDashboard = true },
                        onLoadFollowers = { myProfile?.id?.let(socialVm::loadFollowers) },
                        onLoadFollowing = { myProfile?.id?.let(socialVm::loadFollowing) },
                        onUpdateProfile = mainVm::updateProfile,
                        onUpdateProfileNames = { first, last, username, bio, avatar, cover, done ->
                            mainVm.updateProfile(first, last, username, bio, avatar, cover, done)
                        },
                        onLikePost = socialVm::toggleLike,
                        onSavePost = socialVm::toggleSave,
                        onCommentPost = { post ->
                            showProfileOverlay = false
                            pendingCommentPost = post
                            socialVm.openComments(post.id)
                            showFeedOverlay = true
                        },
                        onReportPost = { post -> mainVm.submitReport("post", post.id, "Reported from profile") },
                        onBlockUser = mainVm::toggleBlockUser,
                        onEditPost = { post, newText ->
                            socialVm.updatePost(post.id, newText) { ok, err ->
                                mainVm.showBanner(if (ok) "Post updated" else err)
                            }
                        },
                        onDeletePost = { post ->
                            socialVm.deletePost(post.id) { ok, err ->
                                mainVm.showBanner(if (ok) "Post deleted" else err)
                            }
                        },
                        onTogglePinPost = { post ->
                            socialVm.togglePinPost(post) { ok, err ->
                                mainVm.showBanner(if (ok) "Updated pin state" else err)
                            }
                        },
                        onShowMessage = mainVm::showBanner,
                        onBack = { showProfileOverlay = false },
                        contentBottomPadding = 32.dp,
                    )
                }
            }

            activeConversation?.let { conv ->
                DirectChatScreen(
                    conversation = conv,
                    conversations = conversations,
                    messages = chatMessages,
                    myUserId = myProfile?.id.orEmpty(),
                    peerTyping = peerTyping,
                    replyTarget = replyTarget,
                    editTarget = editTarget,
                    isRecording = isRecordingVoice,
                    recordingSeconds = recordingSeconds,
                    recorderAmplitude = recorderAmplitude,
                    pendingVoicePreview = pendingVoicePreview,
                    recentEmojis = recentEmojis,
                    onEmojiUsed = messagingVm::recordRecentEmoji,
                    onTyping = messagingVm::notifyTyping,
                    onBack = messagingVm::closeConversation,
                    onOpenPeerProfile = mainVm::openUserProfile,
                    onStartVoiceCall = { peer -> startCallChecked(peer, CallType.VOICE) },
                    onStartVideoCall = { peer -> startCallChecked(peer, CallType.VIDEO) },
                    onSendOrEditText = messagingVm::sendOrEditText,
                    onSendAttachment = messagingVm::sendAttachment,
                    onReply = messagingVm::setReplyTarget,
                    onEdit = messagingVm::setEditTarget,
                    onTogglePin = messagingVm::togglePinChatMessage,
                    onToggleReaction = messagingVm::toggleMessageReaction,
                    onForwardMessage = messagingVm::forwardMessage,
                    onDeleteForMe = messagingVm::deleteMessageForMe,
                    onDelete = messagingVm::deleteMessage,
                    onStartVoiceRecord = messagingVm::startVoiceRecording,
                    onStopRecordingForPreview = messagingVm::stopRecordingForPreview,
                    onSendPendingVoicePreview = messagingVm::sendPendingVoicePreview,
                    onDiscardPendingVoicePreview = messagingVm::discardPendingVoicePreview,
                    onCancelVoiceRecord = messagingVm::cancelVoiceRecording,
                    onPermissionDeniedMessage = mainVm::showBanner,
                    error = inboxError,
                )
            }

            activeChannel?.let { channel ->
                ChannelRoomScreen(
                    channel = channel,
                    messages = channelMessages,
                    members = channelMembers,
                    myUserId = myProfile?.id.orEmpty(),
                    onBack = messagingVm::closeChannel,
                    onSendMessage = messagingVm::sendChannelMessage,
                    onTogglePin = messagingVm::togglePinMessage,
                    onInviteMember = messagingVm::inviteMember,
                    onUpdateRole = messagingVm::updateMemberRole,
                    onLeaveChannel = {
                        messagingVm.leaveActiveChannel { ok, err ->
                            mainVm.showBanner(if (ok) "Left channel" else err)
                        }
                    },
                    error = inboxError,
                )
            }

            viewedProfile?.let { target ->
                UserProfileOverlay(
                    profile = target,
                    posts = userProfilePosts,
                    isOwnProfile = target.id == myProfile?.id,
                    onBack = mainVm::closeUserProfile,
                    onToggleFollow = mainVm::toggleFollowViewedProfile,
                    onMessage = { peer ->
                        mainVm.closeUserProfile()
                        messagingVm.openConversationWithPeer(peer) { currentRoute = Routes.CHATS }
                    },
                    onVoiceCall = { peer -> startCallChecked(peer, CallType.VOICE) },
                    onVideoCall = { peer -> startCallChecked(peer, CallType.VIDEO) },
                    onToggleBlock = mainVm::toggleBlockUser,
                    onReportUser = { uid, reason -> mainVm.submitReport("user", uid, reason) },
                    onLikePost = socialVm::toggleLike,
                    onSavePost = socialVm::toggleSave,
                    onCommentPost = { post ->
                        mainVm.closeUserProfile()
                        pendingCommentPost = post
                        socialVm.openComments(post.id)
                        showFeedOverlay = true
                    },
                    onReportPost = { postId, reason -> mainVm.submitReport("post", postId, reason) },
                )
            }

            if (showNotifications) {
                NotificationsOverlay(
                    notifications = notifications,
                    onMarkAllRead = mainVm::markAllNotificationsRead,
                    onNotificationClick = { n ->
                        showNotifications = false
                        when (n.kind) {
                            NotificationKind.VERIFICATION -> showVerificationSheet = true
                            NotificationKind.MESSAGE -> currentRoute = Routes.CHATS
                            else -> n.actor?.let(mainVm::openUserProfile)
                        }
                    },
                    onClose = { showNotifications = false },
                )
            }

            if (showSettings) {
                SettingsScreen(
                    preferences = prefs,
                    currentUserId = myProfile?.id,
                    savedAccounts = savedAccounts,
                    blockedProfiles = blockedProfiles,
                    blockedCount = blockedIds.size,
                    cacheSizeFormatted = cacheSizeFormatted,
                    isDeveloper = myProfile?.isDeveloper == true,
                    onBack = { showSettings = false },
                    onOpenAdminDashboard = { showSettings = false; showAdminDashboard = true },
                    onSetTheme = mainVm::setThemeMode,
                    onSetLanguage = mainVm::setLanguage,
                    onSetFontScale = mainVm::setFontScaleMultiplier,
                    onSetReduceMotion = mainVm::setReduceMotion,
                    onSetReduceTransparency = mainVm::setReduceTransparency,
                    onSetAppLock = mainVm::setAppLockEnabled,
                    onSetPrivate = mainVm::setPrivateAccount,
                    onSetReadReceipts = mainVm::setReadReceipts,
                    onSetOnlineStatus = mainVm::setShowOnlineStatus,
                    onSetShowLastSeen = mainVm::setShowLastSeen,
                    onSetAllowMessagesFrom = mainVm::setAllowMessagesFrom,
                    onSetDefaultStoryPrivacy = mainVm::setDefaultStoryPrivacy,
                    onSetAllowCommentsFrom = mainVm::setAllowCommentsFrom,
                    onSetPrivacyCalls = mainVm::setPrivacyCalls,
                    onSetHiddenWords = mainVm::setHiddenWords,
                    onSetNotifyCategory = mainVm::setNotifyCategory,
                    onSetMediaQuality = mainVm::setMediaQuality,
                    onClearCache = mainVm::clearCache,
                    onUnblockUser = mainVm::toggleBlockUser,
                    onAddAccount = { showSettings = false; mainVm.prepareAddAccount(resetCaches) },
                    onSwitchAccount = { uid -> showSettings = false; mainVm.switchAccount(uid, resetCaches) },
                    onRemoveAccount = { uid -> mainVm.removeAccount(uid, resetCaches) },
                    onChangeEmail = mainVm::changeEmail,
                    onChangePassword = mainVm::changePassword,
                    onSignOutOtherDevices = mainVm::signOutOtherDevices,
                    onShowMessage = mainVm::showBanner,
                    onSignOut = {
                        showSettings = false
                        resetCaches()
                        mainVm.signOut()
                    },
                )
            }

            if (showVerificationSheet) {
                VerificationRequestSheet(
                    isAlreadyVerified = myProfile?.isVerified == true,
                    requests = myVerifications,
                    onSubmit = mainVm::submitVerificationRequest,
                    onShowMessage = { mainVm.showBanner(it) },
                    onDismiss = { showVerificationSheet = false },
                )
            }

            if (showAdminDashboard && myProfile?.isDeveloper == true) {
                AdminDashboardScreen(
                    myProfile = myProfile,
                    stats = adminStats,
                    users = adminUsers,
                    verifications = adminVerifications,
                    reports = adminReports,
                    auditLogs = adminAuditLogs,
                    appConfig = appConfig,
                    diagnostics = diagnostics,
                    diagnosticsRunning = diagnosticsRunning,
                    loading = adminLoading,
                    statusMessage = adminMessage,
                    migrationPreview = migrationPreview,
                    migrationReport = migrationReport,
                    migrationRunning = migrationRunning,
                    onRefresh = adminVm::refreshAll,
                    onSearchUsers = adminVm::searchUsers,
                    onToggleSuspend = { adminVm.toggleSuspendUser(it) },
                    onToggleVerify = adminVm::toggleDirectVerify,
                    onSetVerify = adminVm::setDirectVerify,
                    onReviewVerification = adminVm::reviewVerification,
                    onResolveReport = adminVm::resolveReport,
                    onDeleteReportedTarget = adminVm::deleteReportedTarget,
                    onSaveAppConfig = { cfg -> adminVm.saveAppConfig(cfg) { mainVm.refreshAppConfig() } },
                    onRunDiagnostics = mainVm::runDiagnostics,
                    onInspectMigration = adminVm::inspectMigration,
                    onRunMigration = adminVm::runMigration,
                    onClearMigration = adminVm::clearMigrationState,
                    onBack = { showAdminDashboard = false },
                )
            }

            activeStory?.let { story ->
                StoryViewerOverlay(
                    stories = feedState.stories,
                    initialStoryId = story.id,
                    myUserId = myProfile?.id.orEmpty(),
                    storyViewers = storyViewers,
                    storyViewersLoading = storyViewersLoading,
                    onStoryViewed = socialVm::markStoryViewed,
                    onLoadViewers = socialVm::loadStoryViewers,
                    onReactToStory = { s, emoji -> socialVm.reactToStory(s, emoji) },
                    onReplyToStory = { s, text ->
                        s.author?.let { author ->
                            activeStory = null
                            messagingVm.openConversationWithPeer(author) {
                                messagingVm.sendOrEditText("Replied to story: $text")
                                currentRoute = Routes.CHATS
                            }
                        }
                    },
                    onDeleteStory = { s ->
                        socialVm.deleteStory(s.id) { ok, err ->
                            mainVm.showBanner(if (ok) "Story deleted" else err)
                        }
                    },
                    onDismiss = { activeStory = null },
                )
            }

            if (callSession.phase != CallPhase.IDLE) {
                VoiceCallOverlay(
                    session = callSession,
                    liveKitRoom = mainVm.activeLiveKitRoom,
                    localVideoTrack = localVideoTrack,
                    remoteVideoTrack = remoteVideoTrack,
                    onAccept = mainVm::acceptIncomingCall,
                    onDecline = mainVm::declineIncomingCall,
                    onToggleMute = mainVm::toggleCallMute,
                    onToggleSpeaker = mainVm::toggleCallSpeaker,
                    onToggleCamera = mainVm::toggleCallCamera,
                    onSwitchCamera = mainVm::switchCallCamera,
                    onHangUp = { mainVm.endVoiceCall(sendSignal = true) },
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (isExpanded) 20.dp else 94.dp, start = 16.dp, end = 16.dp),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(22.dp),
                    containerColor = glass.glassElevated.copy(alpha = 0.94f),
                    contentColor = glass.textPrimary,
                )
            }
        }
    }
}
