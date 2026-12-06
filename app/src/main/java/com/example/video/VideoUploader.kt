package com.example.video

import android.net.Uri
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

sealed interface UploadProgressState {
    data class Uploading(val progressPercent: Int) : UploadProgressState
    data class Completed(val videoUrl: String, val thumbnailUrl: String?) : UploadProgressState
    data class Failed(val error: Throwable) : UploadProgressState
}

/**
 * Resumable Firebase Storage uploader for videos, thumbnails, avatars, and DM images.
 */
class VideoUploader(
    private val storage: FirebaseStorage = FirebaseStorage.getInstance()
) {
    fun uploadVideoWithThumbnail(
        userId: String,
        videoId: String,
        videoUri: Uri,
        thumbnailUri: Uri?
    ): Flow<UploadProgressState> = callbackFlow {
        val thumbRef = storage.reference.child("thumbnails/$userId/$videoId.jpg")
        val videoRef = storage.reference.child("videos/$userId/$videoId.mp4")

        val uploadTask = videoRef.putFile(videoUri)
        uploadTask.addOnProgressListener { snapshot ->
            val total = snapshot.totalByteCount.coerceAtLeast(1L)
            val pct = ((snapshot.bytesTransferred * 100L) / total).toInt().coerceIn(0, 99)
            trySend(UploadProgressState.Uploading(pct))
        }

        uploadTask.addOnSuccessListener {
            videoRef.downloadUrl
                .addOnSuccessListener { videoDownloadUri ->
                    if (thumbnailUri != null) {
                        thumbRef.putFile(thumbnailUri)
                            .continueWithTask { task ->
                                if (!task.isSuccessful) throw task.exception ?: Exception("Thumbnail upload failed")
                                thumbRef.downloadUrl
                            }
                            .addOnSuccessListener { thumbDownloadUri ->
                                trySend(
                                    UploadProgressState.Completed(
                                        videoUrl = videoDownloadUri.toString(),
                                        thumbnailUrl = thumbDownloadUri.toString()
                                    )
                                )
                                close()
                            }
                            .addOnFailureListener {
                                trySend(
                                    UploadProgressState.Completed(
                                        videoUrl = videoDownloadUri.toString(),
                                        thumbnailUrl = null
                                    )
                                )
                                close()
                            }
                    } else {
                        trySend(
                            UploadProgressState.Completed(
                                videoUrl = videoDownloadUri.toString(),
                                thumbnailUrl = null
                            )
                        )
                        close()
                    }
                }
                .addOnFailureListener { err ->
                    trySend(UploadProgressState.Failed(err))
                    close()
                }
        }

        uploadTask.addOnFailureListener { err ->
            trySend(UploadProgressState.Failed(err))
            close()
        }

        awaitClose {
            if (uploadTask.isInProgress) {
                uploadTask.cancel()
            }
        }
    }

    suspend fun uploadAvatar(userId: String, imageUri: Uri): Result<String> = try {
        val ref = storage.reference.child("avatars/$userId/avatar_${UUID.randomUUID()}.jpg")
        ref.putFile(imageUri).await()
        val url = ref.downloadUrl.await().toString()
        Result.success(url)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun uploadChatImage(chatId: String, userId: String, imageUri: Uri): Result<String> = try {
        val ref = storage.reference.child("chat_images/$chatId/$userId/${UUID.randomUUID()}.jpg")
        ref.putFile(imageUri).await()
        val url = ref.downloadUrl.await().toString()
        Result.success(url)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
