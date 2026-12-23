package org.uijl.lockchess.lock

import android.app.Activity
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import org.uijl.lockchess.R
import org.uijl.lockchess.overlay.LockChessOverlayService
import org.uijl.lockchess.overlay.LockOverlayController

/** User-initiated lock and unlock actions; no credential is read or bypassed. */
class LockController(private val context: Context) {
    private val adminComponent = ComponentName(context, LockDeviceAdminReceiver::class.java)

    fun lockNowOrRequestAdmin(): Boolean {
        val manager = context.getSystemService(DevicePolicyManager::class.java)
        if (manager != null && manager.isAdminActive(adminComponent)) {
            // The overlay must be attached before Android locks the device.
            if (!LockOverlayController(context).show()) {
                Toast.makeText(context, R.string.overlay_required, Toast.LENGTH_LONG).show()
                return false
            }
            manager.lockNow()
            LockChessOverlayService.reassertIfRunning()
            return true
        }
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                context.getString(R.string.device_admin_explanation)
            )
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return false
    }

    /** Called exclusively by the explicit unlock button in the Activity UI. */
    fun requestUnlock(activity: Activity, onResult: (Boolean) -> Unit) {
        val manager = activity.getSystemService(KeyguardManager::class.java)
        if (manager == null) {
            onResult(false)
            return
        }
        manager.requestDismissKeyguard(activity, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                LockOverlayController(activity).hide()
                onResult(true)
            }

            override fun onDismissCancelled() = onResult(false)
            override fun onDismissError() = onResult(false)
        })
    }
}
