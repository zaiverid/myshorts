package com.example.profile

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.FollowItem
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FollowRepository(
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

    fun observeFollowingIds(userId: String): Flow<Set<String>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "follows"
        emitAll(
            db.collection("follows")
                .whereEqualTo("followerId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FollowItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { it.followingId }
                        .toSet()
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

    suspend fun isFollowing(followerId: String, targetUserId: String): Boolean {
        return try {
            requireUserId()
            db.collection("follows").document("${followerId}_$targetUserId").get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun toggleFollow(
        targetUserId: String,
        actorUsername: String,
        currentlyFollowing: Boolean,
        targetFollowerCount: Long,
        myFollowingCount: Long
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid
        val followId = "${uid ?: "unauth"}_$targetUserId"
        val path = "follows/$followId"
        return try {
            val signedInUid = requireUserId()
            require(signedInUid != targetUserId) { "Cannot follow yourself" }

            val followRef = db.collection("follows").document("${signedInUid}_$targetUserId")
            val meRef = db.collection("users").document(signedInUid)
            val targetRef = db.collection("users").document(targetUserId)

            val batch = db.batch()
            if (currentlyFollowing) {
                batch.delete(followRef)
                if (myFollowingCount > 0L) {
                    batch.update(
                        meRef,
                        mapOf(
                            "followingCount" to FieldValue.increment(-1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (targetFollowerCount > 0L) {
                    batch.update(
                        targetRef,
                        mapOf(
                            "followerCount" to FieldValue.increment(-1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                batch.set(
                    followRef,
                    mapOf(
                        "followerId" to signedInUid,
                        "followingId" to targetUserId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    meRef,
                    mapOf(
                        "followingCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    targetRef,
                    mapOf(
                        "followerCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val notifRef = targetRef.collection("notifications").document()
                batch.set(
                    notifRef,
                    mapOf(
                        "userId" to targetUserId,
                        "type" to "follow",
                        "actorId" to signedInUid,
                        "actorUsername" to actorUsername,
                        "targetId" to signedInUid,
                        "message" to "@$actorUsername started following you",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(!currentlyFollowing)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
