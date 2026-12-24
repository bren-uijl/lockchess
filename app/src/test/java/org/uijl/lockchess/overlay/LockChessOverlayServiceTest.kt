package org.uijl.lockchess.overlay

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockChessOverlayServiceTest {
    @After
    fun clearPendingShow() {
        LockChessOverlayService.cancelPendingShow()
    }

    @Test
    fun `pending show is consumed exactly once`() {
        LockChessOverlayService.requestShow()

        assertTrue(LockChessOverlayService.consumePendingShow())
        assertFalse(LockChessOverlayService.consumePendingShow())
    }

    @Test
    fun `cancel clears a pending show`() {
        LockChessOverlayService.requestShow()
        LockChessOverlayService.cancelPendingShow()

        assertFalse(LockChessOverlayService.consumePendingShow())
    }

    @Test
    fun `missing running service leaves the explicit request pending`() {
        LockChessOverlayService.requestShow()

        assertNull(LockChessOverlayService.showIfRunning())
        assertTrue(LockChessOverlayService.consumePendingShow())
        assertFalse(LockChessOverlayService.consumePendingShow())
    }
}
