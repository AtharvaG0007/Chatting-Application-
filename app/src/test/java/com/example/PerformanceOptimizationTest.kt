package com.example

import com.example.core.media.ImageCompressionHelper
import com.example.data.model.ChatMessage
import com.example.data.model.ChatPref
import com.example.data.model.Conversation
import com.example.data.model.PublicProfile
import com.example.data.repository.ChatPrefsDiffHelper
import com.example.data.repository.ChatRepository
import com.example.data.repository.RefCountedStreamTracker
import com.example.feature.chats.DiscoveryQueryHelper
import com.example.feature.conversation.ChatScrollLogic
import com.example.feature.conversation.ScrollAction
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceOptimizationTest {

    // --- RefCountedStreamTracker ---

    @Test
    fun refCountedTrackerStartsOnFirstAcquireAndStopsOnLastRelease() {
        val tracker = RefCountedStreamTracker()

        assertTrue(tracker.acquire("conversations:u1"))
        assertFalse(tracker.acquire("conversations:u1"))
        assertFalse(tracker.acquire("conversations:u1"))
        assertEquals(3, tracker.count("conversations:u1"))

        assertFalse(tracker.release("conversations:u1"))
        assertFalse(tracker.release("conversations:u1"))
        assertEquals(1, tracker.count("conversations:u1"))

        assertTrue(tracker.release("conversations:u1"))
        assertEquals(0, tracker.count("conversations:u1"))
        assertFalse(tracker.release("conversations:u1"))
    }

    @Test
    fun refCountedTrackerIsolatesKeysAndClearsAll() {
        val tracker = RefCountedStreamTracker()

        assertTrue(tracker.acquire("conversations:u1"))
        assertTrue(tracker.acquire("chat_prefs:u1"))
        assertTrue(tracker.acquire("conversations:u2"))
        assertEquals(setOf("conversations:u1", "chat_prefs:u1", "conversations:u2"), tracker.activeKeys())

        tracker.clear()
        assertTrue(tracker.activeKeys().isEmpty())
        assertTrue(tracker.acquire("conversations:u1"))
    }

    // --- ChatPrefsDiffHelper ---

    @Test
    fun chatPrefsDiffHelperIgnoresMuteFlagChangeForUnrelatedFieldUpdates() {
        val prefs = mutableMapOf<String, ChatPref>()
        val muted = mutableSetOf<String>()

        val initial = ChatPrefsDiffHelper.applyChanges(
            prefs,
            muted,
            listOf(
                ChatPrefsDiffHelper.PrefChange(
                    id = "c1",
                    pref = ChatPref(id = "c1", conversationId = "c1", muted = false, pinned = false, unreadCount = 1L)
                )
            )
        )
        assertTrue(initial.prefsChanged)
        assertFalse(initial.mutedChanged)
        assertTrue(muted.isEmpty())

        // Unrelated field update (pinned + unreadCount) should NOT trigger mutedChanged.
        val unrelated = ChatPrefsDiffHelper.applyChanges(
            prefs,
            muted,
            listOf(
                ChatPrefsDiffHelper.PrefChange(
                    id = "c1",
                    pref = ChatPref(id = "c1", conversationId = "c1", muted = false, pinned = true, unreadCount = 4L)
                )
            )
        )
        assertTrue(unrelated.prefsChanged)
        assertFalse(unrelated.mutedChanged)
        assertEquals(true, unrelated.prefsMap["c1"]?.pinned)
        assertEquals(4L, unrelated.prefsMap["c1"]?.unreadCount)

        // Identical update should be a no-op.
        val noop = ChatPrefsDiffHelper.applyChanges(
            prefs,
            muted,
            listOf(
                ChatPrefsDiffHelper.PrefChange(
                    id = "c1",
                    pref = ChatPref(id = "c1", conversationId = "c1", muted = false, pinned = true, unreadCount = 4L)
                )
            )
        )
        assertFalse(noop.prefsChanged)
        assertFalse(noop.mutedChanged)
    }

    @Test
    fun chatPrefsDiffHelperTracksMuteUnmuteAndRemovalIncrementally() {
        val prefs = mutableMapOf<String, ChatPref>()
        val muted = mutableSetOf<String>()

        val muteRes = ChatPrefsDiffHelper.applyChanges(
            prefs,
            muted,
            listOf(
                ChatPrefsDiffHelper.PrefChange(id = "c1", pref = ChatPref(id = "c1", conversationId = "c1", muted = true)),
                ChatPrefsDiffHelper.PrefChange(id = "c2", pref = ChatPref(id = "c2", conversationId = "c2", muted = false))
            )
        )
        assertTrue(muteRes.prefsChanged)
        assertTrue(muteRes.mutedChanged)
        assertEquals(setOf("c1"), muteRes.mutedIds)

        val unmuteRes = ChatPrefsDiffHelper.applyChanges(
            prefs,
            muted,
            listOf(ChatPrefsDiffHelper.PrefChange(id = "c1", pref = ChatPref(id = "c1", conversationId = "c1", muted = false)))
        )
        assertTrue(unmuteRes.mutedChanged)
        assertTrue(unmuteRes.mutedIds.isEmpty())

        // Re-mute then remove doc.
        ChatPrefsDiffHelper.applyChanges(
            prefs,
            muted,
            listOf(ChatPrefsDiffHelper.PrefChange(id = "c1", pref = ChatPref(id = "c1", conversationId = "c1", muted = true)))
        )
        val removed = ChatPrefsDiffHelper.applyChanges(
            prefs,
            muted,
            listOf(ChatPrefsDiffHelper.PrefChange(id = "c1", pref = null, isRemoved = true))
        )
        assertTrue(removed.prefsChanged)
        assertTrue(removed.mutedChanged)
        assertFalse(removed.prefsMap.containsKey("c1"))
        assertTrue(removed.mutedIds.isEmpty())
    }

    // --- DiscoveryQueryHelper ---

    @Test
    fun discoveryCacheTtlHonorsBoundary() {
        val t0 = 1_000_000L
        assertFalse(DiscoveryQueryHelper.isCacheFresh(lastFetchedAtMs = 0L, nowMs = t0))
        assertTrue(DiscoveryQueryHelper.isCacheFresh(lastFetchedAtMs = t0, nowMs = t0 + 30_000L))
        assertTrue(DiscoveryQueryHelper.isCacheFresh(lastFetchedAtMs = t0, nowMs = t0 + DiscoveryQueryHelper.CACHE_TTL_MS))
        assertFalse(DiscoveryQueryHelper.isCacheFresh(lastFetchedAtMs = t0, nowMs = t0 + DiscoveryQueryHelper.CACHE_TTL_MS + 1L))
        assertFalse(DiscoveryQueryHelper.isCacheFresh(lastFetchedAtMs = t0 + 100L, nowMs = t0))
    }

    @Test
    fun discoveryFilterExcludesSelfAndBlockedAndMatchesPrefixAtHandle() {
        val profiles = listOf(
            PublicProfile(id = "me", userId = "me", username = "alice", displayName = "Alice Me"),
            PublicProfile(id = "b1", userId = "b1", username = "alex_blk", displayName = "Alex Blocked"),
            PublicProfile(id = "u2", userId = "u2", username = "maya_v", displayName = "Maya Verma"),
            PublicProfile(id = "u3", userId = "u3", username = "rohan_k", displayName = "Rohan Kapoor")
        )

        val all = DiscoveryQueryHelper.filterProfiles(profiles, "me", setOf("b1"), "")
        assertEquals(listOf("u2", "u3"), all.map { it.userId })

        val byHandle = DiscoveryQueryHelper.filterProfiles(profiles, "me", setOf("b1"), " @MAYA ")
        assertEquals(listOf("u2"), byHandle.map { it.userId })

        val byName = DiscoveryQueryHelper.filterProfiles(profiles, "me", setOf("b1"), "kapoor")
        assertEquals(listOf("u3"), byName.map { it.userId })
    }

    // --- ChatRepository.mergeConversationPages ---

    @Test
    fun mergeConversationPagesDeduplicatesPrefersLiveAndSortsDescending() {
        val live = listOf(
            Conversation(id = "c2", title = "Live Title", lastMessageAt = Timestamp(200, 0)),
            Conversation(id = "c3", title = "Newest", lastMessageAt = Timestamp(300, 0))
        )
        val older = listOf(
            Conversation(id = "c2", title = "Stale Title", lastMessageAt = Timestamp(150, 0)),
            Conversation(id = "c1", title = "Oldest", lastMessageAt = Timestamp(100, 0))
        )

        val merged = ChatRepository.mergeConversationPages(live, older)
        assertEquals(listOf("c3", "c2", "c1"), merged.map { it.id })
        assertEquals("Live Title", merged.first { it.id == "c2" }.title)
    }

    // --- ChatScrollLogic ---

    @Test
    fun chatScrollLogicPreservesPositionOnPrependAndShowsPillWhenScrolledUp() {
        val base = listOf(
            ChatMessage(id = "m2", senderId = "other", createdAt = Timestamp(20, 0)),
            ChatMessage(id = "m3", senderId = "other", createdAt = Timestamp(30, 0))
        )
        val baseSnap = ChatScrollLogic.snapshotOf(base)

        // Initial load snaps to bottom.
        assertEquals(
            ScrollAction.SNAP_TO_BOTTOM,
            ChatScrollLogic.decide(
                hasInitialPositioned = false,
                previous = null,
                current = baseSnap,
                isNearBottom = false,
                currentUserId = "me",
                isSearchActive = false
            )
        )

        // Older message prepended does not jump.
        val prepended = listOf(ChatMessage(id = "m1", senderId = "other", createdAt = Timestamp(10, 0))) + base
        assertEquals(
            ScrollAction.NONE,
            ChatScrollLogic.decide(
                hasInitialPositioned = true,
                previous = baseSnap,
                current = ChatScrollLogic.snapshotOf(prepended),
                isNearBottom = false,
                currentUserId = "me",
                isSearchActive = false
            )
        )

        // Incoming message while scrolled up shows pill.
        val incoming = base + ChatMessage(id = "m4", senderId = "other", createdAt = Timestamp(40, 0))
        assertEquals(
            ScrollAction.SHOW_NEW_MESSAGE_PILL,
            ChatScrollLogic.decide(
                hasInitialPositioned = true,
                previous = baseSnap,
                current = ChatScrollLogic.snapshotOf(incoming),
                isNearBottom = false,
                currentUserId = "me",
                isSearchActive = false
            )
        )

        // Outgoing message animates to bottom even if scrolled up.
        val outgoing = base + ChatMessage(id = "m4", senderId = "me", createdAt = Timestamp(40, 0))
        assertEquals(
            ScrollAction.ANIMATE_TO_BOTTOM,
            ChatScrollLogic.decide(
                hasInitialPositioned = true,
                previous = baseSnap,
                current = ChatScrollLogic.snapshotOf(outgoing),
                isNearBottom = false,
                currentUserId = "me",
                isSearchActive = false
            )
        )
    }

    @Test
    fun chatScrollHelpersClearStalePrependAndGuardImeAnchor() {
        assertTrue(ChatScrollLogic.shouldClearPendingPrepend(wasLoading = true, isLoading = false, hasPendingAnchor = true))
        assertFalse(ChatScrollLogic.shouldClearPendingPrepend(wasLoading = true, isLoading = true, hasPendingAnchor = true))
        assertFalse(ChatScrollLogic.shouldClearPendingPrepend(wasLoading = false, isLoading = false, hasPendingAnchor = true))
        assertFalse(ChatScrollLogic.shouldClearPendingPrepend(wasLoading = true, isLoading = false, hasPendingAnchor = false))

        assertTrue(
            ChatScrollLogic.shouldAnchorOnImeOpen(
                previousImeBottomPx = 0,
                currentImeBottomPx = 700,
                hasInitialPositioned = true,
                isNearBottom = true,
                isSearchActive = false,
                totalListItems = 20
            )
        )
        // Do NOT yank user reading older messages when keyboard opens.
        assertFalse(
            ChatScrollLogic.shouldAnchorOnImeOpen(
                previousImeBottomPx = 0,
                currentImeBottomPx = 700,
                hasInitialPositioned = true,
                isNearBottom = false,
                isSearchActive = false,
                totalListItems = 20
            )
        )
        // Do NOT scroll when keyboard closes.
        assertFalse(
            ChatScrollLogic.shouldAnchorOnImeOpen(
                previousImeBottomPx = 700,
                currentImeBottomPx = 0,
                hasInitialPositioned = true,
                isNearBottom = true,
                isSearchActive = false,
                totalListItems = 20
            )
        )
    }

    // --- ImageCompressionHelper.computeInSampleSize ---

    @Test
    fun computeInSampleSizeReturnsPowersOfTwoSafely() {
        assertEquals(1, ImageCompressionHelper.computeInSampleSize(0, 0, 512))
        assertEquals(1, ImageCompressionHelper.computeInSampleSize(400, 300, 512))
        assertEquals(1, ImageCompressionHelper.computeInSampleSize(1024, 800, 512))
        assertEquals(2, ImageCompressionHelper.computeInSampleSize(2048, 1536, 512))
        assertEquals(4, ImageCompressionHelper.computeInSampleSize(4000, 3000, 512))
        assertEquals(8, ImageCompressionHelper.computeInSampleSize(4000, 3000, 256))
    }
}
