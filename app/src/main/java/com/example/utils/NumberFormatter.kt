package com.example.utils

import java.text.NumberFormat
import java.util.Locale

object NumberFormatter {
    fun formatInteger(value: Long): String {
        return NumberFormat.getIntegerInstance(Locale.getDefault()).format(value)
    }

    fun formatCompact(value: Long): String {
        val formatter = NumberFormat.getInstance(Locale.getDefault()).apply {
            maximumFractionDigits = 1
        }
        return when {
            value >= 1_000_000L -> "${formatter.format(value / 1_000_000.0)}M"
            value >= 1_000L -> "${formatter.format(value / 1_000.0)}K"
            else -> formatInteger(value)
        }
    }

    fun formatBytes(bytes: Long): String {
        val formatter = NumberFormat.getInstance(Locale.getDefault()).apply {
            maximumFractionDigits = 1
        }
        return when {
            bytes >= 1024L * 1024L * 1024L -> "${formatter.format(bytes / (1024.0 * 1024.0 * 1024.0))} GB"
            bytes >= 1024L * 1024L -> "${formatter.format(bytes / (1024.0 * 1024.0))} MB"
            bytes >= 1024L -> "${formatter.format(bytes / 1024.0)} KB"
            else -> "$bytes B"
        }
    }
}
