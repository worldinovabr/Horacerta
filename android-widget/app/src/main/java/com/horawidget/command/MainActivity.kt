package com.horawidget.command

import android.Manifest
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private var webView: WebView? = null
    private var webViewLoaded: Boolean = false
    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var startOverlayAfterPermission: Boolean = false

    private val overlayPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (startOverlayAfterPermission && FloatingWidgetService.canDrawOverlays(this)) {
                startOverlayAfterPermission = false
                launchFloatingService()
            } else {
                startOverlayAfterPermission = false
            }
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            launchFloatingServiceInternal()
        }

    private fun launchFloatingService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        launchFloatingServiceInternal()
    }

    private fun launchFloatingServiceInternal() {
        val intent = Intent(this, FloatingWidgetService::class.java).apply {
            action = FloatingWidgetService.ACTION_START
        }
        ContextCompat.startForegroundService(this, intent)
        Toast.makeText(
            this,
            "Widget flutuante ativo! Arraste para posicionar.",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readConfigureIntent(intent)
        setContentView(R.layout.activity_main)
        setupWebView()

        // Keep live weather fresh whenever the studio opens
        ClockWidgetProvider.fetchWeatherNow(this)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webViewLoaded = false
        val currentWv = findViewById<WebView>(R.id.studio_webview)
        val wv = if (currentWv != null) {
            currentWv
        } else {
            val fresh = WebView(this)
            fresh.id = R.id.studio_webview
            setContentView(fresh)
            fresh
        }
        webView = wv
        wv.setBackgroundColor(Color.parseColor("#0D1015"))

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                return try {
                    assetLoader.shouldInterceptRequest(request.url)
                } catch (_: Throwable) {
                    null
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                webViewLoaded = true
            }

            @SuppressLint("NewApi")
            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                // Recover cleanly if Chromium's renderer was reclaimed in background
                webViewLoaded = false
                try {
                    (view?.parent as? ViewGroup)?.removeView(view)
                    view?.removeJavascriptInterface("HoraWidgetBridge")
                    view?.destroy()
                } catch (_: Throwable) {
                }
                webView = null
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        setContentView(R.layout.activity_main)
                        setupWebView()
                    }
                }
                return true
            }
        }

        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            useWideViewPort = true
            loadWithOverviewMode = true
        }

        try {
            wv.removeJavascriptInterface("HoraWidgetBridge")
        } catch (_: Throwable) {
        }
        wv.addJavascriptInterface(HoraWidgetBridge(), "HoraWidgetBridge")
        wv.loadUrl("https://appassets.androidplatform.net/assets/www/index.html")
    }

    private fun pushNativeSettingsToWebView() {
        val wv = webView ?: return
        if (!webViewLoaded) return
        try {
            val quotedJson = JSONObject.quote(HoraWidgetBridge().getSettingsJson())
            wv.evaluateJavascript(
                "window.__horaWidgetSyncFromNative && window.__horaWidgetSyncFromNative($quotedJson);",
                null
            )
        } catch (_: Throwable) {
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readConfigureIntent(intent)
        pushNativeSettingsToWebView()
        ClockWidgetProvider.fetchWeatherNow(this)
    }

    override fun onResume() {
        super.onResume()
        if (webView == null) {
            setContentView(R.layout.activity_main)
            setupWebView()
        } else {
            pushNativeSettingsToWebView()
        }
    }

    private fun readConfigureIntent(target: Intent?) {
        val id = try {
            target?.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        } catch (_: Throwable) {
            AppWidgetManager.INVALID_APPWIDGET_ID
        }
        val action = target?.action
        val isConfigAction = action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE ||
            action == ClockWidgetProvider.ACTION_OPEN_SETTINGS
        appWidgetId = if (isConfigAction) id else AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            try {
                val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                setResult(RESULT_OK, resultValue)
            } catch (_: Throwable) {
                // Ignore if host does not expect an activity result.
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val wv = webView
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        try {
            webView?.removeJavascriptInterface("HoraWidgetBridge")
            webView?.destroy()
        } catch (_: Throwable) {
        }
        webView = null
        super.onDestroy()
    }

    inner class HoraWidgetBridge {

        @JavascriptInterface
        fun isConfigureMode(): Boolean = appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID

        @JavascriptInterface
        fun getDeviceInfoJson(): String {
            val info = ClockWidgetProvider.readBatteryInfo(this@MainActivity)
            return JSONObject()
                .put("batteryPercent", info.percent)
                .put("isCharging", info.isCharging)
                .toString()
        }

        @JavascriptInterface
        fun getSettingsJson(): String {
            val s = WidgetPrefs.load(this@MainActivity)
            return JSONObject()
                .put("styleMode", s.styleMode)
                .put("fillHex", s.fillHex)
                .put("bezelHex", s.bezelHex)
                .put("bezelWidthDp", s.bezelWidthDp.toDouble())
                .put("textHex", s.textHex)
                .put("accentHex", s.accentHex)
                .put("opacityPercent", s.opacityPercent)
                .put("clockScalePercent", s.clockScalePercent)
                .put("cityFontScalePercent", s.cityFontScalePercent)
                .put("iconScalePercent", s.iconScalePercent)
                .put("sideSpread", s.sideSpread)
                .put("cityPosition", s.cityPosition)
                .put("clockPosition", s.clockPosition)
                .put("widgetSize", s.widgetSize)
                .put("weatherEffectMode", s.weatherEffectMode)
                .put("previewChargingAnim", s.previewChargingAnim)
                .put("animRing", s.animRing)
                .put("radarSpeedPercent", s.radarSpeedPercent)
                .put("animIcons3d", s.animIcons3d)
                .put("animWeatherFx", s.animWeatherFx)
                .put("animCharging3d", s.animCharging3d)
                .put("ringMode", s.ringMode)
                .put("showDayWithSeconds", s.showDayWithSeconds)
                .put("fontId", s.fontId)
                .put("thinDigits", s.thinDigits)
                .put("showSeconds", s.showSeconds)
                .put("showSides", s.showSides)
                .put("showWeather", s.showWeather)
                .put("showDate", s.showDate)
                .put("showIcons3d", s.showIcons3d)
                .put("use24Hour", s.use24Hour)
                .put("useFahrenheit", s.useFahrenheit)
                .put("cityName", s.cityName)
                .put("latitude", s.latitude)
                .put("longitude", s.longitude)
                .toString()
        }

        @JavascriptInterface
        fun syncSettings(jsonStr: String) {
            try {
                val obj = JSONObject(jsonStr)
                val current = WidgetPrefs.load(this@MainActivity)
                val nextCity = obj.optString("cityName", current.cityName)
                val nextLat = obj.optDouble("latitude", current.latitude)
                val nextLon = obj.optDouble("longitude", current.longitude)
                val cityChanged = nextCity != current.cityName || nextLat != current.latitude || nextLon != current.longitude
                val unitChanged = obj.optBoolean("useFahrenheit", current.useFahrenheit) != current.useFahrenheit

                val next = current.copy(
                    styleMode = obj.optString("styleMode", current.styleMode),
                    fillHex = obj.optString("fillHex", current.fillHex),
                    bezelHex = obj.optString("bezelHex", current.bezelHex),
                    bezelWidthDp = obj.optDouble("bezelWidthDp", current.bezelWidthDp.toDouble()).toFloat(),
                    textHex = obj.optString("textHex", current.textHex),
                    accentHex = obj.optString("accentHex", current.accentHex),
                    opacityPercent = obj.optInt("opacityPercent", current.opacityPercent).coerceIn(0, 100),
                    clockScalePercent = obj.optInt("clockScalePercent", current.clockScalePercent).coerceIn(75, 300),
                    cityFontScalePercent = obj.optInt("cityFontScalePercent", current.cityFontScalePercent).coerceIn(80, 260),
                    iconScalePercent = obj.optInt("iconScalePercent", current.iconScalePercent).coerceIn(60, 220),
                    sideSpread = obj.optInt("sideSpread", current.sideSpread).coerceIn(0, 48),
                    cityPosition = obj.optString("cityPosition", current.cityPosition),
                    clockPosition = obj.optString("clockPosition", current.clockPosition),
                    widgetSize = obj.optString("widgetSize", current.widgetSize),
                    weatherEffectMode = obj.optString("weatherEffectMode", current.weatherEffectMode),
                    previewChargingAnim = obj.optBoolean("previewChargingAnim", current.previewChargingAnim),
                    animRing = obj.optBoolean("animRing", current.animRing),
                    radarSpeedPercent = obj.optInt("radarSpeedPercent", current.radarSpeedPercent).coerceIn(25, 1200),
                    animIcons3d = obj.optBoolean("animIcons3d", current.animIcons3d),
                    animWeatherFx = obj.optBoolean("animWeatherFx", current.animWeatherFx),
                    animCharging3d = obj.optBoolean("animCharging3d", current.animCharging3d),
                    ringMode = obj.optString("ringMode", current.ringMode),
                    showDayWithSeconds = obj.optBoolean("showDayWithSeconds", current.showDayWithSeconds),
                    fontId = obj.optString("fontId", current.fontId),
                    thinDigits = obj.optBoolean("thinDigits", current.thinDigits),
                    showSeconds = obj.optBoolean("showSeconds", current.showSeconds),
                    showSides = obj.optBoolean("showSides", current.showSides),
                    showWeather = obj.optBoolean("showWeather", current.showWeather),
                    showDate = obj.optBoolean("showDate", current.showDate),
                    showIcons3d = obj.optBoolean("showIcons3d", current.showIcons3d),
                    use24Hour = obj.optBoolean("use24Hour", current.use24Hour),
                    useFahrenheit = obj.optBoolean("useFahrenheit", current.useFahrenheit),
                    cityName = nextCity,
                    latitude = nextLat,
                    longitude = nextLon
                )
                WidgetPrefs.save(this@MainActivity, next)

                val prefEdit = getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE).edit()
                var changedCache = false
                if (obj.has("weatherCode") && !obj.isNull("weatherCode")) {
                    prefEdit.putInt(WidgetPrefs.KEY_WEATHER_CODE, obj.optInt("weatherCode", 2))
                    changedCache = true
                }
                if (obj.has("currentTempC") && !obj.isNull("currentTempC")) {
                    prefEdit.putFloat(WidgetPrefs.KEY_CURRENT_TEMP_C, obj.optDouble("currentTempC", 24.0).toFloat())
                    changedCache = true
                }
                if (obj.has("tempText") && !obj.isNull("tempText")) {
                    prefEdit.putString(WidgetPrefs.KEY_TEMP, obj.optString("tempText"))
                    changedCache = true
                }
                if (obj.has("maxText") && !obj.isNull("maxText")) {
                    prefEdit.putString(WidgetPrefs.KEY_MAX, obj.optString("maxText"))
                    changedCache = true
                }
                if (obj.has("minText") && !obj.isNull("minText")) {
                    prefEdit.putString(WidgetPrefs.KEY_MIN, obj.optString("minText"))
                    changedCache = true
                }
                if (obj.has("windSpeedKmh") && !obj.isNull("windSpeedKmh")) {
                    prefEdit.putFloat(WidgetPrefs.KEY_WIND_KMH, obj.optDouble("windSpeedKmh", 0.0).toFloat())
                    changedCache = true
                }
                if (obj.has("rainProbability") && !obj.isNull("rainProbability")) {
                    prefEdit.putInt(WidgetPrefs.KEY_RAIN_PROB, obj.optDouble("rainProbability", 0.0).toInt().coerceIn(0, 100))
                    changedCache = true
                }
                if (changedCache) prefEdit.apply()

                ClockWidgetProvider.requestUpdateAllWidgets(applicationContext)

                // Live push to floating WebView overlay if active
                FloatingWidgetService.pushConfigToOverlay(jsonStr)

                if (cityChanged || unitChanged) {
                    ClockWidgetProvider.fetchWeatherNow(this@MainActivity)
                }
            } catch (_: Exception) {
                // Ignore malformed payloads safely.
            }
        }

        @JavascriptInterface
        fun applyAndClose() {
            runOnUiThread {
                ClockWidgetProvider.requestUpdateAllWidgets(applicationContext)
                if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    setResult(RESULT_OK, resultValue)
                    Toast.makeText(this@MainActivity, "Widget atualizado!", Toast.LENGTH_SHORT).show()
                    finish()
                    return@runOnUiThread
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val manager = getSystemService(AppWidgetManager::class.java)
                    val provider = ComponentName(this@MainActivity, ClockWidgetProvider::class.java)
                    if (manager != null && manager.isRequestPinAppWidgetSupported) {
                        manager.requestPinAppWidget(provider, null, null)
                    } else {
                        Toast.makeText(
                            this@MainActivity,
                            "Ajustes salvos! Segure na tela inicial para adicionar o widget.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        "Ajustes salvos e aplicados no widget!",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        @JavascriptInterface
        fun applyWallpaper(wallpaperId: String) {
            thread {
                try {
                    val assetPath = when (wallpaperId) {
                        "travertine" -> "www/src/assets/images/opt/wallpaper_travertine_light_1798682338130.jpg"
                        "obsidian" -> "www/src/assets/images/opt/wallpaper_obsidian_waves_1798682338107.jpg"
                        "alpine" -> "www/src/assets/images/opt/wallpaper_alpine_dusk_1798682339214.jpg"
                        else -> null
                    }
                    val bmp: Bitmap = if (assetPath != null) {
                        assets.open(assetPath).use { stream ->
                            BitmapFactory.decodeStream(stream)
                        } ?: throw IllegalStateException("Imagem de fundo não encontrada")
                    } else {
                        Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888).apply {
                            eraseColor(Color.BLACK)
                        }
                    }
                    val wm = WallpaperManager.getInstance(this@MainActivity)
                    wm.setBitmap(bmp)
                    if (!bmp.isRecycled) bmp.recycle()
                    runOnUiThread {
                        Toast.makeText(
                            this@MainActivity,
                            "Fundo aplicado na tela inicial!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } catch (_: Throwable) {
                    runOnUiThread {
                        Toast.makeText(
                            this@MainActivity,
                            "Não foi possível aplicar o fundo neste aparelho.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }

        @JavascriptInterface
        fun isFloatingMode(): Boolean = false

        @JavascriptInterface
        fun getFloatingStateJson(): String {
            return JSONObject()
                .put("running", FloatingWidgetService.isRunning())
                .put("locked", FloatingWidgetService.isLocked(this@MainActivity))
                .put("hasPermission", FloatingWidgetService.canDrawOverlays(this@MainActivity))
                .put("scalePercent", FloatingWidgetService.getScalePercent(this@MainActivity))
                .toString()
        }

        @JavascriptInterface
        fun toggleFloatingWidget(): Boolean {
            if (FloatingWidgetService.isRunning()) {
                runOnUiThread {
                    stopService(Intent(this@MainActivity, FloatingWidgetService::class.java))
                    Toast.makeText(this@MainActivity, "Widget flutuante fechado.", Toast.LENGTH_SHORT).show()
                }
                return false
            }
            if (!FloatingWidgetService.canDrawOverlays(this@MainActivity)) {
                runOnUiThread {
                    startOverlayAfterPermission = true
                    Toast.makeText(
                        this@MainActivity,
                        "Ative 'Exibir sobre outros apps' para o HoraWidget.",
                        Toast.LENGTH_LONG
                    ).show()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                        overlayPermissionLauncher.launch(intent)
                    }
                }
                return false
            }
            runOnUiThread { launchFloatingService() }
            return true
        }

        @JavascriptInterface
        fun setFloatingLocked(locked: Boolean) {
            if (!FloatingWidgetService.isRunning()) return
            runOnUiThread {
                val intent = Intent(this@MainActivity, FloatingWidgetService::class.java).apply {
                    action = FloatingWidgetService.ACTION_SET_LOCK
                    putExtra(FloatingWidgetService.EXTRA_LOCKED, locked)
                }
                startService(intent)
            }
        }

        @JavascriptInterface
        fun setFloatingScale(percent: Int) {
            val clamped = percent.coerceIn(50, 125)
            getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt("overlay_scale_pct", clamped)
                .apply()
            if (!FloatingWidgetService.isRunning()) return
            runOnUiThread {
                val intent = Intent(this@MainActivity, FloatingWidgetService::class.java).apply {
                    action = FloatingWidgetService.ACTION_SET_SCALE
                    putExtra(FloatingWidgetService.EXTRA_SCALE, clamped)
                }
                startService(intent)
            }
        }
    }
}
