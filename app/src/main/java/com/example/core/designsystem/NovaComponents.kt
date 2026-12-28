package com.example.core.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MochaChats0
import com.example.ui.theme.MochaChats100
import com.example.ui.theme.MochaChats40
import com.example.ui.theme.NovaTheme
import com.example.ui.theme.WallpaperPresets
import com.example.ui.theme.avatarBrushFor
import com.example.ui.theme.pictureWallpaperResFor

enum class BackgroundVariant {
    Base, Chats, Profile
}

@Immutable
data class GlobalThemeBackground(
    val type: String = "none",
    val value: String = "",
    val dim: Float = 0.45f
)

val LocalGlobalThemeBackground = staticCompositionLocalOf { GlobalThemeBackground() }

@Composable
fun NovaBackground(
    variant: BackgroundVariant = BackgroundVariant.Base,
    wallpaperType: String = "default",
    wallpaperValue: String = "",
    wallpaperDim: Float = 0.38f,
    allowGlobalFallback: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val activeTheme = NovaTheme.colors.themePreset
    val globalBg = LocalGlobalThemeBackground.current
    val useGlobalBg = allowGlobalFallback &&
        (wallpaperType == "default" || wallpaperType == "none" || wallpaperType.isBlank()) &&
        (globalBg.type == "image" || globalBg.type == "picture") &&
        globalBg.value.isNotBlank()

    val effectiveType = if (useGlobalBg) globalBg.type else wallpaperType
    val effectiveValue = if (useGlobalBg) globalBg.value else wallpaperValue
    val effectiveDim = if (useGlobalBg) globalBg.dim else wallpaperDim

    val brush = remember(variant, effectiveType, effectiveValue, activeTheme) {
        when {
            effectiveType == "preset" && WallpaperPresets.containsKey(effectiveValue) -> {
                Brush.verticalGradient(WallpaperPresets.getValue(effectiveValue))
            }
            effectiveType == "color" && effectiveValue.startsWith("#") -> {
                val baseColor = try {
                    Color(android.graphics.Color.parseColor(effectiveValue))
                } catch (_: Exception) {
                    MochaChats0
                }
                Brush.verticalGradient(
                    0.0f to baseColor,
                    0.75f to baseColor.copy(alpha = 0.92f),
                    1.0f to Color(0xFF070708)
                )
            }
            else -> when (variant) {
                BackgroundVariant.Base -> Brush.verticalGradient(
                    0.0f to activeTheme.baseGradient[0],
                    0.32f to activeTheme.baseGradient[1],
                    0.68f to activeTheme.baseGradient[2],
                    1.0f to activeTheme.baseGradient[3]
                )
                BackgroundVariant.Chats -> Brush.verticalGradient(
                    0.0f to activeTheme.chatsGradient[0],
                    0.40f to activeTheme.chatsGradient[1],
                    1.0f to activeTheme.chatsGradient[2]
                )
                BackgroundVariant.Profile -> Brush.verticalGradient(
                    0.0f to activeTheme.profileGradient[0],
                    0.38f to activeTheme.profileGradient[1],
                    0.70f to activeTheme.profileGradient[2],
                    1.0f to activeTheme.profileGradient[3]
                )
            }
        }
    }

    val pictureResId = remember(effectiveType, effectiveValue) {
        if (effectiveType == "picture") pictureWallpaperResFor(effectiveValue) else null
    }

    val decodedWallpaper by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = if (effectiveType == "image" && effectiveValue.isNotBlank()) {
            com.example.core.media.BitmapDataUriCache.getCachedOrNull(effectiveValue, maxDimPx = 1024)
        } else {
            null
        },
        key1 = effectiveType,
        key2 = effectiveValue
    ) {
        value = if (effectiveType == "image" && effectiveValue.isNotBlank()) {
            com.example.core.media.BitmapDataUriCache.getOrDecodeAsync(effectiveValue, maxDimPx = 1024)
        } else {
            null
        }
    }

    val clampedDim = effectiveDim.coerceIn(0.12f, 0.82f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(brush)
    ) {
        val wallpaperBmp = decodedWallpaper
        if (pictureResId != null) {
            Image(
                painter = painterResource(id = pictureResId),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = clampedDim))
            )
        } else if (wallpaperBmp != null) {
            Image(
                bitmap = wallpaperBmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = clampedDim.coerceAtLeast(0.32f)))
            )
        }
        content()
    }
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    fillColor: Color = NovaTheme.colors.glassFill,
    borderColor: Color = NovaTheme.colors.glassBorder,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(fillColor)
            .border(1.dp, borderColor, shape),
        content = content
    )
}

