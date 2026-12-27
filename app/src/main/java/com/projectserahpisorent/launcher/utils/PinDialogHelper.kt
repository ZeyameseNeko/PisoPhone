package com.projectserahpisorent.launcher.utils

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.text.InputFilter
import android.view.LayoutInflater
import android.view.View
import android.view.animation.DecelerateInterpolator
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

        val containerSegment = dialogView.findViewById<FrameLayout>(R.id.container_segmented_control)
        val viewIndicator = dialogView.findViewById<View>(R.id.view_segment_indicator)
        val tvSegment4 = dialogView.findViewById<TextView>(R.id.tv_segment_4)
        val tvSegment6 = dialogView.findViewById<TextView>(R.id.tv_segment_6)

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

        val activeColor = Color.WHITE
        val inactiveColor = Color.parseColor("#455A64")

        fun updateSegmentUI(len: Int, animate: Boolean) {
            val totalWidth = containerSegment.width - containerSegment.paddingLeft - containerSegment.paddingRight
            if (totalWidth <= 0) return

            val segmentWidth = totalWidth / 2.0f
            val params = viewIndicator.layoutParams as FrameLayout.LayoutParams
            if (params.width != segmentWidth.toInt()) {
                params.width = segmentWidth.toInt()
                viewIndicator.layoutParams = params
            }

            val targetX = if (len == 6) segmentWidth else 0f

            if (animate) {
                viewIndicator.animate()
                    .translationX(targetX)
                    .setDuration(250)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            } else {
                viewIndicator.translationX = targetX
            }

            if (len == 4) {
                tvSegment4.setTextColor(activeColor)
                tvSegment6.setTextColor(inactiveColor)
            } else {
                tvSegment4.setTextColor(inactiveColor)
                tvSegment6.setTextColor(activeColor)
            }

            updateLengthFilter(len)
        }

        containerSegment.post {
            updateSegmentUI(4, animate = false)
        }

        tvSegment4.setOnClickListener {
            if (selectedLength != 4) {
                updateSegmentUI(4, animate = true)
            }
        }

        tvSegment6.setOnClickListener {
            if (selectedLength != 6) {
                updateSegmentUI(6, animate = true)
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

            if (newPin == "1234") {
                tvError.text = "1234 is too easy to guess. Use another PIN."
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