package com.projectserahpisorent.launcher.utils

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import com.projectserahpisorent.launcher.receivers.AdminReceiver
import com.projectserahpisorent.launcher.services.SessionManager
import kotlin.math.floor

object DeviceControls {

    private fun audio(c: Context) = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** Allowed volume steps for a stream, from silent up to the admin's limit. */
    fun volumeSteps(c: Context, stream: Int = AudioManager.STREAM_MUSIC): IntRange {
        val top = audio(c).getStreamMaxVolume(stream)
        return 0..floor(top * PrefsHelper.getMaxVolume(c) / 100.0).toInt()
    }

    fun getVolume(c: Context) = audio(c).getStreamVolume(AudioManager.STREAM_MUSIC)

    fun setVolume(c: Context, step: Int) {
        val range = volumeSteps(c)
        try {
            audio(c).setStreamVolume(AudioManager.STREAM_MUSIC, step.coerceIn(range.first, range.last), 0)
        } catch (e: SecurityException) { }
    }

    /**
     * Pushes volume back under the limit (media, ring, notification).
     * The alarm stream (timer beeps) is left alone.
     */
    fun enforceVolume(c: Context) {
        if (SessionManager.isAdminActive(c)) return
        val am = audio(c)
        listOf(AudioManager.STREAM_MUSIC, AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION).forEach { s ->
            val limit = volumeSteps(c, s).last
            if (am.getStreamVolume(s) > limit) {
                try { am.setStreamVolume(s, limit, 0) } catch (e: SecurityException) { }
            }
        }
    }

    fun getBrightness(c: Context): Int =
        Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)

    /** Returns false if Android does not let us change the system brightness. */
    fun setBrightness(c: Context, value: Int): Boolean {
        val v = value.coerceIn(10, 255)
        val manual = Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        return try {
            val dpm = c.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && dpm.isDeviceOwnerApp(c.packageName)) {
                val admin = AdminReceiver.getComponentName(c)
                dpm.setSystemSetting(admin, Settings.System.SCREEN_BRIGHTNESS_MODE, manual.toString())
                dpm.setSystemSetting(admin, Settings.System.SCREEN_BRIGHTNESS, v.toString())
                true
            } else if (Settings.System.canWrite(c)) {
                Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, manual)
                Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v)
            } else false
        } catch (e: Exception) {
            false
        }
    }
}
