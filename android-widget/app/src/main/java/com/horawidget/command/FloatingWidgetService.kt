package com.horawidget.command

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

class FloatingWidgetService : Service() {

    companion object {
        const val ACTION_START = "com.horawidget.command.OVERLAY_START"
        const val ACTION_STOP = "com.horawidget.command.OVERLAY_STOP"
        const val ACTION_TOGGLE_LOCK = "com.horawidget.command.OVERLAY_TOGGLE_LOCK"
        const val ACTION_SET_LOCK = "com.horawidget.command.OVERLAY_SET_LOCK"
        const val ACTION_SET_SCALE = "com.horawidget.command.OVERLAY_SET_SCALE"
        const val EXTRA_LOCKED = "extra_locked"
        const val EXTRA_SCALE = "extra_scale"

        private const val CHANNEL_ID = "horawidget_floating_overlay"
        private const val NOTIF_ID = 7701

        private const val KEY_X = "overlay_pos_x"
        private const val KEY_Y = "overlay_pos_y"
        private const val KEY_LOCKED = "overlay_locked"
        private const val KEY_SCALE = "overlay_scale_pct"

        @Volatile
        private var activeInstance: FloatingWidgetService? = null

        fun isRunning(): Boolean = activeInstance != null

        fun isLocked(context: Context): Boolean =
            context.getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_LOCKED, false)

