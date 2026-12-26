package com.example.feature.games

import kotlin.math.abs
import kotlin.random.Random

/**
 * Zero-dependency flat key-value codec encoded as valid JSON strings (e.g. {"k":"v"})
 * so all 10 game engines run identically in Android and pure JVM unit tests.
 */
object GameStateCodec {
    fun encode(fields: Map<String, String>): String {
        val sb = StringBuilder("{")
        var first = true
        fields.forEach { (rawKey, rawVal) ->
            val key = escape(rawKey)
            val value = escape(rawVal)
            if (!first) sb.append(',')
            sb.append('"').append(key).append("\":\"").append(value).append('"')
            first = false
        }
        sb.append('}')
        return sb.toString()
    }

    fun decode(json: String?): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        val trimmed = json.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return emptyMap()
        val result = LinkedHashMap<String, String>()
        var i = 1
        val n = trimmed.length - 1
        while (i < n) {
            while (i < n && (trimmed[i].isWhitespace() || trimmed[i] == ',')) i++
            if (i >= n || trimmed[i] != '"') break
            val (key, afterKey) = readJsonString(trimmed, i)
            i = afterKey
            while (i < n && (trimmed[i].isWhitespace() || trimmed[i] == ':')) i++
            if (i >= n) break
            if (trimmed[i] == '"') {
                val (value, afterVal) = readJsonString(trimmed, i)
                result[key] = value
                i = afterVal
            } else {
                val start = i
                while (i < n && trimmed[i] != ',') i++
                result[key] = trimmed.substring(start, i).trim().trim('"')
            }
        }
        return result
    }

    private fun escape(s: String): String =
        s.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")

    private fun readJsonString(src: String, start: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var i = start + 1
        while (i < src.length) {
            val c = src[i]
            if (c == '\\' && i + 1 < src.length) {
                val next = src[i + 1]
                when (next) {
                    'n' -> sb.append('\n')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    else -> sb.append(next)
                }
                i += 2
            } else if (c == '"') {
                return sb.toString() to (i + 1)
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString() to i
    }
}

// =========================================================================
// 1. TIC-TAC-TOE (Best of 3)
// =========================================================================
data class TicTacToeState(
    val board: String = ".........", // 9 chars: '.', 'X' (host), 'O' (guest)
    val nextMark: Char = 'X',
    val hostWins: Int = 0,
    val guestWins: Int = 0,
    val round: Int = 1,
    val lastResult: String = "", // "", "X", "O", "D"
    val matchWinner: String = "" // "", "H", "G"
) {
    fun encode(): String = GameStateCodec.encode(
        mapOf(
            "b" to board,
            "n" to nextMark.toString(),
            "hw" to hostWins.toString(),
            "gw" to guestWins.toString(),
            "r" to round.toString(),
            "lr" to lastResult,
            "mw" to matchWinner
        )
    )

    companion object {
        fun decode(json: String?): TicTacToeState {
            val m = GameStateCodec.decode(json)
            val b = m["b"]?.takeIf { it.length == 9 } ?: "........."
            val n = m["n"]?.firstOrNull()?.takeIf { it == 'X' || it == 'O' } ?: 'X'
            return TicTacToeState(
                board = b,
                nextMark = n,
                hostWins = m["hw"]?.toIntOrNull() ?: 0,
                guestWins = m["gw"]?.toIntOrNull() ?: 0,
                round = m["r"]?.toIntOrNull() ?: 1,
                lastResult = m["lr"].orEmpty(),
                matchWinner = m["mw"].orEmpty()
            )
        }
    }
}

object TicTacToeEngine {
    private val LINES = listOf(
        intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
        intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
        intArrayOf(0, 4, 8), intArrayOf(2, 4, 6)
    )

    fun initialState(): TicTacToeState = TicTacToeState()

    fun checkWinner(board: String): Char? {
        for (line in LINES) {
            val a = board[line[0]]
            if (a != '.' && a == board[line[1]] && a == board[line[2]]) return a
        }
        return if (board.none { it == '.' }) 'D' else null
    }

    fun winningLine(board: String): IntArray? {
        for (line in LINES) {
            val a = board[line[0]]
            if (a != '.' && a == board[line[1]] && a == board[line[2]]) return line
        }
        return null
    }

    fun makeMove(state: TicTacToeState, index: Int, mark: Char): TicTacToeState {
        if (state.matchWinner.isNotEmpty() || state.lastResult.isNotEmpty()) return state
        if (index !in 0..8 || state.board[index] != '.' || state.nextMark != mark) return state
        val chars = state.board.toCharArray()
        chars[index] = mark
        val nextBoard = String(chars)
        val roundWin = checkWinner(nextBoard)
        if (roundWin == null) {
            return state.copy(
                board = nextBoard,
                nextMark = if (mark == 'X') 'O' else 'X'
            )
        }
        val hw = state.hostWins + if (roundWin == 'X') 1 else 0
        val gw = state.guestWins + if (roundWin == 'O') 1 else 0
        val matchWinner = when {
            hw >= 2 -> "H"
            gw >= 2 -> "G"
            else -> ""
        }
        return state.copy(
            board = nextBoard,
            hostWins = hw,
            guestWins = gw,
            lastResult = roundWin.toString(),
            matchWinner = matchWinner
        )
    }

    fun nextRound(state: TicTacToeState): TicTacToeState {
        if (state.matchWinner.isNotEmpty()) return initialState()
        val nextStarter = if ((state.round + 1) % 2 == 0) 'O' else 'X'
        return state.copy(
            board = ".........",
            nextMark = nextStarter,
            round = state.round + 1,
            lastResult = ""
        )
    }

    fun pickBotMove(state: TicTacToeState, botMark: Char = 'O', rng: Random = Random.Default): Int {
        val empties = (0..8).filter { state.board[it] == '.' }
        if (empties.isEmpty()) return -1
        val opp = if (botMark == 'O') 'X' else 'O'
        // 1. Immediate win
        for (i in empties) {
            val test = state.board.toCharArray().apply { this[i] = botMark }.let(::String)
            if (checkWinner(test) == botMark) return i
        }
        // 2. Block opponent win
        for (i in empties) {
            val test = state.board.toCharArray().apply { this[i] = opp }.let(::String)
            if (checkWinner(test) == opp) return i
        }
        // 3. Center or corners
        if (4 in empties && rng.nextFloat() < 0.85f) return 4
        val corners = listOf(0, 2, 6, 8).filter { it in empties }
        if (corners.isNotEmpty() && rng.nextFloat() < 0.75f) return corners[rng.nextInt(corners.size)]
        return empties[rng.nextInt(empties.size)]
    }
}

// =========================================================================
// 2. CONNECT 4 (7 columns × 6 rows)
// =========================================================================
data class ConnectFourState(
    val board: String = ".".repeat(42), // row-major 6×7: '.', 'H', 'G'
    val nextTurn: Char = 'H',
    val lastCol: Int = -1,
    val lastRow: Int = -1,
    val winner: String = "" // "", "H", "G", "D"
) {
    fun cell(row: Int, col: Int): Char = board[row * 7 + col]
    fun encode(): String = GameStateCodec.encode(
        mapOf(
            "b" to board,
            "t" to nextTurn.toString(),
            "lc" to lastCol.toString(),
            "lr" to lastRow.toString(),
            "w" to winner
        )
    )

    companion object {
        const val ROWS = 6
        const val COLS = 7
        fun decode(json: String?): ConnectFourState {
            val m = GameStateCodec.decode(json)
            val b = m["b"]?.takeIf { it.length == 42 } ?: ".".repeat(42)
            return ConnectFourState(
                board = b,
                nextTurn = m["t"]?.firstOrNull()?.takeIf { it == 'H' || it == 'G' } ?: 'H',
                lastCol = m["lc"]?.toIntOrNull() ?: -1,
                lastRow = m["lr"]?.toIntOrNull() ?: -1,
                winner = m["w"].orEmpty()
            )
        }
    }
}

object ConnectFourEngine {
    fun initialState(): ConnectFourState = ConnectFourState()

    fun dropDisc(state: ConnectFourState, col: Int, player: Char): ConnectFourState {
        if (state.winner.isNotEmpty() || state.nextTurn != player || col !in 0..6) return state
        val targetRow = (5 downTo 0).firstOrNull { state.cell(it, col) == '.' } ?: return state
        val chars = state.board.toCharArray()
        chars[targetRow * 7 + col] = player
        val nextBoard = String(chars)
        val win = when {
            hasFourInRow(nextBoard, player) -> player.toString()
            nextBoard.none { it == '.' } -> "D"
            else -> ""
        }
        return state.copy(
            board = nextBoard,
            nextTurn = if (player == 'H') 'G' else 'H',
            lastCol = col,
            lastRow = targetRow,
            winner = win
        )
    }

    fun winningCells(board: String, player: Char): Set<Pair<Int, Int>> {
        val dirs = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)
        for (r in 0..5) {
            for (c in 0..6) {
                if (board[r * 7 + c] != player) continue
                for ((dr, dc) in dirs) {
                    val cells = mutableSetOf<Pair<Int, Int>>()
                    for (k in 0..3) {
                        val nr = r + dr * k
                        val nc = c + dc * k
                        if (nr in 0..5 && nc in 0..6 && board[nr * 7 + nc] == player) {
                            cells.add(nr to nc)
                        } else break
                    }
                    if (cells.size == 4) return cells
                }
            }
        }
        return emptySet()
    }

    fun hasFourInRow(board: String, player: Char): Boolean = winningCells(board, player).size == 4

    fun pickBotColumn(state: ConnectFourState, bot: Char = 'G', rng: Random = Random.Default): Int {
        val validCols = (0..6).filter { state.cell(0, it) == '.' }
        if (validCols.isEmpty()) return -1
        val opp = if (bot == 'G') 'H' else 'G'
        // 1. Win now
        for (c in validCols) {
            val next = dropDisc(state.copy(nextTurn = bot), c, bot)
            if (next.winner == bot.toString()) return c
        }
        // 2. Block opponent win
        for (c in validCols) {
            val next = dropDisc(state.copy(nextTurn = opp), c, opp)
            if (next.winner == opp.toString()) return c
        }
        // 3. Avoid gifting opponent an immediate win right above
        val safeCols = validCols.filter { c ->
            val after = dropDisc(state.copy(nextTurn = bot), c, bot)
            if (after.cell(0, c) != '.') true
            else dropDisc(after.copy(nextTurn = opp), c, opp).winner != opp.toString()
        }
        val pool = if (safeCols.isNotEmpty()) safeCols else validCols
        val ordered = pool.sortedBy { abs(it - 3) }
        return if (rng.nextFloat() < 0.7f) ordered.first() else pool[rng.nextInt(pool.size)]
    }
}

