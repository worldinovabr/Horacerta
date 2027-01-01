package com.horawidget.command

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class ClockPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var settings: StudioSettings = WidgetPrefs.load(context)
        set(value) {
            field = value
            invalidate()
        }

    var batteryPercent: Int = 49
    var isCharging: Boolean = false
    var tempText: String = "27°"
    var currentTempC: Float = 27f
    var maxText: String = "29° ▲"
    var minText: String = "24° ▼"
    var weatherCode: Int = 2

    private val dateFmt = SimpleDateFormat("EEE d MMM", Locale("pt", "BR"))

    private val tickRunnable = object : Runnable {
        override fun run() {
            invalidate()
            postOnAnimation(this)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        removeCallbacks(tickRunnable)
        postOnAnimation(tickRunnable)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tickRunnable)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cal = Calendar.getInstance()
        val rawHour = cal.get(Calendar.HOUR_OF_DAY)
        val displayHour = if (settings.use24Hour) rawHour else (if (rawHour % 12 == 0) 12 else rawHour % 12)
        val timeText = if (settings.showSeconds) {
            String.format(Locale.getDefault(), "%d:%02d:%02d", displayHour, cal.get(Calendar.MINUTE), cal.get(Calendar.SECOND))
        } else {
            String.format(Locale.getDefault(), "%d:%02d", displayHour, cal.get(Calendar.MINUTE))
        }
        val dateText = dateFmt.format(cal.time).uppercase(Locale.getDefault()).replace(".", "")
        val secProgress = (cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f) / 60f
        val prefs = context.getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
        val windSpeedKmh = prefs.getFloat(WidgetPrefs.KEY_WIND_KMH, -1f)
        val rainProbPct = prefs.getInt(WidgetPrefs.KEY_RAIN_PROB, -1)

        WidgetArtworkRenderer.render(
            context = context,
            canvas = canvas,
            width = width.toFloat(),
            height = height.toFloat(),
            settings = settings,
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            tempText = tempText,
            maxText = maxText,
            minText = minText,
            weatherCode = weatherCode,
            drawClockTimeAndDate = true,
            formattedTime = timeText,
            formattedDate = dateText,
            timeSecProgress = secProgress,
            currentTempC = currentTempC,
            windSpeedKmh = windSpeedKmh,
            rainProbPct = rainProbPct
        )
    }
}