@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    fillColor: Color = NovaTheme.colors.glassFillElevated,
    iconTint: Color = NovaTheme.colors.textPrimary,
    borderColor: Color = NovaTheme.colors.glassBorder,
    tag: String = ""
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
            .size(size)
            .clip(CircleShape)
            .background(fillColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    tag: String = ""
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
            disabledContentColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f)
        ),
        contentPadding = PaddingValues(horizontal = 24.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.5.dp
            )
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
            )
        }
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tag: String = ""
) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
            .clip(shape)
            .background(NovaTheme.colors.glassFill)
            .border(1.dp, NovaTheme.colors.glassBorderStrong, shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            ),
            color = if (enabled) NovaTheme.colors.textPrimary else NovaTheme.colors.textMuted
        )
    }
}

@Composable
fun GlassTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
    tag: String = ""
) {
    GlassSurface(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        fillColor = NovaTheme.colors.glassFill,
        borderColor = NovaTheme.colors.glassBorderStrong
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = NovaTheme.colors.textSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = NovaTheme.colors.textMuted.copy(alpha = 0.72f)
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = singleLine,
                        keyboardOptions = keyboardOptions,
                        visualTransformation = visualTransformation,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = NovaTheme.colors.textPrimary
                        ),
                        cursorBrush = SolidColor(NovaTheme.colors.accentOrange),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
                    )
                }
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailing()
            }
        }
    }
}

@Composable
fun NovaFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = ""
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
            .clip(shape)
            .background(if (selected) NovaTheme.colors.glassFillSelected else NovaTheme.colors.glassFill)
            .border(
                width = 1.dp,
                color = if (selected) NovaTheme.colors.glassBorderStrong else NovaTheme.colors.glassBorder,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (selected) NovaTheme.colors.textPrimary else NovaTheme.colors.textSecondary
        )
    }
}

@Composable
fun UserAvatar(
    name: String,
    gradientKey: String,
    avatarData: String = "",
    size: Dp = 52.dp,
    showOnlineDot: Boolean = false,
    online: Boolean = false,
    modifier: Modifier = Modifier
) {
    val initials = remember(name) {
        val parts = name.trim().split(" ").filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
            parts.size == 1 -> parts[0].uppercase()
            else -> "NC"
        }
    }
    val targetMaxDimPx = with(LocalDensity.current) {
        size.roundToPx().coerceIn(96, 256)
    }
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = if (avatarData.isNotBlank()) {
            com.example.core.media.BitmapDataUriCache.getCachedOrNull(avatarData, maxDimPx = targetMaxDimPx)
        } else {
            null
        },
        key1 = avatarData,
        key2 = targetMaxDimPx
    ) {
        value = if (avatarData.isNotBlank()) {
            com.example.core.media.BitmapDataUriCache.getOrDecodeAsync(avatarData, maxDimPx = targetMaxDimPx)
        } else {
            null
        }
    }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(avatarBrushFor(gradientKey)),
            contentAlignment = Alignment.Center
        ) {
            val avatarBmp = bitmap
            if (avatarBmp != null) {
                Image(
                    bitmap = avatarBmp,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = (size.value * 0.30f).sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = NovaTheme.colors.textPrimary
                )
            }
        }
        if (showOnlineDot && online) {
            val dotSize = (size.value * 0.24f).coerceIn(10f, 16f).dp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(NovaTheme.colors.accentOrange)
                    .border(2.dp, MochaChats100, CircleShape)
            )
        }
    }
}

@Composable
fun UnreadBadge(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val text = if (count > 99) "99+" else count.toString()
    Box(
        modifier = modifier
            .size(if (count > 9) 24.dp else 20.dp)
            .clip(CircleShape)
            .background(NovaTheme.colors.unreadBadge),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ),
            color = Color.White
        )
    }
}