// =========================================================================
// 3. EMOJI MEMORY MATCH (4×4 = 8 pairs)
// =========================================================================
data class MemoryMatchState(
    val cards: String = "", // 16 digits 0..7 separated by commas
    val matchedMask: String = "0".repeat(16), // '1' when matched
    val flippedA: Int = -1,
    val flippedB: Int = -1,
    val turn: Char = 'H',
    val hostPairs: Int = 0,
    val guestPairs: Int = 0,
    val winner: String = "" // "", "H", "G", "D"
) {
    fun cardIds(): List<Int> = cards.split(",").mapNotNull { it.toIntOrNull() }.take(16)
    fun encode(): String = GameStateCodec.encode(
        mapOf(
            "c" to cards,
            "m" to matchedMask,
            "a" to flippedA.toString(),
            "b" to flippedB.toString(),
            "t" to turn.toString(),
            "hp" to hostPairs.toString(),
            "gp" to guestPairs.toString(),
            "w" to winner
        )
    )

    companion object {
        val EMOJIS = listOf("🔥", "🚀", "🎧", "⚡", "👑", "💎", "🍕", "🌙")
        fun decode(json: String?): MemoryMatchState {
            val m = GameStateCodec.decode(json)
            val cards = m["c"]?.takeIf { it.split(",").size == 16 }
                ?: MemoryMatchEngine.initialState().cards
            val mask = m["m"]?.takeIf { it.length == 16 } ?: "0".repeat(16)
            return MemoryMatchState(
                cards = cards,
                matchedMask = mask,
                flippedA = m["a"]?.toIntOrNull() ?: -1,
                flippedB = m["b"]?.toIntOrNull() ?: -1,
                turn = m["t"]?.firstOrNull()?.takeIf { it == 'H' || it == 'G' } ?: 'H',
                hostPairs = m["hp"]?.toIntOrNull() ?: 0,
                guestPairs = m["gp"]?.toIntOrNull() ?: 0,
                winner = m["w"].orEmpty()
            )
        }
    }
}

