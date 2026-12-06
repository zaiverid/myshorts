package com.example.report

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ReportTargetType(val value: String) {
    VIDEO("video"),
    USER("user"),
    COMMENT("comment"),
    MESSAGE("message")
}

sealed interface ReportSubmitResult {
    data object Success : ReportSubmitResult
    data object RateLimited : ReportSubmitResult
    data object Duplicate : ReportSubmitResult
    data class Error(val message: String) : ReportSubmitResult
}

/**
 * Community Report repository.
 * - Enforces max 10 reports/day/user anti-abuse limit in /users/{uid}/private/info.
 * - Prevents duplicate reports per user+target via deterministic doc ID.
 * - Cloud Functions (functions/index.js) handle server-side counter increments & auto-deletion
 *   at 100 video reports and 200 user profile reports.
 */
class ReportRepository(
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

    suspend fun submitReport(
        targetType: ReportTargetType,
        targetId: String,
        reason: String,
        details: String? = null
    ): ReportSubmitResult {
        val uid = auth.currentUser?.uid
        val sanitizedTarget = targetId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val reportId = "${uid ?: "unauth"}_${targetType.value}_$sanitizedTarget".take(128)
        val path = "reports/$reportId"

        return try {
            val signedInUid = requireUserId()
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val privateRef = db.collection("users").document(signedInUid)
                .collection("private").document("info")
            val privateSnap = privateRef.get().await()

            val currentDay = privateSnap.getString("dailyReportDate")
            val currentCount = if (currentDay == today) {
                (privateSnap.getLong("dailyReportCount") ?: 0L)
            } else {
                0L
            }

            if (currentCount >= MAX_DAILY_REPORTS) {
                return ReportSubmitResult.RateLimited
            }

            val reportRef = db.collection("reports").document(reportId)
            if (reportRef.get().await().exists()) {
                return ReportSubmitResult.Duplicate
            }

            val reportPayload = mutableMapOf<String, Any?>(
                "reporterId" to signedInUid,
                "targetType" to targetType.value,
                "targetId" to targetId.take(200),
                "reason" to reason.take(100),
                "details" to details?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val batch = db.batch()
            batch.set(reportRef, reportPayload)
            if (privateSnap.exists()) {
                batch.update(
                    privateRef,
                    mapOf(
                        "dailyReportDate" to today,
                        "dailyReportCount" to currentCount + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    privateRef,
                    mapOf(
                        "userId" to signedInUid,
                        "dailyReportDate" to today,
                        "dailyReportCount" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            ReportSubmitResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            ReportSubmitResult.Error(e.localizedMessage ?: "Report failed")
        }
    }

    companion object {
        const val MAX_DAILY_REPORTS = 10L
    }
}
