package com.horawidget.command

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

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

    var batteryPercent: Int = 56
    var tempText: String = "25°"
    var maxText: String = "27° ▲"
    var minText: String = "16° ▼"

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val sideTextPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dateFmt = SimpleDateFormat("EEE d MMM", Locale("pt", "BR"))

    private val weatherBmp: Bitmap = makeCircleBmp(R.drawable.ic_3d_weather, 96)
    private val tempBmp: Bitmap = makeCircleBmp(R.drawable.ic_3d_temperature, 84)
    private val batteryBmp: Bitmap = makeCircleBmp(R.drawable.ic_3d_battery, 96)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val tickRunnable = object : Runnable {
        override fun run() {
            invalidate()
            postDelayed(this, 60L)
        }
    }

    private fun makeCircleBmp(resId: Int, size: Int): Bitmap {
        return try {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val src = BitmapFactory.decodeResource(resources, resId, opts)
                ?: return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val scaled = Bitmap.createScaledBitmap(src, size, size, true)
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val r = size / 2f
            canvas.drawCircle(r, r, r - 2f, p)
            p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(scaled, 0f, 0f, p)
            p.xfermode = null
            val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.argb(65, 255, 255, 255)
            }
            canvas.drawCircle(r, r, r - 2f, rim)
            out
        } catch (_: Throwable) {
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        removeCallbacks(tickRunnable)
        post(tickRunnable)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tickRunnable)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val scale = min(w / 330f, h / 206f)
        val cx = w / 2f
        val cy = h / 2f

        val t = System.currentTimeMillis() / 1000.0
        val weatherFloat = (sin(t * 1.5) * 2.4 * scale).toFloat()
        val tempFloat = (sin(t * 1.8 + 1.2) * 1.8 * scale).toFloat()
        val battPulse = (1.0 + sin(t * 2.2) * 0.045).toFloat()

        val centerR = 90f * scale
        val sideR = 64f * scale
        val sideOffset = 86f * scale

        val fillColor = settings.resolvedFillColor()
        val bezelColor = settings.resolvedBezelColor()
        val textColor = settings.resolvedTextColor()
        val accentColor = settings.resolvedAccentColor()
        val bezelStroke = settings.bezelWidthDp * 1.15f * scale

        fillPaint.color = fillColor
        bezelPaint.color = bezelColor
        bezelPaint.strokeWidth = bezelStroke

        val isTransparent = settings.opacityPercent <= 35
        if (isTransparent) {
            textPaint.setShadowLayer(8f * scale, 0f, 1.5f * scale, Color.argb(150, 0, 0, 0))
            sideTextPaint.setShadowLayer(6f * scale, 0f, 1.5f * scale, Color.argb(150, 0, 0, 0))
        } else {
            textPaint.clearShadowLayer()
            sideTextPaint.clearShadowLayer()
        }

        if (settings.showSides) {
            // Left circle
            val lx = cx - sideOffset
            if (Color.alpha(fillColor) > 0) canvas.drawCircle(lx, cy, sideR, fillPaint)
            if (bezelStroke > 0.1f) canvas.drawCircle(lx, cy, sideR, bezelPaint)

            val tLeft = lx - sideR * 0.72f
            if (settings.showIcons3d) {
                val tSize = 22f * scale
                val tTop = cy - 36f * scale + tempFloat
                canvas.drawBitmap(tempBmp, null, RectF(tLeft, tTop, tLeft + tSize, tTop + tSize), bmpPaint)
            }

            sideTextPaint.color = textColor
            sideTextPaint.textSize = 13f * scale
            sideTextPaint.textAlign = Paint.Align.LEFT
            sideTextPaint.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            canvas.drawText(maxText, tLeft, cy + (if (settings.showIcons3d) 4f else -4f) * scale, sideTextPaint)
            sideTextPaint.alpha = 225
            canvas.drawText(minText, tLeft, cy + (if (settings.showIcons3d) 22f else 16f) * scale, sideTextPaint)
            sideTextPaint.alpha = 255

            // Right circle
            val rx = cx + sideOffset
            if (Color.alpha(fillColor) > 0) canvas.drawCircle(rx, cy, sideR, fillPaint)
            if (bezelStroke > 0.1f) canvas.drawCircle(rx, cy, sideR, bezelPaint)

            val bCx = rx + sideR * 0.48f
            if (settings.showIcons3d) {
                val bSize = 28f * scale * battPulse
                val bCy = cy - 12f * scale
                canvas.drawBitmap(
                    batteryBmp,
                    null,
                    RectF(bCx - bSize / 2f, bCy - bSize / 2f, bCx + bSize / 2f, bCy + bSize / 2f),
                    bmpPaint
                )
            } else {
                sideTextPaint.color = textColor
                sideTextPaint.textAlign = Paint.Align.CENTER
                sideTextPaint.textSize = 10f * scale
                sideTextPaint.alpha = 185
                canvas.drawText("BAT", bCx, cy - 6f * scale, sideTextPaint)
                sideTextPaint.alpha = 255
            }

            sideTextPaint.color = textColor
            sideTextPaint.textAlign = Paint.Align.CENTER
            sideTextPaint.textSize = 14f * scale
            canvas.drawText("$batteryPercent%", bCx, cy + (if (settings.showIcons3d) 20f else 15f) * scale, sideTextPaint)
        }

        // Center primary circle
        if (Color.alpha(fillColor) > 0) canvas.drawCircle(cx, cy, centerR, fillPaint)
        if (bezelStroke > 0.1f) canvas.drawCircle(cx, cy, centerR, bezelPaint)

        val cal = Calendar.getInstance()
        val isMinute = settings.ringMode == "minute"
        val progress = when (settings.ringMode) {
            "minute" -> (cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f) / 60f
            "day" -> (cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)) / 1440f
            else -> batteryPercent.coerceIn(0, 100) / 100f
        }

        val arcPad = centerR - 6f * scale
        val rect = RectF(cx - arcPad, cy - arcPad, cx + arcPad, cy + arcPad)

        trackPaint.color = Color.argb(56, 255, 255, 255)
        trackPaint.strokeWidth = 2.6f * scale

        arcPaint.color = accentColor
        arcPaint.strokeWidth = 3.8f * scale

        val startAngle = if (isMinute) -90f else 112.5f
        val maxSweep = if (isMinute) 360f else 315f
        val sweep = maxSweep * progress

        canvas.drawArc(rect, startAngle, maxSweep, false, trackPaint)
        canvas.drawArc(rect, startAngle, sweep, false, arcPaint)

        if (isMinute) {
            val angleRad = Math.toRadians((startAngle + sweep).toDouble())
            val dx = cx + arcPad * cos(angleRad).toFloat()
            val dy = cy + arcPad * sin(angleRad).toFloat()
            dotPaint.color = accentColor
            canvas.drawCircle(dx, dy, 4.4f * scale, dotPaint)
        }

        if (settings.showWeather) {
            if (settings.showIcons3d) {
                val wSize = 26f * scale
                val wTop = cy - 68f * scale + weatherFloat
                canvas.drawBitmap(
                    weatherBmp,
                    null,
                    RectF(cx - wSize / 2f, wTop, cx + wSize / 2f, wTop + wSize),
                    bmpPaint
                )
            }
            textPaint.color = textColor
            textPaint.alpha = 225
            textPaint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textPaint.textSize = 11f * scale
            canvas.drawText(
                "${settings.cityName} | $tempText",
                cx,
                cy - (if (settings.showIcons3d) 28f else 38f) * scale,
                textPaint
            )
        }

        val rawHour = cal.get(Calendar.HOUR_OF_DAY)
        val displayHour = if (settings.use24Hour) rawHour else (if (rawHour % 12 == 0) 12 else rawHour % 12)
        val min = cal.get(Calendar.MINUTE)
        val timeText = String.format(Locale.getDefault(), "%d:%02d", displayHour, min)
        val sizeFactor = settings.clockScalePercent / 100f
        textPaint.color = textColor
        textPaint.alpha = 255
        textPaint.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
        textPaint.textSize = 48f * scale * sizeFactor
        canvas.drawText(timeText, cx, cy + 16f * scale, textPaint)

        if (settings.showDate) {
            val dateText = dateFmt.format(cal.time).uppercase(Locale.getDefault()).replace(".", "")
            textPaint.alpha = 212
            textPaint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textPaint.textSize = 10.5f * scale
            canvas.drawText(dateText, cx, cy + 44f * scale, textPaint)
        }
    }
}
