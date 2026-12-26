package com.example.feature.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.designsystem.PrimaryButton
import com.example.feature.avatar.SnapAvatar
import com.example.feature.avatar.SnapAvatarConfig
import com.example.ui.theme.NovaTheme
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// =========================================================================
// 6. TUG OF WAR (Fast zero-lag local taps + throttled online sync!)
// =========================================================================
@Composable
fun TugOfWarGameView(
    state: TugOfWarState,
    isHost: Boolean,
    isBotMode: Boolean,
    myAvatar: SnapAvatarConfig,
    oppAvatar: SnapAvatarConfig,
    onCommitDelta: (deltaPulls: Int, nextLocalState: TugOfWarState) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val latestState by rememberUpdatedState(state)
    var pendingMyPulls by remember { mutableIntStateOf(0) }
    var tapBounce by remember { mutableFloatStateOf(1f) }
    val animatedBounce by animateFloatAsState(
        targetValue = tapBounce,
        animationSpec = spring(dampingRatio = 0.45f),
        label = "tug_bounce"
    )

    // Smooth visual state combining remote/confirmed pulls + instant un-synced taps
    val visualState = remember(state, pendingMyPulls, isHost) {
        if (pendingMyPulls > 0 && state.winner.isEmpty()) {
            TugOfWarEngine.addPulls(state, isHost, pendingMyPulls)
        } else {
            state
        }
    }

    val normalizedRope by animateFloatAsState(
        targetValue = visualState.ropePosition / 100f, // -1f (host left) .. +1f (guest right)
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "rope_pos"
    )

    // Reset bounce slightly after tap
    LaunchedEffect(tapBounce) {
        if (tapBounce != 1f) {
            delay(70L)
            tapBounce = 1f
        }
    }

    // Batch-sync online taps every 350ms (~2.9 writes/s max) while keeping instant local prediction
    LaunchedEffect(pendingMyPulls, isBotMode) {
        if (pendingMyPulls > 0) {
            if (!isBotMode) {
                delay(350L)
            }
            val delta = pendingMyPulls
            pendingMyPulls = 0
            onCommitDelta(delta, TugOfWarEngine.addPulls(latestState, isHost, delta))
        }
    }

    // Bot taps steadily when in Bot practice mode
    LaunchedEffect(state.winner, isBotMode) {
        if (isBotMode && state.winner.isEmpty()) {
            while (latestState.winner.isEmpty()) {
                delay(Random.nextLong(220L, 380L))
                val updated = TugOfWarEngine.addPulls(latestState, isHost = false, delta = 1)
                onCommitDelta(0, updated)
                if (updated.winner.isNotEmpty()) break
            }
        }
    }

    val myPercent = ((if (isHost) -visualState.ropePosition else visualState.ropePosition) + 100) / 2

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (visualState.winner.isEmpty()) "TAP RAPIDLY TO PULL!" else "ROPE SNAPPED!",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
            color = Color(0xFF22D3EE)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Pull power: $myPercent%",
            style = MaterialTheme.typography.labelLarge,
            color = NovaTheme.colors.textSecondary
        )
        Spacer(modifier = Modifier.height(22.dp))

        // Tug Arena Canvas with Both Live SnapAvatars
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF0C1A2B), Color(0xFF08101C)))
                )
                .border(1.5.dp, Color(0xFF22D3EE).copy(alpha = 0.45f), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            val w = maxWidth
            val ropeShift = w * 0.24f * normalizedRope
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cy = size.height * 0.52f
                // Center danger line
                drawLine(
                    color = Color.White.copy(alpha = 0.28f),
                    start = Offset(size.width / 2f, 22f),
                    end = Offset(size.width / 2f, size.height - 22f),
                    strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                )
                // Glowing rope
                val shiftPx = ropeShift.toPx()
                drawLine(
                    color = Color(0xFF22D3EE).copy(alpha = 0.35f),
                    start = Offset(size.width * 0.14f + shiftPx, cy),
                    end = Offset(size.width * 0.86f + shiftPx, cy),
                    strokeWidth = 20f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFFFBBF24),
                    start = Offset(size.width * 0.14f + shiftPx, cy),
                    end = Offset(size.width * 0.86f + shiftPx, cy),
                    strokeWidth = 8f,
                    cap = StrokeCap.Round
                )
                // Center ribbon flag
                val knotX = size.width / 2f + shiftPx
                drawCircle(color = Color(0xFFFB7185), radius = 14f, center = Offset(knotX, cy))
                drawCircle(color = Color.White, radius = 6f, center = Offset(knotX, cy))
            }

            // Left avatar (Host)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 18.dp)
                    .offset(x = ropeShift * 0.55f)
            ) {
                SnapAvatar(
                    config = if (isHost) myAvatar else oppAvatar,
                    size = 64.dp,
                    contentDescription = "Host avatar pulling"
                )
            }

            // Right avatar (Guest)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 18.dp)
                    .offset(x = ropeShift * 0.55f)
            ) {
                SnapAvatar(
                    config = if (isHost) oppAvatar else myAvatar,
                    size = 64.dp,
                    contentDescription = "Guest avatar pulling"
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Huge juicy PULL button
        Box(
            modifier = Modifier
                .size(164.dp)
                .scale(animatedBounce)
                .testTag("tug_pull_button")
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(listOf(Color(0xFF22D3EE), Color(0xFF0284C7)))
                )
                .border(4.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                .clickable(enabled = visualState.winner.isEmpty()) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tapBounce = 0.90f
                    pendingMyPulls += 1
                },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "PULL!",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF04101D)
                )
                Text(
                    text = "TAP FAST",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF04101D).copy(alpha = 0.72f)
                )
            }
        }
    }
}

