package com.example.feature.conversation

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.firebase.AppNotice
import com.example.core.firebase.ConnectionStateResolver
import com.example.core.firebase.ConnectionStatus
import com.example.core.firebase.NetworkMonitor
import com.example.core.firebase.PresenceSessionController
import com.example.core.firebase.friendlyUserMessage
import com.example.core.security.LocalPrefsStore
import com.example.data.model.ChatMessage
import com.example.data.model.ChatPref
import com.example.data.model.Conversation
import com.example.data.model.PublicProfile
import com.example.data.model.TypingParticipant
import com.example.data.model.UiState
import com.example.data.repository.ChatRepository
import com.example.data.repository.ProfileCache
import com.example.data.repository.ProfileRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

data class ChatRoomSnapshot(
    val conversation: Conversation? = null,
    val messages: List<ChatMessage> = emptyList(),
    val pendingWriteIds: Set<String> = emptySet(),
    val isFromCache: Boolean = false,
    val hasMoreMessages: Boolean = false,
    val loadingOlderMessages: Boolean = false,
    val myProfile: PublicProfile? = null,
    val profilesById: Map<String, PublicProfile> = emptyMap(),
    val chatPref: ChatPref? = null,
    val bookmarkedMessageIds: Set<String> = emptySet(),
    val isLocked: Boolean = false
)

data class FailedOutgoingMessage(
    val clientMessageId: String,
    val body: String,
    val messageType: String = "text",
    val mediaItems: List<String> = emptyList(),
    val fileName: String? = null,
    val replyTo: ChatMessage? = null,
    val viewOnce: Boolean = false,
    val voiceDurationSec: Long = 0L,
    val errorText: String = "Tap to retry",
    val createdAt: Timestamp = Timestamp.now()
)

