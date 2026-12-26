package com.example.feature.chats

import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.MessageRequest

sealed interface DirectChatGateResult {
    data class OpenExisting(val conversationId: String) : DirectChatGateResult
    data class OpenAccepted(val acceptedRequestId: String) : DirectChatGateResult
    data object Blocked : DirectChatGateResult
    data class PendingIncoming(val request: MessageRequest) : DirectChatGateResult
    data class PendingOutgoing(val request: MessageRequest) : DirectChatGateResult
    data class CooldownActive(val remainingMs: Long) : DirectChatGateResult
    data object NeedsMessageRequest : DirectChatGateResult
}

/**
 * Pure, deterministic policy for Nova Chat's Message Request System.
 * Server-side authorization is enforced by `firestore.rules`; this helper keeps
 * client UX, deterministic IDs, and cooldown checks consistent and unit-testable.
 */
object MessageRequestPolicy {
    const val MIN_INTRO_LENGTH = 1
    const val MAX_INTRO_LENGTH = 300
    const val DEFAULT_DECLINE_COOLDOWN_MS = 24L * 60L * 60L * 1000L

    fun messageRequestId(uidA: String, uidB: String): String {
        val sorted = listOf(uidA.trim(), uidB.trim()).sorted()
        return "mr_${sorted[0]}_${sorted[1]}"
    }

    fun directConversationId(uidA: String, uidB: String): String {
        val sorted = listOf(uidA.trim(), uidB.trim()).sorted()
        return "dm_${sorted[0]}_${sorted[1]}"
    }

    fun normalizeIntroMessage(raw: String): String? {
        val trimmed = raw.trim().replace(Regex("\\s+"), " ")
        if (trimmed.length < MIN_INTRO_LENGTH) return null
        return trimmed.take(MAX_INTRO_LENGTH)
    }

    fun isCooldownActive(cooldownUntilMs: Long?, nowMs: Long = System.currentTimeMillis()): Boolean {
        return cooldownUntilMs != null && cooldownUntilMs > nowMs
    }

    fun remainingCooldownMs(cooldownUntilMs: Long?, nowMs: Long = System.currentTimeMillis()): Long {
        if (cooldownUntilMs == null) return 0L
        return (cooldownUntilMs - nowMs).coerceAtLeast(0L)
    }

    fun formatCooldownHint(remainingMs: Long): String {
        val totalMinutes = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours >= 1L && mins > 0L -> "${hours}h ${mins}m"
            hours >= 1L -> "${hours}h"
            else -> "${mins}m"
        }
    }

    fun evaluateDirectChatGate(
        currentUserId: String,
        targetUserId: String,
        conversations: List<Conversation>,
        friendRequests: List<FriendRequest>,
        messageRequests: List<MessageRequest>,
        blockedUids: Set<String>,
        nowMs: Long = System.currentTimeMillis()
    ): DirectChatGateResult {
        if (targetUserId == currentUserId) {
            return DirectChatGateResult.OpenExisting("notes_$currentUserId")
        }
        if (targetUserId in blockedUids) {
            return DirectChatGateResult.Blocked
        }

        val expectedDmId = directConversationId(currentUserId, targetUserId)
        val existingConv = conversations.firstOrNull { conv ->
            !conv.isGroup() && (
                conv.id == expectedDmId ||
                    (conv.memberUids.size == 2 &&
                        currentUserId in conv.memberUids &&
                        targetUserId in conv.memberUids)
                )
        }
        // Grandfathered existing accepted conversations remain directly accessible.
        if (existingConv != null) {
            return DirectChatGateResult.OpenExisting(existingConv.id)
        }

        val acceptedMessageReq = messageRequests.firstOrNull { req ->
            req.status == "accepted" &&
                currentUserId in req.participantUids &&
                targetUserId in req.participantUids
        }
        if (acceptedMessageReq != null) {
            return DirectChatGateResult.OpenAccepted(
                acceptedMessageReq.id.ifBlank { acceptedMessageReq.requestId }
            )
        }

        val acceptedFriendReq = friendRequests.firstOrNull { req ->
            req.status == "accepted" &&
                currentUserId in req.participantUids &&
                targetUserId in req.participantUids
        }
        if (acceptedFriendReq != null) {
            return DirectChatGateResult.OpenAccepted(acceptedFriendReq.id)
        }

        val existingMessageReq = messageRequests.firstOrNull { req ->
            currentUserId in req.participantUids && targetUserId in req.participantUids
        }
        if (existingMessageReq != null) {
            when (existingMessageReq.status) {
                "pending" -> {
                    return if (existingMessageReq.receiverId == currentUserId) {
                        DirectChatGateResult.PendingIncoming(existingMessageReq)
                    } else {
                        DirectChatGateResult.PendingOutgoing(existingMessageReq)
                    }
                }
                "declined" -> {
                    val cooldownMs = existingMessageReq.cooldownUntil?.toDate()?.time
                    if (isCooldownActive(cooldownMs, nowMs)) {
                        return DirectChatGateResult.CooldownActive(remainingCooldownMs(cooldownMs, nowMs))
                    }
                }
            }
        }

        return DirectChatGateResult.NeedsMessageRequest
    }
}
