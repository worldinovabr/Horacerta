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
import kotlin.math.sqrt

class ClockWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TICK = "com.horawidget.command.ACTION_MINUTE_TICK"
        const val ACTION_TOGGLE_SIDES = "com.horawidget.command.ACTION_TOGGLE_SIDES"
        const val ACTION_CYCLE_PALETTE = "com.horawidget.command.ACTION_CYCLE_PALETTE"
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
                        .putFloat(WidgetPrefs.KEY_CURRENT_TEMP_C, currentC.toFloat())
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
            val currentTempC = prefs.getFloat(WidgetPrefs.KEY_CURRENT_TEMP_C, 24f)
            val max = prefs.getString(WidgetPrefs.KEY_MAX, "--°") ?: "--°"
            val min = prefs.getString(WidgetPrefs.KEY_MIN, "--°") ?: "--°"
            val weatherCode = prefs.getInt(WidgetPrefs.KEY_WEATHER_CODE, 2)

            val iconScale = s.iconScalePercent.coerceIn(60, 160) / 100f
            val clockFactor = s.clockScalePercent.coerceIn(75, 165) / 100f
            val cityFontFactor = s.cityFontScalePercent.coerceIn(80, 180) / 100f
            val centerGrow = if (clockFactor > 1f) 1f + (clockFactor - 1f) * 0.95f else 1f - (1f - clockFactor) * 0.30f
            val sideGrow = if (iconScale > 1f) 1f + (iconScale - 1f) * 0.50f else 1f - (1f - iconScale) * 0.14f
            val spread = s.sideSpread.coerceIn(0, 48).toFloat()
            val cityBelow = s.showWeather && s.cityPosition == "below"
            val rawCenterR = 92f * centerGrow
            val rawSideR = 62f * sideGrow
            val rawSideOffset = 98f + (rawCenterR - 92f) * 0.98f + (rawSideR - 62f) * 0.72f + spread
            val cityExtraH = if (cityBelow) (20f * cityFontFactor + 6f) else 2f
            val requiredHalfW = if (s.showSides) rawSideOffset + rawSideR + 2f else rawCenterR + 2f
            val requiredHalfH = (if (s.showSides) maxOf(rawCenterR, rawSideR) else rawCenterR) + cityExtraH

            // Match bitmap aspect ratio to the active model bounds so fitCenter scale == unitScale!
            val bmpMax = 520
            val bmpW: Int
            val bmpH: Int
            if (requiredHalfW >= requiredHalfH) {
                bmpW = bmpMax
                bmpH = (bmpMax * (requiredHalfH / requiredHalfW)).roundToInt().coerceAtLeast(160)
            } else {
                bmpH = bmpMax
                bmpW = (bmpMax * (requiredHalfW / requiredHalfH)).roundToInt().coerceAtLeast(160)
            }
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
                drawProgressArc = !showSecondsRingAnim,
                currentTempC = currentTempC
            )

            val sizeScale = s.sizeScale()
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
                "mono" -> 0.42f
                "fraunces" -> 0.44f
                "antonio" -> 0.52f
                else -> 0.47f
            } * (if (s.showSeconds) 0.78f else 1.0f)
            val fallbackClockDp = (if (s.showSeconds) 30f else 36f) * sizeScale * (0.85f + 0.15f * clockFactor)
            val fallbackSecDp = (fallbackClockDp * 0.42f).coerceIn(9f, 22f)
            val fallbackDateDp = 9.8f * sizeScale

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

            val wCyOffsetRaw = 52f * centerGrow - (iconScale - 1f).coerceAtLeast(0f) * 5f
            val overlapsCenter = (rawSideOffset - rawSideR) < (rawCenterR - 4f)
            val rightCrescentRaw = if (overlapsCenter) {
                ((rawSideOffset + rawSideR) + rawCenterR) / 2f
            } else {
                rawSideOffset
            }
            val crescentWRaw = if (overlapsCenter) (rawSideOffset + rawSideR - rawCenterR).coerceAtLeast(44f) else rawSideR * 1.85f
            val battIconRaw = (42f * iconScale).coerceIn(26f, min(60f, (crescentWRaw * 0.56f).coerceAtLeast(24f)))
            val estPctWRaw = (if (battery.isCharging) 34f else 26f).coerceAtMost(crescentWRaw * 0.44f)
            val battCenterXFromCenterRaw = rightCrescentRaw + (estPctWRaw + 3.5f) * 0.5f
            val battCenterYOffsetRaw = 4f
            val paletteIconRaw = (19f * iconScale).coerceIn(12f, 32f)
            val btnOffsetYRaw = (rawSideR - maxOf(16f, paletteIconRaw * 0.85f)).coerceAtLeast(0f)
            val pinShiftFromCenterRaw = if (overlapsCenter) {
                val leftOuter = -rawSideOffset - sqrt((rawSideR * rawSideR - btnOffsetYRaw * btnOffsetYRaw).coerceAtLeast(0f))
                val centerLeft = -sqrt((rawCenterR * rawCenterR - btnOffsetYRaw * btnOffsetYRaw).coerceAtLeast(0f))
                -((leftOuter + centerLeft) / 2f)
            } else {
                rawSideOffset
            }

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

                views.setViewVisibility(R.id.btn_location_pin, if (s.showSides) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.btn_cycle_palette, if (s.showSides) View.VISIBLE else View.GONE)

                var clockDp = fallbackClockDp
                var secDp = fallbackSecDp
                var dateDp = fallbackDateDp

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val opts = manager.getAppWidgetOptions(id)
                    val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    val availW = if (isLandscape) {
                        opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280))
                    } else {
                        opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280)
                    }.toFloat().coerceAtLeast(180f)
                    val availH = if (isLandscape) {
                        opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160)
                    } else {
                        opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160))
                    }.toFloat().coerceAtLeast(110f)
                    val unitScale = min(availW / (requiredHalfW * 2f), availH / (requiredHalfH * 2f)) * sizeScale
                    val renderedCenterR = rawCenterR * unitScale

                    // Lock time/seconds/date DP strictly to the rendered center circle radius so digits NEVER overflow
                    // (even with big clockScale or large Android system font settings!)
                    clockDp = (renderedCenterR * fontClockRatio).coerceIn(18f, 64f)
                    secDp = (clockDp * 0.42f).coerceIn(9f, 26f)
                    dateDp = (renderedCenterR * 0.108f).coerceIn(8.5f, 14f)

                    // Scale center hit/clock box along with enlarged center circle so big fonts never wrap or clip
                    views.setViewLayoutWidth(R.id.circle_center_hit, renderedCenterR * 1.92f, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.circle_center_hit, renderedCenterR * 1.42f, TypedValue.COMPLEX_UNIT_DIP)

                    val ringBoxDp = (renderedCenterR * 0.935f) / 0.45f
                    views.setViewLayoutWidth(R.id.flip_seconds_ring, ringBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.flip_seconds_ring, ringBoxDp, TypedValue.COMPLEX_UNIT_DIP)

                    val rainBoxDp = (renderedCenterR * 0.935f) / 0.43f
                    views.setViewLayoutWidth(R.id.flip_rain_fx, rainBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.flip_rain_fx, rainBoxDp, TypedValue.COMPLEX_UNIT_DIP)

                    // Scale sun rays cleanly in sync with enlarged/shrunken 3D weather icon & prevent top-edge clip
                    val sunBoxDp = (84f * iconScale.coerceIn(0.75f, 1.45f) * centerGrow * unitScale)
                        .coerceAtMost(((rawCenterR - wCyOffsetRaw) * 1.95f) * unitScale)
                    views.setViewLayoutWidth(R.id.prog_sun_rays, sunBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.prog_sun_rays, sunBoxDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_sun_rays, RemoteViews.MARGIN_BOTTOM, wCyOffsetRaw * unitScale, TypedValue.COMPLEX_UNIT_DIP)

                    // Scale battery charging / low-battery orbit ring in sync with enlarged dynamic battery icon
                    val battOffsetX = battCenterXFromCenterRaw * unitScale
                    val battOrbitDp = ((battIconRaw + 16f) / 0.8125f) * unitScale
                    views.setViewLayoutWidth(R.id.prog_battery_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.prog_battery_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_orbit, RemoteViews.MARGIN_START, battOffsetX, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_orbit, RemoteViews.MARGIN_BOTTOM, battCenterYOffsetRaw * unitScale, TypedValue.COMPLEX_UNIT_DIP)

                    views.setViewLayoutWidth(R.id.prog_battery_low_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.prog_battery_low_orbit, battOrbitDp, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_low_orbit, RemoteViews.MARGIN_START, battOffsetX, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.prog_battery_low_orbit, RemoteViews.MARGIN_BOTTOM, battCenterYOffsetRaw * unitScale, TypedValue.COMPLEX_UNIT_DIP)

                    // Sync interactive pin, palette & bottom-bar hitboxes to exact circle coordinates
                    views.setViewLayoutWidth(R.id.btn_toggle_sides, 68f * unitScale, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.btn_toggle_sides, 28f * unitScale, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_toggle_sides, RemoteViews.MARGIN_TOP, (rawCenterR - 12f) * unitScale, TypedValue.COMPLEX_UNIT_DIP)

                    val sideHitSize = maxOf(34f, paletteIconRaw + 16f) * unitScale
                    views.setViewLayoutWidth(R.id.btn_location_pin, sideHitSize, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.btn_location_pin, sideHitSize, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_location_pin, RemoteViews.MARGIN_END, pinShiftFromCenterRaw * unitScale, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_location_pin, RemoteViews.MARGIN_TOP, btnOffsetYRaw * unitScale, TypedValue.COMPLEX_UNIT_DIP)

                    views.setViewLayoutWidth(R.id.btn_cycle_palette, sideHitSize, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(R.id.btn_cycle_palette, sideHitSize, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_cycle_palette, RemoteViews.MARGIN_START, pinShiftFromCenterRaw * unitScale, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutMargin(R.id.btn_cycle_palette, RemoteViews.MARGIN_TOP, btnOffsetYRaw * unitScale, TypedValue.COMPLEX_UNIT_DIP)
                }

                for (cid in allClockIds) {
                    val isSelected = cid == activeClockId
                    views.setViewVisibility(cid, if (isSelected) View.VISIBLE else View.GONE)
                    if (isSelected) {
                        views.setCharSequence(cid, "setFormat12Hour", timeFormat)
                        views.setCharSequence(cid, "setFormat24Hour", timeFormat)
                        views.setTextViewTextSize(cid, TypedValue.COMPLEX_UNIT_DIP, clockDp)
                        views.setTextColor(cid, textColor)
                    }
                }

                views.setViewVisibility(R.id.widget_seconds, if (s.showSeconds) View.VISIBLE else View.GONE)
                if (s.showSeconds) {
                    views.setTextViewTextSize(R.id.widget_seconds, TypedValue.COMPLEX_UNIT_DIP, secDp)
                    views.setTextColor(R.id.widget_seconds, secTextColor)
                }

                views.setViewVisibility(R.id.widget_date, if (s.showDate) View.VISIBLE else View.GONE)
                views.setTextViewTextSize(R.id.widget_date, TypedValue.COMPLEX_UNIT_DIP, dateDp)
                views.setTextColor(R.id.widget_date, textColor)

                // Center circle & location pin open HoraWidget Studio
                val studioIntent = Intent(context, MainActivity::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val studioPending = PendingIntent.getActivity(
                    context,
                    id,
                    studioIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.circle_center_hit, studioPending)
                views.setOnClickPendingIntent(activeClockId, studioPending)
                views.setOnClickPendingIntent(R.id.widget_date, studioPending)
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
