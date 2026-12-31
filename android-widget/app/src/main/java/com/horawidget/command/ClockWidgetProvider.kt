package com.horawidget.command

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.BatteryManager
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class ClockWidgetProvider : AppWidgetProvider() {

    companion object {
        private const val PREFS = "horawidget_prefs"
        private const val DEFAULT_CITY = "São Paulo"
        private const val DEFAULT_LAT = -23.5505
        private const val DEFAULT_LON = -46.6333
        private const val RING_COLOR = "#FF5AC8FA"
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateAll(context, appWidgetManager, appWidgetIds)
        fetchWeatherAsync(context)
    }

    private fun updateAll(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray
    ) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val battery = readBatteryPercent(context)
        val city = prefs.getString("city", DEFAULT_CITY) ?: DEFAULT_CITY
        val temp = prefs.getString("temp", "--°") ?: "--°"
        val max = prefs.getString("max", "--°") ?: "--°"
        val min = prefs.getString("min", "--°") ?: "--°"

        val arcBitmap = drawProgressArc(battery)

        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_digital_clock)
            views.setImageViewBitmap(R.id.img_battery_arc, arcBitmap)
            views.setTextViewText(R.id.txt_battery_pct, "$battery%")
            views.setTextViewText(R.id.txt_temp_max, "$max ▲")
            views.setTextViewText(R.id.txt_temp_min, "$min ▼")
            views.setTextViewText(R.id.txt_city_temp, "$city | $temp")

            val intent = Intent(context, MainActivity::class.java)
            val pending = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            manager.updateAppWidget(id, views)
        }
    }

    private fun readBatteryPercent(context: Context): Int {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val status = context.registerReceiver(null, filter) ?: return 50
        val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else 50
    }

    private fun drawProgressArc(percent: Int): Bitmap {
        val size = 360
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val stroke = 7f
        val pad = 18f
        val rect = RectF(pad, pad, size - pad, size - pad)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = Color.argb(46, 255, 255, 255)
            strokeCap = Paint.Cap.ROUND
        }
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke + 2f
            color = Color.parseColor(RING_COLOR)
            strokeCap = Paint.Cap.ROUND
        }

        val startAngle = 112.5f
        val maxSweep = 315f
        canvas.drawArc(rect, startAngle, maxSweep, false, trackPaint)
        val sweep = maxSweep * (percent.coerceIn(0, 100) / 100f)
        canvas.drawArc(rect, startAngle, sweep, false, arcPaint)
        return bmp
    }

    private fun fetchWeatherAsync(context: Context) {
        thread {
            try {
                val urlStr =
                    "https://api.open-meteo.com/v1/forecast?latitude=$DEFAULT_LAT&longitude=$DEFAULT_LON" +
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

                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString("city", DEFAULT_CITY)
                    .putString("temp", "${currentC.roundToInt()}°")
                    .putString("max", "${maxC.roundToInt()}°")
                    .putString("min", "${minC.roundToInt()}°")
                    .apply()

                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, ClockWidgetProvider::class.java)
                )
                updateAll(context, manager, ids)
            } catch (_: Exception) {
                // Keep cached weather on network error.
            }
        }
    }
}
