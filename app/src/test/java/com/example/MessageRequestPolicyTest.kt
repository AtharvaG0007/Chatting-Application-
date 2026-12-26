package com.example

import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.MessageRequest
import com.example.feature.chats.DirectChatGateResult
import com.example.feature.chats.MessageRequestPolicy
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class MessageRequestPolicyTest {

    @Test
    fun `deterministic IDs are order-independent and canonical`() {
        assertEquals(
            MessageRequestPolicy.messageRequestId("bob", "alice"),
            MessageRequestPolicy.messageRequestId("alice", "bob")
        )
        assertEquals("mr_alice_bob", MessageRequestPolicy.messageRequestId("bob", "alice"))
        assertEquals("dm_alice_bob", MessageRequestPolicy.directConversationId("bob", "alice"))
    }

    @Test
    fun `intro message normalization trims collapses whitespace and caps length`() {
        assertNull(MessageRequestPolicy.normalizeIntroMessage("   \n\t  "))
        assertEquals("Hey there!", MessageRequestPolicy.normalizeIntroMessage("  Hey   there!  "))
        val oversized = "a".repeat(450)
        assertEquals(MessageRequestPolicy.MAX_INTRO_LENGTH, MessageRequestPolicy.normalizeIntroMessage(oversized)?.length)
    }

    @Test
    fun `cooldown check and hint formatting work accurately`() {
        val now = 1_000_000L
        assertFalse(MessageRequestPolicy.isCooldownActive(null, now))
        assertFalse(MessageRequestPolicy.isCooldownActive(now - 1000L, now))
        assertTrue(MessageRequestPolicy.isCooldownActive(now + 90_000L, now))
        assertEquals("2m", MessageRequestPolicy.formatCooldownHint(90_000L))
        assertEquals("2h", MessageRequestPolicy.formatCooldownHint(2L * 3_600_000L))
        assertEquals("1h 30m", MessageRequestPolicy.formatCooldownHint(90L * 60_000L))
    }

    @Test
    fun `gate opens self saved notes and grandfathered existing direct chats directly`() {
        val selfGate = MessageRequestPolicy.evaluateDirectChatGate(
            currentUserId = "alice",
            targetUserId = "alice",
            conversations = emptyList(),
            friendRequests = emptyList(),
            messageRequests = emptyList(),
            blockedUids = emptySet()
        )
        assertEquals(DirectChatGateResult.OpenExisting("notes_alice"), selfGate)

        val grandfathered = Conversation(
            id = "dm_alice_bob",
            type = "direct",
            memberUids = listOf("alice", "bob"),
            requestId = ""
        )
        val existingGate = MessageRequestPolicy.evaluateDirectChatGate(
            currentUserId = "alice",
            targetUserId = "bob",
            conversations = listOf(grandfathered),
            friendRequests = emptyList(),
            messageRequests = emptyList(),
            blockedUids = emptySet()
        )
        assertEquals(DirectChatGateResult.OpenExisting("dm_alice_bob"), existingGate)
    }

    @Test
    fun `gate enforces block accepted requests pending states cooldown and new requests`() {
        val now = 10_000_000L

        assertEquals(
            DirectChatGateResult.Blocked,
            MessageRequestPolicy.evaluateDirectChatGate(
                currentUserId = "alice",
                targetUserId = "bob",
                conversations = emptyList(),
                friendRequests = emptyList(),
                messageRequests = emptyList(),
                blockedUids = setOf("bob"),
                nowMs = now
            )
        )

        val acceptedFriend = FriendRequest(
            id = "fr_alice_bob",
            senderId = "alice",
            receiverId = "bob",
            participantUids = listOf("alice", "bob"),
            status = "accepted"
        )
        assertEquals(
            DirectChatGateResult.OpenAccepted("fr_alice_bob"),
            MessageRequestPolicy.evaluateDirectChatGate(
                currentUserId = "alice",
                targetUserId = "bob",
                conversations = emptyList(),
                friendRequests = listOf(acceptedFriend),
                messageRequests = emptyList(),
                blockedUids = emptySet(),
                nowMs = now
            )
        )

        val incomingPending = MessageRequest(
            id = "mr_alice_bob",
            requestId = "mr_alice_bob",
            senderId = "bob",
            receiverId = "alice",
            participantUids = listOf("alice", "bob"),
            status = "pending",
            introMessage = "Hello!"
        )
        assertTrue(
            MessageRequestPolicy.evaluateDirectChatGate(
                currentUserId = "alice",
                targetUserId = "bob",
                conversations = emptyList(),
                friendRequests = emptyList(),
                messageRequests = listOf(incomingPending),
                blockedUids = emptySet(),
                nowMs = now
            ) is DirectChatGateResult.PendingIncoming
        )

        val declinedCooldown = MessageRequest(
            id = "mr_alice_bob",
            requestId = "mr_alice_bob",
            senderId = "alice",
            receiverId = "bob",
            participantUids = listOf("alice", "bob"),
            status = "declined",
            cooldownUntil = Timestamp(Date(now + 60_000L))
        )
        assertTrue(
            MessageRequestPolicy.evaluateDirectChatGate(
                currentUserId = "alice",
                targetUserId = "bob",
                conversations = emptyList(),
                friendRequests = emptyList(),
                messageRequests = listOf(declinedCooldown),
                blockedUids = emptySet(),
                nowMs = now
            ) is DirectChatGateResult.CooldownActive
        )

        assertEquals(
            DirectChatGateResult.NeedsMessageRequest,
            MessageRequestPolicy.evaluateDirectChatGate(
                currentUserId = "alice",
                targetUserId = "bob",
                conversations = emptyList(),
                friendRequests = emptyList(),
                messageRequests = listOf(declinedCooldown),
                blockedUids = emptySet(),
                nowMs = now + 120_000L
            )
        )
    }
}
