package com.projectserahpisorent.launcher.utils

import android.app.AlertDialog
import android.content.Context
import android.text.InputFilter
import android.view.LayoutInflater
import android.view.View
import android.widget.*
import com.projectserahpisorent.launcher.R

object PinDialogHelper {

    fun showSetupPinDialog(
        context: Context,
        isChange: Boolean = false,
        onSuccess: (newPin: String) -> Unit
    ) {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_setup_pin, null)

        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_setup_pin_title)
        val tvDesc = dialogView.findViewById<TextView>(R.id.tv_setup_pin_desc)
        val tvLabelCurrent = dialogView.findViewById<TextView>(R.id.tv_label_current_pin)
        val etCurrentPin = dialogView.findViewById<EditText>(R.id.et_current_pin)
        val rgPinLength = dialogView.findViewById<RadioGroup>(R.id.rg_pin_length)
        val etNewPin = dialogView.findViewById<EditText>(R.id.et_new_pin)
        val etConfirmPin = dialogView.findViewById<EditText>(R.id.et_confirm_pin)
        val tvError = dialogView.findViewById<TextView>(R.id.tv_pin_error)
        val btnCancel = dialogView.findViewById<Button>(R.id.btn_setup_cancel)
        val btnSave = dialogView.findViewById<Button>(R.id.btn_setup_save)

        if (isChange) {
            tvTitle.text = "Change Admin PIN"
            tvDesc.text = "Enter current PIN and choose your new 4 or 6-digit PIN"
            tvLabelCurrent.visibility = View.VISIBLE
            etCurrentPin.visibility = View.VISIBLE
        } else {
            tvTitle.text = "Set Admin PIN"
            tvDesc.text = "Create a 4-digit or 6-digit PIN to secure Admin Settings"
            tvLabelCurrent.visibility = View.GONE
            etCurrentPin.visibility = View.GONE
        }

        var selectedLength = 4

        fun updateLengthFilter(len: Int) {
            selectedLength = len
            val filters = arrayOf<InputFilter>(InputFilter.LengthFilter(len))
            etNewPin.filters = filters
            etConfirmPin.filters = filters

            etNewPin.hint = if (len == 4) "••••" else "••••••"
            etConfirmPin.hint = if (len == 4) "••••" else "••••••"

            if (etNewPin.text.length > len) etNewPin.setText(etNewPin.text.substring(0, len))
            if (etConfirmPin.text.length > len) etConfirmPin.setText(etConfirmPin.text.substring(0, len))
        }

        updateLengthFilter(4)

        rgPinLength.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == R.id.rb_pin_4) {
                updateLengthFilter(4)
            } else {
                updateLengthFilter(6)
            }
        }

        val dialog = AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
            .setView(dialogView)
            .setCancelable(false)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            tvError.visibility = View.GONE

            if (isChange) {
                val currentEntered = etCurrentPin.text.toString().trim()
                val actualPin = PrefsHelper.getAdminPin(context)
                if (actualPin == null || currentEntered != actualPin) {
                    tvError.text = "Current PIN is incorrect"
                    tvError.visibility = View.VISIBLE
                    return@setOnClickListener
                }
            }

            val newPin = etNewPin.text.toString().trim()
            val confirmPin = etConfirmPin.text.toString().trim()

            if (newPin.length != selectedLength) {
                tvError.text = "New PIN must be exactly $selectedLength digits"
                tvError.visibility = View.VISIBLE
                return@setOnClickListener
            }

            if (newPin != confirmPin) {
                tvError.text = "PINs do not match"
                tvError.visibility = View.VISIBLE
                return@setOnClickListener
            }

            PrefsHelper.setAdminPin(context, newPin)
            Toast.makeText(context, if (isChange) "Admin PIN updated!" else "Admin PIN created!", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
            onSuccess(newPin)
        }

        dialog.show()
    }
}
