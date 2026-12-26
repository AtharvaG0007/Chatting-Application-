package com.example.feature.games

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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.SportsEsports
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.designsystem.PrimaryButton
import com.example.core.designsystem.StatCard
import com.example.core.designsystem.StatusBanner
import com.example.core.designsystem.UserAvatar
import com.example.data.model.GameMatch
import com.example.data.model.GameType
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.feature.avatar.SnapAvatarFromConfig
import com.example.ui.theme.NovaTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamesHubScreen(
    currentUserId: String,
    myProfile: PublicProfile?,
    friends: List<PublicProfile>,
    hubState: UiState<GamesHubSnapshot>,
    creatingInvite: Boolean,
    onPlayBot: (GameType) -> Unit,
    onChallengeFriend: (GameType, PublicProfile) -> Unit,
    onOpenMatch: (String) -> Unit,
    onAcceptInvite: (GameMatch) -> Unit,
    onDeclineInvite: (String) -> Unit,
    onOpenAvatarStudio: () -> Unit,
    contentBottomPadding: PaddingValues = PaddingValues(bottom = 112.dp)
) {
    var selectedGameForSheet by remember { mutableStateOf<GameType?>(null) }
    val snap = (hubState as? UiState.Success)?.data
    val incoming = snap?.incomingInvites.orEmpty()
    val active = snap?.activeMatches.orEmpty()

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
        // Header with quick live Avatar Studio badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Games",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = NovaTheme.colors.textPrimary
                )
                Text(
                    text = "10 fast 2-player duels & bot practice",
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaTheme.colors.textSecondary
                )
            }
            Box(
                modifier = Modifier
                    .testTag("games_avatar_badge")
                    .clip(CircleShape)
                    .border(2.dp, NovaTheme.colors.accentOrange, CircleShape)
                    .clickable(onClick = onOpenAvatarStudio)
                    .padding(2.dp)
            ) {
                SnapAvatarFromConfig(
                    encodedConfig = myProfile?.avatarConfig,
                    fallbackSeed = currentUserId,
                    size = 44.dp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Mini Arcade Stats Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(label = "Wins", value = (snap?.wins ?: 0).toString(), modifier = Modifier.weight(1f))
            StatCard(label = "Active", value = active.size.toString(), modifier = Modifier.weight(1f))
            StatCard(label = "Games", value = GameType.entries.size.toString(), modifier = Modifier.weight(1f))
        }

        if (hubState is UiState.Loading) {
            com.example.core.designsystem.GamesHubSkeleton()
        }

        if (hubState is UiState.Error) {
            Spacer(modifier = Modifier.height(12.dp))
            StatusBanner(message = hubState.message, isError = true)
        }

        // Incoming Invites Strip
        if (incoming.isNotEmpty()) {
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "Invites (${incoming.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = NovaTheme.colors.accentPeachLink
            )
            Spacer(modifier = Modifier.height(8.dp))
            incoming.forEach { invite ->
                val type = invite.resolveType()
                val accent = Color(type.accentHex)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(NovaTheme.colors.blackCard)
                        .border(1.2.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SnapAvatarFromConfig(
                        encodedConfig = invite.opponentAvatarConfig(currentUserId),
                        fallbackSeed = invite.opponentUid(currentUserId),
                        size = 42.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${invite.opponentName(currentUserId)} challenged you!",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = NovaTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${type.badgeEmoji} ${type.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                    TextButton(onClick = { onDeclineInvite(invite.id) }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Decline", tint = NovaTheme.colors.textMuted)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent)
                            .clickable { onAcceptInvite(invite) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Play",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.Black
                        )
                    }
                }
            }
        }

        // Active Matches Horizontal Strip
        if (active.isNotEmpty()) {
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "Live & Waiting",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = NovaTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                active.forEach { match ->
                    val type = match.resolveType()
                    val accent = Color(type.accentHex)
                    Row(
                        modifier = Modifier
                            .width(214.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(NovaTheme.colors.blackCard)
                            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                            .clickable { onOpenMatch(match.id) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SnapAvatarFromConfig(
                            encodedConfig = match.opponentAvatarConfig(currentUserId),
                            fallbackSeed = match.opponentUid(currentUserId),
                            size = 38.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = match.opponentName(currentUserId),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = NovaTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (match.status == "invited") "Waiting • ${type.title}" else "${type.badgeEmoji} ${type.title}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = "Open match",
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.SportsEsports,
                contentDescription = null,
                tint = NovaTheme.colors.accentOrange,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "All 10 Games",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = NovaTheme.colors.textPrimary
            )
        }
        Spacer(modifier = Modifier.height(12.dp))

        // 2-Column Neon Game Cards Grid
        GameType.entries.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { gameType ->
                    NeonGameCard(
                        gameType = gameType,
                        onClick = { selectedGameForSheet = gameType },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }

    // Launch Sheet: Instant Bot Practice OR Challenge a Friend
    selectedGameForSheet?.let { gameType ->
        val accent = Color(gameType.accentHex)
        ModalBottomSheet(
            onDismissRequest = { selectedGameForSheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NovaTheme.colors.blackCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(accent.copy(alpha = 0.2f))
                            .border(1.5.dp, accent, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(gameType.badgeEmoji, fontSize = 26.sp)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = gameType.title,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = NovaTheme.colors.textPrimary
                        )
                        Text(
                            text = "${gameType.tagline} • ${gameType.paceLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = accent
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                PrimaryButton(
                    text = "Play vs. Bot (Instant)",
                    onClick = {
                        val gt = gameType
                        selectedGameForSheet = null
                        onPlayBot(gt)
                    },
                    tag = "launch_bot_${gameType.key}"
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.SmartToy,
                        contentDescription = null,
                        tint = NovaTheme.colors.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Challenge a Friend Live",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = NovaTheme.colors.textPrimary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                if (friends.isEmpty()) {
                    Text(
                        text = "Add friends in Chats first, or play vs. Bot right now!",
                        style = MaterialTheme.typography.bodySmall,
                        color = NovaTheme.colors.textMuted,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                } else {
                    friends.forEach { friend ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(NovaTheme.colors.glassFill)
                                .border(1.dp, NovaTheme.colors.glassBorder, RoundedCornerShape(16.dp))
                                .clickable(enabled = !creatingInvite) {
                                    val gt = gameType
                                    selectedGameForSheet = null
                                    onChallengeFriend(gt, friend)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(
                                name = friend.displayName,
                                gradientKey = friend.avatarGradient,
                                avatarData = friend.avatarData,
                                size = 40.dp,
                                showOnlineDot = true,
                                online = friend.online
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = friend.displayName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = NovaTheme.colors.textPrimary
                                )
                                Text(
                                    text = "@${friend.username}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NovaTheme.colors.textMuted
                                )
                            }
                            Text(
                                text = "Invite",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = accent
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun NeonGameCard(
    gameType: GameType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(gameType.accentHex)
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .testTag("game_card_${gameType.key}")
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = 0.22f),
                        NovaTheme.colors.blackCard.copy(alpha = 0.94f)
                    )
                )
            )
            .border(1.3.dp, accent.copy(alpha = 0.62f), shape)
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Text(gameType.badgeEmoji, fontSize = 23.sp)
            }
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = gameType.paceLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = accent
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = gameType.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = NovaTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = gameType.tagline,
            style = MaterialTheme.typography.labelSmall,
            color = NovaTheme.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
