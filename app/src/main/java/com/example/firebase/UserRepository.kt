package com.example.firebase

import android.content.Context
import com.example.R
import com.example.model.MessagePermission
import com.example.model.UserProfile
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
import java.util.Locale

class UserRepository(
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
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getUserProfile(userId: String): Result<UserProfile?> {
        val path = "users/$userId"
        return try {
            requireUserId()
            val snap = db.collection("users").document(userId).get().await()
            val profile = if (snap.exists()) {
                snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun isUsernameAvailable(username: String): Result<Boolean> {
        val normalized = username.trim().lowercase(Locale.US)
        val path = "usernames/$normalized"
        return try {
            requireUserId()
            if (!USERNAME_REGEX.matches(normalized)) {
                return Result.success(false)
            }
            val snap = db.collection("usernames").document(normalized).get().await()
            Result.success(!snap.exists())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    /**
     * Completes one-time onboarding by atomically reserving the username and creating
     * both /users/{uid} (public profile) and /users/{uid}/private/info (PII isolated).
     */
    suspend fun completeOnboarding(
        username: String,
        displayName: String,
        bio: String,
        avatarUrl: String?,
        email: String?
    ): Result<Unit> {
        val normalized = username.trim().lowercase(Locale.US)
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val signedInUid = requireUserId()
            require(USERNAME_REGEX.matches(normalized)) { "Invalid username format" }

            val usernameRef = db.collection("usernames").document(normalized)
            val existingClaim = usernameRef.get().await()
            if (existingClaim.exists() && existingClaim.getString("userId") != signedInUid) {
                return Result.failure(IllegalStateException("USERNAME_TAKEN"))
            }

            val batch = db.batch()
            if (!existingClaim.exists()) {
                batch.set(
                    usernameRef,
                    mapOf(
                        "userId" to signedInUid,
                        "username" to normalized,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val userMap = mutableMapOf<String, Any?>(
                "userId" to signedInUid,
                "username" to normalized,
                "usernameLower" to normalized,
                "displayName" to displayName.trim().take(50).ifBlank { normalized },
                "avatarUrl" to avatarUrl?.takeIf { it.isNotBlank() },
                "bio" to bio.trim().take(200),
                "videoCount" to 0L,
                "likeCount" to 0L,
                "followerCount" to 0L,
                "followingCount" to 0L,
                "reportCount" to 0L,
                "suspended" to false,
                "verified" to false,
                "privateProfile" to false,
                "messagePermission" to MessagePermission.EVERYONE.value,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            batch.set(db.collection("users").document(signedInUid), userMap)

            val privateMap = mutableMapOf<String, Any?>(
                "userId" to signedInUid,
                "email" to email?.take(200),
                "dailyReportCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            batch.set(
                db.collection("users").document(signedInUid).collection("private").document("info"),
                privateMap
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        newUsername: String?,
        oldUsername: String,
        displayName: String,
        bio: String,
        avatarUrl: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val signedInUid = requireUserId()
            val normalizedNew = newUsername?.trim()?.lowercase(Locale.US)
            val updates = mutableMapOf<String, Any>(
                "displayName" to displayName.trim().take(50),
                "bio" to bio.trim().take(200),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!avatarUrl.isNullOrBlank()) {
                updates["avatarUrl"] = avatarUrl
            }

            val batch = db.batch()
            if (!normalizedNew.isNullOrBlank() && normalizedNew != oldUsername) {
                require(USERNAME_REGEX.matches(normalizedNew)) { "Invalid username format" }
                val newClaimRef = db.collection("usernames").document(normalizedNew)
                val claimSnap = newClaimRef.get().await()
                if (claimSnap.exists() && claimSnap.getString("userId") != signedInUid) {
                    return Result.failure(IllegalStateException("USERNAME_TAKEN"))
                }
                batch.set(
                    newClaimRef,
                    mapOf(
                        "userId" to signedInUid,
                        "username" to normalizedNew,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                if (oldUsername.isNotBlank()) {
                    batch.delete(db.collection("usernames").document(oldUsername))
                }
                updates["username"] = normalizedNew
                updates["usernameLower"] = normalizedNew
            }

            batch.update(db.collection("users").document(signedInUid), updates)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivacySettings(
        privateProfile: Boolean,
        messagePermission: MessagePermission
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val signedInUid = requireUserId()
            db.collection("users").document(signedInUid)
                .update(
                    mapOf(
                        "privateProfile" to privateProfile,
                        "messagePermission" to messagePermission.value,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveFcmToken(token: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid/private/info"
        return try {
            db.collection("users").document(uid)
                .collection("private").document("info")
                .update(
                    mapOf(
                        "fcmToken" to token.take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Searches active (non-suspended) users. Query strictly includes .whereEqualTo("suspended", false)
     * to match Firestore security rules.
     */
    suspend fun searchUsers(queryText: String, excludedUserIds: Set<String> = emptySet()): Result<List<UserProfile>> {
        val path = "users"
        return try {
            val signedInUid = requireUserId()
            val cleaned = queryText.trim().removePrefix("@").lowercase(Locale.US)
            val snap = db.collection("users")
                .whereEqualTo("suspended", false)
                .limit(50)
                .get()
                .await()

            val users = snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { user ->
                    user.userId != signedInUid &&
                        user.userId !in excludedUserIds &&
                        (cleaned.isBlank() ||
                            user.usernameLower.contains(cleaned) ||
                            user.displayName.lowercase(Locale.US).contains(cleaned))
                }
            Result.success(users)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    companion object {
        val USERNAME_REGEX = Regex("^[a-z0-9_]{3,20}$")
    }
}
