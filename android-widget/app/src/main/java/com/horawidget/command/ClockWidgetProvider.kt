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
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.os.BatteryManager
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import kotlin.concurrent.thread
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class ClockWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TICK = "com.horawidget.command.ACTION_MINUTE_TICK"
        private const val ALARM_REQUEST_CODE = 4401

        private var cachedWeatherBmp: Bitmap? = null
        private var cachedTempBmp: Bitmap? = null
        private var cachedBatteryBmp: Bitmap? = null

        private fun getCachedIcon(context: Context, key: String, resId: Int, size: Int): Bitmap {
            val existing = when (key) {
                "weather" -> cachedWeatherBmp
                "temp" -> cachedTempBmp
                else -> cachedBatteryBmp
            }
            if (existing != null && !existing.isRecycled) return existing
            val bmp = createCircularIcon(context, resId, size)
            when (key) {
                "weather" -> cachedWeatherBmp = bmp
                "temp" -> cachedTempBmp = bmp
                else -> cachedBatteryBmp = bmp
            }
            return bmp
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
                            "&current=temperature_2m&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
                    val conn = URL(urlStr).openConnection() as HttpURLConnection
                    conn.connectTimeout = 8000
                    conn.readTimeout = 8000
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()

                    val json = JSONObject(body)
                    val currentC = json.getJSONObject("current").getDouble("temperature_2m")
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
                        .apply()

                    updateAllWidgets(context)
                } catch (_: Exception) {
                    // Keep cached values when offline.
                } finally {
                    onComplete?.invoke()
                }
            }
        }

        private fun renderWidgets(
            context: Context,
            manager: AppWidgetManager,
            ids: IntArray
        ) {
            val prefs = context.getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
            val s = WidgetPrefs.load(context)

            val fillColor = s.resolvedFillColor()
            val bezelColor = s.resolvedBezelColor()
            val textColor = s.resolvedTextColor()
            val accentColor = s.resolvedAccentColor()

            val battery = readBatteryPercent(context)
            val temp = prefs.getString(WidgetPrefs.KEY_TEMP, "--°") ?: "--°"
            val max = prefs.getString(WidgetPrefs.KEY_MAX, "--°") ?: "--°"
            val min = prefs.getString(WidgetPrefs.KEY_MIN, "--°") ?: "--°"

            val centerBg = drawCircleBackground(280, fillColor, bezelColor, s.bezelWidthDp * 2.2f)
            val sideBg = drawCircleBackground(220, fillColor, bezelColor, s.bezelWidthDp * 2.2f)

            val cal = Calendar.getInstance()
            val isMinute = s.ringMode == "minute"
            val progress = when (s.ringMode) {
                "minute" -> cal.get(Calendar.SECOND) / 60f
                "day" -> (cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)) / 1440f
                else -> battery.coerceIn(0, 100) / 100f
            }
            val arcBitmap = drawProgressArc(progress, accentColor, isMinute)

            val weatherIconBmp = if (s.showIcons3d && s.showWeather) {
                getCachedIcon(context, "weather", R.drawable.ic_3d_weather, 96)
            } else null
            val tempIconBmp = if (s.showIcons3d && s.showSides) {
                getCachedIcon(context, "temp", R.drawable.ic_3d_temperature, 84)
            } else null
            val batteryIconBmp = if (s.showIcons3d && s.showSides) {
                getCachedIcon(context, "battery", R.drawable.ic_3d_battery, 96)
            } else null

            val timeFormat = if (s.use24Hour) "H:mm" else "h:mm"
            val clockSp = 40f * (s.clockScalePercent / 100f)

            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_digital_clock)
                views.setImageViewBitmap(R.id.img_bg_center, centerBg)
                views.setImageViewBitmap(R.id.img_bg_left, sideBg)
                views.setImageViewBitmap(R.id.img_bg_right, sideBg)
                views.setImageViewBitmap(R.id.img_battery_arc, arcBitmap)

                views.setViewVisibility(R.id.circle_left, if (s.showSides) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.circle_right, if (s.showSides) View.VISIBLE else View.GONE)

                views.setViewVisibility(
                    R.id.img_icon_weather,
                    if (s.showWeather && s.showIcons3d) View.VISIBLE else View.GONE
                )
                views.setViewVisibility(R.id.txt_city_temp, if (s.showWeather) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.widget_date, if (s.showDate) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.img_icon_temp, if (s.showIcons3d) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.img_icon_battery, if (s.showIcons3d) View.VISIBLE else View.GONE)

                if (weatherIconBmp != null) views.setImageViewBitmap(R.id.img_icon_weather, weatherIconBmp)
                if (tempIconBmp != null) views.setImageViewBitmap(R.id.img_icon_temp, tempIconBmp)
                if (batteryIconBmp != null) views.setImageViewBitmap(R.id.img_icon_battery, batteryIconBmp)

                views.setCharSequence(R.id.widget_time, "setFormat12Hour", timeFormat)
                views.setCharSequence(R.id.widget_time, "setFormat24Hour", timeFormat)
                views.setTextViewTextSize(R.id.widget_time, TypedValue.COMPLEX_UNIT_SP, clockSp)

                views.setTextColor(R.id.widget_time, textColor)
                views.setTextColor(R.id.widget_date, textColor)
                views.setTextColor(R.id.txt_city_temp, textColor)
                views.setTextColor(R.id.txt_temp_max, textColor)
                views.setTextColor(R.id.txt_temp_min, textColor)
                views.setTextColor(R.id.txt_battery_pct, textColor)

                views.setTextViewText(R.id.txt_battery_pct, "$battery%")
                views.setTextViewText(R.id.txt_temp_max, "$max ▲")
                views.setTextViewText(R.id.txt_temp_min, "$min ▼")
                views.setTextViewText(R.id.txt_city_temp, "${s.cityName} | $temp")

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
                views.setOnClickPendingIntent(R.id.widget_root, pending)
                views.setOnClickPendingIntent(R.id.circle_center, pending)
                views.setOnClickPendingIntent(R.id.circle_left, pending)
                views.setOnClickPendingIntent(R.id.circle_right, pending)
                views.setOnClickPendingIntent(R.id.widget_time, pending)
                manager.updateAppWidget(id, views)
            }
        }

        private fun createCircularIcon(context: Context, resId: Int, size: Int): Bitmap {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val src = BitmapFactory.decodeResource(context.resources, resId, opts)
                ?: return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val scaled = Bitmap.createScaledBitmap(src, size, size, true)
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val r = size / 2f
            canvas.drawCircle(r, r, r - 2f, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(scaled, 0f, 0f, paint)
            paint.xfermode = null

            val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.argb(65, 255, 255, 255)
            }
            canvas.drawCircle(r, r, r - 2f, rim)
            return out
        }

        private fun readBatteryPercent(context: Context): Int {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val status = context.registerReceiver(null, filter) ?: return 50
            val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            return if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else 50
        }

        private fun drawCircleBackground(
            size: Int,
            fillColor: Int,
            bezelColor: Int,
            strokeWidth: Float
        ): Bitmap {
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val cx = size / 2f
            val cy = size / 2f
            val safeStroke = strokeWidth.coerceAtLeast(0f)
            val radius = (size / 2f) - safeStroke - 1f

            if (Color.alpha(fillColor) > 0) {
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = fillColor
                }
                canvas.drawCircle(cx, cy, radius, fillPaint)
            }

            if (safeStroke > 0.2f) {
                val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    this.strokeWidth = safeStroke
                    color = bezelColor
                }
                canvas.drawCircle(cx, cy, radius, bezelPaint)
            }
            return bmp
        }

        private fun drawProgressArc(
            progress: Float,
            accentColor: Int,
            isMinuteMode: Boolean
        ): Bitmap {
            val size = 360
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val cx = size / 2f
            val cy = size / 2f
            val stroke = 7f
            val pad = 22f
            val radius = (size / 2f) - pad
            val rect = RectF(pad, pad, size - pad, size - pad)

            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                color = Color.argb(54, 255, 255, 255)
                strokeCap = Paint.Cap.ROUND
            }
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke + 3f
                color = accentColor
                strokeCap = Paint.Cap.ROUND
            }

            val startAngle = if (isMinuteMode) -90f else 112.5f
            val maxSweep = if (isMinuteMode) 360f else 315f
            val sweep = maxSweep * progress.coerceIn(0f, 1f)

            canvas.drawArc(rect, startAngle, maxSweep, false, trackPaint)
            canvas.drawArc(rect, startAngle, sweep, false, arcPaint)

            if (isMinuteMode) {
                val rad = Math.toRadians((startAngle + sweep).toDouble())
                val dx = cx + radius * cos(rad).toFloat()
                val dy = cy + radius * sin(rad).toFloat()
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = accentColor
                }
                canvas.drawCircle(dx, dy, 8.5f, dotPaint)
            }

            return bmp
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
            val isMinute = WidgetPrefs.load(context).ringMode == "minute"
            val delayMs = if (isMinute) 5000L else 15 * 60 * 1000L
            alarmManager.set(AlarmManager.RTC, System.currentTimeMillis() + delayMs, pending)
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
        if (intent.action == ACTION_TICK) updateAllWidgets(context)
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

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelTick(context)
    }
}