object MemoryMatchEngine {
    fun initialState(rng: Random = Random.Default): MemoryMatchState {
        val deck = (0..7).flatMap { listOf(it, it) }.shuffled(rng)
        return MemoryMatchState(cards = deck.joinToString(","))
    }

    fun flipCard(state: MemoryMatchState, index: Int, player: Char): MemoryMatchState {
        if (state.winner.isNotEmpty() || state.turn != player) return state
        if (index !in 0..15 || state.matchedMask[index] == '1') return state
        if (state.flippedA == index) return state
        if (state.flippedA != -1 && state.flippedB != -1) return state
        return if (state.flippedA == -1) {
            state.copy(flippedA = index)
        } else {
            state.copy(flippedB = index)
        }
    }

    /** Called after briefly showing both flipped cards (flippedA != -1 && flippedB != -1). */
    fun resolveFlipped(state: MemoryMatchState): MemoryMatchState {
        if (state.flippedA !in 0..15 || state.flippedB !in 0..15) return state
        val ids = state.cardIds()
        if (ids.size < 16) return state
        val isMatch = ids[state.flippedA] == ids[state.flippedB]
        return if (isMatch) {
            val mask = state.matchedMask.toCharArray()
            mask[state.flippedA] = '1'
            mask[state.flippedB] = '1'
            val nextMask = String(mask)
            val hp = state.hostPairs + if (state.turn == 'H') 1 else 0
            val gp = state.guestPairs + if (state.turn == 'G') 1 else 0
            val done = nextMask.none { it == '0' }
            val winner = if (!done) "" else when {
                hp > gp -> "H"
                gp > hp -> "G"
                else -> "D"
            }
            state.copy(
                matchedMask = nextMask,
                flippedA = -1,
                flippedB = -1,
                hostPairs = hp,
                guestPairs = gp,
                winner = winner
            )
        } else {
            state.copy(
                flippedA = -1,
                flippedB = -1,
                turn = if (state.turn == 'H') 'G' else 'H'
            )
        }
    }

