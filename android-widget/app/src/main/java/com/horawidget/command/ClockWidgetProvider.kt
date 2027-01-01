package com.horawidget.command

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.min
import kotlin.math.roundToInt

class ClockWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TICK = "com.horawidget.command.ACTION_MINUTE_TICK"
        const val ACTION_TOGGLE_SIDES = "com.horawidget.command.ACTION_TOGGLE_SIDES"
        const val ACTION_CYCLE_PALETTE = "com.horawidget.command.ACTION_CYCLE_PALETTE"
        const val ACTION_OPEN_SETTINGS = "com.horawidget.command.ACTION_OPEN_SETTINGS"
        private const val ALARM_REQUEST_CODE = 4401
        private const val SETTINGS_REQUEST_CODE_BASE = 10_000
        private val renderExecutor = Executors.newSingleThreadExecutor()
        private val renderPending = AtomicBoolean(false)

        private fun buildStudioPendingIntent(context: Context, widgetId: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_SETTINGS
                data = Uri.parse("horawidget://widget-settings/$widgetId")
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            return PendingIntent.getActivity(
                context,
                SETTINGS_REQUEST_CODE_BASE + widgetId,
                intent,
                piFlags
            )
        }

        fun requestUpdateAllWidgets(context: Context) {
            val appCtx = context.applicationContext
            if (renderPending.compareAndSet(false, true)) {
                renderExecutor.execute {
                    try {
                        while (renderPending.getAndSet(false)) {
                            updateAllWidgets(appCtx)
                        }
                    } catch (_: Throwable) {
                        renderPending.set(false)
                    }
                }
            } else {
                renderPending.set(true)
            }
        }

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, ClockWidgetProvider::class.java)
            )
            if (ids.isNotEmpty()) {
                renderWidgets(context, manager, ids)
                scheduleNextTick(context)
            }
        }

        fun fetchWeatherNow(context: Context, onComplete: (() -> Unit)? = null) {
            thread {
                try {
                    val s = WidgetPrefs.load(context)
                    val urlStr =
                        "https://api.open-meteo.com/v1/forecast?latitude=${s.latitude}&longitude=${s.longitude}" +
                            "&current=temperature_2m,weather_code,wind_speed_10m&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=1"
                    val conn = URL(urlStr).openConnection() as HttpURLConnection
                    conn.connectTimeout = 8000
                    conn.readTimeout = 8000
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()

                    val json = JSONObject(body)
                    val currentObj = json.getJSONObject("current")
                    val currentC = currentObj.getDouble("temperature_2m")
                    val weatherCode = currentObj.optInt("weather_code", 2)
                    val windKmh = currentObj.optDouble("wind_speed_10m", -1.0)
                    val daily = json.getJSONObject("daily")
                    val maxC = daily.getJSONArray("temperature_2m_max").getDouble(0)
                    val minC = daily.getJSONArray("temperature_2m_min").getDouble(0)
                    val rainArr = daily.optJSONArray("precipitation_probability_max")
                    val rainProb = if (rainArr != null && rainArr.length() > 0 && !rainArr.isNull(0)) {
                        rainArr.optInt(0, -1).coerceIn(-1, 100)
                    } else -1

                    fun fmt(c: Double): String {
                        val v = if (s.useFahrenheit) c * 9.0 / 5.0 + 32.0 else c
                        return "${v.roundToInt()}°"
                    }

                    context.getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE).edit()
                        .putString(WidgetPrefs.KEY_CITY, s.cityName)
                        .putString(WidgetPrefs.KEY_TEMP, fmt(currentC))
                        .putFloat(WidgetPrefs.KEY_CURRENT_TEMP_C, currentC.toFloat())
                        .putString(WidgetPrefs.KEY_MAX, fmt(maxC))
                        .putString(WidgetPrefs.KEY_MIN, fmt(minC))
                        .putInt(WidgetPrefs.KEY_WEATHER_CODE, weatherCode)
                        .putFloat(WidgetPrefs.KEY_WIND_KMH, windKmh.toFloat())
                        .putInt(WidgetPrefs.KEY_RAIN_PROB, rainProb)
                        .apply()

                    updateAllWidgets(context)
                    FloatingWidgetService.notifySettingsChanged(context)
                } catch (_: Exception) {
                    // Keep cached weather values when offline.
                } finally {
                    onComplete?.invoke()
                }
            }
        }

        data class BatteryInfo(val percent: Int, val isCharging: Boolean)

        fun readBatteryInfo(context: Context): BatteryInfo {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val status = context.registerReceiver(null, filter) ?: return BatteryInfo(50, false)
            val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else 50
            val chargeState = status.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = chargeState == BatteryManager.BATTERY_STATUS_CHARGING ||
                chargeState == BatteryManager.BATTERY_STATUS_FULL
            return BatteryInfo(pct, charging)
        }

        private fun renderWidgets(
            context: Context,
            manager: AppWidgetManager,
            ids: IntArray
        ) {
            val prefs = context.getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
            val s = WidgetPrefs.load(context)
            val battery = readBatteryInfo(context)

            val temp = prefs.getString(WidgetPrefs.KEY_TEMP, "--°") ?: "--°"
            val currentTempC = prefs.getFloat(WidgetPrefs.KEY_CURRENT_TEMP_C, 24f)
            val max = prefs.getString(WidgetPrefs.KEY_MAX, "--°") ?: "--°"
            val min = prefs.getString(WidgetPrefs.KEY_MIN, "--°") ?: "--°"
            val weatherCode = prefs.getInt(WidgetPrefs.KEY_WEATHER_CODE, 2)
            val windSpeedKmh = prefs.getFloat(WidgetPrefs.KEY_WIND_KMH, -1f)
            val rainProbPct = prefs.getInt(WidgetPrefs.KEY_RAIN_PROB, -1)

            val cal = Calendar.getInstance()
            val currentSecond = cal.get(Calendar.SECOND).coerceIn(0, 59)
            val secProgress = currentSecond / 60f

            val showSecondsRingAnim = s.ringMode == "minute" && s.animRing
            val condition = WidgetPrefs.resolveWeatherCondition(s.weatherEffectMode, weatherCode)
            val showRainAnim = s.showWeather && s.animWeatherFx && (condition == "rain" || condition == "storm")
            val showStormAnim = s.showWeather && s.animWeatherFx && condition == "storm"
            val showSunAnim = s.showWeather && s.animWeatherFx && condition == "sun"
            val showCloudsAnim = s.showWeather && s.animWeatherFx && (condition == "cloud" || condition == "sun" || condition == "rain" || condition == "storm")
            val battOrbitActive = s.showSides && (s.animIcons3d || s.animCharging3d)
            val showChargeOrbit = battOrbitActive && battery.percent >= 67
            val showYellowOrbit = battOrbitActive && battery.percent in 34..66
            val showLowOrbit = battOrbitActive && battery.percent <= 33

            val textColor = s.resolvedTextColor()
            val accentColor = s.resolvedAccentColor()
            val secTextColor = android.graphics.Color.argb(
                198,
                android.graphics.Color.red(textColor),
                android.graphics.Color.green(textColor),
                android.graphics.Color.blue(textColor)
            )
            val timeFormat = if (s.use24Hour) "H:mm" else "h:mm"
            val fontClockRatio = when (s.fontId) {
                "mono" -> 0.43f
                "fraunces" -> 0.45f
                "antonio" -> 0.54f
                else -> 0.48f
            } * (if (s.showSeconds) 0.78f else 1.0f)

            val activeClockId = when (s.fontId) {
                "mono" -> R.id.widget_time_mono
                "antonio" -> R.id.widget_time_cond
                "fraunces" -> R.id.widget_time_serif
                else -> if (s.thinDigits) R.id.widget_time else R.id.widget_time_regular
            }
            val allClockIds = intArrayOf(
                R.id.widget_time,
                R.id.widget_time_regular,
                R.id.widget_time_mono,
                R.id.widget_time_cond,
                R.id.widget_time_serif
            )
            val activeTopClockId = when (s.fontId) {
                "mono" -> R.id.top_time_mono
                "antonio" -> R.id.top_time_cond
                "fraunces" -> R.id.top_time_serif
                else -> if (s.thinDigits) R.id.top_time else R.id.top_time_regular
            }
            val allTopClockIds = intArrayOf(
                R.id.top_time,
                R.id.top_time_regular,
                R.id.top_time_mono,
                R.id.top_time_cond,
                R.id.top_time_serif
            )

            // Pre-resolve the 60 frame view IDs once per update
            val isRadarTelemetryMode = s.styleMode == "radarpro" || s.styleMode == "radarglow"
            val secViewIds = if (showSecondsRingAnim || (isRadarTelemetryMode && s.animRing)) {
                IntArray(60) { i ->
                    val name = if (i < 10) "sec_ring_0$i" else "sec_ring_$i"
                    context.resources.getIdentifier(name, "id", context.packageName)
                }
            } else null

            val cloudViewIds = if (showCloudsAnim) {
                IntArray(16) { i ->
                    val idx = i + 1
                    val name = if (idx < 10) "cloud_img_0$idx" else "cloud_img_$idx"
                    context.resources.getIdentifier(name, "id", context.packageName)
                }
            } else null
            val cloudTintColor = when (condition) {
                "sun" -> android.graphics.Color.parseColor("#FFF2C2")
                "storm" -> android.graphics.Color.parseColor("#4B5D75")
                "rain" -> android.graphics.Color.parseColor("#7387A1")
                else -> android.graphics.Color.parseColor("#E8F0FA")
            }

            val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val density = context.resources.displayMetrics.density

            for (id in ids) {
                try {
                val opts = manager.getAppWidgetOptions(id)
                val fallbackW = if (isLandscape) {
                    opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 340))
                } else {
                    opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 340)
                }.toFloat()
                val fallbackH = if (isLandscape) {
                    opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 170)
                } else {
                    opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 190))
                }.toFloat()

                val exactSize = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    @Suppress("DEPRECATION")
                    val list = opts.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                    if (!list.isNullOrEmpty()) {
                        if (isLandscape) list.maxByOrNull { it.width } else list.maxByOrNull { it.height }
                    } else null
                } else null

                val availW = (exactSize?.width ?: fallbackW).coerceAtLeast(180f)
                val availH = (exactSize?.height ?: fallbackH).coerceAtLeast(110f)

                // Match bitmap aspect ratio EXACTLY to the widget block on screen so ZERO space is wasted!
                val bmpMax = 720
                val bmpW: Int
                val bmpH: Int
                if (availW >= availH) {
                    bmpW = bmpMax
                    bmpH = (bmpMax * (availH / availW)).roundToInt().coerceAtLeast(220)
                } else {
                    bmpH = bmpMax
                    bmpW = (bmpMax * (availW / availH)).roundToInt().coerceAtLeast(220)
                }
                val canvasBmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(canvasBmp)

                WidgetArtworkRenderer.render(
                    context = context,
                    canvas = canvas,
                    width = bmpW.toFloat(),
                    height = bmpH.toFloat(),
                    settings = s,
                    batteryPercent = battery.percent,
                    isCharging = battery.isCharging,
                    tempText = temp,
                    maxText = "$max ▲",
                    minText = "$min ▼",
                    weatherCode = weatherCode,
                    drawClockTimeAndDate = false,
                    timeSecProgress = secProgress,
                    drawSecondDot = !showSecondsRingAnim,
                    useNativeLauncherAnims = true,
                    drawProgressArc = !showSecondsRingAnim,
                    currentTempC = currentTempC,
                    windSpeedKmh = windSpeedKmh,
                    rainProbPct = rainProbPct
                )

                // Dedicated giant-clock RemoteViews branch for the 8 realistic showcase styles
                if (ShowcaseRenderer.isShowcaseMode(s.styleMode)) {
                    val isRadarTelemetry = isRadarTelemetryMode
                    val showFooterTelemetry = s.showWeather && !isRadarTelemetry
                    val iconScaleNorm = s.iconScalePercent.coerceIn(60, 220) / 100f
                    val footerH = if (showFooterTelemetry) (20f + (iconScaleNorm - 1f).coerceAtLeast(0f) * 14f) else 0f
                    val stageH = 216f + footerH
                    val stageShiftDp = (108f - stageH * 0.5f)
                    val sizeMult = s.sizeScale()
                    val u = min((availW * sizeMult) / 368f, (availH * sizeMult) / stageH)
                    val ox = (availW - 368f * u) * 0.5f
                    val oy = (availH - stageH * u) * 0.5f
                    val speedPct = s.radarSpeedPercent.coerceIn(25, 1200)
                    val useFastNativeRadar = (s.styleMode == "radar" || isRadarTelemetry) && s.animRing && speedPct != 100
                    val clockScaleBoost = (s.clockScalePercent.coerceIn(75, 300) / 100f)
                    val cityScaleBoost = (s.cityFontScalePercent.coerceIn(80, 260) / 100f)
                    val views = RemoteViews(context.packageName, R.layout.widget_digital_clock)
                    views.setImageViewBitmap(R.id.img_widget_canvas, canvasBmp)

                    // Enable live native weather animations (sun rays, 16-frame tinted drifting clouds, 8-frame falling rain) inside showcase models!
                    views.setViewVisibility(R.id.flip_clouds_fx, if (showCloudsAnim) View.VISIBLE else View.GONE)
                    if (showCloudsAnim && cloudViewIds != null) {
                        for (cid in cloudViewIds) {
                            if (cid != 0) views.setInt(cid, "setColorFilter", cloudTintColor)
                        }
                    }
                    views.setViewVisibility(R.id.flip_rain_fx, if (showRainAnim) View.VISIBLE else View.GONE)
                    views.setViewVisibility(R.id.flip_storm_fx, if (showStormAnim) View.VISIBLE else View.GONE)
                    views.setViewVisibility(R.id.prog_sun_rays, if (showSunAnim) View.VISIBLE else View.GONE)
                    val showRadarSideFx = isRadarTelemetry && s.showSides && (s.animIcons3d || s.animCharging3d)
                    // Native 60fps <animated-rotate> spinner drives non-100% radar speeds cleanly; radarpro/radarglow use phosphor shutter sweep!
                    views.setViewVisibility(R.id.prog_radar_sweep, if (useFastNativeRadar && !isRadarTelemetry) View.VISIBLE else View.GONE)
                    views.setViewVisibility(R.id.prog_radar_phosphor_sweep, if (useFastNativeRadar && isRadarTelemetry) View.VISIBLE else View.GONE)
                    views.setViewVisibility(R.id.flip_radar_sides, if (showRadarSideFx) View.VISIBLE else View.GONE)
                    views.setViewVisibility(R.id.prog_battery_orbit, View.GONE)
                    views.setViewVisibility(R.id.prog_battery_low_orbit, View.GONE)
                    views.setViewVisibility(R.id.prog_battery_yellow_orbit, View.GONE)
                    views.setViewVisibility(R.id.btn_toggle_sides, View.GONE)
                    views.setViewVisibility(R.id.btn_location_pin, View.GONE)
                    views.setViewVisibility(R.id.btn_cycle_palette, View.GONE)

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val isFramelessShow = s.styleMode == "gauges" || s.styleMode == "radar" || s.styleMode == "mesh"
                        val cloudW = (if (isFramelessShow) 260f else 284f) * u
                        val cloudH = (if (isFramelessShow) 96f else 104f) * u
                        val cloudDelta = (stageShiftDp - (if (isFramelessShow) 48f else 44f)) * u
                        views.setViewLayoutWidth(R.id.flip_clouds_fx, cloudW.coerceAtLeast(120f), TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutHeight(R.id.flip_clouds_fx, cloudH.coerceAtLeast(48f), TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutMargin(R.id.flip_clouds_fx, RemoteViews.MARGIN_TOP, cloudDelta.coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutMargin(R.id.flip_clouds_fx, RemoteViews.MARGIN_BOTTOM, (-cloudDelta).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)

                        val rainW = (320f * u).coerceAtLeast(140f)
                        val rainH = (188f * u).coerceAtLeast(100f)
                        views.setViewLayoutWidth(R.id.flip_rain_fx, rainW, TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutHeight(R.id.flip_rain_fx, rainH, TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutMargin(R.id.flip_rain_fx, RemoteViews.MARGIN_TOP, (stageShiftDp * u).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutMargin(R.id.flip_rain_fx, RemoteViews.MARGIN_BOTTOM, (-stageShiftDp * u).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)

                        val stormW = (328f * u).coerceAtLeast(150f)
                        val stormH = (192f * u).coerceAtLeast(102f)
                        views.setViewLayoutWidth(R.id.flip_storm_fx, stormW, TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutHeight(R.id.flip_storm_fx, stormH, TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutMargin(R.id.flip_storm_fx, RemoteViews.MARGIN_TOP, (stageShiftDp * u).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutMargin(R.id.flip_storm_fx, RemoteViews.MARGIN_BOTTOM, (-stageShiftDp * u).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)

                        val sunSize = (104f * u).coerceAtLeast(60f)
                        // In FrameLayout Gravity.CENTER, single margin shifts center by 1x (not margin/2)
                        val sunStart = if (isFramelessShow) 0f else (90f * u)
                        val sunDelta = (stageShiftDp - 74f) * u
                        views.setViewLayoutWidth(R.id.prog_sun_rays, sunSize, TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutHeight(R.id.prog_sun_rays, sunSize, TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutMargin(R.id.prog_sun_rays, RemoteViews.MARGIN_START, sunStart, TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutMargin(R.id.prog_sun_rays, RemoteViews.MARGIN_TOP, sunDelta.coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutMargin(R.id.prog_sun_rays, RemoteViews.MARGIN_BOTTOM, (-sunDelta).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)

                        if (useFastNativeRadar) {
                            // ic_radar_sweep_vector / ic_radar_phosphor_vector needle tip radius ratio = 84/200 = 0.42
                            val sweepId = if (isRadarTelemetry) R.id.prog_radar_phosphor_sweep else R.id.prog_radar_sweep
                            val sweepBoxDp = if (isRadarTelemetry) (60f / 0.42f) * u else (78f / 0.42f) * u
                            val sweepShiftDp = if (isRadarTelemetry) 20f * u else stageShiftDp * u
                            views.setViewLayoutWidth(sweepId, sweepBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutHeight(sweepId, sweepBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutMargin(sweepId, RemoteViews.MARGIN_TOP, sweepShiftDp.coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutMargin(sweepId, RemoteViews.MARGIN_BOTTOM, (-sweepShiftDp).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                        }

                        if (showRadarSideFx) {
                            val radarSpreadShiftDp = s.sideSpread.coerceIn(0, 48) * 0.42f * 0.35f * u
                            val teleShiftDp = (iconScaleNorm - 1f).coerceAtLeast(0f) * 6f * u
                            views.setViewLayoutWidth(R.id.flip_radar_sides, 368f * u, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutHeight(R.id.flip_radar_sides, 216f * u, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutMargin(R.id.flip_radar_sides, RemoteViews.MARGIN_START, (radarSpreadShiftDp - teleShiftDp).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutMargin(R.id.flip_radar_sides, RemoteViews.MARGIN_END, (teleShiftDp - radarSpreadShiftDp).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutMargin(R.id.flip_radar_sides, RemoteViews.MARGIN_TOP, 0f, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutMargin(R.id.flip_radar_sides, RemoteViews.MARGIN_BOTTOM, 0f, TypedValue.COMPLEX_UNIT_DIP)
                        }
                    }

                    val isCenterGauge = s.styleMode == "gauges" || s.styleMode == "radar" || isRadarTelemetry
                    val showGaugeRing = s.styleMode == "gauges" && showSecondsRingAnim && secViewIds != null
                    val showRadarSecRing = isRadarTelemetry && (s.ringMode == "minute" || s.ringMode == "seconds") && s.animRing && speedPct == 100 && secViewIds != null
                    views.setViewVisibility(R.id.flip_seconds_ring, if (showGaugeRing || showRadarSecRing) View.VISIBLE else View.GONE)
                    if ((showGaugeRing || showRadarSecRing) && secViewIds != null) {
                        views.setDisplayedChild(R.id.flip_seconds_ring, currentSecond)
                        for (vid in secViewIds) {
                            if (vid != 0) views.setInt(vid, "setColorFilter", accentColor)
                        }
                    }

                    val studioPending = buildStudioPendingIntent(context, id)

                    val showClockSizeDp: Float
                    val showDateSizeDp = (if (isRadarTelemetry) 10.6f else 10.8f) * u * cityScaleBoost.coerceAtMost(1.85f)
                    val clampedDateSizeDp = showDateSizeDp.coerceIn(8f, 22f)
                    if (isRadarTelemetry) {
                        showClockSizeDp = (38f * u * clockScaleBoost).coerceIn(22f, 76f)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            // Clock positioned cleanly ABOVE lowered radar circle (cy = 128, top = 64.5)
                            val topBoxH = (showClockSizeDp * 1.24f).coerceAtLeast(48f * u)
                            val topMarginDp = (oy + (if (showClockSizeDp > 52f * u) 0f else if (showClockSizeDp > 44f * u) 2f else 6f) * u).coerceAtLeast(0f)
                            views.setViewLayoutHeight(R.id.top_clock_hit, topBoxH, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutMargin(R.id.top_clock_hit, RemoteViews.MARGIN_TOP, topMarginDp, TypedValue.COMPLEX_UNIT_DIP)

                            views.setViewLayoutWidth(R.id.circle_center_hit, 136f * u, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutHeight(R.id.circle_center_hit, 136f * u, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewPadding(R.id.circle_center_hit, 0, 0, 0, 0)
                            views.setViewLayoutMargin(R.id.circle_center_hit, RemoteViews.MARGIN_TOP, 20f * u, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutMargin(R.id.circle_center_hit, RemoteViews.MARGIN_BOTTOM, 0f, TypedValue.COMPLEX_UNIT_DIP)

                            if (showRadarSecRing) {
                                // Radar dial radius = 63.5u, ring_sec radius ratio = 90/200 = 0.45 => 141u at cyShift = +20u
                                val rb = 141f * u
                                views.setViewLayoutWidth(R.id.flip_seconds_ring, rb, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutHeight(R.id.flip_seconds_ring, rb, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutMargin(R.id.flip_seconds_ring, RemoteViews.MARGIN_TOP, 20f * u, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutMargin(R.id.flip_seconds_ring, RemoteViews.MARGIN_BOTTOM, 0f, TypedValue.COMPLEX_UNIT_DIP)
                            }
                        }
                        views.setInt(R.id.circle_center_hit, "setGravity", Gravity.CENTER)
                        views.setViewVisibility(R.id.top_clock_hit, View.VISIBLE)
                        for (tid in allTopClockIds) {
                            val sel = tid == activeTopClockId
                            views.setViewVisibility(tid, if (sel) View.VISIBLE else View.GONE)
                            if (sel) {
                                views.setCharSequence(tid, "setFormat12Hour", timeFormat)
                                views.setCharSequence(tid, "setFormat24Hour", timeFormat)
                                views.setTextViewTextSize(tid, TypedValue.COMPLEX_UNIT_DIP, showClockSizeDp)
                                views.setTextColor(tid, textColor)
                            }
                        }
                        views.setViewVisibility(R.id.top_seconds, if (s.showSeconds) View.VISIBLE else View.GONE)
                        if (s.showSeconds) {
                            views.setTextViewTextSize(R.id.top_seconds, TypedValue.COMPLEX_UNIT_DIP, (showClockSizeDp * 0.42f).coerceIn(11f, 22f))
                            views.setTextColor(R.id.top_seconds, secTextColor)
                        }
                        views.setViewVisibility(R.id.widget_seconds, View.GONE)
                        for (cid in allClockIds) {
                            views.setViewVisibility(cid, View.GONE)
                        }
                        views.setViewVisibility(R.id.widget_date, View.GONE)
                    } else if ((s.styleMode == "gauges" || s.styleMode == "radar") && s.clockPosition == "above") {
                        showClockSizeDp = (40f * u * clockScaleBoost).coerceIn(22f, 70f)
                        val cyShiftDp = (stageShiftDp + (if (s.styleMode == "gauges") -12f else 0f)) * u
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val topBoxH = (showClockSizeDp * 1.24f).coerceAtLeast(44f * u)
                            val topMarginDp = (oy + 2f * u).coerceAtLeast(0f)
                            views.setViewLayoutHeight(R.id.top_clock_hit, topBoxH, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutMargin(R.id.top_clock_hit, RemoteViews.MARGIN_TOP, topMarginDp, TypedValue.COMPLEX_UNIT_DIP)

                            views.setViewLayoutWidth(R.id.circle_center_hit, 152f * u, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutHeight(R.id.circle_center_hit, 120f * u, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewPadding(R.id.circle_center_hit, 0, 0, 0, 0)
                            views.setViewLayoutMargin(R.id.circle_center_hit, RemoteViews.MARGIN_TOP, if (cyShiftDp >= 0f) cyShiftDp else 0f, TypedValue.COMPLEX_UNIT_DIP)
                            views.setViewLayoutMargin(R.id.circle_center_hit, RemoteViews.MARGIN_BOTTOM, if (cyShiftDp < 0f) -cyShiftDp else 0f, TypedValue.COMPLEX_UNIT_DIP)
                            if (showGaugeRing) {
                                val rb = 150f * u
                                views.setViewLayoutWidth(R.id.flip_seconds_ring, rb, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutHeight(R.id.flip_seconds_ring, rb, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutMargin(R.id.flip_seconds_ring, RemoteViews.MARGIN_TOP, if (cyShiftDp >= 0f) cyShiftDp else 0f, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutMargin(R.id.flip_seconds_ring, RemoteViews.MARGIN_BOTTOM, if (cyShiftDp < 0f) -cyShiftDp else 0f, TypedValue.COMPLEX_UNIT_DIP)
                            }
                        }
                        views.setInt(R.id.circle_center_hit, "setGravity", Gravity.CENTER)
                        views.setViewVisibility(R.id.top_clock_hit, View.VISIBLE)
                        for (tid in allTopClockIds) {
                            val sel = tid == activeTopClockId
                            views.setViewVisibility(tid, if (sel) View.VISIBLE else View.GONE)
                            if (sel) {
                                views.setCharSequence(tid, "setFormat12Hour", timeFormat)
                                views.setCharSequence(tid, "setFormat24Hour", timeFormat)
                                views.setTextViewTextSize(tid, TypedValue.COMPLEX_UNIT_DIP, showClockSizeDp)
                                views.setTextColor(tid, textColor)
                            }
                        }
                        views.setViewVisibility(R.id.top_seconds, if (s.showSeconds) View.VISIBLE else View.GONE)
                        if (s.showSeconds) {
                            views.setTextViewTextSize(R.id.top_seconds, TypedValue.COMPLEX_UNIT_DIP, (showClockSizeDp * 0.42f).coerceIn(11f, 22f))
                            views.setTextColor(R.id.top_seconds, secTextColor)
                        }
                        for (cid in allClockIds) {
                            views.setViewVisibility(cid, View.GONE)
                        }
                        views.setViewVisibility(R.id.widget_seconds, View.GONE)
                        views.setViewVisibility(R.id.widget_date, if (s.showDate) View.VISIBLE else View.GONE)
                        views.setTextViewTextSize(R.id.widget_date, TypedValue.COMPLEX_UNIT_DIP, clampedDateSizeDp)
                        views.setTextColor(R.id.widget_date, textColor)
                    } else {
                        views.setViewVisibility(R.id.top_clock_hit, View.GONE)
                        views.setViewVisibility(R.id.top_seconds, View.GONE)
                        for (tid in allTopClockIds) {
                            views.setViewVisibility(tid, View.GONE)
                        }
                        if (isCenterGauge) {
                            showClockSizeDp = (46f * u * clockScaleBoost).coerceIn(24f, 78f)
                            val cyShiftDp = (stageShiftDp + (if (s.styleMode == "gauges") -12f else 0f)) * u
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                views.setViewLayoutWidth(R.id.circle_center_hit, 160f * u, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutHeight(R.id.circle_center_hit, 128f * u, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewPadding(R.id.circle_center_hit, 0, 0, 0, 0)
                                views.setViewLayoutMargin(R.id.circle_center_hit, RemoteViews.MARGIN_TOP, if (cyShiftDp >= 0f) cyShiftDp else 0f, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutMargin(R.id.circle_center_hit, RemoteViews.MARGIN_BOTTOM, if (cyShiftDp < 0f) -cyShiftDp else 0f, TypedValue.COMPLEX_UNIT_DIP)
                                if (showGaugeRing) {
                                    // ShowcaseRenderer gauges arc radius = 67.5u, ring_sec radius ratio = 90/200 = 0.45 => 150u
                                    val rb = 150f * u
                                    views.setViewLayoutWidth(R.id.flip_seconds_ring, rb, TypedValue.COMPLEX_UNIT_DIP)
                                    views.setViewLayoutHeight(R.id.flip_seconds_ring, rb, TypedValue.COMPLEX_UNIT_DIP)
                                    views.setViewLayoutMargin(R.id.flip_seconds_ring, RemoteViews.MARGIN_TOP, if (cyShiftDp >= 0f) cyShiftDp else 0f, TypedValue.COMPLEX_UNIT_DIP)
                                    views.setViewLayoutMargin(R.id.flip_seconds_ring, RemoteViews.MARGIN_BOTTOM, if (cyShiftDp < 0f) -cyShiftDp else 0f, TypedValue.COMPLEX_UNIT_DIP)
                                }
                            }
                            views.setInt(R.id.circle_center_hit, "setGravity", Gravity.CENTER)
                        } else if (s.styleMode == "mesh") {
                            showClockSizeDp = (54f * u * clockScaleBoost).coerceIn(26f, 86f)
                            val meshBotDp = ((50f - stageShiftDp) * u).coerceAtLeast(0f)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                views.setViewLayoutWidth(R.id.circle_center_hit, 338f * u, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutHeight(R.id.circle_center_hit, 108f * u, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewPadding(R.id.circle_center_hit, 0, (4f * u * density).roundToInt(), 0, 0)
                                views.setViewLayoutMargin(R.id.circle_center_hit, RemoteViews.MARGIN_TOP, 0f, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutMargin(R.id.circle_center_hit, RemoteViews.MARGIN_BOTTOM, meshBotDp, TypedValue.COMPLEX_UNIT_DIP)
                            }
                            views.setInt(R.id.circle_center_hit, "setGravity", Gravity.CENTER_HORIZONTAL or Gravity.TOP)
                        } else {
                            // matrix, waves, candles — giant clock top-left inside glass card
                            showClockSizeDp = (52f * u * clockScaleBoost).coerceIn(28f, 82f)
                            val padL = ((ox + 22f * u) * density).roundToInt()
                            val padT = ((oy + 18f * u) * density).roundToInt()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                views.setViewLayoutWidth(R.id.circle_center_hit, availW, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutHeight(R.id.circle_center_hit, availH, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutMargin(R.id.circle_center_hit, RemoteViews.MARGIN_TOP, 0f, TypedValue.COMPLEX_UNIT_DIP)
                                views.setViewLayoutMargin(R.id.circle_center_hit, RemoteViews.MARGIN_BOTTOM, 0f, TypedValue.COMPLEX_UNIT_DIP)
                            }
                            views.setViewPadding(R.id.circle_center_hit, padL, padT, 0, 0)
                            views.setInt(R.id.circle_center_hit, "setGravity", Gravity.START or Gravity.TOP)
                        }

                        for (cid in allClockIds) {
                            val sel = cid == activeClockId
                            views.setViewVisibility(cid, if (sel) View.VISIBLE else View.GONE)
                            if (sel) {
                                views.setCharSequence(cid, "setFormat12Hour", timeFormat)
                                views.setCharSequence(cid, "setFormat24Hour", timeFormat)
                                views.setTextViewTextSize(cid, TypedValue.COMPLEX_UNIT_DIP, showClockSizeDp)
                                views.setTextColor(cid, textColor)
                            }
                        }
                        views.setViewVisibility(R.id.widget_seconds, if (s.showSeconds) View.VISIBLE else View.GONE)
                        if (s.showSeconds) {
                            views.setTextViewTextSize(R.id.widget_seconds, TypedValue.COMPLEX_UNIT_DIP, (showClockSizeDp * 0.42f).coerceIn(10f, 26f))
                            views.setTextColor(R.id.widget_seconds, secTextColor)
                        }
                        views.setViewVisibility(R.id.widget_date, if (s.showDate) View.VISIBLE else View.GONE)
                        views.setTextViewTextSize(R.id.widget_date, TypedValue.COMPLEX_UNIT_DIP, clampedDateSizeDp)
                        views.setTextColor(R.id.widget_date, textColor)
                    }

                    views.setOnClickPendingIntent(R.id.widget_root, studioPending)
                    views.setOnClickPendingIntent(R.id.img_widget_canvas, studioPending)
                    views.setOnClickPendingIntent(R.id.circle_center_hit, studioPending)
                    views.setOnClickPendingIntent(R.id.top_clock_hit, studioPending)
                    manager.updateAppWidget(id, views)
                    continue
                }

                val m = WidgetArtworkRenderer.computeLayout(availW, availH, s)
                val clockDp = (m.centerR * fontClockRatio).coerceIn(18f, 86f)
                val secDp = (clockDp * 0.42f).coerceIn(9f, 32f)
                val classicCityScale = (s.cityFontScalePercent.coerceIn(80, 260) / 100f).coerceAtMost(1.85f)
                val dateDp = if (m.clockAbove) (m.centerR * 0.148f * classicCityScale).coerceIn(9.5f, 24f) else (m.centerR * 0.114f * classicCityScale).coerceIn(8.5f, 21f)
                val shiftY = m.cityShiftUp - m.clockShiftDown

                val views = RemoteViews(context.packageName, R.layout.widget_digital_clock)
                views.setImageViewBitmap(R.id.img_widget_canvas, canvasBmp)

                // Toggle real native launcher animations (zero AlarmManager throttling!)
                views.setViewVisibility(R.id.flip_seconds_ring, if (showSecondsRingAnim) View.VISIBLE else View.GONE)
                if (showSecondsRingAnim && secViewIds != null) {
                    views.setDisplayedChild(R.id.flip_seconds_ring, currentSecond)
                    for (vid in secViewIds) {
                        if (vid != 0) views.setInt(vid, "setColorFilter", accentColor)
                    }
                }
                views.setViewVisibility(R.id.flip_clouds_fx, if (showCloudsAnim) View.VISIBLE else View.GONE)
                if (showCloudsAnim && cloudViewIds != null) {
                    for (cid in cloudViewIds) {
                        if (cid != 0) views.setInt(cid, "setColorFilter", cloudTintColor)
                    }
                }
                views.setViewVisibility(R.id.flip_rain_fx, if (showRainAnim) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.flip_storm_fx, if (showStormAnim) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.prog_sun_rays, if (showSunAnim) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.prog_radar_sweep, View.GONE)
                views.setViewVisibility(R.id.prog_radar_phosphor_sweep, View.GONE)
                views.setViewVisibility(R.id.flip_radar_sides, View.GONE)
                views.setViewVisibility(R.id.prog_battery_orbit, if (showChargeOrbit) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.prog_battery_yellow_orbit, if (showYellowOrbit) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.prog_battery_low_orbit, if (showLowOrbit) View.VISIBLE else View.GONE)

                views.setViewVisibility(R.id.btn_location_pin, if (s.showSides) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.btn_cycle_palette, if (s.showSides) View.VISIBLE else View.GONE)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // External giant clock row when clockPosition == "above" (reset when hidden!)
                    if (m.clockAbove) {
                        val topBoxH = (m.clockReserve + 8f * m.dpScale).coerceAtLeast(m.topClockFontPx * 1.05f)
                        val topMarginDp = (m.topClockBottomY - topBoxH + 2f * m.dpScale).coerceAtLeast(0f)
                        views.setViewLayoutHeight(R.id.top_clock_hit, topBoxH, TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutMargin(R.id.top_clock_hit, RemoteViews.MARGIN_TOP, topMarginDp, TypedValue.COMPLEX_UNIT_DIP)
                    } else {
                        views.setViewLayoutMargin(R.id.top_clock_hit, RemoteViews.MARGIN_TOP, 0f, TypedValue.COMPLEX_UNIT_DIP)
                    }

                    // Always reset center gravity explicitly so recycled RemoteViews from showcase modes never stay stuck top-left!
                    views.setInt(R.id.circle_center_hit, "setGravity", Gravity.CENTER)

                    // Scale center hit/clock box along with center circle; add proportional top pad so clock never touches weather/city
                    val padTopDp = if (m.clockAbove) {
                        (m.centerR * (if (s.showWeather && s.cityPosition != "below") 0.88f else 0.72f))
                    } else if (s.showWeather && s.cityPosition == "inside") {
                        (m.centerR * 0.34f + (m.iconScale - 1f).coerceAtLeast(0f) * 8f * m.dpScale).coerceAtLeast(18f * m.dpScale)
                    } else {
                        6f * m.dpScale
                    }
                    views.setViewPadding(
                        R.id.circle_center_hit,
                        0,
                        (padTopDp * density).roundToInt(),
                        0,
                        0
                    )
                    views.setViewLayoutWidth(R.id.circle_center_hit, m.centerR * 1.92f, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.circle_center_hit, m.centerR * 1.42f, TypedValue.COMPLEX_UNIT_DIP)
                    // In AOSP FrameLayout with Gravity.CENTER, child center shifts by EXACTLY (topMargin - bottomMargin) and (startMargin - endMargin) — 1x, NOT 2x!
                    val centerDelta = m.clockShiftDown - m.cityShiftUp
                    val centerShiftTop = centerDelta.coerceAtLeast(0f)
                    val centerShiftBot = (-centerDelta).coerceAtLeast(0f)
                    views.setViewLayoutMargin(R.id.circle_center_hit, RemoteViews.MARGIN_TOP, centerShiftTop, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.circle_center_hit, RemoteViews.MARGIN_BOTTOM, centerShiftBot, TypedValue.COMPLEX_UNIT_DIP)

                    val ringBoxDp = ((m.centerR * 0.91f) / 0.45f).coerceAtMost(min(availW, availH) * 0.98f)
                    views.setViewLayoutWidth(R.id.flip_seconds_ring, ringBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.flip_seconds_ring, ringBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.flip_seconds_ring, RemoteViews.MARGIN_TOP, centerShiftTop, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.flip_seconds_ring, RemoteViews.MARGIN_BOTTOM, centerShiftBot, TypedValue.COMPLEX_UNIT_DIP)

                    val cloudBoxW = (m.centerR * 1.62f).coerceAtLeast(92f)
                    val cloudBoxH = (m.centerR * 0.78f).coerceAtLeast(44f)
                    val cloudShiftDelta = centerDelta - (m.centerR * 0.30f)
                    views.setViewLayoutWidth(R.id.flip_clouds_fx, cloudBoxW, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.flip_clouds_fx, cloudBoxH, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.flip_clouds_fx, RemoteViews.MARGIN_TOP, cloudShiftDelta.coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.flip_clouds_fx, RemoteViews.MARGIN_BOTTOM, (-cloudShiftDelta).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)

                    val rainBoxDp = ((m.centerR * 0.91f) / 0.44f).coerceAtMost(min(availW, availH) * 0.98f)
                    views.setViewLayoutWidth(R.id.flip_rain_fx, rainBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.flip_rain_fx, rainBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.flip_rain_fx, RemoteViews.MARGIN_TOP, centerShiftTop, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.flip_rain_fx, RemoteViews.MARGIN_BOTTOM, centerShiftBot, TypedValue.COMPLEX_UNIT_DIP)

                    val stormBoxW = (m.centerR * 2.0f).coerceAtLeast(110f)
                    val stormBoxH = (m.centerR * 1.33f).coerceAtLeast(74f)
                    views.setViewLayoutWidth(R.id.flip_storm_fx, stormBoxW, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.flip_storm_fx, stormBoxH, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.flip_storm_fx, RemoteViews.MARGIN_TOP, centerShiftTop, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.flip_storm_fx, RemoteViews.MARGIN_BOTTOM, centerShiftBot, TypedValue.COMPLEX_UNIT_DIP)

                    // Scale sun rays cleanly in sync with enlarged/shrunken 3D weather icon & prevent top-edge clip
                    val sunBoxDp = (84f * m.iconScale.coerceIn(0.75f, 1.45f) * m.centerGrow * m.dpScale)
                        .coerceAtMost((m.centerR - m.wCyOffset) * 1.95f)
                    views.setViewLayoutWidth(R.id.prog_sun_rays, sunBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.prog_sun_rays, sunBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_sun_rays, RemoteViews.MARGIN_START, 0f, TypedValue.COMPLEX_UNIT_DIP)
                    val sunDeltaY = centerDelta - m.wCyOffset
                    views.setViewLayoutMargin(R.id.prog_sun_rays, RemoteViews.MARGIN_TOP, sunDeltaY.coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_sun_rays, RemoteViews.MARGIN_BOTTOM, (-sunDeltaY).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)

                    // Scale battery charging / low-battery orbit ring in exact sync with WidgetArtworkRenderer dynamic battery icon
                    val maxBattH = (m.crescentW * 0.64f).coerceAtLeast(28f * m.dpScale)
                    val battHRaw = (46f * m.dpScale * m.iconScale).coerceIn(30f * m.dpScale, min(66f * m.dpScale, maxBattH))
                    val battWRaw = battHRaw * 0.62f
                    val estPctW = (if (battery.isCharging) 32f else 25f) * m.dpScale
                    val totalBattGroupW = estPctW + 3.5f * m.dpScale + battWRaw
                    val minRightLeft = m.cx + m.centerR + 4.5f * m.dpScale
                    val maxRightRight = m.rx + m.sideR - 4f * m.dpScale
                    val idealBattLeft = m.rightCrescentX - totalBattGroupW * 0.5f
                    val battGroupLeft = if (m.overlapsCenter) {
                        idealBattLeft.coerceAtLeast(minRightLeft).coerceAtMost((maxRightRight - totalBattGroupW).coerceAtLeast(minRightLeft))
                    } else {
                        idealBattLeft
                    }
                    val battOffsetX = (battGroupLeft + estPctW + 3.5f * m.dpScale + battWRaw * 0.5f) - m.cx
                    val battOrbitDp = (battHRaw + 16f * m.dpScale) / 0.8125f
                    val battDelta = centerDelta - 4f * m.dpScale
                    val battShiftTop = battDelta.coerceAtLeast(0f)
                    val battShiftBot = (-battDelta).coerceAtLeast(0f)

                    views.setViewLayoutWidth(R.id.prog_battery_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.prog_battery_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_orbit, RemoteViews.MARGIN_START, battOffsetX, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_orbit, RemoteViews.MARGIN_TOP, battShiftTop, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_orbit, RemoteViews.MARGIN_BOTTOM, battShiftBot, TypedValue.COMPLEX_UNIT_DIP)

                    views.setViewLayoutWidth(R.id.prog_battery_low_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.prog_battery_low_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_low_orbit, RemoteViews.MARGIN_START, battOffsetX, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_low_orbit, RemoteViews.MARGIN_TOP, battShiftTop, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_low_orbit, RemoteViews.MARGIN_BOTTOM, battShiftBot, TypedValue.COMPLEX_UNIT_DIP)

                    views.setViewLayoutWidth(R.id.prog_battery_yellow_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.prog_battery_yellow_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_yellow_orbit, RemoteViews.MARGIN_START, battOffsetX, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_yellow_orbit, RemoteViews.MARGIN_TOP, battShiftTop, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_yellow_orbit, RemoteViews.MARGIN_BOTTOM, battShiftBot, TypedValue.COMPLEX_UNIT_DIP)

                    // Sync interactive pin, palette & bottom-bar hitboxes to exact circle coordinates (1x margin offset!)
                    val toggleOffsetY = m.centerR - 11f * m.dpScale - shiftY
                    views.setViewLayoutWidth(R.id.btn_toggle_sides, 88f * m.dpScale, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.btn_toggle_sides, 36f * m.dpScale, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_toggle_sides, RemoteViews.MARGIN_TOP, toggleOffsetY.coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_toggle_sides, RemoteViews.MARGIN_BOTTOM, (-toggleOffsetY).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)

                    val pinShiftFromCenter = (m.cx - m.pinX).coerceAtLeast(0f)
                    val sideOffsetY = m.btnOffsetY - shiftY
                    val sideHitSize = maxOf(34f * m.dpScale, m.paletteIconBase + 16f * m.dpScale)
                    views.setViewLayoutWidth(R.id.btn_location_pin, sideHitSize, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.btn_location_pin, sideHitSize, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_location_pin, RemoteViews.MARGIN_END, pinShiftFromCenter, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_location_pin, RemoteViews.MARGIN_TOP, sideOffsetY.coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_location_pin, RemoteViews.MARGIN_BOTTOM, (-sideOffsetY).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)

                    views.setViewLayoutWidth(R.id.btn_cycle_palette, sideHitSize, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.btn_cycle_palette, sideHitSize, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_cycle_palette, RemoteViews.MARGIN_START, pinShiftFromCenter, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_cycle_palette, RemoteViews.MARGIN_TOP, sideOffsetY.coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_cycle_palette, RemoteViews.MARGIN_BOTTOM, (-sideOffsetY).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
                }

                // External giant top clock (visible when clockPosition == "above")
                views.setViewVisibility(R.id.top_clock_hit, if (m.clockAbove) View.VISIBLE else View.GONE)
                for (tid in allTopClockIds) {
                    val isSelected = m.clockAbove && tid == activeTopClockId
                    views.setViewVisibility(tid, if (isSelected) View.VISIBLE else View.GONE)
                    if (isSelected) {
                        views.setCharSequence(tid, "setFormat12Hour", timeFormat)
                        views.setCharSequence(tid, "setFormat24Hour", timeFormat)
                        views.setTextViewTextSize(tid, TypedValue.COMPLEX_UNIT_DIP, m.topClockFontPx.coerceIn(22f, 110f))
                        views.setTextColor(tid, textColor)
                    }
                }
                views.setViewVisibility(R.id.top_seconds, if (m.clockAbove && s.showSeconds) View.VISIBLE else View.GONE)
                if (m.clockAbove && s.showSeconds) {
                    views.setTextViewTextSize(R.id.top_seconds, TypedValue.COMPLEX_UNIT_DIP, (m.topClockFontPx * 0.42f).coerceIn(12f, 40f))
                    views.setTextColor(R.id.top_seconds, secTextColor)
                }

                // Inner center clock (hidden when clockPosition == "above")
                for (cid in allClockIds) {
                    val isSelected = !m.clockAbove && cid == activeClockId
                    views.setViewVisibility(cid, if (isSelected) View.VISIBLE else View.GONE)
                    if (isSelected) {
                        views.setCharSequence(cid, "setFormat12Hour", timeFormat)
                        views.setCharSequence(cid, "setFormat24Hour", timeFormat)
                        views.setTextViewTextSize(cid, TypedValue.COMPLEX_UNIT_DIP, clockDp)
                        views.setTextColor(cid, textColor)
                    }
                }

                views.setViewVisibility(R.id.widget_seconds, if (!m.clockAbove && s.showSeconds) View.VISIBLE else View.GONE)
                if (!m.clockAbove && s.showSeconds) {
                    views.setTextViewTextSize(R.id.widget_seconds, TypedValue.COMPLEX_UNIT_DIP, secDp)
                    views.setTextColor(R.id.widget_seconds, secTextColor)
                }

                views.setViewVisibility(R.id.widget_date, if (s.showDate) View.VISIBLE else View.GONE)
                views.setTextViewTextSize(R.id.widget_date, TypedValue.COMPLEX_UNIT_DIP, dateDp)
                views.setTextColor(R.id.widget_date, textColor)

                // Any non-button tap on the widget opens HoraWidget Studio settings
                val studioPending = buildStudioPendingIntent(context, id)
                views.setOnClickPendingIntent(R.id.widget_root, studioPending)
                views.setOnClickPendingIntent(R.id.img_widget_canvas, studioPending)
                views.setOnClickPendingIntent(R.id.circle_center_hit, studioPending)
                views.setOnClickPendingIntent(R.id.top_clock_hit, studioPending)
                views.setOnClickPendingIntent(R.id.btn_location_pin, studioPending)

                // Bottom center bar toggles 3-circle vs 1-circle directly on the home screen
                val toggleSidesIntent = Intent(context, ClockWidgetProvider::class.java).apply {
                    action = ACTION_TOGGLE_SIDES
                }
                val toggleSidesPending = PendingIntent.getBroadcast(
                    context,
                    4411,
                    toggleSidesIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.btn_toggle_sides, toggleSidesPending)

                // 3D palette cycles dial theme directly on the home screen
                val cyclePaletteIntent = Intent(context, ClockWidgetProvider::class.java).apply {
                    action = ACTION_CYCLE_PALETTE
                }
                val cyclePalettePending = PendingIntent.getBroadcast(
                    context,
                    4412,
                    cyclePaletteIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.btn_cycle_palette, cyclePalettePending)

                manager.updateAppWidget(id, views)
                } catch (_: Throwable) {
                    // Protect launcher IPC and concurrent resizes from aborting other widget instances.
                }
            }
        }

        private fun scheduleNextTick(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, ClockWidgetProvider::class.java).apply {
                action = ACTION_TICK
            }
            val pending = PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val s = WidgetPrefs.load(context)
            val prefs = context.getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
            val condition = WidgetPrefs.resolveWeatherCondition(
                s.weatherEffectMode,
                prefs.getInt(WidgetPrefs.KEY_WEATHER_CODE, 2)
            )
            val isRadarTelemetryMode = s.styleMode == "radarpro" || s.styleMode == "radarglow"
            val animateFast = (s.ringMode == "minute" && s.animRing) ||
                s.animCharging3d ||
                (isRadarTelemetryMode && s.showSides && s.animIcons3d) ||
                (s.animWeatherFx && (condition == "rain" || condition == "storm" || condition == "sun" || condition == "cloud"))

            val speedPct = s.radarSpeedPercent.coerceIn(25, 1200)
            val isRadarTelemetry = isRadarTelemetryMode && s.animRing
            val useFastNativeRadar = (s.styleMode == "radar" || s.styleMode == "radarpro" || s.styleMode == "radarglow") && s.animRing && speedPct != 100
            val nowMs = System.currentTimeMillis()
            val msToNextMinute = (60_000L - (nowMs % 60_000L)).coerceAtLeast(1000L)
            val delayMs = if (useFastNativeRadar) {
                msToNextMinute
            } else if (isRadarTelemetry) {
                5_000L
            } else if (s.ringMode == "minute" && s.animRing) {
                msToNextMinute
            } else if (animateFast) {
                60_000L
            } else {
                15 * 60 * 1000L
            }
            alarmManager.set(AlarmManager.RTC, nowMs + delayMs, pending)
        }

        private fun cancelTick(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, ClockWidgetProvider::class.java).apply {
                action = ACTION_TICK
            }
            val pending = PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pending != null) alarmManager.cancel(pending)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE_SIDES -> {
                val cur = WidgetPrefs.load(context)
                WidgetPrefs.save(context, cur.copy(showSides = !cur.showSides))
                updateAllWidgets(context)
            }
            ACTION_CYCLE_PALETTE -> {
                val cur = WidgetPrefs.load(context)
                val idx = WidgetPrefs.DIAL_SWATCHES.indexOfFirst { it.fillHex.equals(cur.fillHex, ignoreCase = true) }
                val nextSwatch = WidgetPrefs.DIAL_SWATCHES[(idx + 1) % WidgetPrefs.DIAL_SWATCHES.size]
                WidgetPrefs.save(
                    context,
                    cur.copy(
                        fillHex = nextSwatch.fillHex,
                        bezelHex = nextSwatch.bezelHex,
                        textHex = nextSwatch.textHex
                    )
                )
                updateAllWidgets(context)
            }
            ACTION_TICK,
            Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_POWER_DISCONNECTED,
            Intent.ACTION_BATTERY_LOW,
            Intent.ACTION_BATTERY_OKAY -> updateAllWidgets(context)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        renderWidgets(context, appWidgetManager, appWidgetIds)
        scheduleNextTick(context)
        fetchWeatherNow(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        renderWidgets(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelTick(context)
    }
}