// =========================================================================
// 7. AVATAR THROW (Fling opponent's avatar across 0–250 meters!)
// =========================================================================
@Composable
fun AvatarThrowGameView(
    state: AvatarThrowState,
    isHost: Boolean,
    isBotMode: Boolean,
    myAvatar: SnapAvatarConfig,
    oppAvatar: SnapAvatarConfig,
    onUpdateState: (AvatarThrowState) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val myChar = if (isHost) 'H' else 'G'
    val isMyTurn = state.winner.isEmpty() && state.turn == myChar

    var angle by remember { mutableFloatStateOf(42f) }
    var power by remember { mutableFloatStateOf(78f) }
    var isAnimating by remember { mutableStateOf(false) }
    var displayedThrowMeters by remember(state.lastMeters, state.lastThrower) {
        mutableFloatStateOf(state.lastMeters.toFloat())
    }
    var flyingAvatarConfig by remember(state.lastThrower, oppAvatar, myAvatar) {
        mutableStateOf(
            if (state.lastThrower == myChar.toString()) oppAvatar else myAvatar
        )
    }

    val flightProgress = remember { Animatable(0f) }

    // Trigger flying animation whenever a throw lands (or when bot throws)
    LaunchedEffect(state.hostAttempts, state.guestAttempts) {
        if (state.lastThrower.isNotEmpty() && state.lastMeters > 0.0) {
            flyingAvatarConfig = if (state.lastThrower == myChar.toString()) oppAvatar else myAvatar
            displayedThrowMeters = state.lastMeters.toFloat()
            isAnimating = true
            flightProgress.snapTo(0f)
            flightProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1150, easing = LinearOutSlowInEasing)
            )
            isAnimating = false
        }
    }

    // Bot throws automatically after animation completes
    LaunchedEffect(state, isBotMode, isAnimating) {
        if (isBotMode && !isAnimating && state.winner.isEmpty() && state.turn == 'G') {
            delay(550L)
            val (ba, bp) = AvatarThrowEngine.botAngleAndPower()
            onUpdateState(AvatarThrowEngine.recordThrow(state, 'G', ba, bp))
        }
    }

    val myBest = if (isHost) state.hostBestMeters else state.guestBestMeters
    val oppBest = if (isHost) state.guestBestMeters else state.hostBestMeters
    val myThrowsLeft = AvatarThrowState.MAX_ATTEMPTS - (if (isHost) state.hostAttempts else state.guestAttempts)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Distance scoreboard in meters!
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MeterPill(
                label = "Your Best",
                meters = myBest,
                accent = Color(0xFFFF8A4C),
                modifier = Modifier.weight(1f)
            )
            MeterPill(
                label = "Opp Best",
                meters = oppBest,
                accent = Color(0xFF22D3EE),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Wind badge
        Text(
            text = when {
                state.wind > 0 -> "Wind: +${state.wind} m/s tailwind →"
                state.wind < 0 -> "Wind: ${state.wind} m/s headwind ←"
                else -> "Wind: Calm (0 m/s)"
            } + "  •  Throws left: ${myThrowsLeft.coerceAtLeast(0)}",
            style = MaterialTheme.typography.labelMedium,
            color = NovaTheme.colors.accentPeachLink
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Stadium flight track (0m → 250m)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF1A102E), Color(0xFF2B1B42), Color(0xFF141826)))
                )
                .border(1.5.dp, Color(0xFFFF8A4C).copy(alpha = 0.55f), RoundedCornerShape(24.dp))
        ) {
            val trackW = maxWidth
            val trackH = maxHeight
            val p = flightProgress.value
            val landingRatio = (displayedThrowMeters / AvatarThrowState.MAX_METERS.toFloat()).coerceIn(0.08f, 0.92f)
            val avatarX = trackW * (0.06f + p * (landingRatio - 0.06f))
            // Parabolic arc + mini bounce at tail end
            val arc = if (p <= 0.82f) {
                val u = p / 0.82f
                sin(u * Math.PI).toFloat() * 0.62f
            } else {
                val u = (p - 0.82f) / 0.18f
                sin(u * Math.PI).toFloat() * 0.14f
            }
            val avatarY = trackH * (0.72f - arc)

            // Ground grid & meter markers
            Canvas(modifier = Modifier.fillMaxSize()) {
                val groundY = size.height * 0.82f
                drawLine(
                    color = Color(0xFFFF8A4C).copy(alpha = 0.7f),
                    start = Offset(0f, groundY),
                    end = Offset(size.width, groundY),
                    strokeWidth = 4f
                )
                listOf(0.2f, 0.4f, 0.6f, 0.8f).forEach { frac ->
                    val x = size.width * frac
                    drawLine(
                        color = Color.White.copy(alpha = 0.18f),
                        start = Offset(x, groundY - 10f),
                        end = Offset(x, groundY + 10f),
                        strokeWidth = 2f
                    )
                }
            }

            // Distance labels along bottom
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("0m", "50m", "100m", "150m", "200m", "250m").forEach { lbl ->
                    Text(lbl, fontSize = 10.sp, color = NovaTheme.colors.textMuted)
                }
            }

            // Flying Avatar!
            if (state.lastMeters > 0.0 || isAnimating) {
                Box(
                    modifier = Modifier.offset {
                        IntOffset(
                            x = (avatarX.toPx() - 22.dp.toPx()).roundToInt(),
                            y = (avatarY.toPx() - 22.dp.toPx()).roundToInt()
                        )
                    }
                ) {
                    SnapAvatar(
                        config = flyingAvatarConfig,
                        size = 44.dp,
                        contentDescription = "Thrown avatar"
                    )
                }
            } else {
                // Waiting on tee
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 18.dp, bottom = 30.dp)
                ) {
                    SnapAvatar(
                        config = oppAvatar,
                        size = 48.dp,
                        contentDescription = "Target avatar ready to launch"
                    )
                }
            }

            // Big live distance readout banner
            if (state.lastMeters > 0.0) {
                Text(
                    text = String.format(Locale.getDefault(), "%.1f m!", displayedThrowMeters * (0.2f + 0.8f * p)),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = Color(0xFFFBBF24),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(NovaTheme.colors.blackCard)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Launch Angle", style = MaterialTheme.typography.labelMedium, color = NovaTheme.colors.textSecondary, modifier = Modifier.weight(1f))
                Text("${angle.roundToInt()}°", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Color(0xFFFF8A4C))
            }
            Slider(
                value = angle,
                onValueChange = { angle = it },
                valueRange = 18f..74f,
                enabled = isMyTurn && !isAnimating,
                colors = SliderDefaults.colors(thumbColor = Color(0xFFFF8A4C), activeTrackColor = Color(0xFFFF8A4C))
            )
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Throw Power", style = MaterialTheme.typography.labelMedium, color = NovaTheme.colors.textSecondary, modifier = Modifier.weight(1f))
                Text("${power.roundToInt()}%", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Color(0xFF22D3EE))
            }
            Slider(
                value = power,
                onValueChange = { power = it },
                valueRange = 25f..100f,
                enabled = isMyTurn && !isAnimating,
                colors = SliderDefaults.colors(thumbColor = Color(0xFF22D3EE), activeTrackColor = Color(0xFF22D3EE))
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        PrimaryButton(
            text = if (isMyTurn && !isAnimating) "LAUNCH AVATAR! 🚀" else if (isAnimating) "Flying..." else "Opponent throwing...",
            enabled = isMyTurn && !isAnimating,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onUpdateState(AvatarThrowEngine.recordThrow(state, myChar, angle, power))
            },
            tag = "avatar_throw_launch_button"
        )
    }
}

