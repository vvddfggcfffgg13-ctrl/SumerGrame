package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.domain.AppResult
import com.example.domain.Channel
import com.example.domain.Comment
import com.example.domain.Post
import com.example.domain.Profile
import com.example.domain.Story
import com.example.domain.StoryPrivacy
import com.example.domain.StoryViewer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class FeedUiState(
    val posts: List<Post> = emptyList(),
    val stories: List<Story> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasMore: Boolean = true,
    val error: String? = null,
)

class SocialViewModel(private val container: AppContainer) : ViewModel() {
    private val _feedState = MutableStateFlow(FeedUiState())
    val feedState: StateFlow<FeedUiState> = _feedState.asStateFlow()

    private val _savedPosts = MutableStateFlow<List<Post>>(emptyList())
    val savedPosts: StateFlow<List<Post>> = _savedPosts.asStateFlow()

    private val _myPosts = MutableStateFlow<List<Post>>(emptyList())
    val myPosts: StateFlow<List<Post>> = _myPosts.asStateFlow()

    private val _userProfilePosts = MutableStateFlow<List<Post>>(emptyList())
    val userProfilePosts: StateFlow<List<Post>> = _userProfilePosts.asStateFlow()

    private val _comments = MutableStateFlow<List<Comment>>(emptyList())
    val comments: StateFlow<List<Comment>> = _comments.asStateFlow()

    private val _commentsLoading = MutableStateFlow(false)
    val commentsLoading: StateFlow<Boolean> = _commentsLoading.asStateFlow()

    private val _storyViewers = MutableStateFlow<List<StoryViewer>>(emptyList())
    val storyViewers: StateFlow<List<StoryViewer>> = _storyViewers.asStateFlow()

    private val _storyViewersLoading = MutableStateFlow(false)
    val storyViewersLoading: StateFlow<Boolean> = _storyViewersLoading.asStateFlow()

    private val _exploreQuery = MutableStateFlow("")
    val exploreQuery: StateFlow<String> = _exploreQuery.asStateFlow()

    private val _explorePosts = MutableStateFlow<List<Post>>(emptyList())
    val explorePosts: StateFlow<List<Post>> = _explorePosts.asStateFlow()

    private val _explorePeople = MutableStateFlow<List<Profile>>(emptyList())
    val explorePeople: StateFlow<List<Profile>> = _explorePeople.asStateFlow()

    private val _exploreChannels = MutableStateFlow<List<Channel>>(emptyList())
    val exploreChannels: StateFlow<List<Channel>> = _exploreChannels.asStateFlow()

    private val _exploreLoading = MutableStateFlow(false)
    val exploreLoading: StateFlow<Boolean> = _exploreLoading.asStateFlow()

    private val _followList = MutableStateFlow<List<Profile>>(emptyList())
    val followList: StateFlow<List<Profile>> = _followList.asStateFlow()

    private val _uploadProgress = MutableStateFlow<Int?>(null)
    val uploadProgress: StateFlow<Int?> = _uploadProgress.asStateFlow()

    private val _isPublishing = MutableStateFlow(false)
    val isPublishing: StateFlow<Boolean> = _isPublishing.asStateFlow()

    private var isLoadingMore = false
    private var activeCommentsPostId: String? = null
    private var searchJob: Job? = null
    private var publishJob: Job? = null

