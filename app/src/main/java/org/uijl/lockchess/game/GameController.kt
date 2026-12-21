package org.uijl.lockchess.game

import com.github.bhlangonijr.chesslib.move.Move

/** Coordinates the authoritative board, human clocks, local undo, and verified saves. */
class GameController(
    initialPreset: ClockPreset = ClockPreset.UNTIMED,
    nowEpochMillis: Long = 0L
) {
    var engine: ChessEngine = ChessEngine()
        private set
    var preset: ClockPreset = initialPreset
        private set
    var clock: ClockState = ClockState.create(initialPreset, nowEpochMillis)
        private set

    fun newGame(newPreset: ClockPreset, nowEpochMillis: Long) {
        preset = newPreset
        engine = ChessEngine()
        clock = ClockState.create(newPreset, nowEpochMillis)
    }

    fun tick(nowEpochMillis: Long) {
        if (engine.status != GameStatus.ONGOING || clock.untimed || !clock.running) return
        val before = clock
        val after = before.tick(nowEpochMillis)
        clock = after
        val losingColor = ClockState.timeoutColor(before, after)
        if (losingColor != null) {
            engine.timeout(losingColor)
            clock = after.stop(nowEpochMillis)
        }
    }

    /** Returns null when the game was already over or the flag fell before the move. */
    fun play(move: Move, nowEpochMillis: Long): MoveRecord? {
        if (engine.status != GameStatus.ONGOING) return null
        val mover = engine.sideToMove
        val previous = clock
        val before = previous.tick(nowEpochMillis)
        clock = before
        val losingColor = ClockState.timeoutColor(previous, before)
        if (losingColor != null) {
            engine.timeout(losingColor)
            clock = before.stop(nowEpochMillis)
            return null
        }
        val record = engine.play(move, before)
        val afterMove = before.completeMove(mover, nowEpochMillis)
        clock = if (engine.status == GameStatus.ONGOING) afterMove else afterMove.stop(nowEpochMillis)
        return record
    }

    fun undo(nowEpochMillis: Long): Boolean {
        if (!engine.canUndo) return false
        val record = engine.undo() ?: return false
        // Resume from the restored values at the undo instant; do not charge the
        // opponent's thinking time to the player whose move is being taken back.
        clock = record.clockBefore.copy(updatedAtEpochMillis = nowEpochMillis)
        if (engine.status != GameStatus.ONGOING) clock = clock.stop(nowEpochMillis)
        return true
    }

    fun resign(losingColor: PlayerColor, nowEpochMillis: Long) {
        if (engine.status != GameStatus.ONGOING) return
        tick(nowEpochMillis)
        if (engine.status != GameStatus.ONGOING) return
        clock = clock.stop(nowEpochMillis)
        engine.resign(losingColor)
    }

    fun save(nowEpochMillis: Long): SavedGame {
        tick(nowEpochMillis)
        return SavedGame(
            formatVersion = 1,
            initialFen = engine.initialFen,
            preset = preset,
            moves = engine.records,
            status = engine.status,
            winner = engine.winner,
            clock = clock,
            finalFen = engine.fen
        )
    }

    /** Restore is all-or-nothing: a bad save leaves the current game untouched. */
    fun restore(saved: SavedGame, nowEpochMillis: Long) {
        require(saved.formatVersion == 1) { "Unsupported save version" }
        require(saved.clock.untimed == (saved.preset.initialMillis == null)) { "Clock preset mismatch" }
        require(saved.clock.incrementMillis == saved.preset.incrementMillis) { "Increment mismatch" }
        val restoredEngine = ChessEngine(saved.initialFen)
        restoredEngine.restore(saved.moves, saved.finalFen, saved.status, saved.winner)
        engine = restoredEngine
        preset = saved.preset
        clock = saved.clock
        if (engine.status == GameStatus.ONGOING) {
            tick(nowEpochMillis)
        } else {
            clock = clock.stop(nowEpochMillis)
        }
    }
}
