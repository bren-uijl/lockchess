package org.uijl.lockchess.lock

import android.app.Activity
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent

/**
 * Foreground, user-initiated lock-screen actions only. This class has no overlay,
 * background launch, keyguard bypass, or hidden admin policy.
 */
class LockController(private val activity: Activity) {
    private val adminComponent = ComponentName(activity, LockDeviceAdminReceiver::class.java)

    fun showWhenLocked() {
        activity.setShowWhenLocked(true)
        activity.setTurnScreenOn(true)
    }

    fun lockNowOrRequestAdmin(): Boolean {
        val manager = activity.getSystemService(DevicePolicyManager::class.java)
        if (manager != null && manager.isAdminActive(adminComponent)) {
            manager.lockNow()
            return true
        }
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "LockChess gebruikt deze alleen als je zelf op Vergrendel tikt. Je PIN blijft actief."
            )
        activity.startActivity(intent)
        return false
    }

    /** Called exclusively by the explicit unlock button in the UI. */
    fun requestUnlock(onResult: (Boolean) -> Unit) {
        val manager = activity.getSystemService(KeyguardManager::class.java)
        if (manager == null) {
            onResult(false)
            return
        }
        manager.requestDismissKeyguard(activity, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = onResult(true)
            override fun onDismissCancelled() = onResult(false)
            override fun onDismissError() = onResult(false)
        })
    }
}