@Composable
fun BlackCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(NovaTheme.colors.blackCard)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier,
        cornerRadius = 16.dp,
        fillColor = NovaTheme.colors.glassFill,
        borderColor = NovaTheme.colors.glassBorder
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = NovaTheme.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                ),
                color = NovaTheme.colors.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = NovaTheme.colors.textPrimary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = ""
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = tint
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = NovaTheme.colors.textMuted
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = NovaTheme.colors.textMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun ToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    tag: String = ""
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = NovaTheme.colors.textPrimary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = NovaTheme.colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = NovaTheme.colors.textPrimary,
                checkedTrackColor = NovaTheme.colors.accentOrange,
                uncheckedThumbColor = NovaTheme.colors.textSecondary,
                uncheckedTrackColor = NovaTheme.colors.glassFillElevated,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

enum class MainTab(val label: String, val icon: ImageVector) {
    Chats("Chats", Icons.Outlined.ChatBubbleOutline),
    Camera("Camera", Icons.Outlined.PhotoCamera),
    Profile("Profile", Icons.Outlined.PersonOutline)
}

@Composable
fun FloatingNavBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    onPlusClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left rounded dark pill containing the 3 tabs
        Row(
            modifier = Modifier
                .weight(1f)
                .height(66.dp)
                .clip(RoundedCornerShape(33.dp))
                .background(NovaTheme.colors.navBarBg)
                .border(1.dp, NovaTheme.colors.glassBorder, RoundedCornerShape(33.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MainTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .testTag("nav_tab_${tab.name.lowercase()}")
                        .clip(RoundedCornerShape(28.dp))
                        .background(if (isSelected) NovaTheme.colors.glassFillSelected else Color.Transparent)
                        .clickable { onSelectTab(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (isSelected) NovaTheme.colors.textPrimary else NovaTheme.colors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (isSelected) NovaTheme.colors.textPrimary else NovaTheme.colors.textMuted,
                        maxLines = 1
                    )
                }
            }
        }

        // Separate 64dp circular dark glass + button (matching Page 4 exactly)
        Box(
            modifier = Modifier
                .size(64.dp)
                .testTag("fab_new_chat")
                .clip(CircleShape)
                .background(NovaTheme.colors.navBarBg)
                .border(1.dp, NovaTheme.colors.glassBorder, CircleShape)
                .clickable(onClick = onPlusClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "New chat",
                tint = NovaTheme.colors.textPrimary,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        cornerRadius = 22.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(NovaTheme.colors.glassFillElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = NovaTheme.colors.accentPeachLink,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = NovaTheme.colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = NovaTheme.colors.textSecondary,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(18.dp))
                PrimaryButton(
                    text = actionLabel,
                    onClick = onAction,
                    modifier = Modifier.height(48.dp)
                )
            }
        }
    }
}

@Composable
fun StatusBanner(
    message: String,
    isError: Boolean = false,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isConnectionIssue = remember(message, isError) {
        isError && (
            message.contains("internet", ignoreCase = true) ||
                message.contains("wi-fi", ignoreCase = true) ||
                message.contains("connection", ignoreCase = true)
            )
    }
    val accent = if (isError) NovaTheme.colors.destructive else NovaTheme.colors.success
    val fill = if (isError) accent.copy(alpha = 0.14f) else NovaTheme.colors.blackCard.copy(alpha = 0.86f)
    val border = if (isError) accent.copy(alpha = 0.36f) else accent.copy(alpha = 0.45f)
    val icon = when {
        !isError -> Icons.Rounded.CheckCircleOutline
        isConnectionIssue -> Icons.Outlined.WifiOff
        else -> Icons.Outlined.ErrorOutline
    }

    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(if (isError) "status_banner_error" else "status_banner_success"),
        cornerRadius = 16.dp,
        fillColor = fill,
        borderColor = border
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = if (isError) "Error" else "Success",
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = NovaTheme.colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (onRetry != null) {
                TextButton(onClick = onRetry) {
                    Text(
                        text = "Retry",
                        color = NovaTheme.colors.accentPeachLink,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
fun ErrorBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    StatusBanner(
        message = message,
        isError = true,
        onRetry = onRetry,
        modifier = modifier
    )
}

@Composable
fun ConfirmationDialog(
    title: String,
    body: String,
    confirmText: String,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NovaTheme.colors.blackCard,
        titleContentColor = NovaTheme.colors.textPrimary,
        textContentColor = NovaTheme.colors.textSecondary,
        title = { Text(text = title, style = MaterialTheme.typography.titleMedium) },
        text = { Text(text = body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmText,
                    color = if (destructive) NovaTheme.colors.destructive else NovaTheme.colors.accentPeachLink,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancel", color = NovaTheme.colors.textMuted)
            }
        }
    )
}
