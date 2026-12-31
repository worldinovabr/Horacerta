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

    private fun drawGlassCard(canvas: Canvas, rect: RectF, radius: Float, opacityPct: Int) {
        val alphaBase = ((opacityPct.coerceIn(6, 85) / 100f) * 215f).roundToInt()
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(
                    Color.argb((alphaBase * 0.72f).roundToInt(), 110, 138, 168),
                    Color.argb(alphaBase, 18, 24, 34),
                    Color.argb(alphaBase, 22, 26, 36)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radius, radius, cardPaint)

        // Subtle cyan top-left & amber bottom-right glass edge glow
        val cyanGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                rect.left + rect.width() * 0.14f, rect.top + rect.height() * 0.08f, rect.width() * 0.34f,
                intArrayOf(Color.argb(66, 56, 189, 248), Color.argb(0, 56, 189, 248)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
        }
        canvas.save()
        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.clipPath(clip)
        canvas.drawRect(rect, cyanGlow)
        val amberGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                rect.right - rect.width() * 0.18f, rect.bottom - rect.height() * 0.05f, rect.width() * 0.34f,
                intArrayOf(Color.argb(62, 251, 191, 36), Color.argb(0, 251, 191, 36)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(rect, amberGlow)
        canvas.restore()

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1.5f, rect.height() * 0.006f)
            color = Color.argb(68, 255, 255, 255)
        }
        canvas.drawRoundRect(rect, radius, radius, border)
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
        weatherBmp: Bitmap?
    ) {
        val sx = width / 368f
        val sy = height / 216f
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

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = settings.resolvedTextColor()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setShadowLayer(4f * u, 0f, 1.5f * u, Color.argb(180, 0, 0, 0))
        }
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        canvas.save()
        canvas.translate(ox, oy)
        canvas.scale(u, u)

        when (settings.styleMode) {
            "gauges" -> drawGauges(canvas, settings, battPct, battFrac, isCharging, tempFrac, cleanMin, cleanMax, cityText, secProgress, weatherBmp, textPaint, bmpPaint)
            "matrix" -> drawMatrix(canvas, settings, battPct, battFrac, isCharging, minC, currentTempC, maxC, cleanMin, tempText, cleanMax, cityText, weatherBmp, textPaint, bmpPaint)
            "waves" -> drawWaves(canvas, settings, battPct, battFrac, minC, currentTempC, maxC, cleanMin, cleanMax, cityText, weatherBmp, textPaint, bmpPaint)
            "radar" -> drawRadar(canvas, settings, battPct, battFrac, tempFrac, cleanMin, cleanMax, cityText, secProgress, weatherBmp, textPaint, bmpPaint)
            "mesh" -> drawMesh(canvas, settings, battPct, battFrac, tempFrac, cleanMin, cleanMax, cityText, weatherBmp, textPaint, bmpPaint)
            "candles" -> drawCandles(canvas, settings, battPct, battFrac, isCharging, minC, currentTempC, maxC, cleanMin, tempText, cleanMax, cityText, weatherBmp, textPaint, bmpPaint)
        }

        canvas.restore()
    }

    private fun drawGauges(
        canvas: Canvas,
        s: StudioSettings,
        battPct: Int,
        battFrac: Float,
        isCharging: Boolean,
        tempFrac: Float,
        minLabel: String,
        maxLabel: String,
        cityText: String,
        secProgress: Float,
        weatherBmp: Bitmap?,
        textPaint: Paint,
        bmpPaint: Paint
    ) {
        fun dialPaint(cx: Float, cy: Float, r: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy - r * 0.4f, r * 1.45f,
                intArrayOf(Color.argb(72, 160, 175, 195), Color.argb(175, 24, 29, 38), Color.argb(215, 12, 15, 22)),
                floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP
            )
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.4f; color = Color.argb(66, 255, 255, 255) }

        // Punch out center circle from side gauges cleanly
        val save = canvas.saveLayer(0f, 0f, 368f, 216f, null)
        canvas.drawCircle(76f, 96f, 68f, dialPaint(76f, 96f, 68f))
        canvas.drawCircle(76f, 96f, 68f, stroke)
        canvas.drawCircle(292f, 96f, 68f, dialPaint(292f, 96f, 68f))
        canvas.drawCircle(292f, 96f, 68f, stroke)

        // Left temperature arc + needle
        val tArc = RectF(20f, 40f, 132f, 152f)
        val tGrad = LinearGradient(20f, 152f, 20f, 40f, intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#FDE68A"), Color.parseColor("#FB7185")), null, Shader.TileMode.CLAMP)
        canvas.drawArc(tArc, 112f, 136f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4.2f; strokeCap = Paint.Cap.ROUND; shader = tGrad; alpha = 75 })
        canvas.drawArc(tArc, 112f, tempFrac * 136f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4.6f; strokeCap = Paint.Cap.ROUND; shader = tGrad })

        val tickP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(128, 255, 255, 255); strokeWidth = 0.8f }
        for (i in 0 until 24) {
            val a = Math.toRadians(112.0 + i * (136.0 / 23.0))
            val r1 = if (i % 6 == 0) 45f else 49f
            tickP.strokeWidth = if (i % 6 == 0) 1.4f else 0.7f
            canvas.drawLine((76 + r1 * cos(a)).toFloat(), (96 + r1 * sin(a)).toFloat(), (76 + 53 * cos(a)).toFloat(), (96 + 53 * sin(a)).toFloat(), tickP)
        }
        val tAngle = Math.toRadians(112.0 + tempFrac * 136.0)
        val tCol = heatColor(tempFrac)
        canvas.drawLine(76f, 96f, (76 + 48 * cos(tAngle)).toFloat(), (96 + 48 * sin(tAngle)).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tCol; strokeWidth = 3.2f; strokeCap = Paint.Cap.ROUND })
        canvas.drawCircle(76f, 96f, 4.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        textPaint.textSize = 10f; textPaint.color = Color.parseColor("#FCA5A5"); canvas.drawText("$maxLabel ▲", 64f, 50f, textPaint)
        textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText(minLabel, 62f, 144f, textPaint)

        // Right battery arc + needle
        val bArc = RectF(236f, 40f, 348f, 152f)
        val bCol = when { battPct <= 25 -> Color.parseColor("#F87171"); battPct <= 60 -> Color.parseColor("#FACC15"); else -> Color.parseColor("#34D399") }
        canvas.drawArc(bArc, -68f, 136f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4.2f; strokeCap = Paint.Cap.ROUND; color = Color.argb(65, 250, 204, 21) })
        canvas.drawArc(bArc, 68f - battFrac * 136f, battFrac * 136f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4.6f; strokeCap = Paint.Cap.ROUND; color = bCol })
        for (i in 0 until 24) {
            val a = Math.toRadians(-68.0 + i * (136.0 / 23.0))
            val r1 = if (i % 6 == 0) 45f else 49f
            tickP.strokeWidth = if (i % 6 == 0) 1.4f else 0.7f
            canvas.drawLine((292 + r1 * cos(a)).toFloat(), (96 + r1 * sin(a)).toFloat(), (292 + 53 * cos(a)).toFloat(), (96 + 53 * sin(a)).toFloat(), tickP)
        }
        val bAngle = Math.toRadians(68.0 - battFrac * 136.0)
        canvas.drawLine(292f, 96f, (292 + 48 * cos(bAngle)).toFloat(), (96 + 48 * sin(bAngle)).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bCol; strokeWidth = 3.2f; strokeCap = Paint.Cap.ROUND })
        canvas.drawCircle(292f, 96f, 4.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        textPaint.textSize = 14f; textPaint.color = Color.parseColor("#FDE047"); canvas.drawText("$battPct%${if (isCharging) "⚡" else ""}", 292f, 80f, textPaint)
        textPaint.textSize = 9f; textPaint.color = Color.parseColor("#E2E8F0"); canvas.drawText("100%", 302f, 49f, textPaint); canvas.drawText("0%", 302f, 144f, textPaint)

        // Erase overlap inside center circle
        val clearP = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) }
        canvas.drawCircle(184f, 96f, 72f, clearP)
        canvas.restoreToCount(save)

        // Center chronometer dial
        canvas.drawCircle(184f, 96f, 72f, dialPaint(184f, 96f, 72f))
        canvas.drawCircle(184f, 96f, 72f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.8f; color = Color.argb(120, 255, 255, 255) })
        canvas.drawArc(RectF(116.5f, 28.5f, 251.5f, 163.5f), -90f, secProgress * 360f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.8f; strokeCap = Paint.Cap.ROUND; color = s.resolvedAccentColor() })
        for (i in 0 until 48) {
            val a = Math.toRadians(i * (360.0 / 48.0))
            val major = i % 12 == 0
            val r1 = if (major) 58f else 62f
            tickP.color = Color.argb(if (major) 215 else 85, 255, 255, 255)
            tickP.strokeWidth = if (major) 1.8f else 0.8f
            canvas.drawLine((184 + r1 * cos(a)).toFloat(), (96 + r1 * sin(a)).toFloat(), (184 + 66 * cos(a)).toFloat(), (96 + 66 * sin(a)).toFloat(), tickP)
        }

        // Bottom weather icon + city label
        textPaint.textSize = 14f
        textPaint.color = s.resolvedTextColor()
        val labelW = textPaint.measureText(cityText)
        val iconSz = if (s.showIcons3d && weatherBmp != null) 28f else 0f
        val startX = 184f - (iconSz + (if (iconSz > 0) 6f else 0f) + labelW) * 0.5f
        if (iconSz > 0f && weatherBmp != null) {
            canvas.drawBitmap(weatherBmp, null, RectF(startX, 180f, startX + iconSz, 180f + iconSz), bmpPaint)
        }
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(cityText, startX + iconSz + (if (iconSz > 0) 6f else 0f), 199f, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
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
        weatherBmp: Bitmap?,
        textPaint: Paint,
        bmpPaint: Paint
    ) {
        drawGlassCard(canvas, RectF(4f, 6f, 364f, 210f), 22f, s.opacityPercent)

        // Top-right 3D weather + city
        if (s.showIcons3d && weatherBmp != null) {
            canvas.drawBitmap(weatherBmp, null, RectF(248f, 16f, 290f, 58f), bmpPaint)
        }
        textPaint.textSize = 11.5f
        textPaint.color = s.resolvedTextColor()
        canvas.drawText(cityText, 268f, 74f, textPaint)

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
                    Color.argb((90 + (r.toFloat() / rows) * 165).roundToInt(), Color.red(col), Color.green(col), Color.blue(col))
                } else {
                    Color.argb(18, 255, 255, 255)
                }
                canvas.drawRoundRect(RectF(x, y, x + 6.4f, y + 5.8f), 1.3f, 1.3f, cellPaint)
            }
        }
        // Highlight min / cur / max pins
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
            canvas.drawCircle(px, py, 4.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; alpha = 85 })
            canvas.drawCircle(px, py, 2.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            textPaint.color = col
            canvas.drawText(label, px, max(106f, py - 9f), textPaint)
        }

        // Right vertical glowing battery capsule
        canvas.drawLine(312f, 22f, 312f, 194f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(42, 255, 255, 255); strokeWidth = 1f })
        textPaint.textSize = 11.5f; textPaint.color = s.resolvedTextColor()
        canvas.drawText("$battPct%", 338f, 32f, textPaint)
        canvas.drawRoundRect(RectF(330f, 44f, 346f, 180f), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(95, 0, 0, 0) })
        canvas.drawRoundRect(RectF(330f, 44f, 346f, 180f), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f; color = Color.argb(72, 255, 255, 255) })
        val fillH = (128f * battFrac).coerceAtLeast(10f)
        val topY = 176f - fillH
        val bCol = battZoneColor(battPct)
        canvas.drawRoundRect(RectF(333f, topY, 343f, 176f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(333f, topY, 333f, 176f, intArrayOf(bCol, Color.parseColor("#F59E0B"), Color.parseColor("#EF4444")), null, Shader.TileMode.CLAMP)
        })
        if (isCharging) {
            textPaint.textSize = 11f; canvas.drawText("⚡", 338f, 198f, textPaint)
        }
    }

    private fun drawWaves(
        canvas: Canvas,
        s: StudioSettings,
        battPct: Int,
        battFrac: Float,
        minC: Float,
        curC: Float,
        maxC: Float,
        minLabel: String,
        maxLabel: String,
        cityText: String,
        weatherBmp: Bitmap?,
        textPaint: Paint,
        bmpPaint: Paint
    ) {
        drawGlassCard(canvas, RectF(4f, 6f, 364f, 210f), 22f, s.opacityPercent)

        if (s.showIcons3d && weatherBmp != null) {
            canvas.drawBitmap(weatherBmp, null, RectF(248f, 16f, 290f, 58f), bmpPaint)
        }
        textPaint.textSize = 11.5f; textPaint.color = s.resolvedTextColor()
        canvas.drawText(cityText, 268f, 74f, textPaint)

        // Min/Max labels on left
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = 10.5f; textPaint.color = Color.parseColor("#FDE68A"); canvas.drawText("$maxLabel ▲", 20f, 148f, textPaint)
        textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText("$minLabel ▼", 20f, 166f, textPaint)
        textPaint.textAlign = Paint.Align.CENTER

        // Grid + 3 layered thermal waves
        val gridP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(26, 255, 255, 255); strokeWidth = 0.9f }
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
                shader = LinearGradient(0f, baseY - amp, 0f, 196f, Color.argb(72, Color.red(col), Color.green(col), Color.blue(col)), Color.argb(0, Color.red(col), Color.green(col), Color.blue(col)), Shader.TileMode.CLAMP)
            })
            canvas.drawPath(lineP, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.6f; strokeCap = Paint.Cap.ROUND; color = col })
        }

        // Right vertical LED segmented battery bar
        textPaint.textSize = 11f; textPaint.color = s.resolvedTextColor()
        canvas.drawText("$battPct%", 336f, 30f, textPaint)
        canvas.drawRoundRect(RectF(324f, 40f, 348f, 192f), 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(85, 0, 0, 0) })
        val segs = 20
        val filled = (battFrac * segs).roundToInt()
        for (i in 0 until segs) {
            val on = i < filled
            val segY = 184f - i * 7.0f
            val col = when { i < 6 -> Color.parseColor("#F97316"); i < 13 -> Color.parseColor("#FACC15"); else -> Color.parseColor("#34D399") }
            canvas.drawRoundRect(RectF(328f, segY, 344f, segY + 4.4f), 1.5f, 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (on) col else Color.argb(28, 255, 255, 255) })
        }
    }

    private fun drawRadar(
        canvas: Canvas,
        s: StudioSettings,
        battPct: Int,
        battFrac: Float,
        tempFrac: Float,
        minLabel: String,
        maxLabel: String,
        cityText: String,
        secProgress: Float,
        weatherBmp: Bitmap?,
        textPaint: Paint,
        bmpPaint: Paint
    ) {
        // Left curved thermal arc
        val tArc = RectF(44f, 0f, 260f, 216f)
        val tGrad = LinearGradient(44f, 216f, 44f, 0f, intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#FBBF24"), Color.parseColor("#FB7185")), null, Shader.TileMode.CLAMP)
        canvas.drawArc(tArc, 152f, 56f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.5f; strokeCap = Paint.Cap.ROUND; shader = tGrad; alpha = 72 })
        canvas.drawArc(tArc, 208f - tempFrac * 56f, tempFrac * 56f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5.5f; strokeCap = Paint.Cap.ROUND; shader = tGrad })
        textPaint.textSize = 11.5f; textPaint.color = Color.parseColor("#FCA5A5"); canvas.drawText("$maxLabel ▲", 66f, 46f, textPaint)
        textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText("$minLabel ▼", 66f, 178f, textPaint)

        // Center HUD orbital rings + waveform
        val rg = LinearGradient(102f, 26f, 266f, 190f, intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#5EEAD4"), Color.parseColor("#F59E0B")), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(184f, 108f, 82f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 12, 18, 28) })
        canvas.drawCircle(184f, 108f, 82f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f; shader = rg })
        canvas.drawCircle(184f, 108f, 72f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = Color.argb(62, 255, 255, 255) })

        val wave = Path()
        for (i in 0..64) {
            val a = (i.toFloat() / 64f) * Math.PI * 2.0
            val rad = (52 + sin(a * 5 + 0.5) * 6 + cos(a * 8) * 3.5).toFloat()
            val px = (184f + rad * cos(a)).toFloat()
            val py = (108f + rad * sin(a)).toFloat()
            if (i == 0) wave.moveTo(px, py) else wave.lineTo(px, py)
        }
        wave.close()
        canvas.drawPath(wave, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(24, 56, 189, 248) })
        canvas.drawPath(wave, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.9f; shader = rg })

        // Rotating sweep indicator synced to seconds
        val sweepDeg = secProgress * 360f - 90f
        canvas.drawArc(RectF(106f, 30f, 262f, 186f), sweepDeg - 48f, 48f, true, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(52, 253, 224, 71) })
        val sa = Math.toRadians(sweepDeg.toDouble())
        canvas.drawLine(184f, 108f, (184 + 78 * cos(sa)).toFloat(), (108 + 78 * sin(sa)).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FDE047"); strokeWidth = 1.8f })
        canvas.drawCircle((184 + 78 * cos(sa)).toFloat(), (108 + 78 * sin(sa)).toFloat(), 3.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FDE047") })

        // Right vertical LED battery + 3D weather
        textPaint.textSize = 11.5f; textPaint.color = Color.parseColor("#FDE047"); canvas.drawText("$battPct%", 326f, 28f, textPaint)
        canvas.drawRoundRect(RectF(314f, 36f, 338f, 122f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 0, 0, 0) })
        val segs = 14
        val filled = (battFrac * segs).roundToInt()
        for (i in 0 until segs) {
            val on = i < filled
            val y = 114f - i * 5.6f
            val col = when { i < 4 -> Color.parseColor("#F97316"); i < 10 -> Color.parseColor("#FACC15"); else -> Color.parseColor("#34D399") }
            canvas.drawRoundRect(RectF(318f, y, 334f, y + 3.6f), 1.2f, 1.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (on) col else Color.argb(24, 255, 255, 255) })
        }
        if (s.showIcons3d && weatherBmp != null) {
            canvas.drawBitmap(weatherBmp, null, RectF(306f, 140f, 346f, 180f), bmpPaint)
        }
        textPaint.textSize = 10.5f; textPaint.color = s.resolvedTextColor()
        canvas.drawText(cityText, 326f, 198f, textPaint)
    }

    private fun drawMesh(
        canvas: Canvas,
        s: StudioSettings,
        battPct: Int,
        battFrac: Float,
        tempFrac: Float,
        minLabel: String,
        maxLabel: String,
        cityText: String,
        weatherBmp: Bitmap?,
        textPaint: Paint,
        bmpPaint: Paint
    ) {
        // Left curved thermal bar
        val tArc = RectF(48f, -16f, 284f, 220f)
        val tGrad = LinearGradient(48f, 220f, 48f, -16f, intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#FDE047"), Color.parseColor("#FB7185")), null, Shader.TileMode.CLAMP)
        canvas.drawArc(tArc, 152f, 56f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 6.5f; strokeCap = Paint.Cap.ROUND; shader = tGrad; alpha = 68 })
        canvas.drawArc(tArc, 208f - tempFrac * 56f, tempFrac * 56f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 6.5f; strokeCap = Paint.Cap.ROUND; shader = tGrad })
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = 11.5f; textPaint.color = Color.parseColor("#FCA5A5"); canvas.drawText("$maxLabel ▲", 76f, 92f, textPaint)
        textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText("$minLabel ▼", 76f, 112f, textPaint)
        textPaint.textAlign = Paint.Align.CENTER

        // Bottom 3D wireframe undulating wave
        val meshGrad = LinearGradient(40f, 170f, 290f, 140f, Color.parseColor("#38BDF8"), Color.parseColor("#FBBF24"), Shader.TileMode.CLAMP)
        for (row in 0 until 7) {
            val yBase = 168f + row * 4.5f
            val amp = 14f - row * 1.1f
            val xs = FloatArray(24) { 42f + (it / 23f) * 240f }
            val ys = FloatArray(24) {
                val t = it / 23f
                (yBase - sin(t * Math.PI * 2.1 - 0.5) * amp - t * 16f + cos(t * Math.PI * 4.0 + row * 0.4) * 3.5).toFloat()
            }
            val p = buildSmoothPath(xs, ys)
            canvas.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = if (row == 0) 2.2f else 0.9f
                shader = meshGrad
                alpha = if (row == 0) 245 else 135 - row * 12
            })
        }
        canvas.drawCircle(96f, 176f, 4.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#38BDF8") })
        textPaint.textSize = 11f; textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText("$minLabel ▼", 96f, 158f, textPaint)
        canvas.drawCircle(242f, 144f, 4.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FDE047") })
        textPaint.color = Color.parseColor("#FDBA74"); canvas.drawText("$maxLabel ▲", 242f, 128f, textPaint)

        // Right liquid glass battery
        textPaint.textSize = 13f; textPaint.color = Color.parseColor("#FDE047"); canvas.drawText("$battPct%", 298f, 102f, textPaint)
        canvas.drawRoundRect(RectF(318f, 68f, 348f, 124f), 7f, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(105, 0, 0, 0) })
        val fillH = (48f * battFrac).coerceAtLeast(8f)
        canvas.drawRoundRect(RectF(322f, 120f - fillH, 344f, 120f), 4f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(322f, 120f - fillH, 322f, 120f, Color.parseColor("#FEF08A"), battZoneColor(battPct), Shader.TileMode.CLAMP)
        })
        canvas.drawRoundRect(RectF(318f, 68f, 348f, 124f), 7f, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.4f; color = Color.argb(135, 253, 224, 71) })

        if (s.showIcons3d && weatherBmp != null) {
            canvas.drawBitmap(weatherBmp, null, RectF(306f, 144f, 344f, 182f), bmpPaint)
        }
        textPaint.textSize = 11f; textPaint.color = s.resolvedTextColor()
        canvas.drawText(cityText, 324f, 200f, textPaint)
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
        weatherBmp: Bitmap?,
        textPaint: Paint,
        bmpPaint: Paint
    ) {
        drawGlassCard(canvas, RectF(4f, 6f, 364f, 210f), 22f, s.opacityPercent)

        // Top-right weather + city horizontal
        if (s.showIcons3d && weatherBmp != null) {
            canvas.drawBitmap(weatherBmp, null, RectF(264f, 18f, 302f, 56f), bmpPaint)
        }
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.textSize = 12f; textPaint.color = s.resolvedTextColor()
        canvas.drawText(cityText, 258f, 43f, textPaint)
        textPaint.textAlign = Paint.Align.CENTER

        // Candlestick thermal chart
        val gridP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(24, 255, 255, 255); strokeWidth = 0.9f }
        for (gy in floatArrayOf(116f, 138f, 160f, 182f)) canvas.drawLine(18f, gy, 290f, gy, gridP)

        val count = 18
        val vals = tempSeries(count, minC, curC, maxC)
        val xs = FloatArray(count) { 26f + it * 15.0f }
        val ys = FloatArray(count) { 184f - vals[it] * 62f }
        for (i in 0 until count) {
            val col = heatColor(i.toFloat() / (count - 1))
            val barH = 9f + (i % 3) * 4.5f
            canvas.drawLine(xs[i], ys[i] - barH * 0.9f, xs[i], ys[i] + barH * 0.9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; strokeWidth = 1.1f; alpha = 175 })
            canvas.drawRoundRect(RectF(xs[i] - 2.6f, ys[i] - barH * 0.5f, xs[i] + 2.6f, ys[i] + barH * 0.5f), 1.2f, 1.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; alpha = 158 })
        }
        val curve = buildSmoothPath(xs, ys)
        val cg = LinearGradient(xs.first(), 0f, xs.last(), 0f, intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#FDE047"), Color.parseColor("#FB923C")), null, Shader.TileMode.CLAMP)
        canvas.drawPath(curve, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.6f; strokeCap = Paint.Cap.ROUND; shader = cg })

        textPaint.textSize = 10f
        textPaint.color = Color.parseColor("#7DD3FC"); canvas.drawText("$minLabel ▼", xs[1], 198f, textPaint)
        textPaint.color = Color.parseColor("#FDE047"); canvas.drawText(tempText, xs[8], ys[8] - 10f, textPaint)
        textPaint.color = Color.parseColor("#FDBA74"); canvas.drawText("$maxLabel ▲", xs.last() - 8f, max(108f, ys.last() - 10f), textPaint)

        // Right dual-column LED battery equalizer
        textPaint.textSize = 11f; textPaint.color = s.resolvedTextColor()
        canvas.drawText("$battPct%", 332f, 34f, textPaint)
        val segs = 14
        val filled = (battFrac * segs).roundToInt()
        for (colIdx in 0..1) {
            val bx = if (colIdx == 0) 314f else 334f
            for (i in 0 until segs) {
                val on = i < filled
                val y = 178f - i * 8.6f
                val col = when { i < 4 -> Color.parseColor("#EF4444"); i < 9 -> Color.parseColor("#F59E0B"); else -> Color.parseColor("#FDE047") }
                canvas.drawRoundRect(RectF(bx, y, bx + 15f, y + 5.6f), 1.5f, 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (on) col else Color.argb(30, 255, 255, 255) })
            }
        }
        if (isCharging) {
            textPaint.textSize = 10f; textPaint.color = Color.parseColor("#FDE047"); canvas.drawText("⚡", 332f, 198f, textPaint)
        }
    }
}
