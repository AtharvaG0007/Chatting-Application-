package com.example

import com.example.core.firebase.PresenceHelper
import com.example.core.firebase.PresenceSessionResolver
import com.example.core.notifications.DiscreetNotificationDecision
import com.example.data.model.ChatMessage
import com.example.data.model.GameMatch
import com.example.feature.conversation.ChatScrollLogic
import com.example.feature.games.TugOfWarEngine
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAndReliabilityRegressionTest {

    @Test
    fun effectiveReactions_mergesLegacyAndSelfKeyedMapWithoutDroppingUsers() {
        val message = ChatMessage(
            id = "m1",
            reactions = mapOf("❤️" to listOf("alice")),
            reactionByUid = mapOf("bob" to "❤️", "carol" to "🔥")
        )
        val merged = message.effectiveReactions()
        assertEquals(setOf("alice", "bob"), merged["❤️"]?.toSet())
        assertEquals(listOf("carol"), merged["🔥"])
    }

    @Test
    fun multiDevicePresence_keepsAccountOnlineWhileSecondDeviceRemainsFresh() {
        val now = 1_000_000L
        val sessions = listOf(
            PresenceSessionResolver.SessionSnapshot("dev_a", active = true, lastHeartbeatAtMs = now - 5_000L),
            PresenceSessionResolver.SessionSnapshot("dev_b", active = true, lastHeartbeatAtMs = now - 10_000L)
        )
        // Releasing Device A while Device B is fresh leaves account online
        assertTrue(PresenceSessionResolver.hasOtherActiveSession(sessions, excludingSessionId = "dev_a", nowMs = now))

        // If Device B heartbeat is stale (> 90s lease), releasing Device A marks account offline
        val staleSessions = listOf(
            PresenceSessionResolver.SessionSnapshot("dev_a", active = true, lastHeartbeatAtMs = now - 5_000L),
            PresenceSessionResolver.SessionSnapshot(
                "dev_b",
                active = true,
                lastHeartbeatAtMs = now - PresenceHelper.ONLINE_LEASE_MS - 1_000L
            )
        )
        assertFalse(PresenceSessionResolver.hasOtherActiveSession(staleSessions, excludingSessionId = "dev_a", nowMs = now))
        assertFalse(PresenceSessionResolver.hasOtherActiveSession(emptyList(), excludingSessionId = "dev_a", nowMs = now))
    }

    @Test
    fun lockedChatNotification_masksSenderAndPreviewText() {
        val (lockedName, lockedPreview) = DiscreetNotificationDecision.resolveOverlayContent(
            isLocked = true,
            senderName = "Alice",
            previewText = "Top secret passcode is 1234",
            isTyping = false
        )
        assertEquals("Locked chat", lockedName)
        assertEquals("New locked message", lockedPreview)

        val (typingName, typingPreview) = DiscreetNotificationDecision.resolveOverlayContent(
            isLocked = true,
            senderName = "Alice",
            previewText = "Alice is typing...",
            isTyping = true
        )
        assertEquals("Locked chat", typingName)
        assertEquals("Activity in locked chat", typingPreview)

        val (normalName, normalPreview) = DiscreetNotificationDecision.resolveOverlayContent(
            isLocked = false,
            senderName = "Alice",
            previewText = "Hey!",
            isTyping = false
        )
        assertEquals("Alice", normalName)
        assertEquals("Hey!", normalPreview)
    }

    @Test
    fun identicalTimestampMessages_orderDeterministicallyByStableId() {
        val sharedTs = Timestamp(1_700_000_000L, 500)
        val mC = ChatMessage(id = "msg_c", createdAt = sharedTs, body = "c")
        val mA = ChatMessage(id = "msg_a", createdAt = sharedTs, body = "a")
        val mB = ChatMessage(id = "msg_b", createdAt = sharedTs, body = "b")

        val merged = ChatScrollLogic.mergeMessagePages(older = listOf(mC, mA), live = listOf(mB))
        assertEquals(listOf("msg_a", "msg_b", "msg_c"), merged.map { it.id })
    }

    @Test
    fun tugOfWarDeltaMerge_preservesConcurrentHostAndGuestPulls() {
        val initial = TugOfWarEngine.initialState(nowMs = 100L)
        val afterHost = TugOfWarEngine.addPulls(initial, isHost = true, delta = 4)
        val afterGuest = TugOfWarEngine.addPulls(afterHost, isHost = false, delta = 3)
        assertEquals(4, afterGuest.hostPulls)
        assertEquals(3, afterGuest.guestPulls)
        assertEquals("", afterGuest.winner)
        assertEquals(0L, GameMatch().revision)
    }
}
