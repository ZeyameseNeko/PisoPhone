package com.projectserahpisorent.launcher.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.projectserahpisorent.launcher.activities.LockScreenActivity
import com.projectserahpisorent.launcher.services.SessionManager
import com.projectserahpisorent.launcher.utils.KioskManager
import com.projectserahpisorent.launcher.utils.LockdownHelper

/** Puts the kiosk restrictions back after a restart, unless admin mode is on. */
class BootReceiver : BroadcastReceiver() {
    private val bootActions = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        "android.intent.action.QUICKBOOT_POWERON",
        "android.intent.action.REBOOT"
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in bootActions) return
        if (!KioskManager.isDeviceOwner(context)) {
            Log.w("BOOT", "Not Device Owner, cannot lock the phone")
            return
        }
        if (SessionManager.isAdminActive(context)) return

        try {
            KioskManager.setupDeviceOwner(context)
            LockdownHelper.applyLockdown(context)
        } catch (e: Exception) {
            Log.e("BOOT", "Lockdown failed: ${e.message}")
        }

        // The lock screen moves on to the Launcher by itself if there is still time
        context.startActivity(Intent(context, LockScreenActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
