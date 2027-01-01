package com.horawidget.command

import android.content.Context
import android.graphics.Color

data class WidgetPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val fillHex: String,
    val bezelHex: String,
    val bezelWidthDp: Float,
    val textHex: String,
    val accentHex: String,
    val opacityPercent: Int,
    val showSides: Boolean,
    val clockPosition: String = "inside",
    val clockScalePercent: Int? = null,
    val fontId: String? = null,
    val cityPosition: String? = null,
    val thinDigits: Boolean? = null,
    val styleMode: String = "triple"
)

data class StudioSettings(
    val modelId: String,
    val styleMode: String, // "triple", "gauges", "matrix", "waves", "radar", "mesh", "candles", "radarpro", "radarglow"
    val fillHex: String,
    val bezelHex: String,
    val bezelWidthDp: Float,
    val textHex: String,
    val accentHex: String,
    val opacityPercent: Int, // 0..100
    val clockScalePercent: Int, // 75..260 inside, up to 300 above
    val cityFontScalePercent: Int, // 80..260
    val iconScalePercent: Int, // 60..220
    val sideSpread: Int, // 0..48 separation between side circles and center circle
    val cityPosition: String, // "inside", "below"
    val clockPosition: String, // "inside", "above"
    val widgetSize: String, // "auto", "small", "medium", "large", "xlarge"
    val weatherEffectMode: String, // "auto", "sun", "rain", "storm"
    val previewChargingAnim: Boolean, // lets user preview 3D charging animation anytime
    val animRing: Boolean,
    val radarSpeedPercent: Int = 100, // 25..1200 (100 = 60s real clock seconds)
    val animIcons3d: Boolean,
    val animWeatherFx: Boolean,
    val animCharging3d: Boolean,
    val ringMode: String, // "minute", "battery", "day"
    val showDayWithSeconds: Boolean, // show 24h inner progress ring alongside seconds ring
    val fontId: String, // "outfit", "mono", "antonio", "fraunces"
    val thinDigits: Boolean,
    val showSeconds: Boolean,
    val showSides: Boolean,
    val showWeather: Boolean,
    val showDate: Boolean,
    val showIcons3d: Boolean,
    val use24Hour: Boolean,
    val useFahrenheit: Boolean,
    val cityName: String,
    val latitude: Double,
    val longitude: Double
) {
    fun resolvedFillColor(): Int {
        val base = safeColor(fillHex, "#484B50")
        val alpha = ((opacityPercent.coerceIn(0, 100) / 100f) * 255f).toInt()
        return Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base))
    }

    fun resolvedBezelColor(): Int {
        val base = safeColor(bezelHex, "#23262A")
        val alpha = if (opacityPercent <= 35 && bezelHex.equals("#FFFFFF", ignoreCase = true)) 125 else 255
        return Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base))
    }

    fun resolvedTextColor(): Int = safeColor(textHex, "#F8FAFC")
    fun resolvedAccentColor(): Int = safeColor(accentHex, "#5AC8FA")

    fun sizeScale(): Float = when (widgetSize) {
        "small" -> 0.78f
        "medium" -> 0.94f
        "large" -> 1.12f
        "xlarge" -> 1.28f
        "auto" -> 1.0f
        else -> 1.0f
    }

    private fun safeColor(hex: String, fallback: String): Int =
        try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            Color.parseColor(fallback)
        }
}

object WidgetPrefs {
    const val PREFS_NAME = "horawidget_studio_v3"
    const val KEY_CITY = "city"
    const val KEY_TEMP = "temp"
    const val KEY_CURRENT_TEMP_C = "current_temp_c"
    const val KEY_MAX = "max"
    const val KEY_MIN = "min"
    const val KEY_WEATHER_CODE = "weather_code"
    const val KEY_WIND_KMH = "wind_speed_kmh"
    const val KEY_RAIN_PROB = "rain_prob_pct"

    data class MoonPhaseInfo(
        val phase: Float,
        val illuminationPct: Int,
        val label: String,
        val isWaxing: Boolean
    )

