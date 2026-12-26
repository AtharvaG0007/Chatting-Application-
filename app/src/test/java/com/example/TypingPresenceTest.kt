package com.example

import com.example.data.model.TypingParticipant
import com.example.feature.conversation.ActiveTyper
import com.example.feature.conversation.TypingPresenceHelper
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class TypingPresenceTest {

    @Test
    fun shouldSendHeartbeat_sendsImmediatelyWhenNotTypingAndThrottlesUntilInterval() {
        assertTrue(
            TypingPresenceHelper.shouldSendHeartbeat(
                isCurrentlyMarkedTyping = false,
                nowMs = 1_000L,
                lastSentAtMs = 950L
            )
        )
        assertFalse(
            TypingPresenceHelper.shouldSendHeartbeat(
                isCurrentlyMarkedTyping = true,
                nowMs = 2_000L,
                lastSentAtMs = 1_000L
            )
        )
        assertFalse(
            TypingPresenceHelper.shouldSendHeartbeat(
                isCurrentlyMarkedTyping = true,
                nowMs = 1_000L + TypingPresenceHelper.HEARTBEAT_INTERVAL_MS - 1L,
                lastSentAtMs = 1_000L
            )
        )
        assertTrue(
            TypingPresenceHelper.shouldSendHeartbeat(
                isCurrentlyMarkedTyping = true,
                nowMs = 1_000L + TypingPresenceHelper.HEARTBEAT_INTERVAL_MS,
                lastSentAtMs = 1_000L
            )
        )
    }

    @Test
    fun resolveDisplayState_excludesSelfAndStoppedAndStaleParticipants() {
        val nowMs = 100_000L
        val participants = listOf(
            TypingParticipant(
                id = "me",
                userId = "me",
                displayName = "Me",
                avatarConfig = "cfg_me",
                isTyping = true,
                updatedAt = Timestamp(Date(nowMs - 500L))
            ),
            TypingParticipant(
                id = "stopped",
                userId = "stopped",
                displayName = "Stopped",
                isTyping = false,
                updatedAt = Timestamp(Date(nowMs - 500L))
            ),
            TypingParticipant(
                id = "stale",
                userId = "stale",
                displayName = "Stale",
                isTyping = true,
                updatedAt = Timestamp(Date(nowMs - TypingPresenceHelper.STALE_AFTER_MS - 1L))
            ),
            TypingParticipant(
                id = "active",
                userId = "active",
                displayName = "",
                avatarConfig = "",
                isTyping = true,
                updatedAt = Timestamp(Date(nowMs - 1_000L))
            )
        )

        val state = TypingPresenceHelper.resolveDisplayState(
            participants = participants,
            currentUserId = "me",
            fallbackAvatarConfigs = mapOf("active" to "fallback_cfg"),
            fallbackNames = mapOf("active" to "Alex"),
            nowMs = nowMs
        )

        assertTrue(state.isAnyoneTyping)
        assertEquals(1, state.visible.size)
        assertEquals("active", state.visible.first().userId)
        assertEquals("Alex", state.visible.first().displayName)
        assertEquals("fallback_cfg", state.visible.first().avatarConfig)
        assertEquals(0, state.overflowCount)
    }

    @Test
    fun resolveDisplayState_defaultsMissingNameToSomeoneAndCapsAtThreeWithOverflow() {
        val nowMs = 50_000L
        val participants = (1..5).map { idx ->
            TypingParticipant(
                id = "u$idx",
                userId = "u$idx",
                displayName = if (idx == 5) "" else "User $idx",
                isTyping = true,
                updatedAt = Timestamp(Date(nowMs - (6 - idx) * 500L))
            )
        }

        val state = TypingPresenceHelper.resolveDisplayState(
            participants = participants,
            currentUserId = "me",
            nowMs = nowMs
        )

        assertEquals(TypingPresenceHelper.MAX_VISIBLE_TYPERS, state.visible.size)
        assertEquals(2, state.overflowCount)
        assertEquals(listOf("u5", "u4", "u3"), state.visible.map { it.userId })
        assertEquals("Someone", state.visible.first().displayName)
    }

    @Test
    fun resolveDisplayStateFromRaw_ordersMostRecentFirstAndFiltersStale() {
        val nowMs = 20_000L
        val entries = listOf(
            ActiveTyper("u1", "One", "", nowMs - 4_000L),
            ActiveTyper("u2", "Two", "", nowMs - 500L),
            ActiveTyper("me", "Me", "", nowMs - 100L),
            ActiveTyper("old", "Old", "", nowMs - TypingPresenceHelper.STALE_AFTER_MS - 10L),
            ActiveTyper("u3", "Three", "", nowMs - 1_500L),
            ActiveTyper("u4", "Four", "", nowMs - 2_500L)
        )

        val state = TypingPresenceHelper.resolveDisplayStateFromRaw(
            entries = entries,
            currentUserId = "me",
            nowMs = nowMs
        )

        assertEquals(listOf("u2", "u3", "u4"), state.visible.map { it.userId })
        assertEquals(1, state.overflowCount)
    }
}
