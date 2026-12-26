package com.example.core.designsystem

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NovaTheme

/**
 * Returns a restrained pulsing skeleton color respecting the system reduced-motion setting
 * (`Settings.Global.ANIMATOR_DURATION_SCALE == 0f`).
 */
@Composable
private fun rememberSkeletonBrushColor(): Color {
    val context = LocalContext.current
    val base = NovaTheme.colors.glassFill
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
    if (reducedMotion) return base.copy(alpha = (base.alpha * 1.15f).coerceAtMost(0.28f))

    val transition = rememberInfiniteTransition(label = "nova_skeleton_pulse")
    val alphaFactor by transition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "nova_skeleton_alpha"
    )
    return base.copy(alpha = (base.alpha * alphaFactor).coerceIn(0.06f, 0.30f))
}

@Composable
fun ChatListSkeleton(
    itemCount: Int = 6,
    modifier: Modifier = Modifier
) {
    val tint = rememberSkeletonBrushColor()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 6.dp)
            .testTag("chats_loading_skeleton")
    ) {
        repeat(itemCount) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(tint)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (index % 2 == 0) 0.48f else 0.38f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(tint)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (index % 3 == 0) 0.82f else 0.64f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(tint.copy(alpha = (tint.alpha * 0.78f).coerceAtLeast(0.05f)))
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(tint.copy(alpha = (tint.alpha * 0.7f).coerceAtLeast(0.05f)))
                )
            }
        }
    }
}

@Composable
fun MessageListSkeleton(
    modifier: Modifier = Modifier
) {
    val tint = rememberSkeletonBrushColor()
    val widths = remember { listOf(0.56f, 0.72f, 0.42f, 0.66f, 0.50f) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 18.dp)
            .testTag("messages_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom)
    ) {
        widths.forEachIndexed { idx, frac ->
            val isMine = idx % 2 == 1
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(frac)
                        .height(if (idx == 1) 58.dp else 40.dp)
                        .clip(
                            RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (isMine) 18.dp else 6.dp,
                                bottomEnd = if (isMine) 6.dp else 18.dp
                            )
                        )
                        .background(tint)
                        .border(
                            width = 0.5.dp,
                            color = NovaTheme.colors.glassBorder.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (isMine) 18.dp else 6.dp,
                                bottomEnd = if (isMine) 6.dp else 18.dp
                            )
                        )
                )
            }
        }
    }
}

@Composable
fun GamesHubSkeleton(
    modifier: Modifier = Modifier
) {
    val tint = rememberSkeletonBrushColor()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
            .testTag("games_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(142.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(tint)
                            .border(
                                width = 0.5.dp,
                                color = NovaTheme.colors.glassBorder.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(22.dp)
                            )
                    )
                }
            }
        }
    }
}
