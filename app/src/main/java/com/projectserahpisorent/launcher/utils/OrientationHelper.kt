package com.projectserahpisorent.launcher.utils

import android.app.Activity
import android.content.pm.ActivityInfo

/**
 * Call this once in each Activity's onCreate(), BEFORE setContentView(), instead of hardcoding
 * android:screenOrientation="portrait" in the manifest.
 *
 * Rental phones (Redmi/OPPO/Infinix etc.) have a small smallest-width and should stay locked to
 * portrait — that's intentional for the kiosk/vending use case, so a customer can't rotate the
 * phone and break the layout.
 *
 * Tablets (smallestScreenWidthDp >= 600, Google's own breakpoint for "tablet") are left
 * unlocked so the admin panel can rotate to landscape and use the alternate layout-land/
 * layout-sw600dp-land resources.
 *
 * Usage:
 *   override fun onCreate(savedInstanceState: Bundle?) {
 *       super.onCreate(savedInstanceState)
 *       OrientationHelper.applyAdaptiveOrientation(this)
 *       setContentView(R.layout.activity_admin)
 *       ...
 *   }
 *
 * Also remove android:screenOrientation="portrait" from that activity's <activity> tag in
 * AndroidManifest.xml (or leave it off entirely — "unspecified" is the default), otherwise the
 * manifest value wins and this call has no effect.
 */
object OrientationHelper {
    private const val TABLET_BREAKPOINT_DP = 600

    fun applyAdaptiveOrientation(activity: Activity) {
        val smallestWidthDp = activity.resources.configuration.smallestScreenWidthDp
        activity.requestedOrientation = if (smallestWidthDp >= TABLET_BREAKPOINT_DP) {
            ActivityInfo.SCREEN_ORIENTATION_USER // tablet: follow whichever way it's held/rotation-locked
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT // phone: stay locked, kiosk behavior unchanged
        }
    }
}