@Composable
private fun MeterPill(label: String, meters: Double, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(NovaTheme.colors.blackCard)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = NovaTheme.colors.textMuted)
        Text(
            text = String.format(Locale.getDefault(), "%.1f m", meters),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
            color = accent
        )
    }
}

// =========================================================================
// 8. ROCK PAPER SCISSORS CLASH (Secret Picks, First to 3)
// =========================================================================
@Composable
fun RpsGameView(
    state: RpsState,
    isHost: Boolean,
    isBotMode: Boolean,
    onUpdateState: (RpsState) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val myPick = if (isHost) state.hostPick else state.guestPick
    val oppPick = if (isHost) state.guestPick else state.hostPick

    LaunchedEffect(state.hostPick, state.guestPick, isBotMode) {
        if (isBotMode && state.winner.isEmpty() && state.hostPick.isNotEmpty() && state.guestPick.isEmpty()) {
            delay(420L)
            onUpdateState(RpsEngine.submitPick(state, isHost = false, pick = RpsEngine.pickBotMove()))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 390.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "First to 3 wins • Round ${state.round}",
            style = MaterialTheme.typography.labelLarge,
            color = Color(0xFF34D399)
        )
        Spacer(modifier = Modifier.height(14.dp))

        // Reveal Panel
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(NovaTheme.colors.blackCard)
                .border(1.dp, Color(0xFF34D399).copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                .padding(20.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val myLast = if (isHost) state.lastHostPick else state.lastGuestPick
            val oppLast = if (isHost) state.lastGuestPick else state.lastHostPick
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("YOU", style = MaterialTheme.typography.labelSmall, color = NovaTheme.colors.textMuted)
                Text(RpsEngine.emojiFor(myPick.ifEmpty { myLast }), fontSize = 46.sp)
                Text(
                    if (myPick.isNotEmpty()) "Locked!" else RpsEngine.labelFor(myLast),
                    style = MaterialTheme.typography.labelSmall,
                    color = NovaTheme.colors.textSecondary
                )
            }
            Text("VS", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black), color = NovaTheme.colors.accentPeachLink)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("OPP", style = MaterialTheme.typography.labelSmall, color = NovaTheme.colors.textMuted)
                Text(
                    if (oppPick.isNotEmpty()) "🔒" else RpsEngine.emojiFor(oppLast),
                    fontSize = 46.sp
                )
                Text(
                    if (oppPick.isNotEmpty()) "Ready!" else RpsEngine.labelFor(oppLast),
                    style = MaterialTheme.typography.labelSmall,
                    color = NovaTheme.colors.textSecondary
                )
            }
        }

        if (state.lastOutcome.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            val text = when {
                state.lastOutcome == "D" -> "Draw! Pick again"
                (state.lastOutcome == "H" && isHost) || (state.lastOutcome == "G" && !isHost) -> "You won that round!"
                else -> "Opponent took that round"
            }
            Text(text, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = NovaTheme.colors.textPrimary)
        }

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            listOf("R", "P", "S").forEach { code ->
                val selected = myPick == code
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rps_pick_$code")
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            if (selected) Color(0xFF34D399).copy(alpha = 0.25f) else NovaTheme.colors.blackCard
                        )
                        .border(
                            width = if (selected) 2.5.dp else 1.2.dp,
                            color = if (selected) Color(0xFF34D399) else NovaTheme.colors.glassBorderStrong,
                            shape = RoundedCornerShape(22.dp)
                        )
                        .clickable(enabled = state.winner.isEmpty() && myPick.isEmpty()) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateState(RpsEngine.submitPick(state, isHost, code))
                        }
                        .padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(RpsEngine.emojiFor(code), fontSize = 36.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = RpsEngine.labelFor(code),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = NovaTheme.colors.textPrimary
                    )
                }
            }
        }
    }
}

