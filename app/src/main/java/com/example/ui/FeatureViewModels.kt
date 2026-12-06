package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.block.BlockChecker
import com.example.block.BlockRepository
import com.example.chat.ChatRepository
import com.example.chat.SendMessageResult
import com.example.data.LocalCacheDatabase
import com.example.data.RecentSearchEntity
import com.example.firebase.UserRepository
import com.example.firebase.VideoRepository
import com.example.model.ChatItem
import com.example.model.MessageItem
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.VideoItem
import com.example.profile.FollowRepository
import com.example.utils.ChatUtils
import com.example.video.ThumbnailGenerator
import com.example.video.UploadProgressState
import com.example.video.VideoUploader
import com.example.video.VideoValidator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import java.util.UUID

sealed interface UploadUiState {
    data object Idle : UploadUiState
    data object Validating : UploadUiState
    data class Ready(val uri: Uri, val thumbnailUri: Uri?, val durationMs: Long, val sizeBytes: Long) : UploadUiState
    data class ValidationError(val result: VideoValidator.VideoValidationResult) : UploadUiState
    data class Uploading(val progressPercent: Int) : UploadUiState
    data class Published(val videoId: String) : UploadUiState
    data class UploadError(val message: String) : UploadUiState
}

class UploadViewModel(
    private val currentUserId: String,
    private val videoRepository: VideoRepository,
    private val uploader: VideoUploader
) : ViewModel() {

    private val _state = MutableStateFlow<UploadUiState>(UploadUiState.Idle)
    val state: StateFlow<UploadUiState> = _state.asStateFlow()

    fun onVideoSelected(context: Context, uri: Uri) {
        viewModelScope.launch {
            _state.value = UploadUiState.Validating
            when (val result = VideoValidator.validateVideo(context, uri)) {
                is VideoValidator.VideoValidationResult.Valid -> {
                    val thumb = ThumbnailGenerator.generateMiddleFrameThumbnail(
                        context = context,
                        videoUri = uri,
                        durationMs = result.durationMs
                    )
                    _state.value = UploadUiState.Ready(
                        uri = uri,
                        thumbnailUri = thumb,
                        durationMs = result.durationMs,
                        sizeBytes = result.sizeBytes
                    )
                }
                else -> _state.value = UploadUiState.ValidationError(result)
            }
        }
    }

    fun publishVideo(
        profile: UserProfile,
        title: String,
        description: String,
        soundName: String,
        visibility: String
    ) {
        val current = _state.value as? UploadUiState.Ready ?: return
        val videoId = UUID.randomUUID().toString().replace("-", "").take(20)
        viewModelScope.launch {
            _state.value = UploadUiState.Uploading(0)
            uploader.uploadVideoWithThumbnail(
                userId = currentUserId,
                videoId = videoId,
                videoUri = current.uri,
                thumbnailUri = current.thumbnailUri
            ).collect { progress ->
                when (progress) {
                    is UploadProgressState.Uploading -> {
                        _state.value = UploadUiState.Uploading(progress.progressPercent)
                    }
                    is UploadProgressState.Completed -> {
                        val res = videoRepository.publishVideo(
                            videoId = videoId,
                            username = profile.username,
                            userAvatarUrl = profile.avatarUrl,
                            userVerified = profile.verified,
                            videoUrl = progress.videoUrl,
                            thumbnailUrl = progress.thumbnailUrl,
                            title = title,
                            description = description,
                            durationMs = current.durationMs,
                            sizeBytes = current.sizeBytes,
                            soundName = soundName,
                            visibility = visibility
                        )
                        if (res.isSuccess) {
                            _state.value = UploadUiState.Published(videoId)
                        } else {
                            _state.value = UploadUiState.UploadError(
                                res.exceptionOrNull()?.localizedMessage ?: "Failed to save video"
                            )
                        }
                    }
                    is UploadProgressState.Failed -> {
                        _state.value = UploadUiState.UploadError(
                            progress.error.localizedMessage ?: "Upload failed"
                        )
                    }
                }
            }
        }
    }

    fun reset() {
        _state.value = UploadUiState.Idle
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val currentUserId: String,
    private val chatRepository: ChatRepository,
    private val userRepository: UserRepository,
    private val blockRepository: BlockRepository
) : ViewModel() {

    private val activeChatId = MutableStateFlow<String?>(null)

    val chatsState: StateFlow<UiState<List<ChatItem>>> = combine(
        chatRepository.observeChats(currentUserId),
        blockRepository.observeMutuallyBlockedIds(currentUserId)
    ) { chats, blocked ->
        chats.filter { chat ->
            val other = ChatUtils.getOtherParticipant(chat.participants, currentUserId)
            other.isNotBlank() && other !in blocked
        }
    }
        .map<List<ChatItem>, UiState<List<ChatItem>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Chats observe error", fsErr ?: error)
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load chats"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val messagesState: StateFlow<UiState<List<MessageItem>>> = activeChatId
        .flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) flowOf(emptyList())
            else chatRepository.observeMessages(chatId, currentUserId)
        }
        .map<List<MessageItem>, UiState<List<MessageItem>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Messages observe error", fsErr ?: error)
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load messages"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _userSearchResults = MutableStateFlow<List<UserProfile>>(emptyList())
    val userSearchResults: StateFlow<List<UserProfile>> = _userSearchResults.asStateFlow()

    private val _isSearchingUsers = MutableStateFlow(false)
    val isSearchingUsers: StateFlow<Boolean> = _isSearchingUsers.asStateFlow()

    fun openChat(chatId: String) {
        activeChatId.value = chatId
    }

    fun closeChat() {
        activeChatId.value = null
    }

    fun markRead(chatId: String, messages: List<MessageItem>) {
        viewModelScope.launch {
            chatRepository.markChatRead(chatId, messages)
        }
    }

    fun searchUsersForChat(query: String, blockedIds: Set<String>) {
        viewModelScope.launch {
            _isSearchingUsers.value = true
            userRepository.searchUsers(query, blockedIds)
                .onSuccess { _userSearchResults.value = it }
            _isSearchingUsers.value = false
        }
    }

    fun sendText(
        senderProfile: UserProfile,
        recipientProfile: UserProfile,
        text: String,
        onResult: (SendMessageResult) -> Unit
    ) {
        viewModelScope.launch {
            onResult(chatRepository.sendTextMessage(senderProfile, recipientProfile, text))
        }
    }

    fun sendImage(
        context: Context,
        senderProfile: UserProfile,
        recipientProfile: UserProfile,
        imageUri: Uri,
        onResult: (SendMessageResult) -> Unit
    ) {
        viewModelScope.launch {
            onResult(chatRepository.sendImageMessage(context, senderProfile, recipientProfile, imageUri))
        }
    }

    suspend fun loadRecipientProfile(userId: String): UserProfile? =
        userRepository.getUserProfile(userId).getOrNull()

    private companion object {
        const val TAG = "ChatVM"
    }
}

