package com.horawidget.command

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import kotlin.concurrent.thread
import kotlin.math.min
import kotlin.math.roundToInt

class ClockWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TICK = "com.horawidget.command.ACTION_MINUTE_TICK"
        private const val ALARM_REQUEST_CODE = 4401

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
                            "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
                    val conn = URL(urlStr).openConnection() as HttpURLConnection
                    conn.connectTimeout = 8000
                    conn.readTimeout = 8000
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()

                    val json = JSONObject(body)
                    val currentObj = json.getJSONObject("current")
                    val currentC = currentObj.getDouble("temperature_2m")
                    val weatherCode = currentObj.optInt("weather_code", 2)
                    val daily = json.getJSONObject("daily")
                    val maxC = daily.getJSONArray("temperature_2m_max").getDouble(0)
                    val minC = daily.getJSONArray("temperature_2m_min").getDouble(0)

                    fun fmt(c: Double): String {
                        val v = if (s.useFahrenheit) c * 9.0 / 5.0 + 32.0 else c
                        return "${v.roundToInt()}°"
                    }

                    context.getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE).edit()
                        .putString(WidgetPrefs.KEY_CITY, s.cityName)
                        .putString(WidgetPrefs.KEY_TEMP, fmt(currentC))
                        .putString(WidgetPrefs.KEY_MAX, fmt(maxC))
                        .putString(WidgetPrefs.KEY_MIN, fmt(minC))
                        .putInt(WidgetPrefs.KEY_WEATHER_CODE, weatherCode)
                        .apply()

                    updateAllWidgets(context)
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
            val max = prefs.getString(WidgetPrefs.KEY_MAX, "--°") ?: "--°"
            val min = prefs.getString(WidgetPrefs.KEY_MIN, "--°") ?: "--°"
            val weatherCode = prefs.getInt(WidgetPrefs.KEY_WEATHER_CODE, 2)

            // Crisp lightweight 480x282 bitmap (~540KB) keeps IPC fast and smooth on 4x2 widgets
            val bmpW = 480
            val bmpH = 282
            val canvasBmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(canvasBmp)

            val cal = Calendar.getInstance()
            val currentSecond = cal.get(Calendar.SECOND).coerceIn(0, 59)
            val secProgress = currentSecond / 60f

            val showSecondsRingAnim = s.ringMode == "minute" && s.animRing
            val condition = WidgetPrefs.resolveWeatherCondition(s.weatherEffectMode, weatherCode)
            val showRainAnim = s.showWeather && s.animWeatherFx && condition == "rain"
            val showSunAnim = s.showWeather && s.animWeatherFx && condition == "sun"
            val showChargeOrbit = s.showSides && s.animCharging3d && (battery.isCharging || s.previewChargingAnim)
            val showLowOrbit = s.showSides && s.animCharging3d && !battery.isCharging && !s.previewChargingAnim && battery.percent <= 20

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
                drawProgressArc = !showSecondsRingAnim
            )

            val sizeScale = s.sizeScale()
            val textColor = s.resolvedTextColor()
            val accentColor = s.resolvedAccentColor()
            val timeFormat = if (s.use24Hour) "H:mm" else "h:mm"
            val clockSp = 39f * sizeScale * (s.clockScalePercent / 100f)
            val dateSp = 10f * sizeScale

            val iconScale = s.iconScalePercent.coerceIn(60, 160) / 100f
            val sideGrow = if (iconScale > 1f) 1f + (iconScale - 1f) * 0.50f else 1f - (1f - iconScale) * 0.14f
            val rawCenterR = 92f
            val rawSideR = 64f * sideGrow
            val rawSideOffset = 94f + (rawSideR - 64f) * 0.72f
            val requiredHalfW = rawSideOffset + rawSideR + 6f
            val requiredHalfH = maxOf(rawCenterR, rawSideR) + 10f

            // Pre-resolve the 60 frame view IDs once per update
            val secViewIds = if (showSecondsRingAnim) {
                IntArray(60) { i ->
                    val name = if (i < 10) "sec_ring_0$i" else "sec_ring_$i"
                    context.resources.getIdentifier(name, "id", context.packageName)
                }
            } else null

            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_digital_clock)
                views.setImageViewBitmap(R.id.img_widget_canvas, canvasBmp)

                // Toggle real native launcher animations (zero AlarmManager throttling!)
                views.setViewVisibility(R.id.flip_seconds_ring, if (showSecondsRingAnim) View.VISIBLE else View.GONE)
                if (showSecondsRingAnim && secViewIds != null) {
                    // Sync directly to the exact real clock second so the colored bar fills 0..59s -> resets at :00!
                    views.setDisplayedChild(R.id.flip_seconds_ring, currentSecond)
                    for (vid in secViewIds) {
                        if (vid != 0) views.setInt(vid, "setColorFilter", accentColor)
                    }
                }
                views.setViewVisibility(R.id.flip_rain_fx, if (showRainAnim) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.prog_sun_rays, if (showSunAnim) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.prog_battery_orbit, if (showChargeOrbit) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.prog_battery_low_orbit, if (showLowOrbit) View.VISIBLE else View.GONE)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val opts = manager.getAppWidgetOptions(id)
                    val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280).toFloat().coerceAtLeast(180f)
                    val minH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160).toFloat().coerceAtLeast(110f)
                    val unitScale = min(minW / (requiredHalfW * 2f), minH / (requiredHalfH * 2f)) * sizeScale

                    val ringBoxDp = (86f * unitScale) / 0.45f
                    views.setViewLayoutWidth(R.id.flip_seconds_ring, ringBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.flip_seconds_ring, ringBoxDp, TypedValue.COMPLEX_UNIT_DIP)

                    val rainBoxDp = (86f * unitScale) / 0.43f
                    views.setViewLayoutWidth(R.id.flip_rain_fx, rainBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.flip_rain_fx, rainBoxDp, TypedValue.COMPLEX_UNIT_DIP)

                    val sunBoxDp = 82f * unitScale * iconScale.coerceIn(0.8f, 1.35f)
                    views.setViewLayoutWidth(R.id.prog_sun_rays, sunBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.prog_sun_rays, sunBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_sun_rays, RemoteViews.MARGIN_BOTTOM, 52f * unitScale, TypedValue.COMPLEX_UNIT_DIP)

                    val battOffsetX = (rawSideOffset + rawSideR * 0.44f) * unitScale
                    val battOrbitDp = (27f * iconScale + 18f) * unitScale
                    views.setViewLayoutWidth(R.id.prog_battery_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.prog_battery_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_orbit, RemoteViews.MARGIN_START, battOffsetX, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_orbit, RemoteViews.MARGIN_BOTTOM, 12f * unitScale, TypedValue.COMPLEX_UNIT_DIP)

                    views.setViewLayoutWidth(R.id.prog_battery_low_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.prog_battery_low_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_low_orbit, RemoteViews.MARGIN_START, battOffsetX, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_low_orbit, RemoteViews.MARGIN_BOTTOM, 12f * unitScale, TypedValue.COMPLEX_UNIT_DIP)
                }

                views.setCharSequence(R.id.widget_time, "setFormat12Hour", timeFormat)
                views.setCharSequence(R.id.widget_time, "setFormat24Hour", timeFormat)
                views.setTextViewTextSize(R.id.widget_time, TypedValue.COMPLEX_UNIT_SP, clockSp)
                views.setTextColor(R.id.widget_time, textColor)

                views.setViewVisibility(R.id.widget_date, if (s.showDate) View.VISIBLE else View.GONE)
                views.setTextViewTextSize(R.id.widget_date, TypedValue.COMPLEX_UNIT_SP, dateSp)
                views.setTextColor(R.id.widget_date, textColor)

                // IMPORTANT: ONLY tapping the CENTER circle opens the customization studio!
                val intent = Intent(context, MainActivity::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pending = PendingIntent.getActivity(
                    context,
                    id,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.circle_center_hit, pending)
                views.setOnClickPendingIntent(R.id.widget_time, pending)
                views.setOnClickPendingIntent(R.id.widget_date, pending)

                manager.updateAppWidget(id, views)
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
            val batt = readBatteryInfo(context)
            val animateFast = (s.ringMode == "minute" && s.animRing) ||
                (s.animCharging3d && (batt.isCharging || batt.percent <= 20 || s.previewChargingAnim)) ||
                (s.animWeatherFx && (condition == "rain" || condition == "sun"))

            val nowMs = System.currentTimeMillis()
            val msToNextMinute = (60_000L - (nowMs % 60_000L)).coerceAtLeast(1000L)
            val delayMs = if (s.ringMode == "minute" && s.animRing) {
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
