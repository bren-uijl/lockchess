package org.uijl.lockchess.lock

import android.app.Activity
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.WindowManager

/**
 * User-initiated lock-screen actions only. The full activity may occlude the
 * keyguard while resumed; this does not dismiss it or bypass secure authentication.
 * The explicit lock button also keeps the screen on and brings the existing
 * activity back to the foreground. No overlay or hidden admin policy is used.
 */
class LockController(private val activity: Activity) {
    private val adminComponent = ComponentName(activity, LockDeviceAdminReceiver::class.java)
    private val preferences = activity.getSharedPreferences("lockchess-lock-mode", Context.MODE_PRIVATE)

    /** Apply window policy before Compose is created, including after process recreation. */
    fun applyLockScreenFlags() {
        activity.setShowWhenLocked(true)
        activity.setTurnScreenOn(true)
        if (preferences.getBoolean(KEY_KEEP_SCREEN_ON, false)) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    fun showWhenLocked() {
        applyLockScreenFlags()
        setKeepScreenOn(true)
    }

    fun lockNowOrRequestAdmin(): Boolean {
        val manager = activity.getSystemService(DevicePolicyManager::class.java)
        if (manager != null && manager.isAdminActive(adminComponent)) {
            showWhenLocked()
            manager.lockNow()
            activity.setTurnScreenOn(true)
            val relaunch = Intent(activity, activity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            activity.startActivity(relaunch)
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
            override fun onDismissSucceeded() {
                setKeepScreenOn(false)
                onResult(true)
            }

            override fun onDismissCancelled() = onResult(false)
            override fun onDismissError() = onResult(false)
        })
    }

    private fun setKeepScreenOn(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_KEEP_SCREEN_ON, enabled).apply()
        if (enabled) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    companion object {
        private const val KEY_KEEP_SCREEN_ON = "keep-screen-on"
    }
}
