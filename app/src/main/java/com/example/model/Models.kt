package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MessagePermission(val value: String) {
    EVERYONE("everyone"),
    FOLLOWING("following"),
    NOBODY("nobody");

    companion object {
        fun fromRaw(raw: String?): MessagePermission =
            entries.firstOrNull { it.value == raw } ?: EVERYONE
    }
}

enum class ThemeMode(val value: String) {
    LIGHT("light"),
    DARK("dark"),
    SYSTEM("system");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.value == raw } ?: SYSTEM
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val usernameLower: String = "",
    val displayName: String = "",
    val avatarUrl: String? = null,
    val bio: String? = null,
    val videoCount: Long = 0L,
    val likeCount: Long = 0L,
    val followerCount: Long = 0L,
    val followingCount: Long = 0L,
    val reportCount: Long = 0L,
    val suspended: Boolean = false,
    val verified: Boolean = false,
    val privateProfile: Boolean = false,
    val messagePermission: String = MessagePermission.EVERYONE.value,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserPrivateInfo(
    val userId: String = "",
    val email: String? = null,
    val fcmToken: String? = null,
    val dailyReportDate: String? = null,
    val dailyReportCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VideoItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val userAvatarUrl: String? = null,
    val userVerified: Boolean = false,
    val videoUrl: String = "",
    val thumbnailUrl: String? = null,
    val title: String = "",
    val description: String = "",
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val soundName: String = "",
    val visibility: String = "public",
    val tags: List<String> = emptyList(),
    val likeCount: Long = 0L,
    val commentCount: Long = 0L,
    val reportCount: Long = 0L,
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommentItem(
    @DocumentId val id: String = "",
    val videoId: String = "",
    val userId: String = "",
    val username: String = "",
    val userAvatarUrl: String? = null,
    val text: String = "",
    val parentId: String? = null,
    val likeCount: Long = 0L,
    val reportCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReportItem(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val reason: String = "",
    val details: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FollowItem(
    @DocumentId val id: String = "",
    val followerId: String = "",
    val followingId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatItem(
    @DocumentId val id: String = "",
    val participants: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantAvatars: Map<String, String> = emptyMap(),
    val lastMessage: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val lastSenderId: String = "",
    val unreadBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MessageItem(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val participants: List<String> = emptyList(),
    val text: String = "",
    val type: String = "text",
    val imageUrl: String? = null,
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockItem(
    @DocumentId val id: String = "",
    val blockerId: String = "",
    val blockedId: String = "",
    val blockedUsername: String? = null,
    val blockedAvatarUrl: String? = null,
    val reason: String? = null,
    @ServerTimestamp val blockedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "",
    val actorId: String = "",
    val actorUsername: String = "",
    val targetId: String = "",
    val message: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)
