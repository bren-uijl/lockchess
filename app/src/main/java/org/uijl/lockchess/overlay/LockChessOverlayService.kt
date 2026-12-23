package org.uijl.lockchess.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import org.uijl.lockchess.R
import org.uijl.lockchess.lock.LockController
import org.uijl.lockchess.ui.LockChessApp
import org.uijl.lockchess.ui.LockChessTheme
import org.uijl.lockchess.ui.LockChessViewModel
import org.uijl.lockchess.ui.MainActivity

/**
 * A real, user-enabled accessibility overlay. It does not dismiss the keyguard or
 * authenticate the user; the system lock remains underneath the overlay.
 */
class LockChessOverlayService : AccessibilityService() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var overlayOwner: OverlayOwner? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lockController: LockController? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = this
        // AccessibilityService supplies its overlay token to this WindowManager.
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        lockController = LockController(this)
        if (consumePendingShow()) showOverlay()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        cancelPendingShow()
        hideOverlay()
        if (running === this) running = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cancelPendingShow()
        hideOverlay()
        if (running === this) running = null
        lockController = null
        super.onDestroy()
    }

    /** Show the full existing Compose UI in a separate overlay window. */
    fun showOverlay(): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { showOverlay() }
            return true
        }
        if (overlayView != null) {
            reassertOverlay()
            return true
        }

        val manager = windowManager ?: (getSystemService(WINDOW_SERVICE) as WindowManager).also {
            windowManager = it
        }
        val owner = OverlayOwner()
        val view = ComposeView(this)
        owner.attach()
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)
        view.setViewTreeViewModelStoreOwner(owner)
        owner.resume()

        val controller = lockController ?: LockController(this).also { lockController = it }
        view.setContent {
            LockChessTheme {
                LockChessApp(
                    viewModel = LockChessViewModel.get(application),
                    onShowWhenLocked = { showOverlay() },
                    onHideOverlay = { LockOverlayController(this@LockChessOverlayService).hide() },
                    onLockNow = { controller.lockNowOrRequestAdmin() },
                    onUnlock = { unlockViaSystem() }
                )
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            overlayFlags(),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            title = "LockChess overlay"
        }

        overlayView = view
        overlayOwner = owner
        return try {
            manager.addView(view, params)
            acquireWakeLock()
            true
        } catch (error: Exception) {
            overlayView = null
            overlayOwner = null
            owner.destroy()
            Log.w(TAG, "Could not add the LockChess accessibility overlay", error)
            Toast.makeText(this, R.string.overlay_start_error, Toast.LENGTH_LONG).show()
            false
        }
    }

    /** Reapply wake and lock-screen flags after the explicit device-admin lock action. */
    fun reassertOverlay() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { reassertOverlay() }
            return
        }
        val view = overlayView ?: run {
            showOverlay()
            return
        }
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return
        params.flags = overlayFlags()
        try {
            windowManager?.updateViewLayout(view, params)
            acquireWakeLock()
        } catch (error: Exception) {
            Log.w(TAG, "Could not reassert the LockChess overlay", error)
        }
    }

    fun hideOverlay() {
        cancelPendingShow()
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { hideOverlay() }
            return
        }
        val view = overlayView ?: run {
            releaseWakeLock()
            return
        }
        overlayView = null
        val owner = overlayOwner
        overlayOwner = null
        try {
            windowManager?.removeViewImmediate(view)
        } catch (error: Exception) {
            Log.w(TAG, "Could not remove the LockChess overlay", error)
        }
        owner?.destroy()
        releaseWakeLock()
    }

    private fun unlockViaSystem() {
        // This is an explicit user action. Hide our window and let Android show
        // its own authentication UI; no credential is read or bypassed.
        LockOverlayController(this).hide()
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_REQUEST_UNLOCK, true)
        try {
            startActivity(intent)
        } catch (error: Exception) {
            Log.w(TAG, "Could not open the system unlock flow", error)
        }
    }

    @Suppress("DEPRECATION")
    private fun overlayFlags(): Int =
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON

    @Suppress("DEPRECATION")
    private fun acquireWakeLock() {
        val power = getSystemService(PowerManager::class.java) ?: return
        val lock = wakeLock ?: power.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "lockchess:overlay"
        ).also {
            it.setReferenceCounted(false)
            wakeLock = it
        }
        if (!lock.isHeld) lock.acquire()
    }

    private fun releaseWakeLock() {
        val lock = wakeLock ?: return
        wakeLock = null
        if (lock.isHeld) lock.release()
    }

    companion object {
        private const val TAG = "LockChessOverlay"

        @Volatile
        private var running: LockChessOverlayService? = null

        @Volatile
        private var pendingShow = false

        fun requestShow() {
            pendingShow = true
        }

        fun cancelPendingShow() {
            pendingShow = false
        }

        fun consumePendingShow(): Boolean {
            val requested = pendingShow
            pendingShow = false
            return requested
        }

        fun showIfRunning(): Boolean {
            val service = running ?: return false
            consumePendingShow()
            return service.showOverlay()
        }

        fun hideIfRunning() {
            running?.hideOverlay()
        }

        fun reassertIfRunning() {
            running?.reassertOverlay()
        }
    }
}

/** Compose needs lifecycle, saved-state and ViewModel owners even in a Service window. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    fun attach() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    fun resume() {
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        store.clear()
    }
}
