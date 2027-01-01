package com.horawidget.command

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

object ShowcaseRenderer {

    private val SHOWCASE_MODES = setOf("gauges", "matrix", "waves", "radar", "mesh", "candles", "radarpro", "radarglow")

    fun isShowcaseMode(styleMode: String): Boolean = SHOWCASE_MODES.contains(styleMode)

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun heatColor(t: Float, alpha: Int = 255): Int {
        val c = t.coerceIn(0f, 1f)
        return when {
            c < 0.35f -> {
                val k = c / 0.35f
                Color.argb(alpha, lerp(56f, 74f, k).roundToInt(), lerp(189f, 222f, k).roundToInt(), lerp(248f, 222f, k).roundToInt())
            }
            c < 0.68f -> {
                val k = (c - 0.35f) / 0.33f
                Color.argb(alpha, lerp(74f, 250f, k).roundToInt(), lerp(222f, 204f, k).roundToInt(), lerp(222f, 92f, k).roundToInt())
            }
            else -> {
                val k = (c - 0.68f) / 0.32f
                Color.argb(alpha, lerp(250f, 249f, k).roundToInt(), lerp(204f, 115f, k).roundToInt(), lerp(92f, 68f, k).roundToInt())
            }
        }
    }

    private fun battZoneColor(pct: Int): Int = when {
        pct <= 33 -> Color.parseColor("#EF4444")
        pct <= 66 -> Color.parseColor("#FACC15")
        else -> Color.parseColor("#22C55E")
    }

    private fun tempSeries(count: Int, minC: Float, curC: Float, maxC: Float): FloatArray {
        val span = max(2f, maxC - minC)
        val curNorm = ((curC - minC) / span).coerceIn(0.18f, 0.86f)
        return FloatArray(count) { i ->
            val t = i.toFloat() / max(1, count - 1)
            val rise = 0.14f + 0.72f * t.toDouble().pow(1.15).toFloat()
            val wave = (sin(t * Math.PI * 3.1 - 0.9) * 0.08 + cos(t * Math.PI * 5.2 + 0.3) * 0.035).toFloat()
            val dist = kotlin.math.abs(t - 0.48f)
            val blend = if (dist < 0.2f) (1f - dist / 0.2f) * 0.28f else 0f
            (rise * (1f - blend) + curNorm * blend + wave).coerceIn(0.06f, 0.98f)
        }
    }

    private fun buildSmoothPath(xs: FloatArray, ys: FloatArray): Path {
        val p = Path()
        if (xs.isEmpty()) return p
        p.moveTo(xs[0], ys[0])
        for (i in 1 until xs.size) {
            val midX = (xs[i - 1] + xs[i]) * 0.5f
            p.cubicTo(midX, ys[i - 1], midX, ys[i], xs[i], ys[i])
        }
        return p
    }

