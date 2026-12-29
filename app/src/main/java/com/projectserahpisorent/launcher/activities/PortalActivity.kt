package com.projectserahpisorent.launcher.activities

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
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

    // One reading of the portal page: coin popup, dashboard timer and unconverted peso balance.
    private val SCRAPER_JS = """
        (function() {
            var t = document.body ? document.body.innerText : '';
            function secs(m) { return m ? (+m[1]) * 3600 + (+m[2]) * 60 + (+m[3]) : -1; }
            var coin = t.match(/(\d+(?:\.\d+)?)\s*Inserted\s+Coin/i);
            var added = secs(t.match(/Duration\s*:\s*(\d{1,3}):(\d{2}):(\d{2})/));
            var time = secs(t.match(/(\d{1,3}):(\d{2}):(\d{2})\s*Current\s+Duration/i));
            var bal = t.match(/([\d,]+\.\d{2})\s*Points\s*:/i);
            var st = t.match(/Status\s*:\s*([A-Za-z]+)/i);
            return [coin ? Math.round(parseFloat(coin[1])) : -1, added, time,
                    bal ? Math.ceil(parseFloat(bal[1].replace(/,/g, ''))) : 0,
                    st ? st[1] : ''].join('|');
        })();
    """.trimIndent()

    private data class Page(
        val popupPeso: Int, val popupSeconds: Long, val timeSeconds: Long,
        val balance: Int, val paused: Boolean
    ) {
        val popupOpen get() = popupPeso >= 0
        /** The router shows time and no money is still waiting to be converted. */
        val confirmed get() = !popupOpen && timeSeconds > 0 && balance == 0
    }

    private fun parse(result: String): Page {
        val p = result.trim('"').split("|")
        if (p.size != 5) return Page(-1, -1, -1, 0, false)
        return Page(
            p[0].toIntOrNull() ?: -1, p[1].toLongOrNull() ?: -1L, p[2].toLongOrNull() ?: -1L,
            p[3].toIntOrNull() ?: 0, p[4].startsWith("Pause", ignoreCase = true)
        )
    }

    private val scraperTask = object : Runnable {
        override fun run() {
            if (isExiting || isFinishing) return
            webView.evaluateJavascript(SCRAPER_JS) { result ->
                if (!isExiting && !isFinishing) handlePage(parse(result))
            }
            handler.postDelayed(this, 1000)
        }
    }

    /** Coins are only remembered here. Time is granted only when the router shows it. */
    private fun handlePage(page: Page) {
        if (page.popupOpen) {
            coins.onPopup(page.popupPeso, page.popupSeconds.coerceAtLeast(0))
            return
        }
        if (page.timeSeconds <= 0) return
        applyRouterTime(page)
        if (page.confirmed) coins.onPopupGone()?.let { log(it) }
    }

    private fun applyRouterTime(page: Page) {
        if (!SessionManager.isActive(this)) SessionManager.startSession(this, page.timeSeconds, 0)
        SessionManager.syncFromRouter(this, page.timeSeconds, page.paused)
    }

    /** One popup = one log entry, written after the router has converted the coins. */
    private fun log(sale: CoinSession.Sale) {
        val seconds = if (sale.seconds > 0) sale.seconds
                      else PrefsHelper.calculateSecondsFromPeso(this, sale.peso)
        Log.d("PORTAL", "Sale: ₱${sale.peso} for ${seconds}s")
        SessionManager.logTransaction(this, sale.peso, (seconds / 60).toInt())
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
    private var isChecking = false
    private var notice: AlertDialog? = null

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

        if (isChecking) return
        isChecking = true

        webView.evaluateJavascript(SCRAPER_JS) { result ->
            isChecking = false
            if (isExiting || isFinishing) return@evaluateJavascript
            val page = parse(result)
            if (page.popupOpen) coins.onPopup(page.popupPeso, page.popupSeconds.coerceAtLeast(0))

            // Money is in the portal but the router has not turned it into time yet
            val coinsInPopup = page.popupPeso > 0
            val unconverted = page.balance > 0 && page.timeSeconds <= 0
            if (coinsInPopup || unconverted) {
                showConnectNotice(coinsInPopup, if (coinsInPopup) page.popupPeso else page.balance)
                return@evaluateJavascript
            }

            isExiting = true
            handler.removeCallbacks(scraperTask)
            if (page.timeSeconds > 0) applyRouterTime(page)
            if (page.confirmed) coins.finish()?.let { log(it) }
            leavePortal()
        }
    }

    private fun showConnectNotice(popupOpen: Boolean, peso: Int) {
        if (notice?.isShowing == true) return
        val view = layoutInflater.inflate(R.layout.dialog_portal_notice, null)
        val steps = if (popupOpen) "1. Tap Done on the coin window.\n2. Tap Connect (or Extend)."
                    else "Tap the Connect (or Extend) button on the portal."
        view.findViewById<TextView>(R.id.tv_notice_message).text =
            "Your ₱$peso is not time yet.\n$steps"
        val dialog = AlertDialog.Builder(this).setView(view).setCancelable(false).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        view.findViewById<Button>(R.id.btn_notice_ok).setOnClickListener { dialog.dismiss() }
        notice = dialog
        dialog.show()
    }

    private fun leavePortal() {
        if (SessionManager.isAdminActive(this)) {
            finish()
            return
        }
        // One direct screen change. Kiosk (lock task) mode stays on.
        val next = if (SessionManager.isActive(this)) {
            SessionManager.resumeIfNeeded(this)
            LauncherActivity::class.java
        } else {
            LockScreenActivity::class.java
        }
        startActivity(Intent(this, next).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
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
        notice?.dismiss()
        RouterSync.portalOpen = false
        try { sendBroadcast(Intent("com.projectserahpisorent.PORTAL_CLOSED")) } catch (e: Exception) { }
        super.onDestroy()
    }
}