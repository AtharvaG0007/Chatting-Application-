package com.example.feature.games

import com.example.data.model.GameType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin engines for the 5 high-energy action/reflex games:
 * - Tug of War
 * - Avatar Throw (meters!)
 * - Rock Paper Scissors Clash
 * - Reaction Duel
 * - Penalty Shootout
 */

// =========================================================================
// 6. TUG OF WAR (-100 = Host Wins Left, +100 = Guest Wins Right)
// =========================================================================
data class TugOfWarState(
    val hostPulls: Int = 0,
    val guestPulls: Int = 0,
    val startedAtMs: Long = 0L,
    val winner: String = "" // "", "H", "G"
) {
    /** Signed rope position in -100..+100 (negative = host pulling left, positive = guest pulling right). */
    val ropePosition: Int
        get() = ((guestPulls - hostPulls) * 6).coerceIn(-100, 100)

    fun encode(): String = GameStateCodec.encode(
        mapOf(
            "hp" to hostPulls.toString(),
            "gp" to guestPulls.toString(),
            "st" to startedAtMs.toString(),
            "w" to winner
        )
    )

    companion object {
        const val WIN_DELTA = 17 // 17 net pulls reaches +-100
        fun decode(json: String?): TugOfWarState {
            val m = GameStateCodec.decode(json)
            return TugOfWarState(
                hostPulls = m["hp"]?.toIntOrNull() ?: 0,
                guestPulls = m["gp"]?.toIntOrNull() ?: 0,
                startedAtMs = m["st"]?.toLongOrNull() ?: 0L,
                winner = m["w"].orEmpty()
            )
        }
    }
}

object TugOfWarEngine {
    fun initialState(nowMs: Long = System.currentTimeMillis()): TugOfWarState =
        TugOfWarState(startedAtMs = nowMs)

    fun addPulls(state: TugOfWarState, isHost: Boolean, delta: Int): TugOfWarState {
        if (state.winner.isNotEmpty() || delta <= 0) return state
        val hp = state.hostPulls + if (isHost) delta else 0
        val gp = state.guestPulls + if (!isHost) delta else 0
        val diff = gp - hp
        val winner = when {
            diff <= -TugOfWarState.WIN_DELTA -> "H"
            diff >= TugOfWarState.WIN_DELTA -> "G"
            else -> ""
        }
        return state.copy(hostPulls = hp, guestPulls = gp, winner = winner)
    }
}

// =========================================================================
// 7. AVATAR THROW (Fling your opponent's avatar across 0–250 meters!)
// =========================================================================
data class AvatarThrowState(
    val hostBestMeters: Double = 0.0,
    val guestBestMeters: Double = 0.0,
    val hostAttempts: Int = 0,
    val guestAttempts: Int = 0,
    val lastThrower: String = "", // "H" or "G"
    val lastMeters: Double = 0.0,
    val lastAngle: Double = 42.0,
    val lastPower: Double = 70.0,
    val wind: Int = 0, // -12..+12 m/s equivalent
    val turn: Char = 'H',
    val winner: String = "" // "", "H", "G", "D"
) {
    fun encode(): String = GameStateCodec.encode(
        mapOf(
            "hb" to ((hostBestMeters * 10).roundToInt()).toString(),
            "gb" to ((guestBestMeters * 10).roundToInt()).toString(),
            "ha" to hostAttempts.toString(),
            "ga" to guestAttempts.toString(),
            "lt" to lastThrower,
            "lm" to ((lastMeters * 10).roundToInt()).toString(),
            "la" to lastAngle.roundToInt().toString(),
            "lp" to lastPower.roundToInt().toString(),
            "wd" to wind.toString(),
            "t" to turn.toString(),
            "w" to winner
        )
    )

    companion object {
        const val MAX_ATTEMPTS = 2
        const val MAX_METERS = 250.0
        fun decode(json: String?): AvatarThrowState {
            val m = GameStateCodec.decode(json)
            return AvatarThrowState(
                hostBestMeters = (m["hb"]?.toIntOrNull() ?: 0) / 10.0,
                guestBestMeters = (m["gb"]?.toIntOrNull() ?: 0) / 10.0,
                hostAttempts = m["ha"]?.toIntOrNull() ?: 0,
                guestAttempts = m["ga"]?.toIntOrNull() ?: 0,
                lastThrower = m["lt"].orEmpty(),
                lastMeters = (m["lm"]?.toIntOrNull() ?: 0) / 10.0,
                lastAngle = (m["la"]?.toIntOrNull() ?: 42).toDouble(),
                lastPower = (m["lp"]?.toIntOrNull() ?: 70).toDouble(),
                wind = m["wd"]?.toIntOrNull() ?: 0,
                turn = m["t"]?.firstOrNull()?.takeIf { it == 'H' || it == 'G' } ?: 'H',
                winner = m["w"].orEmpty()
            )
        }
    }
}

