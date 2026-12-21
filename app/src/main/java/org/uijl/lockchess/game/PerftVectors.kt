package org.uijl.lockchess.game

/** Standard reference positions; kept separate so CI and readers can audit every vector. */
object PerftVectors {
    data class Vector(val name: String, val fen: String, val counts: List<Long>, val deepDepth: Int, val deepCount: Long)

    val ALL = listOf(
        Vector("start", ChessEngine.START_FEN, listOf(20, 400, 8902, 197281), 5, 4_865_609),
        Vector("kiwipete", "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", listOf(48, 2039, 97862), 4, 4_085_603),
        Vector("position3", "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", listOf(14, 191, 2812, 43238), 5, 674_624),
        Vector("position4", "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", listOf(6, 264, 9467), 4, 422_333),
        Vector("position5", "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", listOf(44, 1486, 62379), 4, 2_103_487),
        Vector("position6", "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 1", listOf(46, 2079, 89890), 4, 3_894_594)
    )
}
