package vn.cattuong.licham

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var lastBackPressTime = 0L
    private var isImmersive = true
    private var lastSafeCss = "0,0,0,0,0"

    private val prefs by lazy { getSharedPreferences("licham_native_prefs", MODE_PRIVATE) }

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback
        filePathCallback = null
        if (callback == null) return@registerForActivityResult

        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val data = result.data
            val uris = when {
                data?.clipData != null -> {
                    Array(data.clipData!!.itemCount) { i -> data.clipData!!.getItemAt(i).uri }
                }
                data?.data != null -> arrayOf(data.data!!)
                else -> null
            }
            callback.onReceiveValue(uris)
        } else {
            callback.onReceiveValue(null)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        isImmersive = prefs.getBoolean("immersive", true)

        // True Edge-to-Edge stretching behind camera cutout (Galaxy S25 Ultra)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#F6F4EE"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(Color.parseColor("#F6F4EE"))
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
        }

        root.addView(webView)
        setContentView(root)

        applySystemBars()

        // Inject real display cutout & IME insets (converted to CSS px) into WebView
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val density = resources.displayMetrics.density.coerceAtLeast(1f)
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())

            val topPx = (if (isImmersive) cutout.top else maxOf(cutout.top, sysBars.top)) / density
            val bottomPx = (if (isImmersive) cutout.bottom else maxOf(cutout.bottom, sysBars.bottom)) / density
            val leftPx = (if (isImmersive) cutout.left else maxOf(cutout.left, sysBars.left)) / density
            val rightPx = (if (isImmersive) cutout.right else maxOf(cutout.right, sysBars.right)) / density
            val imeBottomPx = (ime.bottom / density)

            lastSafeCss = String.format(
                java.util.Locale.US,
                "%.1f,%.1f,%.1f,%.1f,%.1f",
                topPx, bottomPx, leftPx, rightPx, imeBottomPx
            )
            pushSafeInsetsToWeb()
            insets
        }

        configureWebView()
        setupBackNavigation()

        if (savedInstanceState == null) {
            webView.loadUrl("file:///android_asset/index.html")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    private fun configureWebView() {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.allowFileAccessFromFileURLs = false
        settings.allowUniversalAccessFromFileURLs = false
        settings.mediaPlaybackRequiresUserGesture = true
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        settings.setSupportZoom(false)
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.textZoom = 100
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        webView.addJavascriptInterface(AndroidBridge(), "AndroidBridge")

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                pushSafeInsetsToWeb()
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                return if (uri.scheme == "http" || uri.scheme == "https") {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, uri))
                    } catch (_: Exception) { }
                    true
                } else {
                    false
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                return try {
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "*/*"))
                    }
                    fileChooserLauncher.launch(Intent.createChooser(intent, "Chọn file sao lưu JSON"))
                    true
                } catch (_: Exception) {
                    filePathCallback = null
                    false
                }
            }
        }
    }

    private fun pushSafeInsetsToWeb() {
        val parts = lastSafeCss.split(",")
        if (parts.size < 5) return
        val js = "(function(){" +
            "var r=document.documentElement.style;" +
            "r.setProperty('--safe-top','${parts[0]}px');" +
            "r.setProperty('--safe-bottom','${parts[1]}px');" +
            "r.setProperty('--safe-left','${parts[2]}px');" +
            "r.setProperty('--safe-right','${parts[3]}px');" +
            "r.setProperty('--ime-bottom','${parts[4]}px');" +
            "if(window.__onNativeInsets)window.__onNativeInsets(${parts[4]});" +
            "})();"
        webView.post { webView.evaluateJavascript(js, null) }
    }

    private fun applySystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSPARENT_BARS_BY_SWIPE
        if (isImmersive) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        val isNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val savedDark = prefs.getString("theme", null)
        val lightIcons = when (savedDark) {
            "dark" -> false
            "light" -> true
            else -> !isNight
        }
        controller.isAppearanceLightStatusBars = lightIcons
        controller.isAppearanceLightNavigationBars = lightIcons
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript(
                    "(window.__handleAndroidBack ? String(window.__handleAndroidBack()) : 'false')"
                ) { res ->
                    if (res != "\"true\"") {
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressTime < 2000L) {
                            finish()
                        } else {
                            lastBackPressTime = now
                            Toast.makeText(
                                this@MainActivity,
                                "Bấm Quay lại lần nữa để thoát",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
        })
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && isImmersive) {
            applySystemBars()
        }
    }

    override fun onDestroy() {
        filePathCallback?.onReceiveValue(null)
        webView.destroy()
        super.onDestroy()
    }

    inner class AndroidBridge {

        @JavascriptInterface
        fun isNativeApp(): Boolean = true

        @JavascriptInterface
        fun isImmersiveEnabled(): Boolean = isImmersive

        @JavascriptInterface
        fun setImmersive(enabled: Boolean) {
            isImmersive = enabled
            prefs.edit().putBoolean("immersive", enabled).apply()
            runOnUiThread {
                applySystemBars()
                ViewCompat.requestApplyInsets(window.decorView)
            }
        }

        @JavascriptInterface
        fun setThemeMode(mode: String) {
            prefs.edit().putString("theme", mode).apply()
            runOnUiThread {
                val bg = if (mode == "dark") "#141512" else "#F6F4EE"
                window.decorView.setBackgroundColor(Color.parseColor(bg))
                webView.setBackgroundColor(Color.parseColor(bg))
                applySystemBars()
            }
        }

        @JavascriptInterface
        fun showToast(msg: String) {
            runOnUiThread {
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun saveBase64File(base64Data: String, fileName: String, mimeType: String): Boolean {
            return try {
                val cleanB64 = if (base64Data.contains(",")) base64Data.substringAfter(",") else base64Data
                val bytes = Base64.decode(cleanB64, Base64.DEFAULT)
                val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                        put(MediaStore.Downloads.MIME_TYPE, mimeType)
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/LichAmCatTuong")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: return false
                    contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return false
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    contentResolver.update(uri, values, null, null)
                } else {
                    val dir = File(cacheDir, "shared").apply { mkdirs() }
                    FileOutputStream(File(dir, safeName)).use { it.write(bytes) }
                }
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Đã lưu: Downloads/LichAmCatTuong/$safeName", Toast.LENGTH_LONG).show()
                }
                true
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Không lưu được file: ${e.message}", Toast.LENGTH_LONG).show()
                }
                false
            }
        }

        @JavascriptInterface
        fun shareBase64File(base64Data: String, fileName: String, mimeType: String) {
            try {
                val cleanB64 = if (base64Data.contains(",")) base64Data.substringAfter(",") else base64Data
                val bytes = Base64.decode(cleanB64, Base64.DEFAULT)
                val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val dir = File(cacheDir, "shared").apply { mkdirs() }
                val file = File(dir, safeName)
                FileOutputStream(file).use { it.write(bytes) }
                val uri = FileProvider.getUriForFile(
                    this@MainActivity,
                    "${packageName}.fileprovider",
                    file
                )
                runOnUiThread {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = mimeType
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(intent, "Chia sẻ từ Lịch Âm Cát Tường"))
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Lỗi chia sẻ: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun callGemini(apiKey: String, model: String, payloadJson: String, callbackId: String) {
            Thread {
                var ok = false
                var resultText = ""
                try {
                    val safeModel = model.trim().ifEmpty { "gemini-2.5-flash" }
                        .replace(Regex("[^a-zA-Z0-9._-]"), "")
                    val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent?key=${Uri.encode(apiKey.trim())}"
                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 20000
                        readTimeout = 45000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    }
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                        it.write(payloadJson)
                        it.flush()
                    }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                    if (code in 200..299) {
                        ok = true
                        resultText = body
                    } else {
                        ok = false
                        resultText = "HTTP $code: $body"
                    }
                    conn.disconnect()
                } catch (e: Exception) {
                    ok = false
                    resultText = e.message ?: "Lỗi kết nối mạng"
                }

                val safeCb = callbackId.replace(Regex("[^a-zA-Z0-9_-]"), "")
                val payloadQuoted = JSONObject.quote(resultText)
                runOnUiThread {
                    webView.evaluateJavascript(
                        "window.__onGeminiResult && window.__onGeminiResult('$safeCb', $ok, $payloadQuoted);",
                        null
                    )
                }
            }.start()
        }
    }
}
