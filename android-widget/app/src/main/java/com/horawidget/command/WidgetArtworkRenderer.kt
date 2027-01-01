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
import kotlin.math.sqrt

object WidgetArtworkRenderer {

    private val alphaCache = HashMap<String, Bitmap>()

    private fun getAlphaIcon(context: Context, key: String, resId: Int, size: Int): Bitmap {
        val existing = alphaCache[key]
        if (existing != null && !existing.isRecycled) return existing
        val created = try {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val src = BitmapFactory.decodeResource(context.resources, resId, opts)
                ?: return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            if (src.width == size && src.height == size) src else Bitmap.createScaledBitmap(src, size, size, true)
        } catch (_: Throwable) {
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        }
        alphaCache[key] = created
        return created
    }

    internal fun getWeatherIconForState(context: Context, effectMode: String, weatherCode: Int): Bitmap {
        val key = when {
            effectMode == "sun" -> "sun"
            effectMode == "rain" -> "rain"
            effectMode == "storm" -> "storm"
            weatherCode in setOf(0, 1) -> "sun"
            weatherCode == 2 -> "partly"
            weatherCode in setOf(95, 96, 99) -> "storm"
            weatherCode in setOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86) -> "rain"
            else -> "cloud"
        }
        val resId = when (key) {
            "sun" -> R.drawable.ic_3d_sun_alpha
            "partly" -> R.drawable.ic_3d_weather_alpha
            "rain" -> R.drawable.ic_3d_rain_alpha
            "storm" -> R.drawable.ic_3d_storm_alpha
            else -> R.drawable.ic_3d_cloud_alpha
        }
        return getAlphaIcon(context, "w_$key", resId, 144)
    }

    internal fun getWeatherIcon(context: Context): Bitmap =
        getAlphaIcon(context, "w_partly", R.drawable.ic_3d_weather_alpha, 144)

    internal fun getWindIcon(context: Context): Bitmap =
        getAlphaIcon(context, "wind", R.drawable.ic_3d_wind_alpha, 96)

    internal fun getRainIcon(context: Context): Bitmap =
        getAlphaIcon(context, "rain_badge", R.drawable.ic_3d_rain_alpha, 96)

    internal fun getMoonIcon(context: Context): Bitmap =
        getAlphaIcon(context, "moon", R.drawable.ic_3d_moon_alpha, 96)

    internal fun getPaletteIcon(context: Context): Bitmap =
        getAlphaIcon(context, "palette", R.drawable.ic_3d_palette_alpha, 112)

    data class WidgetLayoutMetrics(
        val dpScale: Float,
        val centerGrow: Float,
        val iconScale: Float,
        val cityFontFactor: Float,
        val cx: Float,
        val cy: Float,
        val cityShiftUp: Float,
        val centerR: Float,
        val sideR: Float,
        val sideOffset: Float,
        val lx: Float,
        val rx: Float,
        val overlapsCenter: Boolean,
        val leftCrescentX: Float,
        val rightCrescentX: Float,
        val crescentW: Float,
        val pinX: Float,
        val palX: Float,
        val btnOffsetY: Float,
        val btnY: Float,
        val wCyOffset: Float,
        val paletteIconBase: Float,
        val cityTextPx: Float,
        val clockAbove: Boolean,
        val clockShiftDown: Float,
        val clockReserve: Float,
        val topClockFontPx: Float,
        val topClockBottomY: Float
    )

    fun computeLayout(
        width: Float,
        height: Float,
        settings: StudioSettings
    ): WidgetLayoutMetrics {
        val sizeFactor = settings.sizeScale()
        val effW = width * sizeFactor
        val effH = height * sizeFactor
        val dpScale = (effH / 190f).coerceAtLeast(0.1f)

        val clockAbove = settings.clockPosition == "above"
        val iconScale = settings.iconScalePercent.coerceIn(60, 220) / 100f
        val clockFactor = settings.clockScalePercent.coerceIn(75, if (clockAbove) 300 else 260) / 100f
        val cityFontFactor = settings.cityFontScalePercent.coerceIn(80, 260) / 100f
        val spread = settings.sideSpread.coerceIn(0, 48).toFloat()
        val cityBelow = settings.showWeather && settings.cityPosition == "below"
        val telemetryReserve = if (settings.showWeather) 20f * dpScale else 0f

        val outerPad = (settings.bezelWidthDp * 0.65f + 2.5f) * dpScale
        val cityTextPx = (12.8f * cityFontFactor * dpScale)
        val cityReserve = (if (cityBelow) cityTextPx * 1.18f else 0f) + telemetryReserve
        val cityShiftUp = cityReserve * 0.5f

        val rawTopClockPx = (if (settings.showSeconds) 28f else 36f) * dpScale * clockFactor
        val maxTopByW = effW * 0.94f / (if (settings.showSeconds) 4.4f else 2.85f)
        val maxTopByH = effH * 0.42f
        val topClockFontPx = if (clockAbove) min(rawTopClockPx, min(maxTopByW, maxTopByH)).coerceAtLeast(18f * dpScale) else 0f
        val clockReserve = if (clockAbove) (topClockFontPx * 0.88f + 4f * dpScale).coerceAtMost(effH * 0.46f) else 0f
        val clockShiftDown = clockReserve * 0.5f

        val usableHalfH = (effH * 0.5f - outerPad - (cityReserve + clockReserve) * 0.5f).coerceAtLeast(16f)

        // Center circle grows with clockScale ONLY when clock is inside; capped to keep seconds/day rings strictly inside bounds!
        val centerFillFraction = if (clockAbove) {
            0.84f
        } else {
            (0.72f + ((clockFactor - 0.75f) / 1.10f) * 0.24f).coerceIn(0.72f, 0.96f)
        }
        val maxCenterW = if (settings.showSides) effW * 0.38f else (effW * 0.5f - outerPad)
        val centerR = min(usableHalfH * centerFillFraction, maxCenterW).coerceAtLeast(16f)
        val centerGrow = (centerR / (90f * dpScale)).coerceIn(0.62f, 1.85f)

        // Side circles stay LARGE and FULL height independently of centerR!
        val sideFillFraction = (0.72f + ((iconScale - 0.60f) / 1.25f) * 0.28f).coerceIn(0.72f, 1.00f)
        val sideR = min(usableHalfH * sideFillFraction, effW * 0.27f).coerceAtLeast(14f)

        // Push side circles all the way to the left/right edges of the widget block (zero wasted margins!)
        val maxOuterX = (effW * 0.5f - outerPad).coerceAtLeast(centerR + 8f)
        val edgeOffset = (maxOuterX - sideR).coerceAtLeast(centerR * 0.58f)
        val maxSnugOffset = centerR + sideR * (0.62f + (spread / 48f) * 0.65f)
        val sideOffset = if (settings.showSides) min(edgeOffset, maxSnugOffset) else 0f

        val cx = width * 0.5f
        val cy = height * 0.5f + clockShiftDown - cityShiftUp
        val lx = cx - sideOffset
        val rx = cx + sideOffset
        val overlapsCenter = (rx - sideR) < (cx + centerR - 4f * dpScale)

        val leftCrescentX = if (overlapsCenter) ((lx - sideR) + (cx - centerR)) * 0.5f else lx
        val rightCrescentX = cx + (cx - leftCrescentX)
        val crescentW = if (overlapsCenter) ((cx - centerR) - (lx - sideR)).coerceAtLeast(40f * dpScale) else sideR * 1.85f

        val paletteIconBase = (19f * dpScale * iconScale).coerceIn(12f * dpScale, 42f * dpScale)
        val btnOffsetY = (sideR - maxOf(16f * dpScale, paletteIconBase * 0.85f)).coerceAtLeast(0f)
        val leftOuterXAtBtn = lx - sqrt((sideR * sideR - btnOffsetY * btnOffsetY).coerceAtLeast(0f))
        val centerLeftXAtBtn = cx - sqrt((centerR * centerR - btnOffsetY * btnOffsetY).coerceAtLeast(0f))
        val pinX = if (overlapsCenter) (leftOuterXAtBtn + centerLeftXAtBtn) * 0.5f else lx
        val palX = cx + (cx - pinX)
        val btnY = cy + btnOffsetY

        val cityInside = settings.showWeather && settings.cityPosition != "below"
        val wCyOffset = if (clockAbove) {
            if (cityInside || settings.showDate) centerR * 0.28f else 0f
        } else {
            (centerR * 0.58f - (iconScale - 1f).coerceAtLeast(0f) * 3f * dpScale).coerceAtLeast(14f * dpScale)
        }
        val maxCircleR = maxOf(centerR, if (settings.showSides) sideR else 0f)
        val topClockBottomY = (cy - maxCircleR - 2f * dpScale).coerceAtLeast(topClockFontPx * 0.82f)

        return WidgetLayoutMetrics(
            dpScale = dpScale,
            centerGrow = centerGrow,
            iconScale = iconScale,
            cityFontFactor = cityFontFactor,
            cx = cx,
            cy = cy,
            cityShiftUp = cityShiftUp,
            centerR = centerR,
            sideR = sideR,
            sideOffset = sideOffset,
            lx = lx,
            rx = rx,
            overlapsCenter = overlapsCenter,
            leftCrescentX = leftCrescentX,
            rightCrescentX = rightCrescentX,
            crescentW = crescentW,
            pinX = pinX,
            palX = palX,
            btnOffsetY = btnOffsetY,
            btnY = btnY,
            wCyOffset = wCyOffset,
            paletteIconBase = paletteIconBase,
            cityTextPx = cityTextPx,
            clockAbove = clockAbove,
            clockShiftDown = clockShiftDown,
            clockReserve = clockReserve,
            topClockFontPx = topClockFontPx,
            topClockBottomY = topClockBottomY
        )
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
        drawProgressArc: Boolean = true,
        currentTempC: Float = 24f,
        windSpeedKmh: Float = -1f,
        rainProbPct: Int = -1
    ) {
        if (ShowcaseRenderer.isShowcaseMode(settings.styleMode)) {
            ShowcaseRenderer.render(
                context = context,
                canvas = canvas,
                width = width,
                height = height,
                settings = settings,
                batteryPercent = batteryPercent,
                isCharging = isCharging,
                tempText = tempText,
                maxText = maxText,
                minText = minText,
                currentTempC = currentTempC,
                secProgress = timeSecProgress ?: ((Calendar.getInstance().get(Calendar.SECOND)) / 60f),
                weatherCode = weatherCode,
                animTimeSeconds = animTimeSeconds,
                useNativeLauncherAnims = useNativeLauncherAnims,
                weatherBmp = if (settings.showIcons3d) getWeatherIconForState(context, settings.weatherEffectMode, weatherCode) else null,
                windSpeedKmh = windSpeedKmh,
                rainProbPct = rainProbPct
            )
            return
        }
        val m = computeLayout(width, height, settings)
        val scale = m.dpScale
        val iconScale = m.iconScale
        val centerGrow = m.centerGrow
        val cityFontFactor = m.cityFontFactor
        val cx = m.cx
        val cy = m.cy
        val centerR = m.centerR
        val sideR = m.sideR
        val lx = m.lx
        val rx = m.rx

        val fillColor = settings.resolvedFillColor()
        val bezelColor = settings.resolvedBezelColor()
        val textColor = settings.resolvedTextColor()
        val accentColor = settings.resolvedAccentColor()
        val bezelStroke = settings.bezelWidthDp * 1.15f * scale

        fun adjustColor(c: Int, delta: Int): Int = Color.argb(
            Color.alpha(c),
            (Color.red(c) + delta).coerceIn(0, 255),
            (Color.green(c) + delta).coerceIn(0, 255),
            (Color.blue(c) + delta).coerceIn(0, 255)
        )

        val lum = (0.299f * Color.red(fillColor) + 0.587f * Color.green(fillColor) + 0.114f * Color.blue(fillColor)) / 255f
        val isLightDial = settings.opacityPercent > 35 && lum > 0.55f
        val fillHi = adjustColor(fillColor, if (isLightDial) 8 else 22)
        val fillLo = adjustColor(fillColor, if (isLightDial) -12 else -18)

        fun makeDialPaint(circleX: Float, circleY: Float, radius: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                circleX,
                circleY - radius * 0.52f,
                (radius * 1.52f).coerceAtLeast(4f),
                intArrayOf(fillHi, fillColor, fillLo),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP
            )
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
                canvas.drawCircle(lx, cy, sideR, makeDialPaint(lx, cy, sideR))
                canvas.drawCircle(rx, cy, sideR, makeDialPaint(rx, cy, sideR))
            }
            if (bezelStroke > 0.1f) {
                canvas.drawCircle(lx, cy, sideR, bezelPaint)
                canvas.drawCircle(rx, cy, sideR, bezelPaint)
            }
            // Segmented Red / Yellow / Green battery progress ring (same logic as center seconds bar)
            val overlapsCenter = (rx - sideR) < (cx + centerR - 4f * scale)
            drawBatteryProgressRing(
                canvas = canvas,
                battCx = rx,
                battCy = cy,
                arcR = (sideR - bezelStroke * 0.5f - 5.2f * scale).coerceAtLeast(18f * scale),
                scale = scale,
                batteryPercent = batteryPercent,
                overlapsCenter = overlapsCenter
            )
            // Punch out exact overlap with center circle (+ half bezel stroke for crisp termination)
            val punchR = centerR + (bezelStroke * 0.25f)
            canvas.drawCircle(cx, cy, punchR, clearPaint)
            canvas.restoreToCount(layerSave)
        }

        // 2. Center circle backdrop & border
        if (Color.alpha(fillColor) > 0) {
            canvas.drawCircle(cx, cy, centerR, makeDialPaint(cx, cy, centerR))
        }
        if (bezelStroke > 0.1f) {
            canvas.drawCircle(cx, cy, centerR, bezelPaint)
        }
        // Subtle inner 3D glass bevel highlight
        canvas.drawCircle(
            cx,
            cy,
            (centerR - maxOf(bezelStroke, 1.2f * scale) - 1.2f * scale).coerceAtLeast(10f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.9f * scale
                color = Color.argb(46, 255, 255, 255)
            }
        )

        // 3. Weather atmospheric effects inside the center circle (sun+clouds, cloud drift, rain+storm clouds)
        val condition = WidgetPrefs.resolveWeatherCondition(settings.weatherEffectMode, weatherCode)
        if (settings.showWeather && settings.animWeatherFx) {
            drawCenterWeatherEffect(
                canvas, cx, cy, centerR - 4f * scale, scale, iconScale, m.wCyOffset, condition, animTimeSeconds,
                drawStaticBackdropOnly = useNativeLauncherAnims
            )
        }

        // 4. Progress ring arc inside center circle (plus optional inner 24h day ring)
        val cal = Calendar.getInstance()
        val isMinute = settings.ringMode == "minute"
        val dayProgress = (cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)) / 1440f
        val progress = when (settings.ringMode) {
            "minute" -> timeSecProgress ?: ((cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f) / 60f)
            "day" -> dayProgress
            else -> batteryPercent.coerceIn(0, 100) / 100f
        }
        val arcPad = centerR * 0.91f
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

        // Optional inner 24h day progress bar alongside the seconds ring (locked proportionally to arcPad)
        if (isMinute && settings.showDayWithSeconds) {
            val dayArcR = arcPad * 0.895f
            val dayRect = RectF(cx - dayArcR, cy - dayArcR, cx + dayArcR, cy + dayArcR)
            val dayAmber = Color.parseColor("#FBBF24")
            val dayTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = 2.0f * scale
                color = Color.argb(46, 251, 191, 36)
            }
            val dayFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = 2.7f * scale
                color = dayAmber
            }
            val daySweep = 360f * dayProgress.coerceIn(0.015f, 1f)
            canvas.drawArc(dayRect, -90f, 360f, false, dayTrackPaint)
            canvas.drawArc(dayRect, -90f, daySweep, false, dayFillPaint)

            val dRad = Math.toRadians((-90f + daySweep).toDouble())
            val ddx = cx + dayArcR * cos(dRad).toFloat()
            val ddy = cy + dayArcR * sin(dRad).toFloat()
            val dGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb(85, 251, 191, 36)
            }
            val dCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = dayAmber
            }
            canvas.drawCircle(ddx, ddy, 4.8f * scale, dGlow)
            canvas.drawCircle(ddx, ddy, 2.7f * scale, dCore)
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

        // 5. Side circles contents (Temperature + Pin & Battery + 3D Palette + Charging / Low-Battery Animation)
        if (settings.showSides) {
            val overlapsCenter = m.overlapsCenter
            val paletteIconBase = m.paletteIconBase
            val pinX = m.pinX
            val palX = m.palX
            val btnY = m.btnY

            // Exact visible crescent horizontal midpoint from shared layout metrics
            val leftCrescentX = m.leftCrescentX
            val rightCrescentX = m.rightCrescentX
            val crescentW = m.crescentW

            // Left circle (Animated Thermometer + Max/Min side-by-side with exact colored triangles matching studio preview)
            val cleanMax = maxText.replace("▲", "").trim()
            val cleanMin = minText.replace("▼", "").trim()
            val tempFloat = if (settings.animIcons3d) (sin(animTimeSeconds * 1.8 + 1.1) * 1.5 * scale).toFloat() else 0f
            val tempCy = cy - 4f * scale + tempFloat
            val tempTextSize = (12.2f * scale).coerceAtMost(crescentW * 0.175f)
            sideTextPaint.textSize = tempTextSize
            val triSize = 5.4f * scale
            val triGap = 3.2f * scale
            val maxW = sideTextPaint.measureText(cleanMax) + triGap + triSize
            val minW = sideTextPaint.measureText(cleanMin) + triGap + triSize
            val tempTextColW = maxOf(maxW, minW)

            fun drawTempTriangle(tx: Float, ty: Float, isUp: Boolean, colorHex: String) {
                val p = Path().apply {
                    if (isUp) {
                        moveTo(tx + triSize * 0.5f, ty - triSize * 0.72f)
                        lineTo(tx + triSize, ty + triSize * 0.14f)
                        lineTo(tx, ty + triSize * 0.14f)
                    } else {
                        moveTo(tx + triSize * 0.5f, ty + triSize * 0.14f)
                        lineTo(tx, ty - triSize * 0.72f)
                        lineTo(tx + triSize, ty - triSize * 0.72f)
                    }
                    close()
                }
                val triPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = Color.parseColor(colorHex)
                }
                canvas.drawPath(p, triPaint)
            }

            if (settings.showIcons3d) {
                val maxThermoH = (crescentW * 0.72f).coerceAtLeast(28f * scale)
                val thermoH = (48f * scale * iconScale).coerceIn(30f * scale, min(88f * scale, maxThermoH))
                val thermoW = thermoH * 0.58f
                val gap = 3.5f * scale
                val totalGroupW = thermoW + gap + tempTextColW
                val maxLeftRight = cx - centerR - 4.5f * scale
                val minLeftLeft = lx - sideR + 4f * scale
                val idealLeft = leftCrescentX - totalGroupW / 2f
                val groupLeft = if (overlapsCenter) {
                    idealLeft.coerceAtMost(maxLeftRight - totalGroupW).coerceAtLeast(minLeftLeft)
                } else {
                    idealLeft
                }
                val tCx = groupLeft + thermoW / 2f

                drawThermometerIcon(
                    canvas = canvas,
                    cx = tCx,
                    cy = tempCy,
                    height = thermoH,
                    scale = scale,
                    tempC = currentTempC,
                    animT = animTimeSeconds,
                    animate = settings.animIcons3d
                )

                val labelX = groupLeft + thermoW + gap
                sideTextPaint.textAlign = Paint.Align.LEFT
                sideTextPaint.alpha = 255
                val maxBaseY = cy - 5.5f * scale
                canvas.drawText(cleanMax, labelX, maxBaseY, sideTextPaint)
                drawTempTriangle(labelX + sideTextPaint.measureText(cleanMax) + triGap, maxBaseY - tempTextSize * 0.16f, true, "#FBBF24")

                sideTextPaint.alpha = 218
                val minBaseY = cy + 10.5f * scale
                canvas.drawText(cleanMin, labelX, minBaseY, sideTextPaint)
                drawTempTriangle(labelX + sideTextPaint.measureText(cleanMin) + triGap, minBaseY - tempTextSize * 0.16f, false, "#38BDF8")
                sideTextPaint.alpha = 255
            } else {
                sideTextPaint.textAlign = Paint.Align.CENTER
                sideTextPaint.textSize = 12.6f * scale
                sideTextPaint.alpha = 255
                canvas.drawText(maxText, leftCrescentX, cy - 4f * scale, sideTextPaint)
                sideTextPaint.alpha = 212
                canvas.drawText(minText, leftCrescentX, cy + 13f * scale, sideTextPaint)
                sideTextPaint.alpha = 255
            }

            // Left bottom location pin matching MapPin
            val pinR = (5.4f * scale * (0.85f + (iconScale - 1f) * 0.15f)).coerceIn(4f * scale, 7.5f * scale)
            val pinHeadY = btnY - pinR * 0.42f
            val pinPath = Path().apply {
                addCircle(pinX, pinHeadY, pinR, Path.Direction.CW)
                moveTo(pinX - pinR * 0.88f, pinHeadY + pinR * 0.35f)
                lineTo(pinX, btnY + pinR * 1.1f)
                lineTo(pinX + pinR * 0.88f, pinHeadY + pinR * 0.35f)
                close()
            }
            val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb(220, Color.red(textColor), Color.green(textColor), Color.blue(textColor))
                if (isTransparent) {
                    setShadowLayer(4f * scale, 0f, 1f * scale, Color.argb(170, 0, 0, 0))
                }
            }
            canvas.drawPath(pinPath, pinPaint)

            // Right circle (Battery % + Dynamic Zone-Colored Battery Icon side-by-side)
            val clampedBatt = batteryPercent.coerceIn(0, 100)
            val battZone = getBatteryZoneColor(clampedBatt)
            val needsCharge = clampedBatt <= 20
            val activeChargeAnim = settings.animCharging3d && (isCharging || needsCharge || settings.previewChargingAnim)
            val energyColor = if (isCharging || settings.previewChargingAnim) {
                battZone.main
            } else {
                Color.parseColor("#FB7185") // coral low-battery alert
            }

            val pctLabel = if (isCharging) "$clampedBatt%⚡" else "$clampedBatt%"
            val pctTextSize = (12.4f * scale).coerceAtMost(crescentW * 0.18f)
            sideTextPaint.textSize = pctTextSize
            val pctW = sideTextPaint.measureText(pctLabel)

            val battCenterY = cy - 4f * scale
            if (settings.showIcons3d) {
                val maxBattH = (crescentW * 0.72f).coerceAtLeast(28f * scale)
                val battH = (46f * scale * iconScale).coerceIn(30f * scale, min(86f * scale, maxBattH))
                val battW = battH * 0.62f
                val gap = 3.5f * scale
                val totalGroupW = pctW + gap + battW
                val minRightLeft = cx + centerR + 4.5f * scale
                val maxRightRight = rx + sideR - 4f * scale
                val idealLeft = rightCrescentX - totalGroupW / 2f
                val groupLeft = if (overlapsCenter) {
                    idealLeft.coerceAtLeast(minRightLeft).coerceAtMost((maxRightRight - totalGroupW).coerceAtLeast(minRightLeft))
                } else {
                    idealLeft
                }
                val battCx = groupLeft + pctW + gap + battW / 2f

                if (activeChargeAnim) {
                    drawBattery3DAnimation(
                        canvas = canvas,
                        sideCx = rx,
                        sideCy = cy,
                        sideR = sideR - 3f * scale,
                        iconCx = battCx,
                        iconCy = battCenterY,
                        scale = scale,
                        iconScale = iconScale,
                        color = energyColor,
                        animT = animTimeSeconds,
                        isChargingStyle = (isCharging || settings.previewChargingAnim),
                        drawOrbitArcs = !useNativeLauncherAnims
                    )
                }

                val pulse = if (activeChargeAnim) (1.0 + sin(animTimeSeconds * 4.5) * 0.065).toFloat() else 1.0f
                val bCy = battCenterY + (if (activeChargeAnim) (sin(animTimeSeconds * 3.8) * 1.4 * scale).toFloat() else 0f)
                drawDynamicBatteryIcon(
                    canvas = canvas,
                    cx = battCx,
                    cy = bCy,
                    height = battH * pulse,
                    scale = scale,
                    batteryPercent = clampedBatt,
                    isCharging = isCharging || settings.previewChargingAnim,
                    animT = animTimeSeconds,
                    animate = settings.animIcons3d || activeChargeAnim
                )

                sideTextPaint.textAlign = Paint.Align.RIGHT
                sideTextPaint.color = if (activeChargeAnim && !isCharging && !settings.previewChargingAnim) energyColor else textColor
                canvas.drawText(pctLabel, groupLeft + pctW, cy + 4f * scale, sideTextPaint)
                sideTextPaint.color = textColor
            } else {
                sideTextPaint.textAlign = Paint.Align.CENTER
                sideTextPaint.textSize = 10f * scale
                sideTextPaint.alpha = 195
                canvas.drawText(if (isCharging) "CARREG." else "BAT", rightCrescentX, cy - 6f * scale, sideTextPaint)
                sideTextPaint.alpha = 255
                sideTextPaint.textSize = 13.5f * scale
                sideTextPaint.color = if (activeChargeAnim && !isCharging && !settings.previewChargingAnim) energyColor else textColor
                canvas.drawText(pctLabel, rightCrescentX, cy + 14f * scale, sideTextPaint)
                sideTextPaint.color = textColor
            }

            // Right bottom transparent 3D palette wheel scaled cleanly with iconScale
            val palBmp = getPaletteIcon(context)
            canvas.drawCircle(palX, btnY + 1.2f * scale, paletteIconBase * 0.45f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(64, 0, 0, 0)
            })
            canvas.drawBitmap(
                palBmp,
                null,
                RectF(
                    palX - paletteIconBase * 0.54f,
                    btnY - paletteIconBase * 0.54f,
                    palX + paletteIconBase * 0.54f,
                    btnY + paletteIconBase * 0.54f
                ),
                bmpPaint
            )
        }

        // 6. Center circle weather icon + city/temp + bottom semicircle toggle tab
        val tabClipPath = Path().apply {
            addCircle(cx, cy, (centerR - bezelStroke * 0.45f).coerceAtLeast(10f), Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(tabClipPath)
        val tabBgColor = when {
            settings.opacityPercent <= 4 -> Color.argb(24, 255, 255, 255)
            isTransparent -> Color.argb(34, 255, 255, 255)
            isLightDial -> Color.argb(175, (Color.red(fillColor) - 24).coerceIn(0, 255), (Color.green(fillColor) - 24).coerceIn(0, 255), (Color.blue(fillColor) - 24).coerceIn(0, 255))
            else -> Color.argb(185, 62, 65, 70)
        }
        val tabW = 68f * scale
        val tabH = 44f * scale
        val tabPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = tabBgColor
        }
        canvas.drawRoundRect(
            RectF(cx - tabW / 2f, cy + centerR - 22f * scale, cx + tabW / 2f, cy + centerR + tabH - 22f * scale),
            34f * scale,
            34f * scale,
            tabPaint
        )
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 2.2f * scale
            color = Color.argb(145, Color.red(textColor), Color.green(textColor), Color.blue(textColor))
        }
        canvas.drawLine(cx - 6.8f * scale, cy + centerR - 10f * scale, cx + 6.8f * scale, cy + centerR - 10f * scale, dashPaint)
        canvas.restore()

        if (settings.showWeather) {
            val baseWeatherDp = if (m.clockAbove) 34f else 26f
            val weatherIconBase = (baseWeatherDp * scale * iconScale).coerceIn(14f * scale, (if (m.clockAbove) 72f else 62f) * scale)
            val wFloat = if (settings.animIcons3d) (sin(animTimeSeconds * 1.6) * 2.1 * scale).toFloat() else 0f
            val wCy = cy - m.wCyOffset + wFloat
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
                val wBmp = getWeatherIconForState(context, settings.weatherEffectMode, weatherCode)
                val iconDrawSize = weatherIconBase * 1.18f
                canvas.drawCircle(cx, wCy + 2f * scale, iconDrawSize * 0.34f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, wCy + 2f * scale, iconDrawSize * 0.42f,
                        intArrayOf(Color.argb(86, 0, 0, 0), Color.argb(0, 0, 0, 0)),
                        null, Shader.TileMode.CLAMP
                    )
                })
                canvas.drawBitmap(
                    wBmp,
                    null,
                    RectF(cx - iconDrawSize / 2f, wCy - iconDrawSize / 2f, cx + iconDrawSize / 2f, wCy + iconDrawSize / 2f),
                    bmpPaint
                )
            }
            val cityText = "${settings.cityName} | $tempText"
            textPaint.alpha = 250
            textPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textPaint.setShadowLayer(7f * scale, 0f, 1.5f * scale, Color.argb(215, 0, 0, 0))
            if (settings.cityPosition == "below") {
                var drawSize = m.cityTextPx
                textPaint.textSize = drawSize
                val measured = textPaint.measureText(cityText)
                val maxCityW = width * 0.90f
                if (measured > maxCityW && measured > 1f) {
                    drawSize *= maxCityW / measured
                    textPaint.textSize = drawSize
                }
                val safeCityY = minOf(
                    cy + centerR + drawSize * 1.02f,
                    height - 22f * scale
                )
                canvas.drawText(
                    cityText,
                    cx,
                    safeCityY,
                    textPaint
                )
            } else {
                val cityY = if (m.clockAbove) {
                    cy + (if (settings.showIcons3d) (centerR * 0.14f) else (-centerR * 0.08f))
                } else {
                    cy - (if (settings.showIcons3d) (centerR * 0.27f) else (centerR * 0.40f))
                }
                var drawSize = 12.0f * cityFontFactor * scale
                textPaint.textSize = drawSize
                val measured = textPaint.measureText(cityText)
                val maxCityW = centerR * 1.54f
                if (measured > maxCityW && measured > 1f) {
                    drawSize *= maxCityW / measured
                    textPaint.textSize = drawSize
                }
                canvas.drawText(
                    cityText,
                    cx,
                    cityY,
                    textPaint
                )
            }
            if (!isTransparent) textPaint.clearShadowLayer()
            textPaint.alpha = 255
        }

        // 7. Optional canvas time & date (used by ClockPreviewView; home-screen widget uses live TextClock!)
        if (drawClockTimeAndDate) {
            val baseFontFamily = when (settings.fontId) {
                "mono" -> "monospace"
                "antonio" -> "sans-serif-condensed"
                "fraunces" -> "serif"
                else -> if (settings.thinDigits) "sans-serif-thin" else "sans-serif-light"
            }
            textPaint.typeface = Typeface.create(baseFontFamily, Typeface.NORMAL)
            textPaint.alpha = 255
            if (m.clockAbove) {
                textPaint.setShadowLayer(10f * scale, 0f, 2f * scale, Color.argb(190, 0, 0, 0))
                textPaint.textSize = m.topClockFontPx
                canvas.drawText(formattedTime, cx, m.topClockBottomY - m.topClockFontPx * 0.08f, textPaint)
                if (!isTransparent) textPaint.clearShadowLayer()
            } else {
                val clockSizeFactor = settings.clockScalePercent.coerceIn(75, 260) / 100f
                val baseTimeSp = if (settings.showSeconds) 36f else 46f
                val drawTimeSp = (baseTimeSp * scale * clockSizeFactor).coerceAtMost(centerR * 0.80f)
                textPaint.textSize = drawTimeSp
                canvas.drawText(formattedTime, cx, cy + drawTimeSp * 0.34f, textPaint)
            }

            if (settings.showDate && formattedDate.isNotEmpty()) {
                textPaint.alpha = 224
                textPaint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                textPaint.textSize = if (m.clockAbove) (centerR * 0.145f).coerceIn(9.5f * scale, 18f * scale) else (centerR * 0.115f).coerceIn(8.5f * scale, 14.5f * scale)
                val dateY = if (m.clockAbove) cy + centerR * 0.46f else cy + centerR * 0.48f
                canvas.drawText(formattedDate, cx, dateY, textPaint)
            }
        }

        // 8. Real-data bottom telemetry strip (wind speed, rain probability, moon phase) on classic triple/compact models
        if (settings.showWeather) {
            ShowcaseRenderer.drawTelemetryStrip(
                context = context,
                canvas = canvas,
                cx = cx,
                cy = height - 10f * scale,
                scale = (scale * 0.96f).coerceAtLeast(0.45f),
                textColor = textColor,
                windSpeedKmh = windSpeedKmh,
                rainProbPct = rainProbPct,
                textPaint = textPaint,
                animT = animTimeSeconds,
                animate = settings.animIcons3d
            )
        }
    }

    private fun drawCenterWeatherEffect(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        clipR: Float,
        scale: Float,
        iconScale: Float,
        wCyOffset: Float,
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
            val sunY = cy - wCyOffset
            val sunSizeMult = iconScale.coerceIn(0.75f, 1.45f) * (clipR / (88f * scale)).coerceIn(0.75f, 1.35f)
            val glowR = (clipR * 0.92f * iconScale.coerceIn(0.75f, 1.45f)) * (1.0f + (sin(animT * 1.4) * 0.06).toFloat())
            val sunGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    sunX, sunY, glowR,
                    intArrayOf(
                        Color.argb(115, 255, 224, 130),
                        Color.argb(48, 255, 183, 77),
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
                    strokeWidth = (2.0f * sunSizeMult) * scale
                    color = Color.argb(66, 255, 232, 148)
                }
                val rayCount = 10
                val rotOffset = (animT * 12.0)
                for (i in 0 until rayCount) {
                    val deg = rotOffset + i * (360.0 / rayCount)
                    val rad = Math.toRadians(deg)
                    val r1 = 20f * sunSizeMult * scale
                    val r2 = (44f + (sin(animT * 2.5 + i) * 6.0).toFloat()) * sunSizeMult * scale
                    canvas.drawLine(
                        sunX + r1 * cos(rad).toFloat(),
                        sunY + r1 * sin(rad).toFloat(),
                        sunX + r2 * cos(rad).toFloat(),
                        sunY + r2 * sin(rad).toFloat(),
                        rayPaint
                    )
                }
                // Sunlit passing clouds drifting gently across
                drawDriftingCloud(canvas, cx, cy - clipR * 0.42f, clipR * 0.62f, animT, 0.055, 0.0, Color.argb(85, 255, 244, 214), Color.argb(46, 253, 224, 152))
                drawDriftingCloud(canvas, cx, cy + clipR * 0.02f, clipR * 0.46f, animT, 0.038, 0.52, Color.argb(62, 255, 248, 226), Color.argb(34, 248, 215, 140))
            }
        } else if (condition == "cloud") {
            val hazePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cx, cy - clipR, cx, cy + clipR * 0.55f,
                    intArrayOf(Color.argb(58, 148, 163, 184), Color.argb(18, 100, 116, 139), Color.argb(0, 15, 23, 42)),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, clipR, hazePaint)
            if (!drawStaticBackdropOnly) {
                drawDriftingCloud(canvas, cx, cy - clipR * 0.46f, clipR * 0.78f, animT, 0.06, 0.1, Color.argb(115, 241, 245, 249), Color.argb(72, 148, 163, 184))
                drawDriftingCloud(canvas, cx, cy - clipR * 0.08f, clipR * 0.66f, animT, 0.042, 0.58, Color.argb(92, 226, 232, 240), Color.argb(58, 100, 116, 139))
            }
        } else if (condition == "rain") {
            // Soft cool stormy mist at top
            val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cx, cy - clipR, cx, cy + clipR * 0.4f,
                    intArrayOf(Color.argb(72, 56, 189, 248), Color.argb(0, 15, 23, 42)),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, clipR, mistPaint)

            // Animated diagonal falling raindrops + storm clouds (handled natively by ViewFlippers on home-screen widget)
            if (!drawStaticBackdropOnly) {
                drawDriftingCloud(canvas, cx, cy - clipR * 0.58f, clipR * 0.82f, animT, 0.075, 0.15, Color.argb(96, 148, 163, 184), Color.argb(82, 51, 65, 85))
                val rainMult = 1f + (iconScale - 1f) * 0.25f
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
                    val len = (10f + (i % 3) * 5f) * rainMult * scale
                    val slant = len * 0.22f
                    val alpha = (sin(phase * Math.PI).toFloat() * 145f).toInt().coerceIn(25, 160)
                    dropPaint.strokeWidth = (1.15f + (i % 2) * 0.55f) * rainMult * scale
                    dropPaint.color = Color.argb(alpha, 165, 224, 255)
                    canvas.drawLine(startX, startY, startX - slant, startY + len, dropPaint)
                }
            }
        } else if (condition == "storm") {
            // Moody brooding slate mist at top
            val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cx, cy - clipR, cx, cy + clipR * 0.48f,
                    intArrayOf(Color.argb(92, 51, 65, 85), Color.argb(28, 30, 41, 59), Color.argb(0, 15, 23, 42)),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, clipR, mistPaint)

            if (!drawStaticBackdropOnly) {
                drawDriftingCloud(canvas, cx, cy - clipR * 0.62f, clipR * 0.88f, animT, 0.085, 0.12, Color.argb(104, 148, 163, 184), Color.argb(96, 30, 41, 59))
                val rainMult = 1f + (iconScale - 1f) * 0.25f
                val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                }
                val drops = 22
                for (i in 0 until drops) {
                    val seedX = ((i * 47) % 100) / 100f
                    val speed = 0.72 + ((i * 17) % 7) * 0.09
                    val phase = ((animT * speed + i * 0.23) % 1.0).toFloat()
                    val startX = cx - clipR * 0.92f + seedX * clipR * 1.9f
                    val startY = cy - clipR * 1.05f + phase * clipR * 2.15f
                    val len = (11f + (i % 3) * 5.5f) * rainMult * scale
                    val slant = len * 0.24f
                    val alpha = (sin(phase * Math.PI).toFloat() * 160f).toInt().coerceIn(30, 175)
                    dropPaint.strokeWidth = (1.25f + (i % 2) * 0.55f) * rainMult * scale
                    dropPaint.color = Color.argb(alpha, 196, 226, 255)
                    canvas.drawLine(startX, startY, startX - slant, startY + len, dropPaint)
                }
                drawThunderstormBolts(canvas, cx - clipR * 0.95f, cy - clipR * 0.66f, clipR * 1.9f, clipR * 1.32f, animT)
            }
        }

        canvas.restore()
    }

    internal fun drawThunderstormBolts(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        animT: Double
    ) {
        fun flashStrength(period: Double, offset: Double): Float {
            val p = ((animT + offset) % period) / period
            return when {
                p in 0.14..0.165 -> 1.0f
                p in 0.165..0.18 -> 0.18f
                p in 0.18..0.205 -> 0.86f
                p in 0.205..0.25 -> ((0.25 - p) / 0.045 * 0.22).toFloat()
                else -> 0f
            }
        }

        fun drawBolt(points: List<Pair<Float, Float>>, forks: List<List<Pair<Float, Float>>>, strength: Float) {
            if (strength <= 0.02f) return
            val sx = width / 240f
            val sy = height / 160f
            val sw = min(sx, sy).coerceAtLeast(0.45f)

            val glowPt = points.first()
            val gx = left + glowPt.first * sx
            val gy = top + (glowPt.second + 8f) * sy
            val glowP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    gx, gy, 54f * sw,
                    intArrayOf(
                        Color.argb((strength * 155).toInt(), 224, 242, 254),
                        Color.argb((strength * 75).toInt(), 129, 140, 248),
                        Color.argb(0, 56, 189, 248)
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(gx, gy, 54f * sw, glowP)

            fun pathOf(pts: List<Pair<Float, Float>>): android.graphics.Path {
                val p = android.graphics.Path()
                pts.forEachIndexed { idx, (px, py) ->
                    val ax = left + px * sx
                    val ay = top + py * sy
                    if (idx == 0) p.moveTo(ax, ay) else p.lineTo(ax, ay)
                }
                return p
            }

            val mainPath = pathOf(points)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            // Soft outer indigo bloom
            paint.color = Color.argb((strength * 105).toInt(), 129, 140, 248)
            paint.strokeWidth = 9.0f * sw
            canvas.drawPath(mainPath, paint)
            // Mid cyan corona
            paint.color = Color.argb((strength * 190).toInt(), 186, 230, 253)
            paint.strokeWidth = 3.8f * sw
            canvas.drawPath(mainPath, paint)
            // Crisp white filament
            paint.color = Color.argb((strength * 252).toInt(), 255, 255, 255)
            paint.strokeWidth = 1.6f * sw
            canvas.drawPath(mainPath, paint)

            forks.forEach { fk ->
                val fp = pathOf(fk)
                paint.color = Color.argb((strength * 78).toInt(), 96, 165, 250)
                paint.strokeWidth = 4.2f * sw
                canvas.drawPath(fp, paint)
                paint.color = Color.argb((strength * 215).toInt(), 224, 242, 254)
                paint.strokeWidth = 1.0f * sw
                canvas.drawPath(fp, paint)
            }
        }

        drawBolt(
            points = listOf(62f to 18f, 52f to 48f, 63f to 52f, 48f to 86f, 58f to 90f, 44f to 126f),
            forks = listOf(
                listOf(52f to 48f, 41f to 65f, 44f to 76f),
                listOf(48f to 86f, 63f to 104f)
            ),
            strength = flashStrength(5.4, 0.0)
        )
        drawBolt(
            points = listOf(178f to 16f, 189f to 45f, 178f to 51f, 192f to 83f, 182f to 88f, 195f to 124f),
            forks = listOf(
                listOf(189f to 45f, 201f to 62f, 197f to 73f),
                listOf(192f to 83f, 175f to 101f)
            ),
            strength = flashStrength(7.2, 1.9)
        )
    }

    internal fun drawDriftingCloud(
        canvas: Canvas,
        centerX: Float,
        topY: Float,
        cloudW: Float,
        animT: Double,
        speed: Double,
        phaseOffset: Double,
        topColor: Int,
        baseColor: Int
    ) {
        val travel = cloudW * 2.8f
        val p = ((animT * speed + phaseOffset) % 1.0).toFloat()
        val x = centerX - travel * 0.5f + p * travel
        val h = cloudW * 0.34f
        val edgeAlpha = (sin(p * Math.PI).toFloat() * 1.15f).coerceIn(0.25f, 1f)

        val tr = Color.red(topColor); val tg = Color.green(topColor); val tb = Color.blue(topColor); val ta = (Color.alpha(topColor) * edgeAlpha).toInt()
        val br = Color.red(baseColor); val bg = Color.green(baseColor); val bb = Color.blue(baseColor); val ba = (Color.alpha(baseColor) * edgeAlpha).toInt()

        fun drawPuff(px: Float, py: Float, rx: Float, ry: Float, r: Int, g: Int, b: Int, a: Int) {
            if (a <= 2 || rx <= 1f || ry <= 1f) return
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    0f, -ry * 0.14f, maxOf(rx, ry),
                    intArrayOf(
                        Color.argb(a, r, g, b),
                        Color.argb((a * 0.45f).toInt(), r, g, b),
                        Color.argb(0, r, g, b)
                    ),
                    floatArrayOf(0f, 0.56f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.save()
            canvas.translate(px, py)
            canvas.scale(1f, ry / rx)
            canvas.drawCircle(0f, 0f, rx, paint)
            canvas.restore()
        }

        val cy = topY + h * 0.62f
        // Soft shaded underbelly
        drawPuff(x, cy + h * 0.18f, cloudW * 0.46f, h * 0.38f, br, bg, bb, (ba * 0.65f).toInt())
        // Outer volumetric puffs
        drawPuff(x - cloudW * 0.28f, cy + h * 0.04f, cloudW * 0.26f, h * 0.34f, tr, tg, tb, (ta * 0.72f).toInt())
        drawPuff(x + cloudW * 0.26f, cy + h * 0.06f, cloudW * 0.24f, h * 0.31f, tr, tg, tb, (ta * 0.68f).toInt())
        // Core & sunlit crown
        drawPuff(x - cloudW * 0.08f, cy - h * 0.16f, cloudW * 0.28f, h * 0.42f, tr, tg, tb, (ta * 0.88f).toInt())
        drawPuff(x + cloudW * 0.11f, cy - h * 0.08f, cloudW * 0.22f, h * 0.36f, tr, tg, tb, (ta * 0.82f).toInt())
    }

    private fun drawBattery3DAnimation(
        canvas: Canvas,
        sideCx: Float,
        sideCy: Float,
        sideR: Float,
        iconCx: Float,
        iconCy: Float,
        scale: Float,
        iconScale: Float,
        color: Int,
        animT: Double,
        isChargingStyle: Boolean,
        drawOrbitArcs: Boolean = true
    ) {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        val fxScale = iconScale.coerceIn(0.6f, 1.6f)

        // Glowing aura behind the 3D battery icon (scales with iconScale)
        val pulse = 0.88f + (sin(animT * 3.8) * 0.14).toFloat()
        val auraR = (26f * fxScale + 6f) * scale * pulse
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
            val orbR = (13.5f * fxScale + 7.5f) * scale * (0.96f + (sin(animT * 3.0) * 0.05).toFloat())
            val arcRect = RectF(iconCx - orbR, iconCy - orbR, iconCx + orbR, iconCy + orbR)
            val sweepStart = ((animT * (if (isChargingStyle) 130.0 else 75.0)) % 360.0).toFloat()
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = (2.4f * (0.7f + fxScale * 0.3f)) * scale
                this.color = Color.argb((140 + (sin(animT * 4.2) * 55).toInt()).coerceIn(75, 225), r, g, b)
            }
            canvas.drawArc(arcRect, sweepStart, 115f, false, ringPaint)
            canvas.drawArc(arcRect, (sweepStart + 180f) % 360f, 65f, false, ringPaint)
        }

        // Rising 3D micro sparks when charging (scales with iconScale)
        val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        for (i in 0 until 5) {
            val p = ((animT * 0.72 + i * 0.21) % 1.0).toFloat()
            val sx = iconCx + sin(i * 1.9 + animT * 2.5).toFloat() * (14f * fxScale) * scale
            val sy = iconCy + (14f * fxScale) * scale - p * (34f * fxScale) * scale
            val alpha = (sin(p * Math.PI).toFloat() * 190f).toInt().coerceIn(0, 210)
            sparkPaint.color = Color.argb(alpha, r, g, b)
            canvas.drawCircle(sx, sy, (1.6f + (i % 2) * 0.9f) * fxScale * scale, sparkPaint)
        }
    }

    private fun drawBatteryProgressRing(
        canvas: Canvas,
        battCx: Float,
        battCy: Float,
        arcR: Float,
        scale: Float,
        batteryPercent: Int,
        overlapsCenter: Boolean
    ) {
        val clamped = batteryPercent.coerceIn(0, 100)
        val progress = clamped / 100f
        val startDeg = 92f
        val totalSweep = if (overlapsCenter) 184f else 340f
        val gapDeg = if (overlapsCenter) 4f else 6f
        val segSpan = (totalSweep - gapDeg * 2f) / 3f

        val segColors = intArrayOf(
            Color.parseColor("#EF4444"), // Vermelho (0–33%)
            Color.parseColor("#FACC15"), // Amarelo (33–66%)
            Color.parseColor("#22C55E")  // Verde (66–100%)
        )
        val segStarts = floatArrayOf(0f, 1f / 3f, 2f / 3f)
        val segEnds = floatArrayOf(1f / 3f, 2f / 3f, 1f)

        val arcRect = RectF(battCx - arcR, battCy - arcR, battCx + arcR, battCy + arcR)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 2.4f * scale
        }
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 6.2f * scale
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 3.4f * scale
        }

        for (i in 0 until 3) {
            val c = segColors[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val segStartDeg = startDeg - i * (segSpan + gapDeg)

            trackPaint.color = Color.argb(56, r, g, b)
            canvas.drawArc(arcRect, segStartDeg, -segSpan, false, trackPaint)

            val fillFrac = ((progress - segStarts[i]) / (segEnds[i] - segStarts[i])).coerceIn(0f, 1f)
            if (fillFrac > 0.01f) {
                val fillSweep = -segSpan * fillFrac
                glowPaint.color = Color.argb(62, r, g, b)
                canvas.drawArc(arcRect, segStartDeg, fillSweep, false, glowPaint)
                fillPaint.color = c
                canvas.drawArc(arcRect, segStartDeg, fillSweep, false, fillPaint)
            }
        }

        // Glowing leading bead matching the clock seconds bar
        val activeIdx = when {
            clamped <= 33 -> 0
            clamped <= 66 -> 1
            else -> 2
        }
        val activeColor = segColors[activeIdx]
        val zoneFrac = ((progress - segStarts[activeIdx]) / (segEnds[activeIdx] - segStarts[activeIdx])).coerceIn(0f, 1f)
        val dotDeg = startDeg - (activeIdx * (segSpan + gapDeg) + zoneFrac * segSpan)
        val dotRad = Math.toRadians(dotDeg.toDouble())
        val dx = battCx + arcR * cos(dotRad).toFloat()
        val dy = battCy + arcR * sin(dotRad).toFloat()

        val dotGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(82, Color.red(activeColor), Color.green(activeColor), Color.blue(activeColor))
        }
        val dotCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = activeColor
        }
        canvas.drawCircle(dx, dy, 6.2f * scale, dotGlow)
        canvas.drawCircle(dx, dy, 3.6f * scale, dotCore)
    }

    private data class BatteryZoneColors(val main: Int, val light: Int, val deep: Int)

    private fun getBatteryZoneColor(percent: Int): BatteryZoneColors {
        val pct = percent.coerceIn(0, 100)
        return when {
            pct <= 33 -> BatteryZoneColors(
                main = Color.parseColor("#EF4444"),
                light = Color.parseColor("#FCA5A5"),
                deep = Color.parseColor("#B91C1C")
            )
            pct <= 66 -> BatteryZoneColors(
                main = Color.parseColor("#FACC15"),
                light = Color.parseColor("#FEF08A"),
                deep = Color.parseColor("#CA8A04")
            )
            else -> BatteryZoneColors(
                main = Color.parseColor("#22C55E"),
                light = Color.parseColor("#86EFAC"),
                deep = Color.parseColor("#15803D")
            )
        }
    }

    private fun getTempLiquidRatio(tempC: Float): Float {
        if (!tempC.isFinite()) return 0.5f
        val clamped = tempC.coerceIn(0f, 42f)
        return 0.16f + (clamped / 42f) * 0.78f
    }

    internal fun drawThermometerIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        height: Float,
        scale: Float,
        tempC: Float,
        animT: Double,
        animate: Boolean
    ) {
        val s = height / 56f
        val ox = cx - 16f * s
        val oy = cy - 28f * s
        val ratio = getTempLiquidRatio(tempC)

        val tubeTop = 6f * s
        val tubeBottom = 38f * s
        val tubeH = tubeBottom - tubeTop
        val wobble = if (animate) (sin(animT * 2.1) * 0.025).toFloat() else 0f
        val fillRatio = (ratio + wobble).coerceIn(0.14f, 0.96f)
        val fillH = (tubeH * fillRatio).coerceAtLeast(4f * s)
        val fillY = tubeBottom - fillH

        // Ambient warm red bulb glow
        val glowPulse = if (animate) (0.92 + sin(animT * 2.4) * 0.08).toFloat() else 1f
        val glowR = 13f * s * glowPulse
        val bulbCx = ox + 16f * s
        val bulbCy = oy + 43f * s
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                bulbCx, bulbCy, glowR,
                intArrayOf(Color.argb(160, 255, 82, 82), Color.argb(0, 239, 68, 68)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(bulbCx, bulbCy, glowR, glowPaint)

        // Outer metallic glass casing (stem + bulb) with brushed rim shader
        val bodyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                ox + 10f * s, oy, ox + 22f * s, oy,
                intArrayOf(Color.argb(195, 30, 41, 59), Color.argb(150, 15, 23, 42), Color.argb(205, 51, 65, 85)),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        val bodyStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.45f * s).coerceAtLeast(1f)
            shader = LinearGradient(
                ox + 10f * s, oy, ox + 22f * s, oy + 48f * s,
                intArrayOf(Color.argb(220, 255, 255, 255), Color.argb(105, 148, 163, 184), Color.argb(185, 226, 232, 240)),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        // Metallic top cap
        val topCap = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                ox + 13f * s, oy, ox + 19f * s, oy,
                intArrayOf(Color.parseColor("#94A3B8"), Color.parseColor("#F8FAFC"), Color.parseColor("#64748B")),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(RectF(ox + 13.4f * s, oy + 1.4f * s, ox + 18.6f * s, oy + 3.8f * s), 1.3f * s, 1.3f * s, topCap)
        val stemRect = RectF(ox + 10.2f * s, oy + 3.2f * s, ox + 21.8f * s, oy + 39.2f * s)
        canvas.drawRoundRect(stemRect, 5.8f * s, 5.8f * s, bodyFill)
        canvas.drawRoundRect(stemRect, 5.8f * s, 5.8f * s, bodyStroke)
        canvas.drawCircle(bulbCx, bulbCy, 9.4f * s, bodyFill)
        canvas.drawCircle(bulbCx, bulbCy, 9.4f * s, bodyStroke)

        // Inner dark contrast track
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(132, 2, 6, 15)
        }
        canvas.drawRoundRect(
            RectF(ox + 13f * s, oy + tubeTop, ox + 19f * s, oy + tubeBottom + 2f * s),
            3f * s, 3f * s, trackPaint
        )

        // Subtle temperature tick marks
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (1.0f * s).coerceAtLeast(0.8f)
            color = Color.argb(165, 226, 232, 240)
        }
        for (ty in intArrayOf(11, 17, 23, 29, 35)) {
            canvas.drawLine(ox + 21.8f * s, oy + ty * s, ox + 24.6f * s, oy + ty * s, tickPaint)
        }

        // Red liquid gradient rising/falling by real temperature + 3D cylindrical highlight
        val liqShader = LinearGradient(
            ox + 13.2f * s, oy + fillY,
            ox + 18.8f * s, oy + fillY,
            intArrayOf(
                Color.parseColor("#DC2626"),
                Color.parseColor("#FF7A7A"),
                Color.parseColor("#991B1B")
            ),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP
        )
        val liqPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = liqShader
        }
        canvas.drawRoundRect(
            RectF(ox + 13.2f * s, oy + fillY, ox + 18.8f * s, oy + fillY + fillH + 5.5f * s),
            2.8f * s, 2.8f * s, liqPaint
        )

        // Meniscus highlight
        val meniscusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(if (animate) (185 + (sin(animT * 3.0) * 50).toInt()).coerceIn(130, 240) else 220, 255, 210, 210)
        }
        canvas.drawOval(
            RectF(ox + 13.4f * s, oy + fillY, ox + 18.6f * s, oy + fillY + 2.4f * s),
            meniscusPaint
        )

        // Spherical 3D bulb core + specular dot
        val bulbShader = RadialGradient(
            ox + 14.0f * s, oy + 40.8f * s, 8.2f * s,
            intArrayOf(Color.parseColor("#FF9999"), Color.parseColor("#EF4444"), Color.parseColor("#7F1D1D")),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(bulbCx, bulbCy, 6.8f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = bulbShader })
        val specPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(175, 255, 255, 255)
        }
        canvas.drawCircle(ox + 13.6f * s, oy + 40.4f * s, 2.1f * s, specPaint)

        // Glossy glass reflection strip
        val glassLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (1.2f * s).coerceAtLeast(0.8f)
            color = Color.argb(128, 255, 255, 255)
        }
        canvas.drawLine(ox + 12.6f * s, oy + 8f * s, ox + 12.6f * s, oy + 33f * s, glassLine)
    }

    internal fun drawDynamicBatteryIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        height: Float,
        scale: Float,
        batteryPercent: Int,
        isCharging: Boolean,
        animT: Double,
        animate: Boolean
    ) {
        val clamped = batteryPercent.coerceIn(0, 100)
        val palette = getBatteryZoneColor(clamped)
        val s = height / 52f
        val ox = cx - 16f * s
        val oy = cy - 26f * s

        val innerTop = 10.5f * s
        val innerBottom = 45.5f * s
        val innerMaxH = innerBottom - innerTop
        val fillH = (innerMaxH * clamped / 100f).coerceAtLeast(3.5f * s)
        val fillY = innerBottom - fillH

        // Zone-colored ambient glow
        val glowAlpha = if (animate) (95 + (sin(animT * 3.1) * 35).toInt()).coerceIn(60, 150) else 105
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, oy + 30f * s, 22f * s,
                intArrayOf(
                    Color.argb(glowAlpha, Color.red(palette.main), Color.green(palette.main), Color.blue(palette.main)),
                    Color.argb(0, Color.red(palette.main), Color.green(palette.main), Color.blue(palette.main))
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, oy + 30f * s, 22f * s, glowPaint)

        // Brushed metallic battery cap + endplate
        val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                ox + 10.5f * s, oy, ox + 21.5f * s, oy,
                intArrayOf(Color.parseColor("#94A3B8"), Color.parseColor("#F8FAFC"), Color.parseColor("#64748B")),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(
            RectF(ox + 10.5f * s, oy + 2.5f * s, ox + 21.5f * s, oy + 6.9f * s),
            1.8f * s, 1.8f * s, capPaint
        )

        // Outer metallic glass casing
        val bodyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                ox + 4.5f * s, oy, ox + 27.5f * s, oy,
                intArrayOf(Color.argb(200, 30, 41, 59), Color.argb(155, 15, 23, 42), Color.argb(205, 51, 65, 85)),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        val bodyStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.55f * s).coerceAtLeast(1f)
            shader = LinearGradient(
                ox + 4.5f * s, oy + 6.8f * s, ox + 27.5f * s, oy + 48.8f * s,
                intArrayOf(Color.argb(225, 255, 255, 255), Color.argb(110, 148, 163, 184), Color.argb(190, 226, 232, 240)),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        val bodyRect = RectF(ox + 4.5f * s, oy + 6.8f * s, ox + 27.5f * s, oy + 48.8f * s)
        canvas.drawRoundRect(bodyRect, 5.2f * s, 5.2f * s, bodyFill)
        canvas.drawRoundRect(bodyRect, 5.2f * s, 5.2f * s, bodyStroke)

        // Dark chamber track
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(136, 2, 6, 15)
        }
        canvas.drawRoundRect(
            RectF(ox + 7.8f * s, oy + innerTop, ox + 24.2f * s, oy + innerBottom),
            2.8f * s, 2.8f * s, trackPaint
        )

        // Dynamic zone-colored cylindrical liquid fill (Red <=33%, Yellow <=66%, Green >66%)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                ox + 8.2f * s, oy + innerBottom,
                ox + 23.8f * s, oy + fillY,
                intArrayOf(palette.main, palette.light, palette.deep),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(
            RectF(ox + 8.2f * s, oy + fillY, ox + 23.8f * s, oy + innerBottom),
            2.6f * s, 2.6f * s, fillPaint
        )

        // Rising micro-bubbles inside charging / active liquid column
        if (animate && fillH > 10f * s) {
            val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            for (bi in 0 until 3) {
                val bp = ((animT * (0.55 + bi * 0.18) + bi * 0.33) % 1.0).toFloat()
                val bx = ox + (11.2f + bi * 4.4f) * s + sin(animT * 2.5 + bi).toFloat() * 0.8f * s
                val by = oy + innerBottom - 2f * s - bp * (fillH - 4f * s)
                val ba = (sin(bp * Math.PI).toFloat() * 140f).toInt().coerceIn(0, 155)
                bubblePaint.color = Color.argb(ba, 255, 255, 255)
                canvas.drawCircle(bx, by, (0.95f + (bi % 2) * 0.4f) * s, bubblePaint)
            }
        }

        // Bright liquid meniscus line
        val topLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(238, Color.red(palette.light), Color.green(palette.light), Color.blue(palette.light))
        }
        val topLineY = (oy + fillY).coerceAtLeast(oy + innerTop)
        canvas.drawRoundRect(
            RectF(ox + 8.6f * s, topLineY, ox + 23.4f * s, topLineY + 2.1f * s),
            1f * s, 1f * s, topLinePaint
        )

        // Subtle 3-zone divider ticks
        val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (0.95f * s).coerceAtLeast(0.7f)
            color = Color.argb(145, 15, 23, 42)
        }
        val tick1Y = oy + innerBottom - innerMaxH / 3f
        val tick2Y = oy + innerBottom - (innerMaxH * 2f) / 3f
        canvas.drawLine(ox + 8f * s, tick1Y, ox + 24f * s, tick1Y, divPaint)
        canvas.drawLine(ox + 8f * s, tick2Y, ox + 24f * s, tick2Y, divPaint)

        // Glossy vertical glass reflection
        val glassLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (1.35f * s).coerceAtLeast(0.8f)
            color = Color.argb(115, 255, 255, 255)
        }
        canvas.drawLine(ox + 9.8f * s, oy + 11.5f * s, ox + 9.8f * s, oy + 43.5f * s, glassLine)

        // Lightning bolt overlay when charging
        if (isCharging) {
            val bolt = Path().apply {
                moveTo(ox + 18.2f * s, oy + 19f * s)
                lineTo(ox + 11.5f * s, oy + 29.2f * s)
                lineTo(ox + 16.2f * s, oy + 29.2f * s)
                lineTo(ox + 13.8f * s, oy + 37.5f * s)
                lineTo(ox + 20.5f * s, oy + 26.8f * s)
                lineTo(ox + 15.8f * s, oy + 26.8f * s)
                close()
            }
            val boltFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.WHITE
            }
            val boltStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeWidth = (0.9f * s).coerceAtLeast(0.7f)
                color = Color.argb(150, 15, 23, 42)
            }
            canvas.drawPath(bolt, boltFill)
            canvas.drawPath(bolt, boltStroke)
        }
    }
}
