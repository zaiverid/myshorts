package com.example.ui

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.AuthRepository
import com.example.auth.GoogleSignInResult
import com.example.block.BlockChecker
import com.example.block.BlockRepository
import com.example.comment.CommentRepository
import com.example.data.NotificationPreferences
import com.example.data.PreferencesManager
import com.example.firebase.NotificationRepository
import com.example.firebase.UserRepository
import com.example.firebase.VideoRepository
import com.example.model.AppNotification
import com.example.model.BlockItem
import com.example.model.CommentItem
import com.example.model.MessagePermission
import com.example.model.ThemeMode
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.VideoItem
import com.example.profile.FollowRepository
import com.example.report.ReportRepository
import com.example.report.ReportSubmitResult
import com.example.report.ReportTargetType
import com.example.utils.NetworkUtils
import com.example.video.VideoUploader
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SessionStatus {
    data object Checking : SessionStatus
    data object Unauthenticated : SessionStatus
    data class NeedsOnboarding(val user: FirebaseUser) : SessionStatus
    data class Ready(val userId: String) : SessionStatus
    data object Suspended : SessionStatus
}

class SessionViewModel(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val preferencesManager: PreferencesManager,
    private val uploader: VideoUploader,
    appContext: Context
) : ViewModel() {

    private val _sessionStatus = MutableStateFlow<SessionStatus>(SessionStatus.Checking)
    val sessionStatus: StateFlow<SessionStatus> = _sessionStatus.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    val isOnline: StateFlow<Boolean> = NetworkUtils.observeConnectivity(appContext)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val themeMode: StateFlow<ThemeMode> = preferencesManager.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ThemeMode.SYSTEM)

    val notificationPrefs: StateFlow<NotificationPreferences> = preferencesManager.notificationPreferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), NotificationPreferences())

    private var attemptedSilentLogin = false

    init {
        viewModelScope.launch {
            authRepository.observeAuthState().collect { user ->
                if (user == null) {
                    _sessionStatus.value = SessionStatus.Unauthenticated
                } else {
                    resolveUserSession(user)
                }
            }
        }
    }

    fun tryAutoSignInOnLaunch(context: Context) {
        if (attemptedSilentLogin) return
        attemptedSilentLogin = true
        viewModelScope.launch {
            val current = authRepository.currentUser()
            if (current != null) {
                resolveUserSession(current)
            } else {
                val signedIn = authRepository.attemptAutoSignIn(context)
                if (signedIn != null) {
                    resolveUserSession(signedIn)
                } else {
                    _sessionStatus.value = SessionStatus.Unauthenticated
                }
            }
        }
    }

    private suspend fun resolveUserSession(user: FirebaseUser) {
        val profileResult = userRepository.getUserProfile(user.uid)
        val profile = profileResult.getOrNull()
        when {
            profile == null -> {
                _sessionStatus.value = SessionStatus.NeedsOnboarding(user)
            }
            profile.suspended || profile.reportCount >= 200L -> {
                _sessionStatus.value = SessionStatus.Suspended
            }
            else -> {
                _sessionStatus.value = SessionStatus.Ready(user.uid)
            }
        }
    }

    fun signInWithGoogle(activity: Activity, cancelledMsg: String, genericMsg: String) {
        if (_isSigningIn.value) return
        _isSigningIn.value = true
        _authError.value = null
        viewModelScope.launch {
            when (val res = authRepository.signInWithGoogle(activity)) {
                is GoogleSignInResult.Success -> {
                    resolveUserSession(res.user)
                }
                GoogleSignInResult.Cancelled -> {
                    _authError.value = cancelledMsg
                }
                is GoogleSignInResult.Error -> {
                    _authError.value = res.message.ifBlank { genericMsg }
                }
            }
            _isSigningIn.value = false
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    suspend fun completeOnboarding(
        username: String,
        bio: String,
        avatarUri: Uri?
    ): Result<Unit> {
        val user = authRepository.currentUser() ?: return Result.failure(IllegalStateException("Not signed in"))
        val avatarUrl = if (avatarUri != null) {
            uploader.uploadAvatar(user.uid, avatarUri).getOrNull()
        } else {
            user.photoUrl?.toString()
        }
        val res = userRepository.completeOnboarding(
            username = username,
            displayName = user.displayName ?: username,
            bio = bio,
            avatarUrl = avatarUrl,
            email = user.email
        )
        if (res.isSuccess) {
            _sessionStatus.value = SessionStatus.Ready(user.uid)
        }
        return res
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesManager.setThemeMode(mode) }
    }

    fun updateNotificationPrefs(update: (NotificationPreferences) -> NotificationPreferences) {
        viewModelScope.launch { preferencesManager.updateNotificationPreferences(update) }
    }

    fun signOut(context: Context) {
        viewModelScope.launch {
            authRepository.signOut(context)
            _sessionStatus.value = SessionStatus.Unauthenticated
        }
    }
}

