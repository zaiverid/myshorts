package com.example.chat

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.block.BlockRepository
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.ChatItem
import com.example.model.MessageItem
import com.example.model.MessagePermission
import com.example.model.UserProfile
import com.example.profile.FollowRepository
import com.example.utils.ChatUtils
import com.example.video.VideoUploader
import com.example.video.VideoValidator
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

sealed interface SendMessageResult {
    data object Success : SendMessageResult
    data object Blocked : SendMessageResult
    data object PermissionDenied : SendMessageResult
    data object RateLimited : SendMessageResult
    data object ImageTooLarge : SendMessageResult
    data class Error(val message: String) : SendMessageResult
}

/**
 * Direct Messages (DM) repository + ChatManager security checks:
 * - Deterministic chatId = sorted(uid1, uid2).join("_")
 * - Real-time Firestore snapshot listeners for chat list & chat room
 * - Mutual block check + recipient messagePermission check + 50 msg/min rate limit
 */
class ChatRepository(
    private val db: FirebaseFirestore,
    private val blockRepository: BlockRepository,
    private val followRepository: FollowRepository,
    private val uploader: VideoUploader = VideoUploader(),
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        blockRepository = BlockRepository(context.applicationContext),
        followRepository = FollowRepository(context.applicationContext)
    )

    private val rateLimiter = ChatUtils.MessageRateLimiter()

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")

    fun observeChats(userId: String): Flow<List<ChatItem>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("participants", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(chatId: String, currentUserId: String, limitCount: Long = 50L): Flow<List<MessageItem>> = flow {
        require(chatId.isNotBlank()) { "chatId must not be blank" }
        require(currentUserId.isNotBlank()) { "currentUserId must not be blank" }
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("participants", currentUserId)
                .limit(limitCount)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MessageItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == currentUserId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun sendTextMessage(
        senderProfile: UserProfile,
        recipientProfile: UserProfile,
        text: String
    ): SendMessageResult {
        val cleanText = text.trim().take(1000)
        if (cleanText.isEmpty()) return SendMessageResult.Error("Empty message")
        return sendMessageInternal(
            senderProfile = senderProfile,
            recipientProfile = recipientProfile,
            text = cleanText,
            type = "text",
            imageUrl = null
        )
    }

    suspend fun sendImageMessage(
        context: Context,
        senderProfile: UserProfile,
        recipientProfile: UserProfile,
        imageUri: Uri,
        caption: String = ""
    ): SendMessageResult {
        if (!VideoValidator.isChatImageWithinLimit(context, imageUri)) {
            return SendMessageResult.ImageTooLarge
        }
        val chatId = ChatUtils.generateChatId(senderProfile.userId, recipientProfile.userId)
        val uploadResult = uploader.uploadChatImage(chatId, senderProfile.userId, imageUri)
        val imageUrl = uploadResult.getOrElse { err ->
            return SendMessageResult.Error(err.localizedMessage ?: "Failed to upload image")
        }
        return sendMessageInternal(
            senderProfile = senderProfile,
            recipientProfile = recipientProfile,
            text = caption.trim().take(1000),
            type = "image",
            imageUrl = imageUrl
        )
    }

    private suspend fun sendMessageInternal(
        senderProfile: UserProfile,
        recipientProfile: UserProfile,
        text: String,
        type: String,
        imageUrl: String?
    ): SendMessageResult {
        val senderId = senderProfile.userId
        val recipientId = recipientProfile.userId
        val chatId = ChatUtils.generateChatId(senderId, recipientId)
        val path = "chats/$chatId/messages"

        return try {
            requireUserId()
            if (!rateLimiter.canSendNow()) {
                return SendMessageResult.RateLimited
            }
            if (blockRepository.isMutuallyBlocked(recipientId)) {
                return SendMessageResult.Blocked
            }

            // Enforce recipient DM message request setting (everyone / following / nobody)
            val perm = MessagePermission.fromRaw(recipientProfile.messagePermission)
            when (perm) {
                MessagePermission.NOBODY -> return SendMessageResult.PermissionDenied
                MessagePermission.FOLLOWING -> {
                    val recipientFollowsSender = followRepository.isFollowing(recipientId, senderId)
                    if (!recipientFollowsSender) {
                        return SendMessageResult.PermissionDenied
                    }
                }
                MessagePermission.EVERYONE -> Unit
            }

            val participants = listOf(senderId, recipientId).sorted()
            val chatRef = db.collection("chats").document(chatId)
            val existingChat = chatRef.get().await()
            val msgRef = chatRef.collection("messages").document()

            val previewText = if (type == "image") "[Photo]" else text.take(500)
            val namesMap = mapOf(
                senderId to senderProfile.username,
                recipientId to recipientProfile.username
            )
            val avatarsMap = buildMap {
                senderProfile.avatarUrl?.let { put(senderId, it) }
                recipientProfile.avatarUrl?.let { put(recipientId, it) }
            }

            val batch = db.batch()
            if (existingChat.exists()) {
                batch.update(
                    chatRef,
                    mapOf(
                        "participantNames" to namesMap,
                        "participantAvatars" to avatarsMap,
                        "lastMessage" to previewText,
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "lastSenderId" to senderId,
                        "unreadBy" to listOf(recipientId),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    chatRef,
                    mapOf(
                        "participants" to participants,
                        "participantNames" to namesMap,
                        "participantAvatars" to avatarsMap,
                        "lastMessage" to previewText,
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "lastSenderId" to senderId,
                        "unreadBy" to listOf(recipientId),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val msgPayload = mutableMapOf<String, Any?>(
                "chatId" to chatId,
                "senderId" to senderId,
                "participants" to participants,
                "text" to text,
                "type" to type,
                "imageUrl" to imageUrl,
                "readBy" to listOf(senderId),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(msgRef, msgPayload)

            val notifRef = db.collection("users").document(recipientId)
                .collection("notifications").document()
            batch.set(
                notifRef,
                mapOf(
                    "userId" to recipientId,
                    "type" to "message",
                    "actorId" to senderId,
                    "actorUsername" to senderProfile.username,
                    "targetId" to chatId,
                    "message" to "@${senderProfile.username}: ${previewText.take(80)}",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            SendMessageResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            val msg = e.localizedMessage ?: ""
            if (msg.contains("PERMISSION_DENIED", ignoreCase = true)) {
                SendMessageResult.Blocked
            } else {
                SendMessageResult.Error(msg.ifBlank { "Failed to send message" })
            }
        }
    }

    suspend fun markChatRead(chatId: String, messages: List<MessageItem>): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            val uid = requireUserId()
            val chatRef = db.collection("chats").document(chatId)
            val chatSnap = chatRef.get().await()
            if (!chatSnap.exists()) return Result.success(Unit)

            val batch = db.batch()
            val unread = (chatSnap.get("unreadBy") as? List<*>)?.filterIsInstance<String>().orEmpty()
            if (uid in unread) {
                batch.update(
                    chatRef,
                    mapOf(
                        "unreadBy" to unread.filter { it != uid },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            messages.filter { uid !in it.readBy && it.id.isNotBlank() }
                .take(25)
                .forEach { msg ->
                    val msgRef = chatRef.collection("messages").document(msg.id)
                    batch.update(msgRef, "readBy", (msg.readBy + uid).distinct().take(2))
                }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
