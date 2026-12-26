package com.example.feature.profile

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.AppThemePickerSheet
import com.example.core.designsystem.BlackCard
import com.example.core.designsystem.ConfirmationDialog
import com.example.core.designsystem.GlassTextField
import com.example.core.designsystem.GlobalThemeBackground
import com.example.core.designsystem.PrimaryButton
import com.example.core.designsystem.RoundIconButton
import com.example.core.designsystem.SettingsRow
import com.example.core.designsystem.StatCard
import com.example.core.designsystem.ToggleRow
import com.example.core.designsystem.UserAvatar
import com.example.core.media.ImageCompressionHelper
import com.example.core.notifications.DiscreetNotificationHelper
import com.example.data.model.UiState
import com.example.feature.avatar.SnapAvatarConfig
import com.example.feature.avatar.SnapAvatarFromConfig
import com.example.feature.avatar.SnapAvatarStudioSheet
import com.example.feature.calculator.CalculatorAutoLock
import com.example.feature.chats.ChatsUiSnapshot
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.AvatarGradients
import com.example.ui.theme.NovaTheme
import com.example.ui.theme.avatarBrushFor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyProfileScreen(
    uiState: UiState<ChatsUiSnapshot>,
    onUpdateProfile: (
        displayName: String,
        username: String,
        bio: String,
        gradient: String,
        avatarData: String?,
        discoverable: Boolean
    ) -> Unit,
    onUpdatePrivateSettings: (notificationsEnabled: Boolean, readReceiptsEnabled: Boolean) -> Unit,
    onUnblockUser: (String) -> Unit,
    onUpdateAvatar: (config: SnapAvatarConfig, useAsProfilePhoto: Boolean, renderedDataUri: String?) -> Unit = { _, _, _ -> },
    onSignOut: () -> Unit,
    currentThemeKey: String = "mocha",
    currentThemeBg: GlobalThemeBackground = GlobalThemeBackground(),
    onApplyTheme: (themeKey: String, bgType: String, bgValue: String, bgDim: Float) -> Unit = { _, _, _, _ -> },
    contentBottomPadding: PaddingValues = PaddingValues(bottom = 110.dp)
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val data = (uiState as? UiState.Success)?.data
    val profile = data?.myProfile
    val privateUser = data?.privateUser

    var showEditSheet by remember { mutableStateOf(false) }
    var showAvatarStudio by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showBlockedSheet by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val totalMessages = remember(data?.conversations) {
        data?.conversations?.sumOf { it.messageCount } ?: 0L
    }
    val totalGroups = remember(data?.conversations) {
        data?.conversations?.count { it.isGroup() } ?: 0
    }
    val totalMedia = remember(data?.conversations) {
        data?.conversations?.sumOf { it.mediaCount } ?: 0L
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = 14.dp,
                bottom = contentBottomPadding.calculateBottomPadding()
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Profile",
                style = MaterialTheme.typography.headlineMedium,
                color = NovaTheme.colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            RoundIconButton(
                icon = Icons.Outlined.Edit,
                contentDescription = "Edit profile",
                onClick = { showEditSheet = true },
                tag = "my_profile_edit_button"
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Centered Avatar + Online Dot + Name + Username/Bio (Page 6 layout reused!)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            UserAvatar(
                name = profile?.displayName ?: "Nova User",
                gradientKey = profile?.avatarGradient ?: "caramel",
                avatarData = profile?.avatarData ?: "",
                size = 96.dp,
                showOnlineDot = true,
                online = true
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = profile?.displayName ?: "Nova User",
                style = MaterialTheme.typography.titleLarge,
                color = NovaTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "@${profile?.username ?: "nova"} • ${profile?.bio?.ifBlank { "Online" } ?: "Online"}",
                style = MaterialTheme.typography.bodySmall,
                color = NovaTheme.colors.textSecondary
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        // 3 Glass Stat Cards computed from real Firestore data
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(label = "Messages", value = totalMessages.toString(), modifier = Modifier.weight(1f))
            StatCard(label = "Groups", value = totalGroups.toString(), modifier = Modifier.weight(1f))
            StatCard(label = "Media", value = totalMedia.toString(), modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(16.dp))

        // BlackCard 1: Profile & Appearance Settings
        BlackCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("my_profile_avatar_row")
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showAvatarStudio = true }
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SnapAvatarFromConfig(
                    encodedConfig = profile?.avatarConfig,
                    fallbackSeed = profile?.userId?.ifBlank { profile.displayName } ?: "nova",
                    size = 42.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "My Avatar",
                        style = MaterialTheme.typography.bodyLarge,
                        color = NovaTheme.colors.textPrimary
                    )
                    Text(
                        text = "Customize cartoon avatar or keep photo",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.textMuted
                    )
                }
                Text(
                    text = "Style",
                    style = MaterialTheme.typography.labelMedium,
                    color = NovaTheme.colors.accentPeachLink
                )
            }
            SettingsRow(
                icon = Icons.Outlined.Palette,
                title = "App Theme & Colors",
                subtitle = buildString {
                    append(AppThemePreset.fromKey(currentThemeKey).displayName)
                    when (currentThemeBg.type) {
                        "image" -> append(" • Custom photo")
                        "picture" -> append(" • Picture theme")
                    }
                },
                onClick = { showThemeSheet = true },
                tag = "my_profile_theme_row"
            )
            SettingsRow(
                icon = Icons.Outlined.Edit,
                title = "Edit profile",
                subtitle = "Display name, @username, bio & photo",
                onClick = { showEditSheet = true },
                tag = "my_profile_edit_row"
            )
            ToggleRow(
                icon = Icons.Outlined.Notifications,
                title = "Notifications",
                checked = privateUser?.notificationsEnabled ?: true,
                onCheckedChange = { enabled ->
                    if (enabled &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !DiscreetNotificationHelper.hasNotificationPermission(context)
                    ) {
                        CalculatorAutoLock.suppressNextAutoLock()
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    onUpdatePrivateSettings(enabled, privateUser?.readReceiptsEnabled ?: true)
                },
                tag = "my_profile_notifications_toggle"
            )
            ToggleRow(
                icon = Icons.Outlined.PrivacyTip,
                title = "Read receipts",
                checked = privateUser?.readReceiptsEnabled ?: true,
                onCheckedChange = { enabled ->
                    onUpdatePrivateSettings(privateUser?.notificationsEnabled ?: true, enabled)
                },
                tag = "my_profile_receipts_toggle"
            )
            ToggleRow(
                icon = Icons.Outlined.Visibility,
                title = "Discoverable by username",
                checked = profile?.discoverable ?: true,
                onCheckedChange = { discoverable ->
                    if (profile != null) {
                        onUpdateProfile(
                            profile.displayName,
                            profile.username,
                            profile.bio,
                            profile.avatarGradient,
                            null,
                            discoverable
                        )
                    }
                },
                tag = "my_profile_discoverable_toggle"
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // BlackCard 2: Bookmarks, Blocked Users, Log Out
        BlackCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
            SettingsRow(
                icon = Icons.Outlined.BookmarkBorder,
                title = "Bookmarked messages",
                subtitle = "${data?.bookmarks?.size ?: 0} saved",
                onClick = { showBookmarksSheet = true },
                tag = "my_profile_bookmarks_row"
            )
            SettingsRow(
                icon = Icons.Outlined.Block,
                title = "Blocked users",
                subtitle = "${data?.blockedUsers?.size ?: 0} blocked",
                onClick = { showBlockedSheet = true },
                tag = "my_profile_blocked_row"
            )
            SettingsRow(
                icon = Icons.AutoMirrored.Rounded.Logout,
                title = "Log out",
                tint = NovaTheme.colors.destructive,
                onClick = { showSignOutConfirm = true },
                tag = "my_profile_logout_row"
            )
        }
    }

    // Edit Profile Sheet
    if (showEditSheet && profile != null) {
        var name by remember { mutableStateOf(profile.displayName) }
        var username by remember { mutableStateOf(profile.username) }
        var bio by remember { mutableStateOf(profile.bio) }
        var selectedGradient by remember { mutableStateOf(profile.avatarGradient) }
        var pickedAvatarData by remember { mutableStateOf<String?>(null) }

        val avatarPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) {
                scope.launch {
                    pickedAvatarData = ImageCompressionHelper.compressUriToDataUri(context, uri)
                }
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showEditSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NovaTheme.colors.blackCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text("Edit profile", style = MaterialTheme.typography.titleLarge, color = NovaTheme.colors.textPrimary)
                Spacer(modifier = Modifier.height(16.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    UserAvatar(
                        name = name.ifBlank { profile.displayName },
                        gradientKey = selectedGradient,
                        avatarData = pickedAvatarData ?: profile.avatarData,
                        size = 64.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    TextButton(
                        onClick = {
                            CalculatorAutoLock.suppressNextAutoLock()
                            avatarPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Text("Change photo", color = NovaTheme.colors.accentPeachLink)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                // Gradient palette selector
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AvatarGradients.keys.take(6).forEach { key ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(avatarBrushFor(key))
                                .border(
                                    width = if (selectedGradient == key) 2.dp else 0.dp,
                                    color = NovaTheme.colors.textPrimary,
                                    shape = CircleShape
                                )
                                .clickable { selectedGradient = key }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))

                GlassTextField("Display name", name, { name = it.take(60) }, "Your name")
                Spacer(modifier = Modifier.height(10.dp))
                GlassTextField(
                    label = "Username",
                    value = username,
                    onValueChange = { username = it.lowercase().replace(Regex("[^a-z0-9._]"), "").take(30) },
                    placeholder = "username"
                )
                Spacer(modifier = Modifier.height(10.dp))
                GlassTextField("Bio", bio, { bio = it.take(200) }, "Say something about yourself")
                Spacer(modifier = Modifier.height(18.dp))
                PrimaryButton(
                    text = "Save profile",
                    enabled = name.isNotBlank() && username.length >= 3,
                    onClick = {
                        onUpdateProfile(name, username, bio, selectedGradient, pickedAvatarData, profile.discoverable)
                        showEditSheet = false
                    },
                    tag = "save_profile_button"
                )
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // All Bookmarks Sheet
    if (showBookmarksSheet) {
        val allBookmarks = data?.bookmarks.orEmpty()
        ModalBottomSheet(
            onDismissRequest = { showBookmarksSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NovaTheme.colors.blackCard
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Bookmarked messages", style = MaterialTheme.typography.titleMedium, color = NovaTheme.colors.textPrimary)
                Spacer(modifier = Modifier.height(12.dp))
                if (allBookmarks.isEmpty()) {
                    Text("No bookmarked messages yet.", color = NovaTheme.colors.textMuted)
                } else {
                    allBookmarks.forEach { bm ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(NovaTheme.colors.glassFill)
                                .padding(14.dp)
                        ) {
                            Text(bm.senderName, style = MaterialTheme.typography.labelMedium, color = NovaTheme.colors.accentPeachLink)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(bm.previewText, style = MaterialTheme.typography.bodyMedium, color = NovaTheme.colors.textPrimary)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Blocked Users Sheet
    if (showBlockedSheet) {
        val blocked = data?.blockedUsers.orEmpty()
        ModalBottomSheet(
            onDismissRequest = { showBlockedSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NovaTheme.colors.blackCard
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Blocked users", style = MaterialTheme.typography.titleMedium, color = NovaTheme.colors.textPrimary)
                Spacer(modifier = Modifier.height(12.dp))
                if (blocked.isEmpty()) {
                    Text("You haven't blocked anyone.", color = NovaTheme.colors.textMuted)
                } else {
                    blocked.forEach { user ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = user.blockedName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = NovaTheme.colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onUnblockUser(user.blockedUid) }) {
                                Text("Unblock", color = NovaTheme.colors.accentPeachLink)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showAvatarStudio) {
        val currentConfig = remember(profile?.avatarConfig, profile?.userId) {
            SnapAvatarConfig.decode(
                profile?.avatarConfig,
                fallbackSeed = profile?.userId?.ifBlank { profile.displayName } ?: "nova"
            )
        }
        SnapAvatarStudioSheet(
            initialConfig = currentConfig,
            initiallyUseAsPhoto = profile?.avatarData.isNullOrBlank(),
            onSaveAvatar = onUpdateAvatar,
            onDismiss = { showAvatarStudio = false }
        )
    }

    if (showThemeSheet) {
        AppThemePickerSheet(
            currentThemeKey = currentThemeKey,
            currentBgType = currentThemeBg.type,
            currentBgValue = currentThemeBg.value,
            currentBgDim = currentThemeBg.dim,
            onApplyTheme = onApplyTheme,
            onDismiss = { showThemeSheet = false }
        )
    }

    if (showSignOutConfirm) {
        ConfirmationDialog(
            title = "Log out of Nova Chat?",
            body = "You can sign back in anytime with your Google account to restore your chats.",
            confirmText = "Log out",
            destructive = true,
            onConfirm = {
                showSignOutConfirm = false
                onSignOut()
            },
            onDismiss = { showSignOutConfirm = false }
        )
    }
}
