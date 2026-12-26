package com.example.feature.chats

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.firebase.AppNotice
import com.example.core.firebase.friendlyUserMessage
import com.example.core.security.LocalPrefsStore
import com.example.data.model.BlockedUser
import com.example.data.model.BookmarkItem
import com.example.data.model.ChatFilter
import com.example.data.model.ChatPref
import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.MessageRequest
import com.example.data.model.PrivateUser
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.repository.ChatRepository
import com.example.data.repository.ProfileRepository
import com.example.feature.avatar.SnapAvatarConfig
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChatsUiSnapshot(
    val myProfile: PublicProfile? = null,
    val privateUser: PrivateUser? = null,
    val conversations: List<Conversation> = emptyList(),
    val chatPrefs: Map<String, ChatPref> = emptyMap(),
    val profilesById: Map<String, PublicProfile> = emptyMap(),
    val blockedUsers: List<BlockedUser> = emptyList(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val friendRequests: List<FriendRequest> = emptyList(),
    val messageRequests: List<MessageRequest> = emptyList(),
    val lockedChatIds: Set<String> = emptySet(),
    val selectedFilter: ChatFilter = ChatFilter.All,
    val searchQuery: String = "",
    val showArchived: Boolean = false
)

private data class SecondaryChatsState(
    val blockedUsers: List<BlockedUser>,
    val bookmarks: List<BookmarkItem>,
    val friendRequests: List<FriendRequest>,
    val messageRequests: List<MessageRequest>,
    val lockedChatIds: Set<String>
)

class ChatsViewModel(
    private val currentUserId: String,
    private val profileRepository: ProfileRepository,
    private val chatRepository: ChatRepository,
    private val localPrefsStore: LocalPrefsStore
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(ChatFilter.All)
    private val _searchQuery = MutableStateFlow("")
    private val _showArchived = MutableStateFlow(false)
    private val _actionMessage = MutableStateFlow<AppNotice?>(null)
    val actionMessage: StateFlow<AppNotice?> = _actionMessage.asStateFlow()

    init {
        bootstrapProfile()
    }

    private fun bootstrapProfile() {
        viewModelScope.launch {
            val (pendingName, pendingUsername) = localPrefsStore.pendingRegistrationFlow.first()
            val result = profileRepository.ensureProfileInitialized(pendingName, pendingUsername)
            if (result.isSuccess && (pendingName.isNotBlank() || pendingUsername.isNotBlank())) {
                localPrefsStore.clearPendingRegistration()
            } else if (result.isFailure) {
                _actionMessage.value = AppNotice(
                    friendlyUserMessage(result.exceptionOrNull(), "Couldn't sync your profile. Please check your internet."),
                    isError = true
                )
            }
        }
    }

    private val coreStreams = combine(
        profileRepository.observeMyProfile(currentUserId),
        profileRepository.observePrivateUser(currentUserId),
        chatRepository.observeConversations(currentUserId),
        chatRepository.observeChatPrefs(currentUserId),
        profileRepository.observeDiscoverableProfiles(currentUserId)
    ) { myProfile, privateUser, conversations, prefs, profiles ->
        val profilesMap = profiles.associateBy { it.userId.ifBlank { it.id } }
        ChatsUiSnapshot(
            myProfile = myProfile,
            privateUser = privateUser,
            conversations = conversations,
            chatPrefs = prefs,
            profilesById = profilesMap
        )
    }

    private val secondaryStreams = combine(
        profileRepository.observeBlockedUsers(currentUserId),
        chatRepository.observeBookmarks(currentUserId),
        profileRepository.observeFriendRequests(currentUserId),
        profileRepository.observeMessageRequests(currentUserId),
        localPrefsStore.lockedChatIdsFlow
    ) { blocked, bookmarks, friendReqs, messageReqs, locked ->
        SecondaryChatsState(blocked, bookmarks, friendReqs, messageReqs, locked)
    }

    private val filterStreams = combine(
        _selectedFilter,
        _searchQuery,
        _showArchived
    ) { filter, query, archived ->
        Triple(filter, query, archived)
    }

    val uiState: StateFlow<UiState<ChatsUiSnapshot>> = combine(
        coreStreams,
        secondaryStreams,
        filterStreams
    ) { core, sec, flt ->
        core.copy(
            blockedUsers = sec.blockedUsers,
            bookmarks = sec.bookmarks,
            friendRequests = sec.friendRequests,
            messageRequests = sec.messageRequests,
            lockedChatIds = sec.lockedChatIds,
            selectedFilter = flt.first,
            searchQuery = flt.second,
            showArchived = flt.third
        )
    }
        .map<ChatsUiSnapshot, UiState<ChatsUiSnapshot>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing chats stream", rootError)
            emit(UiState.Error(friendlyUserMessage(rootError, "Couldn't load your chats. Please check your internet connection.")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    fun selectFilter(filter: ChatFilter) {
        _selectedFilter.value = filter
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleShowArchived() {
        _showArchived.value = !_showArchived.value
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun startDirectChat(
        targetProfile: PublicProfile,
        onOpenConversation: (String) -> Unit,
        onNeedsMessageRequest: ((PublicProfile) -> Unit)? = null
    ) {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val myProfile = currentState.myProfile ?: PublicProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = "You",
            username = "user"
        )
        val targetUid = targetProfile.userId.ifBlank { targetProfile.id }
        val gate = MessageRequestPolicy.evaluateDirectChatGate(
            currentUserId = currentUserId,
            targetUserId = targetUid,
            conversations = currentState.conversations,
            friendRequests = currentState.friendRequests,
            messageRequests = currentState.messageRequests,
            blockedUids = currentState.blockedUsers.map { it.blockedUid }.toSet()
        )
        when (gate) {
            is DirectChatGateResult.OpenExisting -> {
                onOpenConversation(gate.conversationId)
            }
            is DirectChatGateResult.OpenAccepted -> {
                viewModelScope.launch {
                    chatRepository.getOrCreateDirectConversation(
                        myProfile = myProfile,
                        otherProfile = targetProfile,
                        acceptedRequestId = gate.acceptedRequestId
                    ).onSuccess { convId -> onOpenConversation(convId) }
                        .onFailure {
                            _actionMessage.value = AppNotice(
                                friendlyUserMessage(it, "Couldn't open chat. Please try again."),
                                isError = true
                            )
                        }
                }
            }
            DirectChatGateResult.Blocked -> {
                _actionMessage.value = AppNotice("Unblock this contact before messaging.", isError = true)
            }
            is DirectChatGateResult.PendingIncoming -> {
                _actionMessage.value = AppNotice("Accept ${targetProfile.displayName}'s message request in Chats first.")
            }
            is DirectChatGateResult.PendingOutgoing -> {
                _actionMessage.value = AppNotice("Your message request to ${targetProfile.displayName} is awaiting approval.")
            }
            is DirectChatGateResult.CooldownActive -> {
                val hint = MessageRequestPolicy.formatCooldownHint(gate.remainingMs)
                _actionMessage.value = AppNotice("Please wait $hint before sending another message request.", isError = true)
            }
            DirectChatGateResult.NeedsMessageRequest -> {
                if (onNeedsMessageRequest != null) {
                    onNeedsMessageRequest(targetProfile)
                } else {
                    _actionMessage.value = AppNotice("Send a message request to start chatting with ${targetProfile.displayName}.")
                }
            }
        }
    }

    fun sendMessageRequest(
        targetProfile: PublicProfile,
        introMessage: String,
        onSent: () -> Unit = {}
    ) {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val myProfile = currentState.myProfile ?: PublicProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = "Nova User",
            username = "user"
        )
        viewModelScope.launch {
            profileRepository.sendMessageRequest(myProfile, targetProfile, introMessage)
                .onSuccess { outcome ->
                    when (outcome) {
                        "sent" -> {
                            _actionMessage.value = AppNotice("Message request sent to ${targetProfile.displayName}")
                            onSent()
                        }
                        "already_pending" -> _actionMessage.value = AppNotice("Message request already pending")
                        "incoming_pending" -> _actionMessage.value = AppNotice("${targetProfile.displayName} already sent you a request — check Chats!")
                        "already_accepted" -> _actionMessage.value = AppNotice("Request already accepted — tap Chat to open!")
                    }
                }
                .onFailure {
                    _actionMessage.value = AppNotice(
                        friendlyUserMessage(it, "Couldn't send message request. Please try again."),
                        isError = true
                    )
                }
        }
    }

    fun acceptMessageRequest(request: MessageRequest, onOpenConversation: (String) -> Unit) {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val myProfile = currentState.myProfile ?: PublicProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = "Nova User",
            username = "user"
        )
        viewModelScope.launch {
            profileRepository.acceptMessageRequest(myProfile, request)
                .onSuccess { convId ->
                    _actionMessage.value = AppNotice("Message request accepted")
                    onOpenConversation(convId)
                }
                .onFailure {
                    _actionMessage.value = AppNotice(
                        friendlyUserMessage(it, "Couldn't accept message request. Please try again."),
                        isError = true
                    )
                }
        }
    }

    fun declineMessageRequest(request: MessageRequest) {
        viewModelScope.launch {
            profileRepository.declineMessageRequest(request)
                .onSuccess { _actionMessage.value = AppNotice("Message request declined") }
                .onFailure {
                    _actionMessage.value = AppNotice(
                        friendlyUserMessage(it, "Couldn't decline request. Please try again."),
                        isError = true
                    )
                }
        }
    }

    fun blockAndDeclineMessageRequest(request: MessageRequest) {
        viewModelScope.launch {
            profileRepository.blockUser(request.senderId, request.senderName.ifBlank { "User" })
                .onSuccess {
                    profileRepository.declineMessageRequest(request)
                    _actionMessage.value = AppNotice("${request.senderName.ifBlank { "User" }} blocked")
                }
                .onFailure {
                    _actionMessage.value = AppNotice(
                        friendlyUserMessage(it, "Couldn't block user. Please try again."),
                        isError = true
                    )
                }
        }
    }

    fun reportMessageRequest(request: MessageRequest, reason: String) {
        viewModelScope.launch {
            profileRepository.submitReport(
                targetType = "user",
                targetId = request.senderId,
                reason = reason.ifBlank { "Unwanted message request" }
            ).onSuccess {
                _actionMessage.value = AppNotice("Report submitted. Thank you for keeping Nova safe.")
            }.onFailure {
                _actionMessage.value = AppNotice(
                    friendlyUserMessage(it, "Couldn't submit report. Please try again."),
                    isError = true
                )
            }
        }
    }

    fun cancelMessageRequest(requestId: String) {
        viewModelScope.launch {
            profileRepository.cancelMessageRequest(requestId)
                .onSuccess { _actionMessage.value = AppNotice("Message request cancelled") }
                .onFailure {
                    _actionMessage.value = AppNotice(
                        friendlyUserMessage(it, "Couldn't cancel message request."),
                        isError = true
                    )
                }
        }
    }

    fun sendFriendRequest(targetProfile: PublicProfile, onAcceptedChatOpen: ((String) -> Unit)? = null) {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val myProfile = currentState.myProfile ?: PublicProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = "Nova User",
            username = "user"
        )
        viewModelScope.launch {
            profileRepository.sendFriendRequest(myProfile, targetProfile)
                .onSuccess { outcome ->
                    when (outcome) {
                        "sent" -> _actionMessage.value = AppNotice("Friend request sent to ${targetProfile.displayName}")
                        "already_sent" -> _actionMessage.value = AppNotice("Friend request already pending")
                        "already_friends" -> _actionMessage.value = AppNotice("Already friends with ${targetProfile.displayName}")
                        "accepted" -> {
                            _actionMessage.value = AppNotice("You and ${targetProfile.displayName} are now friends!")
                            val sorted = listOf(currentUserId, targetProfile.userId.ifBlank { targetProfile.id }).sorted()
                            val acceptedFrId = "fr_${sorted[0]}_${sorted[1]}"
                            val convRes = chatRepository.getOrCreateDirectConversation(
                                myProfile = myProfile,
                                otherProfile = targetProfile,
                                acceptedRequestId = acceptedFrId
                            )
                            convRes.onSuccess { convId -> onAcceptedChatOpen?.invoke(convId) }
                        }
                    }
                }
                .onFailure {
                    _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't send friend request. Please try again."), isError = true)
                }
        }
    }

    fun acceptFriendRequest(request: FriendRequest, onOpenConversation: (String) -> Unit) {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val myProfile = currentState.myProfile ?: PublicProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = "Nova User",
            username = "user"
        )
        val otherProfile = currentState.profilesById[request.senderId] ?: PublicProfile(
            id = request.senderId,
            userId = request.senderId,
            displayName = request.senderName.ifBlank { "Friend" },
            username = request.senderUsername.ifBlank { "friend" },
            avatarGradient = request.senderGradient.ifBlank { "caramel" }
        )
        viewModelScope.launch {
            profileRepository.respondToFriendRequest(request, accept = true)
                .onSuccess {
                    _actionMessage.value = AppNotice("Friend request accepted! Opening chat...")
                    chatRepository.getOrCreateDirectConversation(
                        myProfile = myProfile,
                        otherProfile = otherProfile,
                        acceptedRequestId = request.id
                    )
                        .onSuccess { convId -> onOpenConversation(convId) }
                        .onFailure {
                            _actionMessage.value = AppNotice("Request accepted. Tap to open chat.", isError = false)
                        }
                }
                .onFailure {
                    _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't accept request. Please try again."), isError = true)
                }
        }
    }

    fun declineFriendRequest(request: FriendRequest) {
        viewModelScope.launch {
            profileRepository.respondToFriendRequest(request, accept = false)
                .onSuccess { _actionMessage.value = AppNotice("Request declined") }
                .onFailure {
                    _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't decline request. Please try again."), isError = true)
                }
        }
    }

    fun cancelFriendRequest(requestId: String) {
        viewModelScope.launch {
            profileRepository.cancelFriendRequest(requestId)
                .onSuccess { _actionMessage.value = AppNotice("Friend request cancelled") }
                .onFailure {
                    _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't cancel request. Please try again."), isError = true)
                }
        }
    }

    fun createGroup(
        title: String,
        description: String,
        members: List<PublicProfile>,
        onOpenConversation: (String) -> Unit
    ) {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val myProfile = currentState.myProfile ?: PublicProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = "You"
        )
        viewModelScope.launch {
            val res = chatRepository.createGroupConversation(myProfile, title, description, members)
            res.onSuccess { convId -> onOpenConversation(convId) }
                .onFailure {
                    _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't create group. Please try again."), isError = true)
                }
        }
    }

    fun togglePin(conversationId: String, currentPinned: Boolean) {
        viewModelScope.launch {
            chatRepository.updateChatPref(conversationId, mapOf("pinned" to !currentPinned))
                .onFailure {
                    _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't update pin setting. Please try again."), isError = true)
                }
        }
    }

    fun toggleMute(conversationId: String, currentMuted: Boolean) {
        viewModelScope.launch {
            chatRepository.updateChatPref(conversationId, mapOf("muted" to !currentMuted))
                .onFailure {
                    _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't update mute setting. Please try again."), isError = true)
                }
        }
    }

    fun toggleWorkLabel(conversationId: String, currentWork: Boolean) {
        viewModelScope.launch {
            chatRepository.updateChatPref(conversationId, mapOf("workLabel" to !currentWork))
                .onFailure {
                    _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't update chat label. Please try again."), isError = true)
                }
        }
    }

    fun toggleArchive(conversationId: String, currentArchived: Boolean) {
        viewModelScope.launch {
            chatRepository.updateChatPref(conversationId, mapOf("archived" to !currentArchived))
                .onFailure {
                    _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't update archive setting. Please try again."), isError = true)
                }
        }
    }

    fun setChatLocked(conversationId: String, locked: Boolean) {
        viewModelScope.launch {
            localPrefsStore.setChatLocked(conversationId, locked)
        }
    }

    fun updateMyProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarGradient: String,
        avatarData: String?,
        discoverable: Boolean,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = profileRepository.updateProfile(displayName, username, bio, avatarGradient, avatarData, discoverable)
            res.onSuccess {
                _actionMessage.value = AppNotice("Profile updated")
                onSaved()
            }.onFailure {
                _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't save your profile. Please try again."), isError = true)
            }
        }
    }

    fun updateAvatar(
        config: SnapAvatarConfig,
        useAsProfilePhoto: Boolean,
        renderedDataUri: String?
    ) {
        viewModelScope.launch {
            val encoded = config.encode()
            val avatarPhoto = if (useAsProfilePhoto) renderedDataUri else null
            val res = profileRepository.updateAvatarConfig(encoded, avatarPhoto)
            res.onSuccess {
                _actionMessage.value = AppNotice(
                    if (useAsProfilePhoto) "Avatar updated & set as profile photo" else "Game avatar saved"
                )
            }.onFailure {
                _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't save your avatar. Please try again."), isError = true)
            }
        }
    }

    fun updatePrivateSettings(notificationsEnabled: Boolean, readReceiptsEnabled: Boolean) {
        viewModelScope.launch {
            profileRepository.updatePrivateSettings(notificationsEnabled, readReceiptsEnabled)
                .onFailure {
                    _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't save settings. Please try again."), isError = true)
                }
        }
    }

    fun unblockUser(blockedUid: String) {
        viewModelScope.launch {
            profileRepository.unblockUser(blockedUid)
                .onSuccess { _actionMessage.value = AppNotice("Contact unblocked") }
                .onFailure {
                    _actionMessage.value = AppNotice(friendlyUserMessage(it, "Couldn't unblock contact. Please try again."), isError = true)
                }
        }
    }

    suspend fun markOfflineBeforeSignOut() {
        com.example.core.firebase.PresenceSessionController.releaseBeforeSignOut(profileRepository)
    }

    private companion object {
        const val TAG = "ChatsVM"
    }
}
