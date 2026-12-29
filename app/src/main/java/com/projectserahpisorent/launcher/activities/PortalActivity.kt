package com.projectserahpisorent.launcher.activities

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.addCallback
import com.projectserahpisorent.launcher.R
import com.projectserahpisorent.launcher.services.RouterSync
import com.projectserahpisorent.launcher.utils.CoinSession
import com.projectserahpisorent.launcher.services.SessionManager
import com.projectserahpisorent.launcher.utils.PrefsHelper
import com.projectserahpisorent.launcher.utils.OrientationHelper

class PortalActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var btnClose: Button

    private val coins = CoinSession()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    // While the Insert Coin popup is visible: COIN|peso|seconds. Otherwise the dashboard timer.
    private val SCRAPER_JS = """
        (function() {
            var t = document.body ? document.body.innerText : '';
            var coin = t.match(/(\d+(?:\.\d+)?)\s*Inserted\s+Coin/i);
            if (coin) {
                var d = t.match(/Duration\s*:\s*(\d{1,3}):(\d{2}):(\d{2})/);
                var secs = d ? (+d[1]) * 3600 + (+d[2]) * 60 + (+d[3]) : 0;
                return 'COIN|' + Math.round(parseFloat(coin[1])) + '|' + secs;
            }
            var time = t.match(/(\d{1,3}):(\d{2}):(\d{2})\s*Current\s+Duration/i);
            if (time) return 'TIME|' + ((+time[1]) * 3600 + (+time[2]) * 60 + (+time[3]));
            return 'NONE';
        })();
    """.trimIndent()

    private val scraperTask = object : Runnable {
        override fun run() {
            if (isExiting || isFinishing) return
            webView.evaluateJavascript(SCRAPER_JS) { result ->
                if (!isExiting && !isFinishing) handleScraperOutput(result.trim('"'))
            }
            handler.postDelayed(this, 1000)
        }
    }

    private fun handleScraperOutput(output: String) {
        val parts = output.split("|")
        if (parts[0] == "COIN" && parts.size == 3) {
            coins.onPopup(parts[1].toIntOrNull() ?: 0, parts[2].toLongOrNull() ?: 0L)
            return
        }
        val sale = coins.onPopupGone()
        if (sale != null) {
            commit(sale)
            return
        }
        // Don't trust the dashboard timer while coins are still waiting to be committed
        val seconds = parts.getOrNull(1)?.toLongOrNull() ?: return
        if (parts[0] != "TIME" || seconds <= 0 || coins.peso > 0) return
        if (SessionManager.isActive(this)) SessionManager.updateRemaining(this, seconds)
        else SessionManager.startSession(this, seconds, 0)
    }

    /** One popup = one log entry, with the total amount and time. */
    private fun commit(sale: CoinSession.Sale) {
        val seconds = if (sale.seconds > 0) sale.seconds
                      else PrefsHelper.calculateSecondsFromPeso(this, sale.peso)
        Log.d("PORTAL", "Sale: ₱${sale.peso} for ${seconds}s")
        SessionManager.startSession(this, seconds, sale.peso)
    }

    // ─── Lifecycle ────────────────────────────────────────────────────────────
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        OrientationHelper.applyAdaptiveOrientation(this)
        setContentView(R.layout.activity_portal)
        com.projectserahpisorent.launcher.utils.ScreenEdges.avoidCamera(this)

        RouterSync.portalOpen = true
        webView = findViewById(R.id.webview_portal)
        btnClose = findViewById(R.id.btn_close_portal)
        btnClose.setOnClickListener { handleExit() }

        onBackPressedDispatcher.addCallback(this) {
            if (webView.canGoBack()) webView.goBack()
            else handleExit()
        }

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?, request: WebResourceRequest?
            ): Boolean = false

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (isExiting || isFinishing) return
                handler.removeCallbacks(scraperTask)
                handler.post(scraperTask)
            }
        }

        val ip = PrefsHelper.getRouterIp(this)
        webView.loadUrl("http://$ip")
        try { sendBroadcast(Intent("com.projectserahpisorent.PORTAL_OPEN")) } catch (e: Exception) { }
    }

    private var isExiting = false

    // ─── Close / Back handler ─────────────────────────────────────────────────
    private fun handleExit() {
        if (isExiting) return
        
        val currentUrl = webView.url ?: ""
        val onSubPage = currentUrl.contains("page=") &&
                !currentUrl.endsWith("page=dashboard", ignoreCase = true)

        if (onSubPage) {
            Log.d("PORTAL", "On subpage, returning to dashboard")
            webView.loadUrl("http://${PrefsHelper.getRouterIp(this)}")
            return
        }

        isExiting = true
        Log.d("PORTAL", "Starting exit sequence...")

        handler.removeCallbacks(scraperTask)

        // Read the popup one last time so a late coin is not lost, then commit
        webView.evaluateJavascript(SCRAPER_JS) { result ->
            val parts = result.trim('"').split("|")
            if (parts[0] == "COIN" && parts.size == 3) {
                coins.onPopup(parts[1].toIntOrNull() ?: 0, parts[2].toLongOrNull() ?: 0L)
            }
            coins.finish()?.let { commit(it) }

            val seconds = if (parts[0] == "TIME") parts.getOrNull(1)?.toLongOrNull() ?: 0L else 0L
            if (seconds > 0 && !SessionManager.isActive(this)) {
                SessionManager.startSession(this, seconds, 0)
            }

            if (SessionManager.isActive(this) || SessionManager.isAdminActive(this)) {
                unlockAndFinish()
            } else {
                startActivity(Intent(this, LockScreenActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
                finish()
            }
        }
    }

    private fun unlockAndFinish() {
        Log.d("PORTAL", "unlockAndFinish: Stopping scraper and going Home")
        isExiting = true
        handler.removeCallbacks(scraperTask)
        
        try {
            webView.stopLoading()
            webView.loadUrl("about:blank")
        } catch (e: Exception) { }

        SessionManager.resumeIfNeeded(this)

        // The most reliable way to go to the Home screen in Kiosk mode
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        
        try {
            startActivity(homeIntent)
        } catch (e: Exception) {
            Log.e("PORTAL", "Failed to start Home intent: ${e.message}")
            // Fallback to explicit start
            startActivity(Intent(this, LauncherActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            })
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try { stopLockTask() } catch (e: Exception) { }
            finishAndRemoveTask()
        } else {
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        Log.d("PORTAL", "onResume: isExiting=$isExiting")
        if (isExiting) {
             Log.w("PORTAL", "Resumed while exiting! Re-triggering finish.")
             finish()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(scraperTask)
        // If Android or another screen closes the portal, keep the coins already counted
        coins.finish()?.let { commit(it) }
        RouterSync.portalOpen = false
        try { sendBroadcast(Intent("com.projectserahpisorent.PORTAL_CLOSED")) } catch (e: Exception) { }
        super.onDestroy()
    }
}