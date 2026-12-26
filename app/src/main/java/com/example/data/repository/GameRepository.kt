package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.data.model.GameMatch
import com.example.data.model.GameType
import com.example.data.model.PublicProfile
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
import java.util.UUID

class GameRepository(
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
            ?: throw IllegalStateException("Please sign in to play online games.")

    fun observeMyGames(userId: String): Flow<List<GameMatch>> =
        db.collection("games")
            .whereArrayContains("participantUids", userId)
            .limit(GAMES_LIMIT.toLong())
            .snapshots()
            .map { snap ->
                snap.toObjects(GameMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "games")
                }
                throw error
            }

    fun observeGame(gameId: String, currentUserId: String): Flow<GameMatch?> =
        db.collection("games").document(gameId)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(GameMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == currentUserId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "games/$gameId")
                }
                throw error
            }

    suspend fun createInvite(
        gameType: GameType,
        hostProfile: PublicProfile,
        guestProfile: PublicProfile,
        initialStateJson: String
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val guestUid = guestProfile.userId.ifBlank { guestProfile.id }
        if (guestUid.isBlank() || guestUid == uid) {
            return Result.failure(IllegalArgumentException("Please pick a friend to challenge."))
        }
        val gameId = "gm_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        val path = "games/$gameId"
        return try {
            val payload = mapOf(
                "gameType" to gameType.key,
                "status" to "invited",
                "hostUid" to uid,
                "guestUid" to guestUid,
                "participantUids" to listOf(uid, guestUid),
                "hostName" to hostProfile.displayName.ifBlank { "Player 1" }.take(60),
                "guestName" to guestProfile.displayName.ifBlank { "Player 2" }.take(60),
                "hostAvatarConfig" to hostProfile.avatarConfig.take(160),
                "guestAvatarConfig" to guestProfile.avatarConfig.take(160),
                "hostGradient" to hostProfile.avatarGradient.ifBlank { "caramel" }.take(30),
                "guestGradient" to guestProfile.avatarGradient.ifBlank { "slate" }.take(30),
                "currentTurnUid" to uid,
                "winnerUid" to "",
                "round" to 1,
                "hostScore" to 0,
                "guestScore" to 0,
                "stateJson" to initialStateJson.take(8000),
                "revision" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("games").document(gameId).set(payload).await()
            Result.success(gameId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptInvite(gameId: String, guestAvatarConfig: String? = null): Result<Unit> {
        val updates = mutableMapOf<String, Any>(
            "status" to "active",
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!guestAvatarConfig.isNullOrBlank()) {
            updates["guestAvatarConfig"] = guestAvatarConfig.take(160)
        }
        return updateMatch(gameId, updates)
    }

    suspend fun declineInvite(gameId: String): Result<Unit> =
        updateMatch(
            gameId,
            mapOf(
                "status" to "declined",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

    suspend fun updateMatchState(
        gameId: String,
        status: String? = null,
        currentTurnUid: String? = null,
        winnerUid: String? = null,
        round: Int? = null,
        hostScore: Int? = null,
        guestScore: Int? = null,
        stateJson: String? = null
    ): Result<Unit> {
        val updates = mutableMapOf<String, Any>(
            "revision" to FieldValue.increment(1L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (status != null) updates["status"] = status
        if (currentTurnUid != null) updates["currentTurnUid"] = currentTurnUid
        if (winnerUid != null) updates["winnerUid"] = winnerUid
        if (round != null) updates["round"] = round.coerceIn(1, 50)
        if (hostScore != null) updates["hostScore"] = hostScore.coerceIn(0, 10_000)
        if (guestScore != null) updates["guestScore"] = guestScore.coerceIn(0, 10_000)
        if (stateJson != null) updates["stateJson"] = stateJson.take(8000)
        return updateMatch(gameId, updates)
    }

    /**
     * Atomically merges a player's Tug-of-War pull delta on top of the latest server state
     * using a Firestore transaction so concurrent Host + Guest taps never overwrite each other.
     */
    suspend fun commitTugOfWarDelta(
        gameId: String,
        isHost: Boolean,
        deltaPulls: Int
    ): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (deltaPulls <= 0) return Result.success(Unit)
        val clampedDelta = deltaPulls.coerceIn(1, 30)
        val path = "games/$gameId"
        return try {
            val docRef = db.collection("games").document(gameId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) return@runTransaction null
                val status = snap.getString("status").orEmpty()
                if (status == "finished" || status == "declined") return@runTransaction null
                val currentJson = snap.getString("stateJson")
                val currentState = com.example.feature.games.TugOfWarState.decode(currentJson)
                val nextState = com.example.feature.games.TugOfWarEngine.addPulls(
                    state = currentState,
                    isHost = isHost,
                    delta = clampedDelta
                )
                if (nextState == currentState) return@runTransaction null

                val hostUid = snap.getString("hostUid").orEmpty()
                val guestUid = snap.getString("guestUid").orEmpty()
                val winnerUid = when (nextState.winner) {
                    "H" -> hostUid
                    "G" -> guestUid
                    else -> ""
                }
                val nextStatus = if (nextState.winner.isNotEmpty()) "finished" else "active"
                val nextRev = (snap.getLong("revision") ?: 0L) + 1L

                tx.update(
                    docRef,
                    mapOf(
                        "status" to nextStatus,
                        "winnerUid" to winnerUid,
                        "hostScore" to nextState.hostPulls.coerceIn(0, 10_000),
                        "guestScore" to nextState.guestPulls.coerceIn(0, 10_000),
                        "stateJson" to nextState.encode().take(8000),
                        "revision" to nextRev,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMatch(gameId: String): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "games/$gameId"
        return try {
            db.collection("games").document(gameId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun updateMatch(gameId: String, updates: Map<String, Any>): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "games/$gameId"
        return try {
            db.collection("games").document(gameId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val GAMES_LIMIT = 40
    }
}