object AvatarThrowEngine {
    fun initialState(rng: Random = Random.Default): AvatarThrowState =
        AvatarThrowState(wind = rng.nextInt(-10, 11))

    /**
     * Computes realistic parabolic + bounce throw distance in meters (12.0..250.0m).
     * Optimal angle sits around 43–48° depending on wind.
     */
    fun computeThrowMeters(angleDeg: Float, powerPct: Float, wind: Int): Double {
        val clampedAngle = angleDeg.coerceIn(15f, 78f).toDouble()
        val clampedPower = powerPct.coerceIn(15f, 100f).toDouble()
        val rad = clampedAngle * PI / 180.0
        val velocity = 20.0 + (clampedPower / 100.0) * 26.5 // 20..46.5 m/s
        val g = 9.81
        val rawRange = (velocity * velocity * sin(2.0 * rad)) / g
        val windBoost = 1.0 + (wind * 0.022)
        // Sweet spot bounce multiplier around optimal launch
        val bounceBonus = 1.0 + (cos((clampedAngle - 36.0) * PI / 180.0).coerceAtLeast(0.0)) * 0.14
        val meters = rawRange * windBoost * bounceBonus
        return ((meters.coerceIn(12.0, AvatarThrowState.MAX_METERS)) * 10.0).roundToInt() / 10.0
    }

    fun recordThrow(
        state: AvatarThrowState,
        player: Char,
        angleDeg: Float,
        powerPct: Float,
        rng: Random = Random.Default
    ): AvatarThrowState {
        if (state.winner.isNotEmpty() || state.turn != player) return state
        val meters = computeThrowMeters(angleDeg, powerPct, state.wind)
        val hb = if (player == 'H') maxOf(state.hostBestMeters, meters) else state.hostBestMeters
        val gb = if (player == 'G') maxOf(state.guestBestMeters, meters) else state.guestBestMeters
        val ha = state.hostAttempts + if (player == 'H') 1 else 0
        val ga = state.guestAttempts + if (player == 'G') 1 else 0
        val done = ha >= AvatarThrowState.MAX_ATTEMPTS && ga >= AvatarThrowState.MAX_ATTEMPTS
        val winner = if (!done) "" else when {
            hb > gb -> "H"
            gb > hb -> "G"
            else -> "D"
        }
        return state.copy(
            hostBestMeters = hb,
            guestBestMeters = gb,
            hostAttempts = ha,
            guestAttempts = ga,
            lastThrower = player.toString(),
            lastMeters = meters,
            lastAngle = angleDeg.toDouble(),
            lastPower = powerPct.toDouble(),
            wind = rng.nextInt(-10, 11),
            turn = if (player == 'H') 'G' else 'H',
            winner = winner
        )
    }

    fun botAngleAndPower(rng: Random = Random.Default): Pair<Float, Float> {
        val angle = 34f + rng.nextFloat() * 22f
        val power = 62f + rng.nextFloat() * 34f
        return angle to power
    }
}

// =========================================================================
// 8. ROCK PAPER SCISSORS CLASH (Secret picks, First to 3 wins)
// =========================================================================
data class RpsState(
    val hostPick: String = "", // "", "R", "P", "S"
    val guestPick: String = "",
    val hostWins: Int = 0,
    val guestWins: Int = 0,
    val round: Int = 1,
    val lastHostPick: String = "",
    val lastGuestPick: String = "",
    val lastOutcome: String = "", // "", "H", "G", "D"
    val winner: String = "" // "", "H", "G"
) {
    fun encode(): String = GameStateCodec.encode(
        mapOf(
            "hp" to hostPick,
            "gp" to guestPick,
            "hw" to hostWins.toString(),
            "gw" to guestWins.toString(),
            "r" to round.toString(),
            "lhp" to lastHostPick,
            "lgp" to lastGuestPick,
            "lo" to lastOutcome,
            "w" to winner
        )
    )

    companion object {
        const val WIN_SCORE = 3
        fun decode(json: String?): RpsState {
            val m = GameStateCodec.decode(json)
            return RpsState(
                hostPick = m["hp"].orEmpty(),
                guestPick = m["gp"].orEmpty(),
                hostWins = m["hw"]?.toIntOrNull() ?: 0,
                guestWins = m["gw"]?.toIntOrNull() ?: 0,
                round = m["r"]?.toIntOrNull() ?: 1,
                lastHostPick = m["lhp"].orEmpty(),
                lastGuestPick = m["lgp"].orEmpty(),
                lastOutcome = m["lo"].orEmpty(),
                winner = m["w"].orEmpty()
            )
        }
    }
}

