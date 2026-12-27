package com.projectserahpisorent.launcher.receivers

import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Unprotected (no BIND_DEVICE_ADMIN) receiver used only so a provisioning/flashing tool on a
 * USB-connected PC can tell this app to voluntarily release Device Owner during development,
 * without needing a factory reset each time.
 *
 * AdminReceiver itself can't be targeted this way: it's protected by
 * android:permission="android.permission.BIND_DEVICE_ADMIN", a signature-level permission the
 * adb shell user does not hold, so broadcasts sent via `adb shell am broadcast` are silently
 * dropped before they ever reach it (`am broadcast` still prints "Broadcast completed" even
 * when delivery was blocked this way).
 *
 * Trigger from the flashing tool with:
 *   adb shell am broadcast -a com.projectserahpisorent.launcher.action.RELEASE_OWNER \
 *       -n com.projectserahpisorent.launcher/.receivers.DebugOwnerReceiver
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
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RELEASE_OWNER) return

        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (dpm.isDeviceOwnerApp(context.packageName)) {
            dpm.clearDeviceOwnerApp(context.packageName)
            Toast.makeText(context, "Device Owner released", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Not currently Device Owner", Toast.LENGTH_SHORT).show()
        }
    }
}