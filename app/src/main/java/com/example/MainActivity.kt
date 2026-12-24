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
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.CallPhase
import com.example.domain.Story
import com.example.ui.components.GlassBottomNavBar
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.NavTabItem
import com.example.ui.components.SumerGramSplashOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChannelRoomScreen
import com.example.ui.screens.ChatsInboxScreen
import com.example.ui.screens.CreateScreen
import com.example.ui.screens.DirectChatScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotificationsOverlay
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StoryViewerOverlay
import com.example.ui.screens.VoiceCallOverlay
import com.example.ui.theme.SumerGramTheme
import com.example.ui.theme.SumerTheme
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.MainViewModelFactory
import com.example.ui.viewmodel.MessagingViewModel
import com.example.ui.viewmodel.SocialViewModel
import java.util.Locale

private object Routes {
    const val HOME = "home"
    const val EXPLORE = "explore"
    const val CREATE = "create"
    const val CHATS = "chats"
    const val PROFILE = "profile"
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
                ) {
                    var showSplash by remember { mutableStateOf(true) }
                    Box(modifier = Modifier.fillMaxSize()) {
                        SumerGramRoot(mainVm = mainVm, socialVm = socialVm, messagingVm = messagingVm)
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
) {
    val authState by mainVm.authState.collectAsStateWithLifecycle()
    val prefs by mainVm.preferences.collectAsStateWithLifecycle()
    val myProfile by mainVm.myProfile.collectAsStateWithLifecycle()
    val notifications by mainVm.notifications.collectAsStateWithLifecycle()
    val diagnostics by mainVm.diagnostics.collectAsStateWithLifecycle()
    val diagnosticsRunning by mainVm.diagnosticsRunning.collectAsStateWithLifecycle()
    val blockedIds by mainVm.blockedIds.collectAsStateWithLifecycle()
    val bannerMessage by mainVm.bannerMessage.collectAsStateWithLifecycle()
    val callSession by mainVm.callSession.collectAsStateWithLifecycle()

    val feedState by socialVm.feedState.collectAsStateWithLifecycle()
    val comments by socialVm.comments.collectAsStateWithLifecycle()
    val commentsLoading by socialVm.commentsLoading.collectAsStateWithLifecycle()
    val exploreQuery by socialVm.exploreQuery.collectAsStateWithLifecycle()
    val explorePosts by socialVm.explorePosts.collectAsStateWithLifecycle()
    val explorePeople by socialVm.explorePeople.collectAsStateWithLifecycle()
    val exploreChannels by socialVm.exploreChannels.collectAsStateWithLifecycle()
    val exploreLoading by socialVm.exploreLoading.collectAsStateWithLifecycle()
    val myPosts by socialVm.myPosts.collectAsStateWithLifecycle()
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
    val replyTarget by messagingVm.replyTarget.collectAsStateWithLifecycle()
    val editTarget by messagingVm.editTarget.collectAsStateWithLifecycle()
    val isRecordingVoice by messagingVm.isRecordingVoice.collectAsStateWithLifecycle()
    val recordingSeconds by messagingVm.recordingSeconds.collectAsStateWithLifecycle()
    val recorderAmplitude by messagingVm.recorderAmplitude.collectAsStateWithLifecycle()
    val inboxLoading by messagingVm.loading.collectAsStateWithLifecycle()
    val inboxError by messagingVm.error.collectAsStateWithLifecycle()
    val recentEmojis by messagingVm.recentEmojis.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val appContext = LocalContext.current
    val micDeniedMsg = stringResource(R.string.chat_voice_permission_needed)
    var pendingCallPeer by remember { mutableStateOf<com.example.domain.Profile?>(null) }
    val callAudioPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val peer = pendingCallPeer
        pendingCallPeer = null
        if (granted && peer != null) mainVm.startVoiceCall(peer) else if (!granted) mainVm.showBanner(micDeniedMsg)
    }
    val startVoiceCallChecked: (com.example.domain.Profile) -> Unit = { peer ->
        val granted = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            mainVm.startVoiceCall(peer)
        } else {
            pendingCallPeer = peer
            callAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    var currentRoute by remember { mutableStateOf(Routes.HOME) }
    var createInitialTab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var activeStory by remember { mutableStateOf<Story?>(null) }
    var pendingCommentPost by remember { mutableStateOf<com.example.domain.Post?>(null) }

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
        } else {
            socialVm.reset()
            messagingVm.reset()
            currentRoute = Routes.HOME
            showSettings = false
            showNotifications = false
            activeStory = null
            pendingCommentPost = null
        }
    }

    LaunchedEffect(myProfile?.id) {
        myProfile?.id?.let { uid ->
            socialVm.loadProfilePosts(uid)
            socialVm.loadSavedPosts()
        }
    }

    val glass = SumerTheme.glass

    val realtimeConnected by mainVm.realtimeConnected.collectAsStateWithLifecycle()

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

    val navItems = listOf(
        NavTabItem(Routes.HOME, stringResource(R.string.nav_home), Icons.Rounded.Home, Icons.Outlined.Home, testTag = "nav_home"),
        NavTabItem(Routes.EXPLORE, stringResource(R.string.nav_explore), Icons.Rounded.Explore, Icons.Outlined.Explore, testTag = "nav_explore"),
        NavTabItem(Routes.CREATE, stringResource(R.string.nav_create), Icons.Rounded.AddBox, Icons.Outlined.AddBox, testTag = "nav_create"),
        NavTabItem(
            Routes.CHATS,
            stringResource(R.string.nav_chats),
            Icons.Rounded.ChatBubble,
            Icons.Outlined.ChatBubbleOutline,
            badgeCount = conversations.sumOf { it.unreadCount },
            testTag = "nav_chats",
        ),
        NavTabItem(Routes.PROFILE, stringResource(R.string.nav_profile), Icons.Rounded.Person, Icons.Outlined.PersonOutline, testTag = "nav_profile"),
    )

    val saveableStateHolder = rememberSaveableStateHolder()

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        val mainContent: @Composable () -> Unit = {
            AnimatedContent(
                targetState = currentRoute,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "main_tabs",
            ) { route ->
                saveableStateHolder.SaveableStateProvider(route) {
                when (route) {
                    Routes.HOME -> HomeScreen(
                        feedState = feedState,
                        myProfile = myProfile,
                        unreadNotificationsCount = notifications.count { !it.isRead },
                        comments = comments,
                        commentsLoading = commentsLoading,
                        blockedIds = blockedIds,
                        onRefresh = { socialVm.refreshFeed(silent = true) },
                        onLoadMore = socialVm::loadMorePosts,
                        onOpenNotifications = {
                            mainVm.refreshNotifications()
                            showNotifications = true
                        },
                        onOpenCreateStory = {
                            createInitialTab = 1
                            currentRoute = Routes.CREATE
                        },
                        onOpenStory = { activeStory = it },
                        onLikePost = socialVm::toggleLike,
                        onSavePost = socialVm::toggleSave,
                        onOpenComments = { socialVm.openComments(it.id) },
                        onAddComment = { postId, text ->
                            socialVm.addComment(postId, text, onError = { err -> mainVm.showBanner(err) })
                        },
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
                        onNavigateExplore = { currentRoute = Routes.EXPLORE },
                        externalCommentPost = pendingCommentPost,
                        onExternalCommentHandled = { pendingCommentPost = null },
                        contentBottomPadding = if (isExpanded) 24.dp else 108.dp,
                    )
                    Routes.EXPLORE -> ExploreScreen(
                        query = exploreQuery,
                        posts = explorePosts.filterNot { it.authorId in blockedIds },
                        people = explorePeople.filterNot { it.id in blockedIds },
                        channels = exploreChannels,
                        loading = exploreLoading,
                        myUserId = myProfile?.id,
                        onQueryChange = socialVm::searchExplore,
                        onToggleFollow = socialVm::toggleFollow,
                        onMessageUser = { user ->
                            messagingVm.openConversationWithPeer(user) {
                                currentRoute = Routes.CHATS
                            }
                        },
                        onCallUser = startVoiceCallChecked,
                        onJoinChannel = { channel ->
                            socialVm.joinChannel(channel) { ok, err ->
                                mainVm.showBanner(if (ok) "Joined ${channel.name}" else err)
                                if (ok) messagingVm.refreshInbox()
                            }
                        },
                        onOpenChannel = { channel ->
                            messagingVm.openChannel(channel)
                            currentRoute = Routes.CHATS
                        },
                        contentBottomPadding = if (isExpanded) 24.dp else 108.dp,
                    )
                    Routes.CREATE -> CreateScreen(
                        isPublishing = isPublishing,
                        uploadProgress = uploadProgress,
                        initialTab = createInitialTab,
                        onPublishPost = socialVm::publishPost,
                        onPublishStory = socialVm::publishStory,
                        onCreateChannel = socialVm::createChannel,
                        onShowMessage = mainVm::showBanner,
                        onSuccessNavigateHome = {
                            createInitialTab = 0
                            currentRoute = Routes.HOME
                        },
                        contentBottomPadding = if (isExpanded) 24.dp else 108.dp,
                    )
                    Routes.CHATS -> ChatsInboxScreen(
                        conversations = conversations,
                        channels = channels,
                        loading = inboxLoading,
                        error = inboxError,
                        realtimeConnected = realtimeConnected,
                        onRefresh = messagingVm::refreshInbox,
                        onOpenConversation = messagingVm::openConversation,
                        onOpenChannel = messagingVm::openChannel,
                        contentBottomPadding = if (isExpanded) 24.dp else 108.dp,
                    )
                    Routes.PROFILE -> ProfileScreen(
                        profile = myProfile,
                        myPosts = myPosts,
                        savedPosts = savedPosts,
                        followList = followList,
                        onOpenSettings = { showSettings = true },
                        onOpenNotifications = {
                            mainVm.refreshNotifications()
                            showNotifications = true
                        },
                        onLoadFollowers = { myProfile?.id?.let(socialVm::loadFollowers) },
                        onLoadFollowing = { myProfile?.id?.let(socialVm::loadFollowing) },
                        onUpdateProfile = mainVm::updateProfile,
                        onLikePost = socialVm::toggleLike,
                        onSavePost = socialVm::toggleSave,
                        onCommentPost = { post ->
                            pendingCommentPost = post
                            socialVm.openComments(post.id)
                            currentRoute = Routes.HOME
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
                        onShowMessage = mainVm::showBanner,
                        contentBottomPadding = if (isExpanded) 24.dp else 108.dp,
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
                            onClick = { currentRoute = item.route },
                            icon = { Icon(if (currentRoute == item.route) item.selectedIcon else item.unselectedIcon, contentDescription = item.label) },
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

        // Sub-screen overlays
        activeConversation?.let { conv ->
            DirectChatScreen(
                conversation = conv,
                messages = chatMessages,
                myUserId = myProfile?.id.orEmpty(),
                replyTarget = replyTarget,
                editTarget = editTarget,
                isRecording = isRecordingVoice,
                recordingSeconds = recordingSeconds,
                recorderAmplitude = recorderAmplitude,
                recentEmojis = recentEmojis,
                onEmojiUsed = messagingVm::recordRecentEmoji,
                onBack = messagingVm::closeConversation,
                onStartVoiceCall = startVoiceCallChecked,
                onSendOrEditText = messagingVm::sendOrEditText,
                onSendAttachment = messagingVm::sendAttachment,
                onReply = messagingVm::setReplyTarget,
                onEdit = messagingVm::setEditTarget,
                onDelete = messagingVm::deleteMessage,
                onStartVoiceRecord = messagingVm::startVoiceRecording,
                onStopAndSendVoiceRecord = messagingVm::stopAndSendVoiceRecording,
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

        if (showNotifications) {
            NotificationsOverlay(
                notifications = notifications,
                onMarkAllRead = mainVm::markAllNotificationsRead,
                onClose = { showNotifications = false },
            )
        }

        if (showSettings) {
            SettingsScreen(
                preferences = prefs,
                diagnostics = diagnostics,
                diagnosticsRunning = diagnosticsRunning,
                blockedCount = blockedIds.size,
                onBack = { showSettings = false },
                onSetTheme = mainVm::setThemeMode,
                onSetLanguage = mainVm::setLanguage,
                onSetPrivate = mainVm::setPrivateAccount,
                onSetReadReceipts = mainVm::setReadReceipts,
                onSetOnlineStatus = mainVm::setShowOnlineStatus,
                onRunDiagnostics = mainVm::runDiagnostics,
                onSignOut = {
                    showSettings = false
                    socialVm.reset()
                    messagingVm.reset()
                    mainVm.signOut()
                },
            )
        }

        activeStory?.let { story ->
            StoryViewerOverlay(
                stories = feedState.stories,
                initialStoryId = story.id,
                onStoryViewed = socialVm::markStoryViewed,
                onDismiss = { activeStory = null },
            )
        }

        if (callSession.phase != CallPhase.IDLE) {
            VoiceCallOverlay(
                session = callSession,
                onAccept = mainVm::acceptIncomingCall,
                onDecline = mainVm::declineIncomingCall,
                onToggleMute = mainVm::toggleCallMute,
                onToggleSpeaker = mainVm::toggleCallSpeaker,
                onHangUp = { mainVm.endVoiceCall(sendSignal = true) },
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (isExpanded) 20.dp else 94.dp, start = 16.dp, end = 16.dp),
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = glass.glassElevated,
                contentColor = glass.textPrimary,
            )
        }
        }
    }
}
