package com.example.comment

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.CommentItem
import com.example.model.VideoItem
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

class CommentRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")

    fun observeComments(videoId: String): Flow<List<CommentItem>> = flow {
        requireUserId()
        require(videoId.isNotBlank()) { "videoId must not be blank" }
        val path = "videos/$videoId/comments"
        emitAll(
            db.collection("videos").document(videoId).collection("comments")
                .whereEqualTo("videoId", videoId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CommentItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addComment(
        video: VideoItem,
        username: String,
        userAvatarUrl: String?,
        text: String,
        parentId: String? = null
    ): Result<Unit> {
        val path = "videos/${video.id}/comments"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(500)
            require(cleanText.isNotEmpty()) { "Comment text cannot be empty" }

            val commentRef = db.collection("videos").document(video.id)
                .collection("comments").document()
            val payload = mutableMapOf<String, Any?>(
                "videoId" to video.id,
                "userId" to uid,
                "username" to username,
                "userAvatarUrl" to userAvatarUrl?.takeIf { it.isNotBlank() },
                "text" to cleanText,
                "parentId" to parentId?.takeIf { it.isNotBlank() },
                "likeCount" to 0L,
                "reportCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val batch = db.batch()
            batch.set(commentRef, payload)
            batch.update(
                db.collection("videos").document(video.id),
                mapOf(
                    "commentCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (video.userId != uid) {
                val notifRef = db.collection("users").document(video.userId)
                    .collection("notifications").document()
                batch.set(
                    notifRef,
                    mapOf(
                        "userId" to video.userId,
                        "type" to "comment",
                        "actorId" to uid,
                        "actorUsername" to username,
                        "targetId" to video.id,
                        "message" to "@$username: ${cleanText.take(80)}",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteComment(videoId: String, commentId: String, currentCommentCount: Long): Result<Unit> {
        val path = "videos/$videoId/comments/$commentId"
        return try {
            requireUserId()
            val batch = db.batch()
            batch.delete(
                db.collection("videos").document(videoId)
                    .collection("comments").document(commentId)
            )
            if (currentCommentCount > 0L) {
                batch.update(
                    db.collection("videos").document(videoId),
                    mapOf(
                        "commentCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
