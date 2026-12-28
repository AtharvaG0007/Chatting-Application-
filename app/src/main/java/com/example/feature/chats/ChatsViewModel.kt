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
import com.example.data.repository.ProfileCache
import com.example.data.repository.ProfileRepository
import com.example.feature.avatar.SnapAvatarConfig
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Pure JVM-testable helper for demand-driven profile discovery cache TTL & filtering.
 */
object DiscoveryQueryHelper {
    const val CACHE_TTL_MS = 60_000L
    const val SEARCH_DEBOUNCE_MS = 300L

    fun isCacheFresh(lastFetchedAtMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
        lastFetchedAtMs > 0L && (nowMs - lastFetchedAtMs) in 0L..CACHE_TTL_MS

    fun filterProfiles(
        profiles: List<PublicProfile>,
        currentUserId: String,
        blockedUids: Set<String>,
        rawQuery: String
    ): List<PublicProfile> {
        val q = rawQuery.trim().removePrefix("@").lowercase()
        return profiles.filter { profile ->
            val uid = profile.userId.ifBlank { profile.id }
            if (uid.isBlank() || uid == currentUserId || uid in blockedUids) return@filter false
            q.isBlank() ||
                profile.displayName.lowercase().contains(q) ||
                profile.username.lowercase().contains(q)
        }
    }
}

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
    val showArchived: Boolean = false,
    val hasMoreConversations: Boolean = false,
    val loadingOlderConversations: Boolean = false,
    val loadMoreConversationsError: String? = null
)

private data class SecondaryChatsState(
    val blockedUsers: List<BlockedUser>,
    val bookmarks: List<BookmarkItem>,
    val friendRequests: List<FriendRequest>,
    val messageRequests: List<MessageRequest>,
    val lockedChatIds: Set<String>
)

