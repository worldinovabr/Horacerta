package com.horawidget.command

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var preview: ClockPreviewView
    private lateinit var presetsStrip: LinearLayout
    private lateinit var stripAccent: LinearLayout
    private lateinit var stripDial: LinearLayout
    private lateinit var stripText: LinearLayout

    private lateinit var btnSizeSmall: TextView
    private lateinit var btnSizeMedium: TextView
    private lateinit var btnSizeLarge: TextView

    private lateinit var lblOpacity: TextView
    private lateinit var seekOpacity: SeekBar
    private lateinit var lblScale: TextView
    private lateinit var seekScale: SeekBar
    private lateinit var lblIconScale: TextView
    private lateinit var seekIconScale: SeekBar
    private lateinit var lblBezel: TextView
    private lateinit var seekBezel: SeekBar

    private lateinit var btnRingMode: TextView
    private lateinit var btnSides: TextView
    private lateinit var btnHourFormat: TextView
    private lateinit var btnTempUnit: TextView
    private lateinit var btnWeather: TextView
    private lateinit var btnDate: TextView
    private lateinit var btnIcons3d: TextView

    private lateinit var btnFxAuto: TextView
    private lateinit var btnFxSun: TextView
    private lateinit var btnFxRain: TextView
    private lateinit var btnChargeAnim: TextView

    private lateinit var inputCity: EditText
    private lateinit var btnSearchCity: TextView
    private lateinit var btnAddWidget: TextView

    private lateinit var settings: StudioSettings
    private var suppressSeekEvents = false
    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readConfigureIntent(intent)
        setContentView(R.layout.activity_main)

        preview = findViewById(R.id.preview_clock)
        presetsStrip = findViewById(R.id.presets_strip)
        stripAccent = findViewById(R.id.strip_accent)
        stripDial = findViewById(R.id.strip_dial)
        stripText = findViewById(R.id.strip_text)

        btnSizeSmall = findViewById(R.id.btn_size_small)
        btnSizeMedium = findViewById(R.id.btn_size_medium)
        btnSizeLarge = findViewById(R.id.btn_size_large)

        lblOpacity = findViewById(R.id.lbl_opacity)
        seekOpacity = findViewById(R.id.seek_opacity)
        lblScale = findViewById(R.id.lbl_scale)
        seekScale = findViewById(R.id.seek_scale)
        lblIconScale = findViewById(R.id.lbl_icon_scale)
        seekIconScale = findViewById(R.id.seek_icon_scale)
        lblBezel = findViewById(R.id.lbl_bezel)
        seekBezel = findViewById(R.id.seek_bezel)

        btnRingMode = findViewById(R.id.btn_ring_mode)
        btnSides = findViewById(R.id.btn_side_circles)
        btnHourFormat = findViewById(R.id.btn_format_hour)
        btnTempUnit = findViewById(R.id.btn_temp_unit)
        btnWeather = findViewById(R.id.btn_toggle_weather)
        btnDate = findViewById(R.id.btn_toggle_date)
        btnIcons3d = findViewById(R.id.btn_toggle_icons)

        btnFxAuto = findViewById(R.id.btn_fx_auto)
        btnFxSun = findViewById(R.id.btn_fx_sun)
        btnFxRain = findViewById(R.id.btn_fx_rain)
        btnChargeAnim = findViewById(R.id.btn_toggle_charge_anim)

        inputCity = findViewById(R.id.input_city)
        btnSearchCity = findViewById(R.id.btn_search_city)
        btnAddWidget = findViewById(R.id.btn_add_widget)

        settings = WidgetPrefs.load(this)
        inputCity.setText(settings.cityName)

        clipIconsToCircle()
        startIconAnimations()
        bindControls()
        updatePrimaryButtonLabel()
        syncAllUi()

        ClockWidgetProvider.fetchWeatherNow(this) {
            runOnUiThread { syncPreviewValues() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readConfigureIntent(intent)
        updatePrimaryButtonLabel()
    }

    private fun readConfigureIntent(target: Intent?) {
        val id = target?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        appWidgetId = if (target?.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE) id else AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            setResult(RESULT_OK, resultValue)
        }
    }

    private fun updatePrimaryButtonLabel() {
        btnAddWidget.text = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            "Salvar e voltar para a tela"
        } else {
            "Aplicar e adicionar widget"
        }
    }

    private fun clipIconsToCircle() {
        val ids = listOf(R.id.img_header_clock, R.id.img_card_battery, R.id.img_card_temp)
        val provider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }
        for (id in ids) {
            findViewById<ImageView>(id).apply {
                outlineProvider = provider
                clipToOutline = true
            }
        }
    }

    private fun styleChip(view: TextView, active: Boolean, activeAccent: String = "#5AC8FA") {
        val d = resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            cornerRadius = 11 * d
            setColor(Color.parseColor(if (active) "#162A38" else "#1D2636"))
            setStroke(
                (if (active) 1.5f * d else 1f * d).toInt(),
                Color.parseColor(if (active) activeAccent else "#2A3548")
            )
        }
        view.background = bg
        view.setTextColor(Color.parseColor(if (active) activeAccent else "#CBD5E1"))
    }

    private fun styleNeutralAction(view: TextView, accentText: Boolean = false) {
        val d = resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            cornerRadius = 11 * d
            setColor(Color.parseColor("#1D2636"))
            setStroke((1f * d).toInt(), Color.parseColor("#2A3548"))
        }
        view.background = bg
        view.setTextColor(Color.parseColor(if (accentText) "#5AC8FA" else "#E2E8F0"))
    }

    private fun saveAndPush(next: StudioSettings) {
        settings = next
        WidgetPrefs.save(this, settings)
        syncAllUi()
        ClockWidgetProvider.updateAllWidgets(this)
    }

    private fun updatePreviewOnly(next: StudioSettings) {
        settings = next
        syncPreviewValues()
        updateSliderLabels()
    }

    private fun bindControls() {
        btnSizeSmall.setOnClickListener { saveAndPush(settings.copy(widgetSize = "small")) }
        btnSizeMedium.setOnClickListener { saveAndPush(settings.copy(widgetSize = "medium")) }
        btnSizeLarge.setOnClickListener { saveAndPush(settings.copy(widgetSize = "large")) }

        seekOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (suppressSeekEvents || !fromUser) return
                updatePreviewOnly(settings.copy(opacityPercent = progress, modelId = "custom"))
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) { saveAndPush(settings) }
        })

        seekScale.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (suppressSeekEvents || !fromUser) return
                updatePreviewOnly(settings.copy(clockScalePercent = 75 + progress))
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) { saveAndPush(settings) }
        })

        seekIconScale.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (suppressSeekEvents || !fromUser) return
                updatePreviewOnly(settings.copy(iconScalePercent = 60 + progress))
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) { saveAndPush(settings) }
        })

        seekBezel.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (suppressSeekEvents || !fromUser) return
                updatePreviewOnly(settings.copy(bezelWidthDp = progress.toFloat(), modelId = "custom"))
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) { saveAndPush(settings) }
        })

        btnRingMode.setOnClickListener {
            val next = when (settings.ringMode) {
                "minute" -> "battery"
                "battery" -> "day"
                else -> "minute"
            }
            saveAndPush(settings.copy(ringMode = next))
        }

        btnSides.setOnClickListener { saveAndPush(settings.copy(showSides = !settings.showSides)) }
        btnHourFormat.setOnClickListener { saveAndPush(settings.copy(use24Hour = !settings.use24Hour)) }

        btnTempUnit.setOnClickListener {
            saveAndPush(settings.copy(useFahrenheit = !settings.useFahrenheit))
            ClockWidgetProvider.fetchWeatherNow(this) {
                runOnUiThread { syncPreviewValues() }
            }
        }

        btnWeather.setOnClickListener { saveAndPush(settings.copy(showWeather = !settings.showWeather)) }
        btnDate.setOnClickListener { saveAndPush(settings.copy(showDate = !settings.showDate)) }
        btnIcons3d.setOnClickListener { saveAndPush(settings.copy(showIcons3d = !settings.showIcons3d)) }

        btnFxAuto.setOnClickListener { saveAndPush(settings.copy(weatherEffectMode = "auto")) }
        btnFxSun.setOnClickListener { saveAndPush(settings.copy(weatherEffectMode = "sun")) }
        btnFxRain.setOnClickListener { saveAndPush(settings.copy(weatherEffectMode = "rain")) }

        btnChargeAnim.setOnClickListener {
            saveAndPush(settings.copy(previewChargingAnim = !settings.previewChargingAnim))
        }

        btnSearchCity.setOnClickListener {
            val query = inputCity.text.toString().trim()
            if (query.length < 2) {
                Toast.makeText(this, "Digite o nome da cidade.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            searchCity(query)
        }

        btnAddWidget.setOnClickListener {
            WidgetPrefs.save(this, settings)
            ClockWidgetProvider.updateAllWidgets(this)
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                setResult(RESULT_OK, resultValue)
                Toast.makeText(this, "Widget atualizado!", Toast.LENGTH_SHORT).show()
                finish()
                return@setOnClickListener
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = getSystemService(AppWidgetManager::class.java)
                val provider = ComponentName(this, ClockWidgetProvider::class.java)
                if (manager != null && manager.isRequestPinAppWidgetSupported) {
                    manager.requestPinAppWidget(provider, null, null)
                } else {
                    Toast.makeText(
                        this,
                        "Ajustes salvos! Segure na tela inicial para adicionar o widget.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } else {
                Toast.makeText(this, "Ajustes salvos e aplicados no widget!", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun updateSliderLabels() {
        lblOpacity.text = if (settings.opacityPercent <= 2) {
            "Opacidade do fundo: 0% (Transparente)"
        } else {
            "Opacidade do fundo: ${settings.opacityPercent}%"
        }
        lblScale.text = "Tamanho da hora: ${settings.clockScalePercent}%"
        lblIconScale.text = "Tamanho dos ícones 3D: ${settings.iconScalePercent}%"
        lblBezel.text = "Espessura da borda: ${settings.bezelWidthDp.roundToInt()} dp"
    }

    private fun syncAllUi() {
        syncPreviewValues()

        suppressSeekEvents = true
        seekOpacity.progress = settings.opacityPercent.coerceIn(0, 100)
        seekScale.progress = (settings.clockScalePercent - 75).coerceIn(0, 50)
        seekIconScale.progress = (settings.iconScalePercent - 60).coerceIn(0, 100)
        seekBezel.progress = settings.bezelWidthDp.roundToInt().coerceIn(0, 7)
        updateSliderLabels()
        suppressSeekEvents = false

        styleChip(btnSizeSmall, settings.widgetSize == "small")
        styleChip(btnSizeMedium, settings.widgetSize == "medium")
        styleChip(btnSizeLarge, settings.widgetSize == "large")

        btnRingMode.text = when (settings.ringMode) {
            "minute" -> "Anel: Minuto"
            "battery" -> "Anel: Bateria"
            else -> "Anel: Dia"
        }
        styleNeutralAction(btnRingMode, accentText = true)

        btnSides.text = if (settings.showSides) "3 círculos" else "1 círculo"
        styleNeutralAction(btnSides)

        btnHourFormat.text = if (settings.use24Hour) "Hora: 24h" else "Hora: 12h"
        styleNeutralAction(btnHourFormat)

        btnTempUnit.text = if (settings.useFahrenheit) "Temp: °F" else "Temp: °C"
        styleNeutralAction(btnTempUnit)

        styleChip(btnWeather, settings.showWeather)
        styleChip(btnDate, settings.showDate)
        styleChip(btnIcons3d, settings.showIcons3d)

        styleChip(btnFxAuto, settings.weatherEffectMode == "auto")
        styleChip(btnFxSun, settings.weatherEffectMode == "sun", "#FBBF24")
        styleChip(btnFxRain, settings.weatherEffectMode == "rain", "#38BDF8")

        btnChargeAnim.text = if (settings.previewChargingAnim) {
            "Animação 3D da bateria: Ativada (Prévia)"
        } else {
            "Testar animação 3D da bateria"
        }
        styleChip(btnChargeAnim, settings.previewChargingAnim, "#34D399")
        styleNeutralAction(btnSearchCity, accentText = true)

        renderPresetStrip()
        renderColorStrip(stripAccent, WidgetPrefs.ACCENT_COLORS, settings.accentHex) { hex ->
            saveAndPush(settings.copy(accentHex = hex, modelId = "custom"))
        }
        renderColorStrip(stripDial, WidgetPrefs.DIAL_COLORS, settings.fillHex) { hex ->
            val nextText = if (hex.equals("#ECEBE6", ignoreCase = true)) "#18181B" else "#F8FAFC"
            saveAndPush(settings.copy(fillHex = hex, textHex = nextText, modelId = "custom"))
        }
        renderColorStrip(stripText, WidgetPrefs.TEXT_COLORS, settings.textHex) { hex ->
            saveAndPush(settings.copy(textHex = hex, modelId = "custom"))
        }
    }

    private fun syncPreviewValues() {
        val prefs = getSharedPreferences(WidgetPrefs.PREFS_NAME, Context.MODE_PRIVATE)
        val batt = ClockWidgetProvider.readBatteryInfo(this)
        preview.settings = settings
        preview.batteryPercent = batt.percent
        preview.isCharging = batt.isCharging
        preview.tempText = prefs.getString(WidgetPrefs.KEY_TEMP, "--°") ?: "--°"
        preview.maxText = "${prefs.getString(WidgetPrefs.KEY_MAX, "--°") ?: "--°"} ▲"
        preview.minText = "${prefs.getString(WidgetPrefs.KEY_MIN, "--°") ?: "--°"} ▼"
        preview.weatherCode = prefs.getInt(WidgetPrefs.KEY_WEATHER_CODE, 2)
    }

    private fun renderPresetStrip() {
        presetsStrip.removeAllViews()
        val d = resources.displayMetrics.density
        for (preset in WidgetPrefs.PRESETS) {
            val selected = settings.modelId == preset.id
            val bg = GradientDrawable().apply {
                cornerRadius = 11 * d
                setColor(Color.parseColor(if (selected) "#5AC8FA" else "#1D2636"))
                setStroke(
                    (1 * d).toInt(),
                    Color.parseColor(if (selected) "#5AC8FA" else "#2A3548")
                )
            }
            val chip = TextView(this).apply {
                text = preset.name
                textSize = 12.5f
                gravity = Gravity.CENTER
                setSingleLine(true)
                setTextColor(if (selected) Color.parseColor("#0B0F16") else Color.parseColor("#E2E8F0"))
                background = bg
                setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (36 * d).toInt()
                ).apply { rightMargin = (8 * d).toInt() }
                setOnClickListener {
                    settings = WidgetPrefs.applyPreset(this@MainActivity, preset)
                    syncAllUi()
                    ClockWidgetProvider.updateAllWidgets(this@MainActivity)
                }
            }
            presetsStrip.addView(chip)
        }
    }

    private fun renderColorStrip(
        container: LinearLayout,
        colors: List<String>,
        activeHex: String,
        onPick: (String) -> Unit
    ) {
        container.removeAllViews()
        val d = resources.displayMetrics.density
        val size = (34 * d).toInt()
        for (hex in colors) {
            val isActive = hex.equals(activeHex, ignoreCase = true)
            val drawable = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(hex))
                setStroke(
                    (if (isActive) 3 * d else 1 * d).toInt(),
                    Color.parseColor(if (isActive) "#5AC8FA" else "#475569")
                )
            }
            val dot = View(this).apply {
                background = drawable
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    rightMargin = (10 * d).toInt()
                    gravity = Gravity.CENTER_VERTICAL
                }
                setOnClickListener { onPick(hex) }
            }
            container.addView(dot)
        }
    }

    private fun searchCity(query: String) {
        btnSearchCity.isEnabled = false
        btnSearchCity.text = "..."
        thread {
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = URL("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=pt&format=json")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val results = JSONObject(body).optJSONArray("results")
                if (results != null && results.length() > 0) {
                    val first = results.getJSONObject(0)
                    val name = first.getString("name")
                    val lat = first.getDouble("latitude")
                    val lon = first.getDouble("longitude")
                    runOnUiThread {
                        saveAndPush(settings.copy(cityName = name, latitude = lat, longitude = lon))
                        inputCity.setText(name)
                        ClockWidgetProvider.fetchWeatherNow(this) {
                            runOnUiThread {
                                syncPreviewValues()
                                Toast.makeText(this, "Clima atualizado para $name!", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                } else {
                    runOnUiThread {
                        Toast.makeText(this, "Cidade não encontrada.", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Sem conexão para buscar cidade.", Toast.LENGTH_SHORT).show()
                }
            } finally {
                runOnUiThread {
                    btnSearchCity.isEnabled = true
                    btnSearchCity.text = "Buscar"
                }
            }
        }
    }

    private fun startIconAnimations() {
        val headerClock = findViewById<ImageView>(R.id.img_header_clock)
        val tempIcon = findViewById<ImageView>(R.id.img_card_temp)
        val batteryIcon = findViewById<ImageView>(R.id.img_card_battery)

        ObjectAnimator.ofFloat(headerClock, "scaleX", 1f, 1.06f, 1f).apply {
            duration = 3200
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        ObjectAnimator.ofFloat(headerClock, "scaleY", 1f, 1.06f, 1f).apply {
            duration = 3200
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        ObjectAnimator.ofFloat(tempIcon, "translationY", 0f, -4f, 0f).apply {
            duration = 2800
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        ObjectAnimator.ofFloat(batteryIcon, "scaleX", 1f, 1.09f, 1f).apply {
            duration = 2200
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        ObjectAnimator.ofFloat(batteryIcon, "scaleY", 1f, 1.09f, 1f).apply {
            duration = 2200
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }
}
