package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarGradient: String = "caramel",
    val avatarData: String = "",
    val avatarConfig: String = "",
    val online: Boolean = false,
    val discoverable: Boolean = true,
    @ServerTimestamp val lastHeartbeatAt: Timestamp? = null,
    val activeSessionId: String = "",
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PresenceSession(
    @DocumentId val id: String = "",
    val sessionId: String = "",
    val userId: String = "",
    val active: Boolean = false,
    val platform: String = "android",
    @ServerTimestamp val lastHeartbeatAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val notificationsEnabled: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatPref(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val archived: Boolean = false,
    val workLabel: Boolean = false,
    val wallpaperType: String = "default",
    val wallpaperValue: String = "",
    val wallpaperDim: Double = 0.38,
    val chatTheme: String = "",
    val mediaVisible: Boolean = true,
    val unreadCount: Long = 0L,
    @ServerTimestamp val lastReadAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BookmarkItem(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val messageId: String = "",
    val senderName: String = "",
    val previewText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val blockedUid: String = "",
    val blockedName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val type: String = "direct",
    val title: String = "",
    val description: String = "",
    val avatarGradient: String = "olive",
    val avatarData: String = "",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageSenderName: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val messageCount: Long = 0L,
    val mediaCount: Long = 0L,
    val typingUid: String = "",
    val typingName: String = "",
    @ServerTimestamp val typingUpdatedAt: Timestamp? = null,
    val pinnedMessageText: String = "",
    val disappearingHours: Long = 0L,
    val requestId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isGroup(): Boolean = type == "group"

    fun otherMemberUid(currentUid: String): String? =
        memberUids.firstOrNull { it != currentUid }

    fun displayTitle(currentUid: String, profilesById: Map<String, PublicProfile>): String {
        if (isGroup()) return title.ifBlank { "Group Chat" }
        val otherUid = otherMemberUid(currentUid)
        if (otherUid == null) return title.ifBlank { "Saved Notes" }
        return profilesById[otherUid]?.displayName
            ?: memberNames[otherUid]?.takeIf { it.isNotBlank() }
            ?: title.ifBlank { "Direct Chat" }
    }

    fun displayGradient(currentUid: String, profilesById: Map<String, PublicProfile>): String {
        if (isGroup()) return avatarGradient
        val otherUid = otherMemberUid(currentUid) ?: return avatarGradient
        return profilesById[otherUid]?.avatarGradient ?: avatarGradient
    }

    fun displayAvatarData(currentUid: String, profilesById: Map<String, PublicProfile>): String {
        if (isGroup()) return avatarData
        val otherUid = otherMemberUid(currentUid) ?: return avatarData
        return profilesById[otherUid]?.avatarData ?: ""
    }

    fun displayAvatarConfig(currentUid: String, profilesById: Map<String, PublicProfile>): String {
        if (isGroup()) return ""
        val otherUid = otherMemberUid(currentUid) ?: return ""
        return profilesById[otherUid]?.avatarConfig ?: ""
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderGradient: String = "caramel",
    val clientMessageId: String = "",
    val memberUids: List<String> = emptyList(),
    val body: String = "",
    val messageType: String = "text",
    val mediaItems: List<String> = emptyList(),
    val fileName: String = "",
    val replyToId: String = "",
    val replyToSender: String = "",
    val replyToPreview: String = "",
    val mentions: List<String> = emptyList(),
    val reactions: Map<String, List<String>> = emptyMap(),
    val reactionByUid: Map<String, String> = emptyMap(),
    val readByUids: List<String> = emptyList(),
    val deliveredToUids: List<String> = emptyList(),
    val viewOnceOpened: Boolean = false,
    val viewOnceOpenedBy: String = "",
    val voiceDurationSec: Long = 0L,
    val edited: Boolean = false,
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    /**
     * Combines self-keyed [reactionByUid] (primary, rule-enforced) with any legacy
     * [reactions] map from pre-migration messages so existing reactions remain visible.
     */
    fun effectiveReactions(): Map<String, List<String>> {
        if (reactionByUid.isEmpty()) return reactions
        val merged = LinkedHashMap<String, MutableList<String>>()
        reactions.forEach { (emoji, uids) ->
            merged.getOrPut(emoji) { mutableListOf() }.addAll(uids)
        }
        reactionByUid.forEach { (uid, emoji) ->
            if (emoji.isNotBlank()) {
                val list = merged.getOrPut(emoji) { mutableListOf() }
                if (uid !in list) list.add(uid)
            }
        }
        return merged.filterValues { it.isNotEmpty() }
    }
}

@Keep
@IgnoreExtraProperties
data class TypingParticipant(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val avatarConfig: String = "",
    val isTyping: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StatusUpdate(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorGradient: String = "caramel",
    val body: String = "",
    val imageData: String = "",
    val backgroundStyle: String = "mocha_dusk",
    val audienceUids: List<String> = emptyList(),
    val viewedByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderUsername: String = "",
    val senderGradient: String = "caramel",
    val receiverId: String = "",
    val receiverName: String = "",
    val receiverUsername: String = "",
    val receiverGradient: String = "slate",
    val participantUids: List<String> = emptyList(),
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MessageRequest(
    @DocumentId val id: String = "",
    val requestId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderUsername: String = "",
    val senderGradient: String = "caramel",
    val receiverId: String = "",
    val receiverName: String = "",
    val receiverUsername: String = "",
    val receiverGradient: String = "slate",
    val participantUids: List<String> = emptyList(),
    val introMessage: String = "",
    val status: String = "pending",
    val cooldownUntil: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class ChatFilter(val label: String) {
    All("All"),
    Favorites("Favorites"),
    Work("Work"),
    Groups("Groups")
}

enum class GameType(
    val key: String,
    val title: String,
    val tagline: String,
    val paceLabel: String,
    val badgeEmoji: String,
    val accentHex: Long
) {
    TugOfWar("tug_of_war", "Tug of War", "Rapid-tap rope duel", "20 sec", "🪢", 0xFF22D3EE),
    AvatarThrow("avatar_throw", "Avatar Throw", "Fling for max meters", "30 sec", "🚀", 0xFFFF8A4C),
    Chess("chess", "Chess", "Classic 8×8 strategy", "5 min", "♟️", 0xFFA78BFA),
    Checkers("checkers", "Checkers", "Jump & crown kings", "3 min", "🔴", 0xFFFB7185),
    ConnectFour("connect_four", "Connect 4", "Drop 4 in a row", "1 min", "🟡", 0xFFFBBF24),
    TicTacToe("tic_tac_toe", "Tic-Tac-Toe", "Fast neon best of 3", "20 sec", "❌", 0xFF60A5FA),
    RockPaperScissors("rps", "RPS Clash", "Secret pick showdown", "30 sec", "✌️", 0xFF34D399),
    ReactionDuel("reaction_duel", "Reaction Duel", "Tap fast on green", "15 sec", "⚡", 0xFFF472B6),
    MemoryMatch("memory_match", "Emoji Memory", "Flip & match pairs", "1 min", "🧠", 0xFF818CF8),
    PenaltyShootout("penalty_shootout", "Penalty Kick", "Score or dive save", "40 sec", "⚽", 0xFFA3E635);

    companion object {
        fun fromKey(key: String?): GameType =
            entries.firstOrNull { it.key == key } ?: TicTacToe
    }
}

@Keep
@IgnoreExtraProperties
data class GameMatch(
    @DocumentId val id: String = "",
    val gameType: String = GameType.TicTacToe.key,
    val status: String = "invited",
    val hostUid: String = "",
    val guestUid: String = "",
    val participantUids: List<String> = emptyList(),
    val hostName: String = "",
    val guestName: String = "",
    val hostAvatarConfig: String = "",
    val guestAvatarConfig: String = "",
    val hostGradient: String = "caramel",
    val guestGradient: String = "slate",
    val currentTurnUid: String = "",
    val winnerUid: String = "",
    val round: Long = 1L,
    val hostScore: Long = 0L,
    val guestScore: Long = 0L,
    val stateJson: String = "{}",
    val revision: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolveType(): GameType = GameType.fromKey(gameType)

    fun opponentName(myUid: String): String =
        if (myUid == hostUid) guestName.ifBlank { "Opponent" } else hostName.ifBlank { "Opponent" }

    fun opponentUid(myUid: String): String =
        if (myUid == hostUid) guestUid else hostUid

    fun opponentAvatarConfig(myUid: String): String =
        if (myUid == hostUid) guestAvatarConfig else hostAvatarConfig

    fun myAvatarConfig(myUid: String): String =
        if (myUid == hostUid) hostAvatarConfig else guestAvatarConfig
}

object TimeFormatters {
    fun relativeTime(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: return "now"
        val diffMs = (System.currentTimeMillis() - date.time).coerceAtLeast(0L)
        val mins = TimeUnit.MILLISECONDS.toMinutes(diffMs)
        val hours = TimeUnit.MILLISECONDS.toHours(diffMs)
        val days = TimeUnit.MILLISECONDS.toDays(diffMs)
        return when {
            mins < 1 -> "now"
            mins < 60 -> "$mins mins"
            hours < 24 -> "${hours}h"
            days < 7 -> "${days}d"
            else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
        }
    }

    fun activeAgo(
        online: Boolean,
        lastSeenAt: Timestamp?,
        lastHeartbeatAt: Timestamp? = null,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val state = com.example.core.firebase.PresenceHelper.evaluate(
            onlineFlag = online,
            lastHeartbeatAtMs = lastHeartbeatAt?.toDate()?.time ?: 0L,
            lastSeenAtMs = lastSeenAt?.toDate()?.time ?: 0L,
            nowMs = nowMs
        )
        return state.label
    }

    fun messageClock(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        return SimpleDateFormat("h:mma", Locale.getDefault()).format(date).uppercase(Locale.getDefault())
    }

    fun formatDuration(seconds: Long): String {
        val mins = seconds / 60
        val secs = seconds % 60
        return String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
    }
}