        fun getScalePercent(context: Context): Int =
            context.getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_SCALE, 90)
                .coerceIn(50, 125)

        fun canDrawOverlays(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }

        fun buildSettingsPayloadJson(context: Context): String {
            val s = WidgetPrefs.load(context)
            val prefs = context.getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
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
                .put("weatherCode", prefs.getInt(WidgetPrefs.KEY_WEATHER_CODE, 2))
                .put("currentTempC", prefs.getFloat(WidgetPrefs.KEY_CURRENT_TEMP_C, 24f).toDouble())
                .put("tempText", prefs.getString(WidgetPrefs.KEY_TEMP, "--°"))
                .put("maxText", prefs.getString(WidgetPrefs.KEY_MAX, "--°"))
                .put("minText", prefs.getString(WidgetPrefs.KEY_MIN, "--°"))
                .put("windSpeedKmh", prefs.getFloat(WidgetPrefs.KEY_WIND_KMH, -1f).takeIf { it >= 0f }?.toDouble())
                .put("rainProbability", prefs.getInt(WidgetPrefs.KEY_RAIN_PROB, -1).takeIf { it >= 0 })
                .toString()
        }

        fun pushConfigToOverlay(jsonStr: String) {
            activeInstance?.applyConfigJson(jsonStr)
        }

        fun notifySettingsChanged(context: Context) {
            val inst = activeInstance ?: return
            val json = buildSettingsPayloadJson(context)
            inst.applyConfigJson(json)
            inst.updateWindowSize()
        }
    }

    private lateinit var windowManager: WindowManager
    private var rootContainer: DragContainerLayout? = null
    private var webView: WebView? = null
    private var miniToolbar: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var locked: Boolean = false
    private var scalePercent: Int = 90
    private var pageReady: Boolean = false
    private var pendingConfigJson: String? = null
    private val hideToolbarRunnable = Runnable {
        miniToolbar?.animate()?.alpha(0f)?.setDuration(180)?.withEndAction {
            miniToolbar?.visibility = View.GONE
        }?.start()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val prefs = getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
        locked = prefs.getBoolean(KEY_LOCKED, false)
        scalePercent = prefs.getInt(KEY_SCALE, 90).coerceIn(50, 125)
        createNotificationChannel()
        startForegroundSafe()
        if (canDrawOverlays(this)) {
            createOverlayView()
        } else {
            Toast.makeText(this, "Permissão de sobreposição necessária.", Toast.LENGTH_SHORT).show()
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafe()
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_LOCK -> {
                setLockedState(!locked, showToast = true)
            }
            ACTION_SET_LOCK -> {
                val target = intent.getBooleanExtra(EXTRA_LOCKED, false)
                setLockedState(target, showToast = false)
            }
            ACTION_SET_SCALE -> {
                val pct = intent.getIntExtra(EXTRA_SCALE, scalePercent).coerceIn(50, 125)
                setScaleState(pct)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(hideToolbarRunnable)
        removeOverlayView()
        if (activeInstance === this) {
            activeInstance = null
        }
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        updateWindowSize()
    }

    private fun startForegroundSafe() {
        val notif = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIF_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIF_ID, notif)
            }
        } catch (_: Throwable) {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Widget flutuante",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantém o relógio flutuante ativo sobre outros apps"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = ClockWidgetProvider.ACTION_OPEN_SETTINGS
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        val openPi = PendingIntent.getActivity(this, 10, openIntent, piFlags)

        val lockIntent = Intent(this, FloatingWidgetService::class.java).apply {
            action = ACTION_TOGGLE_LOCK
        }
        val lockPi = PendingIntent.getService(this, 11, lockIntent, piFlags)

        val stopIntent = Intent(this, FloatingWidgetService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(this, 12, stopIntent, piFlags)

        val lockLabel = if (locked) "Destravar" else "Travar toque"
        val text = if (locked) {
            "Toque travado · toque em Destravar para mover"
        } else {
            "Arraste para posicionar · toque no relógio para opções"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_3d_clock)
            .setContentTitle("HoraWidget flutuante")
            .setContentText(text)
            .setContentIntent(openPi)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, lockLabel, lockPi)
            .addAction(0, "Fechar", stopPi)
            .build()
    }

    private fun refreshNotification() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIF_ID, buildNotification())
    }

    private fun computeOverlaySize(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        val minSide = min(dm.widthPixels, dm.heightPixels)
        val w = (minSide * 0.94f * (scalePercent / 100f)).roundToInt()
            .coerceIn(dp(180), dm.widthPixels)
        val s = WidgetPrefs.load(this)
        val hasTelemetryFooter = s.showWeather && s.styleMode != "radarpro" && s.styleMode != "radarglow"
        val baseAspect = when {
            s.styleMode == "triple" && s.clockPosition == "above" -> 0.72f
            s.styleMode == "radar" -> 0.68f
            s.styleMode == "mesh" -> 0.66f
            else -> 0.62f
        }
        val aspect = baseAspect + (if (hasTelemetryFooter) 0.06f else 0f)
        val h = (w * aspect).roundToInt().coerceIn(dp(115), (dm.heightPixels * 0.80f).roundToInt())
        return w to h
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createOverlayView() {
        if (rootContainer != null) return

        val (ovW, ovH) = computeOverlaySize()
        val prefs = getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
        val dm = resources.displayMetrics
        val defaultX = ((dm.widthPixels - ovW) / 2).coerceAtLeast(0)
        val defaultY = dp(64)
        val startX = prefs.getInt(KEY_X, defaultX).coerceIn(0, (dm.widthPixels - ovW / 3).coerceAtLeast(0))
        val startY = prefs.getInt(KEY_Y, defaultY).coerceIn(0, (dm.heightPixels - ovH / 3).coerceAtLeast(0))

        val lpFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            (if (locked) WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else 0)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lp = WindowManager.LayoutParams(
            ovW,
            ovH,
            windowType,
            lpFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX
            y = startY
        }
        params = lp

        val container = DragContainerLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
        }

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        val wv = WebView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            settings.apply {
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
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    return assetLoader.shouldInterceptRequest(request.url)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    return request.url.host != "appassets.androidplatform.net"
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    pageReady = true
                    val payload = pendingConfigJson ?: buildSettingsPayloadJson(this@FloatingWidgetService)
                    pendingConfigJson = null
                    injectConfigJs(payload)
                }
            }
            addJavascriptInterface(FloatingBridge(), "HoraWidgetBridge")
            loadUrl("https://appassets.androidplatform.net/assets/www/index.html?mode=floating")
        }

        val toolbar = buildMiniToolbar()
        container.addView(
            wv,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        container.addView(
            toolbar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                bottomMargin = dp(4)
            }
        )

        webView = wv
        miniToolbar = toolbar
        rootContainer = container

        try {
            windowManager.addView(container, lp)
        } catch (_: Throwable) {
            Toast.makeText(this, "Não foi possível abrir o widget flutuante.", Toast.LENGTH_SHORT).show()
            stopSelf()
        }
    }

    private fun buildMiniToolbar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            visibility = View.GONE
            alpha = 0f
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#D9111827"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#4DFFFFFF"))
            }
        }

        fun makeBtn(label: String, colorHex: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                setTextColor(Color.parseColor(colorHex))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                minWidth = dp(34)
                minHeight = dp(30)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener {
                    onClick()
                    scheduleToolbarAutoHide()
                }
            }
        }

        bar.addView(makeBtn("−", "#F8FAFC") { setScaleState((scalePercent - 10).coerceIn(50, 125)) })
        bar.addView(makeBtn("+", "#F8FAFC") { setScaleState((scalePercent + 10).coerceIn(50, 125)) })
        bar.addView(makeBtn("Travar", "#38BDF8") { setLockedState(true, showToast = true) })
        bar.addView(makeBtn("Ajustar", "#CBD5E1") {
            val i = Intent(this, MainActivity::class.java).apply {
                action = ClockWidgetProvider.ACTION_OPEN_SETTINGS
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            try {
                startActivity(i)
            } catch (_: Throwable) {
                Toast.makeText(this, "Não foi possível abrir os ajustes.", Toast.LENGTH_SHORT).show()
            }
        })
        bar.addView(makeBtn("✕", "#FB7185") { stopSelf() })
        return bar
    }

    private fun toggleToolbar() {
        val bar = miniToolbar ?: return
        if (bar.visibility == View.VISIBLE) {
            mainHandler.removeCallbacks(hideToolbarRunnable)
            bar.animate().alpha(0f).setDuration(150).withEndAction {
                bar.visibility = View.GONE
            }.start()
        } else {
            bar.visibility = View.VISIBLE
            bar.animate().alpha(1f).setDuration(180).start()
            scheduleToolbarAutoHide()
        }
    }

    private fun scheduleToolbarAutoHide() {
        mainHandler.removeCallbacks(hideToolbarRunnable)
        mainHandler.postDelayed(hideToolbarRunnable, 4500L)
    }

    private fun setLockedState(nextLocked: Boolean, showToast: Boolean) {
        locked = nextLocked
        getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LOCKED, locked)
            .apply()

        val lp = params
        val view = rootContainer
        if (lp != null && view != null) {
            lp.flags = if (locked) {
                lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            } else {
                lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            }
            try {
                windowManager.updateViewLayout(view, lp)
            } catch (_: Throwable) {
                // Ignore if detached.
            }
        }
        if (locked) {
            mainHandler.removeCallbacks(hideToolbarRunnable)
            miniToolbar?.visibility = View.GONE
            if (showToast) {
                Toast.makeText(
                    this,
                    "Toque travado. Use a notificação ou o app para destravar.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else if (showToast) {
            Toast.makeText(this, "Destravado! Arraste para mover.", Toast.LENGTH_SHORT).show()
        }
        refreshNotification()
    }

    private fun setScaleState(nextScale: Int) {
        scalePercent = nextScale.coerceIn(50, 125)
        getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SCALE, scalePercent)
            .apply()
        updateWindowSize()
    }

    private fun updateWindowSize() {
        mainHandler.post {
            val lp = params ?: return@post
            val view = rootContainer ?: return@post
            val centerX = lp.x + lp.width / 2
            val centerY = lp.y + lp.height / 2
            val (newW, newH) = computeOverlaySize()
            val dm = resources.displayMetrics
            lp.width = newW
            lp.height = newH
            lp.x = (centerX - newW / 2).coerceIn(0, (dm.widthPixels - newW / 3).coerceAtLeast(0))
            lp.y = (centerY - newH / 2).coerceIn(0, (dm.heightPixels - newH / 3).coerceAtLeast(0))
            try {
                windowManager.updateViewLayout(view, lp)
            } catch (_: Throwable) {
                // Ignore if detached.
            }
        }
    }

    private fun applyConfigJson(jsonStr: String) {
        mainHandler.post {
            if (!pageReady || webView == null) {
                pendingConfigJson = jsonStr
                return@post
            }
            injectConfigJs(jsonStr)
            updateWindowSize()
        }
    }

    private fun injectConfigJs(jsonStr: String) {
        val wv = webView ?: return
        val quoted = JSONObject.quote(jsonStr)
        wv.evaluateJavascript(
            "window.__horaWidgetApplyOverlayConfig && window.__horaWidgetApplyOverlayConfig($quoted);",
            null
        )
    }

    private fun removeOverlayView() {
        val view = rootContainer
        rootContainer = null
        miniToolbar = null
        if (view != null) {
            try {
                windowManager.removeView(view)
            } catch (_: Throwable) {
                // Already removed.
            }
        }
        val wv = webView
        webView = null
        if (wv != null) {
            try {
                wv.removeJavascriptInterface("HoraWidgetBridge")
                wv.destroy()
            } catch (_: Throwable) {
                // Safe cleanup.
            }
        }
        pageReady = false
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).roundToInt()

    private inner class DragContainerLayout(context: Context) : FrameLayout(context) {
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private var startRawX = 0f
        private var startRawY = 0f
        private var startParamX = 0
        private var startParamY = 0
        private var dragging = false

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            if (locked) return false
            // Allow taps directly on the visible mini toolbar buttons
            val bar = miniToolbar
            if (bar != null && bar.visibility == View.VISIBLE) {
                val loc = IntArray(2)
                bar.getLocationOnScreen(loc)
                val rx = ev.rawX
                val ry = ev.rawY
                if (rx >= loc[0] && rx <= loc[0] + bar.width &&
                    ry >= loc[1] && ry <= loc[1] + bar.height
                ) {
                    return false
                }
            }
            return true
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (locked) return false
            val lp = params ?: return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    startRawY = event.rawY
                    startParamX = lp.x
                    startParamY = lp.y
                    dragging = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - startRawX).roundToInt()
                    val dy = (event.rawY - startRawY).roundToInt()
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        val dm = resources.displayMetrics
                        lp.x = (startParamX + dx).coerceIn(
                            -(lp.width / 3),
                            dm.widthPixels - (lp.width * 2 / 3)
                        )
                        lp.y = (startParamY + dy).coerceIn(
                            0,
                            dm.heightPixels - (lp.height / 3)
                        )
                        try {
                            windowManager.updateViewLayout(this, lp)
                        } catch (_: Throwable) {
                            // Ignore if detached.
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
                            .edit()
                            .putInt(KEY_X, lp.x)
                            .putInt(KEY_Y, lp.y)
                            .apply()
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        toggleToolbar()
                    }
                    dragging = false
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    inner class FloatingBridge {
        @JavascriptInterface
        fun isConfigureMode(): Boolean = false

        @JavascriptInterface
        fun isFloatingMode(): Boolean = true

        @JavascriptInterface
        fun getDeviceInfoJson(): String {
            val info = ClockWidgetProvider.readBatteryInfo(this@FloatingWidgetService)
            return JSONObject()
                .put("batteryPercent", info.percent)
                .put("isCharging", info.isCharging)
                .toString()
        }

        @JavascriptInterface
        fun getSettingsJson(): String = buildSettingsPayloadJson(this@FloatingWidgetService)

        @JavascriptInterface
        fun syncSettings(jsonStr: String) {
            // Read-only overlay; settings are modified inside MainActivity.
        }

        @JavascriptInterface
        fun applyAndClose() {
            // No-op inside floating overlay.
        }
    }
}
