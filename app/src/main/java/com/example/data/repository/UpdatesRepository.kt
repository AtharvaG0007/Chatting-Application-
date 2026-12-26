package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.data.model.PublicProfile
import com.example.data.model.StatusUpdate
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

class UpdatesRepository(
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

    fun observeActiveUpdates(userId: String): Flow<List<StatusUpdate>> =
        db.collection("status_updates")
            .whereArrayContains("audienceUids", userId)
            .limit(UPDATES_LIMIT.toLong())
            .snapshots()
            .map { snap ->
                val nowMs = System.currentTimeMillis()
                snap.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { update ->
                        val exp = update.expiresAt?.toDate()?.time ?: Long.MAX_VALUE
                        exp > nowMs
                    }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "status_updates")
                }
                throw error
            }

    suspend fun postStatusUpdate(
        author: PublicProfile,
        body: String,
        imageData: String? = null,
        backgroundStyle: String = "mocha_dusk",
        audienceUids: List<String>
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanBody = body.trim().take(500)
        if (cleanBody.isBlank() && imageData.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Add text or a photo for your update"))
        }
        val updateId = "upd_${UUID.randomUUID().toString().replace("-", "").take(22)}"
        val path = "status_updates/$updateId"
        return try {
            val fullAudience = (listOf(uid) + audienceUids).distinct().take(50)
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + 24L * 60 * 60 * 1000))
            val payload = mutableMapOf<String, Any?>(
                "authorId" to uid,
                "authorName" to author.displayName.ifBlank { "Nova User" }.take(60),
                "authorGradient" to author.avatarGradient.ifBlank { "caramel" },
                "body" to cleanBody,
                "imageData" to imageData?.take(89_900),
                "backgroundStyle" to backgroundStyle.take(30),
                "audienceUids" to fullAudience,
                "viewedByUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to expiresAt,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.collection("status_updates").document(updateId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markUpdateViewed(updateId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "status_updates/$updateId"
        return try {
            db.collection("status_updates").document(updateId).update(
                mapOf(
                    "viewedByUids" to FieldValue.arrayUnion(uid),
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

    suspend fun deleteStatusUpdate(updateId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "status_updates/$updateId"
        return try {
            require(uid.isNotBlank())
            db.collection("status_updates").document(updateId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val UPDATES_LIMIT = 40
    }
}
