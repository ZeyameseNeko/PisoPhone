package com.projectserahpisorent.launcher.utils

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.os.UserManager
import android.util.Log
import com.projectserahpisorent.launcher.receivers.AdminReceiver
import com.projectserahpisorent.launcher.services.SessionManager

/**
 * The owner's on/off switches for install/uninstall and camera blocking.
 * Needs Device Owner. Restrictions are lifted while admin mode is on.
 */
object RentalPolicies {

    fun settingsPackage(context: Context): String =
        context.packageManager.resolveActivity(
            Intent(Settings.ACTION_SETTINGS), PackageManager.MATCH_SYSTEM_ONLY
        )?.activityInfo?.packageName ?: "com.android.settings"

    /** Blocks the Settings app and every way of changing Wi-Fi. Device Owner only. */
    fun setSettingsBlocked(context: Context, blocked: Boolean) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (!dpm.isDeviceOwnerApp(context.packageName)) return
        val admin = AdminReceiver.getComponentName(context)

        // Turn Wi-Fi on first, so a renter is never locked out with it switched off
        if (blocked) {
            try {
                val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                if (!wifi.isWifiEnabled) wifi.isWifiEnabled = true
            } catch (e: Exception) {
                Log.e("RentalPolicies", "Could not turn Wi-Fi on: ${e.message}")
            }
        }

        val restrictions = mutableListOf(UserManager.DISALLOW_CONFIG_WIFI)
        if (Build.VERSION.SDK_INT >= 33) {
            restrictions.add("no_change_wifi_state") // on/off switch
            restrictions.add("no_add_wifi_config")
        }
        restrictions.forEach {
            try {
                if (blocked) dpm.addUserRestriction(admin, it) else dpm.clearUserRestriction(admin, it)
            } catch (e: Exception) {
                Log.e("RentalPolicies", "$it failed: ${e.message}")
            }
        }

        // The app's own first-time setup needs Settings for the overlay permission
        val suspend = blocked && Settings.canDrawOverlays(context)
        try {
            val failed = dpm.setPackagesSuspended(admin, arrayOf(settingsPackage(context)), suspend)
            if (failed.isNotEmpty()) Log.e("RentalPolicies", "Phone refused to block: ${failed.joinToString()}")
        } catch (e: Exception) {
            Log.e("RentalPolicies", "Settings block failed: ${e.message}")
        }
    }

    fun apply(context: Context) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (!dpm.isDeviceOwnerApp(context.packageName)) return
        val admin = AdminReceiver.getComponentName(context)
        val renting = !SessionManager.isAdminActive(context)

        setSettingsBlocked(context, renting && PrefsHelper.isBlockSettings(context))

        val blockApps = renting && PrefsHelper.isBlockInstalls(context)
        listOf(UserManager.DISALLOW_INSTALL_APPS, UserManager.DISALLOW_UNINSTALL_APPS).forEach {
            try {
                if (blockApps) dpm.addUserRestriction(admin, it) else dpm.clearUserRestriction(admin, it)
            } catch (e: Exception) {
                Log.e("RentalPolicies", "$it failed: ${e.message}")
            }
        }

        try {
            dpm.setScreenCaptureDisabled(admin, renting && PrefsHelper.isBlockScreenshot(context))
        } catch (e: Exception) {
            Log.e("RentalPolicies", "Screenshot policy failed: ${e.message}")
        }

        try {
            dpm.setCameraDisabled(admin, renting && PrefsHelper.isBlockCamera(context))
        } catch (e: Exception) {
            Log.e("RentalPolicies", "Camera policy failed: ${e.message}")
        }
    }
}