    fun computeMoonPhase(nowMs: Long = System.currentTimeMillis()): MoonPhaseInfo {
        val synodicDays = 29.53058867
        // Reference New Moon: 2000-01-06 18:14:00 UTC (epoch ms = 947182440000L)
        val refNewMoonMs = 947182440000.0
        val daysSince = (nowMs.toDouble() - refNewMoonMs) / 86_400_000.0
        var phase = (daysSince % synodicDays) / synodicDays
        if (phase < 0.0) phase += 1.0
        val illum = ((1.0 - kotlin.math.cos(phase * Math.PI * 2.0)) * 0.5)
        val illumPct = (illum * 100.0).toInt().coerceIn(0, 100)
        val label = when {
            phase < 0.035 || phase >= 0.965 -> "Nova"
            phase < 0.215 -> "Crescente"
            phase < 0.285 -> "Q. Crescente"
            phase < 0.465 -> "Gibosa Cresc."
            phase < 0.535 -> "Cheia"
            phase < 0.715 -> "Gibosa Ming."
            phase < 0.785 -> "Q. Minguante"
            else -> "Minguante"
        }
        return MoonPhaseInfo(phase.toFloat(), illumPct, label, phase < 0.5)
    }

    val PRESETS: List<WidgetPreset> = listOf(
        WidgetPreset("showcase_gauges", "Mostradores", "Ponteiros analógicos", "#1E242D", "#FFFFFF", 1.5f, "#F8FAFC", "#5AC8FA", 28, true, "inside", 108, "outfit", "below", false, "gauges"),
        WidgetPreset("showcase_matrix", "Matriz LED", "Gráfico térmico LED", "#161E2B", "#FFFFFF", 1.2f, "#F8FAFC", "#5AC8FA", 32, true, "inside", 112, "outfit", "below", false, "matrix"),
        WidgetPreset("showcase_waves", "Ondas Vidro", "Ondas térmicas", "#182230", "#FFFFFF", 1.2f, "#F8FAFC", "#5AC8FA", 30, true, "inside", 112, "outfit", "below", true, "waves"),
        WidgetPreset("showcase_radar", "Radar HUD", "Anel orbital giratório", "#0E141E", "#38BDF8", 2.0f, "#F8FAFC", "#5AC8FA", 0, true, "inside", 108, "outfit", "below", false, "radar"),
        WidgetPreset("showcase_mesh", "Cristal 3D", "Malha térmica 3D", "#0D1117", "#7DD3FC", 1.5f, "#F8FAFC", "#38BDF8", 0, true, "inside", 114, "outfit", "below", false, "mesh"),
        WidgetPreset("showcase_candles", "Candle Vidro", "Barras e bateria dupla", "#17202E", "#FFFFFF", 1.2f, "#F8FAFC", "#F59E0B", 32, true, "inside", 112, "outfit", "below", false, "candles"),
        WidgetPreset("showcase_radarpro", "Radar Aero", "Vento, chuva e lua", "#1F2833", "#94A3B8", 1.5f, "#F8FAFC", "#FACC15", 88, true, "inside", 100, "outfit", "below", false, "radarpro"),
        WidgetPreset("showcase_radarglow", "Radar Prisma", "Aro neon, vento e lua", "#1B2430", "#FFFFFF", 1.4f, "#F8FAFC", "#34D399", 46, true, "inside", 100, "outfit", "below", false, "radarglow"),
        WidgetPreset("classic", "Clássico", "Grafite fosco", "#484B50", "#23262A", 4.0f, "#F8FAFC", "#5AC8FA", 96, true),
        WidgetPreset("glass", "Vidro", "Translúcido", "#1E293B", "#FFFFFF", 1.8f, "#FFFFFF", "#5AC8FA", 28, true),
        WidgetPreset("clear", "Transparente", "Sem fundo", "#000000", "#FFFFFF", 1.5f, "#FFFFFF", "#5AC8FA", 0, true),
        WidgetPreset("solo_glass", "1 Círculo", "Vidro compacto", "#0F172A", "#FFFFFF", 1.8f, "#FFFFFF", "#5AC8FA", 22, false),
        WidgetPreset("oled_amber", "Âmbar OLED", "Preto noturno", "#1A1C20", "#07080A", 4.0f, "#F8FAFC", "#F59E0B", 98, true),
        WidgetPreset("mint", "Menta", "Verde escuro", "#24302B", "#101714", 3.5f, "#ECFEFF", "#34D399", 94, true),
        WidgetPreset("top_giant_clear", "Topo Gigante", "Hora acima · transparente", "#000000", "#FFFFFF", 1.5f, "#FFFFFF", "#5AC8FA", 0, true, "above", 170, "outfit", "below", true),
        WidgetPreset("top_glass", "Topo Vidro", "Hora acima · translúcido", "#1E293B", "#FFFFFF", 2.0f, "#FFFFFF", "#5AC8FA", 24, true, "above", 155, "outfit", "below", false),
        WidgetPreset("top_amber_cond", "Topo Âmbar", "Hora acima · condensada", "#1A1C20", "#07080A", 3.5f, "#F8FAFC", "#F59E0B", 96, true, "above", 180, "antonio", "below", false),
        WidgetPreset("top_mint_mono", "Topo Menta", "Hora acima · mono", "#24302B", "#101714", 3.0f, "#ECFEFF", "#34D399", 92, true, "above", 145, "mono", "inside", true),
        WidgetPreset("top_solo_glass", "Topo 1 Círculo", "Hora acima · compacto", "#0F172A", "#FFFFFF", 2.0f, "#FFFFFF", "#5AC8FA", 18, false, "above", 185, "outfit", "below", true)
    )