    fun pickBotFlip(state: MemoryMatchState, rng: Random = Random.Default): Int {
        val unseen = (0..15).filter { state.matchedMask[it] == '0' && it != state.flippedA }
        if (unseen.isEmpty()) return -1
        val ids = state.cardIds()
        if (state.flippedA in 0..15 && ids.size == 16 && rng.nextFloat() < 0.35f) {
            val targetId = ids[state.flippedA]
            val match = unseen.firstOrNull { ids[it] == targetId }
            if (match != null) return match
        }
        return unseen[rng.nextInt(unseen.size)]
    }
}

// =========================================================================
// 4. CHECKERS (8×8 Classic with Captures, Multi-jump & Kings)
// =========================================================================
data class CheckersState(
    // 64 chars: '.' empty, 'h' host man, 'H' host king, 'g' guest man, 'G' guest king
    // Host starts at bottom (rows 5..7) moving UP (-1). Guest starts at top (rows 0..2) moving DOWN (+1).
    val board: String = CheckersEngine.START_BOARD,
    val turn: Char = 'H',
    val mustContinueIdx: Int = -1,
    val hostCaptured: Int = 0,
    val guestCaptured: Int = 0,
    val winner: String = "" // "", "H", "G"
) {
    fun encode(): String = GameStateCodec.encode(
        mapOf(
            "b" to board,
            "t" to turn.toString(),
            "mc" to mustContinueIdx.toString(),
            "hc" to hostCaptured.toString(),
            "gc" to guestCaptured.toString(),
            "w" to winner
        )
    )

    companion object {
        fun decode(json: String?): CheckersState {
            val m = GameStateCodec.decode(json)
            val b = m["b"]?.takeIf { it.length == 64 } ?: CheckersEngine.START_BOARD
            return CheckersState(
                board = b,
                turn = m["t"]?.firstOrNull()?.takeIf { it == 'H' || it == 'G' } ?: 'H',
                mustContinueIdx = m["mc"]?.toIntOrNull() ?: -1,
                hostCaptured = m["hc"]?.toIntOrNull() ?: 0,
                guestCaptured = m["gc"]?.toIntOrNull() ?: 0,
                winner = m["w"].orEmpty()
            )
        }
    }
}

data class CheckersMove(val from: Int, val to: Int, val captureIdx: Int = -1)

