package com.example.feature.avatar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.NovaFilterChip
import com.example.core.designsystem.PrimaryButton
import com.example.ui.theme.NovaTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnapAvatarStudioSheet(
    initialConfig: SnapAvatarConfig,
    initiallyUseAsPhoto: Boolean = true,
    onSaveAvatar: (config: SnapAvatarConfig, useAsProfilePhoto: Boolean, renderedDataUri: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(initialConfig) }
    var useAsProfilePhoto by remember { mutableStateOf(initiallyUseAsPhoto) }
    var selectedTab by remember { mutableIntStateOf(0) }

    val tabs = listOf("Skin", "Hair", "Eyes", "Mood", "Glasses", "Hat", "Outfit", "Glow")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = NovaTheme.colors.blackCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Avatar Studio",
                        style = MaterialTheme.typography.titleLarge,
                        color = NovaTheme.colors.textPrimary
                    )
                    Text(
                        text = "Customize your cartoon character for games & profile",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.textMuted
                    )
                }
                TextButton(
                    onClick = { draft = SnapAvatarConfig.random() },
                    modifier = Modifier.testTag("avatar_randomize_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Casino,
                        contentDescription = "Randomize avatar",
                        tint = NovaTheme.colors.accentPeachLink,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Random", color = NovaTheme.colors.accentPeachLink)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Live Large Avatar Preview
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .clip(CircleShape)
                    .border(2.5.dp, NovaTheme.colors.accentOrange, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                SnapAvatar(
                    config = draft,
                    size = 132.dp,
                    contentDescription = "Live avatar preview"
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Category Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { index, label ->
                    NovaFilterChip(
                        label = label,
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        tag = "avatar_tab_${label.lowercase()}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (selectedTab) {
                0 -> ColorSwatchGrid(
                    colors = SnapAvatarConfig.SKIN_TONES,
                    selectedIndex = draft.skinIndex,
                    onSelect = { draft = draft.copy(skinIndex = it) }
                )
                1 -> {
                    Text(
                        text = "Hairstyle",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.textSecondary,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OptionPillGrid(
                        labels = SnapAvatarConfig.HAIR_STYLES,
                        selectedIndex = draft.hairStyleIndex,
                        onSelect = { draft = draft.copy(hairStyleIndex = it) }
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Hair Color",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.textSecondary,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ColorSwatchGrid(
                        colors = SnapAvatarConfig.HAIR_COLORS,
                        selectedIndex = draft.hairColorIndex,
                        onSelect = { draft = draft.copy(hairColorIndex = it) }
                    )
                }
                2 -> {
                    Text(
                        text = "Eyes",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.textSecondary,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OptionPillGrid(
                        labels = SnapAvatarConfig.EYE_STYLES,
                        selectedIndex = draft.eyesIndex,
                        onSelect = { draft = draft.copy(eyesIndex = it) }
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Eyebrows",
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaTheme.colors.textSecondary,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OptionPillGrid(
                        labels = SnapAvatarConfig.BROW_STYLES,
                        selectedIndex = draft.browsIndex,
                        onSelect = { draft = draft.copy(browsIndex = it) }
                    )
                }
                3 -> OptionPillGrid(
                    labels = SnapAvatarConfig.MOUTH_STYLES,
                    selectedIndex = draft.mouthIndex,
                    onSelect = { draft = draft.copy(mouthIndex = it) }
                )
                4 -> OptionPillGrid(
                    labels = SnapAvatarConfig.GLASSES_STYLES,
                    selectedIndex = draft.glassesIndex,
                    onSelect = { draft = draft.copy(glassesIndex = it) }
                )
                5 -> OptionPillGrid(
                    labels = SnapAvatarConfig.HAT_STYLES,
                    selectedIndex = draft.hatIndex,
                    onSelect = { draft = draft.copy(hatIndex = it) }
                )
                6 -> ColorSwatchGrid(
                    colors = SnapAvatarConfig.OUTFIT_COLORS,
                    selectedIndex = draft.outfitIndex,
                    onSelect = { draft = draft.copy(outfitIndex = it) }
                )
                7 -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SnapAvatarConfig.BACKDROP_PAIRS.forEachIndexed { idx, pair ->
                        val isSelected = idx == draft.backdropIndex
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(pair.first), Color(pair.second))
                                    )
                                )
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) Color.White else NovaTheme.colors.glassBorder,
                                    shape = CircleShape
                                )
                                .clickable { draft = draft.copy(backdropIndex = idx) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Optional toggle: Choose Avatar or keep existing real photo as profile picture
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(NovaTheme.colors.glassFill)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Use as my profile photo",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = NovaTheme.colors.textPrimary
                    )
                    Text(
                        text = "Turn off to keep your gallery photo in chats",
                        style = MaterialTheme.typography.labelSmall,
                        color = NovaTheme.colors.textMuted
                    )
                }
                Switch(
                    checked = useAsProfilePhoto,
                    onCheckedChange = { useAsProfilePhoto = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = NovaTheme.colors.textPrimary,
                        checkedTrackColor = NovaTheme.colors.accentOrange,
                        uncheckedThumbColor = NovaTheme.colors.textSecondary,
                        uncheckedTrackColor = NovaTheme.colors.glassFillElevated
                    ),
                    modifier = Modifier.testTag("avatar_use_as_photo_switch")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            PrimaryButton(
                text = if (useAsProfilePhoto) "Save & set as profile photo" else "Save avatar for games",
                onClick = {
                    val dataUri = if (useAsProfilePhoto) {
                        SnapAvatarRenderer.renderToDataUri(draft, 256)
                    } else null
                    onSaveAvatar(draft, useAsProfilePhoto, dataUri)
                    onDismiss()
                },
                tag = "avatar_save_button"
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ColorSwatchGrid(
    colors: List<Long>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        colors.forEachIndexed { idx, hex ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) Color.White else NovaTheme.colors.glassBorderStrong,
                        shape = CircleShape
                    )
                    .clickable { onSelect(idx) }
            )
        }
    }
}

@Composable
private fun OptionPillGrid(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        labels.chunked(3).forEachIndexed { rowIdx, rowLabels ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowLabels.forEachIndexed { colIdx, label ->
                    val actualIndex = rowIdx * 3 + colIdx
                    NovaFilterChip(
                        label = label,
                        selected = actualIndex == selectedIndex,
                        onClick = { onSelect(actualIndex) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(3 - rowLabels.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
