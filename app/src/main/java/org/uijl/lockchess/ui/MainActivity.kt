package org.uijl.lockchess.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import org.uijl.lockchess.lock.LockController

class MainActivity : ComponentActivity() {
    private val viewModel: LockChessViewModel by viewModels()
    private lateinit var lockController: LockController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lockController = LockController(this)
        lockController.applyLockScreenFlags()
        setContent {
            LockChessTheme {
                LockChessApp(
                    viewModel = viewModel,
                    onShowWhenLocked = { lockController.showWhenLocked() },
                    onLockNow = { lockController.lockNowOrRequestAdmin() },
                    onUnlock = { lockController.requestUnlock { } }
                )
            }
        }
    }

    override fun onStop() {
        viewModel.saveSilently()
        super.onStop()
    }
}