class ProfileAndSearchViewModel(
    private val currentUserId: String,
    private val userRepository: UserRepository,
    private val videoRepository: VideoRepository,
    private val followRepository: FollowRepository,
    private val blockRepository: BlockRepository,
    private val uploader: VideoUploader,
    localDb: LocalCacheDatabase
) : ViewModel() {

    private val recentSearchDao = localDb.recentSearchDao()

    val recentSearches: StateFlow<List<String>> = recentSearchDao.observeRecentSearches()
        .map { list -> list.map { it.query } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _searchVideos = MutableStateFlow<List<VideoItem>>(emptyList())
    val searchVideos: StateFlow<List<VideoItem>> = _searchVideos.asStateFlow()

    private val _searchUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val searchUsers: StateFlow<List<UserProfile>> = _searchUsers.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    fun performSearch(query: String, blockedIds: Set<String>) {
        val clean = query.trim()
        viewModelScope.launch {
            _isSearching.value = true
            if (clean.isNotEmpty()) {
                recentSearchDao.insertSearch(RecentSearchEntity(query = clean))
            }
            videoRepository.searchVideos(clean, blockedIds).onSuccess { _searchVideos.value = it }
            userRepository.searchUsers(clean, blockedIds).onSuccess { _searchUsers.value = it }
            _isSearching.value = false
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { recentSearchDao.clearAll() }
    }

    suspend fun loadProfileData(
        targetUserId: String,
        mutuallyBlockedIds: Set<String>
    ): Triple<UserProfile?, List<VideoItem>, Boolean> {
        if (targetUserId in mutuallyBlockedIds || blockRepository.isMutuallyBlocked(targetUserId)) {
            return Triple(null, emptyList(), true)
        }
        val profile = userRepository.getUserProfile(targetUserId).getOrNull()
        val videos = if (profile != null && !profile.suspended) {
            val all = videoRepository.searchVideos("", mutuallyBlockedIds).getOrDefault(emptyList())
                .filter { it.userId == targetUserId }
            all
        } else emptyList()
        return Triple(profile, videos, false)
    }

    fun observeOwnVideos(): kotlinx.coroutines.flow.Flow<List<VideoItem>> =
        videoRepository.observeUserVideos(currentUserId)

    suspend fun loadVideosByIds(ids: Set<String>, blockedIds: Set<String>): List<VideoItem> {
        val list = videoRepository.getVideosByIds(ids).getOrDefault(emptyList())
        return BlockChecker.filterVideos(list, blockedIds)
    }

    fun toggleFollow(
        targetProfile: UserProfile,
        actorUsername: String,
        currentlyFollowing: Boolean,
        myFollowingCount: Long,
        onDone: (Result<Boolean>) -> Unit
    ) {
        viewModelScope.launch {
            val res = followRepository.toggleFollow(
                targetUserId = targetProfile.userId,
                actorUsername = actorUsername,
                currentlyFollowing = currentlyFollowing,
                targetFollowerCount = targetProfile.followerCount,
                myFollowingCount = myFollowingCount
            )
            onDone(res)
        }
    }

    fun updateProfile(
        newUsername: String?,
        oldUsername: String,
        displayName: String,
        bio: String,
        avatarUri: Uri?,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val uploadedAvatar = if (avatarUri != null) {
                uploader.uploadAvatar(currentUserId, avatarUri).getOrNull()
            } else null
            val res = userRepository.updateProfile(
                newUsername = newUsername,
                oldUsername = oldUsername,
                displayName = displayName,
                bio = bio,
                avatarUrl = uploadedAvatar
            )
            onDone(res)
        }
    }

    fun deleteOwnVideo(videoId: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            onDone(videoRepository.deleteVideo(videoId))
        }
    }
}
