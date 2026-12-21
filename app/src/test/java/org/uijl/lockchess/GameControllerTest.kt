package org.uijl.lockchess

import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.uijl.lockchess.game.ChessEngine
import org.uijl.lockchess.game.ClockPreset
import org.uijl.lockchess.game.GameCodec
import org.uijl.lockchess.game.GameController
import org.uijl.lockchess.game.GameStatus
import org.uijl.lockchess.game.PlayerColor

class GameControllerTest {
    @Test
    fun legalMovesSanAndOnePlyUndo() {
        val game = GameController(nowEpochMillis = 0L)
        assertEquals(20, game.engine.legalMoves().size)
        assertEquals("e4", play(game, "e2e4", 0L).san)
        assertEquals("e5", play(game, "e7e5", 0L).san)
        assertEquals("Nf3", play(game, "g1f3", 0L).san)
        val beforeUndo = game.engine.fen
        assertTrue(game.undo(10L))
        assertEquals(listOf("e4", "e5"), game.engine.sans)
        assertFalse(game.engine.fen == beforeUndo)
        assertTrue(game.undo(11L))
        assertTrue(game.undo(12L))
        assertEquals(ChessEngine.START_FEN, game.engine.fen)
        assertFalse(game.undo(13L))
    }

    @Test
    fun promotionHasFourLegalChoices() {
        val engine = ChessEngine("8/P6k/8/8/8/8/7K/8 w - - 0 1")
        val choices = engine.legalMovesFrom(Square.A7).filter { it.to == Square.A8 }
        assertEquals(4, choices.size)
        val restoredEngine = ChessEngine("8/P6k/8/8/8/8/7K/8 w - - 0 1")
        val record = restoredEngine.play(
            Move(Square.A7, Square.A8, Piece.WHITE_QUEEN),
            org.uijl.lockchess.game.ClockState.create(ClockPreset.UNTIMED, 0L)
        )
        assertTrue(record.san.startsWith("a8=Q"))
    }

    @Test
    fun checkmateCanBeUndoneButResignationCannot() {
        val game = GameController(nowEpochMillis = 0L)
        play(game, "f2f3", 0L)
        play(game, "e7e5", 0L)
        play(game, "g2g4", 0L)
        val mate = play(game, "d8h4", 0L)
        assertEquals("Qh4#", mate.san)
        assertEquals(GameStatus.CHECKMATE, game.engine.status)
        assertEquals(PlayerColor.BLACK, game.engine.winner)
        assertTrue(game.engine.canUndo)
        assertTrue(game.undo(1L))
        assertEquals(GameStatus.ONGOING, game.engine.status)

        game.resign(PlayerColor.WHITE, 2L)
        assertEquals(GameStatus.RESIGNED, game.engine.status)
        assertEquals(PlayerColor.BLACK, game.engine.winner)
        assertFalse(game.undo(3L))
    }

    @Test
    fun timeoutStopsClockAndForbidsUndo() {
        val preset = ClockPreset("test", "Test", 1_000L)
        val game = GameController(preset, 0L)
        play(game, "e2e4", 0L)
        game.tick(1_001L)
        assertEquals(GameStatus.TIMEOUT, game.engine.status)
        assertEquals(PlayerColor.WHITE, game.engine.winner)
        assertFalse(game.engine.canUndo)
        assertFalse(game.undo(1_002L))
    }

    @Test
    fun undoRestoresBothClockValuesAndActiveSide() {
        val preset = ClockPreset("test", "Test", 10_000L)
        val game = GameController(preset, 0L)
        play(game, "e2e4", 1_000L)
        assertEquals(9_000L, game.clock.whiteMillis)
        assertEquals(10_000L, game.clock.blackMillis)
        game.tick(3_000L)
        assertEquals(8_000L, game.clock.blackMillis)
        assertTrue(game.undo(4_000L))
        assertEquals(9_000L, game.clock.whiteMillis)
        assertEquals(10_000L, game.clock.blackMillis)
        assertEquals(PlayerColor.WHITE, game.clock.activeColor)
        assertTrue(game.clock.running)
        game.tick(5_000L)
        assertEquals(8_000L, game.clock.whiteMillis)
    }

    @Test
    fun untimedGameNeverRunsAClock() {
        val game = GameController(ClockPreset.UNTIMED, 0L)
        play(game, "e2e4", 0L)
        assertTrue(game.clock.untimed)
        assertFalse(game.clock.running)
        assertEquals(0L, game.clock.whiteMillis)
        assertEquals(0L, game.clock.blackMillis)
    }

    @Test
    fun saveRestoreReplaysAndVerifiesEverySan() {
        val game = GameController(ClockPreset("test", "Test", 60_000L), 0L)
        play(game, "e2e4", 1_000L)
        play(game, "e7e5", 2_000L)
        play(game, "g1f3", 3_000L)
        val saved = game.save(3_000L)
        val decoded = GameCodec.decode(GameCodec.encode(saved))
        val restored = GameController(nowEpochMillis = 0L)
        restored.restore(decoded, 3_000L)
        assertEquals(game.engine.fen, restored.engine.fen)
        assertEquals(game.engine.sans, restored.engine.sans)
        assertEquals(game.clock, restored.clock)

        val tampered = decoded.copy(
            moves = decoded.moves.mapIndexed { index, move ->
                if (index == 1) move.copy(san = "e4") else move
            }
        )
        try {
            GameController(nowEpochMillis = 0L).restore(tampered, 3_000L)
            fail("Tampered SAN was accepted")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("SAN mismatch"))
        }
    }

    private fun play(game: GameController, uci: String, now: Long) =
        game.play(Move(uci, game.engine.sideToMove.toSide()), now)
            ?: throw AssertionError("Move was not played: $uci")
}
