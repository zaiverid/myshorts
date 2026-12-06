package com.example.block

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.BlockItem
import com.google.firebase.Firebase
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Manages mutual user blocking:
 * - /users/{me}/blocked/{target} (users I blocked)
 * - /users/{target}/blockedBy/{me} (reverse index so target also hides my content)
 */
class BlockRepository(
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

    fun observeBlockedUsers(userId: String): Flow<List<BlockItem>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/blocked"
        emitAll(
            db.collection("users").document(userId).collection("blocked")
                .snapshots()
                .map { it.toObjects(BlockItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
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

    fun observeBlockedByIds(userId: String): Flow<Set<String>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/blockedBy"
        emitAll(
            db.collection("users").document(userId).collection("blockedBy")
                .snapshots()
                .map { snap -> snap.documents.map { it.id }.toSet() }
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

    /**
     * Combined mutual set of user IDs hidden from the current user (blocked + blockedBy).
     */
    fun observeMutuallyBlockedIds(userId: String): Flow<Set<String>> {
        return combine(
            observeBlockedUsers(userId).map { list -> list.map { it.blockedId }.toSet() },
            observeBlockedByIds(userId)
        ) { myBlocked, blockedBy ->
            myBlocked + blockedBy
        }
    }

    suspend fun blockUser(
        targetUserId: String,
        targetUsername: String?,
        targetAvatarUrl: String?,
        reason: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauth"}/blocked/$targetUserId"
        return try {
            val signedInUid = requireUserId()
            require(signedInUid != targetUserId) { "Cannot block yourself" }

            val batch = db.batch()
            val blockedDoc = db.collection("users").document(signedInUid)
                .collection("blocked").document(targetUserId)
            val blockedPayload = mutableMapOf<String, Any?>(
                "blockerId" to signedInUid,
                "blockedId" to targetUserId,
                "blockedUsername" to targetUsername?.take(30),
                "blockedAvatarUrl" to targetAvatarUrl?.take(1000),
                "reason" to reason?.take(200),
                "blockedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(blockedDoc, blockedPayload)

            val reverseDoc = db.collection("users").document(targetUserId)
                .collection("blockedBy").document(signedInUid)
            batch.set(
                reverseDoc,
                mapOf(
                    "blockerId" to signedInUid,
                    "blockedId" to targetUserId,
                    "blockedAt" to FieldValue.serverTimestamp()
                )
            )

            // Also remove any follow edge from me -> target if present
            val myFollow = db.collection("follows").document("${signedInUid}_$targetUserId")
            batch.delete(myFollow)

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUserId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauth"}/blocked/$targetUserId"
        return try {
            val signedInUid = requireUserId()
            val batch = db.batch()
            batch.delete(
                db.collection("users").document(signedInUid)
                    .collection("blocked").document(targetUserId)
            )
            batch.delete(
                db.collection("users").document(targetUserId)
                    .collection("blockedBy").document(signedInUid)
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun isMutuallyBlocked(targetUserId: String): Boolean {
        val signedInUid = auth.currentUser?.uid ?: return false
        return try {
            val iBlocked = db.collection("users").document(signedInUid)
                .collection("blocked").document(targetUserId).get().await().exists()
            if (iBlocked) return true
            val blockedMe = db.collection("users").document(signedInUid)
                .collection("blockedBy").document(targetUserId).get().await().exists()
            blockedMe
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }
}

object BlockChecker {
    fun filterVideos(
        videos: List<com.example.model.VideoItem>,
        mutuallyBlockedIds: Set<String>
    ): List<com.example.model.VideoItem> {
        if (mutuallyBlockedIds.isEmpty()) return videos
        return videos.filter { it.userId !in mutuallyBlockedIds }
    }

    fun filterComments(
        comments: List<com.example.model.CommentItem>,
        mutuallyBlockedIds: Set<String>
    ): List<com.example.model.CommentItem> {
        if (mutuallyBlockedIds.isEmpty()) return comments
        return comments.filter { it.userId !in mutuallyBlockedIds }
    }
}
