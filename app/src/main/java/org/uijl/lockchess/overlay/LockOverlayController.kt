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
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    /** Request the overlay and open the system setting when the service is not running. */
    fun show(): Boolean {
        preferences.edit().putBoolean(KEY_REQUESTED, true).apply()
        if (LockChessOverlayService.showIfRunning()) return true
        openAccessibilitySettings()
        return false
    }

    /** Hide the overlay and cancel a pending request. */
    fun hide() {
        preferences.edit().putBoolean(KEY_REQUESTED, false).apply()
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
        private const val PREFERENCES = "lockchess-overlay"
        private const val KEY_REQUESTED = "overlay-requested"

        fun isRequested(context: Context): Boolean =
            context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .getBoolean(KEY_REQUESTED, false)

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