    fun refreshFeed(silent: Boolean = false) {
        viewModelScope.launch {
            _feedState.value = _feedState.value.copy(
                isLoading = !silent && _feedState.value.posts.isEmpty(),
                isRefreshing = silent,
                error = null,
            )
            val postsRes = container.socialRepo.fetchFeedPosts(limit = PAGE_SIZE, offset = 0)
            val storiesRes = container.socialRepo.fetchActiveStories()
            when (postsRes) {
                is AppResult.Error -> _feedState.value = _feedState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = postsRes.message,
                    stories = (storiesRes as? AppResult.Success)?.data ?: _feedState.value.stories,
                )
                is AppResult.Success -> _feedState.value = _feedState.value.copy(
                    posts = postsRes.data,
                    stories = (storiesRes as? AppResult.Success)?.data ?: _feedState.value.stories,
                    isLoading = false,
                    isRefreshing = false,
                    hasMore = postsRes.data.size >= PAGE_SIZE,
                    error = null,
                )
            }
        }
    }

    fun loadMorePosts() {
        val current = _feedState.value
        if (isLoadingMore || current.isLoading || !current.hasMore || current.posts.isEmpty()) return
        isLoadingMore = true
        viewModelScope.launch {
            try {
                when (val res = container.socialRepo.fetchFeedPosts(limit = PAGE_SIZE, offset = current.posts.size)) {
                    is AppResult.Success -> _feedState.value = _feedState.value.copy(
                        posts = (_feedState.value.posts + res.data).distinctBy { it.id },
                        hasMore = res.data.size >= PAGE_SIZE,
                    )
                    is AppResult.Error -> Unit
                }
            } finally {
                isLoadingMore = false
            }
        }
    }

    fun toggleLike(post: Post) {
        val nextLiked = !post.isLiked
        val nextCount = (post.likesCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
        updatePostInLists(post.id) { it.copy(isLiked = nextLiked, likesCount = nextCount) }
        viewModelScope.launch {
            val res = container.socialRepo.toggleLike(post.id, post.isLiked)
            if (res is AppResult.Error) updatePostInLists(post.id) { post }
        }
    }

    fun toggleSave(post: Post) {
        val nextSaved = !post.isSaved
        updatePostInLists(post.id) { it.copy(isSaved = nextSaved) }
        viewModelScope.launch {
            val res = container.socialRepo.toggleSave(post.id, post.isSaved)
            if (res is AppResult.Error) updatePostInLists(post.id) { post }
            else loadSavedPosts()
        }
    }

    fun togglePinPost(post: Post, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        val next = !post.isPinned
        updatePostInLists(post.id) { it.copy(isPinned = next) }
        viewModelScope.launch {
            when (val res = container.socialRepo.togglePinPost(post.id, next)) {
                is AppResult.Success -> onDone(true, null)
                is AppResult.Error -> {
                    updatePostInLists(post.id) { post }
                    onDone(false, res.message)
                }
            }
        }
    }

    private fun updatePostInLists(postId: String, transform: (Post) -> Post) {
        _feedState.value = _feedState.value.copy(
            posts = _feedState.value.posts.map { if (it.id == postId) transform(it) else it }
        )
        _explorePosts.value = _explorePosts.value.map { if (it.id == postId) transform(it) else it }
        _myPosts.value = _myPosts.value.map { if (it.id == postId) transform(it) else it }
        _userProfilePosts.value = _userProfilePosts.value.map { if (it.id == postId) transform(it) else it }
        _savedPosts.value = _savedPosts.value.map { if (it.id == postId) transform(it) else it }
    }

    fun openComments(postId: String) {
        activeCommentsPostId = postId
        viewModelScope.launch {
            _commentsLoading.value = true
            _comments.value = emptyList()
            when (val res = container.socialRepo.fetchComments(postId)) {
                is AppResult.Success -> if (activeCommentsPostId == postId) _comments.value = res.data
                is AppResult.Error -> Unit
            }
            if (activeCommentsPostId == postId) _commentsLoading.value = false
        }
    }

    fun addComment(postId: String, text: String, onError: (String) -> Unit = {}) {
        if (text.isBlank()) return
        viewModelScope.launch {
            when (val res = container.socialRepo.addComment(postId, text)) {
                is AppResult.Success -> {
                    if (activeCommentsPostId == postId) {
                        _comments.value = (_comments.value + res.data).distinctBy { it.id }
                    }
                    updatePostInLists(postId) { it.copy(commentsCount = it.commentsCount + 1) }
                }
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    fun deleteComment(comment: Comment) {
        viewModelScope.launch {
            when (container.socialRepo.deleteComment(comment.id)) {
                is AppResult.Success -> {
                    _comments.value = _comments.value.filterNot { it.id == comment.id }
                    updatePostInLists(comment.postId) { it.copy(commentsCount = (it.commentsCount - 1).coerceAtLeast(0)) }
                }
                is AppResult.Error -> Unit
            }
        }
    }

    // ── Stories ───────────────────────────────────────────────────────────────

    fun markStoryViewed(story: Story) {
        val me = container.authProfileRepo.currentUserId
        if (!me.isNullOrBlank() && story.authorId == me) return
        _feedState.value = _feedState.value.copy(
            stories = _feedState.value.stories.map { if (it.id == story.id) it.copy(isViewed = true) else it }
        )
        viewModelScope.launch { container.socialRepo.markStoryViewed(story.id, story.authorId) }
    }

    fun loadStoryViewers(story: Story) {
        viewModelScope.launch {
            _storyViewersLoading.value = true
            _storyViewers.value = emptyList()
            when (val res = container.socialRepo.fetchStoryViewers(story.id, story.authorId)) {
                is AppResult.Success -> _storyViewers.value = res.data
                is AppResult.Error -> Unit
            }
            _storyViewersLoading.value = false
        }
    }

    fun reactToStory(story: Story, emoji: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val res = container.socialRepo.reactToStory(story.id, emoji)
            onDone(res is AppResult.Success)
        }
    }

    fun deleteStory(storyId: String, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            when (val res = container.socialRepo.deleteStory(storyId)) {
                is AppResult.Success -> {
                    _feedState.value = _feedState.value.copy(stories = _feedState.value.stories.filterNot { it.id == storyId })
                    onDone(true, null)
                }
                is AppResult.Error -> onDone(false, res.message)
            }
        }
    }

    fun loadProfilePosts(userId: String) {
        viewModelScope.launch {
            when (val res = container.socialRepo.fetchFeedPosts(limit = 50, authorFilterId = userId)) {
                is AppResult.Success -> _myPosts.value = res.data
                is AppResult.Error -> Unit
            }
        }
    }

    fun loadOtherUserPosts(userId: String) {
        viewModelScope.launch {
            _userProfilePosts.value = emptyList()
            when (val res = container.socialRepo.fetchFeedPosts(limit = 40, authorFilterId = userId)) {
                is AppResult.Success -> _userProfilePosts.value = res.data
                is AppResult.Error -> Unit
            }
        }
    }

    fun loadSavedPosts() {
        viewModelScope.launch {
            when (val res = container.socialRepo.fetchSavedPosts()) {
                is AppResult.Success -> _savedPosts.value = res.data
                is AppResult.Error -> Unit
            }
        }
    }

    fun updatePost(postId: String, newContent: String, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        if (newContent.isBlank()) return
        viewModelScope.launch {
            when (val res = container.socialRepo.updatePost(postId, newContent)) {
                is AppResult.Success -> {
                    updatePostInLists(postId) { it.copy(content = res.data.content.ifBlank { newContent.trim() }) }
                    onDone(true, null)
                }
                is AppResult.Error -> onDone(false, res.message)
            }
        }
    }

    fun deletePost(postId: String, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            when (val res = container.socialRepo.deletePost(postId)) {
                is AppResult.Success -> {
                    _feedState.value = _feedState.value.copy(posts = _feedState.value.posts.filterNot { it.id == postId })
                    _myPosts.value = _myPosts.value.filterNot { it.id == postId }
                    _userProfilePosts.value = _userProfilePosts.value.filterNot { it.id == postId }
                    _savedPosts.value = _savedPosts.value.filterNot { it.id == postId }
                    _explorePosts.value = _explorePosts.value.filterNot { it.id == postId }
                    onDone(true, null)
                }
                is AppResult.Error -> onDone(false, res.message)
            }
        }
    }

    fun reset() {
        publishJob?.cancel()
        _feedState.value = FeedUiState()
        _savedPosts.value = emptyList()
        _myPosts.value = emptyList()
        _userProfilePosts.value = emptyList()
        _comments.value = emptyList()
        _storyViewers.value = emptyList()
        _exploreQuery.value = ""
        _explorePosts.value = emptyList()
        _explorePeople.value = emptyList()
        _exploreChannels.value = emptyList()
        _followList.value = emptyList()
        _uploadProgress.value = null
        _isPublishing.value = false
    }

    fun searchExplore(query: String = _exploreQuery.value) {
        _exploreQuery.value = query
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isNotBlank()) delay(220L)
            _exploreLoading.value = true
            val postsRes = container.socialRepo.fetchFeedPosts(limit = 30, searchQuery = query.takeIf { it.isNotBlank() })
            val peopleRes = container.authProfileRepo.searchProfiles(query)
            val channelsRes = container.messagingRepo.fetchChannels(query.takeIf { it.isNotBlank() })
            if (_exploreQuery.value == query) {
                _explorePosts.value = (postsRes as? AppResult.Success)?.data ?: emptyList()
                _explorePeople.value = (peopleRes as? AppResult.Success)?.data ?: emptyList()
                _exploreChannels.value = (channelsRes as? AppResult.Success)?.data ?: emptyList()
            }
            _exploreLoading.value = false
        }
    }

    fun toggleFollow(profile: Profile) {
        val next = !profile.isFollowing
        _explorePeople.value = _explorePeople.value.map { if (it.id == profile.id) it.copy(isFollowing = next) else it }
        _followList.value = _followList.value.map { if (it.id == profile.id) it.copy(isFollowing = next) else it }
        viewModelScope.launch {
            val res = container.authProfileRepo.toggleFollow(profile.id, profile.isFollowing)
            if (res is AppResult.Error) {
                _explorePeople.value = _explorePeople.value.map { if (it.id == profile.id) profile else it }
                _followList.value = _followList.value.map { if (it.id == profile.id) profile else it }
            }
        }
    }

    fun loadFollowers(userId: String) {
        viewModelScope.launch {
            _followList.value = (container.authProfileRepo.getFollowersList(userId) as? AppResult.Success)?.data ?: emptyList()
        }
    }

    fun loadFollowing(userId: String) {
        viewModelScope.launch {
            _followList.value = (container.authProfileRepo.getFollowingList(userId) as? AppResult.Success)?.data ?: emptyList()
        }
    }

    fun cancelUpload() {
        publishJob?.cancel()
        publishJob = null
        _isPublishing.value = false
        _uploadProgress.value = null
    }

    fun publishPost(caption: String, mediaUri: Uri?, isVideo: Boolean, onDone: (Boolean, String?) -> Unit) =
        publishPostMulti(
            caption = caption,
            mediaItems = if (mediaUri != null) listOf(mediaUri to isVideo) else emptyList(),
            aspectRatio = 0f,
            onDone = onDone,
        )

    fun publishPostMulti(
        caption: String,
        mediaItems: List<Pair<Uri, Boolean>>,
        aspectRatio: Float = 0f,
        ownerUsername: String = "",
        visibility: String = "public",
        isSpoiler: Boolean = false,
        durationSec: Int = 0,
        onDone: (Boolean, String?) -> Unit,
    ) {
        publishJob?.cancel()
        publishJob = viewModelScope.launch {
            _isPublishing.value = true
            _uploadProgress.value = if (mediaItems.isNotEmpty()) 5 else null
            when (
                val res = container.socialRepo.createPostMulti(
                    caption = caption,
                    mediaItems = mediaItems,
                    aspectRatio = aspectRatio,
                    ownerUsername = ownerUsername,
                    visibility = visibility,
                    isSpoiler = isSpoiler,
                    durationSec = durationSec,
                ) { _uploadProgress.value = it }
            ) {
                is AppResult.Error -> {
                    _isPublishing.value = false
                    _uploadProgress.value = null
                    onDone(false, res.message)
                }
                is AppResult.Success -> {
                    _isPublishing.value = false
                    _uploadProgress.value = null
                    refreshFeed(silent = true)
                    onDone(true, null)
                }
            }
        }
    }

    fun publishStory(
        mediaUri: Uri,
        isVideo: Boolean,
        caption: String,
        privacy: StoryPrivacy = StoryPrivacy.PUBLIC,
        overlayJson: String? = null,
        durationSec: Int = 5,
        onDone: (Boolean, String?) -> Unit,
    ) {
        publishJob?.cancel()
        publishJob = viewModelScope.launch {
            _isPublishing.value = true
            _uploadProgress.value = 8
            when (
                val res = container.socialRepo.createStory(
                    mediaUri = mediaUri,
                    isVideo = isVideo,
                    caption = caption,
                    privacy = privacy,
                    overlayJson = overlayJson,
                    durationSec = durationSec,
                ) { _uploadProgress.value = it }
            ) {
                is AppResult.Error -> {
                    _isPublishing.value = false
                    _uploadProgress.value = null
                    onDone(false, res.message)
                }
                is AppResult.Success -> {
                    _isPublishing.value = false
                    _uploadProgress.value = null
                    refreshFeed(silent = true)
                    onDone(true, null)
                }
            }
        }
    }

    fun createChannel(
        name: String,
        description: String,
        isPrivate: Boolean,
        username: String = "",
        visibility: String = if (isPrivate) "private" else "public",
        avatarUrl: String? = null,
        onDone: (Boolean, String?) -> Unit,
    ) {
        viewModelScope.launch {
            _isPublishing.value = true
            when (val res = container.messagingRepo.createChannel(name, description, isPrivate, username, visibility, avatarUrl)) {
                is AppResult.Error -> {
                    _isPublishing.value = false
                    runCatching { android.util.Log.e("SumerGramChannel", "createChannel UI error code=${res.code}: ${res.message}") }
                    onDone(false, res.message)
                }
                is AppResult.Success -> {
                    _isPublishing.value = false
                    searchExplore()
                    onDone(true, null)
                }
            }
        }
    }

    fun joinChannel(channel: Channel, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            when (val res = container.messagingRepo.joinChannel(channel.id)) {
                is AppResult.Error -> onDone(false, res.message)
                is AppResult.Success -> {
                    _exploreChannels.value = _exploreChannels.value.map {
                        if (it.id == channel.id) it.copy(isMember = true, membersCount = it.membersCount + 1) else it
                    }
                    onDone(true, null)
                }
            }
        }
    }

    companion object {
        private const val PAGE_SIZE = 20
    }
}
