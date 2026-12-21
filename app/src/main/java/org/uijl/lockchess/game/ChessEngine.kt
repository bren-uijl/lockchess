package org.uijl.lockchess.game

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveList

/**
 * Authoritative local chess state. Every accepted move comes from Board.legalMoves().
 * SAN is recomputed from the initial FEN and the complete move list, never supplied by the UI.
 */
class ChessEngine(val initialFen: String = START_FEN) {
    private var board: Board = newBoard(initialFen)
    private val history = mutableListOf<Move>()
    private val sanHistory = mutableListOf<String>()
    private val recordHistory = mutableListOf<MoveRecord>()

    var status: GameStatus = GameStatus.ONGOING
        private set
    var winner: PlayerColor? = null
        private set

    init {
        updateBoardResult()
    }

    val fen: String get() = board.getFen()
    val sideToMove: PlayerColor get() = PlayerColor.fromSide(board.sideToMove)
    val moves: List<Move> get() = history.toList()
    val sans: List<String> get() = sanHistory.toList()
    val records: List<MoveRecord> get() = recordHistory.toList()
    val lastMove: Move? get() = history.lastOrNull()
    val canUndo: Boolean
        get() = history.isNotEmpty() && status != GameStatus.TIMEOUT && status != GameStatus.RESIGNED

    fun pieceAt(square: Square): Piece = board.getPiece(square)

    fun pieceViews(): List<PieceView> = (0 until 64).mapNotNull { index ->
        val square = Square.squareAt(index)
        val piece = board.getPiece(square)
        if (piece == Piece.NONE) null else PieceView(square, piece)
    }

    fun legalMoves(): List<Move> = if (status == GameStatus.ONGOING) board.legalMoves() else emptyList()

    fun legalMovesFrom(from: Square): List<Move> = legalMoves().filter { it.from == from }

    fun findLegalMove(from: Square, to: Square, promotion: Piece = Piece.NONE): Move? =
        legalMoves().firstOrNull { it.from == from && it.to == to && it.promotion == promotion }

    fun isInCheck(): Boolean = board.isKingAttacked()

    fun checkSquare(): Square? {
        if (!board.isKingAttacked()) return null
        return board.getKingSquare(board.sideToMove).takeUnless { it == Square.NONE }
    }

    /** Play a legal move and return its verified SAN and clock snapshot. */
    fun play(move: Move, clockBefore: ClockState): MoveRecord {
        check(status == GameStatus.ONGOING) { "The game is not ongoing" }
        val legal = legalMoves().firstOrNull { sameMove(it, move) }
            ?: throw IllegalArgumentException("Illegal move: $move")
        val san = sanFor(legal)
        check(board.doMove(legal, true)) { "Chesslib rejected a legal move: $legal" }
        history.add(legal)
        sanHistory.add(san)
        val record = MoveRecord(legal.toString(), san, clockBefore)
        recordHistory.add(record)
        updateBoardResult()
        return record
    }

    /** Undo exactly one ply. Timeout and resignation are deliberately excluded. */
    fun undo(): MoveRecord? {
        if (!canUndo) return null
        val record = recordHistory.removeAt(recordHistory.lastIndex)
        history.removeAt(history.lastIndex)
        sanHistory.removeAt(sanHistory.lastIndex)
        board.undoMove()
        status = GameStatus.ONGOING
        winner = null
        updateBoardResult()
        return record
    }

    fun resign(losingColor: PlayerColor) {
        check(status == GameStatus.ONGOING) { "The game is not ongoing" }
        status = GameStatus.RESIGNED
        winner = losingColor.flip()
    }

    fun timeout(losingColor: PlayerColor) {
        check(status == GameStatus.ONGOING) { "The game is not ongoing" }
        status = GameStatus.TIMEOUT
        winner = losingColor.flip()
    }