    val ACCENT_COLORS = listOf(
        "#5AC8FA", "#F59E0B", "#34D399", "#FFFFFF", "#FB7185", "#A3E635"
    )

    val DIAL_COLORS = listOf(
        "#484B50", "#12161E", "#000000", "#283546", "#24342E", "#ECEBE6"
    )

    val TEXT_COLORS = listOf(
        "#F8FAFC", "#18181B", "#F59E0B", "#6EE7B7", "#5AC8FA"
    )

    data class DialSwatch(val fillHex: String, val bezelHex: String, val textHex: String)

    val DIAL_SWATCHES = listOf(
        DialSwatch("#484B50", "#23262A", "#F8FAFC"),
        DialSwatch("#1E2126", "#0A0C0F", "#F8FAFC"),
        DialSwatch("#303B4A", "#18202B", "#F8FAFC"),
        DialSwatch("#2D3A34", "#161F1B", "#F1F5F9"),
        DialSwatch("#ECEBE6", "#C9C7BE", "#18181B"),
        DialSwatch("#4F4942", "#2B2722", "#FAF7F2")
    )

    fun resolveWeatherCondition(effectMode: String, weatherCode: Int): String {
        if (effectMode == "sun" || effectMode == "rain" || effectMode == "storm") return effectMode
        return when (weatherCode) {
            0, 1 -> "sun"
            95, 96, 99 -> "storm"
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> "rain"
            else -> "cloud"
        }
    }

    fun load(context: Context): StudioSettings {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return StudioSettings(
            modelId = p.getString("model_id", "classic") ?: "classic",
            styleMode = p.getString("style_mode", "triple") ?: "triple",
            fillHex = p.getString("fill_hex", "#484B50") ?: "#484B50",
            bezelHex = p.getString("bezel_hex", "#23262A") ?: "#23262A",
            bezelWidthDp = p.getFloat("bezel_w", 4.0f),
            textHex = p.getString("text_hex", "#F8FAFC") ?: "#F8FAFC",
            accentHex = p.getString("accent_hex", "#5AC8FA") ?: "#5AC8FA",
            opacityPercent = p.getInt("opacity", 96),
            clockScalePercent = p.getInt("clock_scale", 100),
            cityFontScalePercent = p.getInt("city_font_scale", 100),
            iconScalePercent = p.getInt("icon_scale", 100),
            sideSpread = p.getInt("side_spread", 0),
            cityPosition = p.getString("city_position", "inside") ?: "inside",
            clockPosition = p.getString("clock_position", "inside") ?: "inside",
            widgetSize = p.getString("widget_size", "medium") ?: "medium",
            weatherEffectMode = p.getString("weather_effect_mode", "auto") ?: "auto",
            previewChargingAnim = p.getBoolean("preview_charging_anim", false),
            animRing = p.getBoolean("anim_ring", true),
            radarSpeedPercent = p.getInt("radar_speed_percent", 100).coerceIn(25, 1200),
            animIcons3d = p.getBoolean("anim_icons3d", true),
            animWeatherFx = p.getBoolean("anim_weather_fx", true),
            animCharging3d = p.getBoolean("anim_charging_3d", true),
            ringMode = p.getString("ring_mode", "minute") ?: "minute",
            showDayWithSeconds = p.getBoolean("show_day_with_seconds", false),
            fontId = p.getString("font_id", "outfit") ?: "outfit",
            thinDigits = p.getBoolean("thin_digits", true),
            showSeconds = p.getBoolean("show_seconds", false),
            showSides = p.getBoolean("show_sides", true),
            showWeather = p.getBoolean("show_weather", true),
            showDate = p.getBoolean("show_date", true),
            showIcons3d = p.getBoolean("show_icons3d", true),
            use24Hour = p.getBoolean("use_24h", true),
            useFahrenheit = p.getBoolean("use_fahrenheit", false),
            cityName = p.getString(KEY_CITY, "São Paulo") ?: "São Paulo",
            latitude = java.lang.Double.longBitsToDouble(
                p.getLong("lat_bits", java.lang.Double.doubleToRawLongBits(-23.5505))
            ),
            longitude = java.lang.Double.longBitsToDouble(
                p.getLong("lon_bits", java.lang.Double.doubleToRawLongBits(-46.6333))
            )
        )
    }

