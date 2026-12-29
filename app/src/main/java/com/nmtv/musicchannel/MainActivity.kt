package com.nmtv.musicchannel

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private var webView: WebView? = null
    private lateinit var container: FrameLayout
    private lateinit var panel: View
    private lateinit var status: TextView
    private lateinit var retry: View
    private var pausedAt: Long? = null
    private var foreground = false
    private var watching = false
    private var retried = false
    private var generation = 0
    private val watchdog = Handler(Looper.getMainLooper())
    private var pendingProbe: Runnable? = null
    private var loadingSince: Long? = null
    private var lastLoadMs: Long? = null
    private var recoveryCount = 0
    private var usesRemoteControls = true
    
    // Development - use your computer's local IP
    // private val webAppUrl = "http://10.0.2.2:4200/"  // This is Android emulator's alias for localhost
    
    // Production
    private val webAppUrl = "https://nmtv.vercel.app/"

    // Long press detection
    private val handler = Handler(Looper.getMainLooper())
    private val repeats = RemoteRepeatFilter()
    private val keyScripts = mutableMapOf<String, String>()
    private var selectDown = false
    private var backDown = false
    private var stats: TextView? = null
    private val hideStats = Runnable { stats?.visibility = View.GONE }
    private val showStats = Runnable {
        backDown = false
        val page = webView ?: return@Runnable
        val info = stats ?: findViewById<TextView>(R.id.diagnostics).also { stats = it }
        val runtime = Runtime.getRuntime()
        val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        val engine = if (Build.VERSION.SDK_INT >= 26) WebView.getCurrentWebViewPackage()?.versionName else null
        info.text = getString(R.string.diagnostics, BuildConfig.VERSION_NAME, engine ?: "—",
            lastLoadMs?.toString() ?: "—", recoveryCount, usedMb, if (page.isHardwareAccelerated) "ON" else "OFF")
        info.visibility = View.VISIBLE
        handler.postDelayed(hideStats, 12_000)
    }
    private var isLongPressTriggered = false
    private val longPressRunnable = Runnable {
        isLongPressTriggered = true
        injectKeyEvent(" ") // Send Space on long press
    }
    private val longPressDelay = 500L // 500ms for long press

    // This single-activity APK owns one WebView. pauseTimers() applies to the entire
    // process, so only suspend a stopped TV, and leave Party and pairing routes alone.
    private var resting = false
    private val restInBackground = Runnable {
        val page = webView ?: return@Runnable
        if (foreground || watching || isFinishing) return@Runnable
        val path = page.url?.let { Uri.parse(it).path } ?: return@Runnable
        if (!StartupPolicy.canRest(path)) return@Runnable
        page.pauseTimers()
        if (Build.VERSION.SDK_INT >= 26) {
            page.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
        }
        resting = true
        Log.i("NMTV", "Background timers suspended")
    }

    private fun restoreTimers(page: WebView) {
        if (!resting) return
        resting = false
        if (Build.VERSION.SDK_INT >= 26) {
            page.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        }
        page.resumeTimers()
        Log.i("NMTV", "Background timers restored")
    }

    private fun cancelRemoteInput() {
        handler.removeCallbacks(longPressRunnable)
        handler.removeCallbacks(showStats)
        handler.removeCallbacks(hideStats)
        stats?.visibility = View.GONE
        repeats.reset()
        selectDown = false
        backDown = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Enable fullscreen immersive mode
        hideSystemUI()
        
        setContentView(R.layout.activity_main)
        
        container = findViewById(R.id.web_container)
        panel = findViewById(R.id.startup_panel)
        status = findViewById(R.id.startup_status)
        retry = findViewById(R.id.retry)
        retry.setOnClickListener { startPage(fresh = true) }

        val uiMode = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
        usesRemoteControls = uiMode == Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            !packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)

        startPage(fresh = false)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun startPage(fresh: Boolean, automaticRetry: Boolean = false) {
        discardPage()
        loadingSince = SystemClock.elapsedRealtime()
        if (automaticRetry) recoveryCount++
        retried = automaticRetry
        watching = true
        panel.visibility = View.VISIBLE
        retry.visibility = View.GONE
        status.setText(if (automaticRetry) R.string.retrying else R.string.starting)
        val page = WebView(this)
        webView = page
        // A background renderer may have been reclaimed while timers were paused.
        restoreTimers(page)
        container.addView(page)
        page.apply {
            isFocusable = !usesRemoteControls
            isFocusableInTouchMode = !usesRemoteControls
            // Keep window acceleration without forcing a full-screen texture for every frame.
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                
                val mode = if (usesRemoteControls) "NMTV_AndroidRemote" else "NMTV_AndroidTouch"
                userAgentString = "$userAgentString $mode"
                
                // Enable video playback
                allowContentAccess = true
                allowFileAccess = true
                
                // Performance optimizations
                cacheMode = if (fresh) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                
                // Disable features that might slow down rendering
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
            }
            
            // Add JavaScript interface for webapp to call native functions
            addJavascriptInterface(AndroidInterface(), "AndroidInterface")
            
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    if (view !== webView || !this@MainActivity.foreground) return
                    // Page completion can arrive before Angular renders. Keep the DOM check.
                    pendingProbe?.let {
                        watchdog.removeCallbacks(it)
                        watchdog.post(it)
                    }
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    if (view === webView) recover("renderer exited")
                    return true
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.isForMainFrame && openSupportInBrowser(request.url)

                @Suppress("OVERRIDE_DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                    openSupportInBrowser(Uri.parse(url))
            }
            webChromeClient = WebChromeClient()
            
            // A unique navigation also bypasses Angular's service worker on recovery.
            loadUrl(if (fresh) webAppUrl + "?ngsw-bypass=" + System.currentTimeMillis() else webAppUrl)
        }
        if (foreground) watchPage()
    }

    private fun cancelWatch() {
        generation++
        pendingProbe = null
        watchdog.removeCallbacksAndMessages(null)
    }

    private fun discardPage() {
        cancelWatch()
        handler.removeCallbacks(restInBackground)
        cancelRemoteInput()
        val page = webView ?: return
        webView = null
        container.removeView(page)
        page.destroy()
    }

    private fun recover(reason: String) {
        Log.w("NMTV", "Startup failure: $reason, retried=$retried")
        if (!retried && foreground) {
            startPage(fresh = true, automaticRetry = true)
            return
        }
        discardPage()
        watching = false
        panel.visibility = View.VISIBLE
        status.setText(R.string.startup_failed)
        retry.visibility = View.VISIBLE
        retry.requestFocus()
    }

    private fun watchPage(checkPlayer: Boolean = false) {
        val page = webView ?: return
        cancelWatch()
        watching = true
        val token = generation
        // The timeout is independent of the JavaScript thread, which might be frozen.
        watchdog.postDelayed({ recover("timeout") }, StartupPolicy.TIMEOUT_MS)
        lateinit var probe: Runnable
        probe = Runnable {
            if (generation != token) return@Runnable
            pendingProbe = null
            page.evaluateJavascript(StartupPolicy.PROBE) { result ->
                if (generation != token) return@evaluateJavascript
                when (result) {
                    "\"ready\"" -> {
                        cancelWatch()
                        watching = false
                        page.settings.cacheMode = WebSettings.LOAD_DEFAULT
                        panel.visibility = View.GONE
                        if (checkPlayer) {
                            page.evaluateJavascript("window.dispatchEvent(new Event('nmtv-resume'))", null)
                        }
                        loadingSince?.let { lastLoadMs = SystemClock.elapsedRealtime() - it }
                        loadingSince = null
                        Log.i("NMTV", "Interface ready, checked player=$checkPlayer, loadMs=$lastLoadMs")
                    }
                    "\"failed\"" -> recover("web startup error")
                    else -> {
                        pendingProbe = probe
                        watchdog.postDelayed(probe, 400)
                    }
                }
            }
        }
        probe.run()
    }

    private fun openSupportInBrowser(url: Uri): Boolean {
        if (usesRemoteControls || url.scheme != "https" || url.host?.removePrefix("www.") != "buymeacoffee.com") {
            return false
        }
        return try {
            startActivity(Intent(Intent.ACTION_VIEW, url))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    // JavaScript interface class for webapp to call native functions
    inner class AndroidInterface {
        @JavascriptInterface
        fun closeApp() {
            // Run on UI thread to finish activity
            runOnUiThread {
                finishAndRemoveTask() // Completely close app and remove from recent apps
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (panel.visibility == View.VISIBLE) {
            if (keyCode == KeyEvent.KEYCODE_BACK) finishAndRemoveTask()
            return true
        }
        if (!usesRemoteControls && keyCode != KeyEvent.KEYCODE_BACK) {
            return super.onKeyDown(keyCode, event)
        }
        if (usesRemoteControls && BuildConfig.BUILD_TYPE == "tvTest" && keyCode == KeyEvent.KEYCODE_BACK) {
            if (event?.repeatCount == 0) {
                if (stats?.visibility == View.VISIBLE) {
                    handler.removeCallbacks(hideStats)
                    stats?.visibility = View.GONE
                } else {
                    backDown = true
                    handler.postDelayed(showStats, 2_000)
                }
            }
            return true
        }
        if (keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT && event != null &&
            !repeats.accept(keyCode, event.repeatCount, event.eventTime)) return true
        // Map TV remote D-pad to keyboard events for your webapp
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                injectKeyEvent("ArrowUp")
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                injectKeyEvent("ArrowDown")
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                injectKeyEvent("ArrowLeft")
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                injectKeyEvent("ArrowRight")
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (event?.repeatCount == 0) { // Only on initial press, not repeats
                    selectDown = true
                    handler.removeCallbacks(longPressRunnable)
                    isLongPressTriggered = false
                    handler.postDelayed(longPressRunnable, longPressDelay)
                }
                true
            }
            KeyEvent.KEYCODE_BACK -> {
                // Inject Escape key to close dialogs in the webapp
                injectKeyEvent("Escape")
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (panel.visibility == View.VISIBLE) {
            if (retry.visibility == View.VISIBLE && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    keyCode == KeyEvent.KEYCODE_ENTER)) retry.performClick()
            return true
        }
        if (!usesRemoteControls) return super.onKeyUp(keyCode, event)
        if (BuildConfig.BUILD_TYPE == "tvTest" && keyCode == KeyEvent.KEYCODE_BACK) {
            handler.removeCallbacks(showStats)
            if (backDown && event?.isCanceled != true) injectKeyEvent("Escape")
            backDown = false
            return true
        }
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                handler.removeCallbacks(longPressRunnable)
                if (selectDown && !isLongPressTriggered && event?.isCanceled != true) {
                    // Short press - send Enter
                    injectKeyEvent("Enter")
                }
                selectDown = false
                true
            }
            else -> super.onKeyUp(keyCode, event)
        }
    }

    private fun injectKeyEvent(key: String) {
        // Cache the existing fixed key translations on the Android side.
        keyScripts[key]?.let {
            webView?.evaluateJavascript(it, null)
            return
        }
        val js = """
            (function() {
                let code, keyCode;
                switch('$key') {
                    case ' ':
                        code = 'Space';
                        keyCode = 32;
                        break;
                    case 'Enter':
                        code = 'Enter';
                        keyCode = 13;
                        break;
                    case 'Escape':
                        code = 'Escape';
                        keyCode = 27;
                        break;
                    default:
                        code = '$key';
                        keyCode = 0;
                }
                const event = new KeyboardEvent('keydown', {
                    key: '$key',
                    code: code,
                    keyCode: keyCode,
                    which: keyCode,
                    bubbles: true,
                    cancelable: true
                });
                document.dispatchEvent(event);
            })();
        """.trimIndent()
        keyScripts[key] = js
        webView?.evaluateJavascript(js, null)
    }

    private fun hideSystemUI() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemUI()
        }
    }

    override fun onBackPressed() {
        if (panel.visibility == View.VISIBLE) {
            finishAndRemoveTask()
            return
        }
        // Back button is handled in onKeyDown - inject Escape to close dialogs
        injectKeyEvent("Escape")
    }

    override fun onPause() {
        foreground = false
        pausedAt = SystemClock.elapsedRealtime()
        cancelWatch()
        cancelRemoteInput()
        webView?.onPause()
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        if (usesRemoteControls && !isFinishing) handler.postDelayed(restInBackground, 15_000)
    }

    override fun onStart() {
        super.onStart()
        handler.removeCallbacks(restInBackground)
        webView?.let(::restoreTimers)
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        hideSystemUI()
        val elapsed = pausedAt?.let { SystemClock.elapsedRealtime() - it } ?: 0L
        loadingSince = loadingSince?.plus(elapsed)
        pausedAt = null
        val action = StartupPolicy.resume(elapsed)
        Log.i("NMTV", "Resume after ${elapsed}ms: $action")
        if (action == StartupPolicy.Resume.RESTART || webView == null) {
            startPage(fresh = true)
            return
        }
        webView?.onResume()
        // A later wake has its own retry budget. Keep the limit if startup was interrupted.
        if (!watching) retried = false
        if (action == StartupPolicy.Resume.CHECK || watching) {
            watchPage(checkPlayer = action == StartupPolicy.Resume.CHECK)
        }
    }

    override fun onDestroy() {
        webView?.let(::restoreTimers)
        discardPage()
        super.onDestroy()
    }
}