    /**
     * Atomically replay and verify a saved game. No saved piece placement is trusted:
     * every UCI move must be legal and every saved SAN must equal freshly computed SAN.
     */
    fun restore(
        savedMoves: List<MoveRecord>,
        expectedFinalFen: String,
        savedStatus: GameStatus,
        savedWinner: PlayerColor?
    ) {
        val candidate = ChessEngine(initialFen)
        savedMoves.forEachIndexed { index, record ->
            if (candidate.status != GameStatus.ONGOING) {
                throw IllegalArgumentException("Move ${index + 1} occurs after the game ended")
            }
            val legal = candidate.legalMoves().firstOrNull {
                it.toString().equals(record.uci, ignoreCase = true)
            } ?: throw IllegalArgumentException("Illegal saved move at ply ${index + 1}: ${record.uci}")
            val computedSan = candidate.sanFor(legal)
            if (computedSan != record.san) {
                throw IllegalArgumentException(
                    "SAN mismatch at ply ${index + 1}: expected $computedSan, found ${record.san}"
                )
            }
            candidate.play(legal, record.clockBefore)
        }

        if (candidate.fen != expectedFinalFen) {
            throw IllegalArgumentException("Final FEN mismatch after replay")
        }

        val derivedStatus = candidate.status
        when (savedStatus) {
            GameStatus.ONGOING, GameStatus.TIMEOUT, GameStatus.RESIGNED ->
                require(derivedStatus == GameStatus.ONGOING) { "Saved result contradicts the replayed board" }
            GameStatus.CHECKMATE, GameStatus.STALEMATE, GameStatus.DRAW ->
                require(derivedStatus == savedStatus) { "Saved result contradicts the replayed board" }
        }
        if (savedStatus == GameStatus.ONGOING) require(savedWinner == null) { "Ongoing game has a winner" }
        if (savedStatus == GameStatus.CHECKMATE) require(savedWinner == candidate.winner) { "Wrong checkmate winner" }
        if (savedStatus == GameStatus.TIMEOUT || savedStatus == GameStatus.RESIGNED) {
            require(savedWinner != null) { "A result requires a winner" }
        }

        board = candidate.board
        history.clear()
        history.addAll(candidate.history)
        sanHistory.clear()
        sanHistory.addAll(candidate.sanHistory)
        recordHistory.clear()
        recordHistory.addAll(candidate.recordHistory)
        status = savedStatus
        winner = savedWinner
    }

    private fun sanFor(candidate: Move): String {
        val list = MoveList(initialFen)
        history.forEach { list.add(it) }
        list.add(candidate)
        val sans = list.toSanArray()
        return sans.lastOrNull() ?: throw IllegalArgumentException("Could not compute SAN")
    }

    private fun updateBoardResult() {
        winner = null
        status = when {
            board.isMated() -> {
                winner = sideToMove.flip()
                GameStatus.CHECKMATE
            }
            board.isStaleMate() -> GameStatus.STALEMATE
            board.isDraw() -> GameStatus.DRAW
            else -> GameStatus.ONGOING
        }
    }

    private fun sameMove(first: Move, second: Move): Boolean =
        first.from == second.from && first.to == second.to && first.promotion == second.promotion

    companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        fun newBoard(fen: String): Board = Board().apply { loadFromFen(fen) }
    }
}

/** Independent perft traversal used by the reference-vector tests. */
object Perft {
    fun perft(board: Board, depth: Int): Long {
        require(depth >= 0) { "Depth must not be negative" }
        if (depth == 0) return 1L
        val moves = board.legalMoves()
        if (depth == 1) return moves.size.toLong()
        var nodes = 0L
        for (move in moves) {
            check(board.doMove(move)) { "Perft move failed: $move at ${board.fen}" }
            nodes += perft(board, depth - 1)
            board.undoMove()
        }
        return nodes
    }

    fun perft(fen: String, depth: Int): Long = perft(ChessEngine.newBoard(fen), depth)
}
