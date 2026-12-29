package com.projectserahpisorent.launcher.utils

import android.app.Activity
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** Lets the background fill the camera area while keeping text and buttons clear of the camera. */
object ScreenEdges {
    fun avoidCamera(activity: Activity) {
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        // Keep the padding the layout already has and add the camera space to it
        val left = root.paddingLeft
        val top = root.paddingTop
        val right = root.paddingRight
        val bottom = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val camera = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            view.setPadding(left + camera.left, top + camera.top, right + camera.right, bottom + camera.bottom)
            insets
        }
    }
}
