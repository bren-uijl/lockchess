package org.uijl.lockchess.game

import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move

/** The two human players. No computer player exists in this project. */
enum class PlayerColor {
    WHITE,
    BLACK;

    fun flip(): PlayerColor = if (this == WHITE) BLACK else WHITE

    fun toSide(): Side = if (this == WHITE) Side.WHITE else Side.BLACK

    companion object {
        fun fromSide(side: Side): PlayerColor = if (side == Side.WHITE) WHITE else BLACK
    }
}

enum class GameStatus {
    ONGOING,
    CHECKMATE,
    STALEMATE,
    DRAW,
    TIMEOUT,
    RESIGNED
}

data class ClockPreset(
    val id: String,
    val label: String,
    val initialMillis: Long?,
    val incrementMillis: Long = 0L
) {
    companion object {
        val UNTIMED = ClockPreset("untimed", "Zonder klok", null)
        val PRESETS = listOf(
            UNTIMED,
            ClockPreset("bullet", "1 min", 60_000L),
            ClockPreset("blitz3", "3 min", 180_000L),
            ClockPreset("blitz5", "5 min", 300_000L),
            ClockPreset("rapid10", "10 min", 600_000L),
            ClockPreset("rapid15", "15 min + 10 sec", 900_000L, 10_000L)
        )

        fun byId(id: String): ClockPreset = PRESETS.firstOrNull { it.id == id } ?: UNTIMED
    }
}

/**
 * A complete clock value at one instant. updatedAtEpochMillis is the instant at which
 * the stored values were last calculated; it is not a wall-clock deadline.
 */
data class ClockState(
    val whiteMillis: Long = 0L,
    val blackMillis: Long = 0L,
    val activeColor: PlayerColor? = PlayerColor.WHITE,
    val running: Boolean = false,
    val updatedAtEpochMillis: Long = 0L,
    val untimed: Boolean = true,
    val incrementMillis: Long = 0L
) {
    fun remaining(color: PlayerColor): Long = if (color == PlayerColor.WHITE) whiteMillis else blackMillis

    fun withRemaining(color: PlayerColor, value: Long): ClockState =
        if (color == PlayerColor.WHITE) copy(whiteMillis = value) else copy(blackMillis = value)

    fun tick(nowEpochMillis: Long): ClockState {
        val active = activeColor
        if (!running || untimed || active == null) return this
        val elapsed = (nowEpochMillis - updatedAtEpochMillis).coerceAtLeast(0L)
        if (elapsed == 0L) return this
        val left = (remaining(active) - elapsed).coerceAtLeast(0L)
        val ticked = withRemaining(active, left).copy(updatedAtEpochMillis = nowEpochMillis)
        return if (left == 0L) ticked.copy(running = false) else ticked
    }

    /** Switch the clock after a legal move and award the mover's increment. */
    fun completeMove(color: PlayerColor, nowEpochMillis: Long): ClockState {
        val withIncrement = if (!untimed && incrementMillis > 0L) {
            withRemaining(color, remaining(color) + incrementMillis)
        } else {
            this
        }
        return withIncrement.copy(
            activeColor = color.flip(),
            running = !untimed,
            updatedAtEpochMillis = nowEpochMillis
        )
    }

    fun stop(nowEpochMillis: Long): ClockState = copy(running = false, updatedAtEpochMillis = nowEpochMillis)

    companion object {
        fun create(preset: ClockPreset, nowEpochMillis: Long): ClockState {
            val initial = preset.initialMillis
            return ClockState(
                whiteMillis = initial ?: 0L,
                blackMillis = initial ?: 0L,
                activeColor = PlayerColor.WHITE,
                running = initial != null,
                updatedAtEpochMillis = nowEpochMillis,
                untimed = initial == null,
                incrementMillis = preset.incrementMillis
            )
        }

        /** Return the player whose flag fell, if this tick caused a timeout. */
        fun timeoutColor(before: ClockState, after: ClockState): PlayerColor? {
            val active = after.activeColor
            return if (before.running && !after.running && !after.untimed && active != null && after.remaining(active) == 0L) {
                active
            } else {
                null
            }
        }
    }
}

/** One half-move and the exact clock value from immediately before that half-move. */
data class MoveRecord(
    val uci: String,
    val san: String,
    val clockBefore: ClockState
)

data class SavedGame(
    val formatVersion: Int = 1,
    val initialFen: String,
    val preset: ClockPreset,
    val moves: List<MoveRecord>,
    val status: GameStatus,
    val winner: PlayerColor?,
    val clock: ClockState,
    val finalFen: String
)

data class PieceView(
    val square: Square,
    val piece: Piece
)

/** Immutable data consumed by Compose; the authoritative Board never leaks into UI state. */
data class GameUiState(
    val pieces: List<PieceView> = emptyList(),
    val turn: PlayerColor = PlayerColor.WHITE,
    val selected: Square? = null,
    val legalMoves: List<Move> = emptyList(),
    val lastMove: Move? = null,
    val checkSquare: Square? = null,
    val sanList: List<String> = emptyList(),
    val status: GameStatus = GameStatus.ONGOING,
    val winner: PlayerColor? = null,
    val whiteClockMillis: Long = 0L,
    val blackClockMillis: Long = 0L,
    val clockRunning: Boolean = false,
    val untimed: Boolean = true,
    val presetId: String = ClockPreset.UNTIMED.id,
    val canUndo: Boolean = false,
    val message: String = "Wit is aan zet",
    val promotionMoves: List<Move> = emptyList(),
    val showResignDialog: Boolean = false
) {
    val flipped: Boolean get() = turn == PlayerColor.BLACK
}
