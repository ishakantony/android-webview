package com.example.mfewebview

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.mfewebview.databinding.ActivityWebviewBinding

/**
 * Hosts the MFE in an immersive, full-screen WebView that mimics how the production shell
 * app embeds it. Loads the URL passed via [intent].
 */
class WebViewActivity : AppCompatActivity() {

    private lateinit var binding: ActivityWebviewBinding
    private lateinit var ttsBridge: TtsBridge

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWebviewBinding.inflate(layoutInflater)
        setContentView(binding.root)

        enableImmersiveMode()
        configureWebView()
        setupBackHandling()

        // Cookies + localStorage persist across launches (WebView writes to app data dir).
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(binding.webView, true)
        }

        if (savedInstanceState == null) {
            val url = intent.getStringExtra(EXTRA_URL).orEmpty()
            binding.webView.loadUrl(url)
        }
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, binding.root).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    @Suppress("SetJavaScriptEnabled")
    private fun configureWebView() {
        // Enable Chrome remote debugging (chrome://inspect) for debug builds only.
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
        binding.webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            setSupportMultipleWindows(true)
        }
        // Expose native TextToSpeech as window.BankTTS before loadUrl runs, so the
        // web app's speech provider detects it at page load. Android WebView lacks
        // the Web Speech synthesis API, so this is what makes read-aloud work here.
        ttsBridge = TtsBridge(this, binding.webView).also { it.init() }
        binding.webView.addJavascriptInterface(ttsBridge, "BankTTS")
        binding.webView.webViewClient = AppWebViewClient()
        binding.webView.webChromeClient = AppWebChromeClient()
    }

    private fun setupBackHandling() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.webView.canGoBack()) {
                    binding.webView.goBack()
                } else {
                    finish()
                }
            }
        })
    }

    /** Routes off-host and non-http links out to the system; keeps same-host nav in the WebView. */
    private inner class AppWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest
        ): Boolean {
            val target = request.url
            val currentHost = Uri.parse(view.url ?: "").host
            val scheme = target.scheme?.lowercase()
            val isWeb = scheme == "http" || scheme == "https"

            return if (!isWeb || (currentHost != null && target.host != currentHost)) {
                openExternally(target)
                true
            } else {
                false // let the WebView handle same-host web navigation
            }
        }
    }

    private inner class AppWebChromeClient : WebChromeClient() {
        // Handles target="_blank" / window.open. We hand back a throwaway WebView whose only
        // job is to capture the URL the new window tries to open, then route it to the system
        // browser and discard itself.
        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message
        ): Boolean {
            val transient = WebView(this@WebViewActivity)
            transient.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    v: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    openExternally(request.url)
                    transient.destroy()
                    return true
                }
            }
            (resultMsg.obj as WebView.WebViewTransport).webView = transient
            resultMsg.sendToTarget()
            return true
        }
    }

    private fun openExternally(uri: Uri) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
    }

    override fun onPause() {
        // Stop any read-aloud when the app is backgrounded.
        ttsBridge.stop()
        super.onPause()
    }

    override fun onDestroy() {
        // Release the TTS engine before tearing down the WebView it posts into.
        ttsBridge.shutdown()
        // Detach + destroy the WebView to avoid leaks.
        (binding.webView.parent as? ViewGroup)?.removeView(binding.webView)
        binding.webView.destroy()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_URL = "extra_url"

        fun intent(context: Context, url: String): Intent =
            Intent(context, WebViewActivity::class.java).putExtra(EXTRA_URL, url)
    }
}
