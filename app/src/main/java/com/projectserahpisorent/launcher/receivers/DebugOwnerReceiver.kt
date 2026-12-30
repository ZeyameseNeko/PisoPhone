package com.projectserahpisorent.launcher.receivers

import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.projectserahpisorent.launcher.utils.LockdownHelper

/**
 * Unprotected (no BIND_DEVICE_ADMIN) receiver used only so a provisioning/flashing tool on a
 * USB-connected PC can tell this app to voluntarily release Device Owner during development,
 * without needing a factory reset each time.
 *
 * AdminReceiver itself can't be targeted this way: it's protected by
 * android:permission="android.permission.BIND_DEVICE_ADMIN", a signature-level permission the
 * adb shell user does not hold, so broadcasts sent via `adb shell am broadcast` are silently
 * dropped before they ever reach it.
 *
 * Trigger from the flashing tool with:
 *   adb shell am broadcast -a com.projectserahpisorent.launcher.action.RELEASE_OWNER \
 *       -n com.projectserahpisorent.launcher/.receivers.DebugOwnerReceiver
 *
 * IMPORTANT ORDER OF OPERATIONS: KioskManager.setupDeviceOwner() calls
 * dpm.addPersistentPreferredActivity(...) to lock this app in as the Home launcher. That
 * preference lives in PackageManager, separately from Device Owner status, and is NOT cleared
 * just by calling clearDeviceOwnerApp(). If you clear Device Owner first, you lose the privilege
 * needed to undo the persistent-Home setting, and the app will keep reopening as if it were
 * still the locked kiosk Home app even though Device Owner is gone. So we must:
 *   1. Clear the persistent preferred (Home) activity FIRST, while still Device Owner.
 *   2. Undo lockdown restrictions / lock task / status bar via LockdownHelper.removeLockdown().
 *   3. Only THEN call clearDeviceOwnerApp().
 *
 * NOTE: Because this receiver has no permission requirement, anyone with adb/USB-debugging
 * access to a provisioned device can use it to kick the app off Device Owner. That's fine for
 * your own dev/test phones, but before shipping a build to a kiosk in the field you likely want
 * to gate this behind BuildConfig.DEBUG (or remove it from release builds entirely) so a
 * customer or thief with a USB cable can't bypass your kiosk lock the same way you just did.
 */
class DebugOwnerReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_RELEASE_OWNER = "com.projectserahpisorent.launcher.action.RELEASE_OWNER"
        private const val TAG = "DebugOwnerReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RELEASE_OWNER) return

        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = AdminReceiver.getComponentName(context)

        if (!dpm.isDeviceOwnerApp(context.packageName)) {
            Toast.makeText(context, "Not currently Device Owner", Toast.LENGTH_SHORT).show()
            return
        }

        // 1. Release the persistent Home-launcher lock first, while we still have the privilege.
        try {
            dpm.clearPackagePersistentPreferredActivities(admin, context.packageName)
            Log.d(TAG, "Cleared persistent preferred (Home) activity for ${context.packageName}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear persistent preferred activity: ${e.message}")
        }

        // 2. Undo restrictions / lock task / status bar lockdown (still while Device Owner).
        try {
            LockdownHelper.removeLockdown(context)
        } catch (e: Exception) {
            Log.e(TAG, "removeLockdown failed: ${e.message}")
        }

        // Lift the owner's app and camera blocks, or they could stay stuck on.
        try {
            dpm.clearUserRestriction(admin, android.os.UserManager.DISALLOW_INSTALL_APPS)
            dpm.clearUserRestriction(admin, android.os.UserManager.DISALLOW_UNINSTALL_APPS)
            dpm.setCameraDisabled(admin, false)
            dpm.setScreenCaptureDisabled(admin, false)
            com.projectserahpisorent.launcher.utils.RentalPolicies.setSettingsBlocked(context, false)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to lift app/camera blocks: ${e.message}")
        }

        // 3. Finally, give up Device Owner itself.
        dpm.clearDeviceOwnerApp(context.packageName)
        com.projectserahpisorent.launcher.utils.KioskManager.syncHomeAlias(context)
        Toast.makeText(context, "Device Owner: Disabled", Toast.LENGTH_LONG).show()
    }
}