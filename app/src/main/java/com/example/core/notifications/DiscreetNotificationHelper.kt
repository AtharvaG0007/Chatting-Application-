package com.example.core.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

/**
 * Pure decision helper determining whether an incoming conversation update should trigger
 * a discreet system notification. Easily unit-tested on the JVM without Android/Firebase.
 */
object DiscreetNotificationDecision {
    fun shouldNotify(
        isBaselineLoaded: Boolean,
        currentUserId: String,
        notificationsEnabled: Boolean,
        conversationId: String,
        activeConversationId: String?,
        isConversationMuted: Boolean,
        lastMessageSenderId: String,
        lastMessageAtMs: Long,
        previousSeenMs: Long?
    ): Boolean {
        if (!isBaselineLoaded) return false
        if (!notificationsEnabled) return false
        if (isConversationMuted) return false
        if (activeConversationId != null && activeConversationId == conversationId) return false
        if (lastMessageSenderId.isBlank() || lastMessageSenderId == currentUserId) return false
        if (lastMessageAtMs <= 0L) return false
        val prev = previousSeenMs ?: 0L
        return lastMessageAtMs > prev
    }

    /**
     * Prevents private sender names and message previews from leaking over Games/Chats
     * when a conversation is protected by Chat Lock.
     */
    fun resolveOverlayContent(
        isLocked: Boolean,
        senderName: String,
        previewText: String,
        isTyping: Boolean = false
    ): Pair<String, String> = if (isLocked) {
        "Locked chat" to if (isTyping) "Activity in locked chat" else "New locked message"
    } else {
        senderName to previewText
    }
}

/**
 * Posts neutral, calculator-disguised system notifications with zero chat branding,
 * zero sender names, and zero message previews.
 */
object DiscreetNotificationHelper {
    const val CHANNEL_ID = "calc_updates_channel"
    private const val CHANNEL_NAME = "Calculator"
    private const val CHANNEL_DESCRIPTION = "General updates"
    private const val DISCREET_NOTIFICATION_ID = 4102

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = CHANNEL_DESCRIPTION
                    enableVibration(true)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    @SuppressLint("MissingPermission")
    fun showDiscreetNotification(context: Context) {
        val appContext = context.applicationContext
        ensureChannel(appContext)
        if (!hasNotificationPermission(appContext)) return

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            DISCREET_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_calc)
            .setContentTitle("Calculator")
            .setContentText("Calculator has something for you")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .build()

        try {
            NotificationManagerCompat.from(appContext)
                .notify(DISCREET_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked mid-flight; ignore silently.
        }
    }
}

/**
 * Lightweight, real-time Firestore listener watching for new incoming messages for the
 * currently signed-in account and raising a neutral Calculator notification.
 *
 * Does NOT run any sign-in flow, Credential Manager prompt, or network call if no user
 * is currently signed in. Keeps Calculator completely unaffected when signed out or offline.
 */
object DiscreetNotificationWatcher {
    private val lock = Any()
    private var watchingUserId: String? = null
    private var conversationsReg: ListenerRegistration? = null
    private var privateUserReg: ListenerRegistration? = null
    private var chatPrefsReg: ListenerRegistration? = null

    @Volatile
    private var notificationsEnabled: Boolean = true

    @Volatile
    private var activeConversationId: String? = null

    @Volatile
    private var appUnlockedAndVisible: Boolean = false

    private val mutedConversationIds = mutableSetOf<String>()
    private val lockedConversationIds = mutableSetOf<String>()
    private val lastSeenMessageMs = mutableMapOf<String, Long>()
    private val lastSeenTypingMs = mutableMapOf<String, Long>()
    private val profilesCache = mutableMapOf<String, com.example.data.model.PublicProfile>()
    private val bannerQueue = InAppNotificationQueue()
    private var baselineLoaded = false

    private val _inAppBanner = kotlinx.coroutines.flow.MutableStateFlow(InAppNotificationBannerState())
    val inAppBanner: kotlinx.coroutines.flow.StateFlow<InAppNotificationBannerState> = _inAppBanner

    fun setActiveConversation(conversationId: String?) {
        activeConversationId = conversationId
        if (conversationId != null) {
            synchronized(lock) {
                _inAppBanner.value = bannerQueue.clearConversation(conversationId)
            }
        }
    }

