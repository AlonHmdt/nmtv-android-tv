package com.nmtv.musicchannel

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var usesRemoteControls = true
    
    // Development - use your computer's local IP
    // private val webAppUrl = "http://10.0.2.2:4200/"  // This is Android emulator's alias for localhost
    
    // Production
    private val webAppUrl = "https://nmtv.vercel.app/"

    // Long press detection
    private val handler = Handler(Looper.getMainLooper())
    private var isLongPressTriggered = false
    private val longPressRunnable = Runnable {
        isLongPressTriggered = true
        injectKeyEvent(" ") // Send Space on long press
    }
    private val longPressDelay = 500L // 500ms for long press

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Enable fullscreen immersive mode
        hideSystemUI()
        
        setContentView(R.layout.activity_main)
        
        webView = findViewById(R.id.webview)

        val uiMode = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
        usesRemoteControls = uiMode == Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            !packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)

        // Leave focus with the activity for remote key translation.
        webView.isFocusable = !usesRemoteControls
        webView.isFocusableInTouchMode = !usesRemoteControls
        
        // Configure WebView settings
        webView.apply {
            // Enable hardware acceleration for better performance
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                
                val mode = if (usesRemoteControls) "NMTV_AndroidRemote" else "NMTV_AndroidTouch"
                userAgentString = "$userAgentString $mode"
                
                // Enable video playback
                allowContentAccess = true
                allowFileAccess = true
                
                // Performance optimizations
                cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
                
                // Additional performance settings
                setRenderPriority(WebSettings.RenderPriority.HIGH)
                setEnableSmoothTransition(true)
                
                // Disable features that might slow down rendering
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                
                // Load images asynchronously for better performance
                loadsImagesAutomatically = true
                blockNetworkImage = false
                
                // Enable safe browsing is disabled for speed (API 26+)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = false
                }
            }
            
            // Add JavaScript interface for webapp to call native functions
            addJavascriptInterface(AndroidInterface(), "AndroidInterface")
            
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.isForMainFrame && openSupportInBrowser(request.url)

                @Suppress("OVERRIDE_DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                    openSupportInBrowser(Uri.parse(url))
            }
            webChromeClient = WebChromeClient()
            
            // Load your webapp
            loadUrl(webAppUrl)
        }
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
        if (!usesRemoteControls && keyCode != KeyEvent.KEYCODE_BACK) {
            return super.onKeyDown(keyCode, event)
        }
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
        if (!usesRemoteControls) return super.onKeyUp(keyCode, event)
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                handler.removeCallbacks(longPressRunnable)
                if (!isLongPressTriggered) {
                    // Short press - send Enter
                    injectKeyEvent("Enter")
                }
                true
            }
            else -> super.onKeyUp(keyCode, event)
        }
    }

    private fun injectKeyEvent(key: String) {
        // Inject keyboard event into WebView using JavaScript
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
        webView.evaluateJavascript(js, null)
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
        // Back button is handled in onKeyDown - inject Escape to close dialogs
        injectKeyEvent("Escape")
    }

    override fun onPause() {
        super.onPause()
        webView.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        hideSystemUI()
    }

    override fun onDestroy() {
        handler.removeCallbacks(longPressRunnable)
        webView.destroy()
        super.onDestroy()
    }
}
