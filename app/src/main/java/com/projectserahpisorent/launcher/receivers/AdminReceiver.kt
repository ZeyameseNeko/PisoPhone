package com.projectserahpisorent.launcher.receivers

import android.app.admin.DevicePolicyManager
import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast

class AdminReceiver : DeviceAdminReceiver() {
    companion object {
        // Trigger from a flashing/provisioning tool with:
        //   adb shell am broadcast -a com.projectserahpisorent.launcher.action.RELEASE_OWNER \
        //       -n com.projectserahpisorent.launcher/.receivers.AdminReceiver
        // Lets the already-installed app voluntarily give up Device Owner, so it can be
        // uninstalled/reinstalled for testing without a factory reset. Device Owner apps are
        // the only thing allowed to call clearDeviceOwnerApp() on themselves, so this must
        // live inside the app rather than being forced from outside.
        const val ACTION_RELEASE_OWNER = "com.projectserahpisorent.launcher.action.RELEASE_OWNER"

        fun getComponentName(context: Context): ComponentName {
            return ComponentName(context.applicationContext, AdminReceiver::class.java)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_RELEASE_OWNER) {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            if (dpm.isDeviceOwnerApp(context.packageName)) {
                dpm.clearDeviceOwnerApp(context.packageName)
                Toast.makeText(context, "Device Owner released", Toast.LENGTH_SHORT).show()
            }
            return
        }
        super.onReceive(context, intent)
    }

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Toast.makeText(context, "Device Admin: Enabled", Toast.LENGTH_SHORT).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Toast.makeText(context, "Device Admin: Disabled", Toast.LENGTH_SHORT).show()
    }
}
