package org.uijl.lockchess

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.uijl.lockchess.game.Perft
import org.uijl.lockchess.game.PerftVectors

class PerftTest {
    @Test
    fun shallowReferenceVectors() {
        PerftVectors.ALL.forEach { vector ->
            vector.counts.forEachIndexed { index, expected ->
                assertEquals("${vector.name} depth ${index + 1}", expected, Perft.perft(vector.fen, index + 1))
            }
        }
    }

    @Test
    fun deepReferenceVectorsWhenRequested() {
        assumeTrue("Run with -PfullPerft=true in CI", System.getProperty("fullPerft") == "true")
        PerftVectors.ALL.forEach { vector ->
            assertEquals("${vector.name} depth ${vector.deepDepth}", vector.deepCount, Perft.perft(vector.fen, vector.deepDepth))
        }
    }
}
