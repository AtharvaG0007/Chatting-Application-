package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.data.model.BookmarkItem
import com.example.data.model.ChatMessage
import com.example.data.model.ChatPref
import com.example.data.model.Conversation
import com.example.data.model.PublicProfile
import com.example.ui.theme.gradientKeyForSeed
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        com.example.core.firebase.NovaFirestore.getInstance(context)
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    /**
     * Shares a single per-UID Firestore `conversations` listener with `DiscreetNotificationWatcher`
     * and orders server-side by `lastMessageAt DESC` using the deployed composite index.
     */
    fun observeConversationPage(userId: String): Flow<ConversationPage> =
        SharedUserStreams.observeConversationsPage(db, userId)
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
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "conversations")
                }
                throw error
            }

    fun observeConversations(userId: String): Flow<List<Conversation>> =
        observeConversationPage(userId).map { it.conversations }

    /**
     * Fetches the next page of older conversations strictly after [afterCursor] using
     * Firestore cursor pagination (no re-downloading of the live top page).
     */
    suspend fun fetchOlderConversations(
        userId: String,
        afterCursor: DocumentSnapshot,
        pageSize: Int = CONVERSATIONS_LIMIT
    ): Result<ConversationPage> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (uid != userId) return Result.failure(IllegalStateException("Account mismatch"))
        return try {
            val snap = db.collection("conversations")
                .whereArrayContains("memberUids", userId)
                .orderBy("lastMessageAt", Query.Direction.DESCENDING)
                .startAfter(afterCursor)
                .limit(pageSize.toLong())
                .get()
                .await()
            val list = snap.toObjects(
                Conversation::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedByDescending { it.lastMessageAt ?: it.createdAt ?: Timestamp(0, 0) }
            Result.success(
                ConversationPage(
                    conversations = list,
                    lastCursor = snap.documents.lastOrNull(),
                    hasMore = snap.documents.size >= pageSize
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser?.uid == userId) {
                handleFirestoreError(e, OperationType.LIST, "conversations")
            }
            Result.failure(e)
        }
    }

    fun observeConversation(conversationId: String, userId: String): Flow<Conversation?> =
        db.collection("conversations").document(conversationId)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "conversations/$conversationId")
                }
                throw error
            }

    /**
     * Shares a single per-UID incremental `chat_prefs` listener across the notification
     * watcher, ChatsViewModel, and every open ChatRoomViewModel.
     */
    fun observeChatPrefs(userId: String): Flow<Map<String, ChatPref>> =
        SharedUserStreams.observeChatPrefs(db, userId)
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
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "users/$userId/chat_prefs")
                }
                throw error
            }

    data class MessageSnapshotBatch(
        val messages: List<ChatMessage> = emptyList(),
        val pendingWriteIds: Set<String> = emptySet(),
        val isFromCache: Boolean = false,
        val oldestCursor: DocumentSnapshot? = null,
        val hasMore: Boolean = false
    )

    data class OlderMessagesPage(
        val messages: List<ChatMessage> = emptyList(),
        val oldestCursor: DocumentSnapshot? = null,
        val hasMore: Boolean = false
    )

    /**
     * Subscribes to the most recent [pageSize] messages ordered server-side by `createdAt` DESC,
     * then reverses them to chronological ascending order for chat display.
     * Single-field `orderBy` uses Firestore's automatic index (zero composite index required).
     * Parent conversation membership is enforced directly by `firestore.rules`.
     */
    fun observeMessagesWithMetadata(
        conversationId: String,
        userId: String,
        pageSize: Int = MESSAGE_PAGE_SIZE
    ): Flow<MessageSnapshotBatch> =
        db.collection("conversations").document(conversationId).collection("messages")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .orderBy(FieldPath.documentId(), Query.Direction.DESCENDING)
            .limit(pageSize.toLong())
            .snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                val pending = mutableSetOf<String>()
                val descList = snap.documents.mapNotNull { doc ->
                    val msg = doc.toObject(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (msg != null && doc.metadata.hasPendingWrites()) {
                        pending.add(msg.id.ifBlank { doc.id })
                        if (msg.clientMessageId.isNotBlank()) pending.add(msg.clientMessageId)
                    }
                    msg
                }
                MessageSnapshotBatch(
                    messages = descList.asReversed(),
                    pendingWriteIds = pending,
                    isFromCache = snap.metadata.isFromCache,
                    oldestCursor = snap.documents.lastOrNull(),
                    hasMore = snap.documents.size >= pageSize
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(
                        firestoreError ?: error,
                        OperationType.LIST,
                        "conversations/$conversationId/messages"
                    )
                }
                throw error
            }

    /**
     * Fetches the next older page of messages strictly before [beforeCursor] using Firestore
     * `startAfter(DocumentSnapshot)` cursor pagination (no full history reload).
     */
    suspend fun fetchOlderMessages(
        conversationId: String,
        beforeCursor: DocumentSnapshot,
        pageSize: Int = MESSAGE_PAGE_SIZE
    ): Result<OlderMessagesPage> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "conversations/$conversationId/messages"
        return try {
            val snap = db.collection("conversations").document(conversationId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .orderBy(FieldPath.documentId(), Query.Direction.DESCENDING)
                .startAfter(beforeCursor)
                .limit(pageSize.toLong())
                .get()
                .await()
            val descList = snap.documents.mapNotNull { doc ->
                doc.toObject(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            Result.success(
                OlderMessagesPage(
                    messages = descList.asReversed(),
                    oldestCursor = snap.documents.lastOrNull(),
                    hasMore = snap.documents.size >= pageSize
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser?.uid == uid) {
                handleFirestoreError(e, OperationType.LIST, path)
            }
            Result.failure(e)
        }
    }

    fun observeMessages(conversationId: String, userId: String): Flow<List<ChatMessage>> =
        observeMessagesWithMetadata(conversationId, userId).map { it.messages }

    /**
     * Shares a single per-UID `bookmarks` listener across ChatsViewModel and open rooms.
     */
    fun observeBookmarks(userId: String): Flow<List<BookmarkItem>> =
        SharedUserStreams.observeBookmarks(db, userId)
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
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "users/$userId/bookmarks")
                }
                throw error
            }

    suspend fun getOrCreateDirectConversation(
        myProfile: PublicProfile,
        otherProfile: PublicProfile,
        acceptedRequestId: String = ""
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val otherUid = otherProfile.userId.ifBlank { otherProfile.id }
        if (otherUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid recipient profile"))
        }
        val isSelf = otherUid == uid
        val convId = if (isSelf) {
            "notes_$uid"
        } else {
            val sorted = listOf(uid, otherUid).sorted()
            "dm_${sorted[0]}_${sorted[1]}"
        }
        val path = "conversations/$convId"
        return try {
            val docRef = db.collection("conversations").document(convId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val members = if (isSelf) listOf(uid) else listOf(uid, otherUid)
                val myName = myProfile.displayName.ifBlank { myProfile.username.ifBlank { "Nova User" } }.take(60)
                val otherName = otherProfile.displayName.ifBlank { otherProfile.username.ifBlank { "Friend" } }.take(60)
                val memberNames = if (isSelf) {
                    mapOf(uid to myName)
                } else {
                    mapOf(uid to myName, otherUid to otherName)
                }
                val payload = mutableMapOf<String, Any>(
                    "type" to "direct",
                    "title" to if (isSelf) "Saved Notes" else otherName.take(80),
                    "description" to if (isSelf) "Private notes synced to your account" else "",
                    "avatarGradient" to otherProfile.avatarGradient.ifBlank { "caramel" }.take(30),
                    "createdBy" to uid,
                    "memberUids" to members,
                    "adminUids" to listOf(uid),
                    "memberNames" to memberNames,
                    "lastMessageText" to "",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "messageCount" to 0,
                    "mediaCount" to 0,
                    "pinnedMessageText" to "",
                    "disappearingHours" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!isSelf && acceptedRequestId.isNotBlank()) {
                    payload["requestId"] = acceptedRequestId
                }
                docRef.set(payload).await()
            }
            ensureChatPrefExists(uid, convId)
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createGroupConversation(
        myProfile: PublicProfile,
        title: String,
        description: String,
        selectedMembers: List<PublicProfile>,
        avatarData: String? = null
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanTitle = title.trim().take(80)
        if (cleanTitle.isBlank()) return Result.failure(IllegalArgumentException("Group name is required"))
        val distinctOthers = selectedMembers.filter { it.userId != uid }.distinctBy { it.userId }
        val allMemberUids = (listOf(uid) + distinctOthers.map { it.userId }).take(50)
        val memberNames = buildMap {
            put(uid, myProfile.displayName.ifBlank { "You" })
            distinctOthers.forEach { put(it.userId, it.displayName.ifBlank { it.username }) }
        }
        val convId = "grp_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        val path = "conversations/$convId"
        return try {
            val payload = mutableMapOf<String, Any>(
                "type" to "group",
                "title" to cleanTitle,
                "description" to description.trim().take(240),
                "avatarGradient" to gradientKeyForSeed(cleanTitle),
                "createdBy" to uid,
                "memberUids" to allMemberUids,
                "adminUids" to listOf(uid),
                "memberNames" to memberNames,
                "lastMessageText" to "${myProfile.displayName} created the group",
                "lastMessageSenderId" to uid,
                "lastMessageSenderName" to myProfile.displayName.take(60),
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "messageCount" to 0,
                "mediaCount" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!avatarData.isNullOrBlank()) {
                payload["avatarData"] = avatarData.take(89_900)
            }
            db.collection("conversations").document(convId).set(payload).await()
            ensureChatPrefExists(uid, convId)
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        conversation: Conversation,
        senderProfile: PublicProfile,
        body: String,
        messageType: String = "text",
        mediaItems: List<String> = emptyList(),
        fileName: String? = null,
        replyTo: ChatMessage? = null,
        viewOnce: Boolean = false,
        voiceDurationSec: Long = 0L,
        clientMessageId: String = "msg_${UUID.randomUUID().toString().replace("-", "").take(24)}"
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val trimmed = body.trim().take(4000)
        if (trimmed.isBlank() && mediaItems.isEmpty() && fileName.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Cannot send an empty message"))
        }
        val convId = conversation.id
        val msgPath = "conversations/$convId/messages/$clientMessageId"
        return try {
            val mentions = Regex("@([a-zA-Z0-9._]+)").findAll(trimmed)
                .map { it.groupValues[1] }
                .distinct()
                .take(20)
                .toList()

            val resolvedType = when {
                messageType == "voice" -> "voice"
                messageType == "sticker" -> "sticker"
                viewOnce && mediaItems.isNotEmpty() -> "view_once"
                mediaItems.size > 1 -> "photo_stack"
                mediaItems.size == 1 -> "image"
                !fileName.isNullOrBlank() -> "file"
                else -> messageType
            }

            val payload = mutableMapOf<String, Any?>(
                "conversationId" to convId,
                "senderId" to uid,
                "senderName" to senderProfile.displayName.ifBlank { "Nova User" }.take(60),
                "senderGradient" to senderProfile.avatarGradient.ifBlank { "caramel" },
                "clientMessageId" to clientMessageId,
                "memberUids" to conversation.memberUids,
                "body" to trimmed,
                "messageType" to resolvedType,
                "mediaItems" to mediaItems.take(6).takeIf { it.isNotEmpty() },
                "fileName" to fileName?.take(160),
                "replyToId" to replyTo?.id?.takeIf { it.isNotBlank() },
                "replyToSender" to replyTo?.senderName?.take(60)?.takeIf { it.isNotBlank() },
                "replyToPreview" to replyTo?.body?.ifBlank { "Attachment" }?.take(200),
                "mentions" to mentions.takeIf { it.isNotEmpty() },
                "reactions" to emptyMap<String, List<String>>(),
                "reactionByUid" to emptyMap<String, String>(),
                "readByUids" to listOf(uid),
                "deliveredToUids" to listOf(uid),
                "viewOnceOpened" to false,
                "viewOnceOpenedBy" to "",
                "voiceDurationSec" to voiceDurationSec.coerceIn(0L, 300L),
                "edited" to false,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            val msgRef = db.collection("conversations").document(convId)
                .collection("messages").document(clientMessageId)
            batch.set(msgRef, payload)

            val preview = when (resolvedType) {
                "view_once" -> "1 • View-once photo"
                "voice" -> "Voice message (${voiceDurationSec}s)"
                "sticker" -> "Sticker $trimmed".take(60)
                else -> when {
                    trimmed.isNotBlank() -> trimmed.take(180)
                    mediaItems.size > 1 -> "Sent ${mediaItems.size} photos"
                    mediaItems.size == 1 -> "Sent a photo"
                    !fileName.isNullOrBlank() -> "File: $fileName".take(180)
                    else -> "Message"
                }
            }

            val mediaIncrement = if (resolvedType in listOf("image", "photo_stack")) mediaItems.size.toLong() else 0L

            val convRef = db.collection("conversations").document(convId)
            batch.update(
                convRef,
                mapOf(
                    "lastMessageText" to preview,
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to senderProfile.displayName.ifBlank { "Nova User" }.take(60),
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "messageCount" to FieldValue.increment(1L),
                    "mediaCount" to FieldValue.increment(mediaIncrement),
                    "typingUid" to "",
                    "typingName" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgPath)
            Result.failure(e)
        }
    }

    suspend fun markViewOnceOpened(conversationId: String, messageId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "conversations/$conversationId/messages/$messageId"
        return try {
            val msgRef = db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
            val receiptRef = msgRef.collection("receipts").document(uid)
            val batch = db.batch()
            batch.update(
                msgRef,
                mapOf(
                    "viewOnceOpened" to true,
                    "viewOnceOpenedBy" to uid,
                    "deliveredToUids" to FieldValue.arrayUnion(uid),
                    "readByUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                receiptRef,
                mapOf(
                    "userId" to uid,
                    "deliveredAt" to FieldValue.serverTimestamp(),
                    "readAt" to FieldValue.serverTimestamp(),
                    "viewOnceOpenedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                com.google.firebase.firestore.SetOptions.merge()
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setPinnedMessage(conversationId: String, pinnedText: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "conversations/$conversationId"
        return try {
            require(uid.isNotBlank())
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "pinnedMessageText" to pinnedText.take(200),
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

    suspend fun setDisappearingHours(conversationId: String, hours: Long): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "conversations/$conversationId"
        return try {
            require(uid.isNotBlank())
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "disappearingHours" to hours.coerceIn(0L, 168L),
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

    suspend fun editMessage(conversationId: String, messageId: String, newBody: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val trimmed = newBody.trim().take(4000)
        if (trimmed.isBlank()) return Result.failure(IllegalArgumentException("Message cannot be empty"))
        val path = "conversations/$conversationId/messages/$messageId"
        return try {
            require(uid.isNotBlank())
            db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "body" to trimmed,
                        "edited" to true,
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

    suspend fun deleteMessage(conversationId: String, messageId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "conversations/$conversationId/messages/$messageId"
        return try {
            require(uid.isNotBlank())
            db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "body" to "This message was deleted",
                        "deleted" to true,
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

    suspend fun toggleReaction(
        conversationId: String,
        message: ChatMessage,
        emoji: String
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanEmoji = emoji.trim().take(16)
        if (cleanEmoji.isBlank()) return Result.failure(IllegalArgumentException("Reaction cannot be empty"))
        val path = "conversations/$conversationId/messages/${message.id}"
        return try {
            val currentForUid = message.reactionByUid[uid]
            val nextValue: Any = if (currentForUid == cleanEmoji) FieldValue.delete() else cleanEmoji
            db.collection("conversations").document(conversationId)
                .collection("messages").document(message.id)
                .update(
                    mapOf(
                        "reactionByUid.$uid" to nextValue,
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

    suspend fun markMessagesRead(conversationId: String, messages: List<ChatMessage>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val unread = messages.filter { it.senderId != uid && uid !in it.readByUids }.takeLast(20)
        if (unread.isEmpty()) return Result.success(Unit)
        val path = "conversations/$conversationId/messages"
        return try {
            val batch = db.batch()
            unread.forEach { msg ->
                val ref = db.collection("conversations").document(conversationId)
                    .collection("messages").document(msg.id)
                val receiptRef = ref.collection("receipts").document(uid)
                batch.update(
                    ref,
                    mapOf(
                        "deliveredToUids" to FieldValue.arrayUnion(uid),
                        "readByUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    receiptRef,
                    mapOf(
                        "userId" to uid,
                        "deliveredAt" to FieldValue.serverTimestamp(),
                        "readAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                )
            }
            batch.commit().await()
            updateChatPref(conversationId, mapOf("unreadCount" to 0, "lastReadAt" to FieldValue.serverTimestamp()))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeTypingParticipants(
        conversationId: String,
        currentUserId: String
    ): Flow<List<com.example.data.model.TypingParticipant>> =
        db.collection("conversations").document(conversationId)
            .collection("typing")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    com.example.data.model.TypingParticipant::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == currentUserId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "conversations/$conversationId/typing")
                }
                emit(emptyList())
            }

    suspend fun setParticipantTyping(
        conversationId: String,
        isTyping: Boolean,
        displayName: String,
        avatarConfig: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "conversations/$conversationId/typing/$uid"
        val docRef = db.collection("conversations").document(conversationId)
            .collection("typing").document(uid)
        return try {
            if (isTyping) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName.take(60),
                        "avatarConfig" to avatarConfig.take(160),
                        "isTyping" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isTyping) OperationType.WRITE else OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTypingIndicator(
        conversationId: String,
        isTyping: Boolean,
        senderName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "conversations/$conversationId"
        return try {
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "typingUid" to if (isTyping) uid else "",
                    "typingName" to if (isTyping) senderName.take(60) else "",
                    "typingUpdatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun updateChatPref(conversationId: String, fields: Map<String, Any>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/chat_prefs/$conversationId"
        return try {
            ensureChatPrefExists(uid, conversationId)
            val updateMap = fields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("users").document(uid)
                .collection("chat_prefs").document(conversationId)
                .update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun ensureChatPrefExists(uid: String, conversationId: String) {
        val ref = db.collection("users").document(uid)
            .collection("chat_prefs").document(conversationId)
        val snap = ref.get().await()
        if (!snap.exists()) {
            ref.set(
                mapOf(
                    "conversationId" to conversationId,
                    "pinned" to false,
                    "muted" to false,
                    "archived" to false,
                    "workLabel" to false,
                    "wallpaperType" to "default",
                    "wallpaperValue" to "",
                    "wallpaperDim" to 0.38,
                    "chatTheme" to "",
                    "mediaVisible" to true,
                    "unreadCount" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun toggleBookmark(conversationId: String, message: ChatMessage, currentlyBookmarked: Boolean): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val bookmarkId = "${conversationId}_${message.id}".take(120)
        val path = "users/$uid/bookmarks/$bookmarkId"
        return try {
            val ref = db.collection("users").document(uid).collection("bookmarks").document(bookmarkId)
            if (currentlyBookmarked) {
                ref.delete().await()
            } else {
                val preview = message.body.ifBlank { "Shared media" }.take(280)
                ref.set(
                    mapOf(
                        "conversationId" to conversationId,
                        "messageId" to message.id,
                        "senderName" to message.senderName.ifBlank { "User" }.take(60),
                        "previewText" to preview,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupInfo(conversationId: String, title: String, description: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanTitle = title.trim().take(80)
        if (cleanTitle.isBlank()) return Result.failure(IllegalArgumentException("Group title cannot be empty"))
        val path = "conversations/$conversationId"
        return try {
            require(uid.isNotBlank())
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "title" to cleanTitle,
                    "description" to description.trim().take(240),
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

    suspend fun addGroupMember(conversation: Conversation, member: PublicProfile): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (uid !in conversation.adminUids) return Result.failure(IllegalStateException("Only admins can add members"))
        val newMembers = (conversation.memberUids + member.userId).distinct().take(50)
        val newNames = conversation.memberNames.toMutableMap().apply { put(member.userId, member.displayName) }
        val path = "conversations/${conversation.id}"
        return try {
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "memberUids" to newMembers,
                    "memberNames" to newNames,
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

    suspend fun removeGroupMember(conversation: Conversation, targetUid: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (uid !in conversation.adminUids) return Result.failure(IllegalStateException("Only admins can remove members"))
        val newMembers = conversation.memberUids.filter { it != targetUid }
        val newAdmins = conversation.adminUids.filter { it != targetUid }
        val path = "conversations/${conversation.id}"
        return try {
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "memberUids" to newMembers,
                    "adminUids" to newAdmins,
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

    suspend fun toggleGroupAdmin(conversation: Conversation, targetUid: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (uid !in conversation.adminUids) return Result.failure(IllegalStateException("Only admins can manage roles"))
        val newAdmins = if (targetUid in conversation.adminUids) {
            conversation.adminUids.filter { it != targetUid }
        } else {
            (conversation.adminUids + targetUid).distinct()
        }
        val path = "conversations/${conversation.id}"
        return try {
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "adminUids" to newAdmins,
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

    suspend fun leaveGroup(conversation: Conversation): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val newMembers = conversation.memberUids.filter { it != uid }
        val newAdmins = conversation.adminUids.filter { it != uid }
        val path = "conversations/${conversation.id}"
        return try {
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "memberUids" to newMembers,
                    "adminUids" to newAdmins,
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

    companion object {
        const val MESSAGE_PAGE_SIZE = 40
        const val CONVERSATIONS_LIMIT = 60
        const val CHAT_PREFS_LIMIT = 120
        const val BOOKMARKS_LIMIT = 100

        /**
         * Pure merge/dedup helper combining live top-page conversations with paginated older
         * conversations while keeping live snapshots authoritative and latest-activity ordered.
         */
        fun mergeConversationPages(
            live: List<Conversation>,
            older: List<Conversation>
        ): List<Conversation> {
            if (older.isEmpty()) return live
            val merged = LinkedHashMap<String, Conversation>(older.size + live.size)
            older.forEach { conv -> if (conv.id.isNotBlank()) merged[conv.id] = conv }
            // Live snapshot wins on overlap so typing/lastMessage stay current.
            live.forEach { conv -> if (conv.id.isNotBlank()) merged[conv.id] = conv }
            return merged.values.sortedWith(
                compareByDescending<Conversation> {
                    (it.lastMessageAt ?: it.createdAt)?.seconds ?: 0L
                }.thenByDescending {
                    (it.lastMessageAt ?: it.createdAt)?.nanoseconds ?: 0
                }.thenBy { it.id }
            )
        }
    }
}
