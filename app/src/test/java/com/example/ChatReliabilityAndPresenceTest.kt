package com.example

import com.example.core.firebase.ConnectionStateResolver
import com.example.core.firebase.ConnectionStatus
import com.example.core.firebase.PresenceHelper
import com.example.core.firebase.PresenceStatus
import com.example.core.notifications.InAppNotification
import com.example.core.notifications.InAppNotificationQueue
import com.example.data.model.ChatMessage
import com.example.feature.conversation.ChatScrollLogic
import com.example.feature.conversation.MessageDeliveryState
import com.example.feature.conversation.MessageScrollSnapshot
import com.example.feature.conversation.ScrollAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatReliabilityAndPresenceTest {

    @Test
    fun presenceHelper_neverShowsStaleOnlineFlagAsOnline() {
        val now = 1_000_000L

        // Fresh heartbeat -> ONLINE
        val fresh = PresenceHelper.evaluate(
            onlineFlag = true,
            lastHeartbeatAtMs = now - 20_000L,
            lastSeenAtMs = now - 20_000L,
            nowMs = now
        )
        assertEquals(PresenceStatus.ONLINE, fresh.status)
        assertEquals("Online", fresh.label)
        assertTrue(fresh.isOnline)

        // Stale online=true after force-stop (2 minutes old) -> RECENT
        val staleRecent = PresenceHelper.evaluate(
            onlineFlag = true,
            lastHeartbeatAtMs = now - 120_000L,
            lastSeenAtMs = now - 120_000L,
            nowMs = now
        )
        assertEquals(PresenceStatus.RECENT, staleRecent.status)
        assertEquals("Last seen recently", staleRecent.label)
        assertFalse(staleRecent.isOnline)

        // Stale online=true (2 hours old) -> OFFLINE
        val staleOffline = PresenceHelper.evaluate(
            onlineFlag = true,
            lastHeartbeatAtMs = now - 7_200_000L,
            lastSeenAtMs = now - 7_200_000L,
            nowMs = now
        )
        assertEquals(PresenceStatus.OFFLINE, staleOffline.status)
        assertTrue(staleOffline.label.startsWith("Offline"))
        assertFalse(staleOffline.isOnline)
    }

    @Test
    fun presenceHelper_explicitlyReleasedSessionShowsRecentNotOnline() {
        val now = 500_000L
        val state = PresenceHelper.evaluate(
            onlineFlag = false,
            lastHeartbeatAtMs = now - 5_000L,
            lastSeenAtMs = now - 5_000L,
            nowMs = now
        )
        assertEquals(PresenceStatus.RECENT, state.status)
        assertFalse(state.isOnline)
    }

    @Test
    fun connectionStateResolver_reportsAccurateStates() {
        assertEquals(
            ConnectionStatus.OFFLINE,
            ConnectionStateResolver.resolve(
                hasNetwork = false,
                hasReceivedServerSnapshot = true,
                hasListenerError = false,
                wasConnectedBefore = true
            )
        )
        assertEquals(
            ConnectionStatus.CONNECTING,
            ConnectionStateResolver.resolve(
                hasNetwork = true,
                hasReceivedServerSnapshot = false,
                hasListenerError = false,
                wasConnectedBefore = false
            )
        )
        assertEquals(
            ConnectionStatus.CONNECTED,
            ConnectionStateResolver.resolve(
                hasNetwork = true,
                hasReceivedServerSnapshot = true,
                hasListenerError = false,
                wasConnectedBefore = true
            )
        )
        assertEquals(
            ConnectionStatus.RECONNECTING,
            ConnectionStateResolver.resolve(
                hasNetwork = true,
                hasReceivedServerSnapshot = false,
                hasListenerError = true,
                wasConnectedBefore = true
            )
        )
    }

    @Test
    fun chatScrollLogic_snapsOnceOnOpenAndIgnoresReadReceiptUpdates() {
        val initial = MessageScrollSnapshot(count = 40, lastMessageKey = "m40", lastMessageSenderId = "bob")
        assertEquals(
            ScrollAction.SNAP_TO_BOTTOM,
            ChatScrollLogic.decide(
                hasInitialPositioned = false,
                previous = null,
                current = initial,
                isNearBottom = false,
                currentUserId = "alice",
                isSearchActive = false
            )
        )

        // Read-receipt / reaction update (same count & last key)
        assertEquals(
            ScrollAction.NONE,
            ChatScrollLogic.decide(
                hasInitialPositioned = true,
                previous = initial,
                current = initial,
                isNearBottom = false,
                currentUserId = "alice",
                isSearchActive = false
            )
        )

        // Pagination prepends older messages (same last key, larger count)
        val paginated = initial.copy(count = 100)
        assertEquals(
            ScrollAction.NONE,
            ChatScrollLogic.decide(
                hasInitialPositioned = true,
                previous = initial,
                current = paginated,
                isNearBottom = false,
                currentUserId = "alice",
                isSearchActive = false
            )
        )
    }

    @Test
    fun chatScrollLogic_preservesPositionWhenScrolledUpAndAnimatesOwnMessages() {
        val prev = MessageScrollSnapshot(count = 10, lastMessageKey = "m10", lastMessageSenderId = "bob")
        val nextIncoming = MessageScrollSnapshot(count = 11, lastMessageKey = "m11", lastMessageSenderId = "bob")
        val nextOutgoing = MessageScrollSnapshot(count = 12, lastMessageKey = "m12", lastMessageSenderId = "alice")

        // Scrolled up + incoming -> show pill, do NOT jump
        assertEquals(
            ScrollAction.SHOW_NEW_MESSAGE_PILL,
            ChatScrollLogic.decide(
                hasInitialPositioned = true,
                previous = prev,
                current = nextIncoming,
                isNearBottom = false,
                currentUserId = "alice",
                isSearchActive = false
            )
        )
        // Near bottom + incoming -> snap quietly
        assertEquals(
            ScrollAction.SNAP_TO_BOTTOM,
            ChatScrollLogic.decide(
                hasInitialPositioned = true,
                previous = prev,
                current = nextIncoming,
                isNearBottom = true,
                currentUserId = "alice",
                isSearchActive = false
            )
        )
        // Own outgoing message -> animate to bottom
        assertEquals(
            ScrollAction.ANIMATE_TO_BOTTOM,
            ChatScrollLogic.decide(
                hasInitialPositioned = true,
                previous = nextIncoming,
                current = nextOutgoing,
                isNearBottom = false,
                currentUserId = "alice",
                isSearchActive = false
            )
        )
    }

    @Test
    fun deliveryState_neverReportsLocalPendingWriteAsSentOrRead() {
        val msg = ChatMessage(id = "m1", readByUids = listOf("alice", "bob"))
        assertEquals(
            MessageDeliveryState.SENDING,
            ChatScrollLogic.resolveDeliveryState(msg, hasPendingWrites = true, isFailed = false)
        )
        assertEquals(
            MessageDeliveryState.FAILED,
            ChatScrollLogic.resolveDeliveryState(msg, hasPendingWrites = true, isFailed = true)
        )
        assertEquals(
            MessageDeliveryState.READ,
            ChatScrollLogic.resolveDeliveryState(msg, hasPendingWrites = false, isFailed = false)
        )
        assertEquals(
            MessageDeliveryState.SENT,
            ChatScrollLogic.resolveDeliveryState(msg.copy(readByUids = listOf("alice")), hasPendingWrites = false, isFailed = false)
        )
    }

    @Test
    fun notificationQueue_deduplicatesAndUpgradesTypingToRealMessage() {
        val queue = InAppNotificationQueue(maxQueued = 2)
        val typing = InAppNotification(
            id = "typing_c1_1",
            dedupKey = "typing_c1_1",
            conversationId = "c1",
            senderId = "bob",
            senderName = "Bob",
            previewText = "Bob is typing...",
            isTyping = true,
            timestampMs = 1_000L
        )
        val s1 = queue.enqueueMessage(typing)
        assertEquals(true, s1.current?.isTyping)

        val msg = InAppNotification(
            id = "msg_1",
            dedupKey = "c1_2000_bob",
            conversationId = "c1",
            senderId = "bob",
            senderName = "Bob",
            previewText = "Hey, are you free?",
            isTyping = false,
            timestampMs = 2_000L
        )
        val s2 = queue.enqueueMessage(msg)
        assertEquals("Hey, are you free?", s2.current?.previewText)
        assertFalse(s2.current?.isTyping ?: true)

        // Duplicate snapshot ignored
        val s3 = queue.enqueueMessage(msg)
        assertEquals(0, s3.queuedCount)

        // Second conversation queues cleanly without overlap
        val msg2 = msg.copy(id = "msg_2", dedupKey = "c2_3000_sam", conversationId = "c2", senderName = "Sam", previewText = "Yo!")
        val s4 = queue.enqueueMessage(msg2)
        assertEquals("msg_1", s4.current?.id)
        assertEquals(1, s4.queuedCount)

        // Dismiss advances to queued item
        val s5 = queue.dismissCurrent("msg_1")
        assertEquals("msg_2", s5.current?.id)
        assertEquals(0, s5.queuedCount)

        // Opening conversation clears it
        val s6 = queue.clearConversation("c2")
        assertNull(s6.current)
    }

    @Test
    fun notificationQueue_expiresStaleTypingAlerts() {
        val queue = InAppNotificationQueue()
        queue.enqueueMessage(
            InAppNotification(
                id = "t1",
                dedupKey = "t1",
                conversationId = "c1",
                senderId = "bob",
                senderName = "Bob",
                previewText = "Bob is typing...",
                isTyping = true,
                timestampMs = 1_000L
            )
        )
        assertEquals(null, queue.expireTyping(nowMs = 8_000L, maxAgeMs = 6_500L).current)
    }
}