    private fun drawShowcaseWeatherBackdrop(
        canvas: Canvas,
        s: StudioSettings,
        condition: String,
        animT: Double,
        useNativeLauncherAnims: Boolean
    ) {
        if (!s.showWeather) return
        val rect = RectF(4f, 6f, 364f, 210f)
        val isFrameless = s.styleMode == "gauges" || s.styleMode == "radar" || s.styleMode == "mesh"
        val showRectBackdrop = !isFrameless && s.opacityPercent > 4
        when (condition) {
            "sun" -> {
                val sunX = if (isFrameless) 184f else 274f
                val glowAlpha = if (showRectBackdrop) 95 else 52
                val sunGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        sunX, 34f, 118f,
                        intArrayOf(
                            Color.argb(glowAlpha, 255, 224, 130),
                            Color.argb((glowAlpha * 0.38f).roundToInt(), 255, 178, 48),
                            Color.argb(0, 255, 167, 38)
                        ),
                        floatArrayOf(0f, 0.48f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(sunX, 34f, 118f, sunGlow)
                if (s.animWeatherFx && !useNativeLauncherAnims) {
                    WidgetArtworkRenderer.drawDriftingCloud(canvas, 184f, 12f, 58f, animT, 0.04, 0.1, Color.argb(66, 255, 248, 225), Color.argb(28, 253, 224, 152))
                }
            }
            "cloud" -> {
                if (showRectBackdrop) {
                    val haze = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            0f, 0f, 0f, 145f,
                            intArrayOf(Color.argb(46, 148, 163, 184), Color.argb(14, 100, 116, 139), Color.argb(0, 15, 23, 42)),
                            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(rect, haze)
                }
                if (s.animWeatherFx && !useNativeLauncherAnims) {
                    WidgetArtworkRenderer.drawDriftingCloud(canvas, 184f, 10f, 70f, animT, 0.044, 0.08, Color.argb(92, 241, 245, 249), Color.argb(52, 148, 163, 184))
                    WidgetArtworkRenderer.drawDriftingCloud(canvas, 184f, 48f, 54f, animT, 0.032, 0.55, Color.argb(72, 226, 232, 240), Color.argb(38, 100, 116, 139))
                }
            }
            "rain" -> {
                if (showRectBackdrop) {
                    val mist = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            0f, 0f, 0f, 180f,
                            intArrayOf(Color.argb(56, 56, 189, 248), Color.argb(20, 30, 41, 59), Color.argb(0, 15, 23, 42)),
                            floatArrayOf(0f, 0.48f, 1f), Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(rect, mist)
                }
                if (s.animWeatherFx && !useNativeLauncherAnims) {
                    WidgetArtworkRenderer.drawDriftingCloud(canvas, 184f, 8f, 72f, animT, 0.052, 0.14, Color.argb(82, 148, 163, 184), Color.argb(58, 51, 65, 85))
                    WidgetArtworkRenderer.drawDriftingCloud(canvas, 184f, 34f, 52f, animT, 0.038, 0.62, Color.argb(68, 148, 163, 184), Color.argb(44, 51, 65, 85))
                    val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeWidth = 1.4f
                    }
                    for (i in 0 until 18) {
                        val sx = 18f + ((i * 53) % 330)
                        val p = ((animT * (0.6 + (i % 3) * 0.12) + i * 0.27) % 1.0).toFloat()
                        val sy = p * 210f
                        dp.color = Color.argb((sin(p * Math.PI).toFloat() * 145f).toInt().coerceIn(22, 155), 165, 224, 255)
                        canvas.drawLine(sx, sy, sx - 3.5f, sy + 14f, dp)
                    }
                }
            }
            "storm" -> {
                if (showRectBackdrop) {
                    val mist = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            0f, 0f, 0f, 190f,
                            intArrayOf(Color.argb(82, 51, 65, 85), Color.argb(30, 30, 41, 59), Color.argb(0, 15, 23, 42)),
                            floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(rect, mist)
                }
                if (s.animWeatherFx && !useNativeLauncherAnims) {
                    WidgetArtworkRenderer.drawDriftingCloud(canvas, 184f, 6f, 80f, animT, 0.06, 0.1, Color.argb(92, 148, 163, 184), Color.argb(78, 30, 41, 59))
                    WidgetArtworkRenderer.drawDriftingCloud(canvas, 184f, 28f, 58f, animT, 0.044, 0.6, Color.argb(76, 100, 116, 139), Color.argb(58, 15, 23, 42))
                    val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeWidth = 1.5f
                    }
                    for (i in 0 until 22) {
                        val sx = 14f + ((i * 47) % 340)
                        val p = ((animT * (0.76 + (i % 3) * 0.14) + i * 0.21) % 1.0).toFloat()
                        val sy = p * 212f
                        dp.color = Color.argb((sin(p * Math.PI).toFloat() * 165f).toInt().coerceIn(28, 175), 196, 226, 255)
                        canvas.drawLine(sx, sy, sx - 4f, sy + 15f, dp)
                    }
                    WidgetArtworkRenderer.drawThunderstormBolts(canvas, 20f, 12f, 328f, 192f, animT)
                }
            }
        }
    }

    private fun tintAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun blendColor(a: Int, b: Int, t: Float, alpha: Int): Int {
        val c = t.coerceIn(0f, 1f)
        return Color.argb(
            alpha.coerceIn(0, 255),
            lerp(Color.red(a).toFloat(), Color.red(b).toFloat(), c).roundToInt(),
            lerp(Color.green(a).toFloat(), Color.green(b).toFloat(), c).roundToInt(),
            lerp(Color.blue(a).toFloat(), Color.blue(b).toFloat(), c).roundToInt()
        )
    }

    private fun drawGlassCard(
        canvas: Canvas,
        rect: RectF,
        radius: Float,
        opacityPct: Int,
        s: StudioSettings,
        condition: String,
        animT: Double,
        useNativeLauncherAnims: Boolean
    ) {
        val isClear = opacityPct <= 4
        val strokePx = s.bezelWidthDp.coerceIn(0f, 6f) * 0.9f
        val fillCol = s.resolvedFillColor()
        val accentCol = s.resolvedAccentColor()

        if (!isClear) {
            val alphaBase = ((opacityPct.coerceIn(0, 100) / 100f) * 230f).roundToInt()
            val topCol = blendColor(fillCol, Color.rgb(185, 206, 232), 0.34f, (alphaBase * 0.86f).roundToInt())
            val midCol = tintAlpha(fillCol, alphaBase)
            val botCol = blendColor(fillCol, Color.rgb(8, 12, 20), 0.48f, (alphaBase * 1.05f).roundToInt().coerceAtMost(242))
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(topCol, midCol, botCol),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, radius, radius, cardPaint)
        }

        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)

        if (!isClear) {
            val sheenAlpha = ((opacityPct / 100f) * 52f).roundToInt().coerceIn(8, 48)
            val topSheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, rect.top, 0f, rect.top + rect.height() * 0.44f,
                    Color.argb(sheenAlpha, 255, 255, 255),
                    Color.argb(0, 255, 255, 255),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(RectF(rect.left, rect.top, rect.right, rect.top + rect.height() * 0.44f), topSheen)

            val glowStrength = (opacityPct / 100f).coerceIn(0.18f, 1f)
            val accentGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    rect.left + rect.width() * 0.14f, rect.top + rect.height() * 0.08f, rect.width() * 0.36f,
                    intArrayOf(tintAlpha(accentCol, (74f * glowStrength).roundToInt()), tintAlpha(accentCol, 0)),
                    floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rect, accentGlow)
            val amberGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    rect.right - rect.width() * 0.18f, rect.bottom - rect.height() * 0.04f, rect.width() * 0.36f,
                    intArrayOf(Color.argb((70f * glowStrength).roundToInt(), 251, 191, 36), Color.argb(0, 251, 191, 36)),
                    floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rect, amberGlow)
        }

        // Weather backdrop clipped cleanly inside card bounds (no rect mist when clear)
        drawShowcaseWeatherBackdrop(canvas, s, condition, animT, useNativeLauncherAnims)

        canvas.restore()

        if (strokePx > 0.1f) {
            val bezelCol = s.resolvedBezelColor()
            val edgeAlpha = if (isClear) 105 else 168
            val midAlpha = if (isClear) 42 else 68
            val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(tintAlpha(bezelCol, edgeAlpha), tintAlpha(bezelCol, midAlpha), tintAlpha(bezelCol, (edgeAlpha * 0.78f).roundToInt())),
                    floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, radius, radius, border)
        }
    }

    private fun metallicRimPaint(left: Float, top: Float, bottom: Float, width: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = width
            shader = LinearGradient(
                left, top, left, bottom,
                intArrayOf(Color.argb(175, 255, 255, 255), Color.argb(55, 148, 163, 184), Color.argb(98, 255, 255, 255)),
                floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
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
        currentTempC: Float,
        secProgress: Float,
        weatherCode: Int = 2,
        animTimeSeconds: Double = System.currentTimeMillis() / 1000.0,
        useNativeLauncherAnims: Boolean = false,
        weatherBmp: Bitmap? = null,
        windSpeedKmh: Float = -1f,
        rainProbPct: Int = -1
    ) {
        val iconScale = (settings.iconScalePercent.coerceIn(60, 220) / 100f)
        val sizeMult = settings.sizeScale()
        val isRadarTelemetry = settings.styleMode == "radarpro" || settings.styleMode == "radarglow"
        val showFooterTelemetry = settings.showWeather && !isRadarTelemetry
        val footerH = if (showFooterTelemetry) (20f + (iconScale - 1f).coerceAtLeast(0f) * 14f) else 0f
        val stageH = 216f + footerH
        val sx = (width * sizeMult) / 368f
        val sy = (height * sizeMult) / stageH
        val u = min(sx, sy)
        val ox = (width - 368f * u) * 0.5f
        val oy = (height - stageH * u) * 0.5f

        val minC = minText.replace(Regex("[^0-9.-]"), "").toFloatOrNull() ?: (currentTempC - 4f)
        val maxC = maxText.replace(Regex("[^0-9.-]"), "").toFloatOrNull() ?: (currentTempC + 2f)
        val tempFrac = ((currentTempC - minC) / max(1f, maxC - minC)).coerceIn(0.05f, 0.95f)
        val battPct = batteryPercent.coerceIn(0, 100)
        val battFrac = battPct / 100f
        val cityText = "${settings.cityName} | $tempText"
        val cleanMax = maxText.replace("▲", "").trim()
        val cleanMin = minText.replace("▼", "").trim()
        val condition = WidgetPrefs.resolveWeatherCondition(settings.weatherEffectMode, weatherCode)
        val isChargingVisual = isCharging || settings.previewChargingAnim
        val cityScale = (settings.cityFontScalePercent.coerceIn(80, 260) / 100f)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = settings.resolvedTextColor()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setShadowLayer(4f * u, 0f, 1.5f * u, Color.argb(185, 0, 0, 0))
        }
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        canvas.save()
        canvas.translate(ox, oy)
        canvas.scale(u, u)

        when (settings.styleMode) {
            "gauges" -> drawGauges(canvas, settings, battPct, battFrac, isChargingVisual, currentTempC, tempFrac, cleanMin, cleanMax, cityText, cityScale, iconScale, secProgress, condition, animTimeSeconds, useNativeLauncherAnims, weatherBmp, textPaint, bmpPaint)
            "matrix" -> drawMatrix(canvas, settings, battPct, battFrac, isChargingVisual, minC, currentTempC, maxC, cleanMin, tempText, cleanMax, cityText, cityScale, iconScale, condition, animTimeSeconds, useNativeLauncherAnims, weatherBmp, textPaint, bmpPaint)
            "waves" -> drawWaves(canvas, settings, battPct, battFrac, isChargingVisual, minC, currentTempC, maxC, cleanMin, cleanMax, cityText, cityScale, iconScale, condition, animTimeSeconds, useNativeLauncherAnims, weatherBmp, textPaint, bmpPaint)
            "radar" -> drawRadar(canvas, settings, battPct, battFrac, isChargingVisual, currentTempC, tempFrac, cleanMin, cleanMax, cityText, cityScale, iconScale, secProgress, condition, animTimeSeconds, useNativeLauncherAnims, weatherBmp, textPaint, bmpPaint)
            "mesh" -> drawMesh(canvas, settings, battPct, battFrac, isChargingVisual, currentTempC, tempFrac, cleanMin, cleanMax, cityText, cityScale, iconScale, condition, animTimeSeconds, useNativeLauncherAnims, weatherBmp, textPaint, bmpPaint)
            "candles" -> drawCandles(canvas, settings, battPct, battFrac, isChargingVisual, minC, currentTempC, maxC, cleanMin, tempText, cleanMax, cityText, cityScale, iconScale, condition, animTimeSeconds, useNativeLauncherAnims, weatherBmp, textPaint, bmpPaint)
            "radarpro" -> drawRadarTelemetry(context, canvas, settings, isGlow = false, battPct, battFrac, isChargingVisual, currentTempC, tempFrac, cleanMin, cleanMax, tempText, cityScale, iconScale, secProgress, condition, animTimeSeconds, useNativeLauncherAnims, windSpeedKmh, rainProbPct, textPaint)
            "radarglow" -> drawRadarTelemetry(context, canvas, settings, isGlow = true, battPct, battFrac, isChargingVisual, currentTempC, tempFrac, cleanMin, cleanMax, tempText, cityScale, iconScale, secProgress, condition, animTimeSeconds, useNativeLauncherAnims, windSpeedKmh, rainProbPct, textPaint)
        }

        if (showFooterTelemetry) {
            drawTelemetryStrip(
                context = context,
                canvas = canvas,
                cx = 184f,
                cy = 216f + footerH * 0.5f,
                scale = 1.0f,
                textColor = settings.resolvedTextColor(),
                windSpeedKmh = windSpeedKmh,
                rainProbPct = rainProbPct,
                textPaint = textPaint,
                animT = animTimeSeconds,
                animate = settings.animIcons3d,
                iconScale = iconScale
            )
        }

        canvas.restore()
    }

    private fun drawFittedText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Float,
        baseTextSize: Float,
        minTextSize: Float,
        paint: Paint
    ) {
        val savedSize = paint.textSize
        paint.textSize = baseTextSize
        val w = paint.measureText(text)
        if (w > maxWidth && w > 1f) {
            val scaled = (baseTextSize * (maxWidth / w)).coerceAtLeast(minTextSize)
            paint.textSize = scaled
            if (paint.measureText(text) > maxWidth) {
                var trimmed = text
                while (trimmed.length > 2 && paint.measureText("$trimmed…") > maxWidth) {
                    trimmed = trimmed.dropLast(1)
                }
                canvas.drawText(if (trimmed == text) text else "$trimmed…", x, y, paint)
                paint.textSize = savedSize
                return
            }
        }
        canvas.drawText(text, x, y, paint)
        paint.textSize = savedSize
    }

    private fun dayProgressFrac(): Float {
        val cal = java.util.Calendar.getInstance()
        val secs = cal.get(java.util.Calendar.HOUR_OF_DAY) * 3600 +
            cal.get(java.util.Calendar.MINUTE) * 60 +
            cal.get(java.util.Calendar.SECOND)
        return (secs / 86400f).coerceIn(0f, 1f)
    }

    private fun activeRingFrac(s: StudioSettings, battFrac: Float, secProgress: Float): Float =
        when (s.ringMode) {
            "battery" -> battFrac.coerceIn(0f, 1f)
            "day" -> dayProgressFrac()
            else -> secProgress.coerceIn(0f, 1f)
        }

    private fun sideSpreadShift(s: StudioSettings): Float =
        (s.sideSpread.coerceIn(0, 48) * 0.42f)

    private fun drawGauges(
        canvas: Canvas,
        s: StudioSettings,
        battPct: Int,
        battFrac: Float,
        isCharging: Boolean,
        curC: Float,
        tempFrac: Float,
        minLabel: String,
        maxLabel: String,
        cityText: String,
        cityScale: Float,
        iconScale: Float,
        secProgress: Float,
        condition: String,
        animT: Double,
        useNativeLauncherAnims: Boolean,
        weatherBmp: Bitmap?,
        textPaint: Paint,
        bmpPaint: Paint
    ) {
        drawShowcaseWeatherBackdrop(canvas, s, condition, animT, useNativeLauncherAnims)

        val isClear = s.opacityPercent <= 4
        val strokePx = s.bezelWidthDp.coerceIn(0f, 6f) * 0.9f
        val fillCol = s.resolvedFillColor()
        val bezelCol = s.resolvedBezelColor()
        val iconMult = iconScale.coerceIn(0.65f, 1.90f)

        fun dialPaint(cx: Float, cy: Float, r: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            val alphaBase = ((s.opacityPercent.coerceIn(0, 100) / 100f) * 228f).roundToInt()
            shader = RadialGradient(
                cx, cy - r * 0.45f, r * 1.48f,
                intArrayOf(
                    blendColor(fillCol, Color.rgb(195, 212, 232), 0.42f, (alphaBase * 0.72f).roundToInt()),
                    tintAlpha(fillCol, alphaBase),
                    blendColor(fillCol, Color.rgb(9, 12, 18), 0.52f, (alphaBase * 1.06f).roundToInt().coerceAtMost(242))
                ),
                floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP
            )
        }

        fun dialBorder(left: Float, top: Float, bottom: Float, w: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = w
            val edgeAlpha = if (isClear) 115 else 182
            shader = LinearGradient(
                left, top, left, bottom,
                intArrayOf(tintAlpha(bezelCol, edgeAlpha), tintAlpha(bezelCol, (edgeAlpha * 0.35f).roundToInt()), tintAlpha(bezelCol, (edgeAlpha * 0.62f).roundToInt())),
                floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
            )
        }

        val spreadShift = sideSpreadShift(s)
        if (s.showSides) {
            val save = canvas.saveLayer(-32f, 0f, 400f, 216f, null)

            // Left temperature dial (shifts outward by sideSpread)
            canvas.save()
            canvas.translate(-spreadShift, 0f)
            if (!isClear) {
                canvas.drawCircle(76f, 96f, 68f, dialPaint(76f, 96f, 68f))
            }
            if (strokePx > 0.1f) {
                canvas.drawCircle(76f, 96f, 68f, dialBorder(8f, 28f, 164f, strokePx))
            }
            // Left temperature arc + glowing needle
            val tArc = RectF(20f, 40f, 132f, 152f)
            val tGrad = LinearGradient(20f, 152f, 20f, 40f, intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#FDE68A"), Color.parseColor("#FB7185")), null, Shader.TileMode.CLAMP)
            canvas.drawArc(tArc, 112f, 136f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.2f; strokeCap = Paint.Cap.ROUND; shader = tGrad; alpha = 62 })
            canvas.drawArc(tArc, 112f, tempFrac * 136f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4.6f; strokeCap = Paint.Cap.ROUND; shader = tGrad })

            val tickP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(145, 255, 255, 255); strokeWidth = 0.8f }
            for (i in 0 until 24) {
                val a = Math.toRadians(112.0 + i * (136.0 / 23.0))
                val r1 = if (i % 6 == 0) 45f else 49f
                tickP.strokeWidth = if (i % 6 == 0) 1.5f else 0.75f
                canvas.drawLine((76 + r1 * cos(a)).toFloat(), (96 + r1 * sin(a)).toFloat(), (76 + 53 * cos(a)).toFloat(), (96 + 53 * sin(a)).toFloat(), tickP)
            }
            val tAngle = Math.toRadians(112.0 + tempFrac * 136.0)
            val tCol = heatColor(tempFrac)
            canvas.drawLine(76f, 96f, (76 + 48 * cos(tAngle)).toFloat(), (96 + 48 * sin(tAngle)).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tCol; alpha = 92; strokeWidth = 5.2f; strokeCap = Paint.Cap.ROUND })
            canvas.drawLine(76f, 96f, (76 + 48 * cos(tAngle)).toFloat(), (96 + 48 * sin(tAngle)).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tCol; strokeWidth = 2.8f; strokeCap = Paint.Cap.ROUND })
            canvas.drawCircle(76f, 96f, 7.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tCol; alpha = 85 })
            canvas.drawCircle(76f, 96f, 4.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            textPaint.textSize = 10f; textPaint.color = Color.parseColor("#FCA5A5"); canvas.drawText("$maxLabel ▲", 64f, 50f, textPaint)
            textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText(minLabel, 62f, 144f, textPaint)
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawThermometerIcon(canvas, 76f, 128f, 26f * iconMult, 1f, curC, animT, s.animIcons3d)
            }
            canvas.restore()

            // Right battery dial (shifts outward by sideSpread)
            canvas.save()
            canvas.translate(spreadShift, 0f)
            if (!isClear) {
                canvas.drawCircle(292f, 96f, 68f, dialPaint(292f, 96f, 68f))
            }
            if (strokePx > 0.1f) {
                canvas.drawCircle(292f, 96f, 68f, dialBorder(224f, 28f, 164f, strokePx))
            }
            // Right battery arc + glowing needle (unified Red <=33%, Yellow 34..66%, Green >=67%)
            val bArc = RectF(236f, 40f, 348f, 152f)
            val bCol = battZoneColor(battPct)
            val bPulse = if (s.animIcons3d || s.animCharging3d) (0.78f + 0.22f * sin(animT * 3.2).toFloat()) else 1f
            canvas.drawArc(bArc, -68f, 136f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.2f; strokeCap = Paint.Cap.ROUND; color = tintAlpha(bCol, (62 * bPulse).roundToInt()) })
            canvas.drawArc(bArc, 68f - battFrac * 136f, battFrac * 136f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4.6f; strokeCap = Paint.Cap.ROUND; color = bCol })
            for (i in 0 until 24) {
                val a = Math.toRadians(-68.0 + i * (136.0 / 23.0))
                val r1 = if (i % 6 == 0) 45f else 49f
                tickP.strokeWidth = if (i % 6 == 0) 1.5f else 0.75f
                canvas.drawLine((292 + r1 * cos(a)).toFloat(), (96 + r1 * sin(a)).toFloat(), (292 + 53 * cos(a)).toFloat(), (96 + 53 * sin(a)).toFloat(), tickP)
            }
            val bAngle = Math.toRadians(68.0 - battFrac * 136.0)
            canvas.drawLine(292f, 96f, (292 + 48 * cos(bAngle)).toFloat(), (96 + 48 * sin(bAngle)).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bCol; alpha = (95 * bPulse).roundToInt(); strokeWidth = 5.2f; strokeCap = Paint.Cap.ROUND })
            canvas.drawLine(292f, 96f, (292 + 48 * cos(bAngle)).toFloat(), (96 + 48 * sin(bAngle)).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bCol; strokeWidth = 2.8f; strokeCap = Paint.Cap.ROUND })
            canvas.drawCircle(292f, 96f, 7.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bCol; alpha = (90 * bPulse).roundToInt() })
            canvas.drawCircle(292f, 96f, 4.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            textPaint.textSize = 14f; textPaint.color = bCol; canvas.drawText("$battPct%${if (isCharging) "⚡" else ""}", 292f, 80f, textPaint)
            textPaint.textSize = 9f; textPaint.color = Color.parseColor("#E2E8F0"); canvas.drawText("100%", 302f, 49f, textPaint); canvas.drawText("0%", 302f, 144f, textPaint)
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawDynamicBatteryIcon(canvas, 292f, 128f, 24f * iconMult, 1f, battPct, isCharging, animT, s.animIcons3d || s.animCharging3d)
            }
            canvas.restore()

            val clearP = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) }
            canvas.drawCircle(184f, 96f, 72f, clearP)
            canvas.restoreToCount(save)
        }

        // Center chronometer dial with brushed metallic bevel & upper glass arc
        if (!isClear) {
            canvas.drawCircle(184f, 96f, 72f, dialPaint(184f, 96f, 72f))
        }
        if (strokePx > 0.1f) {
            canvas.drawCircle(184f, 96f, 72f, dialBorder(112f, 24f, 168f, strokePx * 1.15f))
        }
        val ringSweep = activeRingFrac(s, battFrac, secProgress) * 360f
        canvas.drawArc(RectF(124f, 36f, 244f, 156f), -145f, 110f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f; strokeCap = Paint.Cap.ROUND; color = Color.argb(56, 255, 255, 255) })
        canvas.drawArc(RectF(116.5f, 28.5f, 251.5f, 163.5f), -90f, ringSweep, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.4f; strokeCap = Paint.Cap.ROUND; color = s.resolvedAccentColor(); alpha = 64 })
        canvas.drawArc(RectF(116.5f, 28.5f, 251.5f, 163.5f), -90f, ringSweep, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.8f; strokeCap = Paint.Cap.ROUND; color = s.resolvedAccentColor() })
        if (s.showDayWithSeconds) {
            val daySweep = dayProgressFrac() * 360f
            val dayRect = RectF(127.5f, 39.5f, 240.5f, 152.5f)
            canvas.drawArc(dayRect, -90f, 360f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f; color = Color.argb(36, 245, 158, 11) })
            canvas.drawArc(dayRect, -90f, daySweep, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f; strokeCap = Paint.Cap.ROUND; color = Color.parseColor("#F59E0B") })
        }
        val tickP = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 48) {
            val a = Math.toRadians(i * (360.0 / 48.0))
            val major = i % 12 == 0
            val r1 = if (major) 58f else 62f
            tickP.color = Color.argb(if (major) 225 else 85, 255, 255, 255)
            tickP.strokeWidth = if (major) 1.8f else 0.8f
            canvas.drawLine((184 + r1 * cos(a)).toFloat(), (96 + r1 * sin(a)).toFloat(), (184 + 66 * cos(a)).toFloat(), (96 + 66 * sin(a)).toFloat(), tickP)
        }

        // Weather icon + city label (respects cityPosition: inside center dial vs below)
        if (s.showWeather) {
            if (s.cityPosition == "inside") {
                val baseSize = (10.2f * cityScale.coerceAtMost(1.32f)).coerceIn(8.5f, 13.5f)
                textPaint.color = s.resolvedTextColor()
                val iconSz = if (s.showIcons3d && weatherBmp != null) (20f * iconScale).coerceIn(14f, 26f) else 0f
                if (iconSz > 0f && weatherBmp != null) {
                    val iy = 54f - iconSz * 0.5f
                    canvas.drawBitmap(weatherBmp, null, RectF(184f - iconSz * 0.5f, iy, 184f + iconSz * 0.5f, iy + iconSz), bmpPaint)
                }
                textPaint.textAlign = Paint.Align.CENTER
                drawFittedText(canvas, cityText, 184f, if (s.clockPosition == "above") 138f else 144f, 102f, baseSize, 7.5f, textPaint)
            } else {
                val iconSz = if (s.showIcons3d && weatherBmp != null) (28f * iconScale).coerceIn(18f, 38f) else 0f
                val gap = if (iconSz > 0f) 6f else 0f
                val maxLabelW = (340f - iconSz - gap).coerceAtLeast(100f)
                val baseSize = (14f * cityScale).coerceIn(10f, 28f)
                textPaint.textSize = baseSize
                val rawW = textPaint.measureText(cityText)
                val fitSize = if (rawW > maxLabelW && rawW > 1f) (baseSize * (maxLabelW / rawW)).coerceAtLeast(9f) else baseSize
                textPaint.textSize = fitSize
                var renderLabel = cityText
                if (textPaint.measureText(renderLabel) > maxLabelW) {
                    while (renderLabel.length > 2 && textPaint.measureText("$renderLabel…") > maxLabelW) {
                        renderLabel = renderLabel.dropLast(1)
                    }
                    if (renderLabel != cityText) renderLabel = "$renderLabel…"
                }
                val labelW = textPaint.measureText(renderLabel)
                textPaint.color = s.resolvedTextColor()
                val startX = 184f - (iconSz + gap + labelW) * 0.5f
                if (iconSz > 0f && weatherBmp != null) {
                    val iy = 194f - iconSz * 0.5f
                    canvas.drawBitmap(weatherBmp, null, RectF(startX, iy, startX + iconSz, iy + iconSz), bmpPaint)
                }
                textPaint.textAlign = Paint.Align.LEFT
                canvas.drawText(renderLabel, startX + iconSz + gap, 199f, textPaint)
                textPaint.textAlign = Paint.Align.CENTER
            }
        }
    }

    private fun drawMatrix(
        canvas: Canvas,
        s: StudioSettings,
        battPct: Int,
        battFrac: Float,
        isCharging: Boolean,
        minC: Float,
        curC: Float,
        maxC: Float,
        minLabel: String,
        tempText: String,
        maxLabel: String,
        cityText: String,
        cityScale: Float,
        iconScale: Float,
        condition: String,
        animT: Double,
        useNativeLauncherAnims: Boolean,
        weatherBmp: Bitmap?,
        textPaint: Paint,
        bmpPaint: Paint
    ) {
        drawGlassCard(canvas, RectF(4f, 6f, 364f, 210f), 22f, s.opacityPercent, s, condition, animT, useNativeLauncherAnims)

        if (s.showWeather) {
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawThermometerIcon(canvas, 214f, 44f, (28f * iconScale).coerceIn(20f, 46f), 1f, curC, animT, s.animIcons3d)
            }
            if (s.showIcons3d && weatherBmp != null) {
                val ws = (42f * iconScale).coerceIn(28f, 64f)
                canvas.drawBitmap(weatherBmp, null, RectF(264f - ws * 0.5f, 37f - ws * 0.5f, 264f + ws * 0.5f, 37f + ws * 0.5f), bmpPaint)
            }
            textPaint.color = s.resolvedTextColor()
            drawFittedText(canvas, cityText, 262f, 74f, 88f, (11.5f * cityScale).coerceIn(9.5f, 19f), 7.5f, textPaint)
        }

        // Bottom thermal LED dot-matrix
        val cols = 30
        val rows = 9
        val vals = tempSeries(cols, minC, curC, maxC)
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (c in 0 until cols) {
            val filled = max(1, (vals[c] * rows).roundToInt())
            val col = heatColor(c.toFloat() / (cols - 1))
            for (r in 0 until rows) {
                val active = r < filled
                val x = 22f + c * 9.0f
                val y = 188f - r * 8.4f
                cellPaint.color = if (active) {
                    Color.argb((95 + (r.toFloat() / rows) * 160).roundToInt(), Color.red(col), Color.green(col), Color.blue(col))
                } else {
                    Color.argb(18, 255, 255, 255)
                }
                canvas.drawRoundRect(RectF(x, y, x + 6.4f, y + 5.8f), 1.3f, 1.3f, cellPaint)
            }
        }
        val minIdx = vals.indices.minByOrNull { vals[it] } ?: 2
        val maxIdx = vals.indices.maxByOrNull { vals[it] } ?: cols - 3
        val markers = listOf(
            Triple(minIdx, "$minLabel ▼", Color.parseColor("#38BDF8")),
            Triple((cols * 0.48f).toInt(), tempText, Color.parseColor("#FDE047")),
            Triple(maxIdx, "$maxLabel ▲", Color.parseColor("#FB923C"))
        )
        textPaint.textSize = 10f
        for ((idx, label, col) in markers) {
            val px = 25.2f + idx * 9.0f
            val py = 189f - (vals[idx] * rows).roundToInt() * 8.4f
            canvas.drawCircle(px, py, 5.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; alpha = 92 })
            canvas.drawCircle(px, py, 2.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            textPaint.color = col
            canvas.drawText(label, px, max(106f, py - 9f), textPaint)
        }

        // Right 3D liquid glass battery capsule + live icon
        if (s.showSides) {
            canvas.save()
            canvas.translate(sideSpreadShift(s) * 0.25f, 0f)
            val bCol = battZoneColor(battPct)
            canvas.drawLine(312f, 22f, 312f, 194f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(46, 255, 255, 255); strokeWidth = 1f })
            textPaint.textSize = 11.5f; textPaint.color = bCol
            canvas.drawText("$battPct%", 338f, 30f, textPaint)
            canvas.drawRoundRect(RectF(330f, 40f, 346f, 166f), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 0, 0, 0) })
            val fillH = (118f * battFrac).coerceAtLeast(10f)
            val topY = 162f - fillH
            val midZoneCol = Color.parseColor("#FACC15")
            val lowZoneCol = Color.parseColor("#EF4444")
            val gradCols = when {
                battPct >= 67 -> intArrayOf(bCol, midZoneCol, lowZoneCol)
                battPct >= 34 -> intArrayOf(midZoneCol, Color.parseColor("#F59E0B"), lowZoneCol)
                else -> intArrayOf(lowZoneCol, Color.parseColor("#B91C1C"))
            }
            canvas.drawRoundRect(RectF(333f, topY, 343f, 162f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(333f, topY, 333f, 162f, gradCols, null, Shader.TileMode.CLAMP)
            })
            // Specular reflection stripe on capsule glass
            canvas.drawLine(334.5f, 46f, 334.5f, 158f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(105, 255, 255, 255); strokeWidth = 1.6f; strokeCap = Paint.Cap.ROUND })
            canvas.drawRoundRect(RectF(330f, 40f, 346f, 166f), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.3f; color = tintAlpha(bCol, 130) })
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawDynamicBatteryIcon(canvas, 338f, 186f, (22f * iconScale).coerceIn(16f, 38f), 1f, battPct, isCharging, animT, s.animIcons3d || s.animCharging3d)
            } else if (isCharging) {
                textPaint.textSize = 11f; canvas.drawText("⚡", 338f, 194f, textPaint)
            }
            canvas.restore()
        }
    }

    private fun drawWaves(
        canvas: Canvas,
        s: StudioSettings,
        battPct: Int,
        battFrac: Float,
        isCharging: Boolean,
        minC: Float,
        curC: Float,
        maxC: Float,
        minLabel: String,
        maxLabel: String,
        cityText: String,
        cityScale: Float,
        iconScale: Float,
        condition: String,
        animT: Double,
        useNativeLauncherAnims: Boolean,
        weatherBmp: Bitmap?,
        textPaint: Paint,
        bmpPaint: Paint
    ) {
        drawGlassCard(canvas, RectF(4f, 6f, 364f, 210f), 22f, s.opacityPercent, s, condition, animT, useNativeLauncherAnims)

        if (s.showWeather) {
            if (s.showIcons3d && weatherBmp != null) {
                val ws = (42f * iconScale).coerceIn(28f, 64f)
                canvas.drawBitmap(weatherBmp, null, RectF(266f - ws * 0.5f, 37f - ws * 0.5f, 266f + ws * 0.5f, 37f + ws * 0.5f), bmpPaint)
            }
            textPaint.color = s.resolvedTextColor()
            drawFittedText(canvas, cityText, 264f, 74f, 96f, (11.5f * cityScale).coerceIn(9.5f, 19f), 7.5f, textPaint)
        }

        // Left thermometer icon + min/max
        if (s.showIcons3d) {
            WidgetArtworkRenderer.drawThermometerIcon(canvas, 36f, 128f, (32f * iconScale).coerceIn(22f, 52f), 1f, curC, animT, s.animIcons3d)
        }
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = 10.5f; textPaint.color = Color.parseColor("#FDE68A"); canvas.drawText("$maxLabel ▲", 18f, 164f, textPaint)
        textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText("$minLabel ▼", 18f, 180f, textPaint)
        textPaint.textAlign = Paint.Align.CENTER

        // Grid + 3 layered thermal waves with glow pass
        val gridP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(28, 255, 255, 255); strokeWidth = 0.9f }
        for (gy in floatArrayOf(122f, 152f, 182f)) canvas.drawLine(64f, gy, 304f, gy, gridP)

        val n = 18
        val vals = tempSeries(n, minC, curC, maxC)
        val xs = FloatArray(n) { 64f + (it.toFloat() / (n - 1)) * 240f }
        val waves = listOf(
            Triple(164f, 48f, Color.parseColor("#FB923C")),
            Triple(178f, 38f, Color.parseColor("#34D399")),
            Triple(190f, 28f, Color.parseColor("#38BDF8"))
        )
        for ((baseY, amp, col) in waves) {
            val ys = FloatArray(n) { baseY - vals[it] * amp }
            val lineP = buildSmoothPath(xs, ys)
            val fillP = Path(lineP).apply {
                lineTo(xs.last(), 196f)
                lineTo(xs.first(), 196f)
                close()
            }
            canvas.drawPath(fillP, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, baseY - amp, 0f, 196f, Color.argb(82, Color.red(col), Color.green(col), Color.blue(col)), Color.argb(0, Color.red(col), Color.green(col), Color.blue(col)), Shader.TileMode.CLAMP)
            })
            canvas.drawPath(lineP, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.2f; strokeCap = Paint.Cap.ROUND; color = col; alpha = 62 })
            canvas.drawPath(lineP, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.6f; strokeCap = Paint.Cap.ROUND; color = col })
        }

        // Right vertical LED segmented battery bar + live icon
        if (s.showSides) {
            canvas.save()
            canvas.translate(sideSpreadShift(s) * 0.25f, 0f)
            val bZoneCol = battZoneColor(battPct)
            textPaint.textSize = 11f; textPaint.color = bZoneCol
            canvas.drawText("$battPct%", 336f, 28f, textPaint)
            canvas.drawRoundRect(RectF(324f, 38f, 348f, 166f), 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(95, 0, 0, 0) })
            canvas.drawRoundRect(RectF(324f, 38f, 348f, 166f), 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = tintAlpha(bZoneCol, 108) })
            val segs = 18
            val filled = (battFrac * segs).roundToInt()
            for (i in 0 until segs) {
                val on = i < filled
                val segY = 159f - i * 6.6f
                val col = when { i < 6 -> Color.parseColor("#EF4444"); i < 12 -> Color.parseColor("#FACC15"); else -> Color.parseColor("#22C55E") }
                if (on && i == filled - 1) {
                    canvas.drawRoundRect(RectF(326f, segY - 1.5f, 346f, segY + 5.5f), 2f, 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; alpha = 95 })
                }
                canvas.drawRoundRect(RectF(328f, segY, 344f, segY + 4.1f), 1.5f, 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (on) col else Color.argb(28, 255, 255, 255) })
            }
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawDynamicBatteryIcon(canvas, 336f, 186f, (22f * iconScale).coerceIn(16f, 38f), 1f, battPct, isCharging, animT, s.animIcons3d || s.animCharging3d)
            }
            canvas.restore()
        }
    }

    private fun drawRadar(
        canvas: Canvas,
        s: StudioSettings,
        battPct: Int,
        battFrac: Float,
        isCharging: Boolean,
        curC: Float,
        tempFrac: Float,
        minLabel: String,
        maxLabel: String,
        cityText: String,
        cityScale: Float,
        iconScale: Float,
        secProgress: Float,
        condition: String,
        animT: Double,
        useNativeLauncherAnims: Boolean,
        weatherBmp: Bitmap?,
        textPaint: Paint,
        bmpPaint: Paint
    ) {
        drawShowcaseWeatherBackdrop(canvas, s, condition, animT, useNativeLauncherAnims)

        val isClear = s.opacityPercent <= 4
        val strokePx = s.bezelWidthDp.coerceIn(0f, 6f) * 0.9f
        val fillCol = s.resolvedFillColor()
        val accentCol = s.resolvedAccentColor()
        val iconMult = iconScale.coerceIn(0.65f, 1.90f)

        val spreadShift = sideSpreadShift(s)
        // Left curved thermal arc + live thermometer icon
        if (s.showSides) {
            canvas.save()
            canvas.translate(-spreadShift * 0.6f, 0f)
            val tArc = RectF(44f, 0f, 260f, 216f)
            val tGrad = LinearGradient(44f, 216f, 44f, 0f, intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#FBBF24"), Color.parseColor("#FB7185")), null, Shader.TileMode.CLAMP)
            canvas.drawArc(tArc, 152f, 56f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 6.2f; strokeCap = Paint.Cap.ROUND; shader = tGrad; alpha = 64 })
            canvas.drawArc(tArc, 208f - tempFrac * 56f, tempFrac * 56f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.6f; strokeCap = Paint.Cap.ROUND; shader = tGrad })
            textPaint.textSize = 11.5f; textPaint.color = Color.parseColor("#FCA5A5"); canvas.drawText("$maxLabel ▲", 66f, 46f, textPaint)
            textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText("$minLabel ▼", 66f, 178f, textPaint)
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawThermometerIcon(canvas, 34f, 108f, 38f * iconMult, 1f, curC, animT, s.animIcons3d)
            }
            canvas.restore()
        }

        // Center 3D HUD orbital rings + specular arc + waveform
        val rg = LinearGradient(102f, 26f, 266f, 190f, intArrayOf(accentCol, Color.parseColor("#5EEAD4"), Color.parseColor("#F59E0B")), null, Shader.TileMode.CLAMP)
        if (!isClear) {
            val alphaBase = ((s.opacityPercent.coerceIn(0, 100) / 100f) * 215f).roundToInt()
            canvas.drawCircle(184f, 108f, 82f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    184f, 78f, 104f,
                    intArrayOf(
                        tintAlpha(accentCol, (alphaBase * 0.35f).roundToInt()),
                        tintAlpha(fillCol, (alphaBase * 0.85f).roundToInt()),
                        blendColor(fillCol, Color.rgb(6, 10, 18), 0.55f, alphaBase)
                    ),
                    floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP
                )
            })
        }
        if (strokePx > 0.1f) {
            canvas.drawCircle(184f, 108f, 82f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (strokePx * 1.15f).coerceIn(0.8f, 5.2f); shader = rg })
        }
        canvas.drawCircle(184f, 108f, 72f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = Color.argb(68, 255, 255, 255) })
        canvas.drawArc(RectF(118f, 42f, 250f, 174f), -140f, 100f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; strokeCap = Paint.Cap.ROUND; color = Color.argb(56, 255, 255, 255) })

        // Metric progress ring (seconds / battery / day) + optional golden 24h inner arc
        val ringSweep = activeRingFrac(s, battFrac, secProgress) * 360f
        val ringRect = RectF(108.5f, 32.5f, 259.5f, 183.5f)
        canvas.drawArc(ringRect, -90f, ringSweep, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.4f; strokeCap = Paint.Cap.ROUND; color = accentCol; alpha = 56 })
        canvas.drawArc(ringRect, -90f, ringSweep, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.6f; strokeCap = Paint.Cap.ROUND; color = accentCol })
        if (s.showDayWithSeconds) {
            val dayRect = RectF(119f, 43f, 249f, 173f)
            canvas.drawArc(dayRect, -90f, 360f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; color = Color.argb(34, 245, 158, 11) })
            canvas.drawArc(dayRect, -90f, dayProgressFrac() * 360f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f; strokeCap = Paint.Cap.ROUND; color = Color.parseColor("#F59E0B") })
        }

        val wave = Path()
        for (i in 0..64) {
            val a = (i.toFloat() / 64f) * Math.PI * 2.0
            val rad = (52 + sin(a * 5 + 0.5) * 6 + cos(a * 8) * 3.5).toFloat()
            val px = (184f + rad * cos(a)).toFloat()
            val py = (108f + rad * sin(a)).toFloat()
            if (i == 0) wave.moveTo(px, py) else wave.lineTo(px, py)
        }
        wave.close()
        canvas.drawPath(wave, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tintAlpha(accentCol, 28) })
        canvas.drawPath(wave, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.0f; shader = rg })

        // Rotating sweep indicator synced to seconds / radarSpeedPercent
        // When native 60fps launcher spinner runs (speedPct != 100), skip static canvas needle so there is no double hand!
        val speedPct = s.radarSpeedPercent.coerceIn(25, 1200)
        val useNativeFastSweep = useNativeLauncherAnims && s.animRing && speedPct != 100
        if (!useNativeFastSweep) {
            val sweepNorm = if (speedPct == 100) {
                secProgress
            } else {
                val cycleSec = 60.0 / (speedPct / 100.0)
                ((((animT % cycleSec) + cycleSec) % cycleSec) / cycleSec).toFloat()
            }
            val sweepDeg = sweepNorm * 360f - 90f
            canvas.drawArc(RectF(106f, 30f, 262f, 186f), sweepDeg - 48f, 48f, true, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tintAlpha(accentCol, 52) })
            val sa = Math.toRadians(sweepDeg.toDouble())
            canvas.drawLine(184f, 108f, (184 + 78 * cos(sa)).toFloat(), (108 + 78 * sin(sa)).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FDE047"); strokeWidth = 2.0f })
            canvas.drawCircle((184 + 78 * cos(sa)).toFloat(), (108 + 78 * sin(sa)).toFloat(), 6.0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tintAlpha(accentCol, 90) })
            canvas.drawCircle((184 + 78 * cos(sa)).toFloat(), (108 + 78 * sin(sa)).toFloat(), 3.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        }

        // Right vertical LED battery + live icon
        if (s.showSides) {
            canvas.save()
            canvas.translate(spreadShift * 0.5f, 0f)
            val bZoneCol = battZoneColor(battPct)
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawDynamicBatteryIcon(canvas, 308f, 24f, 18f * iconMult, 1f, battPct, isCharging, animT, s.animIcons3d || s.animCharging3d)
            }
            textPaint.textSize = 11.5f; textPaint.color = bZoneCol; canvas.drawText("$battPct%", 332f, 28f, textPaint)
            canvas.drawRoundRect(RectF(314f, 38f, 338f, 122f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(122, 0, 0, 0) })
            canvas.drawRoundRect(RectF(314f, 38f, 338f, 122f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.1f; color = tintAlpha(bZoneCol, 118) })
            val segs = 13
            val filled = (battFrac * segs).roundToInt()
            for (i in 0 until segs) {
                val on = i < filled
                val y = 114f - i * 5.6f
                val col = when { i < 4 -> Color.parseColor("#EF4444"); i < 9 -> Color.parseColor("#FACC15"); else -> Color.parseColor("#22C55E") }
                if (on && i == filled - 1) {
                    canvas.drawRoundRect(RectF(316f, y - 1f, 336f, y + 4.8f), 1.5f, 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; alpha = 95 })
                }
                canvas.drawRoundRect(RectF(318f, y, 334f, y + 3.6f), 1.2f, 1.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (on) col else Color.argb(24, 255, 255, 255) })
            }
            if (s.showWeather && s.cityPosition != "inside") {
                if (s.showIcons3d && weatherBmp != null) {
                    val ws = (40f * iconScale).coerceIn(26f, 60f)
                    canvas.drawBitmap(weatherBmp, null, RectF(320f - ws * 0.5f, 160f - ws * 0.5f, 320f + ws * 0.5f, 160f + ws * 0.5f), bmpPaint)
                }
                textPaint.color = s.resolvedTextColor()
                drawFittedText(canvas, cityText, 316f, 198f, 84f, (10.5f * cityScale).coerceIn(9f, 17f), 7.2f, textPaint)
            }
            canvas.restore()
        }
        if (s.showWeather && s.cityPosition == "inside") {
            if (s.showIcons3d && weatherBmp != null) {
                val ws = (22f * iconScale).coerceIn(15f, 34f)
                canvas.drawBitmap(weatherBmp, null, RectF(184f - ws * 0.5f, 60f - ws * 0.5f, 184f + ws * 0.5f, 60f + ws * 0.5f), bmpPaint)
            }
            textPaint.color = s.resolvedTextColor()
            drawFittedText(canvas, cityText, 184f, if (s.clockPosition == "above") 148f else 156f, 112f, (10.2f * cityScale.coerceAtMost(1.45f)).coerceIn(8.5f, 15f), 7.2f, textPaint)
        }
    }

    private fun drawMesh(
        canvas: Canvas,
        s: StudioSettings,
        battPct: Int,
        battFrac: Float,
        isCharging: Boolean,
        curC: Float,
        tempFrac: Float,
        minLabel: String,
        maxLabel: String,
        cityText: String,
        cityScale: Float,
        iconScale: Float,
        condition: String,
        animT: Double,
        useNativeLauncherAnims: Boolean,
        weatherBmp: Bitmap?,
        textPaint: Paint,
        bmpPaint: Paint
    ) {
        drawShowcaseWeatherBackdrop(canvas, s, condition, animT, useNativeLauncherAnims)

        val iconMult = iconScale.coerceIn(0.65f, 1.90f)
        val accentCol = s.resolvedAccentColor()

        // Left curved thermal bar + live thermometer icon
        if (s.showSides) {
            val tArc = RectF(48f, -16f, 284f, 220f)
            val tGrad = LinearGradient(48f, 220f, 48f, -16f, intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#FDE047"), Color.parseColor("#FB7185")), null, Shader.TileMode.CLAMP)
            canvas.drawArc(tArc, 152f, 56f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 8.0f; strokeCap = Paint.Cap.ROUND; shader = tGrad; alpha = 62 })
            canvas.drawArc(tArc, 208f - tempFrac * 56f, tempFrac * 56f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 6.5f; strokeCap = Paint.Cap.ROUND; shader = tGrad })
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawThermometerIcon(canvas, 34f, 92f, 38f * iconMult, 1f, curC, animT, s.animIcons3d)
            }
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.textSize = 11.5f; textPaint.color = Color.parseColor("#FCA5A5"); canvas.drawText("$maxLabel ▲", 76f, 92f, textPaint)
            textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText("$minLabel ▼", 76f, 112f, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
        }

        // Bottom 3D wireframe undulating wave with glow pass
        val meshGrad = LinearGradient(40f, 170f, 290f, 140f, accentCol, Color.parseColor("#FBBF24"), Shader.TileMode.CLAMP)
        for (row in 0 until 7) {
            val yBase = 168f + row * 4.5f
            val amp = 14f - row * 1.1f
            val xs = FloatArray(24) { 42f + (it / 23f) * 240f }
            val ys = FloatArray(24) {
                val t = it / 23f
                (yBase - sin(t * Math.PI * 2.1 - 0.5) * amp - t * 16f + cos(t * Math.PI * 4.0 + row * 0.4) * 3.5).toFloat()
            }
            val p = buildSmoothPath(xs, ys)
            if (row == 0) {
                canvas.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.4f; shader = meshGrad; alpha = 68 })
            }
            canvas.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = if (row == 0) 2.2f else 0.95f
                shader = meshGrad
                alpha = if (row == 0) 248 else 138 - row * 12
            })
        }
        canvas.drawCircle(96f, 176f, 6.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentCol; alpha = 78 })
        canvas.drawCircle(96f, 176f, 3.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        textPaint.textSize = 11f; textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText("$minLabel ▼", 96f, 158f, textPaint)
        canvas.drawCircle(242f, 144f, 6.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FDE047"); alpha = 82 })
        canvas.drawCircle(242f, 144f, 3.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        textPaint.color = Color.parseColor("#FDBA74"); canvas.drawText("$maxLabel ▲", 242f, 128f, textPaint)

        // Right 3D liquid glass battery tube with meniscus & glossy stripe
        if (s.showSides) {
            val bZoneCol = battZoneColor(battPct)
            val bLightCol = when {
                battPct <= 33 -> Color.parseColor("#FCA5A5")
                battPct <= 66 -> Color.parseColor("#FEF08A")
                else -> Color.parseColor("#86EFAC")
            }
            textPaint.textSize = 13f; textPaint.color = bZoneCol; canvas.drawText("$battPct%${if (isCharging) "⚡" else ""}", 294f, 102f, textPaint)
            canvas.drawRoundRect(RectF(318f, 66f, 350f, 126f), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(122, 0, 0, 0) })
            val fillH = (52f * battFrac).coerceAtLeast(8f)
            canvas.drawRoundRect(RectF(322f, 122f - fillH, 346f, 122f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(322f, 122f - fillH, 322f, 122f, bLightCol, bZoneCol, Shader.TileMode.CLAMP)
            })
            // Liquid meniscus line + vertical specular glass highlight
            canvas.drawRoundRect(RectF(323f, 122f - fillH, 345f, 124.5f - fillH), 1.5f, 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 255, 255, 255) })
            canvas.drawLine(325f, 72f, 325f, 118f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(95, 255, 255, 255); strokeWidth = 2.6f; strokeCap = Paint.Cap.ROUND })
            canvas.drawRoundRect(RectF(318f, 66f, 350f, 126f), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; color = tintAlpha(bZoneCol, 175) })
        }

        if (s.showWeather) {
            if (s.showIcons3d && weatherBmp != null) {
                val ws = (38f * iconScale).coerceIn(26f, 58f)
                canvas.drawBitmap(weatherBmp, null, RectF(320f - ws * 0.5f, 163f - ws * 0.5f, 320f + ws * 0.5f, 163f + ws * 0.5f), bmpPaint)
            }
            textPaint.color = s.resolvedTextColor()
            drawFittedText(canvas, cityText, 316f, 200f, 88f, (11f * cityScale).coerceIn(9f, 18f), 7.2f, textPaint)
        }
    }

    private fun drawCandles(
        canvas: Canvas,
        s: StudioSettings,
        battPct: Int,
        battFrac: Float,
        isCharging: Boolean,
        minC: Float,
        curC: Float,
        maxC: Float,
        minLabel: String,
        tempText: String,
        maxLabel: String,
        cityText: String,
        cityScale: Float,
        iconScale: Float,
        condition: String,
        animT: Double,
        useNativeLauncherAnims: Boolean,
        weatherBmp: Bitmap?,
        textPaint: Paint,
        bmpPaint: Paint
    ) {
        drawGlassCard(canvas, RectF(4f, 6f, 364f, 210f), 22f, s.opacityPercent, s, condition, animT, useNativeLauncherAnims)

        if (s.showWeather) {
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawThermometerIcon(canvas, 198f, 38f, (26f * iconScale).coerceIn(18f, 44f), 1f, curC, animT, s.animIcons3d)
            }
            if (s.showIcons3d && weatherBmp != null) {
                val ws = (38f * iconScale).coerceIn(26f, 58f)
                canvas.drawBitmap(weatherBmp, null, RectF(283f - ws * 0.5f, 37f - ws * 0.5f, 283f + ws * 0.5f, 37f + ws * 0.5f), bmpPaint)
            }
            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.color = s.resolvedTextColor()
            drawFittedText(canvas, cityText, 258f, 43f, 96f, (12f * cityScale).coerceIn(9.5f, 19f), 7.5f, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
        }

        // Candlestick thermal chart with glowing spline
        val gridP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(26, 255, 255, 255); strokeWidth = 0.9f }
        for (gy in floatArrayOf(116f, 138f, 160f, 182f)) canvas.drawLine(18f, gy, 290f, gy, gridP)

        val count = 18
        val vals = tempSeries(count, minC, curC, maxC)
        val xs = FloatArray(count) { 26f + it * 15.0f }
        val ys = FloatArray(count) { 184f - vals[it] * 62f }
        for (i in 0 until count) {
            val col = heatColor(i.toFloat() / (count - 1))
            val barH = 9f + (i % 3) * 4.5f
            canvas.drawLine(xs[i], ys[i] - barH * 0.9f, xs[i], ys[i] + barH * 0.9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; strokeWidth = 1.1f; alpha = 178 })
            canvas.drawRoundRect(RectF(xs[i] - 2.6f, ys[i] - barH * 0.5f, xs[i] + 2.6f, ys[i] + barH * 0.5f), 1.2f, 1.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; alpha = 165 })
        }
        val curve = buildSmoothPath(xs, ys)
        val cg = LinearGradient(xs.first(), 0f, xs.last(), 0f, intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#FDE047"), Color.parseColor("#FB923C")), null, Shader.TileMode.CLAMP)
        canvas.drawPath(curve, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.0f; strokeCap = Paint.Cap.ROUND; shader = cg; alpha = 64 })
        canvas.drawPath(curve, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.6f; strokeCap = Paint.Cap.ROUND; shader = cg })

        textPaint.textSize = 10f
        textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText("$minLabel ▼", xs[1], 198f, textPaint)
        textPaint.color = Color.parseColor("#FDE047"); canvas.drawText(tempText, xs[8], ys[8] - 10f, textPaint)
        canvas.drawCircle(xs.last(), ys.last(), 5.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FB923C"); alpha = 92 })
        canvas.drawCircle(xs.last(), ys.last(), 3.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        textPaint.color = Color.parseColor("#FDBA74"); canvas.drawText("$maxLabel ▲", xs.last() - 8f, max(108f, ys.last() - 10f), textPaint)

        // Right dual-column 3D LED battery equalizer + live icon
        if (s.showSides) {
            canvas.save()
            canvas.translate(sideSpreadShift(s) * 0.25f, 0f)
            val bZoneCol = battZoneColor(battPct)
            textPaint.textSize = 11f; textPaint.color = bZoneCol
            canvas.drawText("$battPct%", 332f, 30f, textPaint)
            val segs = 13
            val filled = (battFrac * segs).roundToInt()
            for (colIdx in 0..1) {
                val bx = if (colIdx == 0) 314f else 334f
                for (i in 0 until segs) {
                    val on = i < filled
                    val y = 158f - i * 8.8f
                    val col = when { i < 4 -> Color.parseColor("#EF4444"); i < 9 -> Color.parseColor("#FACC15"); else -> Color.parseColor("#22C55E") }
                    if (on && i == filled - 1) {
                        canvas.drawRoundRect(RectF(bx - 1.5f, y - 1f, bx + 16.5f, y + 6.6f), 2f, 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; alpha = 95 })
                    }
                    canvas.drawRoundRect(RectF(bx, y, bx + 15f, y + 5.6f), 1.5f, 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (on) col else Color.argb(30, 255, 255, 255) })
                }
            }
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawDynamicBatteryIcon(canvas, 332f, 186f, (22f * iconScale).coerceIn(16f, 38f), 1f, battPct, isCharging, animT, s.animIcons3d || s.animCharging3d)
            } else if (isCharging) {
                textPaint.textSize = 10f; textPaint.color = bZoneCol; canvas.drawText("⚡", 332f, 198f, textPaint)
            }
            canvas.restore()
        }
    }

    private fun radarTickColor(deg: Float, alpha: Int = 255): Int {
        val sinA = sin(Math.toRadians(deg.toDouble())).toFloat()
        return if (sinA >= 0f) {
            val k = sinA
            Color.argb(alpha, lerp(74f, 250f, k).roundToInt(), lerp(222f, 204f, k).roundToInt(), lerp(158f, 72f, k).roundToInt())
        } else {
            val k = -sinA
            Color.argb(alpha, lerp(74f, 56f, k).roundToInt(), lerp(222f, 198f, k).roundToInt(), lerp(158f, 248f, k).roundToInt())
        }
    }

    internal fun drawWindGlyph(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        animT: Double = 0.0,
        animate: Boolean = false
    ) {
        val gustShiftX = if (animate) (sin(animT * 3.8) * r * 0.22).toFloat() else 0f
        val gustShiftY = if (animate) (cos(animT * 2.4) * r * 0.07).toFloat() else 0f
        if (animate) {
            val streakP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = max(1.1f, r * 0.13f)
            }
            for (i in 0..1) {
                val phase = ((animT * 1.45 + i * 0.5) % 1.0).toFloat()
                val alpha = (sin(phase * Math.PI).toFloat() * 190f).toInt().coerceIn(0, 210)
                val sx = cx - r * 1.05f + phase * r * 1.45f
                val sy = cy + (if (i == 0) -r * 0.36f else r * 0.38f)
                streakP.color = Color.argb(alpha, 125, 211, 252)
                canvas.drawLine(sx, sy, sx + r * 0.58f, sy, streakP)
            }
        }
        val bmp = WidgetArtworkRenderer.getWindIcon(context)
        if (!bmp.isRecycled) {
            val s = r * 2.25f
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bmp, null, RectF(cx + gustShiftX - s * 0.5f, cy + gustShiftY - s * 0.5f, cx + gustShiftX + s * 0.5f, cy + gustShiftY + s * 0.5f), p)
            return
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1.6f, r * 0.2f)
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#38BDF8")
        }
        canvas.drawLine(cx + gustShiftX - r * 0.8f, cy + gustShiftY, cx + gustShiftX + r * 0.6f, cy + gustShiftY, p)
    }

    internal fun drawRainProbGlyph(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        animT: Double = 0.0,
        animate: Boolean = false
    ) {
        val hoverY = if (animate) (sin(animT * 2.9) * r * 0.10).toFloat() else 0f
        val bmp = WidgetArtworkRenderer.getRainIcon(context)
        if (!bmp.isRecycled) {
            val s = r * 2.28f
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bmp, null, RectF(cx - s * 0.5f, cy + hoverY - s * 0.5f, cx + s * 0.5f, cy + hoverY + s * 0.5f), p)
        } else {
            val drop = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#38BDF8")
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx, cy + hoverY, r * 0.6f, drop)
        }
        if (animate) {
            val dropP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = max(1.25f, r * 0.14f)
            }
            for (i in 0..2) {
                val p = ((animT * 1.55 + i * 0.34) % 1.0).toFloat()
                val dx = cx + (i - 1) * r * 0.44f - p * r * 0.16f
                val dy = cy + r * 0.32f + p * r * 0.62f
                val a = (sin(p * Math.PI).toFloat() * 235f).toInt().coerceIn(0, 245)
                dropP.color = Color.argb(a, 96, 165, 250)
                canvas.drawLine(dx, dy, dx - r * 0.12f, dy + r * 0.34f, dropP)
            }
        }
    }

    internal fun drawMoonPhaseDisc(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        phase: Float,
        animT: Double = 0.0,
        animate: Boolean = false
    ) {
        val pulse = if (animate) (0.5f + 0.5f * sin(animT * 2.4).toFloat()) else 0.4f
        val floatY = if (animate) (sin(animT * 2.1 + 1.0) * r * 0.08).toFloat() else 0f
        val drawCy = cy + floatY
        // Warm outer moonlight halo scaled by illuminated fraction + breathing pulse
        val illumFrac = (0.5f * (1f - cos(phase * Math.PI * 2.0).toFloat())).coerceIn(0f, 1f)
        val haloAlpha = (24 + illumFrac * 44 + (if (animate) pulse * 48f else 0f)).roundToInt().coerceIn(18, 128)
        val haloRadius = r * (if (animate) (1.24f + pulse * 0.22f) else 1.24f)
        canvas.drawCircle(cx, drawCy, haloRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, drawCy, haloRadius,
                intArrayOf(Color.argb(haloAlpha, 254, 243, 199), Color.argb(0, 254, 243, 199)),
                floatArrayOf(0.50f, 1f), Shader.TileMode.CLAMP
            )
        })

        val clip = Path().apply { addCircle(cx, drawCy, r, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)

        // Draw realistic 3D cratered lunar sphere texture
        val moonBmp = WidgetArtworkRenderer.getMoonIcon(context)
        if (!moonBmp.isRecycled) {
            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(moonBmp, null, RectF(cx - r, drawCy - r, cx + r, drawCy + r), bmpPaint)
        } else {
            canvas.drawCircle(cx, drawCy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E7DFC6") })
        }

        // Overlay dark astronomical night shadow terminator so earthshine craters stay subtly visible
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(214, 7, 11, 20)
        }
        if (phase <= 0.015f || phase >= 0.985f) {
            // New Moon (almost fully shadowed)
            canvas.drawCircle(cx, drawCy, r, shadowPaint)
        } else if (phase < 0.485f || phase > 0.515f) {
            // Build lit path, then clip shadow via Difference or draw inverted night shadow directly
            val cosP = cos(phase * Math.PI * 2.0).toFloat()
            val rx = (kotlin.math.abs(cosP) * r).coerceAtLeast(0.05f)
            val waxing = phase < 0.5f
            val litPath = Path()
            val circleRect = RectF(cx - r, drawCy - r, cx + r, drawCy + r)
            val termRect = RectF(cx - rx, drawCy - r, cx + rx, drawCy + r)
            if (waxing) {
                litPath.arcTo(circleRect, -90f, 180f, true)
                if (cosP >= 0f) {
                    litPath.arcTo(termRect, 90f, -180f, false)
                } else {
                    litPath.arcTo(termRect, 90f, 180f, false)
                }
            } else {
                litPath.arcTo(circleRect, -90f, -180f, true)
                if (cosP >= 0f) {
                    litPath.arcTo(termRect, 90f, 180f, false)
                } else {
                    litPath.arcTo(termRect, 90f, -180f, false)
                }
            }
            litPath.close()
            val fullMoonPath = Path().apply { addCircle(cx, drawCy, r + 1f, Path.Direction.CW) }
            val shadowPath = Path().apply {
                op(fullMoonPath, litPath, Path.Op.DIFFERENCE)
            }
            canvas.drawPath(shadowPath, shadowPaint)
        }
        canvas.restore()

        // Crisp 3D rim outline
        canvas.drawCircle(cx, drawCy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.75f
            color = Color.argb((92 + (if (animate) pulse * 48f else 0f)).roundToInt(), 254, 243, 199)
        })
    }

    internal fun drawTelemetryStrip(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        scale: Float,
        textColor: Int,
        windSpeedKmh: Float,
        rainProbPct: Int,
        textPaint: Paint,
        animT: Double = 0.0,
        animate: Boolean = false,
        iconScale: Float = 1.0f
    ) {
        val windLabel = if (windSpeedKmh >= 0f) "${windSpeedKmh.roundToInt()} km/h" else "-- km/h"
        val rainLabel = if (rainProbPct in 0..100) "$rainProbPct%" else "--%"
        val moon = WidgetPrefs.computeMoonPhase()

        val savedAlign = textPaint.textAlign
        val savedSize = textPaint.textSize
        val savedColor = textPaint.color
        val savedTypeface = textPaint.typeface

        val teleMult = iconScale.coerceIn(0.65f, 1.95f)
        val iconR = (6.2f * scale * teleMult).coerceIn(4.2f * scale, 12.2f * scale)
        var gapIcon = (3.5f + (teleMult - 1f).coerceAtLeast(0f) * 1.4f) * scale
        var gapSep = (9f - (teleMult - 1.2f).coerceAtLeast(0f) * 3.5f).coerceAtLeast(4.5f) * scale
        val sepH = (9f + (teleMult - 1f).coerceAtLeast(0f) * 4f) * scale
        var fontSize = 9.8f * scale

        textPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textPaint.textSize = fontSize
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = textColor

        var wWind = textPaint.measureText(windLabel)
        var wRain = textPaint.measureText(rainLabel)
        var wMoon = textPaint.measureText(moon.label)
        var totalW = (iconR * 2f + gapIcon) * 3f + wWind + wRain + wMoon + gapSep * 4f

        val maxW = 354f * scale
        if (totalW > maxW && maxW > 1f) {
            gapSep = max(3.5f * scale, gapSep * 0.68f)
            gapIcon = max(2.4f * scale, gapIcon * 0.78f)
            fontSize = max(7.4f * scale, fontSize * 0.88f)
            textPaint.textSize = fontSize
            wWind = textPaint.measureText(windLabel)
            wRain = textPaint.measureText(rainLabel)
            wMoon = textPaint.measureText(moon.label)
            totalW = (iconR * 2f + gapIcon) * 3f + wWind + wRain + wMoon + gapSep * 4f
            if (totalW > maxW) {
                val squeeze = (maxW / totalW).coerceAtLeast(0.75f)
                fontSize *= squeeze
                textPaint.textSize = fontSize
                wWind = textPaint.measureText(windLabel)
                wRain = textPaint.measureText(rainLabel)
                wMoon = textPaint.measureText(moon.label)
                totalW = (iconR * 2f + gapIcon) * 3f + wWind + wRain + wMoon + gapSep * 4f
            }
        }

        val item1W = iconR * 2f + gapIcon + wWind
        val item2W = iconR * 2f + gapIcon + wRain

        var x = cx - totalW * 0.5f
        val baseTextY = cy + fontSize * 0.34f
        val sepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(64, 255, 255, 255)
            strokeWidth = max(0.8f, 1.0f * scale)
        }

        drawWindGlyph(context, canvas, x + iconR, cy, iconR, animT, animate)
        canvas.drawText(windLabel, x + iconR * 2f + gapIcon, baseTextY, textPaint)
        x += item1W + gapSep
        canvas.drawLine(x, cy - sepH * 0.5f, x, cy + sepH * 0.5f, sepPaint)
        x += gapSep

        drawRainProbGlyph(context, canvas, x + iconR, cy, iconR, animT, animate)
        canvas.drawText(rainLabel, x + iconR * 2f + gapIcon, baseTextY, textPaint)
        x += item2W + gapSep
        canvas.drawLine(x, cy - sepH * 0.5f, x, cy + sepH * 0.5f, sepPaint)
        x += gapSep

        drawMoonPhaseDisc(context, canvas, x + iconR, cy, iconR, moon.phase, animT, animate)
        canvas.drawText(moon.label, x + iconR * 2f + gapIcon, baseTextY, textPaint)

        textPaint.textAlign = savedAlign
        textPaint.textSize = savedSize
        textPaint.color = savedColor
        textPaint.typeface = savedTypeface
    }

    private fun radarPhosphorAlpha(sweepDeg: Float, targetDeg: Float): Float {
        val behind = ((sweepDeg - targetDeg) % 360f + 360f) % 360f
        return when {
            behind >= 354f -> (behind - 354f) / 6f
            behind <= 14f -> 1f
            behind <= 90f -> (1f - (behind - 14f) / 76f).toDouble().pow(1.65).toFloat()
            else -> 0f
        }.coerceIn(0f, 1f)
    }

    private fun drawRadarTelemetry(
        context: Context,
        canvas: Canvas,
        s: StudioSettings,
        isGlow: Boolean,
        battPct: Int,
        battFrac: Float,
        isCharging: Boolean,
        curC: Float,
        tempFrac: Float,
        minLabel: String,
        maxLabel: String,
        tempText: String,
        cityScale: Float,
        iconScale: Float,
        secProgress: Float,
        condition: String,
        animT: Double,
        useNativeLauncherAnims: Boolean,
        windSpeedKmh: Float,
        rainProbPct: Int,
        textPaint: Paint
    ) {
        val card = RectF(4f, 6f, 364f, 210f)
        val isClear = s.opacityPercent <= 4
        val fillCol = s.resolvedFillColor()
        val bezelCol = s.resolvedBezelColor()
        val strokePx = s.bezelWidthDp.coerceIn(0f, 6f) * 0.9f

        // Card base fill & border (cleanly stripped when opacity <= 4%)
        if (!isClear) {
            val alphaBase = ((s.opacityPercent.coerceIn(0, 100) / 100f) * 238f).roundToInt()
            val topCol = blendColor(fillCol, if (isGlow) Color.rgb(64, 82, 104) else Color.rgb(58, 70, 86), 0.25f, (alphaBase * 0.92f).roundToInt())
            val botCol = blendColor(fillCol, Color.rgb(12, 18, 25), 0.56f, (alphaBase * 1.04f).roundToInt().coerceAtMost(246))
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(card.left, card.top, card.right, card.bottom, topCol, botCol, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(card, 22f, 22f, bgPaint)
        }

        val clip = Path().apply { addRoundRect(card, 22f, 22f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)

        // Subtle technical circuit grid on Radar Prisma when background is visible
        if (isGlow && !isClear) {
            val gridP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.7f
                color = Color.argb(66, 148, 163, 184)
            }
            canvas.drawLine(94f, 28f, 94f, 188f, gridP)
            canvas.drawLine(274f, 28f, 274f, 188f, gridP)
            gridP.alpha = 44
            canvas.drawLine(64f, 68f, 304f, 68f, gridP)
            canvas.drawLine(64f, 148f, 304f, 148f, gridP)
            val nodeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 125, 211, 252) }
            canvas.drawCircle(94f, 68f, 1.8f, nodeP)
            nodeP.color = Color.argb(115, 250, 204, 21)
            canvas.drawCircle(274f, 68f, 1.8f, nodeP)
            nodeP.color = Color.argb(105, 52, 211, 153)
            canvas.drawCircle(94f, 148f, 1.6f, nodeP)
            canvas.drawCircle(274f, 148f, 1.6f, nodeP)
        }

        drawShowcaseWeatherBackdrop(canvas, s, condition, animT, useNativeLauncherAnims)
        canvas.restore()

        if (strokePx > 0.1f) {
            val edgeAlpha = if (isClear) 100 else 165
            val midAlpha = if (isClear) 40 else 68
            val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                shader = LinearGradient(
                    card.left, card.top, card.right, card.bottom,
                    intArrayOf(tintAlpha(bezelCol, edgeAlpha), tintAlpha(bezelCol, midAlpha), tintAlpha(bezelCol, (edgeAlpha * 0.78f).roundToInt())),
                    floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(card, 22f, 22f, border)
        }

        val radarSpread = sideSpreadShift(s) * 0.35f
        // Left thermal curved gradient arc + 3D thermometer (aligned concentrically to lowered dial cy = 128)
        if (s.showSides) {
            canvas.save()
            canvas.translate(-radarSpread, 0f)
            val arcCx = if (isGlow) 184f else 176f
            val arcCy = 128f
            val arcR = if (isGlow) 144f else 104f
            val arcStart = if (isGlow) 155f else 146f
            val arcSweep = if (isGlow) 50f else 68f
            val arcRect = RectF(arcCx - arcR, arcCy - arcR, arcCx + arcR, arcCy + arcR)
            val arcTopY = arcCy + arcR * sin(Math.toRadians((arcStart + arcSweep).toDouble())).toFloat()
            val arcBotY = arcCy + arcR * sin(Math.toRadians(arcStart.toDouble())).toFloat()
            val arcShader = LinearGradient(
                arcCx, arcBotY, arcCx, arcTopY,
                intArrayOf(Color.parseColor("#3B82F6"), Color.parseColor("#38BDF8"), Color.parseColor("#FACC15"), Color.parseColor("#EF4444")),
                floatArrayOf(0f, 0.34f, 0.68f, 1f), Shader.TileMode.CLAMP
            )
            // Soft glow halo
            canvas.drawArc(arcRect, arcStart, arcSweep, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 9f
                strokeCap = Paint.Cap.ROUND
                shader = arcShader
                alpha = if (isGlow) 86 else 60
            })
            // Crisp main arc
            canvas.drawArc(arcRect, arcStart, arcSweep, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = if (isGlow) 4.2f else 5.2f
                strokeCap = Paint.Cap.ROUND
                shader = arcShader
            })
            // Glowing live current-temperature bead along the arc
            val beadRad = Math.toRadians((arcStart + tempFrac * arcSweep).toDouble())
            val beadX = arcCx + (cos(beadRad) * arcR).toFloat()
            val beadY = arcCy + (sin(beadRad) * arcR).toFloat()
            val beadCol = heatColor(tempFrac)
            canvas.drawCircle(beadX, beadY, 6.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tintAlpha(beadCol, 90) })
            canvas.drawCircle(beadX, beadY, 3.0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            canvas.drawCircle(beadX, beadY, 3.0f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
                color = beadCol
            })

            // Max / Min labels aligned cleanly with lowered arc ends
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.textSize = 11.2f
            val labelX = if (isGlow) 24f else 50f
            val maxY = 58f
            val minY = 202f
            textPaint.color = s.resolvedTextColor()
            canvas.drawText(maxLabel, labelX, maxY, textPaint)
            val maxW = textPaint.measureText(maxLabel)
            textPaint.color = Color.parseColor("#FB7185"); textPaint.textSize = 8f
            canvas.drawText("▲", labelX + maxW + 3f, maxY - 1.5f, textPaint)

            textPaint.textSize = 11.2f; textPaint.color = s.resolvedTextColor()
            canvas.drawText(minLabel, labelX, minY, textPaint)
            val minW = textPaint.measureText(minLabel)
            textPaint.color = Color.parseColor("#38BDF8"); textPaint.textSize = 8f
            canvas.drawText("▼", labelX + minW + 3f, minY - 1f, textPaint)

            // Vertical scale ticks beside thermometer
            val tickX = if (isGlow) 81f else 44f
            val tickP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 1f
                strokeCap = Paint.Cap.ROUND
            }
            for (i in 0..6) {
                val ty = 106f + i * 7.2f
                val len = if (i % 3 == 0) 6.5f else 3.8f
                val active = kotlin.math.abs(1f - i / 6f - tempFrac) < 0.12f
                tickP.color = if (active) Color.parseColor("#FB7185") else Color.argb(122, 226, 232, 240)
                tickP.strokeWidth = if (active) 1.5f else 1f
                canvas.drawLine(tickX, ty, tickX + len, ty, tickP)
            }

            if (s.showIcons3d) {
                val thermoX = if (isGlow) 68f else 30f
                WidgetArtworkRenderer.drawThermometerIcon(
                    canvas, thermoX, 128f, (44f * iconScale).coerceIn(30f, 76f), 1f, curC, animT, s.animIcons3d
                )
            }
            canvas.restore()
        }

        // Lowered circular radar dial at (184, 128) leaving room above for the clock
        val cx = 184f
        val cy = 128f
        val dialR = 63.5f

        val ringGrad = LinearGradient(
            cx - dialR, cy, cx + dialR, cy,
            intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#34D399"), Color.parseColor("#FACC15")),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )

        if (isGlow) {
            canvas.drawCircle(cx, cy, dialR + 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 8.0f
                shader = ringGrad
                alpha = 62
            })
        }

        if (!isClear) {
            val innerAlpha = ((s.opacityPercent / 100f) * 234f).roundToInt()
            canvas.drawCircle(cx, cy, dialR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy - 7f, dialR * 1.15f,
                    intArrayOf(tintAlpha(fillCol, (innerAlpha * 0.88f).roundToInt()), Color.argb(innerAlpha, 11, 17, 24)),
                    floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
                )
            })
        }

        // Concentric radar range rings + crosshair
        val gridRingP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.75f
            color = Color.argb(56, 148, 163, 184)
        }
        canvas.drawCircle(cx, cy, 49f, gridRingP)
        canvas.drawCircle(cx, cy, 33f, gridRingP)
        canvas.drawCircle(cx, cy, 18f, gridRingP)
        gridRingP.alpha = 40
        canvas.drawLine(cx - 59f, cy, cx + 59f, cy, gridRingP)
        canvas.drawLine(cx, cy - 59f, cx, cy + 59f, gridRingP)

        // 60 color-graded radial minute ticks (cyan left -> emerald top/bottom -> amber right)
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until 60) {
            val deg = i * 6f
            val rad = Math.toRadians((deg - 90f).toDouble())
            val isMajor = i % 5 == 0
            val isCardinal = i % 15 == 0
            val rOut = 59f
            val rIn = when {
                isCardinal -> 51f
                isMajor -> 53.5f
                else -> 55.2f
            }
            tickPaint.color = radarTickColor(deg, if (isMajor) 245 else 158)
            tickPaint.strokeWidth = when {
                isCardinal -> 2.3f
                isMajor -> 1.5f
                else -> 0.85f
            }
            canvas.drawLine(
                cx + (cos(rad) * rIn).toFloat(),
                cy + (sin(rad) * rIn).toFloat(),
                cx + (cos(rad) * rOut).toFloat(),
                cy + (sin(rad) * rOut).toFloat(),
                tickPaint
            )
        }

        // Outer dial bezel
        if (isGlow) {
            canvas.drawCircle(cx, cy, dialR + 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.6f
                shader = ringGrad
            })
        } else {
            canvas.drawCircle(cx, cy, dialR + 0.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                color = tintAlpha(bezelCol, if (isClear) 128 else 192)
            })
            canvas.drawCircle(cx, cy, dialR - 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.3f
                color = Color.argb(175, 2, 6, 12)
            })
        }

        // Optional battery / day outer ring arc & golden 24h inner arc inside Radar Aero / Prisma
        val sweepCol = s.resolvedAccentColor()
        if (s.ringMode == "battery" || s.ringMode == "day") {
            val rProg = RectF(cx - 61.2f, cy - 61.2f, cx + 61.2f, cy + 61.2f)
            val sweepProg = activeRingFrac(s, battFrac, secProgress) * 360f
            canvas.drawArc(rProg, -90f, sweepProg, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4.6f; strokeCap = Paint.Cap.ROUND; color = sweepCol; alpha = 64 })
            canvas.drawArc(rProg, -90f, sweepProg, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.4f; strokeCap = Paint.Cap.ROUND; color = sweepCol })
        }
        if (s.showDayWithSeconds) {
            val rDay = RectF(cx - 50.5f, cy - 50.5f, cx + 50.5f, cy + 50.5f)
            canvas.drawArc(rDay, -90f, 360f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.4f; color = Color.argb(34, 245, 158, 11) })
            canvas.drawArc(rDay, -90f, dayProgressFrac() * 360f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.0f; strokeCap = Paint.Cap.ROUND; color = Color.parseColor("#F59E0B") })
        }

        // Radar sweep cone + glowing needle + tip dot (exact 60s real clock seconds at 100%, configurable speed otherwise)
        // When native 60fps launcher spinner runs (speedPct != 100), skip static canvas needle so there is no double hand!
        val speedPct = s.radarSpeedPercent.coerceIn(25, 1200)
        val useNativeFastSweep = useNativeLauncherAnims && s.animRing && speedPct != 100
        val sweepDeg = if (speedPct == 100) {
            secProgress * 360f
        } else {
            val cycleSec = 60.0 / (speedPct / 100.0)
            ((((animT % cycleSec) + cycleSec) % cycleSec) / cycleSec * 360.0).toFloat()
        }
        if (!useNativeFastSweep) {
            canvas.save()
            canvas.rotate(sweepDeg, cx, cy)
            val sectorRect = RectF(cx - 60f, cy - 60f, cx + 60f, cy + 60f)
            canvas.drawArc(sectorRect, -140f, 50f, true, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tintAlpha(sweepCol, 34)
            })
            canvas.drawArc(sectorRect, -112f, 22f, true, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tintAlpha(sweepCol, 66)
            })
            canvas.drawLine(cx, cy, cx, cy - 60f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FEF08A")
                strokeWidth = 1.9f
                strokeCap = Paint.Cap.ROUND
            })
            canvas.drawCircle(cx, cy - 57f, 5.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tintAlpha(sweepCol, 86) })
            canvas.drawCircle(cx, cy - 57f, 2.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FEF9C3") })
            canvas.restore()
        }

        // Phosphor reveal inside circle: full-weekday Date at TOP (0°), City at BOTTOM (180°)
        val savedAlign = textPaint.textAlign
        textPaint.textAlign = Paint.Align.CENTER
        val phosphorPaint = Paint(textPaint)
        if (s.showDate) {
            val dateAlpha = if (!s.animRing) 0.92f else if (useNativeFastSweep) 1f else radarPhosphorAlpha(sweepDeg, 0f)
            if (dateAlpha > 0.02f) {
                val calNow = java.util.Calendar.getInstance()
                val weekDays = arrayOf("Domingo", "Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado")
                val months = arrayOf("Jan", "Fev", "Mar", "Abr", "Mai", "Jun", "Jul", "Ago", "Set", "Out", "Nov", "Dez")
                val dow = weekDays[(calNow.get(java.util.Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
                val dom = calNow.get(java.util.Calendar.DAY_OF_MONTH)
                val mon = months[calNow.get(java.util.Calendar.MONTH).coerceIn(0, 11)]
                val dateLabel = "$dow, $dom $mon"
                phosphorPaint.color = tintAlpha(s.resolvedTextColor(), (dateAlpha * 255f).roundToInt())
                phosphorPaint.setShadowLayer(
                    6f * (0.4f + dateAlpha * 0.6f), 0f, 0f,
                    tintAlpha(sweepCol, (dateAlpha * 160f).roundToInt())
                )
                drawFittedText(canvas, dateLabel, cx, cy - 23f, 88f, (10.6f * cityScale.coerceAtMost(1.85f)).coerceIn(8.5f, 21f), 7.2f, phosphorPaint)
            }
        }
        if (s.showWeather) {
            val cityAlpha = if (!s.animRing) 0.92f else if (useNativeFastSweep) 1f else radarPhosphorAlpha(sweepDeg, 180f)
            if (cityAlpha > 0.02f) {
                val cleanCity = s.cityName.trim().ifEmpty { "Local" }
                phosphorPaint.color = tintAlpha(s.resolvedTextColor(), (cityAlpha * 255f).roundToInt())
                phosphorPaint.setShadowLayer(
                    6f * (0.4f + cityAlpha * 0.6f), 0f, 0f,
                    tintAlpha(sweepCol, (cityAlpha * 160f).roundToInt())
                )
                drawFittedText(canvas, cleanCity, cx, cy + 28f, 84f, (11.4f * cityScale.coerceAtMost(1.85f)).coerceIn(9f, 22f), 7.2f, phosphorPaint)
            }
        }
        textPaint.textAlign = savedAlign

        // Right Dashboard Column: Battery (always Red/Yellow/Green animated), Temp agora, scaled Wind km/h, Rain %, Real Moon Phase
        if (s.showSides) {
            canvas.save()
            canvas.translate(radarSpread, 0f)
            val teleMult = iconScale.coerceIn(0.65f, 1.85f)
            val colX = (274f - (teleMult - 1f).coerceAtLeast(0f) * 18f).coerceAtLeast(254f)
            val battScale = iconScale.coerceIn(0.85f, 1.28f)
            val segCount = 5
            val filledSegs = max(if (isCharging) 1 else 0, (battFrac * segCount).roundToInt())
            val segCol = battZoneColor(battPct)
            val animBatt = (s.animIcons3d || s.animCharging3d) && !useNativeLauncherAnims

            // Horizontal 3D segmented battery housing (Red <=33%, Yellow 34..66%, Green >=67%)
            val batW = 28f * battScale
            val batH = 15f * battScale
            val batTop = 41.5f - batH * 0.5f
            val batBot = 41.5f + batH * 0.5f
            val batRect = RectF(colX, batTop, colX + batW, batBot)
            canvas.drawRoundRect(RectF(colX - 2f, batTop - 2f, colX + batW + 2f, batBot + 2f), 4.5f, 4.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tintAlpha(segCol, if (animBatt) (58 + (sin(animT * 3.2) * 32).roundToInt()).coerceIn(28, 96) else 44)
            })
            canvas.drawRoundRect(batRect, 3.2f, 3.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(168, 8, 13, 20)
            })
            canvas.drawRoundRect(batRect, 3.2f, 3.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.1f
                color = tintAlpha(segCol, 178)
            })
            canvas.drawRoundRect(RectF(colX + batW + 0.5f, 41.5f - 3.5f * battScale, colX + batW + 3.2f * battScale, 41.5f + 3.5f * battScale), 1f, 1f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(175, 203, 213, 225)
            })
            val innerW = (batW - 4f - (segCount - 1) * 1.6f) / segCount
            for (i in 0 until segCount) {
                val sx = colX + 2f + i * (innerW + 1.6f)
                val active = i < filledSegs
                val pulseA = if (active && animBatt) (185 + (sin(animT * 3.8 - i * 0.7) * 70.0).roundToInt()).coerceIn(135, 255) else 255
                if (active) {
                    canvas.drawRoundRect(
                        RectF(sx - 0.8f, batTop + 1.4f, sx + innerW + 0.8f, batBot - 1.4f), 1.4f, 1.4f,
                        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tintAlpha(segCol, (pulseA * 0.34f).roundToInt()) }
                    )
                }
                canvas.drawRoundRect(
                    RectF(sx, batTop + 2.2f, sx + innerW, batBot - 2.2f), 1f, 1f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (active) tintAlpha(segCol, pulseA) else Color.argb(32, 255, 255, 255)
                    }
                )
            }
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.textSize = 12f
            textPaint.color = segCol
            val battLabelX = colX + batW + 6.5f
            drawFittedText(canvas, if (isCharging) "$battPct% ⚡" else "$battPct%", battLabelX, 46f, (360f - battLabelX).coerceAtLeast(26f), 12f, 9f, textPaint)

            // Current temperature readout (city name shines exclusively inside the radar circle)
            if (s.showWeather) {
                textPaint.color = s.resolvedTextColor()
                drawFittedText(canvas, "$tempText agora", colX, 78f, (358f - colX).coerceAtLeast(60f), (11.8f * cityScale.coerceAtMost(1.38f)).coerceIn(9.5f, 16f), 8f, textPaint)
            }

            // Scaled Wind, Rain Probability & Real Moon Phase icons without label overlap
            val windR = (10.6f * teleMult).coerceIn(7f, 15.8f)
            val rainR = (10.6f * teleMult).coerceIn(7f, 15.8f)
            val moonR = (10.0f * teleMult).coerceIn(6.6f, 15.0f)
            val maxIconR = max(windR, max(rainR, moonR))
            val iconCx = colX + maxIconR
            val labelX = colX + maxIconR * 2f + 4.5f
            val labelMaxW = (358f - labelX).coerceAtLeast(32f)

            val animTeleIcons = s.animIcons3d && !useNativeLauncherAnims
            drawWindGlyph(context, canvas, iconCx, 108f, windR, animT, animTeleIcons)
            textPaint.color = s.resolvedTextColor()
            val windLabel = if (windSpeedKmh >= 0f) "${windSpeedKmh.roundToInt()} km/h" else "-- km/h"
            drawFittedText(canvas, windLabel, labelX, 112f, labelMaxW, 11.2f, 7.6f, textPaint)

            drawRainProbGlyph(context, canvas, iconCx, 141f, rainR, animT, animTeleIcons)
            textPaint.color = s.resolvedTextColor()
            val rainLabel = if (rainProbPct in 0..100) "$rainProbPct%" else "--%"
            drawFittedText(canvas, rainLabel, labelX, 145f, labelMaxW, 11.2f, 7.6f, textPaint)

            val moon = WidgetPrefs.computeMoonPhase()
            drawMoonPhaseDisc(context, canvas, iconCx, 174f, moonR, moon.phase, animT, animTeleIcons)
            textPaint.color = s.resolvedTextColor()
            drawFittedText(canvas, moon.label, labelX, 177.5f, labelMaxW, 9.8f, 7.2f, textPaint)
            canvas.restore()
        }
    }
}
