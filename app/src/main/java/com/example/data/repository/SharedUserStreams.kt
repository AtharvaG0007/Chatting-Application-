package com.example.data.repository

import com.example.data.model.BookmarkItem
import com.example.data.model.ChatPref
import com.example.data.model.Conversation
import com.example.data.model.PrivateUser
import com.example.data.model.PublicProfile
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

/**
 * Pure JVM-testable ref-counting tracker for named shared Firestore listeners.
 * Ensures each listener starts on 0 -> 1 transition and stops immediately on 1 -> 0.
 */
class RefCountedStreamTracker {
    private val counts = mutableMapOf<String, Int>()

    /** Returns true if the caller must attach the underlying Firestore listener. */
    fun acquire(key: String): Boolean {
        val prev = counts[key] ?: 0
        counts[key] = prev + 1
        return prev == 0
    }

    /** Returns true if the caller must detach the underlying Firestore listener. */
    fun release(key: String): Boolean {
        val prev = counts[key] ?: return false
        return if (prev <= 1) {
            counts.remove(key)
            true
        } else {
            counts[key] = prev - 1
            false
        }
    }

    fun count(key: String): Int = counts[key] ?: 0

    fun activeKeys(): Set<String> = counts.keys.toSet()

    fun clear() {
        counts.clear()
    }
}

/**
 * Pure JVM-testable incremental diff helper for `chat_prefs` and muted conversation tracking.
 * Prevents clearing and rebuilding the entire map/set when unrelated fields change.
 */
object ChatPrefsDiffHelper {
    data class PrefChange(
        val id: String,
        val pref: ChatPref?, // null indicates REMOVED
        val isRemoved: Boolean = false
    )

    data class ApplyResult(
        val prefsMap: Map<String, ChatPref>,
        val mutedIds: Set<String>,
        val prefsChanged: Boolean,
        val mutedChanged: Boolean
    )

    fun applyChanges(
        currentPrefs: MutableMap<String, ChatPref>,
        currentMuted: MutableSet<String>,
        changes: List<PrefChange>
    ): ApplyResult {
        var prefsChanged = false
        var mutedChanged = false
        changes.forEach { change ->
            val key = change.pref?.conversationId?.ifBlank { change.id } ?: change.id
            if (key.isBlank()) return@forEach
            if (change.isRemoved || change.pref == null) {
                if (currentPrefs.remove(key) != null) prefsChanged = true
                if (currentMuted.remove(key)) mutedChanged = true
            } else {
                val previous = currentPrefs[key]
                if (previous != change.pref) {
                    currentPrefs[key] = change.pref
                    prefsChanged = true
                }
                val isMuted = change.pref.muted
                if (isMuted) {
                    if (currentMuted.add(key)) mutedChanged = true
                } else {
                    if (currentMuted.remove(key)) mutedChanged = true
                }
            }
        }
        return ApplyResult(
            prefsMap = if (prefsChanged) currentPrefs.toMap() else currentPrefs,
            mutedIds = if (mutedChanged) currentMuted.toSet() else currentMuted,
            prefsChanged = prefsChanged,
            mutedChanged = mutedChanged
        )
    }
}

/**
 * Result wrapper for shared Firestore streams so errors propagate to active UI collectors
 * without tearing down the listener for healthy subscribers.
 */
sealed interface SharedStreamState<out T> {
    data object Loading : SharedStreamState<Nothing>
    data class Data<T>(val value: T) : SharedStreamState<T>
    data class Error(val throwable: Throwable) : SharedStreamState<Nothing>
}

data class ConversationPage(
    val conversations: List<Conversation> = emptyList(),
    val lastCursor: DocumentSnapshot? = null,
    val hasMore: Boolean = false
)

/**
 * Callback interface registered by [com.example.core.notifications.DiscreetNotificationWatcher]
 * so it shares the EXACT same Firestore snapshot listeners as [ChatsViewModel] and
 * [com.example.feature.conversation.ChatRoomViewModel] with zero duplicate subscriptions.
 */
interface SharedWatcherConsumer {
    fun onPrivateUserNotificationsChanged(enabled: Boolean)
    fun onMutedConversationsChanged(mutedIds: Set<String>)
    fun onConversationsSnapshot(snapshot: QuerySnapshot)
}

