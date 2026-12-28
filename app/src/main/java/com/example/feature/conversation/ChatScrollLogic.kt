package com.example.feature.conversation

import com.example.data.model.ChatMessage

enum class ScrollAction {
    NONE,
    SNAP_TO_BOTTOM,
    ANIMATE_TO_BOTTOM,
    SHOW_NEW_MESSAGE_PILL
}

enum class MessageDeliveryState {
    SENDING,
    SENT,
    READ,
    FAILED
}

data class MessageScrollSnapshot(
    val count: Int,
    val lastMessageKey: String,
    val lastMessageSenderId: String
)

/**
 * Pure-Kotlin scroll decision rules preventing initial fly-in animations,
 * repeated scroll jumps on read-receipt updates, and yanking users who scrolled up.
 */
object ChatScrollLogic {
    const val INITIAL_PAGE_SIZE = 40
    const val PAGE_INCREMENT = 40
    const val NEAR_BOTTOM_THRESHOLD_ITEMS = 2

    fun messageKey(msg: ChatMessage): String =
        msg.id.ifBlank { msg.clientMessageId }

    /**
     * Merges paginated older messages with the live recent-window snapshot,
     * deduplicating by stable message ID while preferring live copies for fresh
     * edits/reactions/read receipts, sorted chronologically ascending.
     */
    fun mergeMessagePages(
        older: List<ChatMessage>,
        live: List<ChatMessage>
    ): List<ChatMessage> {
        if (older.isEmpty()) return live
        val merged = LinkedHashMap<String, ChatMessage>(older.size + live.size)
        older.forEach { msg -> merged[messageKey(msg)] = msg }
        // Live snapshot overwrites any overlapping older copy so edits/reactions stay current
        live.forEach { msg -> merged[messageKey(msg)] = msg }
        return merged.values.sortedWith(
            compareBy<ChatMessage>(
                { it.createdAt?.seconds ?: 0L },
                { it.createdAt?.nanoseconds ?: 0 },
                { messageKey(it) }
            )
        )
    }

    fun snapshotOf(messages: List<ChatMessage>): MessageScrollSnapshot {
        val last = messages.lastOrNull()
        return MessageScrollSnapshot(
            count = messages.size,
            lastMessageKey = last?.let(::messageKey).orEmpty(),
            lastMessageSenderId = last?.senderId.orEmpty()
        )
    }

    fun isNearBottom(lastVisibleItemIndex: Int, totalItemCount: Int): Boolean {
        if (totalItemCount <= 0) return true
        return lastVisibleItemIndex >= (totalItemCount - 1 - NEAR_BOTTOM_THRESHOLD_ITEMS)
    }

    fun decide(
        hasInitialPositioned: Boolean,
        previous: MessageScrollSnapshot?,
        current: MessageScrollSnapshot,
        isNearBottom: Boolean,
        currentUserId: String,
        isSearchActive: Boolean
    ): ScrollAction {
        if (current.count == 0 || isSearchActive) return ScrollAction.NONE

        // First non-empty load for this conversation: snap instantly with NO upward animation.
        if (!hasInitialPositioned) {
            return ScrollAction.SNAP_TO_BOTTOM
        }

        // Ignore read receipts, reactions, edits, or identical snapshot emissions.
        if (previous == null || (current.lastMessageKey == previous.lastMessageKey && current.count == previous.count)) {
            return ScrollAction.NONE
        }

        // Older messages prepended via pagination must NOT move the bottom anchor.
        if (current.lastMessageKey == previous.lastMessageKey) {
            return ScrollAction.NONE
        }

        // New message appended at the end.
        return when {
            current.lastMessageSenderId == currentUserId -> ScrollAction.ANIMATE_TO_BOTTOM
            isNearBottom -> ScrollAction.SNAP_TO_BOTTOM
            else -> ScrollAction.SHOW_NEW_MESSAGE_PILL
        }
    }

    /**
     * Clears a pending prepend anchor when pagination finishes without increasing the
     * visible count (e.g., failed request or end of history), avoiding stale scroll jumps.
     */
    fun shouldClearPendingPrepend(
        wasLoading: Boolean,
        isLoading: Boolean,
        hasPendingAnchor: Boolean
    ): Boolean = hasPendingAnchor && wasLoading && !isLoading

    /**
     * Only keep the bottom message anchored when the keyboard opens if the user was already
     * near the bottom and the conversation has completed its initial positioning.
     */
    fun shouldAnchorOnImeOpen(
        previousImeBottomPx: Int,
        currentImeBottomPx: Int,
        hasInitialPositioned: Boolean,
        isNearBottom: Boolean,
        isSearchActive: Boolean,
        totalListItems: Int
    ): Boolean {
        return currentImeBottomPx > previousImeBottomPx &&
            hasInitialPositioned &&
            isNearBottom &&
            !isSearchActive &&
            totalListItems > 0
    }

    fun resolveDeliveryState(
        message: ChatMessage,
        hasPendingWrites: Boolean,
        isFailed: Boolean
    ): MessageDeliveryState = when {
        isFailed -> MessageDeliveryState.FAILED
        hasPendingWrites -> MessageDeliveryState.SENDING
        message.readByUids.size > 1 -> MessageDeliveryState.READ
        else -> MessageDeliveryState.SENT
    }
}
