package com.projectserahpisorent.launcher.services

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.projectserahpisorent.launcher.utils.PrefsHelper
import org.json.JSONTokener

/**
 * Keeps the rental timer in step with WiFi5-Soft.
 *
 * An invisible WebView keeps the router's dashboard open (so the page's own
 * JavaScript runs), and we read "Current Duration" every 5 seconds. The phone
 * still counts down by itself between reads, so a slow router never freezes it.
 * Must be used from the main thread.
 */
class RouterSync(private val context: Context) {

    companion object {
        /** True while the visible portal is open; we stay out of its way. */
        @Volatile var portalOpen = false

        private const val READ_EVERY_MS = 5_000L
        private const val RELOAD_EVERY_MS = 30_000L

        private const val READ_JS = """
            (function() {
                var t = document.body ? document.body.innerText : '';
                var d = t.match(/(\d{1,3}):(\d{2}):(\d{2})\s*Current\s+Duration/i);
                if (!d) return 'none';
                var s = t.match(/Status\s*:\s*([A-Za-z]+)/i);
                var secs = (+d[1]) * 3600 + (+d[2]) * 60 + (+d[3]);
                return (s ? s[1] : 'Unknown') + '|' + secs;
            })();
        """
    }

    private val handler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var loadedAt = 0L
    private var pageReady = false
    private var zeroReads = 0

    private val task = object : Runnable {
        override fun run() {
            tick()
            handler.postDelayed(this, READ_EVERY_MS)
        }
    }

    fun start() {
        handler.removeCallbacks(task)
        handler.post(task)
    }

    fun stop() {
        handler.removeCallbacks(task)
        release()
    }

    private fun shouldSync() = !portalOpen &&
            SessionManager.isActive(context) &&
            !SessionManager.isAdminActive(context) &&
            !SessionManager.isInGrace()

    private fun tick() {
        if (!shouldSync()) {
            release()
            return
        }
        val view = webView ?: create()
        if (SystemClock.elapsedRealtime() - loadedAt >= RELOAD_EVERY_MS) {
            load(view)
            return
        }
        if (!pageReady) return
        view.evaluateJavascript(READ_JS) { result -> handle(result) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun create(): WebView = WebView(context.applicationContext).also { view ->
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        // Give the unattached page a phone-sized layout so innerText works
        view.layout(0, 0, 1080, 1920)
        view.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView?, url: String?) {
                pageReady = true
            }

            override fun onReceivedError(v: WebView?, r: WebResourceRequest?, e: WebResourceError?) {
                if (r?.isForMainFrame == true) pageReady = false
            }
        }
        view.onResume()
        webView = view
        loadedAt = 0L
    }

    private fun load(view: WebView) {
        pageReady = false
        loadedAt = SystemClock.elapsedRealtime()
        view.loadUrl("http://${PrefsHelper.getRouterIp(context)}/client?page=dashboard")
    }

    private fun handle(result: String?) {
        if (!shouldSync()) return
        val text = try { JSONTokener(result ?: return).nextValue() as? String } catch (e: Exception) { null }
        val parts = text?.split("|") ?: return
        if (parts.size != 2) return
        val status = parts[0]
        val seconds = parts[1].toLongOrNull() ?: return
        val paused = status.startsWith("Pause", ignoreCase = true)

        if (seconds > 0) {
            zeroReads = 0
            SessionManager.syncFromRouter(context, seconds, paused)
        } else if (!paused && ++zeroReads >= 3) {
            // Three zero readings in a row: the router really has no time left
            zeroReads = 0
            SessionManager.endSession(context)
        }
    }

    private fun release() {
        webView?.destroy()
        webView = null
        pageReady = false
        zeroReads = 0
    }
}
