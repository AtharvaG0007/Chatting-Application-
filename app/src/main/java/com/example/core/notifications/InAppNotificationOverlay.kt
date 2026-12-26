package com.example.core.notifications

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.designsystem.UserAvatar
import com.example.ui.theme.NovaTheme
import kotlinx.coroutines.delay

/**
 * Compact global in-app notification banner anchored near the top of the screen
 * so incoming messages appear above Games, Profile, Settings, or other chats
 * without forcing navigation away from what the user is doing.
 */
@Composable
fun InAppNotificationOverlay(
    bannerState: InAppNotificationBannerState,
    onOpenConversation: (String) -> Unit,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val active = bannerState.current

    LaunchedEffect(active?.id, active?.isTyping) {
        val current = active ?: return@LaunchedEffect
        val autoHideMs = if (current.isTyping) 5_000L else 3_800L
        delay(autoHideMs)
        onDismiss(current.id)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = active != null,
            enter = slideInVertically(
                initialOffsetY = { -it - 24 },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(animationSpec = tween(160)),
            exit = slideOutVertically(
                targetOffsetY = { -it - 24 },
                animationSpec = tween(180)
            ) + fadeOut(animationSpec = tween(140))
        ) {
            val item = active ?: return@AnimatedVisibility
            Row(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .shadow(12.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .background(NovaTheme.colors.blackCard.copy(alpha = 0.94f))
                    .border(
                        width = 1.dp,
                        color = if (item.isTyping) {
                            NovaTheme.colors.glassBorderStrong
                        } else {
                            NovaTheme.colors.accentOrange.copy(alpha = 0.55f)
                        },
                        shape = RoundedCornerShape(20.dp)
                    )
                    .testTag("in_app_notification_banner")
                    .clickable {
                        onDismiss(item.id)
                        onOpenConversation(item.conversationId)
                    }
                    .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(
                    name = item.senderName,
                    gradientKey = item.avatarGradient,
                    avatarData = item.avatarData,
                    size = 40.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.senderName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = NovaTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (bannerState.queuedCount > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "+${bannerState.queuedCount}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = NovaTheme.colors.accentOrange,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NovaTheme.colors.accentOrange.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = item.previewText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontStyle = if (item.isTyping) FontStyle.Italic else FontStyle.Normal
                        ),
                        color = if (item.isTyping) NovaTheme.colors.accentOrange else NovaTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { onDismiss(item.id) },
                    modifier = Modifier.testTag("in_app_notification_dismiss")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss notification",
                        tint = NovaTheme.colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
