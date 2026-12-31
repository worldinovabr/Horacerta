package com.horawidget.command

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Button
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

    private lateinit var lblOpacity: TextView
    private lateinit var seekOpacity: SeekBar
    private lateinit var lblScale: TextView
    private lateinit var seekScale: SeekBar
    private lateinit var lblBezel: TextView
    private lateinit var seekBezel: SeekBar

    private lateinit var btnRingMode: Button
    private lateinit var btnSides: Button
    private lateinit var btnHourFormat: Button
    private lateinit var btnTempUnit: Button
    private lateinit var btnWeather: Button
    private lateinit var btnDate: Button
    private lateinit var btnIcons3d: Button
    private lateinit var inputCity: EditText
    private lateinit var btnSearchCity: Button

    private lateinit var btnAddWidget: Button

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

        lblOpacity = findViewById(R.id.lbl_opacity)
        seekOpacity = findViewById(R.id.seek_opacity)
        lblScale = findViewById(R.id.lbl_scale)
        seekScale = findViewById(R.id.seek_scale)
        lblBezel = findViewById(R.id.lbl_bezel)
        seekBezel = findViewById(R.id.seek_bezel)

        btnRingMode = findViewById(R.id.btn_ring_mode)
        btnSides = findViewById(R.id.btn_side_circles)
        btnHourFormat = findViewById(R.id.btn_format_hour)
        btnTempUnit = findViewById(R.id.btn_temp_unit)
        btnWeather = findViewById(R.id.btn_toggle_weather)
        btnDate = findViewById(R.id.btn_toggle_date)
        btnIcons3d = findViewById(R.id.btn_toggle_icons)
        inputCity = findViewById(R.id.input_city)
        btnSearchCity = findViewById(R.id.btn_search_city)
        btnAddWidget = findViewById(R.id.btn_add_widget)

        settings = WidgetPrefs.load(this)
        inputCity.setText(settings.cityName)

        startIconAnimations()
        bindControls()
        updatePrimaryButtonLabel()
        syncAllUi()

        // Ensure weather is fresh on open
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
            "Salvar e voltar para a tela inicial"
        } else {
            "Aplicar no widget e adicionar na tela"
        }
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
        seekOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (suppressSeekEvents || !fromUser) return
                updatePreviewOnly(settings.copy(opacityPercent = progress, modelId = "custom"))
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                saveAndPush(settings)
            }
        })

        seekScale.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (suppressSeekEvents || !fromUser) return
                updatePreviewOnly(settings.copy(clockScalePercent = 75 + progress))
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                saveAndPush(settings)
            }
        })

        seekBezel.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (suppressSeekEvents || !fromUser) return
                updatePreviewOnly(settings.copy(bezelWidthDp = progress.toFloat(), modelId = "custom"))
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                saveAndPush(settings)
            }
        })

        btnRingMode.setOnClickListener {
            val next = when (settings.ringMode) {
                "minute" -> "battery"
                "battery" -> "day"
                else -> "minute"
            }
            saveAndPush(settings.copy(ringMode = next))
        }

        btnSides.setOnClickListener {
            saveAndPush(settings.copy(showSides = !settings.showSides))
        }

        btnHourFormat.setOnClickListener {
            saveAndPush(settings.copy(use24Hour = !settings.use24Hour))
        }

        btnTempUnit.setOnClickListener {
            val next = settings.copy(useFahrenheit = !settings.useFahrenheit)
            saveAndPush(next)
            ClockWidgetProvider.fetchWeatherNow(this) {
                runOnUiThread { syncPreviewValues() }
            }
        }

        btnWeather.setOnClickListener {
            saveAndPush(settings.copy(showWeather = !settings.showWeather))
        }

        btnDate.setOnClickListener {
            saveAndPush(settings.copy(showDate = !settings.showDate))
        }

        btnIcons3d.setOnClickListener {
            saveAndPush(settings.copy(showIcons3d = !settings.showIcons3d))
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
                Toast.makeText(this, "Widget atualizado com seus ajustes!", Toast.LENGTH_SHORT).show()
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
                        "Ajustes salvos e aplicados! Segure na tela inicial para adicionar o widget.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } else {
                Toast.makeText(
                    this,
                    "Ajustes salvos e aplicados no widget!",
                    Toast.LENGTH_LONG
                ).show()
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
        lblBezel.text = "Espessura da borda: ${settings.bezelWidthDp.roundToInt()} dp"
    }

    private fun syncAllUi() {
        syncPreviewValues()

        suppressSeekEvents = true
        seekOpacity.progress = settings.opacityPercent.coerceIn(0, 100)
        seekScale.progress = (settings.clockScalePercent - 75).coerceIn(0, 50)
        seekBezel.progress = settings.bezelWidthDp.roundToInt().coerceIn(0, 7)
        updateSliderLabels()
        suppressSeekEvents = false

        btnRingMode.text = when (settings.ringMode) {
            "minute" -> "Anel: Minuto"
            "battery" -> "Anel: Bateria"
            else -> "Anel: Dia"
        }
        btnSides.text = if (settings.showSides) "3 círculos" else "1 círculo"
        btnHourFormat.text = if (settings.use24Hour) "Formato: 24h" else "Formato: 12h"
        btnTempUnit.text = if (settings.useFahrenheit) "Unidade: °F" else "Unidade: °C"
        btnWeather.text = if (settings.showWeather) "Clima: Sim" else "Clima: Não"
        btnDate.text = if (settings.showDate) "Data: Sim" else "Data: Não"
        btnIcons3d.text = if (settings.showIcons3d) "3D: Sim" else "3D: Não"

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
        preview.settings = settings
        preview.batteryPercent = readBatteryPercent()
        preview.tempText = prefs.getString(WidgetPrefs.KEY_TEMP, "--°") ?: "--°"
        preview.maxText = "${prefs.getString(WidgetPrefs.KEY_MAX, "--°") ?: "--°"} ▲"
        preview.minText = "${prefs.getString(WidgetPrefs.KEY_MIN, "--°") ?: "--°"} ▼"
    }

    private fun renderPresetStrip() {
        presetsStrip.removeAllViews()
        val d = resources.displayMetrics.density
        for (preset in WidgetPrefs.PRESETS) {
            val selected = settings.modelId == preset.id
            val bg = GradientDrawable().apply {
                cornerRadius = 10 * d
                setColor(Color.parseColor(if (selected) "#5AC8FA" else "#181F2C"))
                setStroke(
                    (1 * d).toInt(),
                    Color.parseColor(if (selected) "#5AC8FA" else "#2A3446")
                )
            }
            val chip = TextView(this).apply {
                text = preset.name
                textSize = 12.5f
                gravity = Gravity.CENTER
                setTextColor(if (selected) Color.parseColor("#0D1015") else Color.parseColor("#E2E8F0"))
                background = bg
                setPadding((14 * d).toInt(), (9 * d).toInt(), (14 * d).toInt(), (9 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (38 * d).toInt()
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
        ObjectAnimator.ofFloat(tempIcon, "translationY", 0f, -5f, 0f).apply {
            duration = 2800
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        ObjectAnimator.ofFloat(batteryIcon, "scaleX", 1f, 1.08f, 1f).apply {
            duration = 2200
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        ObjectAnimator.ofFloat(batteryIcon, "scaleY", 1f, 1.08f, 1f).apply {
            duration = 2200
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun readBatteryPercent(): Int {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val status = registerReceiver(null, filter) ?: return 50
        val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else 50
    }
}
