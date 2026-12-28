package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.data.model.BlockedUser
import com.example.data.model.FriendRequest
import com.example.data.model.MessageRequest
import com.example.data.model.PrivateUser
import com.example.data.model.PublicProfile
import com.example.feature.chats.MessageRequestPolicy
import com.example.ui.theme.gradientKeyForSeed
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Bounded, thread-safe in-memory profile cache shared across Chats, Notifications, and ChatRooms.
 * Eliminates subscribing to ALL discoverable users from every individual chat screen.
 */
object ProfileCache {
    private const val MAX_ENTRIES = 200
    private val lock = Any()
    private val cache = object : LinkedHashMap<String, PublicProfile>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PublicProfile>?): Boolean =
            size > MAX_ENTRIES
    }

    fun get(uid: String): PublicProfile? = synchronized(lock) { cache[uid] }

    fun put(profile: PublicProfile) {
        val key = profile.userId.ifBlank { profile.id }
        if (key.isBlank()) return
        synchronized(lock) { cache[key] = profile }
    }

    fun putAll(profiles: Map<String, PublicProfile>) {
        if (profiles.isEmpty()) return
        synchronized(lock) {
            profiles.forEach { (k, v) ->
                val key = k.ifBlank { v.userId.ifBlank { v.id } }
                if (key.isNotBlank()) cache[key] = v
            }
        }
    }

    fun getMany(uids: Collection<String>): Map<String, PublicProfile> = synchronized(lock) {
        buildMap {
            uids.forEach { uid ->
                cache[uid]?.let { put(uid, it) }
            }
        }
    }

    fun snapshot(): Map<String, PublicProfile> = synchronized(lock) { cache.toMap() }

    fun missingUids(uids: Collection<String>): List<String> = synchronized(lock) {
        uids.asSequence()
            .filter { it.isNotBlank() && !cache.containsKey(it) }
            .distinct()
            .toList()
    }

    fun clear() = synchronized(lock) { cache.clear() }
}

class ProfileRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        com.example.core.firebase.NovaFirestore.getInstance(context)
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    suspend fun ensureProfileInitialized(
        preferredDisplayName: String = "",
        preferredUsername: String = ""
    ): Result<PublicProfile> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not authenticated"))
        val uid = user.uid
        val publicPath = "public_profiles/$uid"
        val privatePath = "users/$uid"
        return try {
            val existingSnap = db.collection("public_profiles").document(uid).get().await()
            if (existingSnap.exists()) {
                val privateSnap = db.collection("users").document(uid).get().await()
                if (!privateSnap.exists()) {
                    val privatePayload = mapOf(
                        "userId" to uid,
                        "email" to (user.email?.take(120) ?: ""),
                        "notificationsEnabled" to true,
                        "readReceiptsEnabled" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    db.collection("users").document(uid).set(privatePayload).await()
                }
                val existing = existingSnap.toObject(
                    PublicProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: PublicProfile(id = uid, userId = uid)
                return Result.success(existing)
            }

            val rawName = preferredDisplayName.trim()
                .ifBlank { user.displayName?.trim().orEmpty() }
                .ifBlank { user.email?.substringBefore("@")?.replace(".", " ")?.replaceFirstChar { it.uppercase() } ?: "Nova User" }
                .take(60)

            val rawUsernameBase = preferredUsername.trim()
                .removePrefix("@")
                .ifBlank { user.email?.substringBefore("@").orEmpty() }
                .ifBlank { rawName }
                .lowercase()
                .replace(Regex("[^a-z0-9._]"), "")
                .take(22)
                .ifBlank { "nova" }

            val candidateUsername = if (rawUsernameBase.length < 3) {
                "${rawUsernameBase}_${uid.take(4).lowercase()}"
            } else {
                rawUsernameBase
            }

            val gradient = gradientKeyForSeed(uid)
            val publicPayload = mapOf(
                "userId" to uid,
                "username" to candidateUsername,
                "displayName" to rawName,
                "bio" to "Available on Nova Chat",
                "avatarGradient" to gradient,
                "online" to false,
                "discoverable" to true,
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("public_profiles").document(uid).set(publicPayload).await()

            val privateSnap = db.collection("users").document(uid).get().await()
            if (!privateSnap.exists()) {
                val privatePayload = mapOf(
                    "userId" to uid,
                    "email" to (user.email?.take(120) ?: ""),
                    "notificationsEnabled" to true,
                    "readReceiptsEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("users").document(uid).set(privatePayload).await()
            }

            Result.success(
                PublicProfile(
                    id = uid,
                    userId = uid,
                    username = candidateUsername,
                    displayName = rawName,
                    bio = "Available on Nova Chat",
                    avatarGradient = gradient,
                    online = false,
                    discoverable = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$publicPath | $privatePath")
            Result.failure(e)
        }
    }

    /**
     * Shares a single per-UID `public_profiles/{uid}` listener across ChatsViewModel and open rooms.
     */
    fun observeMyProfile(userId: String): Flow<PublicProfile?> =
        SharedUserStreams.observeMyProfile(db, userId)
            .transform { state ->
                when (state) {
                    SharedStreamState.Loading -> Unit
                    is SharedStreamState.Data -> emit(state.value)
                    is SharedStreamState.Error -> throw state.throwable
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "public_profiles/$userId")
                }
                throw error
            }

    /**
     * Shares a single per-UID `users/{uid}` listener with DiscreetNotificationWatcher.
     */
    fun observePrivateUser(userId: String): Flow<PrivateUser?> =
        SharedUserStreams.observePrivateUser(db, userId)
            .transform { state ->
                when (state) {
                    SharedStreamState.Loading -> Unit
                    is SharedStreamState.Data -> emit(state.value)
                    is SharedStreamState.Error -> throw state.throwable
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "users/$userId")
                }
                throw error
            }

    fun observeDiscoverableProfiles(currentUserId: String): Flow<List<PublicProfile>> =
        db.collection("public_profiles")
            .whereEqualTo("discoverable", true)
            .limit(DISCOVERABLE_PROFILES_LIMIT.toLong())
            .snapshots()
            .map { snap ->
                val profiles = snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ProfileCache.putAll(profiles.associateBy { it.userId.ifBlank { it.id } })
                profiles
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == currentUserId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "public_profiles")
                }
                throw error
            }

    /**
     * Demand-driven one-shot fetch of discoverable profiles used ONLY when the user opens
     * New Chat / search or Add Member — avoids holding a permanent snapshot listener open.
     */
    suspend fun fetchDiscoverableProfilesOnce(
        currentUserId: String,
        limit: Int = DISCOVERABLE_PROFILES_LIMIT
    ): Result<List<PublicProfile>> {
        if (auth.currentUser?.uid != currentUserId) {
            return Result.failure(IllegalStateException("Account not authenticated"))
        }
        return try {
            val snap = db.collection("public_profiles")
                .whereEqualTo("discoverable", true)
                .limit(limit.toLong())
                .get()
                .await()
            val profiles = snap.toObjects(
                PublicProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            ProfileCache.putAll(profiles.associateBy { it.userId.ifBlank { it.id } })
            Result.success(profiles)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser?.uid == currentUserId) {
                handleFirestoreError(e, OperationType.LIST, "public_profiles")
            }
            Result.failure(e)
        }
    }

    /**
     * Targeted lookup for specific conversation member UIDs: serves warm hits from
     * [ProfileCache] and performs individual doc reads only for missing UIDs.
     * Avoids downloading every discoverable profile in the database per chat room.
     */
    suspend fun fetchMissingProfiles(uids: Collection<String>): Map<String, PublicProfile> {
        val cleanUids = uids.filter { it.isNotBlank() }.distinct().take(50)
        if (cleanUids.isEmpty()) return emptyMap()
        val missing = ProfileCache.missingUids(cleanUids)
        if (missing.isEmpty()) return ProfileCache.getMany(cleanUids)
        if (auth.currentUser == null) return ProfileCache.getMany(cleanUids)

        val fetched = coroutineScope {
            missing.map { uid ->
                async {
                    try {
                        val snap = db.collection("public_profiles").document(uid).get().await()
                        if (snap.exists()) {
                            snap.toObject(
                                PublicProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )?.let { profile ->
                                ProfileCache.put(profile)
                                uid to profile
                            }
                        } else {
                            null
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Non-discoverable or transiently unreachable profile: fall back gracefully
                        null
                    }
                }
            }.awaitAll().filterNotNull().toMap()
        }
        return ProfileCache.getMany(cleanUids) + fetched
    }

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> =
        db.collection("users").document(userId).collection("blocked")
            .limit(BLOCKED_USERS_LIMIT.toLong())
            .snapshots()
            .map { snap ->
                snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "users/$userId/blocked")
                }
                throw error
            }

    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarGradient: String,
        avatarData: String? = null,
        discoverable: Boolean = true,
        avatarConfig: String? = null
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanName = displayName.trim().take(60)
        val cleanUsername = username.trim().removePrefix("@").lowercase().replace(Regex("[^a-z0-9._]"), "")
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Display name cannot be empty"))
        if (cleanUsername.length < 3 || cleanUsername.length > 30) {
            return Result.failure(IllegalArgumentException("Username must be 3–30 lowercase letters, numbers, dots, or underscores"))
        }
        val path = "public_profiles/$uid"
        return try {
            val updates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "username" to cleanUsername,
                "bio" to bio.trim().take(200),
                "avatarGradient" to avatarGradient,
                "discoverable" to discoverable,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarData != null) {
                updates["avatarData"] = avatarData.take(89_900)
            }
            if (avatarConfig != null) {
                updates["avatarConfig"] = avatarConfig.take(160)
            }
            db.collection("public_profiles").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAvatarConfig(
        avatarConfig: String,
        renderedAvatarData: String? = null
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "public_profiles/$uid"
        return try {
            val updates = mutableMapOf<String, Any>(
                "avatarConfig" to avatarConfig.take(160),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (renderedAvatarData != null) {
                updates["avatarData"] = renderedAvatarData.take(89_900)
            }
            db.collection("public_profiles").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivateSettings(
        notificationsEnabled: Boolean,
        readReceiptsEnabled: Boolean
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "notificationsEnabled" to notificationsEnabled,
                    "readReceiptsEnabled" to readReceiptsEnabled,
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

    suspend fun heartbeatPresence(sessionId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val cleanSessionId = sessionId.take(64)
        val path = "public_profiles/$uid/presence_sessions/$cleanSessionId"
        return try {
            val profileRef = db.collection("public_profiles").document(uid)
            val sessionRef = profileRef.collection("presence_sessions").document(cleanSessionId)
            val batch = db.batch()
            batch.set(
                sessionRef,
                mapOf(
                    "sessionId" to cleanSessionId,
                    "userId" to uid,
                    "active" to true,
                    "platform" to "android",
                    "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                profileRef,
                mapOf(
                    "online" to true,
                    "activeSessionId" to cleanSessionId,
                    "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Releases ONLY this device's session document under `presence_sessions/{sessionId}`.
     * Queries remaining active sessions for the account and marks parent `online = false`
     * ONLY when zero other unexpired foreground device sessions exist.
     */
    suspend fun releasePresence(sessionId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val cleanSessionId = sessionId.take(64)
        val path = "public_profiles/$uid"
        return try {
            val profileRef = db.collection("public_profiles").document(uid)
            val sessionRef = profileRef.collection("presence_sessions").document(cleanSessionId)
            runCatching { sessionRef.delete().await() }

            val remainingSnap = profileRef.collection("presence_sessions")
                .whereEqualTo("active", true)
                .limit(20L)
                .get()
                .await()

            val snapshots = remainingSnap.documents.map { doc ->
                val hbMs = doc.getTimestamp("lastHeartbeatAt")?.toDate()?.time ?: 0L
                com.example.core.firebase.PresenceSessionResolver.SessionSnapshot(
                    sessionId = doc.getString("sessionId")?.ifBlank { doc.id } ?: doc.id,
                    active = doc.getBoolean("active") == true,
                    lastHeartbeatAtMs = hbMs
                )
            }
            val otherActiveExists = com.example.core.firebase.PresenceSessionResolver.hasOtherActiveSession(
                sessions = snapshots,
                excludingSessionId = cleanSessionId
            )

            if (!otherActiveExists) {
                profileRef.update(
                    mapOf(
                        "online" to false,
                        "activeSessionId" to "",
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setOnlineStatus(online: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "public_profiles/$uid"
        return try {
            val updates = mutableMapOf<String, Any>(
                "online" to online,
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (online) {
                updates["lastHeartbeatAt"] = FieldValue.serverTimestamp()
            } else {
                updates["activeSessionId"] = ""
            }
            db.collection("public_profiles").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun blockUser(blockedUid: String, blockedName: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (blockedUid == uid) return Result.failure(IllegalArgumentException("Cannot block yourself"))
        val path = "users/$uid/blocked/$blockedUid"
        return try {
            db.collection("users").document(uid).collection("blocked").document(blockedUid).set(
                mapOf(
                    "blockedUid" to blockedUid,
                    "blockedName" to blockedName.trim().take(60).ifBlank { "User" },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(blockedUid: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/blocked/$blockedUid"
        return try {
            db.collection("users").document(uid).collection("blocked").document(blockedUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun submitReport(targetType: String, targetId: String, reason: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanReason = reason.trim().take(500)
        if (cleanReason.isBlank()) return Result.failure(IllegalArgumentException("Please provide a reason"))
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "reports/$reportId"
        return try {
            db.collection("reports").document(reportId).set(
                mapOf(
                    "reporterId" to uid,
                    "targetType" to targetType,
                    "targetId" to targetId,
                    "reason" to cleanReason,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeFriendRequests(userId: String): Flow<List<FriendRequest>> =
        db.collection("friend_requests")
            .whereArrayContains("participantUids", userId)
            .limit(FRIEND_REQUESTS_LIMIT.toLong())
            .snapshots()
            .map { snap ->
                snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "friend_requests")
                }
                throw error
            }

    suspend fun sendFriendRequest(
        myProfile: PublicProfile,
        targetProfile: PublicProfile
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val otherUid = targetProfile.userId.ifBlank { targetProfile.id }
        if (otherUid.isBlank() || otherUid == uid) {
            return Result.failure(IllegalArgumentException("Cannot send a friend request to yourself"))
        }
        val sorted = listOf(uid, otherUid).sorted()
        val requestId = "fr_${sorted[0]}_${sorted[1]}"
        val path = "friend_requests/$requestId"
        return try {
            val docRef = db.collection("friend_requests").document(requestId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(FriendRequest::class.java)
                when (existing?.status) {
                    "accepted" -> return Result.success("already_friends")
                    "pending" -> {
                        if (existing.receiverId == uid) {
                            docRef.update(
                                mapOf(
                                    "status" to "accepted",
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            return Result.success("accepted")
                        }
                        return Result.success("already_sent")
                    }
                    "declined" -> {
                        docRef.delete().await()
                    }
                }
            }

            val payload = mapOf(
                "senderId" to uid,
                "senderName" to myProfile.displayName.ifBlank { "Nova User" }.take(60),
                "senderUsername" to myProfile.username.ifBlank { "user" }.take(30),
                "senderGradient" to myProfile.avatarGradient.ifBlank { "caramel" }.take(30),
                "receiverId" to otherUid,
                "receiverName" to targetProfile.displayName.ifBlank { "Friend" }.take(60),
                "receiverUsername" to targetProfile.username.ifBlank { "friend" }.take(30),
                "receiverGradient" to targetProfile.avatarGradient.ifBlank { "slate" }.take(30),
                "participantUids" to listOf(uid, otherUid),
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success("sent")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun respondToFriendRequest(request: FriendRequest, accept: Boolean): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (request.receiverId != uid) {
            return Result.failure(IllegalStateException("Only the recipient can respond to this friend request"))
        }
        val path = "friend_requests/${request.id}"
        return try {
            db.collection("friend_requests").document(request.id).update(
                mapOf(
                    "status" to if (accept) "accepted" else "declined",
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

    suspend fun cancelFriendRequest(requestId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "friend_requests/$requestId"
        return try {
            require(uid.isNotBlank())
            db.collection("friend_requests").document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMessageRequests(userId: String): Flow<List<MessageRequest>> =
        db.collection("message_requests")
            .whereArrayContains("participantUids", userId)
            .limit(MESSAGE_REQUESTS_LIMIT.toLong())
            .snapshots()
            .map { snap ->
                snap.toObjects(MessageRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "message_requests")
                }
                throw error
            }

    suspend fun sendMessageRequest(
        myProfile: PublicProfile,
        targetProfile: PublicProfile,
        rawIntroMessage: String
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val otherUid = targetProfile.userId.ifBlank { targetProfile.id }
        if (otherUid.isBlank() || otherUid == uid) {
            return Result.failure(IllegalArgumentException("Cannot send a message request to yourself"))
        }
        val intro = MessageRequestPolicy.normalizeIntroMessage(rawIntroMessage)
            ?: return Result.failure(IllegalArgumentException("Write a short intro message first."))

        val requestId = MessageRequestPolicy.messageRequestId(uid, otherUid)
        val path = "message_requests/$requestId"
        return try {
            val docRef = db.collection("message_requests").document(requestId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(MessageRequest::class.java)
                when (existing?.status) {
                    "accepted" -> return Result.success("already_accepted")
                    "pending" -> {
                        return if (existing.receiverId == uid) {
                            Result.success("incoming_pending")
                        } else {
                            Result.success("already_pending")
                        }
                    }
                    "declined" -> {
                        val cooldownMs = existing.cooldownUntil?.toDate()?.time
                        if (MessageRequestPolicy.isCooldownActive(cooldownMs)) {
                            val hint = MessageRequestPolicy.formatCooldownHint(
                                MessageRequestPolicy.remainingCooldownMs(cooldownMs)
                            )
                            return Result.failure(
                                IllegalStateException("Please wait $hint before sending another request.")
                            )
                        }
                        if (existing.senderId == uid) {
                            docRef.update(
                                mapOf(
                                    "introMessage" to intro,
                                    "status" to "pending",
                                    "cooldownUntil" to FieldValue.delete(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            return Result.success("sent")
                        }
                        return Result.failure(
                            IllegalStateException("This user previously declined a request. Try again later.")
                        )
                    }
                }
            }

            val payload = mapOf(
                "requestId" to requestId,
                "senderId" to uid,
                "senderName" to myProfile.displayName.ifBlank { "Nova User" }.take(60),
                "senderUsername" to myProfile.username.ifBlank { "user" }.take(30),
                "senderGradient" to myProfile.avatarGradient.ifBlank { "caramel" }.take(30),
                "receiverId" to otherUid,
                "receiverName" to targetProfile.displayName.ifBlank { "Friend" }.take(60),
                "receiverUsername" to targetProfile.username.ifBlank { "friend" }.take(30),
                "receiverGradient" to targetProfile.avatarGradient.ifBlank { "slate" }.take(30),
                "participantUids" to listOf(uid, otherUid),
                "introMessage" to intro,
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success("sent")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically accepts a pending [MessageRequest] and creates the canonical 1:1
     * conversation (`dm_{sorted0}_{sorted1}`) in a single Firestore `WriteBatch` so
     * `firestore.rules` can verify `getAfter()` acceptance server-side.
     */
    suspend fun acceptMessageRequest(
        myProfile: PublicProfile,
        request: MessageRequest
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (request.receiverId != uid) {
            return Result.failure(IllegalStateException("Only the recipient can accept this message request."))
        }
        val reqId = request.id.ifBlank { request.requestId }
        val otherUid = request.senderId
        val convId = MessageRequestPolicy.directConversationId(uid, otherUid)
        val path = "message_requests/$reqId | conversations/$convId"
        return try {
            val reqRef = db.collection("message_requests").document(reqId)
            val convRef = db.collection("conversations").document(convId)
            val existingConv = convRef.get().await()

            val batch = db.batch()
            batch.update(
                reqRef,
                mapOf(
                    "status" to "accepted",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!existingConv.exists()) {
                val myName = myProfile.displayName.ifBlank { myProfile.username.ifBlank { "Nova User" } }.take(60)
                val otherName = request.senderName.ifBlank { request.senderUsername.ifBlank { "Friend" } }.take(60)
                val convPayload = mapOf(
                    "type" to "direct",
                    "title" to otherName.take(80),
                    "description" to "",
                    "avatarGradient" to request.senderGradient.ifBlank { "caramel" }.take(30),
                    "createdBy" to uid,
                    "memberUids" to listOf(uid, otherUid),
                    "adminUids" to listOf(uid),
                    "memberNames" to mapOf(uid to myName, otherUid to otherName),
                    "lastMessageText" to "",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "messageCount" to 0,
                    "mediaCount" to 0,
                    "pinnedMessageText" to "",
                    "disappearingHours" to 0,
                    "requestId" to reqId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(convRef, convPayload)
            }
            batch.commit().await()
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun declineMessageRequest(
        request: MessageRequest,
        cooldownMs: Long = MessageRequestPolicy.DEFAULT_DECLINE_COOLDOWN_MS
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (request.receiverId != uid) {
            return Result.failure(IllegalStateException("Only the recipient can decline this message request."))
        }
        val reqId = request.id.ifBlank { request.requestId }
        val path = "message_requests/$reqId"
        return try {
            val cooldownTimestamp = Timestamp(
                java.util.Date(System.currentTimeMillis() + cooldownMs.coerceIn(60_000L, 6L * 24L * 60L * 60L * 1000L))
            )
            db.collection("message_requests").document(reqId).update(
                mapOf(
                    "status" to "declined",
                    "cooldownUntil" to cooldownTimestamp,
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

    suspend fun cancelMessageRequest(requestId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "message_requests/$requestId"
        return try {
            require(uid.isNotBlank())
            db.collection("message_requests").document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val DISCOVERABLE_PROFILES_LIMIT = 60
        const val FRIEND_REQUESTS_LIMIT = 60
        const val MESSAGE_REQUESTS_LIMIT = 60
        const val BLOCKED_USERS_LIMIT = 100
    }
}
