package com.example.core.designsystem

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.media.ImageCompressionHelper
import com.example.feature.calculator.CalculatorAutoLock
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.CuratedPictureWallpapers
import com.example.ui.theme.NovaChatTheme
import com.example.ui.theme.NovaTheme
import com.example.ui.theme.WallpaperPresets
import com.example.ui.theme.WallpaperSolidColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatWallpaperAndThemeSheet(
    currentWallpaperType: String,
    currentWallpaperValue: String,
    currentWallpaperDim: Float,
    currentChatTheme: String,
    globalAppThemeKey: String,
    onApplyWallpaperAndTheme: (
        wallpaperType: String,
        wallpaperValue: String,
        wallpaperDim: Float,
        chatThemeKey: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Pictures, 1 = Gradients & Colors, 2 = Chat Theme
    var draftType by remember { mutableStateOf(currentWallpaperType) }
    var draftValue by remember { mutableStateOf(currentWallpaperValue) }
    var draftDim by remember { mutableFloatStateOf(currentWallpaperDim.coerceIn(0.15f, 0.78f)) }
    var draftThemeKey by remember { mutableStateOf(currentChatTheme) }

    val activePreviewTheme = remember(draftThemeKey, globalAppThemeKey) {
        AppThemePreset.fromKey(draftThemeKey.ifBlank { globalAppThemeKey })
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val dataUri = ImageCompressionHelper.compressUriToDataUri(context, uri)
                if (dataUri != null) {
                    draftType = "image"
                    draftValue = dataUri
                }
            }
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chat Wallpaper & Theme",
                        style = MaterialTheme.typography.titleLarge,
                        color = NovaTheme.colors.textPrimary
                    )
                    Text(
                        text = "Customize this chat box with picture art, dimming & bubble colors",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.textMuted
                    )
                }
                TextButton(
                    onClick = {
                        draftType = "default"
                        draftValue = ""
                        draftDim = 0.38f
                        draftThemeKey = ""
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = "Reset",
                        tint = NovaTheme.colors.accentPeachLink,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset", color = NovaTheme.colors.accentPeachLink)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Live Mini Chat Box Preview!
            NovaChatTheme(themePreset = activePreviewTheme) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, NovaTheme.colors.glassBorderStrong, RoundedCornerShape(20.dp))
                ) {
                    NovaBackground(
                        variant = BackgroundVariant.Chats,
                        wallpaperType = draftType,
                        wallpaperValue = draftValue,
                        wallpaperDim = draftDim
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Sample incoming bubble
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(NovaTheme.colors.receivedBubble)
                                    .border(1.dp, NovaTheme.colors.receivedBubbleBorder, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "This new wallpaper looks so clean ✨",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NovaTheme.colors.textPrimary
                                )
                            }

                            // Sample outgoing bubble
                            Box(
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(NovaTheme.colors.sentBubble)
                                    .border(1.dp, NovaTheme.colors.glassBorderStrong, RoundedCornerShape(18.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Wait till you see the ${activePreviewTheme.displayName} bubbles!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NovaTheme.colors.textPrimary
                                )
                            }

                            // Dimming badge
                            Text(
                                text = "Preview • ${activePreviewTheme.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTheme.colors.accentPeachLink,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Segmented Tabs: Pictures | Gradients & Colors | Theme
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NovaFilterChip(
                    label = "Pictures",
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f),
                    tag = "wp_tab_pictures"
                )
                NovaFilterChip(
                    label = "Colors",
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f),
                    tag = "wp_tab_colors"
                )
                NovaFilterChip(
                    label = "Themes",
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    modifier = Modifier.weight(1f),
                    tag = "wp_tab_themes"
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            when (selectedTab) {
                0 -> {
                    // Curated Picture Wallpapers Horizontal Gallery + My Photos picker
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CuratedPictureWallpapers.forEach { item ->
                            val isSelected = draftType == "picture" && draftValue == item.key
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(96.dp)
                                    .testTag("wp_picture_${item.key}")
                                    .clickable {
                                        draftType = "picture"
                                        draftValue = item.key
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.65f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) NovaTheme.colors.accentOrange else NovaTheme.colors.glassBorder,
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                ) {
                                    Image(
                                        painter = painterResource(id = item.drawableRes),
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(NovaTheme.colors.accentOrange),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = "Selected",
                                                tint = Color.Black,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) NovaTheme.colors.accentPeachLink else NovaTheme.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Gallery Photo Picker Tile
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(96.dp)
                                .testTag("wp_pick_gallery")
                                .clickable {
                                    CalculatorAutoLock.suppressNextAutoLock()
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.65f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(NovaTheme.colors.glassFillElevated)
                                    .border(
                                        width = if (draftType == "image") 2.5.dp else 1.dp,
                                        color = if (draftType == "image") NovaTheme.colors.accentOrange else NovaTheme.colors.glassBorderStrong,
                                        shape = RoundedCornerShape(16.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhotoLibrary,
                                        contentDescription = "Pick from gallery",
                                        tint = NovaTheme.colors.accentPeachLink,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "My Photo",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaTheme.colors.textPrimary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Gallery",
                                style = MaterialTheme.typography.labelMedium,
                                color = NovaTheme.colors.textSecondary
                            )
                        }
                    }

                    // Dimming Slider (WhatsApp-style Wallpaper Dimming!)
                    if (draftType == "picture" || draftType == "image") {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Wallpaper dimming",
                                style = MaterialTheme.typography.labelMedium,
                                color = NovaTheme.colors.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${(draftDim * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = NovaTheme.colors.accentPeachLink
                            )
                        }
                        Slider(
                            value = draftDim,
                            onValueChange = { draftDim = it },
                            valueRange = 0.15f..0.75f,
                            colors = SliderDefaults.colors(
                                thumbColor = NovaTheme.colors.accentOrange,
                                activeTrackColor = NovaTheme.colors.accentOrange,
                                inactiveTrackColor = NovaTheme.colors.glassFillElevated
                            ),
                            modifier = Modifier.testTag("wp_dim_slider")
                        )
                    }
                }

                1 -> {
                    Text(
                        text = "Atmospheric Gradients",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WallpaperPresets.entries.forEach { (key, stops) ->
                            val isSelected = draftType == "preset" && draftValue == key
                            Box(
                                modifier = Modifier
                                    .size(width = 68.dp, height = 88.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Brush.verticalGradient(stops))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) NovaTheme.colors.accentOrange else NovaTheme.colors.glassBorder,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable {
                                        draftType = "preset"
                                        draftValue = key
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Solid Dark Colors",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WallpaperSolidColors.forEach { (label, hex) ->
                            val isSelected = draftType == "color" && draftValue == hex
                            val colorObj = remember(hex) { Color(android.graphics.Color.parseColor(hex)) }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable {
                                    draftType = "color"
                                    draftValue = hex
                                }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(colorObj)
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) NovaTheme.colors.accentOrange else NovaTheme.colors.glassBorderStrong,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NovaTheme.colors.textMuted
                                )
                            }
                        }
                    }
                }

                2 -> {
                    Text(
                        text = "Bubble & Accent Theme for this chat",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    AppThemePreset.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { preset ->
                                val isSelected = activePreviewTheme == preset
                                ThemePresetCard(
                                    preset = preset,
                                    selected = isSelected,
                                    onClick = { draftThemeKey = preset.key },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            PrimaryButton(
                text = "Apply to this chat",
                onClick = {
                    onApplyWallpaperAndTheme(draftType, draftValue, draftDim, draftThemeKey)
                    onDismiss()
                },
                tag = "wp_apply_button"
            )
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppThemePickerSheet(
    currentThemeKey: String,
    currentBgType: String = "none",
    currentBgValue: String = "",
    currentBgDim: Float = 0.45f,
    onApplyTheme: (themeKey: String, bgType: String, bgValue: String, bgDim: Float) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var draftThemeKey by remember { mutableStateOf(currentThemeKey) }
    var draftBgType by remember { mutableStateOf(currentBgType) }
    var draftBgValue by remember { mutableStateOf(currentBgValue) }
    var draftBgDim by remember { mutableFloatStateOf(currentBgDim.coerceIn(0.15f, 0.78f)) }
    var pickerError by remember { mutableStateOf<String?>(null) }

    val active = remember(draftThemeKey) { AppThemePreset.fromKey(draftThemeKey) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val dataUri = ImageCompressionHelper.compressUriToDataUri(context, uri)
                if (dataUri != null) {
                    pickerError = null
                    draftBgType = "image"
                    draftBgValue = dataUri
                } else {
                    pickerError = "Couldn't load that photo. Please try choosing another image."
                }
            }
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Theme & Colors",
                        style = MaterialTheme.typography.titleLarge,
                        color = NovaTheme.colors.textPrimary
                    )
                    Text(
                        text = "${AppThemePreset.entries.size} dark themes & custom background photo",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.textMuted
                    )
                }
                TextButton(
                    onClick = {
                        draftThemeKey = AppThemePreset.Mocha.key
                        draftBgType = "none"
                        draftBgValue = ""
                        draftBgDim = 0.45f
                        pickerError = null
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = "Reset theme",
                        tint = NovaTheme.colors.accentPeachLink,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset", color = NovaTheme.colors.accentPeachLink)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Live Mini Preview combining selected color theme + background photo/picture + dimming
            NovaChatTheme(themePreset = active) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(136.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, NovaTheme.colors.glassBorderStrong, RoundedCornerShape(20.dp))
                ) {
                    NovaBackground(
                        variant = BackgroundVariant.Chats,
                        wallpaperType = if (draftBgType == "image" || draftBgType == "picture") draftBgType else "default",
                        wallpaperValue = draftBgValue,
                        wallpaperDim = draftBgDim,
                        allowGlobalFallback = false
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(NovaTheme.colors.receivedBubble)
                                    .border(1.dp, NovaTheme.colors.receivedBubbleBorder, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "Your new ${active.displayName} theme looks sharp",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NovaTheme.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(NovaTheme.colors.sentBubble)
                                    .border(1.dp, NovaTheme.colors.glassBorderStrong, RoundedCornerShape(18.dp))
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = if (draftBgType == "image") "Custom photo applied" else "Live preview",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NovaTheme.colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            pickerError?.let { msg ->
                Spacer(modifier = Modifier.height(10.dp))
                StatusBanner(message = msg, isError = true)
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Background Image Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Background Image",
                    style = MaterialTheme.typography.titleSmall,
                    color = NovaTheme.colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (draftBgType == "image" || draftBgType == "picture") {
                    TextButton(
                        onClick = {
                            draftBgType = "none"
                            draftBgValue = ""
                        }
                    ) {
                        Text("Remove image", color = NovaTheme.colors.accentPeachLink)
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Gallery Photo Picker Tile
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(86.dp)
                        .testTag("theme_pick_gallery")
                        .clickable {
                            CalculatorAutoLock.suppressNextAutoLock()
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.72f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(NovaTheme.colors.glassFillElevated)
                            .border(
                                width = if (draftBgType == "image") 2.5.dp else 1.dp,
                                color = if (draftBgType == "image") active.accentVibrant else NovaTheme.colors.glassBorderStrong,
                                shape = RoundedCornerShape(16.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = "Choose photo from gallery",
                                tint = active.accentLink,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (draftBgType == "image") "Change" else "Add Photo",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTheme.colors.textPrimary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = "Gallery",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (draftBgType == "image") active.accentLink else NovaTheme.colors.textSecondary
                    )
                }

                // Bundled Picture Wallpapers
                CuratedPictureWallpapers.forEach { item ->
                    val isSelected = draftBgType == "picture" && draftBgValue == item.key
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(86.dp)
                            .testTag("theme_picture_${item.key}")
                            .clickable {
                                pickerError = null
                                draftBgType = "picture"
                                draftBgValue = item.key
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.72f)
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) active.accentVibrant else NovaTheme.colors.glassBorder,
                                    shape = RoundedCornerShape(16.dp)
                                )
                        ) {
                            Image(
                                painter = painterResource(id = item.drawableRes),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(active.accentVibrant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = "Selected",
                                        tint = Color.Black,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) active.accentLink else NovaTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (draftBgType == "image" || draftBgType == "picture") {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Image dimming",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${(draftBgDim * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = active.accentLink
                    )
                }
                Slider(
                    value = draftBgDim,
                    onValueChange = { draftBgDim = it },
                    valueRange = 0.15f..0.78f,
                    colors = SliderDefaults.colors(
                        thumbColor = active.accentVibrant,
                        activeTrackColor = active.accentVibrant,
                        inactiveTrackColor = NovaTheme.colors.glassFillElevated
                    ),
                    modifier = Modifier.testTag("theme_dim_slider")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Color Themes (${AppThemePreset.entries.size})",
                style = MaterialTheme.typography.titleSmall,
                color = NovaTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))

            AppThemePreset.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { preset ->
                        ThemePresetCard(
                            preset = preset,
                            selected = preset == active,
                            onClick = { draftThemeKey = preset.key },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            PrimaryButton(
                text = "Apply theme",
                onClick = {
                    onApplyTheme(draftThemeKey, draftBgType, draftBgValue, draftBgDim)
                    onDismiss()
                },
                tag = "theme_apply_button"
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
fun ThemePresetCard(
    preset: AppThemePreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .testTag("theme_card_${preset.key}")
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(preset.baseGradient[1], preset.blackCard)
                )
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) preset.accentVibrant else NovaTheme.colors.glassBorder,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(preset.previewPrimary, preset.previewSecondary))
                )
                .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = preset.displayName,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                ),
                color = NovaTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = preset.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = preset.accentLink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
