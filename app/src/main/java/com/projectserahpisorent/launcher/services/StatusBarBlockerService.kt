package com.projectserahpisorent.launcher.services

import android.app.Service
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.os.Build
import android.util.Log
import android.content.BroadcastReceiver
import android.content.Context

class StatusBarBlockerService : Service() {

    private var overlayView: View? = null
    private var windowManager: WindowManager? = null
    private val TAG = "StatusBarBlocker"

    override fun onBind(intent: Intent?): IBinder? = null

    private var adminUiOpen = false
    private var portalOpen = false

    private val controlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                "com.projectserahpisorent.UNLOCK" -> {
                    Log.d(TAG, "UNLOCK received — removing overlay")
                    adminUiOpen = false
                    portalOpen = false
                    removeOverlay()
                    // Do NOT stopSelf() here, we need the service to keep polling
                    // and protect the status bar when other apps are launched.
                }
                "com.projectserahpisorent.LOCKDOWN" -> {
                    Log.d(TAG, "LOCKDOWN received — applying overlay if allowed")
                    if (!SessionManager.isAdminActive(applicationContext) && !adminUiOpen && !portalOpen) {
                        blockStatusBar()
                    }
                }
                "com.projectserahpisorent.FORCE_LOCKDOWN" -> {
                    Log.d(TAG, "FORCE_LOCKDOWN received — forcing overlay")
                    try { blockStatusBar() } catch (e: Exception) { Log.e(TAG, "force lock failed: ${e.message}") }
                }
                "com.projectserahpisorent.ADMIN_UI_OPEN" -> {
                    adminUiOpen = true
                    removeOverlay()
                }
                "com.projectserahpisorent.ADMIN_UI_CLOSED" -> {
                    adminUiOpen = false
                    if (!SessionManager.isAdminActive(applicationContext) && !portalOpen) blockStatusBar()
                }
                "com.projectserahpisorent.PORTAL_OPEN" -> {
                    portalOpen = true
                    removeOverlay()
                }
                "com.projectserahpisorent.PORTAL_CLOSED" -> {
                    portalOpen = false
                    if (!SessionManager.isAdminActive(applicationContext) && !adminUiOpen) blockStatusBar()
                }
                    SessionManager.ACTION_SESSION_STARTED, SessionManager.ACTION_SESSION_UPDATED -> {
                        // If an admin session is active, ensure overlays are removed immediately
                        if (SessionManager.isAdminActive(applicationContext)) {
                            Log.d(TAG, "Session started/updated and admin active — removing overlay")
                            removeOverlay()
                            try { stopSelf() } catch (e: Exception) { }
                        }
                    }
                    SessionManager.ACTION_SESSION_ENDED -> {
                        // Session ended: if not admin, try to apply overlay
                        if (!SessionManager.isAdminActive(applicationContext) && !adminUiOpen && !portalOpen) {
                            Log.d(TAG, "Session ended — reapplying overlay")
                            blockStatusBar()
                        }
                    }
            }
        }
    }

    private val handler: android.os.Handler = android.os.Handler(android.os.Looper.getMainLooper())
    private lateinit var recheckRunnable: Runnable

    private fun getForegroundApp(): String? {
        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val procs = am.runningAppProcesses ?: return null
            // Prefer processes reported as foreground
            for (proc in procs) {
                if (proc.importance == android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) {
                    if (!proc.pkgList.isNullOrEmpty()) return proc.pkgList[0]
                }
            }
        } catch (e: Exception) { /* ignore and fallback */ }

        // Fallback to usage stats (may require permission)
        return try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
            val time = System.currentTimeMillis()
            val stats = usm.queryUsageStats(android.app.usage.UsageStatsManager.INTERVAL_DAILY, time - 1000 * 10, time)
            if (stats != null && stats.isNotEmpty()) {
                val sorted = stats.sortedByDescending { it.lastTimeUsed }
                sorted[0].packageName
            } else null
        } catch (e: Exception) { null }
    }

    override fun onCreate() {
        super.onCreate()
        // Initialize recheckRunnable here to avoid recursive type-checking during property initialization
        recheckRunnable = Runnable {
            try {
                if (SessionManager.isAdminActive(applicationContext)) {
                    removeOverlay()
                    try { stopSelf() } catch (e: Exception) {}
                    return@Runnable
                }

                val fg = getForegroundApp() ?: ""
                if (fg == packageName) {
                    // Our app is foreground: ensure overlay removed and keep polling until backgrounded
                    removeOverlay()
                    handler.postDelayed(recheckRunnable, 100) // Extremely fast recheck for home screen
                } else if (fg == "com.android.settings" || 
                           fg.contains("qrcode", ignoreCase = true) || 
                           fg.contains("provisioning", ignoreCase = true)) {
                    // Block settings and WiFi QR scanning activities if not admin
                    Log.d(TAG, "Sensitive activity detected ($fg) — kicking to Home")
                    val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_HOME)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    startActivity(homeIntent)
                    handler.postDelayed(recheckRunnable, 300)
                } else {
                    // If overlay is missing, add it; otherwise leave it
                    if (overlayView == null) blockStatusBar()
                    handler.postDelayed(recheckRunnable, 300) // Fast recheck when in apps
                }
            } catch (e: Exception) { handler.postDelayed(recheckRunnable, 500) }
        }
        // Register controlReceiver for lockdown/unlock/admin/portal events
            try {
            val filter = IntentFilter().apply {
                addAction("com.projectserahpisorent.UNLOCK")
                addAction("com.projectserahpisorent.LOCKDOWN")
                addAction("com.projectserahpisorent.ADMIN_UI_OPEN")
                addAction("com.projectserahpisorent.ADMIN_UI_CLOSED")
                addAction("com.projectserahpisorent.PORTAL_OPEN")
                addAction("com.projectserahpisorent.PORTAL_CLOSED")
                addAction(SessionManager.ACTION_SESSION_STARTED)
                addAction(SessionManager.ACTION_SESSION_ENDED)
                addAction(SessionManager.ACTION_SESSION_UPDATED)
            }
            registerReceiver(controlReceiver, filter)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register control receiver: ${e.message}")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // If admin mode is active, don't show the overlay — ensure cleanup and stop
        try {
            if (SessionManager.isAdminActive(applicationContext)) {
                Log.d(TAG, "Admin active — ensure overlay removed and stop service")
                removeOverlay()
                stopSelf()
                return START_NOT_STICKY
            }
        } catch (e: Exception) {
            Log.e(TAG, "onStartCommand check failed: ${e.message}")
        }

        // If our app is currently foreground, ensure any existing overlay is removed and poll until it backgrounds
        try {
            val fg = getForegroundApp()
            if (fg == packageName) {
                Log.d(TAG, "Our app is foreground — ensure overlay removed and postpone adding until it backgrounds")
                removeOverlay()
                handler.postDelayed(recheckRunnable, 1500)
                return START_STICKY
            }
        } catch (e: Exception) { }

        // Only add the overlay here (after admin & foreground checks) to avoid transient blocking
        try {
            blockStatusBar()
        } catch (e: Exception) {
            Log.e(TAG, "blockStatusBar failed: ${e.message}")
        }

        return START_STICKY
    }

    private fun blockStatusBar() {
        // Device Owner already disables notification shade via setStatusBarDisabled(true).
        // When not Device Owner, app runs as a normal app and does not block status bar pull-down.
        removeOverlay()
        stopSelf()
    }

    private fun getStatusBarHeight(): Int {
        val resourceId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resourceId > 0) resources.getDimensionPixelSize(resourceId) else 60
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(controlReceiver) } catch (e: Exception) {}
        try { handler.removeCallbacks(recheckRunnable) } catch (e: Exception) {}
        removeOverlay()
    }

    private fun removeOverlay() {
        try {
            if (overlayView != null && windowManager != null) {
                windowManager!!.removeView(overlayView)
                Log.d(TAG, "Overlay view removed successfully")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to remove overlay: ${e.message}")
        }
        overlayView = null
        windowManager = null
    }
}