object RpsEngine {
    fun initialState(): RpsState = RpsState()

    fun emojiFor(pick: String): String = when (pick) {
        "R" -> "🪨"
        "P" -> "📄"
        "S" -> "✂️"
        else -> "❓"
    }

    fun labelFor(pick: String): String = when (pick) {
        "R" -> "Rock"
        "P" -> "Paper"
        "S" -> "Scissors"
        else -> "Waiting"
    }

    fun roundWinner(h: String, g: String): String = when {
        h == g -> "D"
        (h == "R" && g == "S") || (h == "P" && g == "R") || (h == "S" && g == "P") -> "H"
        else -> "G"
    }

    fun submitPick(state: RpsState, isHost: Boolean, pick: String): RpsState {
        if (state.winner.isNotEmpty() || pick !in listOf("R", "P", "S")) return state
        val nextHost = if (isHost) pick else state.hostPick
        val nextGuest = if (!isHost) pick else state.guestPick
        if (nextHost.isEmpty() || nextGuest.isEmpty()) {
            return state.copy(hostPick = nextHost, guestPick = nextGuest)
        }
        val outcome = roundWinner(nextHost, nextGuest)
        val hw = state.hostWins + if (outcome == "H") 1 else 0
        val gw = state.guestWins + if (outcome == "G") 1 else 0
        val winner = when {
            hw >= RpsState.WIN_SCORE -> "H"
            gw >= RpsState.WIN_SCORE -> "G"
            else -> ""
        }
        return RpsState(
            hostPick = "",
            guestPick = "",
            hostWins = hw,
            guestWins = gw,
            round = state.round + 1,
            lastHostPick = nextHost,
            lastGuestPick = nextGuest,
            lastOutcome = outcome,
            winner = winner
        )
    }

    fun pickBotMove(rng: Random = Random.Default): String =
        listOf("R", "P", "S")[rng.nextInt(3)]
}

// =========================================================================
// 9. REACTION DUEL (Best of 3, Tap fast when screen turns GREEN!)
// =========================================================================
data class ReactionDuelState(
    val hostWins: Int = 0,
    val guestWins: Int = 0,
    val hostMs: Long = -1L, // -1 pending, 9999 false start
    val guestMs: Long = -1L,
    val round: Int = 1,
    val lastOutcome: String = "", // "", "H", "G", "D"
    val winner: String = "" // "", "H", "G"
) {
    fun encode(): String = GameStateCodec.encode(
        mapOf(
            "hw" to hostWins.toString(),
            "gw" to guestWins.toString(),
            "hm" to hostMs.toString(),
            "gm" to guestMs.toString(),
            "r" to round.toString(),
            "lo" to lastOutcome,
            "w" to winner
        )
    )

    companion object {
        const val FALSE_START_MS = 9999L
        const val WIN_SCORE = 2
        fun decode(json: String?): ReactionDuelState {
            val m = GameStateCodec.decode(json)
            return ReactionDuelState(
                hostWins = m["hw"]?.toIntOrNull() ?: 0,
                guestWins = m["gw"]?.toIntOrNull() ?: 0,
                hostMs = m["hm"]?.toLongOrNull() ?: -1L,
                guestMs = m["gm"]?.toLongOrNull() ?: -1L,
                round = m["r"]?.toIntOrNull() ?: 1,
                lastOutcome = m["lo"].orEmpty(),
                winner = m["w"].orEmpty()
            )
        }
    }
}

object ReactionDuelEngine {
    fun initialState(): ReactionDuelState = ReactionDuelState()

    fun submitTime(state: ReactionDuelState, isHost: Boolean, reactionMs: Long): ReactionDuelState {
        if (state.winner.isNotEmpty()) return state
        val safeMs = reactionMs.coerceIn(40L, ReactionDuelState.FALSE_START_MS)
        val hm = if (isHost) safeMs else state.hostMs
        val gm = if (!isHost) safeMs else state.guestMs
        if (hm == -1L || gm == -1L) {
            return state.copy(hostMs = hm, guestMs = gm)
        }
        val outcome = when {
            hm < gm -> "H"
            gm < hm -> "G"
            else -> "D"
        }
        val hw = state.hostWins + if (outcome == "H") 1 else 0
        val gw = state.guestWins + if (outcome == "G") 1 else 0
        val winner = when {
            hw >= ReactionDuelState.WIN_SCORE -> "H"
            gw >= ReactionDuelState.WIN_SCORE -> "G"
            else -> ""
        }
        return state.copy(
            hostWins = hw,
            guestWins = gw,
            hostMs = -1L,
            guestMs = -1L,
            round = state.round + 1,
            lastOutcome = outcome,
            winner = winner
        )
    }

