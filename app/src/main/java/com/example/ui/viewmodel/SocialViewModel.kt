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

    private val _comments = MutableStateFlow<List<Comment>>(emptyList())
    val comments: StateFlow<List<Comment>> = _comments.asStateFlow()

    private val _commentsLoading = MutableStateFlow(false)
    val commentsLoading: StateFlow<Boolean> = _commentsLoading.asStateFlow()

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
        if (current.isLoading || !current.hasMore || current.posts.isEmpty()) return
        viewModelScope.launch {
            when (val res = container.socialRepo.fetchFeedPosts(limit = PAGE_SIZE, offset = current.posts.size)) {
                is AppResult.Success -> _feedState.value = _feedState.value.copy(
                    posts = (current.posts + res.data).distinctBy { it.id },
                    hasMore = res.data.size >= PAGE_SIZE,
                )
                is AppResult.Error -> Unit
            }
        }
    }

    fun toggleLike(post: Post) {
        val nextLiked = !post.isLiked
        val nextCount = (post.likesCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
        updatePostInLists(post.id) { it.copy(isLiked = nextLiked, likesCount = nextCount) }
        viewModelScope.launch {
            val res = container.socialRepo.toggleLike(post.id, post.isLiked)
            if (res is AppResult.Error) {
                updatePostInLists(post.id) { post }
            }
        }
    }

    fun toggleSave(post: Post) {
        val nextSaved = !post.isSaved
        updatePostInLists(post.id) { it.copy(isSaved = nextSaved) }
        viewModelScope.launch {
            val res = container.socialRepo.toggleSave(post.id, post.isSaved)
            if (res is AppResult.Error) {
                updatePostInLists(post.id) { post }
            } else {
                loadSavedPosts()
            }
        }
    }

    private fun updatePostInLists(postId: String, transform: (Post) -> Post) {
        _feedState.value = _feedState.value.copy(
            posts = _feedState.value.posts.map { if (it.id == postId) transform(it) else it }
        )
        _explorePosts.value = _explorePosts.value.map { if (it.id == postId) transform(it) else it }
        _myPosts.value = _myPosts.value.map { if (it.id == postId) transform(it) else it }
    }

    fun openComments(postId: String) {
        viewModelScope.launch {
            _commentsLoading.value = true
            _comments.value = emptyList()
            when (val res = container.socialRepo.fetchComments(postId)) {
                is AppResult.Success -> _comments.value = res.data
                is AppResult.Error -> Unit
            }
            _commentsLoading.value = false
        }
    }

    fun addComment(postId: String, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            when (val res = container.socialRepo.addComment(postId, text)) {
                is AppResult.Success -> {
                    _comments.value = _comments.value + res.data
                    updatePostInLists(postId) { it.copy(commentsCount = it.commentsCount + 1) }
                }
                is AppResult.Error -> Unit
            }
        }
    }

    fun markStoryViewed(story: Story) {
        _feedState.value = _feedState.value.copy(
            stories = _feedState.value.stories.map { if (it.id == story.id) it.copy(isViewed = true) else it }
        )
        viewModelScope.launch { container.socialRepo.markStoryViewed(story.id) }
    }

    fun loadProfilePosts(userId: String) {
        viewModelScope.launch {
            when (val res = container.socialRepo.fetchFeedPosts(limit = 50, authorFilterId = userId)) {
                is AppResult.Success -> _myPosts.value = res.data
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

    fun deletePost(postId: String) {
        viewModelScope.launch {
            when (container.socialRepo.deletePost(postId)) {
                is AppResult.Success -> {
                    _feedState.value = _feedState.value.copy(posts = _feedState.value.posts.filterNot { it.id == postId })
                    _myPosts.value = _myPosts.value.filterNot { it.id == postId }
                }
                is AppResult.Error -> Unit
            }
        }
    }

    fun searchExplore(query: String = _exploreQuery.value) {
        _exploreQuery.value = query
        viewModelScope.launch {
            _exploreLoading.value = true
            val postsRes = container.socialRepo.fetchFeedPosts(limit = 30, searchQuery = query.takeIf { it.isNotBlank() })
            val peopleRes = container.authProfileRepo.searchProfiles(query)
            val channelsRes = container.messagingRepo.fetchChannels(query.takeIf { it.isNotBlank() })
            _explorePosts.value = (postsRes as? AppResult.Success)?.data ?: emptyList()
            _explorePeople.value = (peopleRes as? AppResult.Success)?.data ?: emptyList()
            _exploreChannels.value = (channelsRes as? AppResult.Success)?.data ?: emptyList()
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

    fun publishPost(caption: String, mediaUri: Uri?, isVideo: Boolean, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isPublishing.value = true
            _uploadProgress.value = if (mediaUri != null) 10 else null
            when (val res = container.socialRepo.createPost(caption, mediaUri, isVideo) { _uploadProgress.value = it }) {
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

    fun publishStory(mediaUri: Uri, isVideo: Boolean, caption: String, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isPublishing.value = true
            _uploadProgress.value = 10
            when (val res = container.socialRepo.createStory(mediaUri, isVideo, caption) { _uploadProgress.value = it }) {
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

    fun createChannel(name: String, description: String, isPrivate: Boolean, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isPublishing.value = true
            when (val res = container.messagingRepo.createChannel(name, description, isPrivate)) {
                is AppResult.Error -> {
                    _isPublishing.value = false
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
