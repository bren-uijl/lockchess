package org.uijl.lockchess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.uijl.lockchess.game.ClockPreset
import org.uijl.lockchess.game.ClockState
import org.uijl.lockchess.game.PlayerColor

class ClockTest {
    @Test
    fun incrementIsAwardedOnlyToMover() {
        val preset = ClockPreset("increment", "Test", 10_000L, 2_000L)
        var clock = ClockState.create(preset, 0L)
        clock = clock.tick(1_000L).completeMove(PlayerColor.WHITE, 1_000L)
        assertEquals(11_000L, clock.whiteMillis)
        assertEquals(10_000L, clock.blackMillis)
        assertEquals(PlayerColor.BLACK, clock.activeColor)
        assertTrue(clock.running)
    }

    @Test
    fun flagFallIsDetectedOnce() {
        val clock = ClockState.create(ClockPreset("test", "Test", 1_000L), 0L)
        val after = clock.tick(1_500L)
        assertFalse(after.running)
        assertEquals(0L, after.whiteMillis)
        assertEquals(PlayerColor.WHITE, ClockState.timeoutColor(clock, after))
        assertNull(ClockState.timeoutColor(after, after.tick(2_000L)))
    }
}
