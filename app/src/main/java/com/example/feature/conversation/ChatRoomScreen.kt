package com.example.feature.conversation

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Reply
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.designsystem.BackgroundVariant
import com.example.core.designsystem.ChatWallpaperAndThemeSheet
import com.example.core.designsystem.ErrorBanner
import com.example.core.designsystem.GlassSurface
import com.example.core.designsystem.NovaBackground
import com.example.core.designsystem.NovaFilterChip
import com.example.feature.calculator.CalculatorAutoLock
import com.example.core.designsystem.RoundIconButton
import com.example.core.designsystem.SettingsRow
import com.example.core.designsystem.StatusBanner
import com.example.core.designsystem.UserAvatar
import com.example.core.media.ImageCompressionHelper
import com.example.core.media.VoiceNotePlayer
import com.example.core.media.VoiceNoteRecorder
import com.example.data.model.ChatMessage
import com.example.data.model.TimeFormatters
import com.example.data.model.UiState
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.NovaChatTheme
import com.example.ui.theme.NovaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val QuickReactionEmojis = listOf("❤️", "😂", "👍", "🔥", "😮", "🙏")
private val PickerEmojis = listOf(
    "😀", "😂", "🥰", "😎", "🤩", "🤔", "🙌", "👏",
    "❤️", "🔥", "✨", "🎉", "🚐", "🌴", "☕", "📸",
    "👍", "👎", "🙏", "💯", "🥳", "😴", "🤝", "💬"
)
private val ExpressiveStickers = listOf(
    "🔥", "🥳", "🫶", "💯", "🚀", "🌈", "😎", "🦋", "☕", "🎉", "👑", "✨"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRoomScreen(
    currentUserId: String,
    viewModel: ChatRoomViewModel,
    globalAppThemeKey: String = "mocha",
    onBack: () -> Unit,
    onOpenDetails: () -> Unit,
    onOpenCamera: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activeTypers by viewModel.activeTypers.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val failedMessages by viewModel.failedMessages.collectAsStateWithLifecycle()
    val draftText by viewModel.draftText.collectAsStateWithLifecycle()
    val replyingTo by viewModel.replyingTo.collectAsStateWithLifecycle()
    val editingMessage by viewModel.editingMessage.collectAsStateWithLifecycle()
    val pendingMedia by viewModel.pendingMedia.collectAsStateWithLifecycle()
    val sending by viewModel.sending.collectAsStateWithLifecycle()
    val bannerNotice by viewModel.bannerNotice.collectAsStateWithLifecycle()

    LaunchedEffect(bannerNotice) {
        val current = bannerNotice
        if (current != null && !current.isError) {
            delay(2800L)
            viewModel.clearBanner()
        }
    }

    var showEmojiStickerDrawer by remember { mutableStateOf(false) }
    var drawerTab by remember { mutableIntStateOf(0) } // 0 = Emojis, 1 = Stickers
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showWallpaperThemeSheet by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
    var viewingMediaItems by remember { mutableStateOf<List<String>?>(null) }
    var viewingViewOnceMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var moreMenuExpanded by remember { mutableStateOf(false) }

    // Real Voice Note Recorder & Player
    val voiceRecorder = remember { VoiceNoteRecorder(context) }
    val voicePlayer = remember { VoiceNotePlayer(context) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableLongStateOf(0L) }
    var playingVoiceMsgId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.stopAndDiscard()
            voicePlayer.stop()
        }
    }

    LaunchedEffect(isRecordingVoice) {
        if (isRecordingVoice) {
            recordingSeconds = 0L
            while (isRecordingVoice && recordingSeconds < 28L) {
                delay(1000L)
                recordingSeconds += 1L
            }
            if (isRecordingVoice) {
                isRecordingVoice = false
                val res = voiceRecorder.stopAndEncode()
                if (res != null) {
                    viewModel.sendVoiceNote(res.first, res.second)
                }
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (voiceRecorder.start()) {
                isRecordingVoice = true
            }
        }
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val compressed = uris.mapNotNull { ImageCompressionHelper.compressUriToDataUri(context, it) }
                if (compressed.isNotEmpty()) {
                    viewModel.addPendingMedia(compressed)
                }
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var fileName = "Document"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(nameIndex) ?: "Document"
                }
            }
            viewModel.sendOrSave(fileName = fileName)
        }
    }

    val snapshot = (uiState as? UiState.Success)?.data
    val pref = snapshot?.chatPref
    val wallpaperType = pref?.wallpaperType ?: "default"
    val wallpaperValue = pref?.wallpaperValue ?: ""
    val wallpaperDim = (pref?.wallpaperDim ?: 0.38).toFloat()
    val perChatThemeKey = pref?.chatTheme.orEmpty()
    val effectiveTheme = remember(perChatThemeKey, globalAppThemeKey) {
        AppThemePreset.fromKey(perChatThemeKey.ifBlank { globalAppThemeKey })
    }

    NovaChatTheme(themePreset = effectiveTheme) {
        NovaBackground(
            variant = BackgroundVariant.Chats,
            wallpaperType = wallpaperType,
            wallpaperValue = wallpaperValue,
            wallpaperDim = wallpaperDim
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding()
            ) {
                val conv = snapshot?.conversation
                val title = conv?.displayTitle(currentUserId, snapshot.profilesById) ?: "Chat"
                val avatarGrad = conv?.displayGradient(currentUserId, snapshot.profilesById) ?: "olive"
                val avatarData = conv?.displayAvatarData(currentUserId, snapshot.profilesById) ?: ""
                val otherUid = conv?.otherMemberUid(currentUserId)
                val otherProfile = otherUid?.let { snapshot?.profilesById?.get(it) }
                val otherPresence = otherProfile?.let {
                    com.example.core.firebase.PresenceHelper.evaluate(
                        onlineFlag = it.online,
                        lastHeartbeatAtMs = it.lastHeartbeatAt?.toDate()?.time ?: 0L,
                        lastSeenAtMs = it.lastSeenAt?.toDate()?.time ?: 0L
                    )
                }
                val subtitle = when {
                    conv == null -> ""
                    conv.isGroup() -> {
                        conv.memberUids.mapNotNull { uid ->
                            snapshot.profilesById[uid]?.displayName?.substringBefore(" ")
                                ?: conv.memberNames[uid]?.substringBefore(" ")
                        }.joinToString(", ").ifBlank { "${conv.memberUids.size} members" }
                    }
                    otherPresence != null -> otherPresence.label
                    else -> "Private notes"
                }

                DisposableEffect(Unit) {
                    onDispose {
                        viewModel.stopTypingNow()
                    }
                }

                // Header (NO Call icons — replaced with instant Wallpaper/Theme Studio + In-Chat Search!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back",
                            tint = NovaTheme.colors.textPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_header_profile_button")
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenDetails)
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatar(
                            name = title,
                            gradientKey = avatarGrad,
                            avatarData = avatarData,
                            size = 40.dp,
                            showOnlineDot = true,
                            online = conv?.isGroup() == false && otherPresence?.isOnline == true
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = NovaTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (subtitle.isNotBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NovaTheme.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Direct Chat Wallpaper & Theme Studio Button right in the chat box!
                    IconButton(
                        onClick = { showWallpaperThemeSheet = true },
                        modifier = Modifier.testTag("chat_wallpaper_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Palette,
                            contentDescription = "Chat wallpaper and theme",
                            tint = NovaTheme.colors.accentPeachLink,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // In-Chat Search Button
                    IconButton(
                        onClick = {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) searchQuery = ""
                        },
                        modifier = Modifier.testTag("chat_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search messages",
                            tint = if (showSearchBar) NovaTheme.colors.accentOrange else NovaTheme.colors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { moreMenuExpanded = true },
                            modifier = Modifier.testTag("chat_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "Chat options",
                                tint = NovaTheme.colors.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = moreMenuExpanded,
                            onDismissRequest = { moreMenuExpanded = false },
                            containerColor = NovaTheme.colors.blackCard
                        ) {
                            DropdownMenuItem(
                                text = { Text("Wallpaper & theme", color = NovaTheme.colors.textPrimary) },
                                onClick = {
                                    moreMenuExpanded = false
                                    showWallpaperThemeSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Camera Studio", color = NovaTheme.colors.textPrimary) },
                                onClick = {
                                    moreMenuExpanded = false
                                    onOpenCamera()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Chat details & media", color = NovaTheme.colors.textPrimary) },
                                onClick = {
                                    moreMenuExpanded = false
                                    onOpenDetails()
                                }
                            )
                        }
                    }
                }

                // Inline In-Chat Search Bar
                AnimatedVisibility(visible = showSearchBar) {
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        cornerRadius = 16.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search in this chat...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = NovaTheme.colors.textMuted
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = NovaTheme.colors.textPrimary),
                                    cursorBrush = SolidColor(NovaTheme.colors.accentOrange),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("chat_search_input")
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    tint = NovaTheme.colors.textMuted,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { searchQuery = "" }
                                )
                            }
                        }
                    }
                }

                // Pinned Message Banner (WhatsApp style)
                if (!conv?.pinnedMessageText.isNullOrBlank()) {
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        cornerRadius = 14.dp,
                        fillColor = NovaTheme.colors.blackCard.copy(alpha = 0.72f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PushPin,
                                contentDescription = "Pinned message",
                                tint = NovaTheme.colors.accentOrange,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = conv?.pinnedMessageText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Unpin message",
                                tint = NovaTheme.colors.textMuted,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { viewModel.unpinMessage() }
                            )
                        }
                    }
                }

                // Disappearing Messages Indicator Pill
                if ((conv?.disappearingHours ?: 0L) > 0L) {
                    val label = if (conv?.disappearingHours == 24L) {
                        "Disappearing messages: 24 hours"
                    } else {
                        "Disappearing messages: 7 days"
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(NovaTheme.colors.blackCard.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = null,
                            tint = NovaTheme.colors.accentPeachLink,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaTheme.colors.accentPeachLink
                        )
                    }
                }

                bannerNotice?.let { notice ->
                    StatusBanner(
                        message = notice.message,
                        isError = notice.isError
                    )
                }

                // Slim real-time connection state pill (hidden when cleanly Connected)
                if (connectionStatus != com.example.core.firebase.ConnectionStatus.CONNECTED) {
                    val connColor = when (connectionStatus) {
                        com.example.core.firebase.ConnectionStatus.OFFLINE -> NovaTheme.colors.destructive
                        else -> NovaTheme.colors.accentPeachLink
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(vertical = 3.dp)
                            .testTag("chat_connection_pill")
                            .clip(RoundedCornerShape(12.dp))
                            .background(NovaTheme.colors.blackCard.copy(alpha = 0.78f))
                            .border(1.dp, connColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(connColor)
                        )
                        Text(
                            text = connectionStatus.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = connColor
                        )
                    }
                }

                // Messages Area (clipped so peeking typing avatars emerge cleanly from the bottom-left edge)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds()
                ) {
                    when (uiState) {
                        is UiState.Loading -> {
                            com.example.core.designsystem.MessageListSkeleton(
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        is UiState.Error -> {
                            ErrorBanner(
                                message = (uiState as UiState.Error).message,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        is UiState.Success -> {
                            val data = (uiState as UiState.Success).data
                            val allMessages = data.messages
                            val convKey = data.conversation?.id.orEmpty()
                            val displayedMessages = remember(allMessages, searchQuery) {
                                if (searchQuery.isBlank()) allMessages
                                else allMessages.filter {
                                    it.body.contains(searchQuery, ignoreCase = true) ||
                                        it.senderName.contains(searchQuery, ignoreCase = true)
                                }
                            }
                            val hasEarlierMessages = searchQuery.isBlank() && data.hasMoreMessages
                            val failedList = remember(failedMessages, currentUserId) {
                                failedMessages.values.sortedBy { it.createdAt.seconds }
                            }
                            val listState = rememberLazyListState()
                            val headerOffset = if (hasEarlierMessages) 1 else 0
                            val totalListItems = headerOffset + displayedMessages.size + failedList.size

                            var hasInitialPositioned by remember(convKey) { mutableStateOf(false) }
                            var prevSnapshot by remember(convKey) { mutableStateOf<MessageScrollSnapshot?>(null) }
                            var newMessagesWhileScrolledUp by remember(convKey) { mutableIntStateOf(0) }
                            var pendingPrependAnchor by remember(convKey) { mutableStateOf<Pair<String, Int>?>(null) }
                            var wasLoadingOlder by remember(convKey) { mutableStateOf(false) }

                            val isNearBottom by remember {
                                derivedStateOf {
                                    val info = listState.layoutInfo
                                    val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                                    ChatScrollLogic.isNearBottom(lastVisible, info.totalItemsCount)
                                }
                            }

                            val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
                            var prevImeBottomPx by remember(convKey) { mutableIntStateOf(0) }
                            LaunchedEffect(imeBottomPx) {
                                if (
                                    ChatScrollLogic.shouldAnchorOnImeOpen(
                                        previousImeBottomPx = prevImeBottomPx,
                                        currentImeBottomPx = imeBottomPx,
                                        hasInitialPositioned = hasInitialPositioned,
                                        isNearBottom = isNearBottom,
                                        isSearchActive = searchQuery.isNotBlank(),
                                        totalListItems = totalListItems
                                    )
                                ) {
                                    listState.scrollToItem((totalListItems - 1).coerceAtLeast(0))
                                }
                                prevImeBottomPx = imeBottomPx
                            }

                            LaunchedEffect(data.loadingOlderMessages) {
                                if (
                                    ChatScrollLogic.shouldClearPendingPrepend(
                                        wasLoading = wasLoadingOlder,
                                        isLoading = data.loadingOlderMessages,
                                        hasPendingAnchor = pendingPrependAnchor != null
                                    )
                                ) {
                                    pendingPrependAnchor = null
                                }
                                wasLoadingOlder = data.loadingOlderMessages
                            }

                            LaunchedEffect(isNearBottom) {
                                if (isNearBottom && newMessagesWhileScrolledUp > 0) {
                                    newMessagesWhileScrolledUp = 0
                                }
                            }

                            val currentSnapshot = remember(displayedMessages) {
                                ChatScrollLogic.snapshotOf(displayedMessages)
                            }

                            // Deterministic scroll positioning: instant scrollToItem on initial open
                            // (NO upward fly-in animation!), preserved reading position when scrolled up.
                            LaunchedEffect(convKey, currentSnapshot, searchQuery, failedList.size) {
                                val anchor = pendingPrependAnchor
                                val prev = prevSnapshot
                                val wasPrepended = anchor != null &&
                                    prev != null &&
                                    currentSnapshot.count > prev.count &&
                                    currentSnapshot.lastMessageKey == prev.lastMessageKey
                                if (wasPrepended) {
                                    val anchorMsgIdx = displayedMessages.indexOfFirst {
                                        ChatScrollLogic.messageKey(it) == anchor.first
                                    }
                                    if (anchorMsgIdx >= 0) {
                                        listState.scrollToItem(
                                            index = headerOffset + anchorMsgIdx,
                                            scrollOffset = anchor.second
                                        )
                                    }
                                    pendingPrependAnchor = null
                                    prevSnapshot = currentSnapshot
                                    return@LaunchedEffect
                                }

                                val action = ChatScrollLogic.decide(
                                    hasInitialPositioned = hasInitialPositioned,
                                    previous = prev,
                                    current = currentSnapshot,
                                    isNearBottom = isNearBottom,
                                    currentUserId = currentUserId,
                                    isSearchActive = searchQuery.isNotBlank()
                                )
                                val targetIndex = (totalListItems - 1).coerceAtLeast(0)
                                when (action) {
                                    ScrollAction.SNAP_TO_BOTTOM -> {
                                        if (totalListItems > 0) {
                                            listState.scrollToItem(targetIndex)
                                        }
                                        hasInitialPositioned = true
                                        newMessagesWhileScrolledUp = 0
                                    }
                                    ScrollAction.ANIMATE_TO_BOTTOM -> {
                                        if (totalListItems > 0) {
                                            listState.animateScrollToItem(targetIndex)
                                        }
                                        newMessagesWhileScrolledUp = 0
                                    }
                                    ScrollAction.SHOW_NEW_MESSAGE_PILL -> {
                                        val delta = (currentSnapshot.count - (prev?.count ?: currentSnapshot.count))
                                            .coerceAtLeast(1)
                                        newMessagesWhileScrolledUp += delta
                                    }
                                    ScrollAction.NONE -> Unit
                                }
                                if (displayedMessages.isNotEmpty() && searchQuery.isBlank()) {
                                    if (isNearBottom || !hasInitialPositioned) {
                                        viewModel.markVisibleRead(allMessages)
                                    }
                                }
                                prevSnapshot = currentSnapshot
                            }

                            if (displayedMessages.isEmpty() && failedList.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    GlassSurface(
                                        modifier = Modifier.padding(horizontal = 32.dp),
                                        cornerRadius = 20.dp
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = if (searchQuery.isNotBlank()) "No matching messages" else "Start the conversation",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = NovaTheme.colors.textPrimary
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = if (searchQuery.isNotBlank()) {
                                                    "Try searching another keyword."
                                                } else {
                                                    "Send a message, voice note, sticker, or View-Once snap. Tap the palette icon above to customize this chat wallpaper!"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = NovaTheme.colors.textSecondary
                                            )
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("chat_messages_list"),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 12.dp,
                                        bottom = if (activeTypers.isAnyoneTyping) 64.dp else 12.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (hasEarlierMessages) {
                                        item(key = "load_earlier_messages", contentType = "load_more") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = if (data.loadingOlderMessages) {
                                                        "Loading earlier messages..."
                                                    } else {
                                                        "Load earlier messages"
                                                    },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = NovaTheme.colors.accentPeachLink,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(NovaTheme.colors.blackCard.copy(alpha = 0.72f))
                                                        .border(1.dp, NovaTheme.colors.glassBorder, RoundedCornerShape(14.dp))
                                                        .clickable(enabled = !data.loadingOlderMessages) {
                                                            val firstItem = listState.layoutInfo.visibleItemsInfo
                                                                .firstOrNull { it.key is String && it.key != "load_earlier_messages" }
                                                            val anchorKey = firstItem?.key as? String
                                                                ?: displayedMessages.firstOrNull()?.let(ChatScrollLogic::messageKey)
                                                            if (anchorKey != null) {
                                                                val anchorOffset = if (firstItem != null) {
                                                                    (-firstItem.offset).coerceAtLeast(0)
                                                                } else 0
                                                                pendingPrependAnchor = anchorKey to anchorOffset
                                                            }
                                                            viewModel.loadOlderMessages()
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                                )
                                            }
                                        }
                                    }

                                    itemsIndexed(
                                        displayedMessages,
                                        key = { _, msg -> ChatScrollLogic.messageKey(msg) },
                                        contentType = { _, msg ->
                                            when {
                                                msg.deleted -> "deleted"
                                                msg.messageType.isNotBlank() -> msg.messageType
                                                msg.mediaItems.isNotEmpty() -> "media"
                                                else -> "text"
                                            }
                                        }
                                    ) { index, message ->
                                        val prev = displayedMessages.getOrNull(index - 1)
                                        val next = displayedMessages.getOrNull(index + 1)
                                        val showTimeSeparator = prev == null ||
                                            ((message.createdAt?.seconds ?: 0L) - (prev.createdAt?.seconds ?: 0L)) > 240L
                                        val isFirstInRun = prev == null || prev.senderId != message.senderId || showTimeSeparator
                                        val isLastInRun = next == null || next.senderId != message.senderId
                                        val isOutgoing = message.senderId == currentUserId
                                        val isPendingWrite = message.id in data.pendingWriteIds ||
                                            (message.clientMessageId.isNotBlank() && message.clientMessageId in data.pendingWriteIds)
                                        val deliveryState = ChatScrollLogic.resolveDeliveryState(
                                            message = message,
                                            hasPendingWrites = isPendingWrite,
                                            isFailed = false
                                        )

                                        if (showTimeSeparator) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = TimeFormatters.messageClock(message.createdAt),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NovaTheme.colors.textMuted,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color.Black.copy(alpha = 0.35f))
                                                        .padding(horizontal = 10.dp, vertical = 3.dp)
                                                )
                                            }
                                        }

                                        MessageBubbleRow(
                                            message = message,
                                            isOutgoing = isOutgoing,
                                            isGroup = data.conversation?.isGroup() == true,
                                            showSenderName = !isOutgoing && data.conversation?.isGroup() == true && isFirstInRun,
                                            showAvatar = !isOutgoing && isLastInRun,
                                            senderAvatarData = data.profilesById[message.senderId]?.avatarData ?: "",
                                            isBookmarked = message.id in data.bookmarkedMessageIds,
                                            isPlayingVoice = playingVoiceMsgId == message.id,
                                            highlightQuery = searchQuery,
                                            deliveryState = deliveryState,
                                            onLongPress = { selectedMessageForActions = message },
                                            onSwipeReply = { viewModel.startReply(message) },
                                            onOpenMedia = { items -> viewingMediaItems = items },
                                            onOpenViewOnce = { msg ->
                                                viewingViewOnceMsg = msg
                                                viewModel.markViewOnceOpened(msg)
                                            },
                                            onTogglePlayVoice = { msg ->
                                                val audioUri = msg.mediaItems.firstOrNull()
                                                if (playingVoiceMsgId == msg.id) {
                                                    voicePlayer.stop()
                                                    playingVoiceMsgId = null
                                                } else if (!audioUri.isNullOrBlank()) {
                                                    playingVoiceMsgId = msg.id
                                                    voicePlayer.play(
                                                        dataUri = audioUri,
                                                        onCompleted = { playingVoiceMsgId = null },
                                                        onError = { playingVoiceMsgId = null }
                                                    )
                                                }
                                            }
                                        )
                                    }

                                    // Failed outgoing messages with safe idempotent retry
                                    itemsIndexed(
                                        failedList,
                                        key = { _, item -> "failed_${item.clientMessageId}" },
                                        contentType = { _, _ -> "failed_message" }
                                    ) { _, failed ->
                                        val fakeMsg = ChatMessage(
                                            id = failed.clientMessageId,
                                            conversationId = convKey,
                                            senderId = currentUserId,
                                            senderName = data.myProfile?.displayName ?: "You",
                                            clientMessageId = failed.clientMessageId,
                                            body = failed.body.ifBlank {
                                                when (failed.messageType) {
                                                    "voice" -> "Voice note (${failed.voiceDurationSec}s)"
                                                    else -> failed.fileName ?: "Attachment"
                                                }
                                            },
                                            messageType = failed.messageType,
                                            mediaItems = failed.mediaItems,
                                            createdAt = failed.createdAt
                                        )
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.End
                                        ) {
                                            MessageBubbleRow(
                                                message = fakeMsg,
                                                isOutgoing = true,
                                                isGroup = data.conversation?.isGroup() == true,
                                                showSenderName = false,
                                                showAvatar = false,
                                                senderAvatarData = "",
                                                isBookmarked = false,
                                                isPlayingVoice = false,
                                                highlightQuery = "",
                                                deliveryState = MessageDeliveryState.FAILED,
                                                onRetrySend = { viewModel.retryFailedMessage(failed.clientMessageId) },
                                                onLongPress = { viewModel.dismissFailedMessage(failed.clientMessageId) },
                                                onSwipeReply = {},
                                                onOpenMedia = {},
                                                onOpenViewOnce = {},
                                                onTogglePlayVoice = {}
                                            )
                                            Row(
                                                modifier = Modifier.padding(top = 2.dp, end = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Not sent • Tap to retry",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NovaTheme.colors.destructive,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable { viewModel.retryFailedMessage(failed.clientMessageId) }
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                                Text(
                                                    text = "Dismiss",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NovaTheme.colors.textMuted,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable { viewModel.dismissFailedMessage(failed.clientMessageId) }
                                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Subtle floating pill when new messages arrive while user is scrolled up
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = newMessagesWhileScrolledUp > 0 && !isNearBottom,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 16.dp, bottom = 12.dp)
                                ) {
                                    Text(
                                        text = if (newMessagesWhileScrolledUp == 1) {
                                            "New message ↓"
                                        } else {
                                            "$newMessagesWhileScrolledUp new messages ↓"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.Black,
                                        modifier = Modifier
                                            .testTag("chat_new_messages_pill")
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(NovaTheme.colors.accentOrange)
                                            .clickable {
                                                newMessagesWhileScrolledUp = 0
                                                scope.launch {
                                                    if (totalListItems > 0) {
                                                        listState.animateScrollToItem((totalListItems - 1).coerceAtLeast(0))
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Snapchat-style bottom-peeking animated typing avatars (no bubble or text!)
                    TypingPeekRow(
                        displayState = activeTypers,
                        modifier = Modifier.align(Alignment.BottomStart)
                    )
                }

                // Reply / Edit Banner
                if (replyingTo != null || editingMessage != null) {
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        cornerRadius = 14.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (editingMessage != null) "Editing message" else "Replying to ${replyingTo?.senderName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NovaTheme.colors.accentPeachLink
                                )
                                Text(
                                    text = (editingMessage?.body ?: replyingTo?.body ?: "").ifBlank { "Attachment" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NovaTheme.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { viewModel.cancelReplyOrEdit() }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Cancel",
                                    tint = NovaTheme.colors.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Pending Media Strip
                if (pendingMedia.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pendingMedia.forEachIndexed { idx, dataUri ->
                            val bmp = rememberDecodedDataUri(dataUri, maxDimPx = 192)
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, NovaTheme.colors.glassBorderStrong, RoundedCornerShape(12.dp))
                            ) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = "Pending attachment",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .clickable { viewModel.removePendingMedia(idx) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Remove photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Composer Bar (Normal OR Active Voice Recording Bar!)
                val canSend = draftText.isNotBlank() || pendingMedia.isNotEmpty()
                if (isRecordingVoice) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassSurface(
                            modifier = Modifier.weight(1f),
                            cornerRadius = 28.dp,
                            fillColor = NovaTheme.colors.blackCard.copy(alpha = 0.85f),
                            borderColor = NovaTheme.colors.unreadBadge.copy(alpha = 0.6f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(NovaTheme.colors.unreadBadge)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Recording voice note  ${TimeFormatters.formatDuration(recordingSeconds)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NovaTheme.colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Cancel voice recording",
                                    tint = NovaTheme.colors.textMuted,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable {
                                            isRecordingVoice = false
                                            voiceRecorder.stopAndDiscard()
                                        }
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("composer_send_voice_button")
                                .clip(CircleShape)
                                .background(NovaTheme.colors.accentOrange)
                                .clickable {
                                    isRecordingVoice = false
                                    scope.launch {
                                        val res = voiceRecorder.stopAndEncode()
                                        if (res != null) {
                                            viewModel.sendVoiceNote(res.first, res.second)
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send voice note",
                                tint = Color.Black,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassSurface(
                            modifier = Modifier.weight(1f),
                            cornerRadius = 28.dp,
                            fillColor = NovaTheme.colors.blackCard.copy(alpha = 0.62f),
                            borderColor = NovaTheme.colors.glassBorderStrong
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { showEmojiStickerDrawer = !showEmojiStickerDrawer },
                                    modifier = Modifier.testTag("composer_emoji_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.EmojiEmotions,
                                        contentDescription = "Emojis and stickers",
                                        tint = if (showEmojiStickerDrawer) NovaTheme.colors.accentOrange else NovaTheme.colors.textMuted,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 8.dp)
                                ) {
                                    if (draftText.isEmpty()) {
                                        Text(
                                            text = "Type here",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = NovaTheme.colors.textMuted
                                        )
                                    }
                                    BasicTextField(
                                        value = draftText,
                                        onValueChange = viewModel::onDraftChanged,
                                        maxLines = 4,
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                                            color = NovaTheme.colors.textPrimary
                                        ),
                                        cursorBrush = SolidColor(NovaTheme.colors.accentOrange),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("composer_text_input")
                                    )
                                }
                                IconButton(
                                    onClick = onOpenCamera,
                                    modifier = Modifier.testTag("composer_camera_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CameraAlt,
                                        contentDescription = "Camera Studio",
                                        tint = NovaTheme.colors.textSecondary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                if (!canSend) {
                                    IconButton(
                                        onClick = {
                                            val hasMic = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasMic) {
                                                if (voiceRecorder.start()) {
                                                    isRecordingVoice = true
                                                }
                                            } else {
                                                CalculatorAutoLock.suppressNextAutoLock()
                                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                        modifier = Modifier.testTag("composer_mic_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Mic,
                                            contentDescription = "Record voice note",
                                            tint = NovaTheme.colors.accentPeachLink,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // 50dp round + / Send button
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .testTag(if (canSend) "composer_send_button" else "composer_attach_button")
                                .clip(CircleShape)
                                .background(
                                    if (canSend) NovaTheme.colors.accentOrange else NovaTheme.colors.blackCard.copy(alpha = 0.72f)
                                )
                                .border(1.dp, NovaTheme.colors.glassBorderStrong, CircleShape)
                                .clickable(enabled = !sending) {
                                    if (canSend) {
                                        viewModel.sendOrSave()
                                    } else {
                                        showAttachmentSheet = true
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (sending) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.Black,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (canSend) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Add,
                                    contentDescription = if (canSend) "Send message" else "Attachments",
                                    tint = if (canSend) Color.Black else NovaTheme.colors.textPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                // Tabbed Emoji & Big Stickers Drawer
                AnimatedVisibility(visible = showEmojiStickerDrawer) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NovaTheme.colors.blackCard)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NovaFilterChip(
                                label = "Emojis",
                                selected = drawerTab == 0,
                                onClick = { drawerTab = 0 },
                                modifier = Modifier.weight(1f)
                            )
                            NovaFilterChip(
                                label = "Stickers",
                                selected = drawerTab == 1,
                                onClick = { drawerTab = 1 },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (drawerTab == 0) {
                            PickerEmojis.chunked(8).forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    row.forEach { emoji ->
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .clickable { viewModel.appendEmoji(emoji) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = emoji, fontSize = 22.sp)
                                        }
                                    }
                                }
                            }
                        } else {
                            ExpressiveStickers.chunked(6).forEach { row ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    row.forEach { sticker ->
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(NovaTheme.colors.glassFill)
                                                .clickable {
                                                    viewModel.sendSticker(sticker)
                                                    showEmojiStickerDrawer = false
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = sticker, fontSize = 30.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Chat Box Wallpaper & Theme Studio Sheet
        if (showWallpaperThemeSheet) {
            ChatWallpaperAndThemeSheet(
                currentWallpaperType = wallpaperType,
                currentWallpaperValue = wallpaperValue,
                currentWallpaperDim = wallpaperDim,
                currentChatTheme = perChatThemeKey,
                globalAppThemeKey = globalAppThemeKey,
                onApplyWallpaperAndTheme = { type, value, dim, themeKey ->
                    viewModel.updateWallpaperAndTheme(type, value, dim, themeKey)
                },
                onDismiss = { showWallpaperThemeSheet = false }
            )
        }

        // Attachment Sheet
        if (showAttachmentSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAttachmentSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = NovaTheme.colors.blackCard
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "Share in chat",
                        style = MaterialTheme.typography.titleMedium,
                        color = NovaTheme.colors.textPrimary,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    SettingsRow(
                        icon = Icons.Outlined.CameraAlt,
                        title = "Camera Studio",
                        subtitle = "Filters, draw, stickers & View-Once snaps",
                        onClick = {
                            showAttachmentSheet = false
                            onOpenCamera()
                        }
                    )
                    SettingsRow(
                        icon = Icons.Outlined.PhotoLibrary,
                        title = "Photos & PhotoStack",
                        subtitle = "Pick up to 5 photos from gallery",
                        onClick = {
                            showAttachmentSheet = false
                            CalculatorAutoLock.suppressNextAutoLock()
                            multiPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    SettingsRow(
                        icon = Icons.Outlined.AttachFile,
                        title = "Documents",
                        subtitle = "Share a file name reference",
                        onClick = {
                            showAttachmentSheet = false
                            CalculatorAutoLock.suppressNextAutoLock()
                            documentPicker.launch(arrayOf("*/*"))
                        }
                    )
                    SettingsRow(
                        icon = Icons.Outlined.Wallpaper,
                        title = "Chat Wallpaper & Theme",
                        subtitle = "Picture wallpapers, dimming & bubble colors",
                        onClick = {
                            showAttachmentSheet = false
                            showWallpaperThemeSheet = true
                        }
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }

        // Message Long-Press Context Sheet
        selectedMessageForActions?.let { msg ->
            val isOwn = msg.senderId == currentUserId
            val isBookmarked = snapshot?.bookmarkedMessageIds?.contains(msg.id) == true
            ModalBottomSheet(
                onDismissRequest = { selectedMessageForActions = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = NovaTheme.colors.blackCard
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        QuickReactionEmojis.forEach { emoji ->
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(NovaTheme.colors.glassFill)
                                    .clickable {
                                        viewModel.toggleReaction(msg, emoji)
                                        selectedMessageForActions = null
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 22.sp)
                            }
                        }
                    }
                    SettingsRow(
                        icon = Icons.Outlined.Reply,
                        title = "Reply",
                        onClick = {
                            viewModel.startReply(msg)
                            selectedMessageForActions = null
                        }
                    )
                    if (!msg.deleted) {
                        SettingsRow(
                            icon = Icons.Outlined.PushPin,
                            title = "Pin to top of chat",
                            onClick = {
                                viewModel.pinMessage(msg)
                                selectedMessageForActions = null
                            }
                        )
                    }
                    if (msg.body.isNotBlank() && !msg.deleted) {
                        SettingsRow(
                            icon = Icons.Outlined.ContentCopy,
                            title = "Copy text",
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Message", msg.body))
                                selectedMessageForActions = null
                            }
                        )
                    }
                    SettingsRow(
                        icon = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                        title = if (isBookmarked) "Remove bookmark" else "Bookmark message",
                        onClick = {
                            viewModel.toggleBookmark(msg, isBookmarked)
                            selectedMessageForActions = null
                        }
                    )
                    if (isOwn && !msg.deleted && msg.messageType == "text") {
                        SettingsRow(
                            icon = Icons.Outlined.Edit,
                            title = "Edit message",
                            onClick = {
                                viewModel.startEdit(msg)
                                selectedMessageForActions = null
                            }
                        )
                    }
                    if (isOwn && !msg.deleted) {
                        SettingsRow(
                            icon = Icons.Outlined.DeleteOutline,
                            title = "Delete message",
                            tint = NovaTheme.colors.destructive,
                            onClick = {
                                viewModel.deleteMessage(msg)
                                selectedMessageForActions = null
                            }
                        )
                    }
                    if (!isOwn) {
                        SettingsRow(
                            icon = Icons.Outlined.Flag,
                            title = "Report message",
                            tint = NovaTheme.colors.destructive,
                            onClick = {
                                viewModel.reportMessage(msg, "Reported by conversation participant")
                                selectedMessageForActions = null
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }

        // Full-Screen Ephemeral View-Once Viewer Dialog
        viewingViewOnceMsg?.let { msg ->
            val bmp = msg.mediaItems.firstOrNull()?.let { rememberDecodedDataUri(it, maxDimPx = 1024) }
            Dialog(
                onDismissRequest = { viewingViewOnceMsg = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .clickable { viewingViewOnceMsg = null }
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "View once photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = msg.senderName,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            Text(
                                text = "View-once photo • Disappears when closed",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTheme.colors.accentPeachLink
                            )
                        }
                        RoundIconButton(
                            icon = Icons.Outlined.Close,
                            contentDescription = "Close view once photo",
                            onClick = { viewingViewOnceMsg = null }
                        )
                    }
                    if (msg.body.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(20.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = msg.body,
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Full-screen Media Viewer Dialog
        viewingMediaItems?.let { items ->
            Dialog(onDismissRequest = { viewingMediaItems = null }) {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    fillColor = NovaTheme.colors.blackCard
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (items.size > 1) "${items.size} shared photos" else "Shared photo",
                                style = MaterialTheme.typography.titleSmall,
                                color = NovaTheme.colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewingMediaItems = null }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Close viewer",
                                    tint = NovaTheme.colors.textPrimary
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items.forEach { dataUri ->
                                val bmp = rememberDecodedDataUri(dataUri, maxDimPx = 1024)
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = "Shared photo",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .widthIn(max = 290.dp)
                                            .height(340.dp)
                                            .clip(RoundedCornerShape(16.dp))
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
