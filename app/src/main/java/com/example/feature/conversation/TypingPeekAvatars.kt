package com.example.feature.conversation

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.feature.avatar.SnapAvatar
import com.example.feature.avatar.SnapAvatarConfig
import com.example.ui.theme.NovaTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Snapchat-inspired bottom-peeking typing avatars anchored at the bottom-left
 * edge of the conversation area, clipped right above the message composer.
 *
 * - Always renders each participant's cartoon SnapAvatar (no text bubble or dots).
 * - Animates independently per participant with gentle bounce, head tilt, and
 *   peeking hands tapping the bottom ledge.
 * - Stops all infinite animations when invisible or when reduced motion is enabled.
 */
@Composable
fun TypingPeekRow(
    displayState: TypingDisplayState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }

    // Track recently visible typers so each avatar smoothly slides DOWN when it disappears
    var slots by remember { mutableStateOf<Map<String, ActiveTyper>>(emptyMap()) }
    val activeIds = remember(displayState.visible) {
        displayState.visible.map { it.userId }.toSet()
    }

    LaunchedEffect(displayState.visible) {
        if (displayState.visible.isNotEmpty()) {
            val merged = LinkedHashMap<String, ActiveTyper>()
            slots.forEach { (id, typer) -> merged[id] = typer }
            displayState.visible.forEach { typer -> merged[typer.userId] = typer }
            // Keep at most 4 slots in memory during exit transitions
            slots = if (merged.size > 4) {
                merged.entries
                    .filter { it.key in activeIds }
                    .associate { it.key to it.value }
            } else {
                merged
            }
        }
    }

    val orderedIds = remember(slots, activeIds) {
        slots.keys.sortedBy { if (it in activeIds) 0 else 1 }
    }

    Row(
        modifier = modifier
            .clipToBounds()
            .padding(start = 10.dp, end = 12.dp)
            .height(66.dp)
            .testTag("typing_peek_row"),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy((-6).dp)
    ) {
        orderedIds.forEachIndexed { idx, userId ->
            val typer = slots[userId] ?: return@forEachIndexed
            val isVisible = userId in activeIds

            androidx.compose.runtime.key(userId) {
                AnimatedVisibility(
                    visible = isVisible,
                    enter = slideInVertically(
                        initialOffsetY = { fullHeight -> fullHeight + 24 },
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) + fadeIn(animationSpec = tween(160)),
                    exit = slideOutVertically(
                        targetOffsetY = { fullHeight -> fullHeight + 24 },
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                    ) + fadeOut(animationSpec = tween(160))
                ) {
                    PeekingSnapCharacter(
                        typer = typer,
                        phaseIndex = idx,
                        reducedMotion = reducedMotion
                    )
                }
            }
        }

        // Compact +N badge when more than 3 people are typing in a group chat
        AnimatedVisibility(
            visible = displayState.overflowCount > 0,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
            ) + fadeIn(animationSpec = tween(150)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(180)
            ) + fadeOut(animationSpec = tween(120))
        ) {
            Box(
                modifier = Modifier
                    .padding(start = 10.dp, bottom = 10.dp)
                    .testTag("typing_peek_overflow")
                    .clip(RoundedCornerShape(12.dp))
                    .background(NovaTheme.colors.blackCard.copy(alpha = 0.90f))
                    .border(1.dp, NovaTheme.colors.accentOrange.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .semantics {
                        contentDescription = "${displayState.overflowCount} more people typing"
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+${displayState.overflowCount}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    ),
                    color = NovaTheme.colors.accentOrange
                )
            }
        }
    }
}

@Composable
private fun PeekingSnapCharacter(
    typer: ActiveTyper,
    phaseIndex: Int,
    reducedMotion: Boolean
) {
    val avatarConfig = remember(typer.avatarConfig, typer.userId) {
        SnapAvatarConfig.decode(typer.avatarConfig, fallbackSeed = typer.userId)
    }
    val skinColor = remember(avatarConfig.skinIndex) {
        Color(SnapAvatarConfig.SKIN_TONES[avatarConfig.skinIndex.coerceIn(0, SnapAvatarConfig.SKIN_TONES.lastIndex)])
    }
    val handOutline = remember(skinColor) {
        skinColor.copy(
            red = (skinColor.red * 0.65f).coerceIn(0f, 1f),
            green = (skinColor.green * 0.65f).coerceIn(0f, 1f),
            blue = (skinColor.blue * 0.65f).coerceIn(0f, 1f)
        )
    }

    // Offset animation timing per participant so multiple group typers feel alive & independent
    val seedOffsetMs = remember(typer.userId, phaseIndex) {
        (abs(typer.userId.hashCode()) % 3) * 140 + phaseIndex * 110
    }

    val bouncePx: Float
    val headTiltDeg: Float
    val leftHandTap: Float
    val rightHandTap: Float

    if (reducedMotion) {
        bouncePx = 0f
        headTiltDeg = 0f
        leftHandTap = 0f
        rightHandTap = 0f
    } else {
        val transition = rememberInfiniteTransition(label = "peek_${typer.userId}")
        bouncePx = transition.animateFloat(
            initialValue = 0f,
            targetValue = -5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 520, delayMillis = seedOffsetMs % 200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bounce"
        ).value
        headTiltDeg = transition.animateFloat(
            initialValue = -3.4f,
            targetValue = 3.4f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 760, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "tilt"
        ).value
        leftHandTap = transition.animateFloat(
            initialValue = 0f,
            targetValue = 5.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "hand_l"
        ).value
        rightHandTap = transition.animateFloat(
            initialValue = 5.5f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "hand_r"
        ).value
    }

    Box(
        modifier = Modifier
            .size(width = 62.dp, height = 66.dp)
            .testTag("typing_peek_avatar_${typer.userId}")
            .semantics {
                contentDescription = "${typer.displayName} is typing"
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        // Cartoon character pushed down slightly so lower torso is clipped behind the bottom edge!
        SnapAvatar(
            config = avatarConfig,
            size = 76.dp,
            drawBackdrop = false,
            contentDescription = "${typer.displayName} avatar",
            modifier = Modifier
                .offset { IntOffset(x = 0, y = 26.dp.roundToPx() + bouncePx.roundToInt()) }
                .graphicsLayer {
                    rotationZ = headTiltDeg
                }
        )

        // Subtle peeking fingers resting & tapping on the bottom edge of the conversation area
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .size(width = 56.dp, height = 18.dp)
        ) {
            val handW = 13.dp.toPx()
            val handH = 9.dp.toPx()
            val radius = CornerRadius(handH / 2f, handH / 2f)

            // Left peeking hand
            val lx = size.width * 0.14f
            val ly = size.height - handH * 0.85f + leftHandTap
            drawRoundRect(
                color = skinColor,
                topLeft = Offset(lx, ly),
                size = Size(handW, handH),
                cornerRadius = radius
            )
            drawRoundRect(
                color = handOutline,
                topLeft = Offset(lx, ly),
                size = Size(handW, handH),
                cornerRadius = radius,
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Right peeking hand
            val rx = size.width * 0.86f - handW
            val ry = size.height - handH * 0.85f + rightHandTap
            drawRoundRect(
                color = skinColor,
                topLeft = Offset(rx, ry),
                size = Size(handW, handH),
                cornerRadius = radius
            )
            drawRoundRect(
                color = handOutline,
                topLeft = Offset(rx, ry),
                size = Size(handW, handH),
                cornerRadius = radius,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
    }
}
