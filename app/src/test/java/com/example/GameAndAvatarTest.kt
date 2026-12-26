package com.example

import com.example.data.model.GameType
import com.example.feature.avatar.SnapAvatarConfig
import com.example.feature.calculator.CalculatorAutoLock
import com.example.feature.games.AvatarThrowEngine
import com.example.feature.games.AvatarThrowState
import com.example.feature.games.CheckersEngine
import com.example.feature.games.CheckersMove
import com.example.feature.games.CheckersState
import com.example.feature.games.ChessEngine
import com.example.feature.games.ChessState
import com.example.feature.games.ConnectFourEngine
import com.example.feature.games.ConnectFourState
import com.example.feature.games.GameStateCodec
import com.example.feature.games.MemoryMatchEngine
import com.example.feature.games.MemoryMatchState
import com.example.feature.games.PenaltyShootoutEngine
import com.example.feature.games.PenaltyShootoutState
import com.example.feature.games.ReactionDuelEngine
import com.example.feature.games.ReactionDuelState
import com.example.feature.games.RpsEngine
import com.example.feature.games.RpsState
import com.example.feature.games.TicTacToeEngine
import com.example.feature.games.TicTacToeState
import com.example.feature.games.TugOfWarEngine
import com.example.feature.games.TugOfWarState
import com.example.feature.games.initialStateJsonFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameAndAvatarTest {

    @Test
    fun allTenGamesProduceValidInitialStateJson() {
        assertEquals(10, GameType.entries.size)
        for (gt in GameType.entries) {
            val json = initialStateJsonFor(gt)
            assertTrue("Expected compact JSON for ${gt.key}", json.startsWith("{") && json.endsWith("}"))
            assertTrue("Expected stateJson < 2KB for ${gt.key}", json.length < 2000)
        }
    }

    @Test
    fun codecRoundTripHandlesValues() {
        val src = mapOf("a" to "1", "b" to "hello world", "c" to "X,Y,Z")
        assertEquals(src, GameStateCodec.decode(GameStateCodec.encode(src)))
    }

    @Test
    fun ticTacToeBestOfThreeDetectsMatchWin() {
        var s = TicTacToeEngine.initialState()
        // Round 1: X wins top row
        s = TicTacToeEngine.makeMove(s, 0, 'X')
        s = TicTacToeEngine.makeMove(s, 3, 'O')
        s = TicTacToeEngine.makeMove(s, 1, 'X')
        s = TicTacToeEngine.makeMove(s, 4, 'O')
        s = TicTacToeEngine.makeMove(s, 2, 'X')
        assertEquals("X", s.lastResult)
        assertEquals(1, s.hostWins)
        assertEquals("", s.matchWinner)
        val decoded = TicTacToeState.decode(s.encode())
        assertEquals(s, decoded)
    }

    @Test
    fun connectFourDetectsHorizontalFour() {
        var s = ConnectFourEngine.initialState()
        for (col in 0..2) {
            s = ConnectFourEngine.dropDisc(s, col, 'H')
            s = ConnectFourEngine.dropDisc(s, col, 'G')
        }
        s = ConnectFourEngine.dropDisc(s, 3, 'H')
        assertEquals("H", s.winner)
        assertEquals(s, ConnectFourState.decode(s.encode()))
    }

    @Test
    fun memoryMatchScoresPairAndRoundTrips() {
        val deck = "0,0,1,1,2,2,3,3,4,4,5,5,6,6,7,7"
        var s = MemoryMatchState(cards = deck)
        s = MemoryMatchEngine.flipCard(s, 0, 'H')
        s = MemoryMatchEngine.flipCard(s, 1, 'H')
        s = MemoryMatchEngine.resolveFlipped(s)
        assertEquals(1, s.hostPairs)
        assertEquals('H', s.turn)
        assertEquals(s, MemoryMatchState.decode(s.encode()))
    }

    @Test
    fun checkersForcesCaptureAndRoundTrips() {
        val board = ".".repeat(64).toCharArray().apply {
            this[4 * 8 + 3] = 'h'
            this[3 * 8 + 4] = 'g'
        }.let(::String)
        val s = CheckersState(board = board, turn = 'H')
        val moves = CheckersEngine.legalMoves(s, 'H')
        assertTrue(moves.any { it.captureIdx == 3 * 8 + 4 && it.to == 2 * 8 + 5 })
        val after = CheckersEngine.applyMove(s, CheckersMove(4 * 8 + 3, 2 * 8 + 5, 3 * 8 + 4))
        assertEquals(1, after.hostCaptured)
        assertEquals(after, CheckersState.decode(after.encode()))
    }

    @Test
    fun chessDetectsFoolsMateCheckmate() {
        var s = ChessEngine.initialState()
        // 1. f3 (53->45) e5 (12->28) 2. g4 (54->38) Qh4# (3->39)
        s = ChessEngine.applyMove(s, 53, 45)
        s = ChessEngine.applyMove(s, 12, 28)
        s = ChessEngine.applyMove(s, 54, 38)
        s = ChessEngine.applyMove(s, 3, 39)
        assertTrue(s.inCheck)
        assertEquals("G", s.winner)
        assertEquals(s, ChessState.decode(s.encode()))
    }

    @Test
    fun tugOfWarReachesWinnerOnDelta() {
        var s = TugOfWarEngine.initialState(nowMs = 100L)
        s = TugOfWarEngine.addPulls(s, isHost = true, delta = TugOfWarState.WIN_DELTA)
        assertEquals("H", s.winner)
        assertEquals(-100, s.ropePosition)
        assertEquals(s, TugOfWarState.decode(s.encode()))
    }

    @Test
    fun avatarThrowComputesRealisticMetersAndWinner() {
        val metersLow = AvatarThrowEngine.computeThrowMeters(42f, 30f, wind = 0)
        val metersHigh = AvatarThrowEngine.computeThrowMeters(42f, 95f, wind = 5)
        assertTrue("Expected higher power to throw further", metersHigh > metersLow)
        assertTrue("Expected meters in bounds", metersHigh in 12.0..AvatarThrowState.MAX_METERS)

        var s = AvatarThrowEngine.initialState(Random(42))
        s = AvatarThrowEngine.recordThrow(s, 'H', 42f, 95f, Random(1))
        s = AvatarThrowEngine.recordThrow(s, 'G', 42f, 40f, Random(2))
        s = AvatarThrowEngine.recordThrow(s, 'H', 45f, 90f, Random(3))
        s = AvatarThrowEngine.recordThrow(s, 'G', 40f, 35f, Random(4))
        assertEquals("H", s.winner)
        assertEquals(s, AvatarThrowState.decode(s.encode()))
    }

    @Test
    fun rpsSecretPicksResolveToFirstToThree() {
        var s = RpsEngine.initialState()
        repeat(3) {
            s = RpsEngine.submitPick(s, isHost = true, pick = "R")
            assertEquals("R", s.hostPick)
            assertEquals("", s.guestPick) // round stays unresolved until guest picks
            s = RpsEngine.submitPick(s, isHost = false, pick = "S")
        }
        assertEquals("H", s.winner)
        assertEquals(s, RpsState.decode(s.encode()))
    }

    @Test
    fun reactionDuelComparesMilliseconds() {
        var s = ReactionDuelEngine.initialState()
        s = ReactionDuelEngine.submitTime(s, isHost = true, reactionMs = 210L)
        s = ReactionDuelEngine.submitTime(s, isHost = false, reactionMs = 390L)
        assertEquals(1, s.hostWins)
        s = ReactionDuelEngine.submitTime(s, isHost = true, reactionMs = 240L)
        s = ReactionDuelEngine.submitTime(s, isHost = false, reactionMs = ReactionDuelState.FALSE_START_MS)
        assertEquals("H", s.winner)
        assertEquals(s, ReactionDuelState.decode(s.encode()))
    }

    @Test
    fun penaltyShootoutDetectsGoalAndSave() {
        var s = PenaltyShootoutEngine.initialState()
        s = PenaltyShootoutEngine.submitPick(s, isShooter = true, dir = "L")
        s = PenaltyShootoutEngine.submitPick(s, isShooter = false, dir = "R")
        assertEquals("GOAL", s.lastResult)
        assertEquals(1, s.hostGoals)
        s = PenaltyShootoutEngine.submitPick(s, isShooter = true, dir = "C")
        s = PenaltyShootoutEngine.submitPick(s, isShooter = false, dir = "C")
        assertEquals("SAVED", s.lastResult)
        assertEquals(0, s.guestGoals)
        assertEquals(s, PenaltyShootoutState.decode(s.encode()))
    }

    @Test
    fun snapAvatarConfigEncodesDecodesAndIsDeterministic() {
        val original = SnapAvatarConfig(
            skinIndex = 3,
            hairStyleIndex = 5,
            hairColorIndex = 6,
            eyesIndex = 2,
            browsIndex = 1,
            mouthIndex = 4,
            glassesIndex = 2,
            hatIndex = 4,
            outfitIndex = 0,
            backdropIndex = 3
        )
        val encoded = original.encode()
        assertTrue(encoded.startsWith("v1:"))
        assertEquals(original, SnapAvatarConfig.decode(encoded))
        assertEquals(SnapAvatarConfig.fromSeed("alice"), SnapAvatarConfig.fromSeed("alice"))
        assertNotEquals(SnapAvatarConfig.fromSeed("alice"), SnapAvatarConfig.fromSeed("bob_xyz"))
    }

    @Test
    fun calculatorAutoLockLocksImmediatelyUnlessSuppressed() {
        CalculatorAutoLock.unlock()
        assertTrue(CalculatorAutoLock.isUnlocked.value)

        // Rotation should NOT lock
        CalculatorAutoLock.onHostStopped(isChangingConfigurations = true)
        assertTrue(CalculatorAutoLock.isUnlocked.value)

        // One-shot picker suppression preserves session once
        CalculatorAutoLock.suppressNextAutoLock()
        CalculatorAutoLock.onHostStopped(isChangingConfigurations = false)
        assertTrue(CalculatorAutoLock.isUnlocked.value)

        // Next stop (leaving the app!) MUST lock immediately
        CalculatorAutoLock.onHostStopped(isChangingConfigurations = false)
        assertFalse(CalculatorAutoLock.isUnlocked.value)
    }
}