class ChatRoomViewModel(
    private val conversationId: String,
    private val currentUserId: String,
    private val chatRepository: ChatRepository,
    private val profileRepository: ProfileRepository,
    private val localPrefsStore: LocalPrefsStore,
    private val networkMonitor: NetworkMonitor? = null
) : ViewModel() {

    private val _draftText = MutableStateFlow("")
    val draftText: StateFlow<String> = _draftText.asStateFlow()

    private val _replyingTo = MutableStateFlow<ChatMessage?>(null)
    val replyingTo: StateFlow<ChatMessage?> = _replyingTo.asStateFlow()

    private val _editingMessage = MutableStateFlow<ChatMessage?>(null)
    val editingMessage: StateFlow<ChatMessage?> = _editingMessage.asStateFlow()

    private val _pendingMedia = MutableStateFlow<List<String>>(emptyList())
    val pendingMedia: StateFlow<List<String>> = _pendingMedia.asStateFlow()

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    private val _bannerNotice = MutableStateFlow<AppNotice?>(null)
    val bannerNotice: StateFlow<AppNotice?> = _bannerNotice.asStateFlow()

    private val _failedMessages = MutableStateFlow<Map<String, FailedOutgoingMessage>>(emptyMap())
    val failedMessages: StateFlow<Map<String, FailedOutgoingMessage>> = _failedMessages.asStateFlow()

    private var draftSaveJob: Job? = null
    private val draftVersion = AtomicLong(0L)
    private var typingStopJob: Job? = null
    private var staleCheckJob: Job? = null
    private var isMarkedTyping = false
    private var lastTypingHeartbeatMs = 0L
    private var hasReceivedServerSnapshot = false
    private var lastMarkedReadIds = emptySet<String>()

    private val _hasListenerError = MutableStateFlow(false)
    private val _staleTick = MutableStateFlow(0L)

    // Targeted member profile cache (replaces copying all 200 cached profiles per room)
    private val _memberProfiles = MutableStateFlow<Map<String, PublicProfile>>(emptyMap())
    private var lastFetchedMemberUids: Set<String> = emptySet()
    private var profileFetchJob: Job? = null

    // Cursor pagination state for older message history
    private val _olderMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    private val _hasMoreOlder = MutableStateFlow(false)
    private val _loadingOlder = MutableStateFlow(false)
    private var livePageCursor: DocumentSnapshot? = null
    private var olderPageCursor: DocumentSnapshot? = null
    private var hasFetchedOlderOnce = false

    init {
        viewModelScope.launch {
            _draftText.value = localPrefsStore.draftFlow(conversationId).first()
        }
    }

    private val coreStreams = combine(
        chatRepository.observeConversation(conversationId, currentUserId),
        chatRepository.observeMessagesWithMetadata(conversationId, currentUserId),
        profileRepository.observeMyProfile(currentUserId),
        chatRepository.observeChatPrefs(currentUserId)
    ) { conv, batch, myProf, prefsMap ->
        if (!batch.isFromCache) {
            hasReceivedServerSnapshot = true
            _hasListenerError.value = false
        }
        myProf?.let { ProfileCache.put(it) }
        livePageCursor = batch.oldestCursor
        if (!hasFetchedOlderOnce) {
            _hasMoreOlder.value = batch.hasMore
        }

        // Targeted lookup ONLY for missing member UIDs of this specific conversation
        val memberUids = conv?.memberUids?.toSet().orEmpty()
        if (memberUids.isNotEmpty() && memberUids != lastFetchedMemberUids) {
            lastFetchedMemberUids = memberUids
            profileFetchJob?.cancel()
            profileFetchJob = viewModelScope.launch {
                val resolved = profileRepository.fetchMissingProfiles(memberUids)
                if (resolved.isNotEmpty()) {
                    _memberProfiles.value = _memberProfiles.value + resolved
                }
            }
        }

        ChatRoomSnapshot(
            conversation = conv,
            messages = batch.messages,
            pendingWriteIds = batch.pendingWriteIds,
            isFromCache = batch.isFromCache,
            myProfile = myProf,
            chatPref = prefsMap[conversationId]
        )
    }

    private val baseCombine = combine(
        coreStreams,
        _memberProfiles,
        _olderMessages,
        _hasMoreOlder,
        _loadingOlder
    ) { core, profiles, older, hasMore, loadingOlder ->
        val mergedProfiles = if (core.myProfile != null) {
            profiles + (core.myProfile.userId.ifBlank { core.myProfile.id } to core.myProfile)
        } else {
            profiles
        }
        core.copy(
            messages = ChatScrollLogic.mergeMessagePages(older, core.messages),
            profilesById = mergedProfiles,
            hasMoreMessages = hasMore,
            loadingOlderMessages = loadingOlder
        )
    }

    private val roomBookmarkIdsFlow = chatRepository.observeBookmarks(currentUserId)
        .map { bookmarks ->
            bookmarks
                .filter { it.conversationId == conversationId }
                .map { it.messageId }
                .toSet()
        }
        .distinctUntilChanged()

    private val isRoomLockedFlow = localPrefsStore.lockedChatIdsFlow
        .map { conversationId in it }
        .distinctUntilChanged()

    // Typing participants intentionally live OUTSIDE uiState so typing heartbeats
    // never force the entire message list to recompose.
    val uiState: StateFlow<UiState<ChatRoomSnapshot>> = combine(
        baseCombine,
        roomBookmarkIdsFlow,
        isRoomLockedFlow
    ) { base, bmIds, isLocked ->
        base.copy(
            bookmarkedMessageIds = bmIds,
            isLocked = isLocked
        )
    }
        .map<ChatRoomSnapshot, UiState<ChatRoomSnapshot>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            _hasListenerError.value = true
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing chat room", rootError)
            emit(UiState.Error(friendlyUserMessage(rootError, "Couldn't open this chat right now. Please check your internet connection.")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val typingStream: StateFlow<List<TypingParticipant>> =
        chatRepository.observeTypingParticipants(conversationId, currentUserId)
            .map { list ->
                val hasRemote = list.any { it.isTyping && it.userId != currentUserId }
                if (hasRemote) startStaleTickerIfNeeded() else stopStaleTicker()
                list
            }
            .catch { emit(emptyList()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
            )

    private val typingFallbacksFlow = uiState
        .map { state ->
            val snap = (state as? UiState.Success)?.data
            val avatarFallbacks = snap?.profilesById?.mapValues { it.value.avatarConfig }.orEmpty()
            val nameFallbacks = snap?.profilesById?.mapValues { it.value.displayName }.orEmpty() +
                snap?.conversation?.memberNames.orEmpty()
            avatarFallbacks to nameFallbacks
        }
        .distinctUntilChanged()

    val activeTypers: StateFlow<TypingDisplayState> = combine(
        typingStream,
        typingFallbacksFlow,
        _staleTick
    ) { participants, (avatarFallbacks, nameFallbacks), _ ->
        TypingPresenceHelper.resolveDisplayState(
            participants = participants,
            currentUserId = currentUserId,
            fallbackAvatarConfigs = avatarFallbacks,
            fallbackNames = nameFallbacks,
            nowMs = System.currentTimeMillis()
        )
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = TypingDisplayState()
        )

    private val networkFlow = networkMonitor?.isConnected ?: flowOf(true)

    val connectionStatus: StateFlow<ConnectionStatus> = combine(
        networkFlow,
        uiState,
        _hasListenerError
    ) { hasNetwork, state, listenerErr ->
        val isFromCache = (state as? UiState.Success)?.data?.isFromCache ?: true
        val receivedServer = hasReceivedServerSnapshot || (state is UiState.Success && !isFromCache)
        ConnectionStateResolver.resolve(
            hasNetwork = hasNetwork,
            hasReceivedServerSnapshot = receivedServer,
            hasListenerError = listenerErr,
            wasConnectedBefore = hasReceivedServerSnapshot
        )
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ConnectionStatus.CONNECTING
        )

    private fun startStaleTickerIfNeeded() {
        if (staleCheckJob?.isActive == true) return
        staleCheckJob = viewModelScope.launch {
            while (true) {
                delay(2_000L)
                _staleTick.value = System.currentTimeMillis()
            }
        }
    }

    private fun stopStaleTicker() {
        staleCheckJob?.cancel()
        staleCheckJob = null
    }

    fun loadOlderMessages() {
        if (_loadingOlder.value || !_hasMoreOlder.value) return
        val cursor = if (hasFetchedOlderOnce) olderPageCursor else livePageCursor
        if (cursor == null) {
            _hasMoreOlder.value = false
            return
        }
        _loadingOlder.value = true
        viewModelScope.launch {
            val res = chatRepository.fetchOlderMessages(
                conversationId = conversationId,
                beforeCursor = cursor,
                pageSize = ChatRepository.MESSAGE_PAGE_SIZE
            )
            _loadingOlder.value = false
            res.onSuccess { page ->
                hasFetchedOlderOnce = true
                olderPageCursor = page.oldestCursor
                _hasMoreOlder.value = page.hasMore && page.oldestCursor != null
                if (page.messages.isNotEmpty()) {
                    _olderMessages.value = ChatScrollLogic.mergeMessagePages(
                        older = page.messages,
                        live = _olderMessages.value
                    )
                }
            }.onFailure { err ->
                _bannerNotice.value = AppNotice(
                    friendlyUserMessage(err, "Couldn't load earlier messages. Check your internet."),
                    isError = true
                )
            }
        }
    }

    fun onDraftChanged(text: String) {
        _draftText.value = text
        val version = draftVersion.incrementAndGet()
        // Debounce DataStore disk writes so rapid typing doesn't thrash storage
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            delay(350L)
            if (draftVersion.get() == version) {
                localPrefsStore.saveDraft(conversationId, text)
            }
        }

        val snap = (uiState.value as? UiState.Success)?.data ?: return
        val myName = snap.myProfile?.displayName ?: "User"
        val myAvatarConfig = snap.myProfile?.avatarConfig.orEmpty()

        typingStopJob?.cancel()
        if (text.isNotBlank()) {
            val wasTyping = isMarkedTyping
            val now = System.currentTimeMillis()
            if (TypingPresenceHelper.shouldSendHeartbeat(isMarkedTyping, now, lastTypingHeartbeatMs)) {
                isMarkedTyping = true
                lastTypingHeartbeatMs = now
                viewModelScope.launch {
                    chatRepository.setParticipantTyping(conversationId, true, myName, myAvatarConfig)
                    // Mirror ONLY on initial false->true transition so closed-chat typing banners
                    // and Chats list work without extra listeners or per-keystroke doc writes.
                    if (!wasTyping) {
                        chatRepository.updateTypingIndicator(conversationId, true, myName)
                    }
                }
            }
            typingStopJob = viewModelScope.launch {
                delay(TypingPresenceHelper.INACTIVITY_TIMEOUT_MS)
                stopTypingNow()
            }
        } else {
            stopTypingNow()
        }
    }

    fun stopTypingNow() {
        typingStopJob?.cancel()
        if (!isMarkedTyping) return
        isMarkedTyping = false
        lastTypingHeartbeatMs = 0L
        // Use non-cancellable app-level cleanup so exiting the chat / onCleared()
        // still deletes the remote typing doc even after viewModelScope cancels.
        val convId = conversationId
        PresenceSessionController.runNonCancellableCleanup {
            chatRepository.setParticipantTyping(convId, false, "", "")
            chatRepository.updateTypingIndicator(convId, false, "")
        }
    }

    override fun onCleared() {
        stopStaleTicker()
        draftSaveJob?.cancel()
        val version = draftVersion.incrementAndGet()
        val draftToFlush = _draftText.value
        val convId = conversationId
        PresenceSessionController.runNonCancellableCleanup {
            if (draftVersion.get() == version) {
                localPrefsStore.saveDraft(convId, draftToFlush)
            }
        }
        stopTypingNow()
        super.onCleared()
    }

    fun appendEmoji(emoji: String) {
        onDraftChanged(_draftText.value + emoji)
    }

    fun addPendingMedia(dataUris: List<String>) {
        _pendingMedia.value = (_pendingMedia.value + dataUris).take(6)
    }

    fun removePendingMedia(index: Int) {
        val list = _pendingMedia.value.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            _pendingMedia.value = list
        }
    }

    fun startReply(message: ChatMessage) {
        _editingMessage.value = null
        _replyingTo.value = message
    }

    fun startEdit(message: ChatMessage) {
        _replyingTo.value = null
        _editingMessage.value = message
        _draftText.value = message.body
    }

    fun cancelReplyOrEdit() {
        _replyingTo.value = null
        _editingMessage.value = null
    }

    fun clearBanner() {
        _bannerNotice.value = null
    }

    fun sendOrSave(fileName: String? = null) {
        if (_sending.value) return
        val snap = (uiState.value as? UiState.Success)?.data ?: return
        val conv = snap.conversation ?: return
        val myProfile = snap.myProfile ?: PublicProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = "You"
        )
        val editTarget = _editingMessage.value
        val text = _draftText.value.trim()
        val media = _pendingMedia.value

        if (editTarget != null) {
            if (text.isBlank()) return
            _sending.value = true
            viewModelScope.launch {
                val res = chatRepository.editMessage(conversationId, editTarget.id, text)
                _sending.value = false
                res.onSuccess {
                    stopTypingNow()
                    draftSaveJob?.cancel()
                    val clearVer = draftVersion.incrementAndGet()
                    _editingMessage.value = null
                    _draftText.value = ""
                    if (draftVersion.get() == clearVer) {
                        localPrefsStore.saveDraft(conversationId, "")
                    }
                }.onFailure {
                    _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't edit message. Please try again."), isError = true)
                }
            }
            return
        }

        if (text.isBlank() && media.isEmpty() && fileName.isNullOrBlank()) return
        val clientMessageId = "msg_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        val reply = _replyingTo.value

        // Stop typing and cancel any queued stale draft save immediately as the user taps Send
        stopTypingNow()
        draftSaveJob?.cancel()
        val clearVersion = draftVersion.incrementAndGet()
        _draftText.value = ""
        _pendingMedia.value = emptyList()
        _replyingTo.value = null
        _sending.value = true
        viewModelScope.launch {
            if (draftVersion.get() == clearVersion) {
                localPrefsStore.saveDraft(conversationId, "")
            }
            val res = chatRepository.sendMessage(
                conversation = conv,
                senderProfile = myProfile,
                body = text,
                mediaItems = media,
                fileName = fileName,
                replyTo = reply,
                clientMessageId = clientMessageId
            )
            _sending.value = false
            res.onSuccess {
                _failedMessages.value = _failedMessages.value - clientMessageId
            }.onFailure { err ->
                val friendly = friendlyUserMessage(err, "Couldn't send message. Tap to retry.")
                _failedMessages.value = _failedMessages.value + (
                    clientMessageId to FailedOutgoingMessage(
                        clientMessageId = clientMessageId,
                        body = text,
                        mediaItems = media,
                        fileName = fileName,
                        replyTo = reply,
                        errorText = friendly
                    )
                    )
                _bannerNotice.value = AppNotice(friendly, isError = true)
            }
        }
    }

    fun retryFailedMessage(clientMessageId: String) {
        val failed = _failedMessages.value[clientMessageId] ?: return
        val snap = (uiState.value as? UiState.Success)?.data ?: return
        val conv = snap.conversation ?: return
        val myProfile = snap.myProfile ?: PublicProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = "You"
        )
        _failedMessages.value = _failedMessages.value - clientMessageId
        viewModelScope.launch {
            val res = chatRepository.sendMessage(
                conversation = conv,
                senderProfile = myProfile,
                body = failed.body,
                messageType = failed.messageType,
                mediaItems = failed.mediaItems,
                fileName = failed.fileName,
                replyTo = failed.replyTo,
                viewOnce = failed.viewOnce,
                voiceDurationSec = failed.voiceDurationSec,
                clientMessageId = failed.clientMessageId // Reuses exact ID: zero duplicates!
            )
            res.onFailure { err ->
                val friendly = friendlyUserMessage(err, "Still couldn't send. Check your internet and tap to retry.")
                _failedMessages.value = _failedMessages.value + (clientMessageId to failed.copy(errorText = friendly))
                _bannerNotice.value = AppNotice(friendly, isError = true)
            }
        }
    }

    fun dismissFailedMessage(clientMessageId: String) {
        _failedMessages.value = _failedMessages.value - clientMessageId
    }

    fun sendCapturedMedia(dataUri: String, caption: String, viewOnce: Boolean) {
        if (_sending.value) return
        val snap = (uiState.value as? UiState.Success)?.data ?: return
        val conv = snap.conversation ?: return
        val myProfile = snap.myProfile ?: PublicProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = "You"
        )
        val clientMessageId = "msg_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        stopTypingNow()
        _sending.value = true
        viewModelScope.launch {
            val res = chatRepository.sendMessage(
                conversation = conv,
                senderProfile = myProfile,
                body = caption,
                mediaItems = listOf(dataUri),
                viewOnce = viewOnce,
                clientMessageId = clientMessageId
            )
            _sending.value = false
            res.onFailure { err ->
                val friendly = friendlyUserMessage(err, "Couldn't send photo. Please check your internet.")
                _failedMessages.value = _failedMessages.value + (
                    clientMessageId to FailedOutgoingMessage(
                        clientMessageId = clientMessageId,
                        body = caption,
                        mediaItems = listOf(dataUri),
                        viewOnce = viewOnce,
                        errorText = friendly
                    )
                    )
                _bannerNotice.value = AppNotice(friendly, isError = true)
            }
        }
    }

    fun sendSticker(sticker: String) {
        if (_sending.value) return
        val snap = (uiState.value as? UiState.Success)?.data ?: return
        val conv = snap.conversation ?: return
        val myProfile = snap.myProfile ?: PublicProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = "You"
        )
        val clientMessageId = "msg_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        stopTypingNow()
        _sending.value = true
        viewModelScope.launch {
            val res = chatRepository.sendMessage(
                conversation = conv,
                senderProfile = myProfile,
                body = sticker,
                messageType = "sticker",
                clientMessageId = clientMessageId
            )
            _sending.value = false
            res.onFailure {
                _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't send sticker. Please try again."), isError = true)
            }
        }
    }

    fun sendVoiceNote(audioDataUri: String, durationSec: Long) {
        if (_sending.value) return
        val snap = (uiState.value as? UiState.Success)?.data ?: return
        val conv = snap.conversation ?: return
        val myProfile = snap.myProfile ?: PublicProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = "You"
        )
        val clientMessageId = "msg_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        stopTypingNow()
        _sending.value = true
        viewModelScope.launch {
            val res = chatRepository.sendMessage(
                conversation = conv,
                senderProfile = myProfile,
                body = "",
                messageType = "voice",
                mediaItems = listOf(audioDataUri),
                voiceDurationSec = durationSec,
                clientMessageId = clientMessageId
            )
            _sending.value = false
            res.onFailure { err ->
                val friendly = friendlyUserMessage(err, "Couldn't send voice note. Please check your internet.")
                _failedMessages.value = _failedMessages.value + (
                    clientMessageId to FailedOutgoingMessage(
                        clientMessageId = clientMessageId,
                        body = "",
                        messageType = "voice",
                        mediaItems = listOf(audioDataUri),
                        voiceDurationSec = durationSec,
                        errorText = friendly
                    )
                    )
                _bannerNotice.value = AppNotice(friendly, isError = true)
            }
        }
    }

    fun markViewOnceOpened(message: ChatMessage) {
        if (message.viewOnceOpened) return
        viewModelScope.launch {
            chatRepository.markViewOnceOpened(conversationId, message.id)
        }
    }

    fun pinMessage(message: ChatMessage) {
        val snippet = when (message.messageType) {
            "view_once" -> "${message.senderName}: View-once photo"
            "voice" -> "${message.senderName}: Voice note (${message.voiceDurationSec}s)"
            else -> "${message.senderName}: ${message.body.ifBlank { "Shared media" }}"
        }.take(200)
        viewModelScope.launch {
            chatRepository.setPinnedMessage(conversationId, snippet)
                .onSuccess { _bannerNotice.value = AppNotice("Message pinned to top") }
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't pin message. Please try again."), isError = true) }
        }
    }

    fun unpinMessage() {
        viewModelScope.launch {
            chatRepository.setPinnedMessage(conversationId, "")
                .onSuccess { _bannerNotice.value = AppNotice("Pinned message removed") }
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't remove pin. Please try again."), isError = true) }
        }
    }

    fun setDisappearingHours(hours: Long) {
        viewModelScope.launch {
            chatRepository.setDisappearingHours(conversationId, hours)
                .onSuccess {
                    _bannerNotice.value = AppNotice(
                        when (hours) {
                            24L -> "Disappearing messages set to 24 hours"
                            168L -> "Disappearing messages set to 7 days"
                            else -> "Disappearing messages turned off"
                        }
                    )
                }
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't update timer. Please try again."), isError = true) }
        }
    }

    fun deleteMessage(message: ChatMessage) {
        viewModelScope.launch {
            chatRepository.deleteMessage(conversationId, message.id)
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't delete message. Please try again."), isError = true) }
        }
    }

    fun toggleReaction(message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            chatRepository.toggleReaction(conversationId, message, emoji)
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't add reaction. Please try again."), isError = true) }
        }
    }

    fun toggleBookmark(message: ChatMessage, currentlyBookmarked: Boolean) {
        viewModelScope.launch {
            chatRepository.toggleBookmark(conversationId, message, currentlyBookmarked)
                .onSuccess {
                    _bannerNotice.value = AppNotice(if (currentlyBookmarked) "Removed from bookmarks" else "Saved to bookmarks")
                }
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't update bookmark. Please try again."), isError = true) }
        }
    }

    fun reportMessage(message: ChatMessage, reason: String) {
        viewModelScope.launch {
            profileRepository.submitReport("message", message.id, reason)
                .onSuccess { _bannerNotice.value = AppNotice("Report submitted") }
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't submit report. Please try again."), isError = true) }
        }
    }

    fun markVisibleRead(messages: List<ChatMessage>) {
        val unreadIds = messages
            .filter { it.senderId != currentUserId && currentUserId !in it.readByUids }
            .map { it.id }
            .toSet()
        if (unreadIds.isEmpty() || unreadIds == lastMarkedReadIds) return
        lastMarkedReadIds = unreadIds
        viewModelScope.launch {
            chatRepository.markMessagesRead(conversationId, messages)
        }
    }

    fun updateWallpaperAndTheme(type: String, value: String, dim: Float, chatThemeKey: String) {
        viewModelScope.launch {
            chatRepository.updateChatPref(
                conversationId,
                mapOf(
                    "wallpaperType" to type,
                    "wallpaperValue" to value,
                    "wallpaperDim" to dim.toDouble().coerceIn(0.15, 0.80),
                    "chatTheme" to chatThemeKey.take(30)
                )
            ).onSuccess {
                _bannerNotice.value = AppNotice("Wallpaper & theme updated", isError = false)
            }.onFailure {
                _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't save wallpaper. Please check your internet."), isError = true)
            }
        }
    }

    fun updateMediaVisible(visible: Boolean) {
        viewModelScope.launch {
            chatRepository.updateChatPref(conversationId, mapOf("mediaVisible" to visible))
        }
    }

    fun toggleMute(muted: Boolean) {
        viewModelScope.launch {
            chatRepository.updateChatPref(conversationId, mapOf("muted" to muted))
        }
    }

    fun setLocked(locked: Boolean) {
        viewModelScope.launch {
            localPrefsStore.setChatLocked(conversationId, locked)
        }
    }

    fun blockContact(uid: String, name: String) {
        viewModelScope.launch {
            profileRepository.blockUser(uid, name)
                .onSuccess { _bannerNotice.value = AppNotice("$name blocked") }
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't block contact. Please try again."), isError = true) }
        }
    }

    fun reportUser(uid: String, reason: String) {
        viewModelScope.launch {
            profileRepository.submitReport("user", uid, reason)
                .onSuccess { _bannerNotice.value = AppNotice("Contact reported") }
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't report contact. Please try again."), isError = true) }
        }
    }

    fun updateGroupInfo(title: String, description: String) {
        viewModelScope.launch {
            chatRepository.updateGroupInfo(conversationId, title, description)
                .onSuccess { _bannerNotice.value = AppNotice("Group updated") }
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't update group. Please try again."), isError = true) }
        }
    }

    fun addGroupMember(profile: PublicProfile) {
        val conv = (uiState.value as? UiState.Success)?.data?.conversation ?: return
        viewModelScope.launch {
            chatRepository.addGroupMember(conv, profile)
                .onSuccess { _bannerNotice.value = AppNotice("Added ${profile.displayName}") }
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't add member. Please try again."), isError = true) }
        }
    }

    fun removeGroupMember(targetUid: String) {
        val conv = (uiState.value as? UiState.Success)?.data?.conversation ?: return
        viewModelScope.launch {
            chatRepository.removeGroupMember(conv, targetUid)
                .onSuccess { _bannerNotice.value = AppNotice("Member removed") }
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't remove member. Please try again."), isError = true) }
        }
    }

    fun toggleAdmin(targetUid: String) {
        val conv = (uiState.value as? UiState.Success)?.data?.conversation ?: return
        viewModelScope.launch {
            chatRepository.toggleGroupAdmin(conv, targetUid)
                .onSuccess { _bannerNotice.value = AppNotice("Role updated") }
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't update role. Please try again."), isError = true) }
        }
    }

    fun leaveGroup(onLeft: () -> Unit) {
        val conv = (uiState.value as? UiState.Success)?.data?.conversation ?: return
        viewModelScope.launch {
            chatRepository.leaveGroup(conv)
                .onSuccess { onLeft() }
                .onFailure { _bannerNotice.value = AppNotice(friendlyUserMessage(it, "Couldn't leave group. Please try again."), isError = true) }
        }
    }

    private companion object {
        const val TAG = "ChatRoomVM"
    }
}
