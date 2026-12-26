package com.example.core.notifications

data class InAppNotification(
    val id: String,
    val dedupKey: String,
    val conversationId: String,
    val senderId: String,
    val senderName: String,
    val avatarData: String = "",
    val avatarGradient: String = "caramel",
    val previewText: String,
    val isTyping: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class InAppNotificationBannerState(
    val current: InAppNotification? = null,
    val queuedCount: Int = 0
)

/**
 * Pure-Kotlin state manager for global in-app notification banners.
 *
 * - Deduplicates delivered messages by [InAppNotification.dedupKey].
 * - Never confuses typing alerts with delivered messages.
 * - Upgrades a typing banner seamlessly into the real message preview when sent.
 * - Keeps at most 1 visible banner plus a bounded FIFO queue so alerts never overlap.
 */
class InAppNotificationQueue(
    private val maxQueued: Int = 4,
    private val maxDedupHistory: Int = 120
) {
    private val seenMessageKeys = LinkedHashSet<String>()
    private val queue = ArrayDeque<InAppNotification>()
    private var current: InAppNotification? = null

    fun snapshot(): InAppNotificationBannerState =
        InAppNotificationBannerState(current = current, queuedCount = queue.size)

    fun enqueueMessage(notification: InAppNotification): InAppNotificationBannerState {
        if (!notification.isTyping) {
            if (notification.dedupKey in seenMessageKeys) {
                return snapshot()
            }
            seenMessageKeys.add(notification.dedupKey)
            while (seenMessageKeys.size > maxDedupHistory) {
                val first = seenMessageKeys.firstOrNull() ?: break
                seenMessageKeys.remove(first)
            }

            // Replace any active typing banner from the same conversation immediately
            if (current?.conversationId == notification.conversationId && current?.isTyping == true) {
                current = notification
                return snapshot()
            }
            queue.removeAll { it.conversationId == notification.conversationId && it.isTyping }
        } else {
            // Do not overwrite an actual message notification with a typing indicator
            if (current != null && !current!!.isTyping && current!!.conversationId == notification.conversationId) {
                return snapshot()
            }
            if (current?.isTyping == true && current?.conversationId == notification.conversationId) {
                current = notification
                return snapshot()
            }
            queue.removeAll { it.conversationId == notification.conversationId && it.isTyping }
        }

        if (current == null) {
            current = notification
        } else if (notification.isTyping && current?.isTyping == false) {
            // Skip queueing low-priority typing alerts behind unread message banners
            return snapshot()
        } else {
            if (queue.size >= maxQueued) {
                queue.removeFirst()
            }
            queue.addLast(notification)
        }
        return snapshot()
    }

    fun clearTypingForConversation(conversationId: String): InAppNotificationBannerState {
        if (current?.isTyping == true && current?.conversationId == conversationId) {
            current = queue.removeFirstOrNull()
        }
        queue.removeAll { it.isTyping && it.conversationId == conversationId }
        return snapshot()
    }

    fun clearConversation(conversationId: String): InAppNotificationBannerState {
        if (current?.conversationId == conversationId) {
            current = queue.removeFirstOrNull()
        }
        queue.removeAll { it.conversationId == conversationId }
        return snapshot()
    }

    fun dismissCurrent(notificationId: String? = null): InAppNotificationBannerState {
        if (notificationId != null && current?.id != notificationId) {
            return snapshot()
        }
        current = queue.removeFirstOrNull()
        return snapshot()
    }

    fun expireTyping(nowMs: Long, maxAgeMs: Long = 6_500L): InAppNotificationBannerState {
        val active = current
        if (active != null && active.isTyping && (nowMs - active.timestampMs) > maxAgeMs) {
            current = queue.removeFirstOrNull()
        }
        queue.removeAll { it.isTyping && (nowMs - it.timestampMs) > maxAgeMs }
        return snapshot()
    }

    fun clearAll(): InAppNotificationBannerState {
        current = null
        queue.clear()
        seenMessageKeys.clear()
        return snapshot()
    }
}