object CheckersEngine {
    val START_BOARD: String = buildString {
        for (r in 0..7) {
            for (c in 0..7) {
                val dark = (r + c) % 2 == 1
                append(
                    when {
                        dark && r in 0..2 -> 'g'
                        dark && r in 5..7 -> 'h'
                        else -> '.'
                    }
                )
            }
        }
    }

    fun initialState(): CheckersState = CheckersState()

    fun isOwn(piece: Char, player: Char): Boolean =
        if (player == 'H') (piece == 'h' || piece == 'H') else (piece == 'g' || piece == 'G')

    fun isEnemy(piece: Char, player: Char): Boolean =
        piece != '.' && !isOwn(piece, player)

    private fun dirsFor(piece: Char): List<Pair<Int, Int>> = when (piece) {
        'h' -> listOf(-1 to -1, -1 to 1)
        'g' -> listOf(1 to -1, 1 to 1)
        'H', 'G' -> listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
        else -> emptyList()
    }

    fun legalMoves(state: CheckersState, player: Char = state.turn): List<CheckersMove> {
        if (state.winner.isNotEmpty()) return emptyList()
        val captures = mutableListOf<CheckersMove>()
        val slides = mutableListOf<CheckersMove>()
        val indices = if (state.mustContinueIdx in 0..63) listOf(state.mustContinueIdx) else (0..63).toList()
        for (idx in indices) {
            val p = state.board[idx]
            if (!isOwn(p, player)) continue
            val r = idx / 8
            val c = idx % 8
            for ((dr, dc) in dirsFor(p)) {
                val mr = r + dr
                val mc = c + dc
                if (mr !in 0..7 || mc !in 0..7) continue
                val midIdx = mr * 8 + mc
                val midPiece = state.board[midIdx]
                if (midPiece == '.' && state.mustContinueIdx == -1) {
                    slides.add(CheckersMove(idx, midIdx, -1))
                } else if (isEnemy(midPiece, player)) {
                    val jr = mr + dr
                    val jc = mc + dc
                    if (jr in 0..7 && jc in 0..7 && state.board[jr * 8 + jc] == '.') {
                        captures.add(CheckersMove(idx, jr * 8 + jc, midIdx))
                    }
                }
            }
        }
        return if (captures.isNotEmpty()) captures else slides
    }

    fun applyMove(state: CheckersState, move: CheckersMove): CheckersState {
        if (state.winner.isNotEmpty()) return state
        val valid = legalMoves(state, state.turn)
        val matched = valid.firstOrNull { it.from == move.from && it.to == move.to } ?: return state
        val chars = state.board.toCharArray()
        var piece = chars[matched.from]
        chars[matched.from] = '.'
        var hc = state.hostCaptured
        var gc = state.guestCaptured
        val captured = matched.captureIdx != -1
        if (captured) {
            chars[matched.captureIdx] = '.'
            if (state.turn == 'H') hc++ else gc++
        }
        val tr = matched.to / 8
        var promoted = false
        if (piece == 'h' && tr == 0) {
            piece = 'H'; promoted = true
        } else if (piece == 'g' && tr == 7) {
            piece = 'G'; promoted = true
        }
        chars[matched.to] = piece
        val nextBoard = String(chars)

        if (captured && !promoted) {
            val follow = legalMoves(state.copy(board = nextBoard, mustContinueIdx = matched.to), state.turn)
            if (follow.any { it.captureIdx != -1 }) {
                return state.copy(
                    board = nextBoard,
                    mustContinueIdx = matched.to,
                    hostCaptured = hc,
                    guestCaptured = gc
                )
            }
        }

        val nextTurn = if (state.turn == 'H') 'G' else 'H'
        val nextState = state.copy(
            board = nextBoard,
            turn = nextTurn,
            mustContinueIdx = -1,
            hostCaptured = hc,
            guestCaptured = gc
        )
        val oppMoves = legalMoves(nextState, nextTurn)
        val oppHasPieces = nextBoard.any { isOwn(it, nextTurn) }
        val winner = if (!oppHasPieces || oppMoves.isEmpty()) state.turn.toString() else ""
        return nextState.copy(winner = winner)
    }

    fun pickBotMove(state: CheckersState, rng: Random = Random.Default): CheckersMove? {
        val moves = legalMoves(state, state.turn)
        if (moves.isEmpty()) return null
        val captures = moves.filter { it.captureIdx != -1 }
        if (captures.isNotEmpty()) return captures[rng.nextInt(captures.size)]
        val promoting = moves.filter { m ->
            val p = state.board[m.from]
            (p == 'g' && m.to / 8 == 7) || (p == 'h' && m.to / 8 == 0)
        }
        if (promoting.isNotEmpty()) return promoting.first()
        return moves[rng.nextInt(moves.size)]
    }
}

