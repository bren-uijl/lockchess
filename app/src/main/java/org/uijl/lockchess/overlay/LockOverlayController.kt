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
    enum class ShowResult {
        SHOWN,
        NOT_RUNNING,
        FAILED
    }

    /** Show only after this explicit action; never reopen settings from a stale request. */
    fun show(): ShowResult {
        // A pending request lives only in this process and is consumed once.
        // It must never reappear from an old preference after a reboot.
        LockChessOverlayService.requestShow()
        val shown = LockChessOverlayService.showIfRunning() ?: run {
            LockChessOverlayService.cancelPendingShow()
            return ShowResult.NOT_RUNNING
        }
        return if (shown) ShowResult.SHOWN else ShowResult.FAILED
    }

    /** Hide the overlay and cancel a pending request. */
    fun hide() {
        LockChessOverlayService.cancelPendingShow()
        LockChessOverlayService.hideIfRunning()
    }

    fun openAccessibilitySettings(): Boolean {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            Toast.makeText(context, R.string.overlay_settings_error, Toast.LENGTH_LONG).show()
            false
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
