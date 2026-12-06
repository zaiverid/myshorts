package com.example.firebase

import android.content.Context
import com.example.R
import com.example.data.CachedVideoEntity
import com.example.data.LocalCacheDatabase
import com.example.model.VideoItem
import com.example.utils.VideoUtils
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class VideoRepository(
    private val db: FirebaseFirestore,
    private val localDb: LocalCacheDatabase? = null,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localDb = LocalCacheDatabase.getInstance(context.applicationContext)
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")

    fun observePublicFeed(limitCount: Long = 30L): Flow<List<VideoItem>> = flow {
        requireUserId()
        val path = "videos"
        emitAll(
            db.collection("videos")
                .whereEqualTo("visibility", "public")
                .whereEqualTo("deleted", false)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        VideoItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    cacheVideosLocally(items)
                    items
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

    fun observeCachedVideos(): Flow<List<VideoItem>> {
        val dao = localDb?.cachedVideoDao() ?: return flow { emit(emptyList()) }
        return dao.observeCachedVideos().map { entities ->
            entities.map { entity ->
                VideoItem(
                    id = entity.id,
                    userId = entity.userId,
                    username = entity.username,
                    userAvatarUrl = entity.userAvatarUrl,
                    userVerified = entity.userVerified,
                    videoUrl = entity.videoUrl,
                    thumbnailUrl = entity.thumbnailUrl,
                    title = entity.title,
                    description = entity.description,
                    durationMs = entity.durationMs,
                    sizeBytes = entity.sizeBytes,
                    soundName = entity.soundName,
                    likeCount = entity.likeCount,
                    commentCount = entity.commentCount,
                    createdAt = Timestamp(entity.cachedAtMs / 1000L, 0)
                )
            }
        }
    }

    private suspend fun cacheVideosLocally(items: List<VideoItem>) {
        val dao = localDb?.cachedVideoDao() ?: return
        runCatching {
            dao.upsertAll(
                items.take(30).map { v ->
                    CachedVideoEntity(
                        id = v.id,
                        userId = v.userId,
                        username = v.username,
                        userAvatarUrl = v.userAvatarUrl,
                        userVerified = v.userVerified,
                        videoUrl = v.videoUrl,
                        thumbnailUrl = v.thumbnailUrl,
                        title = v.title,
                        description = v.description,
                        durationMs = v.durationMs,
                        sizeBytes = v.sizeBytes,
                        soundName = v.soundName,
                        likeCount = v.likeCount,
                        commentCount = v.commentCount
                    )
                }
            )
        }
    }

    fun observeUserVideos(targetUserId: String): Flow<List<VideoItem>> = flow {
        val signedInUid = requireUserId()
        require(targetUserId.isNotBlank()) { "targetUserId must not be blank" }
        val path = "videos"
        val query = if (signedInUid == targetUserId) {
            db.collection("videos")
                .whereEqualTo("userId", targetUserId)
                .whereEqualTo("deleted", false)
        } else {
            db.collection("videos")
                .whereEqualTo("userId", targetUserId)
                .whereEqualTo("visibility", "public")
                .whereEqualTo("deleted", false)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(VideoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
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

    fun observeLikedVideoIds(userId: String): Flow<Set<String>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/likedVideos"
        emitAll(
            db.collection("users").document(userId).collection("likedVideos")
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

    fun observeSavedVideoIds(userId: String): Flow<Set<String>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/savedVideos"
        emitAll(
            db.collection("users").document(userId).collection("savedVideos")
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

    suspend fun getVideoById(videoId: String): Result<VideoItem?> {
        val path = "videos/$videoId"
        return try {
            requireUserId()
            val snap = db.collection("videos").document(videoId).get().await()
            val video = if (snap.exists()) {
                snap.toObject(VideoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(video)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun getVideosByIds(ids: Set<String>): Result<List<VideoItem>> {
        if (ids.isEmpty()) return Result.success(emptyList())
        return try {
            requireUserId()
            val results = mutableListOf<VideoItem>()
            for (chunk in ids.chunked(10)) {
                val snap = db.collection("videos")
                    .whereEqualTo("visibility", "public")
                    .whereEqualTo("deleted", false)
                    .limit(50)
                    .get()
                    .await()
                val loaded = snap.toObjects(VideoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.id in chunk }
                results.addAll(loaded)
            }
            Result.success(results.distinctBy { it.id }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "videos")
            Result.failure(e)
        }
    }

    suspend fun publishVideo(
        videoId: String,
        username: String,
        userAvatarUrl: String?,
        userVerified: Boolean,
        videoUrl: String,
        thumbnailUrl: String?,
        title: String,
        description: String,
        durationMs: Long,
        sizeBytes: Long,
        soundName: String,
        visibility: String
    ): Result<String> {
        val path = "videos/$videoId"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            val cleanDesc = description.trim().take(300)
            val tags = VideoUtils.extractHashtags("$cleanTitle $cleanDesc")
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "username" to username,
                "userAvatarUrl" to userAvatarUrl?.takeIf { it.isNotBlank() },
                "userVerified" to userVerified,
                "videoUrl" to videoUrl,
                "thumbnailUrl" to thumbnailUrl?.takeIf { it.isNotBlank() },
                "title" to cleanTitle,
                "description" to cleanDesc,
                "durationMs" to durationMs,
                "sizeBytes" to sizeBytes,
                "soundName" to soundName.trim().take(100).ifBlank { "Original sound" },
                "visibility" to if (visibility == "private") "private" else "public",
                "tags" to tags,
                "likeCount" to 0L,
                "commentCount" to 0L,
                "reportCount" to 0L,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val batch = db.batch()
            batch.set(db.collection("videos").document(videoId), payload)
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "videoCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(videoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomic toggle like:
     * - Creates or deletes /videos/{videoId}/likes/{uid}
     * - Atomically increments/decrements video.likeCount (+1/-1)
     * - Syncs /users/{uid}/likedVideos/{videoId}
     * - Sends in-app notification to creator on like
     */
    suspend fun toggleLike(
        video: VideoItem,
        actorUsername: String,
        currentlyLiked: Boolean
    ): Result<Boolean> {
        val path = "videos/${video.id}/likes"
        return try {
            val uid = requireUserId()
            val likeRef = db.collection("videos").document(video.id)
                .collection("likes").document(uid)
            val videoRef = db.collection("videos").document(video.id)
            val userLikedRef = db.collection("users").document(uid)
                .collection("likedVideos").document(video.id)

            val batch = db.batch()
            if (currentlyLiked) {
                batch.delete(likeRef)
                batch.delete(userLikedRef)
                if (video.likeCount > 0L) {
                    batch.update(
                        videoRef,
                        mapOf(
                            "likeCount" to FieldValue.increment(-1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                batch.set(
                    likeRef,
                    mapOf(
                        "userId" to uid,
                        "videoId" to video.id,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    userLikedRef,
                    mapOf(
                        "userId" to uid,
                        "videoId" to video.id,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    videoRef,
                    mapOf(
                        "likeCount" to FieldValue.increment(1L),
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
                            "type" to "like",
                            "actorId" to uid,
                            "actorUsername" to actorUsername,
                            "targetId" to video.id,
                            "message" to "@$actorUsername liked ${video.title}",
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(!currentlyLiked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleSaveVideo(videoId: String, currentlySaved: Boolean): Result<Boolean> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauth"}/savedVideos/$videoId"
        return try {
            val signedInUid = requireUserId()
            val ref = db.collection("users").document(signedInUid)
                .collection("savedVideos").document(videoId)
            if (currentlySaved) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to signedInUid,
                        "videoId" to videoId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(!currentlySaved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteVideo(videoId: String): Result<Unit> {
        val path = "videos/$videoId"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            batch.update(
                db.collection("videos").document(videoId),
                mapOf(
                    "deleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "videoCount" to FieldValue.increment(-1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun searchVideos(queryText: String, excludedUserIds: Set<String> = emptySet()): Result<List<VideoItem>> {
        val path = "videos"
        return try {
            requireUserId()
            val cleaned = queryText.trim().removePrefix("#").lowercase(Locale.US)
            val snap = db.collection("videos")
                .whereEqualTo("visibility", "public")
                .whereEqualTo("deleted", false)
                .limit(60)
                .get()
                .await()

            val results = snap.toObjects(VideoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { v ->
                    v.userId !in excludedUserIds && (
                        cleaned.isBlank() ||
                            v.title.lowercase(Locale.US).contains(cleaned) ||
                            v.description.lowercase(Locale.US).contains(cleaned) ||
                            v.username.lowercase(Locale.US).contains(cleaned) ||
                            v.tags.any { it.contains(cleaned) }
                        )
                }
            Result.success(results)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }
}