// =========================================================================
// 5. CHESS (8×8 Full Legal Moves, Check/Checkmate/Stalemate, Auto-Queen)
// =========================================================================
data class ChessState(
    // Uppercase = White (Host 'H'), Lowercase = Black (Guest 'G'), '.' = empty
    val board: String = ChessEngine.START_BOARD,
    val turn: Char = 'H', // 'H' = White, 'G' = Black
    val lastFrom: Int = -1,
    val lastTo: Int = -1,
    val inCheck: Boolean = false,
    val winner: String = "" // "", "H", "G", "D"
) {
    fun encode(): String = GameStateCodec.encode(
        mapOf(
            "b" to board,
            "t" to turn.toString(),
            "lf" to lastFrom.toString(),
            "lt" to lastTo.toString(),
            "ck" to if (inCheck) "1" else "0",
            "w" to winner
        )
    )

    companion object {
        fun decode(json: String?): ChessState {
            val m = GameStateCodec.decode(json)
            val b = m["b"]?.takeIf { it.length == 64 } ?: ChessEngine.START_BOARD
            return ChessState(
                board = b,
                turn = m["t"]?.firstOrNull()?.takeIf { it == 'H' || it == 'G' } ?: 'H',
                lastFrom = m["lf"]?.toIntOrNull() ?: -1,
                lastTo = m["lt"]?.toIntOrNull() ?: -1,
                inCheck = m["ck"] == "1",
                winner = m["w"].orEmpty()
            )
        }
    }
}

data class ChessMove(val from: Int, val to: Int)

object ChessEngine {
    const val START_BOARD =
        "rnbqkbnr" +
            "pppppppp" +
            "........" +
            "........" +
            "........" +
            "........" +
            "PPPPPPPP" +
            "RNBQKBNR"

    fun initialState(): ChessState = ChessState()

    fun isWhite(piece: Char): Boolean = piece in 'A'..'Z'
    fun isBlack(piece: Char): Boolean = piece in 'a'..'z'
    fun belongsTo(piece: Char, player: Char): Boolean =
        if (player == 'H') isWhite(piece) else isBlack(piece)

    fun pieceSymbol(piece: Char): String = when (piece) {
        'K' -> "♔"; 'Q' -> "♕"; 'R' -> "♖"; 'B' -> "♗"; 'N' -> "♘"; 'P' -> "♙"
        'k' -> "♚"; 'q' -> "♛"; 'r' -> "♜"; 'b' -> "♝"; 'n' -> "♞"; 'p' -> "♟"
        else -> ""
    }

    private fun pieceValue(piece: Char): Int = when (piece.lowercaseChar()) {
        'p' -> 100; 'n' -> 320; 'b' -> 330; 'r' -> 500; 'q' -> 900; 'k' -> 20_000
        else -> 0
    }

    fun legalMovesFrom(state: ChessState, from: Int): List<Int> {
        if (state.winner.isNotEmpty() || from !in 0..63) return emptyList()
        val piece = state.board[from]
        if (!belongsTo(piece, state.turn)) return emptyList()
        return pseudoMovesFrom(state.board, from, state.turn)
            .filter { to ->
                val nextBoard = applyRawMove(state.board, from, to)
                !isKingInCheck(nextBoard, state.turn)
            }
    }

    fun allLegalMoves(state: ChessState, player: Char = state.turn): List<ChessMove> {
        if (state.winner.isNotEmpty()) return emptyList()
        val out = mutableListOf<ChessMove>()
        for (i in 0..63) {
            if (!belongsTo(state.board[i], player)) continue
            for (to in pseudoMovesFrom(state.board, i, player)) {
                val nextBoard = applyRawMove(state.board, i, to)
                if (!isKingInCheck(nextBoard, player)) out.add(ChessMove(i, to))
            }
        }
        return out
    }