private fun <T> Flow<T>.toUiState(
    scope: kotlinx.coroutines.CoroutineScope,
    tag: String
): StateFlow<UiState<T>> =
    map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val rootError = fsErr ?: error
            Log.w(tag, "Stream error", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load data"))
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModel(
    private val currentUserId: String,
    private val userRepository: UserRepository,
    private val videoRepository: VideoRepository,
    private val commentRepository: CommentRepository,
    private val followRepository: FollowRepository,
    private val blockRepository: BlockRepository,
    private val reportRepository: ReportRepository,
    private val notificationRepository: NotificationRepository
) : ViewModel() {

    private val feedLimit = MutableStateFlow(30L)
    private val activeCommentsVideoId = MutableStateFlow<String?>(null)

    val currentUserProfile: StateFlow<UserProfile?> = userRepository.observeUserProfile(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Profile observe error", fsErr ?: error)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val mutuallyBlockedIds: StateFlow<Set<String>> = blockRepository.observeMutuallyBlockedIds(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(emptySet())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val blockedUsers: StateFlow<List<BlockItem>> = blockRepository.observeBlockedUsers(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val followingIds: StateFlow<Set<String>> = followRepository.observeFollowingIds(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(emptySet())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val likedVideoIds: StateFlow<Set<String>> = videoRepository.observeLikedVideoIds(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(emptySet())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val savedVideoIds: StateFlow<Set<String>> = videoRepository.observeSavedVideoIds(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(emptySet())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val forYouFeed: StateFlow<UiState<List<VideoItem>>> = combine(
        feedLimit.flatMapLatest { limit -> videoRepository.observePublicFeed(limit) },
        mutuallyBlockedIds
    ) { videos, blocked ->
        BlockChecker.filterVideos(videos, blocked)
    }.toUiState(viewModelScope, TAG)

    val cachedFeed: StateFlow<List<VideoItem>> = combine(
        videoRepository.observeCachedVideos(),
        mutuallyBlockedIds
    ) { videos, blocked ->
        BlockChecker.filterVideos(videos, blocked)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val followingFeed: StateFlow<UiState<List<VideoItem>>> = combine(
        forYouFeed,
        followingIds
    ) { feedState, following ->
        when (feedState) {
            is UiState.Success -> UiState.Success(feedState.data.filter { it.userId in following })
            is UiState.Error -> feedState
            UiState.Loading -> UiState.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val commentsState: StateFlow<UiState<List<CommentItem>>> = combine(
        activeCommentsVideoId.flatMapLatest { vidId ->
            if (vidId.isNullOrBlank()) flowOf(emptyList())
            else commentRepository.observeComments(vidId)
        },
        mutuallyBlockedIds
    ) { comments, blocked ->
        BlockChecker.filterComments(comments, blocked)
    }.toUiState(viewModelScope, TAG)

    val notifications: StateFlow<List<AppNotification>> = notificationRepository.observeNotifications(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    fun loadMoreVideos() {
        feedLimit.value += 20L
    }

    fun openComments(videoId: String) {
        activeCommentsVideoId.value = videoId
    }

    fun closeComments() {
        activeCommentsVideoId.value = null
    }

    fun toggleLike(video: VideoItem, currentlyLiked: Boolean) {
        val username = currentUserProfile.value?.username ?: "user"
        viewModelScope.launch {
            videoRepository.toggleLike(video, username, currentlyLiked)
        }
    }

    fun toggleSave(videoId: String, currentlySaved: Boolean) {
        viewModelScope.launch {
            videoRepository.toggleSaveVideo(videoId, currentlySaved)
        }
    }

    fun addComment(video: VideoItem, text: String, parentId: String?, onResult: (Result<Unit>) -> Unit) {
        val profile = currentUserProfile.value
        val username = profile?.username ?: "user"
        viewModelScope.launch {
            val res = commentRepository.addComment(video, username, profile?.avatarUrl, text, parentId)
            onResult(res)
        }
    }

    fun deleteComment(videoId: String, commentId: String, currentCommentCount: Long) {
        viewModelScope.launch {
            commentRepository.deleteComment(videoId, commentId, currentCommentCount)
        }
    }

    fun submitReport(
        targetType: ReportTargetType,
        targetId: String,
        reason: String,
        details: String,
        onResult: (ReportSubmitResult) -> Unit
    ) {
        viewModelScope.launch {
            val res = reportRepository.submitReport(targetType, targetId, reason, details)
            onResult(res)
        }
    }

    fun blockUser(targetUserId: String, targetUsername: String?, targetAvatarUrl: String?, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = blockRepository.blockUser(targetUserId, targetUsername, targetAvatarUrl)
            onResult(res)
        }
    }

    fun unblockUser(targetUserId: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = blockRepository.unblockUser(targetUserId)
            onResult(res)
        }
    }

    fun updatePrivacySettings(privateProfile: Boolean, messagePermission: MessagePermission) {
        viewModelScope.launch {
            userRepository.updatePrivacySettings(privateProfile, messagePermission)
        }
    }

    fun markNotificationsRead() {
        viewModelScope.launch {
            notificationRepository.markAllRead(notifications.value)
        }
    }

    private companion object {
        const val TAG = "FeedVM"
    }
}
