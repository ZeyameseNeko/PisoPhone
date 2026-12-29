package com.projectserahpisorent.launcher.utils

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import com.projectserahpisorent.launcher.activities.LauncherActivity
import com.projectserahpisorent.launcher.receivers.AdminReceiver

object KioskManager {
    fun isDeviceOwner(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isDeviceOwnerApp(context.packageName)
    }

    // Device owner + admin mode OFF = this app is Home.
    // Admin mode ON (or not device owner) = the phone's real home screen.
    fun syncHomeAlias(context: Context) {
        val isOwner = isDeviceOwner(context)
        val kioskOn = isOwner &&
                !com.projectserahpisorent.launcher.services.SessionManager.isAdminActive(context)
        val alias = ComponentName(context.packageName, "${context.packageName}.HomeAlias")

        context.packageManager.setComponentEnabledSetting(
            alias,
            if (kioskOn) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            android.content.pm.PackageManager.DONT_KILL_APP
        )

        if (!isOwner) return

        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admin = AdminReceiver.getComponentName(context)
            dpm.clearPackagePersistentPreferredActivities(admin, context.packageName)
            if (kioskOn) {
                val homeFilter = IntentFilter(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addCategory(Intent.CATEGORY_DEFAULT)
                }
                dpm.addPersistentPreferredActivity(admin, homeFilter, alias)
            } else {
                dpm.setMaximumTimeToLock(admin, 0L) // no forced screen timeout
            }
        } catch (e: Exception) {
            Log.e("KIOSK", "Failed to update Home app: ${e.message}")
        }
    }

    fun setupDeviceOwner(context: Context) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = AdminReceiver.getComponentName(context)

        syncHomeAlias(context)
        // Don't apply restrictions while admin mode is on
        if (com.projectserahpisorent.launcher.services.SessionManager.isAdminActive(context)) return

        if (dpm.isDeviceOwnerApp(context.packageName)) {
            // 1. Apply restrictions
            dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS)
            dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_FACTORY_RESET)
            dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
            dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_ADD_USER)
            dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_SAFE_BOOT)

            // 2. Whitelist for Lock Task Mode (Kiosk Mode)
            // Whitelist both package and specific activities if needed, but package is usually enough
            dpm.setLockTaskPackages(admin, arrayOf(context.packageName))

            RentalPolicies.apply(context)

            // 4. Set screen timeout (optional)
            try {
                dpm.setMaximumTimeToLock(admin, 60000L)
            } catch (e: Exception) {
                Log.e("KIOSK", "Failed to set screen timeout: ${e.message}")
            }
        }
    }
}