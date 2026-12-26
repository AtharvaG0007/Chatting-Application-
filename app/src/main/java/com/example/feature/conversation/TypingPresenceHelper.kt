package com.example.feature.conversation

import com.example.data.model.TypingParticipant

/**
 * Lightweight, pure-Kotlin typing state rules shared between ChatRoomViewModel,
 * TypingPeekAvatars UI, and JVM unit tests.
 */
data class ActiveTyper(
    val userId: String,
    val displayName: String,
    val avatarConfig: String,
    val updatedAtMs: Long
)

data class TypingDisplayState(
    val visible: List<ActiveTyper> = emptyList(),
    val overflowCount: Int = 0
) {
    val isAnyoneTyping: Boolean get() = visible.isNotEmpty()
}

object TypingPresenceHelper {
    const val MAX_VISIBLE_TYPERS = 3
    const val HEARTBEAT_INTERVAL_MS = 1_800L
    const val INACTIVITY_TIMEOUT_MS = 2_800L
    const val STALE_AFTER_MS = 6_500L

    fun shouldSendHeartbeat(
        isCurrentlyMarkedTyping: Boolean,
        nowMs: Long,
        lastSentAtMs: Long
    ): Boolean {
        if (!isCurrentlyMarkedTyping) return true
        return (nowMs - lastSentAtMs) >= HEARTBEAT_INTERVAL_MS
    }

    fun resolveDisplayState(
        participants: List<TypingParticipant>,
        currentUserId: String,
        fallbackAvatarConfigs: Map<String, String> = emptyMap(),
        fallbackNames: Map<String, String> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): TypingDisplayState {
        val active = participants
            .asSequence()
            .filter { it.isTyping }
            .map { p ->
                val uid = p.userId.ifBlank { p.id }
                val updatedMs = p.updatedAt?.toDate()?.time ?: nowMs
                val resolvedConfig = p.avatarConfig.ifBlank { fallbackAvatarConfigs[uid].orEmpty() }
                val resolvedName = p.displayName.ifBlank { fallbackNames[uid].orEmpty() }.ifBlank { "Someone" }
                ActiveTyper(
                    userId = uid,
                    displayName = resolvedName,
                    avatarConfig = resolvedConfig,
                    updatedAtMs = updatedMs
                )
            }
            .filter { it.userId.isNotBlank() && it.userId != currentUserId }
            .filter { (nowMs - it.updatedAtMs) <= STALE_AFTER_MS }
            .sortedByDescending { it.updatedAtMs }
            .toList()

        if (active.isEmpty()) return TypingDisplayState()
        val visible = active.take(MAX_VISIBLE_TYPERS)
        val overflow = (active.size - visible.size).coerceAtLeast(0)
        return TypingDisplayState(visible = visible, overflowCount = overflow)
    }

    fun resolveDisplayStateFromRaw(
        entries: List<ActiveTyper>,
        currentUserId: String,
        nowMs: Long
    ): TypingDisplayState {
        val active = entries
            .filter { it.userId.isNotBlank() && it.userId != currentUserId }
            .filter { (nowMs - it.updatedAtMs) <= STALE_AFTER_MS }
            .sortedByDescending { it.updatedAtMs }
        val visible = active.take(MAX_VISIBLE_TYPERS)
        return TypingDisplayState(
            visible = visible,
            overflowCount = (active.size - visible.size).coerceAtLeast(0)
        )
    }
}
