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

    private val SHOWCASE_MODES = setOf("gauges", "matrix", "waves", "radar", "mesh", "candles")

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
        weatherBmp: Bitmap? = null
    ) {
        val sizeMult = settings.sizeScale()
        val sx = (width * sizeMult) / 368f
        val sy = (height * sizeMult) / 216f
        val u = min(sx, sy)
        val ox = (width - 368f * u) * 0.5f
        val oy = (height - 216f * u) * 0.5f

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
        val cityScale = (settings.cityFontScalePercent.coerceIn(85, 160) / 100f)
        val iconScale = (settings.iconScalePercent.coerceIn(70, 145) / 100f)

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
        }

        canvas.restore()
    }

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
        val iconMult = iconScale.coerceIn(0.7f, 1.3f)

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

        if (s.showSides) {
            val save = canvas.saveLayer(0f, 0f, 368f, 216f, null)
            if (!isClear) {
                canvas.drawCircle(76f, 96f, 68f, dialPaint(76f, 96f, 68f))
                canvas.drawCircle(292f, 96f, 68f, dialPaint(292f, 96f, 68f))
            }
            if (strokePx > 0.1f) {
                canvas.drawCircle(76f, 96f, 68f, dialBorder(8f, 28f, 164f, strokePx))
                canvas.drawCircle(292f, 96f, 68f, dialBorder(224f, 28f, 164f, strokePx))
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

            // Right battery arc + glowing needle
            val bArc = RectF(236f, 40f, 348f, 152f)
            val bCol = when { battPct <= 25 -> Color.parseColor("#F87171"); battPct <= 60 -> Color.parseColor("#FACC15"); else -> Color.parseColor("#34D399") }
            canvas.drawArc(bArc, -68f, 136f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.2f; strokeCap = Paint.Cap.ROUND; color = Color.argb(58, 250, 204, 21) })
            canvas.drawArc(bArc, 68f - battFrac * 136f, battFrac * 136f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4.6f; strokeCap = Paint.Cap.ROUND; color = bCol })
            for (i in 0 until 24) {
                val a = Math.toRadians(-68.0 + i * (136.0 / 23.0))
                val r1 = if (i % 6 == 0) 45f else 49f
                tickP.strokeWidth = if (i % 6 == 0) 1.5f else 0.75f
                canvas.drawLine((292 + r1 * cos(a)).toFloat(), (96 + r1 * sin(a)).toFloat(), (292 + 53 * cos(a)).toFloat(), (96 + 53 * sin(a)).toFloat(), tickP)
            }
            val bAngle = Math.toRadians(68.0 - battFrac * 136.0)
            canvas.drawLine(292f, 96f, (292 + 48 * cos(bAngle)).toFloat(), (96 + 48 * sin(bAngle)).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bCol; alpha = 92; strokeWidth = 5.2f; strokeCap = Paint.Cap.ROUND })
            canvas.drawLine(292f, 96f, (292 + 48 * cos(bAngle)).toFloat(), (96 + 48 * sin(bAngle)).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bCol; strokeWidth = 2.8f; strokeCap = Paint.Cap.ROUND })
            canvas.drawCircle(292f, 96f, 7.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bCol; alpha = 85 })
            canvas.drawCircle(292f, 96f, 4.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            textPaint.textSize = 14f; textPaint.color = Color.parseColor("#FDE047"); canvas.drawText("$battPct%${if (isCharging) "⚡" else ""}", 292f, 80f, textPaint)
            textPaint.textSize = 9f; textPaint.color = Color.parseColor("#E2E8F0"); canvas.drawText("100%", 302f, 49f, textPaint); canvas.drawText("0%", 302f, 144f, textPaint)
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawDynamicBatteryIcon(canvas, 292f, 128f, 24f * iconMult, 1f, battPct, isCharging, animT, s.animIcons3d)
            }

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
        canvas.drawArc(RectF(124f, 36f, 244f, 156f), -145f, 110f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f; strokeCap = Paint.Cap.ROUND; color = Color.argb(56, 255, 255, 255) })
        canvas.drawArc(RectF(116.5f, 28.5f, 251.5f, 163.5f), -90f, secProgress * 360f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.4f; strokeCap = Paint.Cap.ROUND; color = s.resolvedAccentColor(); alpha = 64 })
        canvas.drawArc(RectF(116.5f, 28.5f, 251.5f, 163.5f), -90f, secProgress * 360f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.8f; strokeCap = Paint.Cap.ROUND; color = s.resolvedAccentColor() })
        val tickP = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 48) {
            val a = Math.toRadians(i * (360.0 / 48.0))
            val major = i % 12 == 0
            val r1 = if (major) 58f else 62f
            tickP.color = Color.argb(if (major) 225 else 85, 255, 255, 255)
            tickP.strokeWidth = if (major) 1.8f else 0.8f
            canvas.drawLine((184 + r1 * cos(a)).toFloat(), (96 + r1 * sin(a)).toFloat(), (184 + 66 * cos(a)).toFloat(), (96 + 66 * sin(a)).toFloat(), tickP)
        }

        // Bottom weather icon + city label
        if (s.showWeather) {
            textPaint.textSize = 14f * cityScale
            textPaint.color = s.resolvedTextColor()
            val labelW = textPaint.measureText(cityText)
            val iconSz = if (s.showIcons3d && weatherBmp != null) (28f * iconScale).coerceIn(18f, 38f) else 0f
            val startX = 184f - (iconSz + (if (iconSz > 0) 6f else 0f) + labelW) * 0.5f
            if (iconSz > 0f && weatherBmp != null) {
                val iy = 194f - iconSz * 0.5f
                canvas.drawBitmap(weatherBmp, null, RectF(startX, iy, startX + iconSz, iy + iconSz), bmpPaint)
            }
            textPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(cityText, startX + iconSz + (if (iconSz > 0) 6f else 0f), 199f, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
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
                WidgetArtworkRenderer.drawThermometerIcon(canvas, 214f, 44f, (28f * iconScale).coerceIn(20f, 36f), 1f, curC, animT, s.animIcons3d)
            }
            if (s.showIcons3d && weatherBmp != null) {
                val ws = (42f * iconScale).coerceIn(28f, 52f)
                canvas.drawBitmap(weatherBmp, null, RectF(269f - ws * 0.5f, 37f - ws * 0.5f, 269f + ws * 0.5f, 37f + ws * 0.5f), bmpPaint)
            }
            textPaint.textSize = (11.5f * cityScale).coerceIn(9.5f, 16f)
            textPaint.color = s.resolvedTextColor()
            canvas.drawText(cityText, 268f, 74f, textPaint)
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
            canvas.drawLine(312f, 22f, 312f, 194f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(46, 255, 255, 255); strokeWidth = 1f })
            textPaint.textSize = 11.5f; textPaint.color = s.resolvedTextColor()
            canvas.drawText("$battPct%", 338f, 30f, textPaint)
            canvas.drawRoundRect(RectF(330f, 40f, 346f, 166f), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 0, 0, 0) })
            val fillH = (118f * battFrac).coerceAtLeast(10f)
            val topY = 162f - fillH
            val bCol = battZoneColor(battPct)
            canvas.drawRoundRect(RectF(333f, topY, 343f, 162f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(333f, topY, 333f, 162f, intArrayOf(bCol, Color.parseColor("#F59E0B"), Color.parseColor("#EF4444")), null, Shader.TileMode.CLAMP)
            })
            // Specular reflection stripe on capsule glass
            canvas.drawLine(334.5f, 46f, 334.5f, 158f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(105, 255, 255, 255); strokeWidth = 1.6f; strokeCap = Paint.Cap.ROUND })
            canvas.drawRoundRect(RectF(330f, 40f, 346f, 166f), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.3f; color = Color.argb(95, 255, 255, 255) })
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawDynamicBatteryIcon(canvas, 338f, 186f, (22f * iconScale).coerceIn(16f, 30f), 1f, battPct, isCharging, animT, s.animIcons3d)
            } else if (isCharging) {
                textPaint.textSize = 11f; canvas.drawText("⚡", 338f, 194f, textPaint)
            }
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
                val ws = (42f * iconScale).coerceIn(28f, 52f)
                canvas.drawBitmap(weatherBmp, null, RectF(269f - ws * 0.5f, 37f - ws * 0.5f, 269f + ws * 0.5f, 37f + ws * 0.5f), bmpPaint)
            }
            textPaint.textSize = (11.5f * cityScale).coerceIn(9.5f, 16f); textPaint.color = s.resolvedTextColor()
            canvas.drawText(cityText, 268f, 74f, textPaint)
        }

        // Left thermometer icon + min/max
        if (s.showIcons3d) {
            WidgetArtworkRenderer.drawThermometerIcon(canvas, 36f, 128f, 32f, 1f, curC, animT, s.animIcons3d)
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
            textPaint.textSize = 11f; textPaint.color = s.resolvedTextColor()
            canvas.drawText("$battPct%", 336f, 28f, textPaint)
            canvas.drawRoundRect(RectF(324f, 38f, 348f, 166f), 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(95, 0, 0, 0) })
            canvas.drawRoundRect(RectF(324f, 38f, 348f, 166f), 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = Color.argb(72, 255, 255, 255) })
            val segs = 18
            val filled = (battFrac * segs).roundToInt()
            for (i in 0 until segs) {
                val on = i < filled
                val segY = 159f - i * 6.6f
                val col = when { i < 5 -> Color.parseColor("#F97316"); i < 12 -> Color.parseColor("#FACC15"); else -> Color.parseColor("#34D399") }
                if (on && i == filled - 1) {
                    canvas.drawRoundRect(RectF(326f, segY - 1.5f, 346f, segY + 5.5f), 2f, 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; alpha = 85 })
                }
                canvas.drawRoundRect(RectF(328f, segY, 344f, segY + 4.1f), 1.5f, 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (on) col else Color.argb(28, 255, 255, 255) })
            }
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawDynamicBatteryIcon(canvas, 336f, 186f, (22f * iconScale).coerceIn(16f, 30f), 1f, battPct, isCharging, animT, s.animIcons3d)
            }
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
        val iconMult = iconScale.coerceIn(0.7f, 1.3f)

        // Left curved thermal arc + live thermometer icon
        if (s.showSides) {
            val tArc = RectF(44f, 0f, 260f, 216f)
            val tGrad = LinearGradient(44f, 216f, 44f, 0f, intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#FBBF24"), Color.parseColor("#FB7185")), null, Shader.TileMode.CLAMP)
            canvas.drawArc(tArc, 152f, 56f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 6.2f; strokeCap = Paint.Cap.ROUND; shader = tGrad; alpha = 64 })
            canvas.drawArc(tArc, 208f - tempFrac * 56f, tempFrac * 56f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.6f; strokeCap = Paint.Cap.ROUND; shader = tGrad })
            textPaint.textSize = 11.5f; textPaint.color = Color.parseColor("#FCA5A5"); canvas.drawText("$maxLabel ▲", 66f, 46f, textPaint)
            textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText("$minLabel ▼", 66f, 178f, textPaint)
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawThermometerIcon(canvas, 34f, 108f, 38f * iconMult, 1f, curC, animT, s.animIcons3d)
            }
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

        // Rotating sweep indicator synced to seconds
        val sweepDeg = secProgress * 360f - 90f
        canvas.drawArc(RectF(106f, 30f, 262f, 186f), sweepDeg - 48f, 48f, true, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(58, 253, 224, 71) })
        val sa = Math.toRadians(sweepDeg.toDouble())
        canvas.drawLine(184f, 108f, (184 + 78 * cos(sa)).toFloat(), (108 + 78 * sin(sa)).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FDE047"); strokeWidth = 2.0f })
        canvas.drawCircle((184 + 78 * cos(sa)).toFloat(), (108 + 78 * sin(sa)).toFloat(), 6.0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FDE047"); alpha = 90 })
        canvas.drawCircle((184 + 78 * cos(sa)).toFloat(), (108 + 78 * sin(sa)).toFloat(), 3.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })

        // Right vertical LED battery + live icon
        if (s.showSides) {
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawDynamicBatteryIcon(canvas, 308f, 24f, 18f * iconMult, 1f, battPct, isCharging, animT, s.animIcons3d)
            }
            textPaint.textSize = 11.5f; textPaint.color = Color.parseColor("#FDE047"); canvas.drawText("$battPct%", 332f, 28f, textPaint)
            canvas.drawRoundRect(RectF(314f, 38f, 338f, 122f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(122, 0, 0, 0) })
            canvas.drawRoundRect(RectF(314f, 38f, 338f, 122f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.1f; color = Color.argb(95, 253, 224, 71) })
            val segs = 13
            val filled = (battFrac * segs).roundToInt()
            for (i in 0 until segs) {
                val on = i < filled
                val y = 114f - i * 5.6f
                val col = when { i < 4 -> Color.parseColor("#F97316"); i < 9 -> Color.parseColor("#FACC15"); else -> Color.parseColor("#34D399") }
                if (on && i == filled - 1) {
                    canvas.drawRoundRect(RectF(316f, y - 1f, 336f, y + 4.8f), 1.5f, 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; alpha = 85 })
                }
                canvas.drawRoundRect(RectF(318f, y, 334f, y + 3.6f), 1.2f, 1.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (on) col else Color.argb(24, 255, 255, 255) })
            }
        }
        if (s.showWeather) {
            if (s.showIcons3d && weatherBmp != null) {
                val ws = (40f * iconScale).coerceIn(26f, 50f)
                canvas.drawBitmap(weatherBmp, null, RectF(326f - ws * 0.5f, 160f - ws * 0.5f, 326f + ws * 0.5f, 160f + ws * 0.5f), bmpPaint)
            }
            textPaint.textSize = (10.5f * cityScale).coerceIn(9f, 14f); textPaint.color = s.resolvedTextColor()
            canvas.drawText(cityText, 326f, 198f, textPaint)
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

        val iconMult = iconScale.coerceIn(0.7f, 1.3f)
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
            textPaint.textSize = 13f; textPaint.color = Color.parseColor("#FDE047"); canvas.drawText("$battPct%${if (isCharging) "⚡" else ""}", 294f, 102f, textPaint)
            canvas.drawRoundRect(RectF(318f, 66f, 350f, 126f), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(122, 0, 0, 0) })
            val fillH = (52f * battFrac).coerceAtLeast(8f)
            canvas.drawRoundRect(RectF(322f, 122f - fillH, 346f, 122f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(322f, 122f - fillH, 322f, 122f, Color.parseColor("#FEF08A"), battZoneColor(battPct), Shader.TileMode.CLAMP)
            })
            // Liquid meniscus line + vertical specular glass highlight
            canvas.drawRoundRect(RectF(323f, 122f - fillH, 345f, 124.5f - fillH), 1.5f, 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 255, 255, 255) })
            canvas.drawLine(325f, 72f, 325f, 118f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(95, 255, 255, 255); strokeWidth = 2.6f; strokeCap = Paint.Cap.ROUND })
            canvas.drawRoundRect(RectF(318f, 66f, 350f, 126f), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; color = Color.argb(152, 253, 224, 71) })
        }

        if (s.showWeather) {
            if (s.showIcons3d && weatherBmp != null) {
                val ws = (38f * iconScale).coerceIn(26f, 48f)
                canvas.drawBitmap(weatherBmp, null, RectF(325f - ws * 0.5f, 163f - ws * 0.5f, 325f + ws * 0.5f, 163f + ws * 0.5f), bmpPaint)
            }
            textPaint.textSize = (11f * cityScale).coerceIn(9f, 15f); textPaint.color = s.resolvedTextColor()
            canvas.drawText(cityText, 324f, 200f, textPaint)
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
                WidgetArtworkRenderer.drawThermometerIcon(canvas, 198f, 38f, (26f * iconScale).coerceIn(18f, 34f), 1f, curC, animT, s.animIcons3d)
            }
            if (s.showIcons3d && weatherBmp != null) {
                val ws = (38f * iconScale).coerceIn(26f, 48f)
                canvas.drawBitmap(weatherBmp, null, RectF(283f - ws * 0.5f, 37f - ws * 0.5f, 283f + ws * 0.5f, 37f + ws * 0.5f), bmpPaint)
            }
            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.textSize = (12f * cityScale).coerceIn(9.5f, 16f); textPaint.color = s.resolvedTextColor()
            canvas.drawText(cityText, 258f, 43f, textPaint)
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
            textPaint.textSize = 11f; textPaint.color = s.resolvedTextColor()
            canvas.drawText("$battPct%", 332f, 30f, textPaint)
            val segs = 13
            val filled = (battFrac * segs).roundToInt()
            for (colIdx in 0..1) {
                val bx = if (colIdx == 0) 314f else 334f
                for (i in 0 until segs) {
                    val on = i < filled
                    val y = 158f - i * 8.8f
                    val col = when { i < 4 -> Color.parseColor("#EF4444"); i < 9 -> Color.parseColor("#F59E0B"); else -> Color.parseColor("#FDE047") }
                    if (on && i == filled - 1) {
                        canvas.drawRoundRect(RectF(bx - 1.5f, y - 1f, bx + 16.5f, y + 6.6f), 2f, 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; alpha = 85 })
                    }
                    canvas.drawRoundRect(RectF(bx, y, bx + 15f, y + 5.6f), 1.5f, 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (on) col else Color.argb(30, 255, 255, 255) })
                }
            }
            if (s.showIcons3d) {
                WidgetArtworkRenderer.drawDynamicBatteryIcon(canvas, 332f, 186f, (22f * iconScale).coerceIn(16f, 30f), 1f, battPct, isCharging, animT, s.animIcons3d)
            } else if (isCharging) {
                textPaint.textSize = 10f; textPaint.color = Color.parseColor("#FDE047"); canvas.drawText("⚡", 332f, 198f, textPaint)
            }
        }
    }
}