    fun save(context: Context, s: StudioSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("model_id", s.modelId)
            .putString("style_mode", s.styleMode)
            .putString("fill_hex", s.fillHex)
            .putString("bezel_hex", s.bezelHex)
            .putFloat("bezel_w", s.bezelWidthDp)
            .putString("text_hex", s.textHex)
            .putString("accent_hex", s.accentHex)
            .putInt("opacity", s.opacityPercent)
            .putInt("clock_scale", s.clockScalePercent)
            .putInt("city_font_scale", s.cityFontScalePercent)
            .putInt("icon_scale", s.iconScalePercent)
            .putInt("side_spread", s.sideSpread)
            .putString("city_position", s.cityPosition)
            .putString("clock_position", s.clockPosition)
            .putString("widget_size", s.widgetSize)
            .putString("weather_effect_mode", s.weatherEffectMode)
            .putBoolean("preview_charging_anim", s.previewChargingAnim)
            .putBoolean("anim_ring", s.animRing)
            .putInt("radar_speed_percent", s.radarSpeedPercent.coerceIn(25, 1200))
            .putBoolean("anim_icons3d", s.animIcons3d)
            .putBoolean("anim_weather_fx", s.animWeatherFx)
            .putBoolean("anim_charging_3d", s.animCharging3d)
            .putString("ring_mode", s.ringMode)
            .putBoolean("show_day_with_seconds", s.showDayWithSeconds)
            .putString("font_id", s.fontId)
            .putBoolean("thin_digits", s.thinDigits)
            .putBoolean("show_seconds", s.showSeconds)
            .putBoolean("show_sides", s.showSides)
            .putBoolean("show_weather", s.showWeather)
            .putBoolean("show_date", s.showDate)
            .putBoolean("show_icons3d", s.showIcons3d)
            .putBoolean("use_24h", s.use24Hour)
            .putBoolean("use_fahrenheit", s.useFahrenheit)
            .putString(KEY_CITY, s.cityName)
            .putLong("lat_bits", java.lang.Double.doubleToRawLongBits(s.latitude))
            .putLong("lon_bits", java.lang.Double.doubleToRawLongBits(s.longitude))
            .apply()
    }

    fun applyPreset(context: Context, preset: WidgetPreset): StudioSettings {
        val current = load(context)
        val next = current.copy(
            modelId = preset.id,
            styleMode = preset.styleMode,
            fillHex = preset.fillHex,
            bezelHex = preset.bezelHex,
            bezelWidthDp = preset.bezelWidthDp,
            textHex = preset.textHex,
            accentHex = preset.accentHex,
            opacityPercent = preset.opacityPercent,
            showSides = preset.showSides,
            clockPosition = preset.clockPosition,
            clockScalePercent = preset.clockScalePercent ?: current.clockScalePercent,
            fontId = preset.fontId ?: current.fontId,
            cityPosition = preset.cityPosition ?: current.cityPosition,
            thinDigits = preset.thinDigits ?: current.thinDigits
        )
        save(context, next)
        return next
    }
}
