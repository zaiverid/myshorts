package com.example.utils

import com.google.firebase.Timestamp
import java.text.DateFormat
import java.util.Date
import java.util.Locale

object DateFormatter {
    fun formatDate(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        return DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()).format(date)
    }

    fun formatDateTime(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        return DateFormat.getDateTimeInstance(
            DateFormat.SHORT,
            DateFormat.SHORT,
            Locale.getDefault()
        ).format(date)
    }

    fun formatTime(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        return DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(date)
    }
}