    fun setAppUnlockedAndVisible(visible: Boolean) {
        appUnlockedAndVisible = visible
        if (!visible) {
            synchronized(lock) {
                _inAppBanner.value = bannerQueue.dismissCurrent()
            }
        }
    }

    fun updateProfilesCache(profilesById: Map<String, com.example.data.model.PublicProfile>) {
        synchronized(lock) {
            profilesCache.clear()
            profilesCache.putAll(profilesById)
        }
    }

    fun updateLockedChatIds(ids: Set<String>) {
        synchronized(lock) {
            lockedConversationIds.clear()
            lockedConversationIds.addAll(ids)
        }
    }

    fun dismissBanner(notificationId: String) {
        synchronized(lock) {
            _inAppBanner.value = bannerQueue.dismissCurrent(notificationId)
        }
    }

    fun startIfSignedIn(context: Context) {
        val user = Firebase.auth.currentUser
        if (user == null) {
            stop()
            return
        }
        val uid = user.uid
        val appContext = context.applicationContext

        synchronized(lock) {
            if (watchingUserId == uid && conversationsReg != null) return
            stopLocked()
            watchingUserId = uid
            baselineLoaded = false
            lastSeenMessageMs.clear()
            lastSeenTypingMs.clear()
            mutedConversationIds.clear()
            notificationsEnabled = true

            DiscreetNotificationHelper.ensureChannel(appContext)

            val db = com.example.core.firebase.NovaFirestore.getInstance(appContext)

            privateUserReg = db.collection("users").document(uid)
                .addSnapshotListener { snap, error ->
                    if (error != null || snap == null || !snap.exists()) return@addSnapshotListener
                    notificationsEnabled = snap.getBoolean("notificationsEnabled") ?: true
                }

            chatPrefsReg = db.collection("users").document(uid).collection("chat_prefs")
                .limit(120L)
                .addSnapshotListener { snap, error ->
                    if (error != null || snap == null) return@addSnapshotListener
                    synchronized(lock) {
                        mutedConversationIds.clear()
                        snap.documents.forEach { doc ->
                            if (doc.getBoolean("muted") == true) {
                                val convId = doc.getString("conversationId")?.ifBlank { doc.id } ?: doc.id
                                mutedConversationIds.add(convId)
                            }
                        }
                    }
                }

            conversationsReg = db.collection("conversations")
                .whereArrayContains("memberUids", uid)
                .limit(60L)
                .addSnapshotListener { snap, error ->
                    if (error != null || snap == null) return@addSnapshotListener
                    var shouldShowSystemAlert = false
                    val nowMs = System.currentTimeMillis()
                    synchronized(lock) {
                        if (!baselineLoaded) {
                            snap.documents.forEach { doc ->
                                lastSeenMessageMs[doc.id] = extractTimestampMs(doc.get("lastMessageAt"))
                                lastSeenTypingMs[doc.id] = extractTimestampMs(doc.get("typingUpdatedAt"))
                            }
                            baselineLoaded = true
                            return@addSnapshotListener
                        }

                        var updatedBanner = bannerQueue.expireTyping(nowMs)

                        snap.documentChanges.forEach { change ->
                            if (change.type == DocumentChange.Type.REMOVED) return@forEach
                            val doc = change.document
                            val convId = doc.id
                            val senderId = doc.getString("lastMessageSenderId").orEmpty()
                            val senderNameRaw = doc.getString("lastMessageSenderName").orEmpty()
                            val previewRaw = doc.getString("lastMessageText").orEmpty()
                            val tsMs = extractTimestampMs(doc.get("lastMessageAt"))
                            val prevMs = lastSeenMessageMs[convId]
                            val isMuted = convId in mutedConversationIds
                            val isCurrentConv = activeConversationId != null && activeConversationId == convId

                            val notify = DiscreetNotificationDecision.shouldNotify(
                                isBaselineLoaded = true,
                                currentUserId = uid,
                                notificationsEnabled = notificationsEnabled,
                                conversationId = convId,
                                activeConversationId = activeConversationId,
                                isConversationMuted = isMuted,
                                lastMessageSenderId = senderId,
                                lastMessageAtMs = tsMs,
                                previousSeenMs = prevMs
                            )
                            if (tsMs > (prevMs ?: 0L)) {
                                lastSeenMessageMs[convId] = tsMs
                            }
                            if (notify) {
                                if (appUnlockedAndVisible) {
                                    val isLocked = convId in lockedConversationIds
                                    val profile = profilesCache[senderId]
                                    val rawName = profile?.displayName?.ifBlank { null }
                                        ?: senderNameRaw.ifBlank { "New message" }
                                    val rawPreview = previewRaw.ifBlank { "Sent a message" }
                                    val (displayName, safePreview) = DiscreetNotificationDecision.resolveOverlayContent(
                                        isLocked = isLocked,
                                        senderName = rawName,
                                        previewText = rawPreview,
                                        isTyping = false
                                    )
                                    val dedupKey = "${convId}_${tsMs}_$senderId"
                                    updatedBanner = bannerQueue.enqueueMessage(
                                        InAppNotification(
                                            id = "msg_$dedupKey",
                                            dedupKey = dedupKey,
                                            conversationId = convId,
                                            senderId = senderId,
                                            senderName = displayName,
                                            avatarData = if (isLocked) "" else profile?.avatarData.orEmpty(),
                                            avatarGradient = if (isLocked) "slate" else (profile?.avatarGradient?.ifBlank { "caramel" } ?: "caramel"),
                                            previewText = safePreview,
                                            isTyping = false,
                                            timestampMs = nowMs
                                        )
                                    )
                                } else {
                                    shouldShowSystemAlert = true
                                }
                            } else if (appUnlockedAndVisible && notificationsEnabled && !isMuted && !isCurrentConv) {
                                // Lightweight optional typing notification for closed conversations
                                val typingUid = doc.getString("typingUid").orEmpty()
                                val typingUpdatedMs = extractTimestampMs(doc.get("typingUpdatedAt"))
                                val prevTypingMs = lastSeenTypingMs[convId] ?: 0L
                                if (typingUid.isNotBlank() &&
                                    typingUid != uid &&
                                    typingUpdatedMs > 0L &&
                                    (nowMs - typingUpdatedMs) <= 6_500L &&
                                    typingUpdatedMs > prevTypingMs
                                ) {
                                    lastSeenTypingMs[convId] = typingUpdatedMs
                                    val isLocked = convId in lockedConversationIds
                                    val profile = profilesCache[typingUid]
                                    val rawTypingName = profile?.displayName?.ifBlank { null }
                                        ?: doc.getString("typingName")?.ifBlank { null }
                                        ?: "Someone"
                                    val (displayName, safePreview) = DiscreetNotificationDecision.resolveOverlayContent(
                                        isLocked = isLocked,
                                        senderName = rawTypingName,
                                        previewText = "$rawTypingName is typing...",
                                        isTyping = true
                                    )
                                    updatedBanner = bannerQueue.enqueueMessage(
                                        InAppNotification(
                                            id = "typing_${convId}_$typingUpdatedMs",
                                            dedupKey = "typing_${convId}_$typingUpdatedMs",
                                            conversationId = convId,
                                            senderId = typingUid,
                                            senderName = displayName,
                                            avatarData = if (isLocked) "" else profile?.avatarData.orEmpty(),
                                            avatarGradient = if (isLocked) "slate" else (profile?.avatarGradient?.ifBlank { "caramel" } ?: "caramel"),
                                            previewText = safePreview,
                                            isTyping = true,
                                            timestampMs = typingUpdatedMs
                                        )
                                    )
                                } else if (typingUid.isBlank()) {
                                    updatedBanner = bannerQueue.clearTypingForConversation(convId)
                                }
                            }
                        }

                        _inAppBanner.value = updatedBanner
                    }
                    if (shouldShowSystemAlert) {
                        DiscreetNotificationHelper.showDiscreetNotification(appContext)
                    }
                }
        }
    }

    fun stop() {
        synchronized(lock) {
            stopLocked()
        }
    }

    private fun stopLocked() {
        conversationsReg?.remove()
        privateUserReg?.remove()
        chatPrefsReg?.remove()
        conversationsReg = null
        privateUserReg = null
        chatPrefsReg = null
        watchingUserId = null
        baselineLoaded = false
        lastSeenMessageMs.clear()
        lastSeenTypingMs.clear()
        mutedConversationIds.clear()
        lockedConversationIds.clear()
        profilesCache.clear()
        _inAppBanner.value = bannerQueue.clearAll()
    }

    private fun extractTimestampMs(value: Any?): Long = when (value) {
        is Timestamp -> value.toDate().time
        else -> 0L
    }
}
