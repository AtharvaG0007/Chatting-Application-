package com.example.feature.games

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.designsystem.BackgroundVariant
import com.example.core.designsystem.NovaBackground
import com.example.core.designsystem.PrimaryButton
import com.example.core.designsystem.RoundIconButton
import com.example.core.designsystem.SecondaryButton
import com.example.data.model.GameMatch
import com.example.data.model.GameType
import com.example.feature.avatar.SnapAvatar
import com.example.feature.avatar.SnapAvatarConfig
import com.example.ui.theme.NovaTheme

@Composable
fun GameArenaRoute(
    currentUserId: String,
    myName: String,
    myAvatarEncoded: String,
    gamesViewModel: GamesViewModel,
    onlineGameId: String? = null,
    botGameTypeKey: String? = null,
    onBack: () -> Unit
) {
    val isBotMode = onlineGameId == null
    if (isBotMode) {
        val gameType = remember(botGameTypeKey) { GameType.fromKey(botGameTypeKey) }
        var localStateJson by remember(gameType) { mutableStateOf(initialStateJsonFor(gameType)) }
        val myAvatar = remember(myAvatarEncoded, currentUserId) {
            SnapAvatarConfig.decode(myAvatarEncoded, currentUserId)
        }
        val botAvatar = remember(gameType) {
            SnapAvatarConfig.fromSeed("nova_bot_${gameType.key}")
        }
        GameArenaContent(
            gameType = gameType,
            isBotMode = true,
            isHost = true,
            waitingForInvite = false,
            myName = myName.ifBlank { "You" },
            oppName = "Nova Bot",
            myAvatar = myAvatar,
            oppAvatar = botAvatar,
            stateJson = localStateJson,
            onPushState = { nextJson, _, _, _, _, _ ->
                localStateJson = nextJson
            },
            onRematch = {
                localStateJson = initialStateJsonFor(gameType)
            },
            onBack = onBack
        )
    } else {
        val matchFlow = remember(onlineGameId) { gamesViewModel.observeSingleMatch(onlineGameId) }
        val match by matchFlow.collectAsStateWithLifecycle(initialValue = null)
        val current = match
        if (current == null) {
            NovaBackground(variant = BackgroundVariant.Chats) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = NovaTheme.colors.accentOrange)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Joining match...", color = NovaTheme.colors.textSecondary)
                    }
                }
            }
        } else {
            val isHost = current.hostUid == currentUserId
            val myAvatar = remember(current.myAvatarConfig(currentUserId), currentUserId) {
                SnapAvatarConfig.decode(current.myAvatarConfig(currentUserId), currentUserId)
            }
            val oppAvatar = remember(current.opponentAvatarConfig(currentUserId), current.opponentUid(currentUserId)) {
                SnapAvatarConfig.decode(current.opponentAvatarConfig(currentUserId), current.opponentUid(currentUserId))
            }
            var latestTugLocal by remember(current.id) { mutableStateOf(TugOfWarState.decode(current.stateJson)) }
            LaunchedEffect(current.stateJson) {
                if (current.resolveType() == GameType.TugOfWar) {
                    val remote = TugOfWarState.decode(current.stateJson)
                    latestTugLocal = remote.copy(
                        hostPulls = maxOf(remote.hostPulls, latestTugLocal.hostPulls),
                        guestPulls = maxOf(remote.guestPulls, latestTugLocal.guestPulls)
                    )
                }
            }

            GameArenaContent(
                gameType = current.resolveType(),
                isBotMode = false,
                isHost = isHost,
                waitingForInvite = current.status == "invited",
                myName = if (isHost) current.hostName.ifBlank { myName } else current.guestName.ifBlank { myName },
                oppName = current.opponentName(currentUserId),
                myAvatar = myAvatar,
                oppAvatar = oppAvatar,
                stateJson = if (current.resolveType() == GameType.TugOfWar) latestTugLocal.encode() else current.stateJson,
                onPushState = { nextJson, nextWinnerCode, nextTurnIsHost, round, hostScore, guestScore ->
                    if (current.resolveType() == GameType.TugOfWar) {
                        latestTugLocal = TugOfWarState.decode(nextJson)
                    }
                    val status = when {
                        nextWinnerCode.isNotEmpty() -> "finished"
                        else -> "active"
                    }
                    val winnerUid = when (nextWinnerCode) {
                        "H" -> current.hostUid
                        "G" -> current.guestUid
                        "D" -> "draw"
                        else -> ""
                    }
                    val turnUid = if (nextTurnIsHost) current.hostUid else current.guestUid
                    gamesViewModel.pushMatchState(
                        gameId = current.id,
                        status = status,
                        currentTurnUid = turnUid,
                        winnerUid = winnerUid,
                        round = round,
                        hostScore = hostScore,
                        guestScore = guestScore,
                        stateJson = nextJson
                    )
                },
                onPushTugDelta = { deltaPulls, nextLocal ->
                    latestTugLocal = nextLocal
                    gamesViewModel.pushTugOfWarDelta(
                        gameId = current.id,
                        isHost = isHost,
                        deltaPulls = deltaPulls
                    )
                },
                onRematch = {
                    gamesViewModel.pushMatchState(
                        gameId = current.id,
                        status = "active",
                        currentTurnUid = current.hostUid,
                        winnerUid = "",
                        round = 1,
                        hostScore = 0,
                        guestScore = 0,
                        stateJson = initialStateJsonFor(current.resolveType())
                    )
                },
                onBack = onBack
            )
        }
    }
}

