package com.example.feature.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.designsystem.BackgroundVariant
import com.example.core.designsystem.BlackCard
import com.example.core.designsystem.ChatWallpaperAndThemeSheet
import com.example.core.designsystem.ConfirmationDialog
import com.example.core.designsystem.ErrorBanner
import com.example.core.designsystem.GlassTextField
import com.example.core.designsystem.NovaBackground
import com.example.core.designsystem.PrimaryButton
import com.example.core.designsystem.RoundIconButton
import com.example.core.designsystem.SettingsRow
import com.example.core.designsystem.StatCard
import com.example.core.designsystem.StatusBanner
import com.example.core.designsystem.ToggleRow
import com.example.core.designsystem.UserAvatar
import com.example.core.security.BiometricLockHelper
import com.example.data.model.BookmarkItem
import com.example.data.model.Conversation
import com.example.data.model.TimeFormatters
import com.example.data.model.UiState
import com.example.feature.conversation.ChatRoomViewModel
import com.example.ui.theme.NovaTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactProfileScreen(
    currentUserId: String,
    viewModel: ChatRoomViewModel,
    allConversations: List<Conversation>,
    bookmarks: List<BookmarkItem>,
    allProfiles: Map<String, com.example.data.model.PublicProfile> = emptyMap(),
    globalAppThemeKey: String = "mocha",
    onOpenAddMember: () -> Unit = {},
    onBack: () -> Unit,
    onLeftGroup: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val bannerNotice by viewModel.bannerNotice.collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(bannerNotice) {
        val current = bannerNotice
        if (current != null && !current.isError) {
            kotlinx.coroutines.delay(2800L)
            viewModel.clearBanner()
        }
    }

    var showMediaGallery by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showWallpaperSheet by remember { mutableStateOf(false) }
    var showDisappearingSheet by remember { mutableStateOf(false) }
    var showBlockConfirm by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showEditGroupSheet by remember { mutableStateOf(false) }
    var showAddMemberSheet by remember { mutableStateOf(false) }
    var showLeaveGroupConfirm by remember { mutableStateOf(false) }

    val snapshot = (uiState as? UiState.Success)?.data
    val conv = snapshot?.conversation
    val isGroup = conv?.isGroup() == true
    val otherUid = conv?.otherMemberUid(currentUserId)
    val otherProfile = otherUid?.let { snapshot?.profilesById?.get(it) }
    val displayName = conv?.displayTitle(currentUserId, snapshot.profilesById) ?: "Details"
    val gradient = conv?.displayGradient(currentUserId, snapshot.profilesById) ?: "caramel"
    val avatarData = conv?.displayAvatarData(currentUserId, snapshot.profilesById) ?: ""

    val sharedMedia = remember(snapshot?.messages) {
        snapshot?.messages
            ?.filter { !it.deleted && it.mediaItems.isNotEmpty() }
            ?.flatMap { it.mediaItems }
            .orEmpty()
    }
    val groupsInCommon = remember(allConversations, otherUid, isGroup) {
        if (isGroup) {
            conv?.memberUids?.size ?: 0
        } else if (otherUid != null) {
            allConversations.count { it.isGroup() && otherUid in it.memberUids }
        } else {
            allConversations.count { it.isGroup() }
        }
    }
    val chatBookmarks = remember(bookmarks, conv?.id) {
        bookmarks.filter { it.conversationId == conv?.id }
    }
    val pref = snapshot?.chatPref
    val isAdmin = isGroup && (currentUserId in (conv?.adminUids.orEmpty()))

    NovaBackground(variant = BackgroundVariant.Profile) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // Top bar matching Page 6: Round Back & More buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundIconButton(
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Back",
                    onClick = onBack,
                    tag = "contact_profile_back"
                )
                RoundIconButton(
                    icon = Icons.Outlined.MoreVert,
                    contentDescription = "Options",
                    onClick = { if (isAdmin) showEditGroupSheet = true else showWallpaperSheet = true },
                    tag = "contact_profile_more"
                )
            }

            bannerNotice?.let { notice ->
                Spacer(modifier = Modifier.height(8.dp))
                StatusBanner(
                    message = notice.message,
                    isError = notice.isError
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Centered Large Avatar + Accent Presence Dot + Name + Active line (Page 6 exact layout)
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val presenceState = otherProfile?.let {
                    com.example.core.firebase.PresenceHelper.evaluate(
                        onlineFlag = it.online,
                        lastHeartbeatAtMs = it.lastHeartbeatAt?.toDate()?.time ?: 0L,
                        lastSeenAtMs = it.lastSeenAt?.toDate()?.time ?: 0L
                    )
                }
                UserAvatar(
                    name = displayName,
                    gradientKey = gradient,
                    avatarData = avatarData,
                    size = 96.dp,
                    showOnlineDot = true,
                    online = !isGroup && (presenceState?.isOnline == true)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = NovaTheme.colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                val statusLine = when {
                    isGroup -> conv?.description?.takeIf { it.isNotBlank() } ?: "${conv?.memberUids?.size ?: 0} members"
                    otherProfile != null && presenceState != null -> "@${otherProfile.username} • ${presenceState.label}"
                    else -> "Personal encrypted workspace"
                }
                Text(
                    text = statusLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaTheme.colors.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Three Glass Stat Cards computed from real Firestore data (Page 6 exact layout)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCard(
                    label = "Messages",
                    value = (snapshot?.messages?.size ?: conv?.messageCount?.toInt() ?: 0).toString(),
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = if (isGroup) "Members" else "Groups",
                    value = groupsInCommon.toString(),
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Media",
                    value = sharedMedia.size.toString(),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // BlackCard: Media and photos with 4-tile preview + "+N" overflow (Page 6 exact layout)
            BlackCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_media_header")
                        .clickable { showMediaGallery = true },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Media and photos",
                        style = MaterialTheme.typography.titleSmall,
                        color = NovaTheme.colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open media gallery",
                        tint = NovaTheme.colors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                if (sharedMedia.isEmpty()) {
                    Text(
                        text = "Photos shared in this conversation will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NovaTheme.colors.textMuted
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val previewSlice = sharedMedia.take(4)
                        previewSlice.forEachIndexed { idx, dataUri ->
                            val bmp = com.example.feature.conversation.rememberDecodedDataUri(dataUri, maxDimPx = 256)
                            val overflow = if (idx == 3 && sharedMedia.size > 4) sharedMedia.size - 4 else 0
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(NovaTheme.colors.glassFill)
                                    .clickable { showMediaGallery = true },
                                contentAlignment = Alignment.Center
                            ) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = "Shared media tile",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                if (overflow > 0) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.52f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "+$overflow",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                        repeat((4 - previewSlice.size).coerceAtLeast(0)) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // BlackCard 2: Notification, Media visibility, Bookmarked, Lock Chat toggle (Page 6 exact layout)
            BlackCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                ToggleRow(
                    icon = Icons.Outlined.Notifications,
                    title = "Notification",
                    checked = !(pref?.muted ?: false),
                    onCheckedChange = { enabled -> viewModel.toggleMute(!enabled) },
                    tag = "profile_notification_toggle"
                )
                ToggleRow(
                    icon = Icons.Outlined.Image,
                    title = "Media visibility",
                    checked = pref?.mediaVisible ?: true,
                    onCheckedChange = { visible -> viewModel.updateMediaVisible(visible) },
                    tag = "profile_media_visibility_toggle"
                )
                SettingsRow(
                    icon = Icons.Outlined.BookmarkBorder,
                    title = "Bookmarked",
                    subtitle = "${chatBookmarks.size} saved",
                    onClick = { showBookmarksSheet = true },
                    tag = "profile_bookmarked_row"
                )
                ToggleRow(
                    icon = Icons.Outlined.Lock,
                    title = "Lock Chat",
                    checked = snapshot?.isLocked ?: false,
                    onCheckedChange = { wantLock ->
                        BiometricLockHelper.authenticate(
                            context = context,
                            title = if (wantLock) "Lock conversation" else "Unlock conversation",
                            subtitle = "Verify your identity to update Lock Chat",
                            onSuccess = { viewModel.setLocked(wantLock) },
                            onFailure = {}
                        )
                    },
                    tag = "profile_lock_chat_toggle"
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Group Members Card (for Group chats only)
            if (isGroup && conv != null) {
                BlackCard(contentPadding = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Members (${conv.memberUids.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = NovaTheme.colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (isAdmin) {
                            TextButton(
                                onClick = {
                                    onOpenAddMember()
                                    showAddMemberSheet = true
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.GroupAdd,
                                    contentDescription = "Add member",
                                    tint = NovaTheme.colors.accentPeachLink,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add", color = NovaTheme.colors.accentPeachLink)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    conv.memberUids.forEach { memberUid ->
                        val prof = snapshot.profilesById[memberUid]
                        val memberName = prof?.displayName ?: conv.memberNames[memberUid] ?: "Member"
                        val memberIsAdmin = memberUid in conv.adminUids
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(
                                name = memberName,
                                gradientKey = prof?.avatarGradient ?: "caramel",
                                avatarData = prof?.avatarData ?: "",
                                size = 38.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (memberUid == currentUserId) "$memberName (You)" else memberName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = NovaTheme.colors.textPrimary
                                )
                                if (memberIsAdmin) {
                                    Text(
                                        text = "Admin",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaTheme.colors.accentPeachLink
                                    )
                                }
                            }
                            if (isAdmin && memberUid != currentUserId) {
                                TextButton(onClick = { viewModel.toggleAdmin(memberUid) }) {
                                    Text(
                                        text = if (memberIsAdmin) "Demote" else "Make admin",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaTheme.colors.textSecondary
                                    )
                                }
                                TextButton(onClick = { viewModel.removeGroupMember(memberUid) }) {
                                    Text(
                                        text = "Remove",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaTheme.colors.destructive
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // BlackCard 3: Wallpaper & Theme, Disappearing Messages, Block / Leave, Report
            BlackCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                SettingsRow(
                    icon = Icons.Outlined.Wallpaper,
                    title = "Wallpaper & Chat Theme",
                    subtitle = when (pref?.wallpaperType) {
                        "picture" -> "Picture wallpaper"
                        "image" -> "Custom photo"
                        "preset" -> "Gradient preset"
                        "color" -> "Solid color"
                        else -> "Default theme"
                    },
                    onClick = { showWallpaperSheet = true },
                    tag = "profile_wallpaper_row"
                )
                SettingsRow(
                    icon = Icons.Outlined.Timer,
                    title = "Disappearing messages",
                    subtitle = when (conv?.disappearingHours ?: 0L) {
                        24L -> "24 hours"
                        168L -> "7 days"
                        else -> "Off"
                    },
                    onClick = { showDisappearingSheet = true },
                    tag = "profile_disappearing_row"
                )
                if (isGroup && isAdmin) {
                    SettingsRow(
                        icon = Icons.Outlined.Edit,
                        title = "Edit group info",
                        onClick = { showEditGroupSheet = true }
                    )
                }
                if (isGroup) {
                    SettingsRow(
                        icon = Icons.AutoMirrored.Rounded.ExitToApp,
                        title = "Leave group",
                        tint = NovaTheme.colors.destructive,
                        onClick = { showLeaveGroupConfirm = true },
                        tag = "profile_leave_group_row"
                    )
                } else if (otherUid != null) {
                    SettingsRow(
                        icon = Icons.Outlined.Block,
                        title = "Block contact",
                        tint = NovaTheme.colors.destructive,
                        onClick = { showBlockConfirm = true },
                        tag = "profile_block_row"
                    )
                    SettingsRow(
                        icon = Icons.Outlined.Flag,
                        title = "Report contact",
                        tint = NovaTheme.colors.destructive,
                        onClick = { showReportDialog = true },
                        tag = "profile_report_row"
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Media Gallery Sheet
    if (showMediaGallery) {
        ModalBottomSheet(
            onDismissRequest = { showMediaGallery = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NovaTheme.colors.blackCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Media Gallery (${sharedMedia.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = NovaTheme.colors.textPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (sharedMedia.isEmpty()) {
                    Text(
                        text = "No shared media yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NovaTheme.colors.textMuted,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                    ) {
                        items(
                            items = sharedMedia,
                            key = { "${it.length}_${it.hashCode()}" },
                            contentType = { "media_tile" }
                        ) { dataUri ->
                            val bmp = com.example.feature.conversation.rememberDecodedDataUri(dataUri, maxDimPx = 256)
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(NovaTheme.colors.glassFill)
                            ) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = "Gallery image",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Bookmarks Sheet
    if (showBookmarksSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBookmarksSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NovaTheme.colors.blackCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Bookmarked messages",
                    style = MaterialTheme.typography.titleMedium,
                    color = NovaTheme.colors.textPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (chatBookmarks.isEmpty()) {
                    Text(
                        text = "Long-press any message in the chat to bookmark it here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NovaTheme.colors.textMuted,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    chatBookmarks.forEach { bm ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(NovaTheme.colors.glassFill)
                                .padding(14.dp)
                        ) {
                            Text(
                                text = bm.senderName,
                                style = MaterialTheme.typography.labelMedium,
                                color = NovaTheme.colors.accentPeachLink
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = bm.previewText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = NovaTheme.colors.textPrimary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Per-Chat Wallpaper & Theme Studio Sheet
    if (showWallpaperSheet) {
        ChatWallpaperAndThemeSheet(
            currentWallpaperType = pref?.wallpaperType ?: "default",
            currentWallpaperValue = pref?.wallpaperValue ?: "",
            currentWallpaperDim = (pref?.wallpaperDim ?: 0.38).toFloat(),
            currentChatTheme = pref?.chatTheme ?: "",
            globalAppThemeKey = globalAppThemeKey,
            onApplyWallpaperAndTheme = { type, value, dim, themeKey ->
                viewModel.updateWallpaperAndTheme(type, value, dim, themeKey)
            },
            onDismiss = { showWallpaperSheet = false }
        )
    }

    // Disappearing Messages Timer Sheet
    if (showDisappearingSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDisappearingSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NovaTheme.colors.blackCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Disappearing messages",
                    style = MaterialTheme.typography.titleLarge,
                    color = NovaTheme.colors.textPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Choose how long new messages stay visible in this conversation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaTheme.colors.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                listOf(
                    0L to "Off",
                    24L to "24 hours (Snapchat & WhatsApp style)",
                    168L to "7 days"
                ).forEach { (hours, label) ->
                    SettingsRow(
                        icon = Icons.Outlined.Timer,
                        title = label,
                        tint = if ((conv?.disappearingHours ?: 0L) == hours) NovaTheme.colors.accentPeachLink else NovaTheme.colors.textPrimary,
                        onClick = {
                            viewModel.setDisappearingHours(hours)
                            showDisappearingSheet = false
                        }
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Edit Group Info Sheet
    if (showEditGroupSheet && conv != null) {
        var title by remember { mutableStateOf(conv.title) }
        var desc by remember { mutableStateOf(conv.description) }
        ModalBottomSheet(
            onDismissRequest = { showEditGroupSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NovaTheme.colors.blackCard
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Edit group info", style = MaterialTheme.typography.titleMedium, color = NovaTheme.colors.textPrimary)
                Spacer(modifier = Modifier.height(14.dp))
                GlassTextField("Group name", title, { title = it.take(80) }, "Group name")
                Spacer(modifier = Modifier.height(10.dp))
                GlassTextField("Description", desc, { desc = it.take(240) }, "About this group")
                Spacer(modifier = Modifier.height(18.dp))
                PrimaryButton(
                    text = "Save changes",
                    enabled = title.isNotBlank(),
                    onClick = {
                        viewModel.updateGroupInfo(title, desc)
                        showEditGroupSheet = false
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Add Group Member Sheet
    if (showAddMemberSheet && conv != null && snapshot != null) {
        val candidatePool = if (allProfiles.isNotEmpty()) allProfiles else snapshot.profilesById
        val candidates = candidatePool.values.filter { it.userId !in conv.memberUids }
        ModalBottomSheet(
            onDismissRequest = { showAddMemberSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NovaTheme.colors.blackCard
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Add member", style = MaterialTheme.typography.titleMedium, color = NovaTheme.colors.textPrimary)
                Spacer(modifier = Modifier.height(12.dp))
                if (candidates.isEmpty()) {
                    Text("All discoverable users are already in this group.", color = NovaTheme.colors.textMuted)
                } else {
                    candidates.forEach { user ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.addGroupMember(user)
                                    showAddMemberSheet = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(user.displayName, user.avatarGradient, user.avatarData, size = 40.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(user.displayName, color = NovaTheme.colors.textPrimary, style = MaterialTheme.typography.titleSmall)
                                Text("@${user.username}", color = NovaTheme.colors.textMuted, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showBlockConfirm && otherUid != null) {
        ConfirmationDialog(
            title = "Block $displayName?",
            body = "You won't see them in search and they won't be able to message you.",
            confirmText = "Block",
            destructive = true,
            onConfirm = {
                viewModel.blockContact(otherUid, displayName)
                showBlockConfirm = false
            },
            onDismiss = { showBlockConfirm = false }
        )
    }

    if (showReportDialog && otherUid != null) {
        ConfirmationDialog(
            title = "Report $displayName?",
            body = "This submits an abuse report to Nova Chat moderation.",
            confirmText = "Submit report",
            destructive = true,
            onConfirm = {
                viewModel.reportUser(otherUid, "Reported from contact profile")
                showReportDialog = false
            },
            onDismiss = { showReportDialog = false }
        )
    }

    if (showLeaveGroupConfirm) {
        ConfirmationDialog(
            title = "Leave $displayName?",
            body = "You will stop receiving messages from this group.",
            confirmText = "Leave group",
            destructive = true,
            onConfirm = {
                showLeaveGroupConfirm = false
                viewModel.leaveGroup(onLeft = onLeftGroup)
            },
            onDismiss = { showLeaveGroupConfirm = false }
        )
    }
}