/**
 * Single source of truth for per-UID shared Firestore listeners across the entire app:
 * - `conversations` (1 listener shared by DiscreetNotificationWatcher + ChatsViewModel)
 * - `chat_prefs` (1 listener shared by DiscreetNotificationWatcher + ChatsViewModel + all ChatRoomViewModels)
 * - `private_user` (1 listener shared by DiscreetNotificationWatcher + ChatsViewModel)
 * - `my_profile` (1 listener shared by ChatsViewModel + all ChatRoomViewModels)
 * - `bookmarks` (1 listener shared by ChatsViewModel + all ChatRoomViewModels)
 *
 * Ref-counted per stream key; cleans up automatically when subscribers leave or on sign-out /
 * account switch.
 */
object SharedUserStreams {
    private const val KEY_CONVERSATIONS = "conversations"
    private const val KEY_CHAT_PREFS = "chat_prefs"
    private const val KEY_PRIVATE_USER = "private_user"
    private const val KEY_MY_PROFILE = "my_profile"
    private const val KEY_BOOKMARKS = "bookmarks"

    private val lock = Any()
    private var activeSession: UserStreamSession? = null

    private fun sessionForLocked(db: FirebaseFirestore, userId: String): UserStreamSession {
        val current = activeSession
        if (current != null && current.userId == userId) {
            return current
        }
        // Account switch: tear down previous user's listeners immediately.
        current?.disposeAll()
        val next = UserStreamSession(db = db, userId = userId)
        activeSession = next
        return next
    }

    fun attachWatcher(
        db: FirebaseFirestore,
        userId: String,
        consumer: SharedWatcherConsumer
    ) {
        synchronized(lock) {
            val session = sessionForLocked(db, userId)
            session.attachWatcher(consumer)
        }
    }

    fun detachWatcher(userId: String? = null) {
        synchronized(lock) {
            val current = activeSession ?: return
            if (userId != null && current.userId != userId) return
            current.detachWatcher()
            if (!current.hasActiveListeners()) {
                activeSession = null
            }
        }
    }

    fun clearAll() {
        synchronized(lock) {
            activeSession?.disposeAll()
            activeSession = null
        }
    }

    fun clearForUser(userId: String) {
        synchronized(lock) {
            if (activeSession?.userId == userId) {
                activeSession?.disposeAll()
                activeSession = null
            }
        }
    }

    fun observeConversationsPage(
        db: FirebaseFirestore,
        userId: String
    ): Flow<SharedStreamState<ConversationPage>> = callbackFlow {
        val session = synchronized(lock) {
            sessionForLocked(db, userId).also { it.acquire(KEY_CONVERSATIONS) }
        }
        val job = launch {
            session.conversationsState.collect { trySend(it) }
        }
        awaitClose {
            job.cancel()
            synchronized(lock) {
                if (activeSession === session) {
                    session.release(KEY_CONVERSATIONS)
                    if (!session.hasActiveListeners()) {
                        activeSession = null
                    }
                }
            }
        }
    }

    fun observeChatPrefs(
        db: FirebaseFirestore,
        userId: String
    ): Flow<SharedStreamState<Map<String, ChatPref>>> = callbackFlow {
        val session = synchronized(lock) {
            sessionForLocked(db, userId).also { it.acquire(KEY_CHAT_PREFS) }
        }
        val job = launch {
            session.chatPrefsState.collect { trySend(it) }
        }
        awaitClose {
            job.cancel()
            synchronized(lock) {
                if (activeSession === session) {
                    session.release(KEY_CHAT_PREFS)
                    if (!session.hasActiveListeners()) {
                        activeSession = null
                    }
                }
            }
        }
    }

    fun observePrivateUser(
        db: FirebaseFirestore,
        userId: String
    ): Flow<SharedStreamState<PrivateUser?>> = callbackFlow {
        val session = synchronized(lock) {
            sessionForLocked(db, userId).also { it.acquire(KEY_PRIVATE_USER) }
        }
        val job = launch {
            session.privateUserState.collect { trySend(it) }
        }
        awaitClose {
            job.cancel()
            synchronized(lock) {
                if (activeSession === session) {
                    session.release(KEY_PRIVATE_USER)
                    if (!session.hasActiveListeners()) {
                        activeSession = null
                    }
                }
            }
        }
    }