@Composable
private fun GameArenaContent(
    gameType: GameType,
    isBotMode: Boolean,
    isHost: Boolean,
    waitingForInvite: Boolean,
    myName: String,
    oppName: String,
    myAvatar: SnapAvatarConfig,
    oppAvatar: SnapAvatarConfig,
    stateJson: String,
    onPushState: (
        stateJson: String,
        winnerCode: String,
        nextTurnIsHost: Boolean,
        round: Int,
        hostScore: Int,
        guestScore: Int
    ) -> Unit,
    onPushTugDelta: ((deltaPulls: Int, nextLocal: TugOfWarState) -> Unit)? = null,
    onRematch: () -> Unit,
    onBack: () -> Unit
) {
    val accent = Color(gameType.accentHex)

    // Derive winner code & scoreboard values uniformly across all 10 games
    val (winnerCode, myScoreText, oppScoreText) = remember(gameType, stateJson, isHost) {
        when (gameType) {
            GameType.TugOfWar -> {
                val s = TugOfWarState.decode(stateJson)
                Triple(s.winner, if (isHost) "${s.hostPulls}" else "${s.guestPulls}", if (isHost) "${s.guestPulls}" else "${s.hostPulls}")
            }
            GameType.AvatarThrow -> {
                val s = AvatarThrowState.decode(stateJson)
                Triple(
                    s.winner,
                    String.format("%.0fm", if (isHost) s.hostBestMeters else s.guestBestMeters),
                    String.format("%.0fm", if (isHost) s.guestBestMeters else s.hostBestMeters)
                )
            }
            GameType.Chess -> {
                val s = ChessState.decode(stateJson)
                Triple(s.winner, if (isHost) "♔" else "♚", if (isHost) "♚" else "♔")
            }
            GameType.Checkers -> {
                val s = CheckersState.decode(stateJson)
                Triple(s.winner, if (isHost) "${s.hostCaptured}" else "${s.guestCaptured}", if (isHost) "${s.guestCaptured}" else "${s.hostCaptured}")
            }
            GameType.ConnectFour -> {
                val s = ConnectFourState.decode(stateJson)
                Triple(s.winner, if (isHost) "🟡" else "🔴", if (isHost) "🔴" else "🟡")
            }
            GameType.TicTacToe -> {
                val s = TicTacToeState.decode(stateJson)
                Triple(s.matchWinner, if (isHost) "${s.hostWins}" else "${s.guestWins}", if (isHost) "${s.guestWins}" else "${s.hostWins}")
            }
            GameType.RockPaperScissors -> {
                val s = RpsState.decode(stateJson)
                Triple(s.winner, if (isHost) "${s.hostWins}" else "${s.guestWins}", if (isHost) "${s.guestWins}" else "${s.hostWins}")
            }
            GameType.ReactionDuel -> {
                val s = ReactionDuelState.decode(stateJson)
                Triple(s.winner, if (isHost) "${s.hostWins}" else "${s.guestWins}", if (isHost) "${s.guestWins}" else "${s.hostWins}")
            }
            GameType.MemoryMatch -> {
                val s = MemoryMatchState.decode(stateJson)
                Triple(s.winner, if (isHost) "${s.hostPairs}" else "${s.guestPairs}", if (isHost) "${s.guestPairs}" else "${s.hostPairs}")
            }
            GameType.PenaltyShootout -> {
                val s = PenaltyShootoutState.decode(stateJson)
                Triple(s.winner, if (isHost) "${s.hostGoals}" else "${s.guestGoals}", if (isHost) "${s.guestGoals}" else "${s.hostGoals}")
            }
        }
    }

    NovaBackground(variant = BackgroundVariant.Base) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundIconButton(
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Back to games",
                    onClick = onBack,
                    tag = "arena_back_button"
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${gameType.badgeEmoji} ${gameType.title}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = NovaTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isBotMode) "Practice vs Bot" else "Live 2-Player Match",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                }
                RoundIconButton(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = "Restart match",
                    onClick = onRematch,
                    tag = "arena_restart_button"
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Player vs Player Live Score Bar with SnapAvatars
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(NovaTheme.colors.blackCard.copy(alpha = 0.92f))
                    .border(1.2.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    SnapAvatar(config = myAvatar, size = 40.dp, contentDescription = myName)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = myName,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = NovaTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(myScoreText, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black), color = accent)
                    }
                }
                Text("VS", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black), color = NovaTheme.colors.textMuted)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = oppName,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = NovaTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(oppScoreText, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black), color = Color(0xFFFB7185))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    SnapAvatar(config = oppAvatar, size = 40.dp, contentDescription = oppName)
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Main Playable Board
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (waitingForInvite) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(NovaTheme.colors.blackCard)
                            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = accent)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Waiting for $oppName to join...",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = NovaTheme.colors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "They got a discreet notification — match starts automatically when they tap Play!",
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTheme.colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    when (gameType) {
                        GameType.TicTacToe -> TicTacToeGameView(
                            state = TicTacToeState.decode(stateJson),
                            isHost = isHost,
                            isBotMode = isBotMode,
                            onUpdateState = { ns ->
                                onPushState(ns.encode(), ns.matchWinner, ns.nextMark == 'X', ns.round, ns.hostWins, ns.guestWins)
                            }
                        )
                        GameType.ConnectFour -> ConnectFourGameView(
                            state = ConnectFourState.decode(stateJson),
                            isHost = isHost,
                            isBotMode = isBotMode,
                            onUpdateState = { ns ->
                                onPushState(ns.encode(), ns.winner, ns.nextTurn == 'H', 1, 0, 0)
                            }
                        )
                        GameType.MemoryMatch -> MemoryMatchGameView(
                            state = MemoryMatchState.decode(stateJson),
                            isHost = isHost,
                            isBotMode = isBotMode,
                            onUpdateState = { ns ->
                                onPushState(ns.encode(), ns.winner, ns.turn == 'H', 1, ns.hostPairs, ns.guestPairs)
                            }
                        )
                        GameType.Checkers -> CheckersGameView(
                            state = CheckersState.decode(stateJson),
                            isHost = isHost,
                            isBotMode = isBotMode,
                            onUpdateState = { ns ->
                                onPushState(ns.encode(), ns.winner, ns.turn == 'H', 1, ns.hostCaptured, ns.guestCaptured)
                            }
                        )
                        GameType.Chess -> ChessGameView(
                            state = ChessState.decode(stateJson),
                            isHost = isHost,
                            isBotMode = isBotMode,
                            onUpdateState = { ns ->
                                onPushState(ns.encode(), ns.winner, ns.turn == 'H', 1, 0, 0)
                            }
                        )
                        GameType.TugOfWar -> TugOfWarGameView(
                            state = TugOfWarState.decode(stateJson),
                            isHost = isHost,
                            isBotMode = isBotMode,
                            myAvatar = myAvatar,
                            oppAvatar = oppAvatar,
                            onCommitDelta = { delta, ns ->
                                val handler = onPushTugDelta
                                if (!isBotMode && handler != null && delta > 0) {
                                    handler(delta, ns)
                                } else {
                                    onPushState(ns.encode(), ns.winner, true, 1, ns.hostPulls, ns.guestPulls)
                                }
                            }
                        )
                        GameType.AvatarThrow -> AvatarThrowGameView(
                            state = AvatarThrowState.decode(stateJson),
                            isHost = isHost,
                            isBotMode = isBotMode,
                            myAvatar = myAvatar,
                            oppAvatar = oppAvatar,
                            onUpdateState = { ns ->
                                onPushState(
                                    ns.encode(),
                                    ns.winner,
                                    ns.turn == 'H',
                                    maxOf(ns.hostAttempts, ns.guestAttempts).coerceAtLeast(1),
                                    ns.hostBestMeters.toInt(),
                                    ns.guestBestMeters.toInt()
                                )
                            }
                        )
                        GameType.RockPaperScissors -> RpsGameView(
                            state = RpsState.decode(stateJson),
                            isHost = isHost,
                            isBotMode = isBotMode,
                            onUpdateState = { ns ->
                                onPushState(ns.encode(), ns.winner, true, ns.round, ns.hostWins, ns.guestWins)
                            }
                        )
                        GameType.ReactionDuel -> ReactionDuelGameView(
                            state = ReactionDuelState.decode(stateJson),
                            isHost = isHost,
                            isBotMode = isBotMode,
                            onUpdateState = { ns ->
                                onPushState(ns.encode(), ns.winner, true, ns.round, ns.hostWins, ns.guestWins)
                            }
                        )
                        GameType.PenaltyShootout -> PenaltyShootoutGameView(
                            state = PenaltyShootoutState.decode(stateJson),
                            isHost = isHost,
                            isBotMode = isBotMode,
                            myAvatar = myAvatar,
                            oppAvatar = oppAvatar,
                            onUpdateState = { ns ->
                                onPushState(ns.encode(), ns.winner, ns.shooter == 'H', ns.round, ns.hostGoals, ns.guestGoals)
                            }
                        )
                    }
                }
            }
        }

        // Victory / Defeat / Draw Overlay
        if (winnerCode.isNotEmpty() && !waitingForInvite) {
            val iWon = (winnerCode == "H" && isHost) || (winnerCode == "G" && !isHost)
            val isDraw = winnerCode == "D"
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .clip(RoundedCornerShape(28.dp))
                        .background(NovaTheme.colors.blackCard)
                        .border(2.dp, if (iWon) Color(0xFF34D399) else accent, RoundedCornerShape(28.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = when {
                            iWon -> "🏆"
                            isDraw -> "🤝"
                            else -> "😤"
                        },
                        fontSize = 52.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = when {
                            iWon -> "YOU WIN!"
                            isDraw -> "IT'S A DRAW!"
                            else -> "$oppName WINS!"
                        },
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                        color = if (iWon) Color(0xFF34D399) else NovaTheme.colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SnapAvatar(
                        config = if (iWon) myAvatar else oppAvatar,
                        size = 72.dp,
                        contentDescription = "Winner avatar"
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    PrimaryButton(
                        text = "Rematch",
                        onClick = onRematch,
                        tag = "arena_rematch_button"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SecondaryButton(
                        text = "Back to Games",
                        onClick = onBack,
                        tag = "arena_exit_button"
                    )
                }
            }
        }
    }
}
