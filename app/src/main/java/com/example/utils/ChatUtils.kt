package com.example.utils

import com.example.model.MessageItem
import java.util.Locale

object ChatUtils {
    const val MAX_MESSAGES_PER_MINUTE = 50
    private const val ONE_MINUTE_MS = 60_000L

    /**
     * Deterministic 1:1 chat ID: sorted(uid1, uid2).join("_").
     */
    fun generateChatId(uid1: String, uid2: String): String {
        return listOf(uid1.trim(), uid2.trim()).sorted().joinToString("_")
    }

    fun getOtherParticipant(participants: List<String>, currentUserId: String): String {
        return participants.firstOrNull { it != currentUserId } ?: ""
    }

    fun isReadByOther(message: MessageItem, currentUserId: String): Boolean {
        return message.readBy.any { it != currentUserId }
    }

    /**
     * Client-side anti-spam rate limiter: max 50 messages per minute.
     */
    class MessageRateLimiter {
        private val recentTimestamps = ArrayDeque<Long>()

        @Synchronized
        fun canSendNow(nowMs: Long = System.currentTimeMillis()): Boolean {
            while (recentTimestamps.isNotEmpty() && nowMs - recentTimestamps.first() > ONE_MINUTE_MS) {
                recentTimestamps.removeFirst()
            }
            if (recentTimestamps.size >= MAX_MESSAGES_PER_MINUTE) {
                return false
            }
            recentTimestamps.addLast(nowMs)
            return true
        }
    }
}

object VideoUtils {
    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
    }

    fun extractHashtags(text: String): List<String> {
        val regex = Regex("#([A-Za-z0-9_]{1,38})")
        return regex.findAll(text)
            .map { it.groupValues[1].lowercase(Locale.US) }
            .distinct()
            .take(10)
            .toList()
    }
}
