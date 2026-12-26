package com.example

import com.example.data.model.ChatMessage
import com.example.data.model.PublicProfile
import com.example.data.repository.ChatRepository
import com.example.data.repository.GameRepository
import com.example.data.repository.ProfileCache
import com.example.data.repository.ProfileRepository
import com.example.data.repository.UpdatesRepository
import com.example.feature.conversation.ChatScrollLogic
import com.google.firebase.Timestamp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DbOptimizationLogicTest {

    @Before
    fun setUp() {
        ProfileCache.clear()
    }

    @After
    fun tearDown() {
        ProfileCache.clear()
    }

    @Test
    fun mergeMessagePages_deduplicatesPrefersLiveAndSortsChronologically() {
        val m1 = ChatMessage(id = "m1", body = "oldest", createdAt = Timestamp(100, 0))
        val m2Older = ChatMessage(id = "m2", body = "old body", createdAt = Timestamp(200, 0))
        val m2Live = ChatMessage(
            id = "m2",
            body = "edited live body",
            edited = true,
            readByUids = listOf("a", "b"),
            createdAt = Timestamp(200, 0)
        )
        val m3 = ChatMessage(id = "m3", body = "newest", createdAt = Timestamp(300, 0))

        val merged = ChatScrollLogic.mergeMessagePages(
            older = listOf(m1, m2Older),
            live = listOf(m3, m2Live) // intentionally out of order input
        )

        assertEquals(listOf("m1", "m2", "m3"), merged.map { it.id })
        assertEquals("edited live body", merged[1].body)
        assertTrue(merged[1].edited)
        assertEquals(listOf("a", "b"), merged[1].readByUids)
    }

    @Test
    fun profileCache_tracksHitsMissesAndClearsProperly() {
        val alice = PublicProfile(id = "u_alice", userId = "u_alice", displayName = "Alice")
        val bob = PublicProfile(id = "u_bob", userId = "u_bob", displayName = "Bob")

        ProfileCache.putAll(mapOf("u_alice" to alice))
        assertNotNull(ProfileCache.get("u_alice"))
        assertNull(ProfileCache.get("u_bob"))
        assertEquals(listOf("u_bob", "u_carol"), ProfileCache.missingUids(listOf("u_alice", "u_bob", "u_carol", "u_bob")))

        ProfileCache.put(bob)
        assertEquals(listOf("u_alice", "u_bob"), ProfileCache.getMany(listOf("u_alice", "u_bob", "u_missing")).keys.sorted())

        ProfileCache.clear()
        assertNull(ProfileCache.get("u_alice"))
        assertEquals(0, ProfileCache.snapshot().size)
    }

    @Test
    fun profileCache_evictsOldestBeyondBound() {
        repeat(205) { i ->
            ProfileCache.put(PublicProfile(id = "u_$i", userId = "u_$i", displayName = "User $i"))
        }
        assertEquals(200, ProfileCache.snapshot().size)
        assertNull(ProfileCache.get("u_0"))
        assertNotNull(ProfileCache.get("u_204"))
    }

    @Test
    fun repositoryQueryLimits_areBoundedWithinSafeBudgets() {
        assertEquals(40, ChatRepository.MESSAGE_PAGE_SIZE)
        assertEquals(60, ChatRepository.CONVERSATIONS_LIMIT)
        assertEquals(120, ChatRepository.CHAT_PREFS_LIMIT)
        assertEquals(100, ChatRepository.BOOKMARKS_LIMIT)
        assertEquals(60, ProfileRepository.DISCOVERABLE_PROFILES_LIMIT)
        assertEquals(60, ProfileRepository.FRIEND_REQUESTS_LIMIT)
        assertEquals(40, GameRepository.GAMES_LIMIT)
        assertEquals(40, UpdatesRepository.UPDATES_LIMIT)
    }
}