    fun botReactionMs(rng: Random = Random.Default): Long = rng.nextLong(210L, 480L)
}

// =========================================================================
// 10. PENALTY SHOOTOUT (Shooter vs Goalie — L/C/R, 3 kicks each)
// =========================================================================
data class PenaltyShootoutState(
    val hostGoals: Int = 0,
    val guestGoals: Int = 0,
    val round: Int = 1, // 1..3 host shoots first then guest shoots in each round
    val shooter: Char = 'H',
    val shootPick: String = "", // "", "L", "C", "R"
    val divePick: String = "",  // "", "L", "C", "R"
    val lastResult: String = "", // "", "GOAL", "SAVED"
    val lastShootPick: String = "",
    val lastDivePick: String = "",
    val winner: String = "" // "", "H", "G", "D"
) {
    fun encode(): String = GameStateCodec.encode(
        mapOf(
            "hg" to hostGoals.toString(),
            "gg" to guestGoals.toString(),
            "r" to round.toString(),
            "sh" to shooter.toString(),
            "sp" to shootPick,
            "dp" to divePick,
            "lr" to lastResult,
            "lsp" to lastShootPick,
            "ldp" to lastDivePick,
            "w" to winner
        )
    )

    companion object {
        const val TOTAL_ROUNDS = 3
        fun decode(json: String?): PenaltyShootoutState {
            val m = GameStateCodec.decode(json)
            return PenaltyShootoutState(
                hostGoals = m["hg"]?.toIntOrNull() ?: 0,
                guestGoals = m["gg"]?.toIntOrNull() ?: 0,
                round = m["r"]?.toIntOrNull() ?: 1,
                shooter = m["sh"]?.firstOrNull()?.takeIf { it == 'H' || it == 'G' } ?: 'H',
                shootPick = m["sp"].orEmpty(),
                divePick = m["dp"].orEmpty(),
                lastResult = m["lr"].orEmpty(),
                lastShootPick = m["lsp"].orEmpty(),
                lastDivePick = m["ldp"].orEmpty(),
                winner = m["w"].orEmpty()
            )
        }
    }
}

object PenaltyShootoutEngine {
    fun initialState(): PenaltyShootoutState = PenaltyShootoutState()

    fun submitPick(state: PenaltyShootoutState, isShooter: Boolean, dir: String): PenaltyShootoutState {
        if (state.winner.isNotEmpty() || dir !in listOf("L", "C", "R")) return state
        val sp = if (isShooter) dir else state.shootPick
        val dp = if (!isShooter) dir else state.divePick
        if (sp.isEmpty() || dp.isEmpty()) {
            return state.copy(shootPick = sp, divePick = dp)
        }
        val scored = sp != dp
        val hg = state.hostGoals + if (scored && state.shooter == 'H') 1 else 0
        val gg = state.guestGoals + if (scored && state.shooter == 'G') 1 else 0
        val nextShooter = if (state.shooter == 'H') 'G' else 'H'
        val nextRound = if (state.shooter == 'G') state.round + 1 else state.round
        val done = nextRound > PenaltyShootoutState.TOTAL_ROUNDS
        val winner = if (!done) "" else when {
            hg > gg -> "H"
            gg > hg -> "G"
            else -> "D"
        }
        return state.copy(
            hostGoals = hg,
            guestGoals = gg,
            round = nextRound.coerceAtMost(PenaltyShootoutState.TOTAL_ROUNDS + 1),
            shooter = nextShooter,
            shootPick = "",
            divePick = "",
            lastResult = if (scored) "GOAL" else "SAVED",
            lastShootPick = sp,
            lastDivePick = dp,
            winner = winner
        )
    }

    fun botDir(rng: Random = Random.Default): String = listOf("L", "C", "R")[rng.nextInt(3)]
}

fun initialStateJsonFor(gameType: GameType): String = when (gameType) {
    GameType.TugOfWar -> TugOfWarEngine.initialState().encode()
    GameType.AvatarThrow -> AvatarThrowEngine.initialState().encode()
    GameType.Chess -> ChessEngine.initialState().encode()
    GameType.Checkers -> CheckersEngine.initialState().encode()
    GameType.ConnectFour -> ConnectFourEngine.initialState().encode()
    GameType.TicTacToe -> TicTacToeEngine.initialState().encode()
    GameType.RockPaperScissors -> RpsEngine.initialState().encode()
    GameType.ReactionDuel -> ReactionDuelEngine.initialState().encode()
    GameType.MemoryMatch -> MemoryMatchEngine.initialState().encode()
    GameType.PenaltyShootout -> PenaltyShootoutEngine.initialState().encode()
}
