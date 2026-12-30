package com.projectserahpisorent.launcher.activities

import android.content.res.ColorStateList
import android.view.View
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.projectserahpisorent.launcher.R
import com.projectserahpisorent.launcher.utils.KioskManager
import com.projectserahpisorent.launcher.utils.PrefsHelper
import com.projectserahpisorent.launcher.utils.RentalPolicies

/** The admin "Controls" tab. Changes are only applied after the admin taps Save. */
class ControlsSection(private val activity: AppCompatActivity) {

    private data class State(
        val installs: Boolean, val camera: Boolean, val screenshot: Boolean,
        val sound: Boolean, val max: Int, val settings: Boolean
    )

    private val installs: SwitchCompat = activity.findViewById(R.id.switch_block_installs)
    private val camera: SwitchCompat = activity.findViewById(R.id.switch_block_camera)
    private val screenshot: SwitchCompat = activity.findViewById(R.id.switch_block_screenshot)
    private val settings: SwitchCompat = activity.findViewById(R.id.switch_block_settings)
    private val sound: SwitchCompat = activity.findViewById(R.id.switch_sound_alert)
    private val maxBar: SeekBar = activity.findViewById(R.id.seek_max_volume)
    private val saveBar: View = activity.findViewById(R.id.bar_controls_save)

    private fun saved() = State(
        PrefsHelper.isBlockInstalls(activity), PrefsHelper.isBlockCamera(activity),
        PrefsHelper.isBlockScreenshot(activity), PrefsHelper.isSoundAlertEnabled(activity),
        PrefsHelper.getMaxVolume(activity), PrefsHelper.isBlockSettings(activity)
    )

    private fun edited() = State(
        installs.isChecked, camera.isChecked, screenshot.isChecked,
        sound.isChecked, maxBar.progress, settings.isChecked
    )

    fun hasChanges() = edited() != saved()

    init {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val blue = activity.getColor(R.color.brand_primary)
        listOf(installs, camera, screenshot, sound, settings).forEach {
            it.thumbTintList = ColorStateList(states, intArrayOf(blue, 0xFF78909C.toInt()))
            it.trackTintList = ColorStateList(states, intArrayOf(0x800288D1.toInt(), 0x5578909C))
        }

        val owner = KioskManager.isDeviceOwner(activity)
        listOf(installs, camera, screenshot, settings).forEach { it.isEnabled = owner }
        activity.findViewById<TextView>(R.id.tv_controls_note).text =
            if (owner) "Blocks apply to renters. They are lifted while admin mode is on."
            else "The blocks above need Device Owner mode."

        load()

        listOf(installs, camera, screenshot, sound, settings).forEach { sw ->
            sw.setOnCheckedChangeListener { _, _ -> refresh() }
        }
        val listener = object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (!fromUser) return
                refresh()
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        }
        maxBar.setOnSeekBarChangeListener(listener)

        activity.findViewById<Button>(R.id.btn_controls_save).setOnClickListener { save() }
        activity.findViewById<Button>(R.id.btn_controls_discard).setOnClickListener { load() }
    }

    /** Shows what is currently saved, dropping any edits. */
    private fun load() {
        val s = saved()
        installs.isChecked = s.installs
        camera.isChecked = s.camera
        screenshot.isChecked = s.screenshot
        sound.isChecked = s.sound
        maxBar.progress = s.max
        settings.isChecked = s.settings
        refresh()
    }

    private fun save() {
        val s = edited()
        PrefsHelper.setBlockInstalls(activity, s.installs)
        PrefsHelper.setBlockCamera(activity, s.camera)
        PrefsHelper.setBlockScreenshot(activity, s.screenshot)
        PrefsHelper.setSoundAlertEnabled(activity, s.sound)
        PrefsHelper.setMaxVolume(activity, s.max)
        PrefsHelper.setBlockSettings(activity, s.settings)
        RentalPolicies.apply(activity)
        refresh()
        Toast.makeText(activity, "Controls saved", Toast.LENGTH_SHORT).show()
    }

    /** Runs [action] right away, or asks first when there are unsaved changes. */
    fun confirmLeave(action: () -> Unit) {
        if (!hasChanges()) return action()
        val view = activity.layoutInflater.inflate(R.layout.dialog_apply_changes, null)
        view.findViewById<TextView>(R.id.tv_change_list).text = describeChanges()
        val dialog = AlertDialog.Builder(activity).setView(view).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        view.findViewById<Button>(R.id.btn_apply).setOnClickListener { dialog.dismiss(); save(); action() }
        view.findViewById<Button>(R.id.btn_discard).setOnClickListener { dialog.dismiss(); load(); action() }
        view.findViewById<Button>(R.id.btn_keep).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun describeChanges(): String {
        val old = saved()
        val new = edited()
        fun on(v: Boolean) = if (v) "ON" else "OFF"
        return listOfNotNull(
            "Block install/uninstall: ${on(new.installs)}".takeIf { old.installs != new.installs },
            "Block camera: ${on(new.camera)}".takeIf { old.camera != new.camera },
            "Block screenshots: ${on(new.screenshot)}".takeIf { old.screenshot != new.screenshot },
            "Block Settings and Wi-Fi: ${on(new.settings)}".takeIf { old.settings != new.settings },
            "Sound alert: ${on(new.sound)}".takeIf { old.sound != new.sound },
            "Volume limit: ${old.max}% → ${new.max}%".takeIf { old.max != new.max }
        ).joinToString("\n")
    }

    private fun refresh() {
        // Each switch says in words what its current position does
        fun show(sw: SwitchCompat, statusId: Int, onText: String, offText: String) {
            val status: TextView = activity.findViewById(statusId)
            status.text = if (sw.isChecked) "ON • $onText" else "OFF • $offText"
            status.setTextColor(activity.getColor(if (sw.isChecked) R.color.brand_primary else R.color.text_tertiary))
        }
        show(installs, R.id.tv_status_installs, "Renters cannot add or remove apps", "Renters can add or remove apps")
        show(camera, R.id.tv_status_camera, "No app can use the camera", "Apps can use the camera")
        show(screenshot, R.id.tv_status_screenshot, "Screen capture is blocked", "Screen capture is allowed")
        show(settings, R.id.tv_status_settings, "Renters cannot open Settings or change Wi-Fi", "Renters can open Settings and change Wi-Fi")
        show(sound, R.id.tv_status_sound, "Beeps when time is almost up", "No warning sound")
        activity.findViewById<TextView>(R.id.tv_max_volume).text = "${maxBar.progress}%"
        val changed = hasChanges()
        listOf(R.id.btn_controls_save, R.id.btn_controls_discard).forEach {
            val button = saveBar.findViewById<Button>(it)
            button.isEnabled = changed
            button.alpha = if (changed) 1f else 0.4f
        }
        val count = describeChanges().lines().count { it.isNotEmpty() }
        activity.findViewById<TextView>(R.id.tv_change_count).text =
            if (count == 0) "No changes yet" else "$count ${if (count == 1) "setting" else "settings"} changed, not applied yet"
    }
}
