package com.projectserahpisorent.launcher.utils

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.UserManager
import android.util.Log
import com.projectserahpisorent.launcher.receivers.AdminReceiver
import com.projectserahpisorent.launcher.services.SessionManager

/**
 * The owner's on/off switches for install/uninstall and camera blocking.
 * Needs Device Owner. Restrictions are lifted while admin mode is on.
 */
object RentalPolicies {

    fun apply(context: Context) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (!dpm.isDeviceOwnerApp(context.packageName)) return
        val admin = AdminReceiver.getComponentName(context)
        val renting = !SessionManager.isAdminActive(context)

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
