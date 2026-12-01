package com.adamekj.workouttracker.mobile

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.ByteArrayInputStream

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private lateinit var database: WorkoutDatabase
    private val requestMutex = Mutex()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            setContentView(TextView(this).apply {
                text = "Update Android System WebView to use Workout Tracker."
                setPadding(32, 64, 32, 32)
            })
            return
        }

        database = WorkoutDatabase.get(applicationContext)
        val repository = WorkoutRepository(database)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(16, 23, 34)) }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, keyboard.bottom))
            insets
        }
        webView = WebView(this)
        root.addView(webView, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        webView.setBackgroundColor(Color.rgb(16, 23, 34))
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
        }
        WebView.setWebContentsDebuggingEnabled(applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0)
        val assets = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                return assets.shouldInterceptRequest(request.url) ?: WebResourceResponse(
                    "text/plain", "UTF-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)),
                )
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return !isLocal(request.url)
            }
        }

        WebViewCompat.addWebMessageListener(webView, "WorkoutNative", setOf(ORIGIN)) { _, message, origin, mainFrame, reply ->
            if (!mainFrame || origin.toString() != ORIGIN) return@addWebMessageListener
            val request = runCatching { JSONObject(message.data ?: "") }.getOrNull()
                ?: return@addWebMessageListener
            val id = request.optString("id")
            if (id.isBlank()) return@addWebMessageListener
            lifecycleScope.launch {
                val response = JSONObject().put("id", id)
                try {
                    val result = requestMutex.withLock {
                        when (request.getString("action")) {
                            "load" -> repository.load()
                            "save" -> {
                                repository.save(request.getJSONObject("payload"))
                                JSONObject.NULL
                            }
                            else -> error("Unknown storage action")
                        }
                    }
                    response.put("ok", true).put("payload", result)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    response.put("ok", false).put("error", "Could not read or save workout data.")
                }
                if (!isDestroyed) reply.postMessage(response.toString())
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript(
                    "window.dispatchEvent(new Event('android-back', {cancelable: true}))",
                ) { unhandled -> if (unhandled == "true") finish() }
            }
        })
        webView.loadUrl("$ORIGIN/assets/web/index.html")
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        // The process owns the Room connection; don't close it while an IO transaction is finishing.
        super.onDestroy()
    }

    private fun isLocal(uri: Uri): Boolean =
        uri.scheme == "https" && uri.host == "appassets.androidplatform.net" &&
            uri.port == -1 && uri.path?.startsWith("/assets/web/") == true

    companion object {
        private const val ORIGIN = "https://appassets.androidplatform.net"
    }
}
