package org.uijl.lockchess.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import org.uijl.lockchess.lock.LockController

class MainActivity : ComponentActivity() {
    // One process-wide session is shared by the Activity and the overlay.
    private val viewModel: LockChessViewModel by lazy {
        LockChessViewModel.get(application)
    }
    private lateinit var lockController: LockController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lockController = LockController(this)
        setContent {
            LockChessTheme {
                LockChessApp(
                    viewModel = viewModel,
                    onLockNow = {
                        lockController.lockNowOrRequestAdmin(viewModel::setLockNotice)
                    }
                )
            }
        }
    }

    override fun onStop() {
        viewModel.saveSilently()
        super.onStop()
    }

}