    fun observeMyProfile(
        db: FirebaseFirestore,
        userId: String
    ): Flow<SharedStreamState<PublicProfile?>> = callbackFlow {
        val session = synchronized(lock) {
            sessionForLocked(db, userId).also { it.acquire(KEY_MY_PROFILE) }
        }
        val job = launch {
            session.myProfileState.collect { trySend(it) }
        }
        awaitClose {
            job.cancel()
            synchronized(lock) {
                if (activeSession === session) {
                    session.release(KEY_MY_PROFILE)
                    if (!session.hasActiveListeners()) {
                        activeSession = null
                    }
                }
            }
        }
    }

    fun observeBookmarks(
        db: FirebaseFirestore,
        userId: String
    ): Flow<SharedStreamState<List<BookmarkItem>>> = callbackFlow {
        val session = synchronized(lock) {
            sessionForLocked(db, userId).also { it.acquire(KEY_BOOKMARKS) }
        }
        val job = launch {
            session.bookmarksState.collect { trySend(it) }
        }
        awaitClose {
            job.cancel()
            synchronized(lock) {
                if (activeSession === session) {
                    session.release(KEY_BOOKMARKS)
                    if (!session.hasActiveListeners()) {
                        activeSession = null
                    }
                }
            }
        }
    }

    private class UserStreamSession(
        private val db: FirebaseFirestore,
        val userId: String
    ) {
        private val tracker = RefCountedStreamTracker()
        private val registrations = mutableMapOf<String, ListenerRegistration>()
        private var watcher: SharedWatcherConsumer? = null

        private val prefsCache = mutableMapOf<String, ChatPref>()
        private val mutedCache = mutableSetOf<String>()

        val conversationsState = MutableStateFlow<SharedStreamState<ConversationPage>>(SharedStreamState.Loading)
        val chatPrefsState = MutableStateFlow<SharedStreamState<Map<String, ChatPref>>>(SharedStreamState.Loading)
        val privateUserState = MutableStateFlow<SharedStreamState<PrivateUser?>>(SharedStreamState.Loading)
        val myProfileState = MutableStateFlow<SharedStreamState<PublicProfile?>>(SharedStreamState.Loading)
        val bookmarksState = MutableStateFlow<SharedStreamState<List<BookmarkItem>>>(SharedStreamState.Loading)

        fun attachWatcher(consumer: SharedWatcherConsumer) {
            if (watcher != null) {
                watcher = consumer
                // Immediately seed watcher with already-known state if available
                (privateUserState.value as? SharedStreamState.Data)?.value?.let {
                    consumer.onPrivateUserNotificationsChanged(it.notificationsEnabled)
                }
                if (mutedCache.isNotEmpty()) {
                    consumer.onMutedConversationsChanged(mutedCache.toSet())
                }
                return
            }
            watcher = consumer
            acquire(KEY_PRIVATE_USER)
            acquire(KEY_CHAT_PREFS)
            acquire(KEY_CONVERSATIONS)
        }

        fun detachWatcher() {
            if (watcher == null) return
            watcher = null
            release(KEY_CONVERSATIONS)
            release(KEY_CHAT_PREFS)
            release(KEY_PRIVATE_USER)
        }

        fun acquire(key: String) {
            if (!tracker.acquire(key)) return
            when (key) {
                KEY_CONVERSATIONS -> startConversations()
                KEY_CHAT_PREFS -> startChatPrefs()
                KEY_PRIVATE_USER -> startPrivateUser()
                KEY_MY_PROFILE -> startMyProfile()
                KEY_BOOKMARKS -> startBookmarks()
            }
        }

        fun release(key: String) {
            if (!tracker.release(key)) return
            registrations.remove(key)?.remove()
            when (key) {
                KEY_CONVERSATIONS -> conversationsState.value = SharedStreamState.Loading
                KEY_CHAT_PREFS -> {
                    prefsCache.clear()
                    mutedCache.clear()
                    chatPrefsState.value = SharedStreamState.Loading
                }
                KEY_PRIVATE_USER -> privateUserState.value = SharedStreamState.Loading
                KEY_MY_PROFILE -> myProfileState.value = SharedStreamState.Loading
                KEY_BOOKMARKS -> bookmarksState.value = SharedStreamState.Loading
            }
        }

        fun hasActiveListeners(): Boolean = tracker.activeKeys().isNotEmpty()

        fun disposeAll() {
            watcher = null
            registrations.values.forEach { it.remove() }
            registrations.clear()
            tracker.clear()
            prefsCache.clear()
            mutedCache.clear()
        }

        private fun startConversations() {
            registrations[KEY_CONVERSATIONS] = db.collection("conversations")
                .whereArrayContains("memberUids", userId)
                .orderBy("lastMessageAt", Query.Direction.DESCENDING)
                .limit(ChatRepository.CONVERSATIONS_LIMIT.toLong())
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        conversationsState.value = SharedStreamState.Error(error)
                        return@addSnapshotListener
                    }
                    if (snap == null) return@addSnapshotListener
                    val list = snap.toObjects(
                        Conversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastMessageAt ?: it.createdAt ?: Timestamp(0, 0) }
                    conversationsState.value = SharedStreamState.Data(
                        ConversationPage(
                            conversations = list,
                            lastCursor = snap.documents.lastOrNull(),
                            hasMore = snap.documents.size >= ChatRepository.CONVERSATIONS_LIMIT
                        )
                    )
                    watcher?.onConversationsSnapshot(snap)
                }
        }

        private fun startChatPrefs() {
            registrations[KEY_CHAT_PREFS] = db.collection("users")
                .document(userId)
                .collection("chat_prefs")
                .limit(ChatRepository.CHAT_PREFS_LIMIT.toLong())
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        chatPrefsState.value = SharedStreamState.Error(error)
                        return@addSnapshotListener
                    }
                    if (snap == null) return@addSnapshotListener

                    val changes = snap.documentChanges.map { change ->
                        val doc = change.document
                        if (change.type == DocumentChange.Type.REMOVED) {
                            ChatPrefsDiffHelper.PrefChange(id = doc.id, pref = null, isRemoved = true)
                        } else {
                            val pref = doc.toObject(
                                ChatPref::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                            ChatPrefsDiffHelper.PrefChange(id = doc.id, pref = pref)
                        }
                    }

                    val isInitialEmission = chatPrefsState.value !is SharedStreamState.Data
                    val result = synchronized(this@UserStreamSession) {
                        ChatPrefsDiffHelper.applyChanges(prefsCache, mutedCache, changes)
                    }

                    if (isInitialEmission || result.prefsChanged) {
                        chatPrefsState.value = SharedStreamState.Data(result.prefsMap)
                    }
                    if (isInitialEmission || result.mutedChanged) {
                        watcher?.onMutedConversationsChanged(result.mutedIds)
                    }
                }
        }

        private fun startPrivateUser() {
            registrations[KEY_PRIVATE_USER] = db.collection("users")
                .document(userId)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        privateUserState.value = SharedStreamState.Error(error)
                        return@addSnapshotListener
                    }
                    if (snap == null) return@addSnapshotListener
                    val user = if (snap.exists()) {
                        snap.toObject(
                            PrivateUser::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                    privateUserState.value = SharedStreamState.Data(user)
                    watcher?.onPrivateUserNotificationsChanged(user?.notificationsEnabled ?: true)
                }
        }

        private fun startMyProfile() {
            registrations[KEY_MY_PROFILE] = db.collection("public_profiles")
                .document(userId)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        myProfileState.value = SharedStreamState.Error(error)
                        return@addSnapshotListener
                    }
                    if (snap == null) return@addSnapshotListener
                    val profile = if (snap.exists()) {
                        snap.toObject(
                            PublicProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.also { ProfileCache.put(it) }
                    } else null
                    myProfileState.value = SharedStreamState.Data(profile)
                }
        }

        private fun startBookmarks() {
            registrations[KEY_BOOKMARKS] = db.collection("users")
                .document(userId)
                .collection("bookmarks")
                .limit(ChatRepository.BOOKMARKS_LIMIT.toLong())
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        bookmarksState.value = SharedStreamState.Error(error)
                        return@addSnapshotListener
                    }
                    if (snap == null) return@addSnapshotListener
                    val list = snap.toObjects(
                        BookmarkItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    bookmarksState.value = SharedStreamState.Data(list)
                }
        }
    }
}