private data class ConversationPaginationState(
    val older: List<Conversation>,
    val hasMore: Boolean,
    val loading: Boolean,
    val error: String?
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

    // Targeted participant profile cache (avoids listening to all discoverable users)
    private val _participantProfiles = MutableStateFlow<Map<String, PublicProfile>>(emptyMap())
    private var lastRequestedParticipantUids: Set<String> = emptySet()
    private var participantFetchJob: Job? = null

    // Conversation cursor pagination (beyond top 60 live page)
    private val _olderConversations = MutableStateFlow<List<Conversation>>(emptyList())
    private val _hasMoreConversations = MutableStateFlow(false)
    private val _loadingOlderConversations = MutableStateFlow(false)
    private val _loadMoreConversationsError = MutableStateFlow<String?>(null)
    private var liveConvCursor: DocumentSnapshot? = null
    private var olderConvCursor: DocumentSnapshot? = null
    private var hasFetchedOlderConvOnce = false

    // Demand-driven profile discovery (active ONLY while New Chat / Add Member is open)
    private val _discoveryQuery = MutableStateFlow("")
    val discoveryQuery: StateFlow<String> = _discoveryQuery.asStateFlow()
    private val _rawDiscoveryState = MutableStateFlow<UiState<List<PublicProfile>>>(UiState.Success(emptyList()))
    private var discoveryFetchJob: Job? = null
    private var cachedDiscoverableProfiles: List<PublicProfile> = emptyList()
    private var lastDiscoveryFetchedAtMs: Long = 0L
    private var isDiscoveryOpen: Boolean = false

    @OptIn(FlowPreview::class)
    private val debouncedDiscoveryQuery: StateFlow<String> = _discoveryQuery
        .debounce(DiscoveryQueryHelper.SEARCH_DEBOUNCE_MS)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ""
        )

    val discoveryState: StateFlow<UiState<List<PublicProfile>>> = combine(
        _rawDiscoveryState,
        debouncedDiscoveryQuery
    ) { state, query ->
        when (state) {
            is UiState.Success -> {
                val blocked = (uiState.value as? UiState.Success)?.data?.blockedUsers
                    ?.map { it.blockedUid }?.toSet().orEmpty()
                UiState.Success(
                    DiscoveryQueryHelper.filterProfiles(
                        profiles = state.data,
                        currentUserId = currentUserId,
                        blockedUids = blocked,
                        rawQuery = query
                    )
                )
            }
            else -> state
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Success(emptyList())
    )

    val allDiscoveredProfiles: StateFlow<List<PublicProfile>> = _rawDiscoveryState
        .map { (it as? UiState.Success)?.data.orEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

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
        chatRepository.observeConversationPage(currentUserId),
        chatRepository.observeChatPrefs(currentUserId)
    ) { myProfile, privateUser, convPage, prefs ->
        liveConvCursor = convPage.lastCursor
        if (!hasFetchedOlderConvOnce) {
            _hasMoreConversations.value = convPage.hasMore && convPage.lastCursor != null
        }
        myProfile?.let { ProfileCache.put(it) }
        ChatsUiSnapshot(
            myProfile = myProfile,
            privateUser = privateUser,
            conversations = convPage.conversations,
            chatPrefs = prefs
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

    private val paginationStreams = combine(
        _olderConversations,
        _hasMoreConversations,
        _loadingOlderConversations,
        _loadMoreConversationsError
    ) { older, hasMore, loading, error ->
        ConversationPaginationState(older, hasMore, loading, error)
    }

    val uiState: StateFlow<UiState<ChatsUiSnapshot>> = combine(
        coreStreams,
        secondaryStreams,
        filterStreams,
        _participantProfiles,
        paginationStreams
    ) { core, sec, flt, participantProfiles, page ->
        val mergedConversations = ChatRepository.mergeConversationPages(
            live = core.conversations,
            older = page.older
        )
        scheduleMissingParticipantFetch(
            conversations = mergedConversations,
            friendRequests = sec.friendRequests,
            messageRequests = sec.messageRequests
        )
        val profilesMap = buildMap {
            putAll(participantProfiles)
            core.myProfile?.let { put(it.userId.ifBlank { it.id }, it) }
        }
        core.copy(
            conversations = mergedConversations,
            profilesById = profilesMap,
            blockedUsers = sec.blockedUsers,
            bookmarks = sec.bookmarks,
            friendRequests = sec.friendRequests,
            messageRequests = sec.messageRequests,
            lockedChatIds = sec.lockedChatIds,
            selectedFilter = flt.first,
            searchQuery = flt.second,
            showArchived = flt.third,
            hasMoreConversations = page.hasMore,
            loadingOlderConversations = page.loading,
            loadMoreConversationsError = page.error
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

    private fun scheduleMissingParticipantFetch(
        conversations: List<Conversation>,
        friendRequests: List<FriendRequest>,
        messageRequests: List<MessageRequest>
    ) {
        val needed = LinkedHashSet<String>()
        conversations.forEach { conv ->
            val other = conv.otherMemberUid(currentUserId)
            if (!other.isNullOrBlank()) needed.add(other)
            if (conv.typingUid.isNotBlank() && conv.typingUid != currentUserId) {
                needed.add(conv.typingUid)
            }
            if (conv.lastMessageSenderId.isNotBlank() && conv.lastMessageSenderId != currentUserId) {
                needed.add(conv.lastMessageSenderId)
            }
        }
        friendRequests.forEach { req ->
            if (req.senderId != currentUserId && req.senderId.isNotBlank()) needed.add(req.senderId)
            if (req.receiverId != currentUserId && req.receiverId.isNotBlank()) needed.add(req.receiverId)
        }
        messageRequests.forEach { req ->
            if (req.senderId != currentUserId && req.senderId.isNotBlank()) needed.add(req.senderId)
            if (req.receiverId != currentUserId && req.receiverId.isNotBlank()) needed.add(req.receiverId)
        }
        if (needed.isEmpty()) return
        val capped = needed.take(50).toSet()
        if (capped == lastRequestedParticipantUids) return
        lastRequestedParticipantUids = capped
        val cachedNow = ProfileCache.getMany(capped)
        if (cachedNow.isNotEmpty() && _participantProfiles.value != cachedNow) {
            _participantProfiles.value = _participantProfiles.value + cachedNow
        }
        val missing = ProfileCache.missingUids(capped)
        if (missing.isEmpty()) return

        participantFetchJob?.cancel()
        participantFetchJob = viewModelScope.launch {
            val resolved = profileRepository.fetchMissingProfiles(missing)
            if (resolved.isNotEmpty()) {
                _participantProfiles.value = _participantProfiles.value + resolved
            }
        }
    }

    fun setDiscoveryOpen(open: Boolean) {
        isDiscoveryOpen = open
        if (!open) {
            discoveryFetchJob?.cancel()
            discoveryFetchJob = null
            _discoveryQuery.value = ""
            return
        }
        ensureDiscoverableProfilesLoaded(forceRefresh = false)
    }

    fun updateDiscoveryQuery(query: String) {
        _discoveryQuery.value = query
    }

    fun refreshDiscovery() {
        ensureDiscoverableProfilesLoaded(forceRefresh = true)
    }

    private fun ensureDiscoverableProfilesLoaded(forceRefresh: Boolean) {
        if (!forceRefresh &&
            cachedDiscoverableProfiles.isNotEmpty() &&
            DiscoveryQueryHelper.isCacheFresh(lastDiscoveryFetchedAtMs)
        ) {
            _rawDiscoveryState.value = UiState.Success(cachedDiscoverableProfiles)
            return
        }
        if (discoveryFetchJob?.isActive == true && !forceRefresh) return
        discoveryFetchJob?.cancel()
        _rawDiscoveryState.value = UiState.Loading
        discoveryFetchJob = viewModelScope.launch {
            val res = profileRepository.fetchDiscoverableProfilesOnce(currentUserId)
            if (!isDiscoveryOpen) return@launch
            res.onSuccess { list ->
                cachedDiscoverableProfiles = list
                lastDiscoveryFetchedAtMs = System.currentTimeMillis()
                _rawDiscoveryState.value = UiState.Success(list)
            }.onFailure { err ->
                _rawDiscoveryState.value = UiState.Error(
                    friendlyUserMessage(err, "Couldn't load people right now. Please check your connection.")
                )
            }
        }
    }

    fun loadOlderConversations() {
        if (_loadingOlderConversations.value || !_hasMoreConversations.value) return
        val cursor = if (hasFetchedOlderConvOnce) olderConvCursor else liveConvCursor
        if (cursor == null) {
            _hasMoreConversations.value = false
            return
        }
        _loadingOlderConversations.value = true
        _loadMoreConversationsError.value = null
        viewModelScope.launch {
            val res = chatRepository.fetchOlderConversations(
                userId = currentUserId,
                afterCursor = cursor,
                pageSize = ChatRepository.CONVERSATIONS_LIMIT
            )
            _loadingOlderConversations.value = false
            res.onSuccess { page ->
                hasFetchedOlderConvOnce = true
                olderConvCursor = page.lastCursor
                _hasMoreConversations.value = page.hasMore && page.lastCursor != null
                if (page.conversations.isNotEmpty()) {
                    _olderConversations.value = ChatRepository.mergeConversationPages(
                        live = _olderConversations.value,
                        older = page.conversations
                    )
                }
            }.onFailure { err ->
                _loadMoreConversationsError.value = friendlyUserMessage(
                    err,
                    "Couldn't load older chats. Tap to retry."
                )
            }
        }
    }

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

    override fun onCleared() {
        discoveryFetchJob?.cancel()
        participantFetchJob?.cancel()
        super.onCleared()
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
                    if (useAsProfilePhoto) "Avatar updated & set as profile photo" else "Avatar saved"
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
