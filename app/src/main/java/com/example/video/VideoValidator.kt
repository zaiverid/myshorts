package com.example.video

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Strict upload validator enforcing MyShorts community upload limits:
 * - Max duration: 3 minutes (180,000 ms)
 * - Max size: 500 MB (524,288,000 bytes) — rejected strictly without auto-compression
 * - Max chat image size: 5 MB (5,242,880 bytes)
 */
object VideoValidator {
    const val MAX_VIDEO_DURATION_MS = 180_000L
    const val MAX_VIDEO_SIZE_BYTES = 500L * 1024L * 1024L
    const val MAX_CHAT_IMAGE_SIZE_BYTES = 5L * 1024L * 1024L

    sealed interface VideoValidationResult {
        data class Valid(val durationMs: Long, val sizeBytes: Long) : VideoValidationResult
        data class TooLong(val durationSeconds: Long) : VideoValidationResult
        data class TooLarge(val sizeBytes: Long) : VideoValidationResult
        data class Invalid(val reason: String) : VideoValidationResult
    }

    suspend fun validateVideo(context: Context, uri: Uri): VideoValidationResult =
        withContext(Dispatchers.IO) {
            val sizeBytes = queryFileSize(context, uri)
            if (sizeBytes <= 0L) {
                return@withContext VideoValidationResult.Invalid("Cannot read video size")
            }
            if (sizeBytes > MAX_VIDEO_SIZE_BYTES) {
                return@withContext VideoValidationResult.TooLarge(sizeBytes)
            }

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val durationStr =
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                val durationMs = durationStr?.toLongOrNull() ?: 0L
                if (durationMs <= 0L) {
                    return@withContext VideoValidationResult.Invalid("Cannot read video duration")
                }
                if (durationMs > MAX_VIDEO_DURATION_MS) {
                    return@withContext VideoValidationResult.TooLong(durationMs / 1000L)
                }
                VideoValidationResult.Valid(durationMs = durationMs, sizeBytes = sizeBytes)
            } catch (e: Exception) {
                VideoValidationResult.Invalid(e.localizedMessage ?: "Invalid video file")
            } finally {
                runCatching { retriever.release() }
            }
        }

    suspend fun isChatImageWithinLimit(context: Context, uri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val sizeBytes = queryFileSize(context, uri)
            sizeBytes in 1L..MAX_CHAT_IMAGE_SIZE_BYTES
        }

    fun queryFileSize(context: Context, uri: Uri): Long {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0) {
                        val size = cursor.getLong(idx)
                        if (size > 0L) return size
                    }
                }
            }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
    }
}
