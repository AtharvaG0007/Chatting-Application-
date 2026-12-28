package com.example.feature.chats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.ChatListSkeleton
import com.example.core.designsystem.EmptyStateCard
import com.example.core.designsystem.ErrorBanner
import com.example.core.designsystem.GlassSurface
import com.example.core.designsystem.GlassTextField
import com.example.core.designsystem.NovaFilterChip
import com.example.core.designsystem.PrimaryButton
import com.example.core.designsystem.RoundIconButton
import com.example.core.designsystem.SettingsRow
import com.example.core.designsystem.UnreadBadge
import com.example.core.designsystem.UserAvatar
import com.example.core.security.BiometricLockHelper
import com.example.data.model.ChatFilter
import com.example.data.model.ChatPref
import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.MessageRequest
import com.example.data.model.PublicProfile
import com.example.data.model.TimeFormatters
import com.example.data.model.UiState
import com.example.ui.theme.NovaTheme

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(
    currentUserId: String,
    uiState: UiState<ChatsUiSnapshot>,
    onSelectFilter: (ChatFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleShowArchived: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onOpenCamera: () -> Unit,
    onOpenNewChat: () -> Unit,
    onAcceptFriendRequest: (FriendRequest) -> Unit,
    onDeclineFriendRequest: (FriendRequest) -> Unit,
    onAcceptMessageRequest: (MessageRequest) -> Unit,
    onDeclineMessageRequest: (MessageRequest) -> Unit,
    onBlockMessageRequest: (MessageRequest) -> Unit,
    onReportMessageRequest: (MessageRequest, String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onToggleMute: (String, Boolean) -> Unit,
    onToggleWorkLabel: (String, Boolean) -> Unit,
    onToggleArchive: (String, Boolean) -> Unit,
    onToggleLock: (String, Boolean) -> Unit,
    onLoadMoreConversations: () -> Unit = {},
    contentBottomPadding: PaddingValues = PaddingValues(bottom = 110.dp)
) {
    val context = LocalContext.current
    var searchExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var optionsConversation by remember { mutableStateOf<Conversation?>(null) }
    var lockError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Header row matching Page 4: "Chats" + Search, Camera, More round 42dp glass buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if ((uiState as? UiState.Success)?.data?.showArchived == true) "Archived" else "Chats",
                style = MaterialTheme.typography.headlineMedium,
                color = NovaTheme.colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            RoundIconButton(
                icon = if (searchExpanded) Icons.Outlined.Close else Icons.Outlined.Search,
                contentDescription = "Search chats",
                onClick = {
                    searchExpanded = !searchExpanded
                    if (!searchExpanded) onSearchQueryChange("")
                },
                tag = "chats_search_button"
            )
            Spacer(modifier = Modifier.width(10.dp))
            RoundIconButton(
                icon = Icons.Outlined.CameraAlt,
                contentDescription = "Open camera",
                onClick = onOpenCamera,
                tag = "chats_camera_button"
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box {
                RoundIconButton(
                    icon = Icons.Outlined.MoreVert,
                    contentDescription = "More options",
                    onClick = { moreMenuExpanded = true },
                    tag = "chats_more_button"
                )
                DropdownMenu(
                    expanded = moreMenuExpanded,
                    onDismissRequest = { moreMenuExpanded = false },
                    containerColor = NovaTheme.colors.blackCard
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if ((uiState as? UiState.Success)?.data?.showArchived == true) {
                                    "Show active chats"
                                } else {
                                    "Archived chats"
                                },
                                color = NovaTheme.colors.textPrimary
                            )
                        },
                        onClick = {
                            moreMenuExpanded = false
                            onToggleShowArchived()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("New chat or group", color = NovaTheme.colors.textPrimary) },
                        onClick = {
                            moreMenuExpanded = false
                            onOpenNewChat()
                        }
                    )
                }
            }
        }

        // Inline glass search field
        AnimatedVisibility(visible = searchExpanded) {
            val query = (uiState as? UiState.Success)?.data?.searchQuery ?: ""
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                cornerRadius = 24.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = NovaTheme.colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search conversations or messages",
                                style = MaterialTheme.typography.bodyMedium,
                                color = NovaTheme.colors.textMuted
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = NovaTheme.colors.textPrimary
                            ),
                            cursorBrush = SolidColor(NovaTheme.colors.accentOrange),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chats_search_input")
                        )
                    }
                }
            }
        }

        // Filter chips row matching Page 4: All, Favorites, Work, Groups (no stories strip!)
        val activeFilter = (uiState as? UiState.Success)?.data?.selectedFilter ?: ChatFilter.All
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ChatFilter.entries.forEach { filter ->
                NovaFilterChip(
                    label = filter.label,
                    selected = filter == activeFilter,
                    onClick = { onSelectFilter(filter) },
                    tag = "filter_chip_${filter.name.lowercase()}"
                )
            }
        }

        if (lockError != null) {
            ErrorBanner(message = lockError!!)
        }

        when (uiState) {
            is UiState.Loading -> {
                ChatListSkeleton()
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorBanner(message = uiState.message)
                }
            }
            is UiState.Success -> {
                val data = uiState.data
                val filteredConversations = remember(data) {
                    val query = data.searchQuery.trim().lowercase()
                    data.conversations
                        .filter { conv ->
                            val pref = data.chatPrefs[conv.id]
                            val isArchived = pref?.archived == true
                            if (data.showArchived != isArchived) return@filter false
                            val matchesChip = when (data.selectedFilter) {
                                ChatFilter.All -> true
                                ChatFilter.Favorites -> pref?.pinned == true
                                ChatFilter.Work -> pref?.workLabel == true
                                ChatFilter.Groups -> conv.isGroup()
                            }
                            if (!matchesChip) return@filter false
                            if (query.isBlank()) return@filter true
                            val title = conv.displayTitle(currentUserId, data.profilesById).lowercase()
                            title.contains(query) || conv.lastMessageText.lowercase().contains(query)
                        }
                        .sortedWith(
                            compareByDescending<Conversation> { data.chatPrefs[it.id]?.pinned == true }
                                .thenByDescending { it.lastMessageAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                        )
                }

                val incomingRequests = remember(data.friendRequests, currentUserId) {
                    data.friendRequests.filter { it.receiverId == currentUserId && it.status == "pending" }
                }

                val incomingMessageRequests = remember(data.messageRequests, currentUserId) {
                    data.messageRequests.filter { it.receiverId == currentUserId && it.status == "pending" }
                }

                if (filteredConversations.isEmpty() && incomingRequests.isEmpty() && incomingMessageRequests.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 110.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateCard(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            title = if (data.selectedFilter == ChatFilter.All) {
                                "No conversations yet"
                            } else {
                                "No ${data.selectedFilter.label.lowercase()} chats"
                            },
                            subtitle = "Add friends by username, send a message request, accept requests, or create a group.",
                            actionLabel = "Add friends & chat",
                            onAction = onOpenNewChat
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("chats_list"),
                        contentPadding = PaddingValues(
                            top = 6.dp,
                            bottom = contentBottomPadding.calculateBottomPadding()
                        )
                    ) {
                        if (incomingMessageRequests.isNotEmpty() && !data.showArchived) {
                            item(key = "message_requests_card", contentType = "message_requests") {
                                MessageRequestsCard(
                                    requests = incomingMessageRequests,
                                    profilesById = data.profilesById,
                                    onAccept = onAcceptMessageRequest,
                                    onDecline = onDeclineMessageRequest,
                                    onBlock = onBlockMessageRequest,
                                    onReport = onReportMessageRequest
                                )
                            }
                        }

                        if (incomingRequests.isNotEmpty() && !data.showArchived) {
                            item(key = "friend_requests_card", contentType = "friend_requests") {
                                FriendRequestsCard(
                                    requests = incomingRequests,
                                    profilesById = data.profilesById,
                                    onAccept = onAcceptFriendRequest,
                                    onDecline = onDeclineFriendRequest
                                )
                            }
                        }

                        if (filteredConversations.isEmpty()) {
                            item(key = "empty_chats_after_requests", contentType = "empty_state") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EmptyStateCard(
                                        icon = Icons.Outlined.ChatBubbleOutline,
                                        title = "Ready to chat",
                                        subtitle = "Accept a friend request above or tap + to find friends and start chatting.",
                                        actionLabel = "Find friends",
                                        onAction = onOpenNewChat
                                    )
                                }
                            }
                        } else {
                            items(
                                items = filteredConversations,
                                key = { it.id },
                                contentType = { "conversation" }
                            ) { conversation ->
                                val pref = data.chatPrefs[conversation.id]
                                val isLocked = conversation.id in data.lockedChatIds
                                val otherUid = conversation.otherMemberUid(currentUserId)
                                val otherProfile = otherUid?.let { data.profilesById[it] }
                                ConversationRowItem(
                                    currentUserId = currentUserId,
                                    conversation = conversation,
                                    pref = pref,
                                    isLocked = isLocked,
                                    profilesById = data.profilesById,
                                    otherOnline = !conversation.isGroup() && (otherProfile?.let {
                                        com.example.core.firebase.PresenceHelper.isCurrentlyOnline(
                                            onlineFlag = it.online,
                                            lastHeartbeatAtMs = it.lastHeartbeatAt?.toDate()?.time ?: 0L,
                                            lastSeenAtMs = it.lastSeenAt?.toDate()?.time ?: 0L
                                        )
                                    } == true),
                                    onClick = {
                                        lockError = null
                                        if (isLocked) {
                                            BiometricLockHelper.authenticate(
                                                context = context,
                                                title = "Unlock conversation",
                                                subtitle = "Authenticate to open ${conversation.displayTitle(currentUserId, data.profilesById)}",
                                                onSuccess = { onOpenConversation(conversation.id) },
                                                onFailure = { lockError = it }
                                            )
                                        } else {
                                            onOpenConversation(conversation.id)
                                        }
                                    },
                                    onLongClick = { optionsConversation = conversation }
                                )
                            }

                            if (data.hasMoreConversations && data.searchQuery.isBlank() && !data.showArchived) {
                                item(key = "load_older_conversations", contentType = "load_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (data.loadingOlderConversations) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    color = NovaTheme.colors.accentPeachLink,
                                                    strokeWidth = 2.dp
                                                )
                                                Text(
                                                    text = "Loading older chats...",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = NovaTheme.colors.textSecondary
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = data.loadMoreConversationsError ?: "Load older chats",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (data.loadMoreConversationsError != null) {
                                                    NovaTheme.colors.destructive
                                                } else {
                                                    NovaTheme.colors.accentPeachLink
                                                },
                                                modifier = Modifier
                                                    .testTag("load_older_conversations_button")
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(NovaTheme.colors.blackCard.copy(alpha = 0.72f))
                                                    .border(1.dp, NovaTheme.colors.glassBorder, RoundedCornerShape(14.dp))
                                                    .clickable(onClick = onLoadMoreConversations)
                                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Conversation actions bottom sheet
                optionsConversation?.let { conv ->
                    val pref = data.chatPrefs[conv.id]
                    val locked = conv.id in data.lockedChatIds
                    ModalBottomSheet(
                        onDismissRequest = { optionsConversation = null },
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                        containerColor = NovaTheme.colors.blackCard
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = conv.displayTitle(currentUserId, data.profilesById),
                                style = MaterialTheme.typography.titleMedium,
                                color = NovaTheme.colors.textPrimary,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                            SettingsRow(
                                icon = Icons.Outlined.PushPin,
                                title = if (pref?.pinned == true) "Remove from Favorites" else "Pin to Favorites",
                                onClick = {
                                    onTogglePin(conv.id, pref?.pinned == true)
                                    optionsConversation = null
                                }
                            )
                            SettingsRow(
                                icon = Icons.Outlined.WorkOutline,
                                title = if (pref?.workLabel == true) "Remove Work label" else "Label as Work",
                                onClick = {
                                    onToggleWorkLabel(conv.id, pref?.workLabel == true)
                                    optionsConversation = null
                                }
                            )
                            SettingsRow(
                                icon = Icons.Outlined.NotificationsOff,
                                title = if (pref?.muted == true) "Unmute notifications" else "Mute notifications",
                                onClick = {
                                    onToggleMute(conv.id, pref?.muted == true)
                                    optionsConversation = null
                                }
                            )
                            SettingsRow(
                                icon = Icons.Outlined.Lock,
                                title = if (locked) "Unlock chat" else "Lock chat",
                                onClick = {
                                    onToggleLock(conv.id, !locked)
                                    optionsConversation = null
                                }
                            )
                            SettingsRow(
                                icon = Icons.Outlined.Archive,
                                title = if (pref?.archived == true) "Unarchive chat" else "Archive chat",
                                onClick = {
                                    onToggleArchive(conv.id, pref?.archived == true)
                                    optionsConversation = null
                                }
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRowItem(
    currentUserId: String,
    conversation: Conversation,
    pref: ChatPref?,
    isLocked: Boolean,
    profilesById: Map<String, PublicProfile>,
    otherOnline: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val title = conversation.displayTitle(currentUserId, profilesById)
    val gradient = conversation.displayGradient(currentUserId, profilesById)
    val avatarData = conversation.displayAvatarData(currentUserId, profilesById)

    val isTypingActive = conversation.typingUid.isNotBlank() &&
        conversation.typingUid != currentUserId &&
        conversation.typingUpdatedAt != null &&
        (System.currentTimeMillis() - conversation.typingUpdatedAt.toDate().time) <=
        com.example.feature.conversation.TypingPresenceHelper.STALE_AFTER_MS

    val previewText = when {
        isLocked -> "Locked conversation"
        isTypingActive -> {
            if (conversation.isGroup()) "${conversation.typingName} is typing..." else "Typing..."
        }
        conversation.lastMessageText.isBlank() -> "Tap to send a message"
        conversation.lastMessageSenderId == currentUserId -> "You: ${conversation.lastMessageText}"
        conversation.isGroup() && conversation.lastMessageSenderName.isNotBlank() ->
            "${conversation.lastMessageSenderName.substringBefore(" ")}: ${conversation.lastMessageText}"
        else -> conversation.lastMessageText
    }

    val relativeTimeLabel = remember(conversation.lastMessageAt, conversation.createdAt) {
        TimeFormatters.relativeTime(conversation.lastMessageAt ?: conversation.createdAt)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("conversation_row_${conversation.id}")
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UserAvatar(
            name = title,
            gradientKey = gradient,
            avatarData = avatarData,
            size = 52.dp,
            showOnlineDot = true,
            online = otherOnline
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = NovaTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (pref?.pinned == true) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Outlined.PushPin,
                        contentDescription = "Pinned",
                        tint = NovaTheme.colors.accentPeachLink,
                        modifier = Modifier.size(13.dp)
                    )
                }
                if (pref?.muted == true) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.Outlined.NotificationsOff,
                        contentDescription = "Muted",
                        tint = NovaTheme.colors.textMuted,
                        modifier = Modifier.size(13.dp)
                    )
                }
                if (isLocked) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "Locked",
                        tint = NovaTheme.colors.accentOrange,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = previewText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isTypingActive) {
                    NovaTheme.colors.accentOrange
                } else {
                    NovaTheme.colors.textSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = relativeTimeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = NovaTheme.colors.textMuted
            )
            val unread = (pref?.unreadCount ?: 0L).toInt()
            if (unread > 0) {
                UnreadBadge(count = unread)
            }
        }
    }
}

@Composable
private fun FriendRequestsCard(
    requests: List<FriendRequest>,
    profilesById: Map<String, PublicProfile>,
    onAccept: (FriendRequest) -> Unit,
    onDecline: (FriendRequest) -> Unit
) {
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .testTag("friend_requests_card"),
        cornerRadius = 22.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.PersonAdd,
                    contentDescription = null,
                    tint = NovaTheme.colors.accentOrange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Friend requests (${requests.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = NovaTheme.colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            requests.forEach { request ->
                val senderProfile = profilesById[request.senderId]
                val displayName = senderProfile?.displayName?.ifBlank { null }
                    ?: request.senderName.ifBlank { "Nova User" }
                val username = senderProfile?.username?.ifBlank { null }
                    ?: request.senderUsername.ifBlank { "user" }
                val gradient = senderProfile?.avatarGradient?.ifBlank { null }
                    ?: request.senderGradient.ifBlank { "caramel" }
                val avatarData = senderProfile?.avatarData.orEmpty()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UserAvatar(
                        name = displayName,
                        gradientKey = gradient,
                        avatarData = avatarData,
                        size = 42.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = NovaTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "@$username wants to connect",
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaTheme.colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(NovaTheme.colors.accentOrange)
                            .testTag("accept_friend_${request.id}")
                            .clickable { onAccept(request) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Accept",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(NovaTheme.colors.glassFill)
                            .border(1.dp, NovaTheme.colors.glassBorder, CircleShape)
                            .testTag("decline_friend_${request.id}")
                            .clickable { onDecline(request) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Decline request",
                            tint = NovaTheme.colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatBottomSheet(
    currentUserId: String,
    myProfile: PublicProfile?,
    conversations: List<Conversation>,
    discoveryState: UiState<List<PublicProfile>>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onRetryDiscovery: () -> Unit,
    friendRequests: List<FriendRequest>,
    messageRequests: List<MessageRequest>,
    blockedUids: Set<String>,
    onStartDirectChat: (PublicProfile, onNeedsMessageRequest: (PublicProfile) -> Unit) -> Unit,
    onSendMessageRequest: (PublicProfile, String) -> Unit,
    onCancelMessageRequest: (String) -> Unit,
    onAcceptMessageRequest: (MessageRequest) -> Unit,
    onSendFriendRequest: (PublicProfile) -> Unit,
    onAcceptFriendRequest: (FriendRequest) -> Unit,
    onCancelFriendRequest: (String) -> Unit,
    onCreateGroup: (title: String, description: String, members: List<PublicProfile>) -> Unit,
    onDismiss: () -> Unit
) {
    var groupMode by remember { mutableStateOf(false) }
    var groupName by remember { mutableStateOf("") }
    var groupDescription by remember { mutableStateOf("") }
    var selectedMemberUids by remember { mutableStateOf(setOf<String>()) }
    var messageRequestTarget by remember { mutableStateOf<PublicProfile?>(null) }

    val requestByOtherUid = remember(friendRequests, currentUserId) {
        friendRequests.associateBy { req ->
            if (req.senderId == currentUserId) req.receiverId else req.senderId
        }
    }

    val messageReqByOtherUid = remember(messageRequests, currentUserId) {
        messageRequests.associateBy { req ->
            if (req.senderId == currentUserId) req.receiverId else req.senderId
        }
    }

    val discoverableProfiles = (discoveryState as? UiState.Success)?.data.orEmpty()
    val availableUsers = remember(discoverableProfiles, currentUserId, blockedUids) {
        discoverableProfiles.filter {
            val uid = it.userId.ifBlank { it.id }
            uid != currentUserId && uid !in blockedUids
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = NovaTheme.colors.blackCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (groupMode) "New group" else "Add friends & chat",
                    style = MaterialTheme.typography.titleLarge,
                    color = NovaTheme.colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (groupMode) {
                    Text(
                        text = "Direct",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.accentPeachLink,
                        modifier = Modifier
                            .clickable { groupMode = false }
                            .padding(8.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))

            if (groupMode) {
                GlassTextField(
                    label = "Group name",
                    value = groupName,
                    onValueChange = { groupName = it.take(80) },
                    placeholder = "Visit Denpasar",
                    tag = "new_group_name_input"
                )
                Spacer(modifier = Modifier.height(10.dp))
                GlassTextField(
                    label = "Description (optional)",
                    value = groupDescription,
                    onValueChange = { groupDescription = it.take(240) },
                    placeholder = "Weekend trip planning",
                    tag = "new_group_desc_input"
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Select members (${selectedMemberUids.size} selected)",
                    style = MaterialTheme.typography.labelMedium,
                    color = NovaTheme.colors.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
            } else {
                // Quick actions: New Group + Personal Saved Notes
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassSurface(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_group_entry")
                            .clickable { groupMode = true },
                        cornerRadius = 16.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GroupAdd,
                                contentDescription = null,
                                tint = NovaTheme.colors.accentPeachLink,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "New group",
                                style = MaterialTheme.typography.titleSmall,
                                color = NovaTheme.colors.textPrimary
                            )
                        }
                    }

                    if (myProfile != null) {
                        GlassSurface(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("saved_notes_entry")
                                .clickable {
                                    onStartDirectChat(myProfile) {}
                                    onDismiss()
                                },
                            cornerRadius = 16.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkBorder,
                                    contentDescription = null,
                                    tint = NovaTheme.colors.accentOrange,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Saved notes",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NovaTheme.colors.textPrimary
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            GlassTextField(
                label = "Find by username or name",
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = "@username or display name",
                tag = "new_chat_search_input"
            )
            Spacer(modifier = Modifier.height(12.dp))

            when (discoveryState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                color = NovaTheme.colors.accentOrange,
                                strokeWidth = 2.5.dp
                            )
                            Text(
                                text = "Finding people...",
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaTheme.colors.textMuted
                            )
                        }
                    }
                }
                is UiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ErrorBanner(
                            message = discoveryState.message,
                            onRetry = onRetryDiscovery
                        )
                    }
                }
                is UiState.Success -> if (availableUsers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchQuery.isBlank()) {
                                "Other registered users will appear here once they sign in. You can also start Saved notes or create a group right now."
                            } else {
                                "No matching users found for \"$searchQuery\"."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTheme.colors.textMuted
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    ) {
                        items(
                            items = availableUsers,
                            key = { it.userId.ifBlank { it.id } },
                            contentType = { "discoverable_user" }
                        ) { user ->
                        val otherUid = user.userId.ifBlank { user.id }
                        val selected = otherUid in selectedMemberUids
                        val rel = requestByOtherUid[otherUid]
                        val msgReq = messageReqByOtherUid[otherUid]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    if (groupMode) {
                                        selectedMemberUids = if (selected) {
                                            selectedMemberUids - otherUid
                                        } else {
                                            selectedMemberUids + otherUid
                                        }
                                    } else {
                                        onStartDirectChat(user) { target ->
                                            messageRequestTarget = target
                                        }
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(
                                name = user.displayName,
                                gradientKey = user.avatarGradient,
                                avatarData = user.avatarData,
                                size = 44.dp,
                                showOnlineDot = true,
                                online = com.example.core.firebase.PresenceHelper.isCurrentlyOnline(
                                    onlineFlag = user.online,
                                    lastHeartbeatAtMs = user.lastHeartbeatAt?.toDate()?.time ?: 0L,
                                    lastSeenAtMs = user.lastSeenAt?.toDate()?.time ?: 0L
                                )
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NovaTheme.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        rel?.status == "accepted" -> "@${user.username} • Friends"
                                        msgReq?.status == "accepted" -> "@${user.username} • Accepted"
                                        msgReq?.status == "pending" && msgReq.receiverId == currentUserId -> "@${user.username} • Message request"
                                        msgReq?.status == "pending" && msgReq.senderId == currentUserId -> "@${user.username} • Request sent"
                                        rel?.status == "pending" && rel.receiverId == currentUserId -> "@${user.username} • Sent request"
                                        rel?.status == "pending" && rel.senderId == currentUserId -> "@${user.username} • Pending"
                                        else -> "@${user.username}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NovaTheme.colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (groupMode) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) NovaTheme.colors.accentOrange else NovaTheme.colors.glassFill
                                        )
                                        .border(1.dp, NovaTheme.colors.glassBorderStrong, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    when {
                                        rel?.status == "accepted" || msgReq?.status == "accepted" -> {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(NovaTheme.colors.accentOrange)
                                                    .testTag("chat_friend_$otherUid")
                                                    .clickable {
                                                        onStartDirectChat(user) { target ->
                                                            messageRequestTarget = target
                                                        }
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = "Chat",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                            }
                                        }
                                        msgReq?.status == "pending" && msgReq.receiverId == currentUserId -> {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(NovaTheme.colors.accentOrange)
                                                    .testTag("accept_msg_user_$otherUid")
                                                    .clickable {
                                                        onAcceptMessageRequest(msgReq)
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = "Accept",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                            }
                                        }
                                        msgReq?.status == "pending" && msgReq.senderId == currentUserId -> {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(NovaTheme.colors.glassFill)
                                                    .border(1.dp, NovaTheme.colors.glassBorderStrong, RoundedCornerShape(50))
                                                    .testTag("cancel_msg_request_$otherUid")
                                                    .clickable { onCancelMessageRequest(msgReq.id.ifBlank { msgReq.requestId }) }
                                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                                            ) {
                                                Text(
                                                    text = "Requested",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NovaTheme.colors.accentPeachLink
                                                )
                                            }
                                        }
                                        rel?.status == "pending" && rel.receiverId == currentUserId -> {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(NovaTheme.colors.accentOrange)
                                                    .testTag("accept_user_$otherUid")
                                                    .clickable {
                                                        onAcceptFriendRequest(rel)
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = "Accept",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                            }
                                        }
                                        rel?.status == "pending" && rel.senderId == currentUserId -> {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(NovaTheme.colors.glassFill)
                                                    .border(1.dp, NovaTheme.colors.glassBorderStrong, RoundedCornerShape(50))
                                                    .testTag("cancel_request_$otherUid")
                                                    .clickable { onCancelFriendRequest(rel.id) }
                                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                                            ) {
                                                Text(
                                                    text = "Requested",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NovaTheme.colors.accentPeachLink
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(NovaTheme.colors.accentOrange.copy(alpha = 0.2f))
                                                    .testTag("message_user_$otherUid")
                                                    .clickable {
                                                        onStartDirectChat(user) { target ->
                                                            messageRequestTarget = target
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                                    contentDescription = "Send message request",
                                                    tint = NovaTheme.colors.accentOrange,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        else -> {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(NovaTheme.colors.accentOrange)
                                                    .testTag("add_friend_$otherUid")
                                                    .clickable { onSendFriendRequest(user) }
                                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.PersonAdd,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = "Add",
                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.onPrimary
                                                    )
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(NovaTheme.colors.glassFill)
                                                    .border(1.dp, NovaTheme.colors.glassBorder, CircleShape)
                                                    .testTag("message_user_$otherUid")
                                                    .clickable {
                                                        onStartDirectChat(user) { target ->
                                                            messageRequestTarget = target
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                                    contentDescription = "Send message request",
                                                    tint = NovaTheme.colors.textPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

            if (groupMode) {
                Spacer(modifier = Modifier.height(14.dp))
                PrimaryButton(
                    text = "Create group",
                    enabled = groupName.isNotBlank(),
                    onClick = {
                        val chosen = discoverableProfiles.filter {
                            it.userId.ifBlank { it.id } in selectedMemberUids
                        }
                        onCreateGroup(groupName.trim(), groupDescription.trim(), chosen)
                        onDismiss()
                    },
                    tag = "create_group_confirm_button"
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    messageRequestTarget?.let { target ->
        MessageRequestComposerDialog(
            targetProfile = target,
            onSend = { intro ->
                messageRequestTarget = null
                onSendMessageRequest(target, intro)
            },
            onDismiss = { messageRequestTarget = null }
        )
    }
}
