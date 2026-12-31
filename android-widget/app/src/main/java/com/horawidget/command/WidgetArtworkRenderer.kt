package com.horawidget.command

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object WidgetArtworkRenderer {

    private var cachedWeatherBmp: Bitmap? = null
    private var cachedTempBmp: Bitmap? = null
    private var cachedBatteryBmp: Bitmap? = null

    private fun getIcon(context: Context, key: String, resId: Int, size: Int): Bitmap {
        val current = when (key) {
            "weather" -> cachedWeatherBmp
            "temp" -> cachedTempBmp
            else -> cachedBatteryBmp
        }
        if (current != null && !current.isRecycled) return current
        val created = makeCircularIcon(context, resId, size)
        when (key) {
            "weather" -> cachedWeatherBmp = created
            "temp" -> cachedTempBmp = created
            else -> cachedBatteryBmp = created
        }
        return created
    }

    private fun makeCircularIcon(context: Context, resId: Int, size: Int): Bitmap {
        return try {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val src = BitmapFactory.decodeResource(context.resources, resId, opts)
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
                color = Color.argb(72, 255, 255, 255)
            }
            canvas.drawCircle(r, r, r - 2f, rim)
            out
        } catch (_: Throwable) {
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        }
    }

    fun render(
        context: Context,
        canvas: Canvas,
        width: Float,
        height: Float,
        settings: StudioSettings,
        batteryPercent: Int,
        isCharging: Boolean,
        tempText: String,
        maxText: String,
        minText: String,
        weatherCode: Int,
        drawClockTimeAndDate: Boolean,
        formattedTime: String = "",
        formattedDate: String = "",
        timeSecProgress: Float? = null,
        animTimeSeconds: Double = System.currentTimeMillis() / 1000.0,
        drawSecondDot: Boolean = true,
        useNativeLauncherAnims: Boolean = false,
        drawProgressArc: Boolean = true
    ) {
        val iconScale = (settings.iconScalePercent.coerceIn(60, 160) / 100f)
        // Side circles expand smoothly along with 3D icon size so icons always have comfortable room!
        val sideGrow = if (iconScale > 1f) {
            1f + (iconScale - 1f) * 0.50f
        } else {
            1f - (1f - iconScale) * 0.14f
        }
        val rawCenterR = 92f
        val rawSideR = 64f * sideGrow
        val rawSideOffset = 94f + (rawSideR - 64f) * 0.72f
        val requiredHalfW = rawSideOffset + rawSideR + 6f
        val requiredHalfH = maxOf(rawCenterR, rawSideR) + 10f

        val baseScale = min(width / (requiredHalfW * 2f), height / (requiredHalfH * 2f))
        val sizeFactor = settings.sizeScale()
        val scale = baseScale * sizeFactor

        val cx = width / 2f
        val cy = height / 2f

        val centerR = rawCenterR * scale
        val sideR = rawSideR * scale
        val sideOffset = rawSideOffset * scale
        val lx = cx - sideOffset
        val rx = cx + sideOffset

        val fillColor = settings.resolvedFillColor()
        val bezelColor = settings.resolvedBezelColor()
        val textColor = settings.resolvedTextColor()
        val accentColor = settings.resolvedAccentColor()
        val bezelStroke = settings.bezelWidthDp * 1.15f * scale

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = bezelStroke
            color = bezelColor
        }
        val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // 1. Draw side circles inside an isolated layer, then punch out the center disk cleanly
        // so side-circle borders NEVER show through inside a transparent center circle!
        if (settings.showSides) {
            val layerSave = canvas.saveLayer(0f, 0f, width, height, null)
            if (Color.alpha(fillColor) > 0) {
                canvas.drawCircle(lx, cy, sideR, fillPaint)
                canvas.drawCircle(rx, cy, sideR, fillPaint)
            }
            if (bezelStroke > 0.1f) {
                canvas.drawCircle(lx, cy, sideR, bezelPaint)
                canvas.drawCircle(rx, cy, sideR, bezelPaint)
            }
            // Punch out exact overlap with center circle (+ half bezel stroke for crisp termination)
            val punchR = centerR + (bezelStroke * 0.25f)
            canvas.drawCircle(cx, cy, punchR, clearPaint)
            canvas.restoreToCount(layerSave)
        }

        // 2. Center circle backdrop & border
        if (Color.alpha(fillColor) > 0) {
            canvas.drawCircle(cx, cy, centerR, fillPaint)
        }
        if (bezelStroke > 0.1f) {
            canvas.drawCircle(cx, cy, centerR, bezelPaint)
        }

        // 3. Weather atmospheric effects inside the center circle (clipped strictly inside centerR)
        val condition = WidgetPrefs.resolveWeatherCondition(settings.weatherEffectMode, weatherCode)
        if (settings.showWeather && settings.animWeatherFx && (condition == "sun" || condition == "rain")) {
            drawCenterWeatherEffect(
                canvas, cx, cy, centerR - 4f * scale, scale, condition, animTimeSeconds,
                drawStaticBackdropOnly = useNativeLauncherAnims
            )
        }

        // 4. Progress ring arc inside center circle
        val cal = Calendar.getInstance()
        val isMinute = settings.ringMode == "minute"
        val progress = when (settings.ringMode) {
            "minute" -> timeSecProgress ?: ((cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f) / 60f)
            "day" -> (cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)) / 1440f
            else -> batteryPercent.coerceIn(0, 100) / 100f
        }
        val arcPad = centerR - 6f * scale
        val arcRect = RectF(cx - arcPad, cy - arcPad, cx + arcPad, cy + arcPad)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 2.6f * scale
            color = Color.argb(58, 255, 255, 255)
        }
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 3.8f * scale
            color = accentColor
        }
        val startAngle = if (isMinute) -90f else 112.5f
        val maxSweep = if (isMinute) 360f else 315f
        val sweep = maxSweep * progress.coerceIn(0f, 1f)

        canvas.drawArc(arcRect, startAngle, maxSweep, false, trackPaint)
        if (drawProgressArc) {
            canvas.drawArc(arcRect, startAngle, sweep, false, arcPaint)
        }

        if (isMinute && drawSecondDot) {
            val rad = Math.toRadians((startAngle + sweep).toDouble())
            val dx = cx + arcPad * cos(rad).toFloat()
            val dy = cy + arcPad * sin(rad).toFloat()
            val dotGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb(95, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
            }
            val dotCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = accentColor
            }
            canvas.drawCircle(dx, dy, 6.8f * scale, dotGlow)
            canvas.drawCircle(dx, dy, 4.2f * scale, dotCore)
        }

        // Shadow helper for crisp legibility on transparent backgrounds
        val isTransparent = settings.opacityPercent <= 45
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            color = textColor
            if (isTransparent) {
                setShadowLayer(6f * scale, 0f, 1.2f * scale, Color.argb(170, 0, 0, 0))
            }
        }
        val sideTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            if (isTransparent) {
                setShadowLayer(5f * scale, 0f, 1.2f * scale, Color.argb(170, 0, 0, 0))
            }
        }

        // 5. Side circles contents (Temperature & Battery + 3D Charging / Low-Battery Animation)
        if (settings.showSides) {
            // Left circle (Temperature)
            val tempX = lx - sideR * 0.44f
            val tempIconBase = (22f * scale * iconScale).coerceIn(12f * scale, 40f * scale)
            val tempFloat = if (settings.animIcons3d) (sin(animTimeSeconds * 1.8 + 1.1) * 1.8 * scale).toFloat() else 0f
            if (settings.showIcons3d) {
                val tBmp = getIcon(context, "temp", R.drawable.ic_3d_temperature, 96)
                val tCx = tempX
                val tCy = cy - 22f * scale + tempFloat
                canvas.drawBitmap(
                    tBmp,
                    null,
                    RectF(tCx - tempIconBase / 2f, tCy - tempIconBase / 2f, tCx + tempIconBase / 2f, tCy + tempIconBase / 2f),
                    bmpPaint
                )
            }
            sideTextPaint.textAlign = Paint.Align.CENTER
            sideTextPaint.textSize = 12.8f * scale
            sideTextPaint.alpha = 255
            val maxY = cy + (if (settings.showIcons3d) 12f else -2f) * scale
            canvas.drawText(maxText, tempX, maxY, sideTextPaint)
            sideTextPaint.alpha = 215
            canvas.drawText(minText, tempX, maxY + 18f * scale, sideTextPaint)
            sideTextPaint.alpha = 255

            // Right circle (Battery + 3D charging / low-battery animation)
            val battCx = rx + sideR * 0.44f
            val needsCharge = batteryPercent <= 20
            val activeChargeAnim = settings.animCharging3d && (isCharging || needsCharge || settings.previewChargingAnim)
            val energyColor = if (isCharging || settings.previewChargingAnim) {
                Color.parseColor("#34D399") // emerald charging energy
            } else {
                Color.parseColor("#FB7185") // coral low-battery alert
            }

            if (activeChargeAnim) {
                drawBattery3DAnimation(
                    canvas = canvas,
                    sideCx = rx,
                    sideCy = cy,
                    sideR = sideR - 3f * scale,
                    iconCx = battCx,
                    iconCy = cy - 12f * scale,
                    scale = scale,
                    color = energyColor,
                    animT = animTimeSeconds,
                    isChargingStyle = (isCharging || settings.previewChargingAnim),
                    drawOrbitArcs = !useNativeLauncherAnims
                )
            }

            val battIconBase = (27f * scale * iconScale).coerceIn(14f * scale, 46f * scale)
            if (settings.showIcons3d) {
                val bBmp = getIcon(context, "battery", R.drawable.ic_3d_battery, 96)
                val pulse = if (activeChargeAnim) (1.0 + sin(animTimeSeconds * 4.5) * 0.085).toFloat() else if (settings.animIcons3d) (1.0 + sin(animTimeSeconds * 2.0) * 0.03).toFloat() else 1.0f
                val tiltX = 1.0f
                val bCy = cy - 12f * scale + (if (activeChargeAnim) (sin(animTimeSeconds * 3.8) * 1.8 * scale).toFloat() else 0f)
                val halfW = (battIconBase * pulse * tiltX) / 2f
                val halfH = (battIconBase * pulse) / 2f
                canvas.drawBitmap(
                    bBmp,
                    null,
                    RectF(battCx - halfW, bCy - halfH, battCx + halfW, bCy + halfH),
                    bmpPaint
                )
            } else {
                sideTextPaint.textAlign = Paint.Align.CENTER
                sideTextPaint.textSize = 10f * scale
                sideTextPaint.alpha = 195
                canvas.drawText(if (isCharging) "CARREG." else "BAT", battCx, cy - 6f * scale, sideTextPaint)
                sideTextPaint.alpha = 255
            }

            sideTextPaint.textAlign = Paint.Align.CENTER
            sideTextPaint.textSize = 13.5f * scale
            sideTextPaint.color = if (activeChargeAnim && !isCharging && !settings.previewChargingAnim) energyColor else textColor
            val pctLabel = if (isCharging) "$batteryPercent% ⚡" else "$batteryPercent%"
            canvas.drawText(pctLabel, battCx, cy + (if (settings.showIcons3d) 24f else 16f) * scale, sideTextPaint)
            sideTextPaint.color = textColor
        }

        // 6. Center circle weather icon + city/temp
        if (settings.showWeather) {
            val weatherIconBase = (26f * scale * iconScale).coerceIn(14f * scale, 48f * scale)
            val wFloat = if (settings.animIcons3d) (sin(animTimeSeconds * 1.6) * 2.1 * scale).toFloat() else 0f
            val wCy = cy - 52f * scale + wFloat
            if (settings.showIcons3d) {
                if (condition == "sun") {
                    val haloR = weatherIconBase * (0.95f + (sin(animTimeSeconds * 2.2) * 0.08).toFloat())
                    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            cx, wCy, haloR,
                            intArrayOf(
                                Color.argb(145, 255, 214, 102),
                                Color.argb(55, 255, 178, 48),
                                Color.argb(0, 255, 178, 48)
                            ),
                            floatArrayOf(0f, 0.55f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawCircle(cx, wCy, haloR, haloPaint)
                }
                val wBmp = getIcon(context, "weather", R.drawable.ic_3d_weather, 96)
                canvas.drawBitmap(
                    wBmp,
                    null,
                    RectF(cx - weatherIconBase / 2f, wCy - weatherIconBase / 2f, cx + weatherIconBase / 2f, wCy + weatherIconBase / 2f),
                    bmpPaint
                )
            }
            textPaint.alpha = 230
            textPaint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textPaint.textSize = 11f * scale
            canvas.drawText(
                "${settings.cityName} | $tempText",
                cx,
                cy - (if (settings.showIcons3d) 24f else 36f) * scale,
                textPaint
            )
            textPaint.alpha = 255
        }

        // 7. Optional canvas time & date (used by ClockPreviewView; home-screen widget uses live TextClock!)
        if (drawClockTimeAndDate) {
            val clockSizeFactor = settings.clockScalePercent / 100f
            textPaint.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            textPaint.textSize = 46f * scale * clockSizeFactor
            textPaint.alpha = 255
            canvas.drawText(formattedTime, cx, cy + 16f * scale, textPaint)

            if (settings.showDate && formattedDate.isNotEmpty()) {
                textPaint.alpha = 216
                textPaint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                textPaint.textSize = 10.5f * scale
                canvas.drawText(formattedDate, cx, cy + 44f * scale, textPaint)
            }
        }
    }

    private fun drawCenterWeatherEffect(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        clipR: Float,
        scale: Float,
        condition: String,
        animT: Double,
        drawStaticBackdropOnly: Boolean = false
    ) {
        val clipPath = Path().apply {
            addCircle(cx, cy, clipR, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        if (condition == "sun") {
            val sunX = cx
            val sunY = cy - clipR * 0.56f
            val glowR = clipR * (1.12f + (sin(animT * 1.4) * 0.06).toFloat())
            val sunGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    sunX, sunY, glowR,
                    intArrayOf(
                        Color.argb(110, 255, 224, 130),
                        Color.argb(46, 255, 183, 77),
                        Color.argb(0, 255, 167, 38)
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(sunX, sunY, glowR, sunGlow)

            // Soft rotating golden sun rays (handled natively by ProgressBar spinner on home-screen widget)
            if (!drawStaticBackdropOnly) {
                val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeWidth = 2.0f * scale
                    color = Color.argb(62, 255, 232, 148)
                }
                val rayCount = 10
                val rotOffset = (animT * 12.0)
                for (i in 0 until rayCount) {
                    val deg = rotOffset + i * (360.0 / rayCount)
                    val rad = Math.toRadians(deg)
                    val r1 = 22f * scale
                    val r2 = (46f + (sin(animT * 2.5 + i) * 6.0).toFloat()) * scale
                    canvas.drawLine(
                        sunX + r1 * cos(rad).toFloat(),
                        sunY + r1 * sin(rad).toFloat(),
                        sunX + r2 * cos(rad).toFloat(),
                        sunY + r2 * sin(rad).toFloat(),
                        rayPaint
                    )
                }
            }
        } else if (condition == "rain") {
            // Soft cool stormy mist at top
            val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cx, cy - clipR, cx, cy + clipR * 0.4f,
                    intArrayOf(Color.argb(68, 56, 189, 248), Color.argb(0, 15, 23, 42)),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, clipR, mistPaint)

            // Animated diagonal falling raindrops (handled natively by ViewFlipper on home-screen widget)
            if (!drawStaticBackdropOnly) {
                val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                }
                val drops = 18
                for (i in 0 until drops) {
                    val seedX = ((i * 53) % 100) / 100f
                    val speed = 0.55 + ((i * 19) % 7) * 0.08
                    val phase = ((animT * speed + i * 0.29) % 1.0).toFloat()
                    val startX = cx - clipR * 0.9f + seedX * clipR * 1.85f
                    val startY = cy - clipR * 1.05f + phase * clipR * 2.15f
                    val len = (10f + (i % 3) * 5f) * scale
                    val slant = len * 0.22f
                    val alpha = (sin(phase * Math.PI).toFloat() * 145f).toInt().coerceIn(25, 160)
                    dropPaint.strokeWidth = (1.15f + (i % 2) * 0.55f) * scale
                    dropPaint.color = Color.argb(alpha, 165, 224, 255)
                    canvas.drawLine(startX, startY, startX - slant, startY + len, dropPaint)
                }
            }
        }

        canvas.restore()
    }

    private fun drawBattery3DAnimation(
        canvas: Canvas,
        sideCx: Float,
        sideCy: Float,
        sideR: Float,
        iconCx: Float,
        iconCy: Float,
        scale: Float,
        color: Int,
        animT: Double,
        isChargingStyle: Boolean,
        drawOrbitArcs: Boolean = true
    ) {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)

        // Glowing aura behind the 3D battery icon
        val pulse = 0.88f + (sin(animT * 3.8) * 0.14).toFloat()
        val auraR = 32f * scale * pulse
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                iconCx, iconCy, auraR,
                intArrayOf(Color.argb(115, r, g, b), Color.argb(0, r, g, b)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(iconCx, iconCy, auraR, auraPaint)

        // Rotating 3D energy ring orbiting right around the battery icon (handled natively by ProgressBar on home screen)
        if (drawOrbitArcs) {
            val orbR = 21f * scale * (0.96f + (sin(animT * 3.0) * 0.05).toFloat())
            val arcRect = RectF(iconCx - orbR, iconCy - orbR, iconCx + orbR, iconCy + orbR)
            val sweepStart = ((animT * (if (isChargingStyle) 130.0 else 75.0)) % 360.0).toFloat()
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = 2.6f * scale
                this.color = Color.argb((140 + (sin(animT * 4.2) * 55).toInt()).coerceIn(75, 225), r, g, b)
            }
            canvas.drawArc(arcRect, sweepStart, 115f, false, ringPaint)
            canvas.drawArc(arcRect, (sweepStart + 180f) % 360f, 65f, false, ringPaint)
        }

        // Rising 3D micro sparks when charging
        val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        for (i in 0 until 5) {
            val p = ((animT * 0.72 + i * 0.21) % 1.0).toFloat()
            val sx = iconCx + sin(i * 1.9 + animT * 2.5).toFloat() * 14f * scale
            val sy = iconCy + 14f * scale - p * 34f * scale
            val alpha = (sin(p * Math.PI).toFloat() * 190f).toInt().coerceIn(0, 210)
            sparkPaint.color = Color.argb(alpha, r, g, b)
            canvas.drawCircle(sx, sy, (1.6f + (i % 2) * 0.9f) * scale, sparkPaint)
        }
    }
}
