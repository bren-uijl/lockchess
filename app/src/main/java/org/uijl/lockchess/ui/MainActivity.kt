package org.uijl.lockchess.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import org.uijl.lockchess.lock.LockController
import org.uijl.lockchess.overlay.LockOverlayController

class MainActivity : ComponentActivity() {
    // One process-wide session is shared by the Activity and the overlay.
    private val viewModel: LockChessViewModel by lazy {
        LockChessViewModel.get(application)
    }
    private lateinit var lockController: LockController
    private lateinit var overlayController: LockOverlayController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lockController = LockController(this)
        overlayController = LockOverlayController(this)
        setContent {
            LockChessTheme {
                LockChessApp(
                    viewModel = viewModel,
                    onShowWhenLocked = { overlayController.show() },
                    onHideOverlay = { overlayController.hide() },
                    onLockNow = { lockController.lockNowOrRequestAdmin() },
                    onUnlock = { lockController.requestUnlock(this) { } }
                )
            }
        }
        handleUnlockRequest(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleUnlockRequest(intent)
    }

    private fun handleUnlockRequest(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_REQUEST_UNLOCK, false) != true) return
        intent.removeExtra(EXTRA_REQUEST_UNLOCK)
        // Post until the Activity has completed its resume transition.
        window.decorView.post {
            lockController.requestUnlock(this) { }
        }
    }

    override fun onStop() {
        viewModel.saveSilently()
        super.onStop()
    }

    companion object {
        const val EXTRA_REQUEST_UNLOCK = "org.uijl.lockchess.extra.REQUEST_UNLOCK"
    }
}