// =========================================================================
// 9. REACTION DUEL (Tap fast when it turns GREEN!)
// =========================================================================
@Composable
fun ReactionDuelGameView(
    state: ReactionDuelState,
    isHost: Boolean,
    isBotMode: Boolean,
    onUpdateState: (ReactionDuelState) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var phase by remember(state.round) { mutableStateOf("ready") } // ready, waiting, go, done
    var goTimestampMs by remember { mutableLongStateOf(0L) }
    var lastMyMs by remember(state.round) { mutableLongStateOf(-1L) }

    val mySubmitted = if (isHost) state.hostMs != -1L else state.guestMs != -1L

    LaunchedEffect(phase) {
        if (phase == "waiting") {
            delay(Random.nextLong(1400L, 3800L))
            if (phase == "waiting") {
                goTimestampMs = System.currentTimeMillis()
                phase = "go"
            }
        }
    }

    LaunchedEffect(state.hostMs, state.guestMs, isBotMode) {
        if (isBotMode && state.winner.isEmpty() && state.hostMs != -1L && state.guestMs == -1L) {
            delay(400L)
            onUpdateState(ReactionDuelEngine.submitTime(state, isHost = false, ReactionDuelEngine.botReactionMs()))
        }
    }

    val padColor by animateColorAsState(
        targetValue = when (phase) {
            "waiting" -> Color(0xFFBE123C)
            "go" -> Color(0xFF10B981)
            "done" -> Color(0xFF334155)
            else -> Color(0xFF4C1D95)
        },
        label = "react_color"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 390.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "First to 2 fastest taps wins • Round ${state.round}",
            style = MaterialTheme.typography.labelLarge,
            color = Color(0xFFF472B6)
        )
        Spacer(modifier = Modifier.height(18.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .testTag("reaction_pad")
                .clip(RoundedCornerShape(28.dp))
                .background(padColor)
                .border(2.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(28.dp))
                .clickable(enabled = state.winner.isEmpty() && !mySubmitted) {
                    when (phase) {
                        "ready" -> phase = "waiting"
                        "waiting" -> {
                            // False start!
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            lastMyMs = ReactionDuelState.FALSE_START_MS
                            phase = "done"
                            onUpdateState(ReactionDuelEngine.submitTime(state, isHost, ReactionDuelState.FALSE_START_MS))
                        }
                        "go" -> {
                            val elapsed = (System.currentTimeMillis() - goTimestampMs).coerceAtLeast(45L)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastMyMs = elapsed
                            phase = "done"
                            onUpdateState(ReactionDuelEngine.submitTime(state, isHost, elapsed))
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(20.dp)) {
                Text(
                    text = when {
                        mySubmitted -> "Waiting for opponent..."
                        phase == "ready" -> "TAP TO START"
                        phase == "waiting" -> "WAIT FOR GREEN..."
                        phase == "go" -> "TAP NOW! ⚡"
                        lastMyMs == ReactionDuelState.FALSE_START_MS -> "Too early!"
                        else -> "${lastMyMs} ms"
                    },
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when {
                        phase == "ready" -> "Test your reflexes in milliseconds"
                        phase == "waiting" -> "Don't tap too soon!"
                        phase == "go" -> "Hit anywhere on the pad"
                        else -> "Round logged"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }
    }
}

// =========================================================================
// 10. PENALTY SHOOTOUT (Shooter vs Goalie, Left/Center/Right)
// =========================================================================
@Composable
fun PenaltyShootoutGameView(
    state: PenaltyShootoutState,
    isHost: Boolean,
    isBotMode: Boolean,
    myAvatar: SnapAvatarConfig,
    oppAvatar: SnapAvatarConfig,
    onUpdateState: (PenaltyShootoutState) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val myChar = if (isHost) 'H' else 'G'
    val amIShooter = state.shooter == myChar
    val myPick = if (amIShooter) state.shootPick else state.divePick
    val oppPick = if (amIShooter) state.divePick else state.shootPick

    LaunchedEffect(state.shootPick, state.divePick, isBotMode) {
        if (isBotMode && state.winner.isEmpty()) {
            val botIsShooter = !amIShooter
            if (botIsShooter && state.shootPick.isEmpty() && state.divePick.isNotEmpty()) {
                delay(420L)
                onUpdateState(PenaltyShootoutEngine.submitPick(state, isShooter = true, PenaltyShootoutEngine.botDir()))
            } else if (!botIsShooter && state.divePick.isEmpty() && state.shootPick.isNotEmpty()) {
                delay(420L)
                onUpdateState(PenaltyShootoutEngine.submitPick(state, isShooter = false, PenaltyShootoutEngine.botDir()))
            }
        }
    }

    val goalieOffset = when (state.lastDivePick) {
        "L" -> (-82).dp
        "R" -> 82.dp
        else -> 0.dp
    }
    val ballOffset = when (state.lastShootPick) {
        "L" -> (-84).dp
        "R" -> 84.dp
        else -> 0.dp
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (amIShooter) "YOU'RE SHOOTING — Pick a corner!" else "YOU'RE GOALIE — Dive to save!",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
            color = Color(0xFFA3E635)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Round ${state.round.coerceAtMost(PenaltyShootoutState.TOTAL_ROUNDS)} of ${PenaltyShootoutState.TOTAL_ROUNDS}" +
                if (state.lastResult.isNotEmpty()) "  •  Last kick: ${state.lastResult}!" else "",
            style = MaterialTheme.typography.labelMedium,
            color = NovaTheme.colors.textSecondary
        )
        Spacer(modifier = Modifier.height(14.dp))

        // Neon Goal Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF0A2212), Color(0xFF14532D)))
                )
                .border(2.dp, Color(0xFFA3E635).copy(alpha = 0.65f), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            // Goal frame
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp)
                    .fillMaxWidth(0.84f)
                    .height(94.dp)
                    .border(3.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            )

            // Goalie Avatar
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 34.dp)
                    .offset(x = goalieOffset)
            ) {
                SnapAvatar(
                    config = if (amIShooter) oppAvatar else myAvatar,
                    size = 54.dp,
                    contentDescription = "Goalie avatar"
                )
            }

            // Soccer ball indicator
            if (state.lastShootPick.isNotEmpty()) {
                Text(
                    text = "⚽",
                    fontSize = 28.sp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 48.dp)
                        .offset(x = ballOffset)
                )
            }

            // Kicker Avatar at bottom
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            ) {
                SnapAvatar(
                    config = if (amIShooter) myAvatar else oppAvatar,
                    size = 44.dp,
                    contentDescription = "Kicker avatar"
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = if (myPick.isNotEmpty()) "Locked in! Waiting for opponent..." else if (oppPick.isNotEmpty()) "Opponent is locked — make your move!" else "Pick Left, Center or Right",
            style = MaterialTheme.typography.labelMedium,
            color = NovaTheme.colors.textSecondary
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf("L" to "Left", "C" to "Center", "R" to "Right").forEach { (code, label) ->
                val selected = myPick == code
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                        .testTag("pen_pick_$code")
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (selected) Color(0xFFA3E635).copy(alpha = 0.25f) else NovaTheme.colors.blackCard
                        )
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) Color(0xFFA3E635) else NovaTheme.colors.glassBorderStrong,
                            shape = RoundedCornerShape(18.dp)
                        )
                        .clickable(enabled = state.winner.isEmpty() && myPick.isEmpty()) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateState(PenaltyShootoutEngine.submitPick(state, isShooter = amIShooter, dir = code))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = NovaTheme.colors.textPrimary
                    )
                }
            }
        }
    }
}