    fun applyMove(state: ChessState, from: Int, to: Int): ChessState {
        val legal = legalMovesFrom(state, from)
        if (to !in legal) return state
        val nextBoard = applyRawMove(state.board, from, to)
        val nextTurn = if (state.turn == 'H') 'G' else 'H'
        val check = isKingInCheck(nextBoard, nextTurn)
        val oppMoves = allLegalMoves(state.copy(board = nextBoard, turn = nextTurn), nextTurn)
        val winner = when {
            oppMoves.isEmpty() && check -> state.turn.toString()
            oppMoves.isEmpty() -> "D"
            else -> ""
        }
        return state.copy(
            board = nextBoard,
            turn = nextTurn,
            lastFrom = from,
            lastTo = to,
            inCheck = check,
            winner = winner
        )
    }

    fun isKingInCheck(board: String, player: Char): Boolean {
        val kingChar = if (player == 'H') 'K' else 'k'
        val kingIdx = board.indexOf(kingChar)
        if (kingIdx == -1) return true
        val opp = if (player == 'H') 'G' else 'H'
        for (i in 0..63) {
            if (!belongsTo(board[i], opp)) continue
            if (kingIdx in pseudoMovesFrom(board, i, opp)) return true
        }
        return false
    }

    private fun applyRawMove(board: String, from: Int, to: Int): String {
        val chars = board.toCharArray()
        var piece = chars[from]
        chars[from] = '.'
        val tr = to / 8
        if (piece == 'P' && tr == 0) piece = 'Q'
        if (piece == 'p' && tr == 7) piece = 'q'
        chars[to] = piece
        return String(chars)
    }

    private fun pseudoMovesFrom(board: String, from: Int, player: Char): List<Int> {
        val piece = board[from]
        val r = from / 8
        val c = from % 8
        val out = mutableListOf<Int>()
        val isWhite = player == 'H'

        fun addIfEmptyOrCapture(nr: Int, nc: Int): Boolean {
            if (nr !in 0..7 || nc !in 0..7) return false
            val target = board[nr * 8 + nc]
            if (target == '.') {
                out.add(nr * 8 + nc)
                return true
            }
            if (!belongsTo(target, player)) {
                out.add(nr * 8 + nc)
            }
            return false
        }

        fun slide(dirs: List<Pair<Int, Int>>) {
            for ((dr, dc) in dirs) {
                var nr = r + dr
                var nc = c + dc
                while (addIfEmptyOrCapture(nr, nc)) {
                    nr += dr
                    nc += dc
                }
            }
        }

        when (piece.lowercaseChar()) {
            'p' -> {
                val dir = if (isWhite) -1 else 1
                val startRow = if (isWhite) 6 else 1
                val f1 = r + dir
                if (f1 in 0..7 && board[f1 * 8 + c] == '.') {
                    out.add(f1 * 8 + c)
                    val f2 = r + dir * 2
                    if (r == startRow && f2 in 0..7 && board[f2 * 8 + c] == '.') {
                        out.add(f2 * 8 + c)
                    }
                }
                for (dc in listOf(-1, 1)) {
                    val nr = r + dir
                    val nc = c + dc
                    if (nr in 0..7 && nc in 0..7) {
                        val t = board[nr * 8 + nc]
                        if (t != '.' && !belongsTo(t, player)) {
                            out.add(nr * 8 + nc)
                        }
                    }
                }
            }
            'n' -> {
                val jumps = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
                for ((dr, dc) in jumps) addIfEmptyOrCapture(r + dr, c + dc)
            }
            'b' -> slide(listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1))
            'r' -> slide(listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1))
            'q' -> slide(listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1, -1 to 0, 1 to 0, 0 to -1, 0 to 1))
            'k' -> {
                for (dr in -1..1) {
                    for (dc in -1..1) {
                        if (dr != 0 || dc != 0) addIfEmptyOrCapture(r + dr, c + dc)
                    }
                }
            }
        }
        return out
    }

    fun pickBotMove(state: ChessState, rng: Random = Random.Default): ChessMove? {
        val moves = allLegalMoves(state, state.turn)
        if (moves.isEmpty()) return null
        val scored = moves.map { move ->
            val captured = state.board[move.to]
            var score = pieceValue(captured)
            val next = applyMove(state, move.from, move.to)
            if (next.winner == state.turn.toString()) score += 100_000
            else if (next.inCheck) score += 60
            // Slight preference for central squares
            val tr = move.to / 8
            val tc = move.to % 8
            if (tr in 2..5 && tc in 2..5) score += 15
            move to (score + rng.nextInt(20))
        }.sortedByDescending { it.second }
        return scored.first().first
    }
}
