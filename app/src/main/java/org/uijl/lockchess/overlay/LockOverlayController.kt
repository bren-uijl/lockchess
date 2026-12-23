package org.uijl.lockchess.overlay

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import org.uijl.lockchess.R

/** User-visible control for the explicit LockChess accessibility overlay. */
class LockOverlayController(private val context: Context) {
    /** Request the overlay and open the system setting when the service is not running. */
    fun show(): Boolean {
        // A pending request lives only in this process and is consumed once.
        // It must never reappear from an old preference after a reboot.
        LockChessOverlayService.requestShow()
        if (LockChessOverlayService.showIfRunning()) return true
        openAccessibilitySettings()
        return false
    }

    /** Hide the overlay and cancel a pending request. */
    fun hide() {
        LockChessOverlayService.cancelPendingShow()
        LockChessOverlayService.hideIfRunning()
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, R.string.overlay_settings_error, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        fun isServiceEnabled(context: Context): Boolean {
            val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
            val expected = ComponentName(context, LockChessOverlayService::class.java)
            return manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_ALL_MASK
            ).any { info ->
                val service = info.resolveInfo?.serviceInfo ?: return@any false
                ComponentName(service.packageName, service.name) == expected
            }
        }
    }
}
