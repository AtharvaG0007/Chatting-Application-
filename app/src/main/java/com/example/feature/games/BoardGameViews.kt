package com.example.feature.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.designsystem.PrimaryButton
import com.example.ui.theme.NovaTheme
import kotlinx.coroutines.delay

// =========================================================================
// 1. TIC-TAC-TOE VIEW (Best of 3)
// =========================================================================
@Composable
fun TicTacToeGameView(
    state: TicTacToeState,
    isHost: Boolean,
    isBotMode: Boolean,
    onUpdateState: (TicTacToeState) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val myMark = if (isHost) 'X' else 'O'
    val botMark = 'O'
    val isMyTurn = state.matchWinner.isEmpty() && state.lastResult.isEmpty() && state.nextMark == myMark
    val winLine = remember(state.board) { TicTacToeEngine.winningLine(state.board)?.toSet().orEmpty() }

    LaunchedEffect(state, isBotMode) {
        if (isBotMode && state.matchWinner.isEmpty() && state.lastResult.isEmpty() && state.nextMark == botMark) {
            delay(480L)
            val pick = TicTacToeEngine.pickBotMove(state, botMark)
            if (pick != -1) {
                onUpdateState(TicTacToeEngine.makeMove(state, pick, botMark))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = when {
                state.lastResult == "X" -> "X wins Round ${state.round}!"
                state.lastResult == "O" -> "O wins Round ${state.round}!"
                state.lastResult == "D" -> "Draw Round ${state.round}!"
                isMyTurn -> "Your turn ($myMark)"
                else -> "Opponent's turn (${state.nextMark})"
            },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = if (isMyTurn) Color(0xFF60A5FA) else NovaTheme.colors.textSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "First to 2 rounds wins • Round ${state.round}",
            style = MaterialTheme.typography.labelMedium,
            color = NovaTheme.colors.textMuted
        )
        Spacer(modifier = Modifier.height(18.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (r in 0..2) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (c in 0..2) {
                        val idx = r * 3 + c
                        val ch = state.board[idx]
                        val inWin = idx in winLine
                        val color = when {
                            ch == 'X' -> Color(0xFF60A5FA)
                            ch == 'O' -> Color(0xFFFF8A4C)
                            else -> Color.Transparent
                        }
                        val scale by animateFloatAsState(
                            targetValue = if (ch != '.') 1f else 0.94f,
                            animationSpec = spring(dampingRatio = 0.55f),
                            label = "ttt_$idx"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .scale(scale)
                                .testTag("ttt_cell_$idx")
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    if (inWin) color.copy(alpha = 0.24f) else NovaTheme.colors.blackCard.copy(alpha = 0.92f)
                                )
                                .border(
                                    width = if (inWin) 2.5.dp else 1.2.dp,
                                    color = if (inWin) color else NovaTheme.colors.glassBorderStrong,
                                    shape = RoundedCornerShape(22.dp)
                                )
                                .clickable(enabled = isMyTurn && ch == '.') {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdateState(TicTacToeEngine.makeMove(state, idx, myMark))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (ch != '.') {
                                Text(
                                    text = ch.toString(),
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.Black,
                                    color = color
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.lastResult.isNotEmpty() && state.matchWinner.isEmpty()) {
            Spacer(modifier = Modifier.height(18.dp))
            PrimaryButton(
                text = "Next Round",
                onClick = { onUpdateState(TicTacToeEngine.nextRound(state)) },
                modifier = Modifier.widthIn(max = 220.dp),
                tag = "ttt_next_round"
            )
        }
    }
}

// =========================================================================
// 2. CONNECT 4 VIEW (7×6 Gravity Discs)
// =========================================================================
@Composable
fun ConnectFourGameView(
    state: ConnectFourState,
    isHost: Boolean,
    isBotMode: Boolean,
    onUpdateState: (ConnectFourState) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val myChar = if (isHost) 'H' else 'G'
    val isMyTurn = state.winner.isEmpty() && state.nextTurn == myChar
    val winSet = remember(state.board, state.winner) {
        if (state.winner == "H" || state.winner == "G") {
            ConnectFourEngine.winningCells(state.board, state.winner.first())
        } else emptySet()
    }

    LaunchedEffect(state, isBotMode) {
        if (isBotMode && state.winner.isEmpty() && state.nextTurn == 'G') {
            delay(520L)
            val col = ConnectFourEngine.pickBotColumn(state, 'G')
            if (col != -1) {
                onUpdateState(ConnectFourEngine.dropDisc(state, col, 'G'))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = when {
                state.winner.isNotEmpty() -> if (state.winner == "D") "Board full — Draw!" else "Four in a row!"
                isMyTurn -> "Tap a column to drop your disc"
                else -> "Opponent is thinking..."
            },
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isMyTurn) Color(0xFFFBBF24) else NovaTheme.colors.textSecondary
        )
        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF172554), Color(0xFF0F172A)))
                )
                .border(1.5.dp, Color(0xFF3B82F6).copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (r in 0..5) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (c in 0..6) {
                        val cell = state.cell(r, c)
                        val isWin = (r to c) in winSet
                        val isLast = r == state.lastRow && c == state.lastCol
                        val discColor by animateColorAsState(
                            targetValue = when (cell) {
                                'H' -> Color(0xFFFBBF24)
                                'G' -> Color(0xFFFB7185)
                                else -> Color(0xFF0A0F1D)
                            },
                            label = "c4_${r}_$c"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("c4_col_$c")
                                .clip(CircleShape)
                                .background(discColor)
                                .border(
                                    width = if (isWin) 3.dp else if (isLast) 2.dp else 1.dp,
                                    color = when {
                                        isWin -> Color.White
                                        isLast -> Color.White.copy(alpha = 0.7f)
                                        else -> Color(0xFF1E3A8A).copy(alpha = 0.55f)
                                    },
                                    shape = CircleShape
                                )
                                .clickable(enabled = isMyTurn && state.cell(0, c) == '.') {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdateState(ConnectFourEngine.dropDisc(state, c, myChar))
                                }
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// 3. EMOJI MEMORY MATCH (4×4)
// =========================================================================
@Composable
fun MemoryMatchGameView(
    state: MemoryMatchState,
    isHost: Boolean,
    isBotMode: Boolean,
    onUpdateState: (MemoryMatchState) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val myChar = if (isHost) 'H' else 'G'
    val ids = remember(state.cards) { state.cardIds() }
    val isMyTurn = state.winner.isEmpty() && state.turn == myChar && state.flippedB == -1

    // Auto-resolve when 2 cards are flipped
    LaunchedEffect(state.flippedA, state.flippedB) {
        if (state.flippedA != -1 && state.flippedB != -1) {
            delay(720L)
            onUpdateState(MemoryMatchEngine.resolveFlipped(state))
        }
    }

    // Bot turn
    LaunchedEffect(state, isBotMode) {
        if (isBotMode && state.winner.isEmpty() && state.turn == 'G' && state.flippedB == -1) {
            delay(520L)
            val pick = MemoryMatchEngine.pickBotFlip(state)
            if (pick != -1) {
                onUpdateState(MemoryMatchEngine.flipCard(state, pick, 'G'))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 380.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = when {
                state.winner.isNotEmpty() -> "All pairs matched!"
                isMyTurn -> "Flip 2 matching emojis!"
                else -> "Opponent is flipping..."
            },
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isMyTurn) Color(0xFF818CF8) else NovaTheme.colors.textSecondary
        )
        Spacer(modifier = Modifier.height(14.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (r in 0..3) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in 0..3) {
                        val idx = r * 4 + c
                        val matched = state.matchedMask.getOrNull(idx) == '1'
                        val flipped = idx == state.flippedA || idx == state.flippedB
                        val emoji = if (idx < ids.size) MemoryMatchState.EMOJIS[ids[idx] % 8] else "✨"
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .testTag("mem_card_$idx")
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    when {
                                        matched -> Color(0xFF34D399).copy(alpha = 0.22f)
                                        flipped -> Color(0xFF818CF8).copy(alpha = 0.28f)
                                        else -> NovaTheme.colors.blackCard
                                    }
                                )
                                .border(
                                    width = if (matched || flipped) 2.dp else 1.dp,
                                    color = when {
                                        matched -> Color(0xFF34D399)
                                        flipped -> Color(0xFF818CF8)
                                        else -> NovaTheme.colors.glassBorderStrong
                                    },
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable(enabled = isMyTurn && !matched && !flipped) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdateState(MemoryMatchEngine.flipCard(state, idx, myChar))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (matched || flipped) emoji else "?",
                                fontSize = if (matched || flipped) 30.sp else 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = NovaTheme.colors.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 4. CHECKERS VIEW (8×8 Capture & Kings)
// =========================================================================
@Composable
fun CheckersGameView(
    state: CheckersState,
    isHost: Boolean,
    isBotMode: Boolean,
    onUpdateState: (CheckersState) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val myChar = if (isHost) 'H' else 'G'
    val isMyTurn = state.winner.isEmpty() && state.turn == myChar
    var selectedIdx by remember(state.turn, state.mustContinueIdx) {
        mutableStateOf(if (state.mustContinueIdx != -1 && isMyTurn) state.mustContinueIdx else -1)
    }

    val allMoves = remember(state) { CheckersEngine.legalMoves(state, state.turn) }
    val validTargets = remember(allMoves, selectedIdx) {
        allMoves.filter { it.from == selectedIdx }.map { it.to }.toSet()
    }

    LaunchedEffect(state, isBotMode) {
        if (isBotMode && state.winner.isEmpty() && state.turn == 'G') {
            delay(520L)
            val botMove = CheckersEngine.pickBotMove(state)
            if (botMove != null) {
                onUpdateState(CheckersEngine.applyMove(state, botMove))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = when {
                state.winner.isNotEmpty() -> "Game Over!"
                state.mustContinueIdx != -1 && isMyTurn -> "Double jump available!"
                isMyTurn -> "Your turn • Tap a piece to move"
                else -> "Opponent's turn..."
            },
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isMyTurn) Color(0xFFFB7185) else NovaTheme.colors.textSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Captured: You ${if (isHost) state.hostCaptured else state.guestCaptured}  •  Opp ${if (isHost) state.guestCaptured else state.hostCaptured}",
            style = MaterialTheme.typography.labelMedium,
            color = NovaTheme.colors.textMuted
        )
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, Color(0xFFFB7185).copy(alpha = 0.5f), RoundedCornerShape(16.dp))
        ) {
            for (displayRow in 0..7) {
                val r = if (isHost) displayRow else 7 - displayRow
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    for (displayCol in 0..7) {
                        val c = if (isHost) displayCol else 7 - displayCol
                        val idx = r * 8 + c
                        val dark = (r + c) % 2 == 1
                        val piece = state.board[idx]
                        val isSelected = idx == selectedIdx
                        val isTarget = idx in validTargets

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(
                                    when {
                                        isSelected -> Color(0xFFFB7185).copy(alpha = 0.38f)
                                        dark -> Color(0xFF1A1E2E)
                                        else -> Color(0xFF2B3146)
                                    }
                                )
                                .clickable(enabled = isMyTurn && dark) {
                                    when {
                                        isTarget -> {
                                            val move = allMoves.firstOrNull { it.from == selectedIdx && it.to == idx }
                                            if (move != null) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedIdx = -1
                                                onUpdateState(CheckersEngine.applyMove(state, move))
                                            }
                                        }
                                        CheckersEngine.isOwn(piece, myChar) && allMoves.any { it.from == idx } -> {
                                            selectedIdx = idx
                                        }
                                        else -> selectedIdx = -1
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isTarget) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF34D399).copy(alpha = 0.8f))
                                )
                            }
                            if (piece != '.') {
                                val isHostPiece = piece == 'h' || piece == 'H'
                                val isKing = piece == 'H' || piece == 'G'
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize(0.76f)
                                        .clip(CircleShape)
                                        .background(
                                            if (isHostPiece) Color(0xFFFB7185) else Color(0xFFE4E4E7)
                                        )
                                        .border(
                                            width = 2.dp,
                                            color = if (isHostPiece) Color(0xFFFDA4AF) else Color(0xFF94A3B8),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isKing) {
                                        Text(
                                            text = "♛",
                                            fontSize = 16.sp,
                                            color = if (isHostPiece) Color(0xFFFDE047) else Color(0xFF18181B),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 5. CHESS VIEW (8×8 Full Legal Moves)
// =========================================================================
@Composable
fun ChessGameView(
    state: ChessState,
    isHost: Boolean,
    isBotMode: Boolean,
    onUpdateState: (ChessState) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val myChar = if (isHost) 'H' else 'G'
    val isMyTurn = state.winner.isEmpty() && state.turn == myChar
    var selectedIdx by remember(state.board, state.turn) { mutableStateOf(-1) }
    val legalTargets = remember(state, selectedIdx) {
        if (selectedIdx in 0..63 && isMyTurn) ChessEngine.legalMovesFrom(state, selectedIdx).toSet()
        else emptySet()
    }
    val kingInCheckIdx = remember(state.board, state.inCheck, state.turn) {
        if (state.inCheck) state.board.indexOf(if (state.turn == 'H') 'K' else 'k') else -1
    }

    LaunchedEffect(state, isBotMode) {
        if (isBotMode && state.winner.isEmpty() && state.turn == 'G') {
            delay(550L)
            val botMove = ChessEngine.pickBotMove(state)
            if (botMove != null) {
                onUpdateState(ChessEngine.applyMove(state, botMove.from, botMove.to))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = when {
                state.winner.isNotEmpty() -> if (state.winner == "D") "Stalemate — Draw!" else "Checkmate!"
                state.inCheck && isMyTurn -> "CHECK! Protect your King"
                isMyTurn -> if (isHost) "Your turn (White)" else "Your turn (Black)"
                else -> "Opponent thinking..."
            },
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = when {
                state.inCheck -> Color(0xFFFB7185)
                isMyTurn -> Color(0xFFA78BFA)
                else -> NovaTheme.colors.textSecondary
            }
        )
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, Color(0xFFA78BFA).copy(alpha = 0.6f), RoundedCornerShape(16.dp))
        ) {
            for (displayRow in 0..7) {
                val r = if (isHost) displayRow else 7 - displayRow
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    for (displayCol in 0..7) {
                        val c = if (isHost) displayCol else 7 - displayCol
                        val idx = r * 8 + c
                        val dark = (r + c) % 2 == 1
                        val piece = state.board[idx]
                        val isSelected = idx == selectedIdx
                        val isTarget = idx in legalTargets
                        val isLast = idx == state.lastFrom || idx == state.lastTo
                        val isCheckKing = idx == kingInCheckIdx

                        val bg = when {
                            isCheckKing -> Color(0xFFEF4444).copy(alpha = 0.62f)
                            isSelected -> Color(0xFFA78BFA).copy(alpha = 0.50f)
                            isLast -> Color(0xFFFBBF24).copy(alpha = 0.24f)
                            dark -> Color(0xFF1F2438)
                            else -> Color(0xFF39415D)
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .testTag("chess_sq_$idx")
                                .background(bg)
                                .clickable(enabled = isMyTurn) {
                                    when {
                                        isTarget -> {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val from = selectedIdx
                                            selectedIdx = -1
                                            onUpdateState(ChessEngine.applyMove(state, from, idx))
                                        }
                                        ChessEngine.belongsTo(piece, myChar) -> {
                                            selectedIdx = if (selectedIdx == idx) -1 else idx
                                        }
                                        else -> selectedIdx = -1
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (piece != '.') {
                                val white = ChessEngine.isWhite(piece)
                                Text(
                                    text = ChessEngine.pieceSymbol(piece),
                                    fontSize = 28.sp,
                                    color = if (white) Color(0xFFFFFBEB) else Color(0xFF0F172A),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (isTarget) {
                                if (piece != '.') {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize(0.86f)
                                            .border(2.5.dp, Color(0xFF34D399), CircleShape)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(13.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF34D399).copy(alpha = 0.85f))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
