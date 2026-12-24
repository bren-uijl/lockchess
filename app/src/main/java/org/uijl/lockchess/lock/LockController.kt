package org.uijl.lockchess.lock

import android.app.Activity
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import org.uijl.lockchess.R
import org.uijl.lockchess.overlay.LockChessOverlayService
import org.uijl.lockchess.overlay.LockOverlayController

/** User-initiated lock actions with an honest request and confirmation status. */
class LockController(private val context: Context) {
    private val adminComponent = ComponentName(context, LockDeviceAdminReceiver::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun lockNowOrRequestAdmin(onStatus: (String) -> Unit) {
        val manager = context.getSystemService(DevicePolicyManager::class.java)
        if (manager == null) {
            onStatus(context.getString(R.string.lock_status_error))
            return
        }
        if (!manager.isAdminActive(adminComponent)) {
            onStatus(context.getString(R.string.lock_status_admin_required))
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                .putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    context.getString(R.string.device_admin_explanation)
                )
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                onStatus(context.getString(R.string.lock_status_admin_error))
            }
            return
        }

        val overlayController = LockOverlayController(context)
        when (overlayController.show()) {
            LockOverlayController.ShowResult.NOT_RUNNING -> {
                onStatus(context.getString(R.string.lock_status_overlay_required))
                if (!overlayController.openAccessibilitySettings()) {
                    onStatus(context.getString(R.string.lock_status_settings_error))
                }
            }
            LockOverlayController.ShowResult.FAILED -> {
                onStatus(context.getString(R.string.lock_status_overlay_error))
            }
            LockOverlayController.ShowResult.SHOWN -> requestLock(manager, onStatus)
        }
    }

    private fun requestLock(manager: DevicePolicyManager, onStatus: (String) -> Unit) {
        onStatus(context.getString(R.string.lock_status_requested))
        try {
            // The overlay is attached before Android locks the device.
            manager.lockNow()
            LockChessOverlayService.reassertIfRunning()
        } catch (_: Exception) {
            onStatus(context.getString(R.string.lock_status_error))
            return
        }
        confirmLock(onStatus, retriesRemaining = 6)
    }

    private fun confirmLock(onStatus: (String) -> Unit, retriesRemaining: Int) {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (keyguard?.isKeyguardLocked == true) {
            val message = if (keyguard.isKeyguardSecure) {
                R.string.lock_status_confirmed
            } else {
                R.string.lock_status_insecure
            }
            onStatus(context.getString(message))
            return
        }
        if (retriesRemaining > 0) {
            mainHandler.postDelayed({ confirmLock(onStatus, retriesRemaining - 1) }, 500L)
        } else {
            onStatus(context.getString(R.string.lock_status_not_confirmed))
        }
    }
}
