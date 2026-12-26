package com.example

import com.example.core.notifications.DiscreetNotificationDecision
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscreetNotificationTest {

    @Test
    fun notifies_on_new_incoming_message_after_baseline() {
        assertTrue(
            DiscreetNotificationDecision.shouldNotify(
                isBaselineLoaded = true,
                currentUserId = "alice",
                notificationsEnabled = true,
                conversationId = "dm_alice_bob",
                activeConversationId = null,
                isConversationMuted = false,
                lastMessageSenderId = "bob",
                lastMessageAtMs = 20_000L,
                previousSeenMs = 10_000L
            )
        )
    }

    @Test
    fun ignores_initial_baseline_snapshot() {
        assertFalse(
            DiscreetNotificationDecision.shouldNotify(
                isBaselineLoaded = false,
                currentUserId = "alice",
                notificationsEnabled = true,
                conversationId = "dm_alice_bob",
                activeConversationId = null,
                isConversationMuted = false,
                lastMessageSenderId = "bob",
                lastMessageAtMs = 20_000L,
                previousSeenMs = null
            )
        )
    }

    @Test
    fun ignores_own_sent_messages_and_unchanged_timestamps() {
        assertFalse(
            DiscreetNotificationDecision.shouldNotify(
                isBaselineLoaded = true,
                currentUserId = "alice",
                notificationsEnabled = true,
                conversationId = "dm_alice_bob",
                activeConversationId = null,
                isConversationMuted = false,
                lastMessageSenderId = "alice",
                lastMessageAtMs = 20_000L,
                previousSeenMs = 10_000L
            )
        )
        assertFalse(
            DiscreetNotificationDecision.shouldNotify(
                isBaselineLoaded = true,
                currentUserId = "alice",
                notificationsEnabled = true,
                conversationId = "dm_alice_bob",
                activeConversationId = null,
                isConversationMuted = false,
                lastMessageSenderId = "bob",
                lastMessageAtMs = 10_000L,
                previousSeenMs = 10_000L
            )
        )
    }

    @Test
    fun respects_global_toggle_mute_and_active_open_chat() {
        // Global notifications turned off
        assertFalse(
            DiscreetNotificationDecision.shouldNotify(
                isBaselineLoaded = true,
                currentUserId = "alice",
                notificationsEnabled = false,
                conversationId = "dm_alice_bob",
                activeConversationId = null,
                isConversationMuted = false,
                lastMessageSenderId = "bob",
                lastMessageAtMs = 20_000L,
                previousSeenMs = 10_000L
            )
        )
        // Conversation muted
        assertFalse(
            DiscreetNotificationDecision.shouldNotify(
                isBaselineLoaded = true,
                currentUserId = "alice",
                notificationsEnabled = true,
                conversationId = "dm_alice_bob",
                activeConversationId = null,
                isConversationMuted = true,
                lastMessageSenderId = "bob",
                lastMessageAtMs = 20_000L,
                previousSeenMs = 10_000L
            )
        )
        // User is actively viewing that exact conversation
        assertFalse(
            DiscreetNotificationDecision.shouldNotify(
                isBaselineLoaded = true,
                currentUserId = "alice",
                notificationsEnabled = true,
                conversationId = "dm_alice_bob",
                activeConversationId = "dm_alice_bob",
                isConversationMuted = false,
                lastMessageSenderId = "bob",
                lastMessageAtMs = 20_000L,
                previousSeenMs = 10_000L
            )
        )
    }
}
