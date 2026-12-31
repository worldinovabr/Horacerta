import JSZip from 'jszip';
import { getAndroidFontFamily } from '../data/presets';
import { WidgetConfig } from '../types/widget';
import { hexToAndroidColor } from './color';

function sanitizePackageName(pkg: string): string {
  const cleaned = pkg
    .toLowerCase()
    .replace(/[^a-z0-9.]/g, '')
    .split('.')
    .filter(Boolean)
    .map((part) => (/^[0-9]/.test(part) ? `a${part}` : part))
    .join('.');
  return cleaned.includes('.') ? cleaned : 'com.horawidget.command';
}

function escapeXml(text: string): string {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;');
}

export interface GeneratedAndroidFiles {
  packageName: string;
  widgetLayoutXml: string;
  widgetBgXml: string;
  widgetInfoXml: string;
  providerKt: string;
  mainActivityKt: string;
  manifestXml: string;
  githubWorkflowYml: string;
  readmeMd: string;
}

export function generateAndroidFiles(config: WidgetConfig): GeneratedAndroidFiles {
  const packageName = sanitizePackageName(config.packageName);
  const appName = escapeXml(config.appName.trim() || 'HoraWidget');
  const fontFamily = getAndroidFontFamily(config.fontId);
  const bgAndroid = hexToAndroidColor(config.bgColor, config.bgOpacity);
  const bezelAndroid = hexToAndroidColor(config.bezelColor, 100);
  const textAndroid = hexToAndroidColor(config.textColor, 100);
  const accentAndroid = hexToAndroidColor(config.accentColor, 100);
  const mutedAndroid = hexToAndroidColor(config.textColor, 78);

  const format24 = config.showSeconds ? 'H:mm:ss' : 'H:mm';
  const format12 = config.showSeconds ? 'h:mm:ss' : 'h:mm';
  const clockFormat = config.use24Hour ? format24 : format12;

  const widgetBgXml = `<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="oval">
    <solid android:color="${bgAndroid}" />
    <stroke
        android:width="4dp"
        android:color="${bezelAndroid}" />
</shape>
`;

  const widgetLayoutXml = `<?xml version="1.0" encoding="utf-8"?>
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/widget_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent">

    <!-- Left Circle: Weather Max / Min -->
    <LinearLayout
        android:id="@+id/circle_left"
        android:layout_width="116dp"
        android:layout_height="116dp"
        android:layout_gravity="center_vertical|start"
        android:layout_marginStart="6dp"
        android:background="@drawable/circle_bg"
        android:gravity="center_vertical|start"
        android:orientation="vertical"
        android:paddingStart="18dp"
        android:visibility="${config.showSideCircles ? 'visible' : 'gone'}">

        <TextView
            android:id="@+id/txt_temp_max"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="--° ▲"
            android:textColor="${textAndroid}"
            android:textSize="13sp" />

        <TextView
            android:id="@+id/txt_temp_min"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="4dp"
            android:text="--° ▼"
            android:textColor="${mutedAndroid}"
            android:textSize="13sp" />
    </LinearLayout>

    <!-- Right Circle: Real Battery Level -->
    <LinearLayout
        android:id="@+id/circle_right"
        android:layout_width="116dp"
        android:layout_height="116dp"
        android:layout_gravity="center_vertical|end"
        android:layout_marginEnd="6dp"
        android:background="@drawable/circle_bg"
        android:gravity="center_vertical|end"
        android:orientation="vertical"
        android:paddingEnd="22dp"
        android:visibility="${config.showSideCircles ? 'visible' : 'gone'}">

        <TextView
            android:id="@+id/txt_battery_label"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="BAT"
            android:textColor="${mutedAndroid}"
            android:textSize="10sp" />

        <TextView
            android:id="@+id/txt_battery_pct"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="2dp"
            android:text="--%"
            android:textColor="${textAndroid}"
            android:textSize="14sp" />
    </LinearLayout>

    <!-- Center Primary Circle: Clock, Weather & Glowing Progress Arc -->
    <FrameLayout
        android:id="@+id/circle_center"
        android:layout_width="160dp"
        android:layout_height="160dp"
        android:layout_gravity="center"
        android:background="@drawable/circle_bg">

        <ImageView
            android:id="@+id/img_battery_arc"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:contentDescription="Indicador circular de bateria" />

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:gravity="center"
            android:orientation="vertical"
            android:padding="12dp">${
              config.showWeather
                ? `

            <TextView
                android:id="@+id/txt_city_temp"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:ellipsize="end"
                android:maxLines="1"
                android:text="${escapeXml(config.city.name)} | --°"
                android:textColor="${mutedAndroid}"
                android:textSize="11sp" />`
                : ''
            }

            <TextClock
                android:id="@+id/widget_time"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="2dp"
                android:fontFamily="${fontFamily}"
                android:format12Hour="${clockFormat}"
                android:format24Hour="${clockFormat}"
                android:includeFontPadding="false"
                android:textColor="${textAndroid}"
                android:textSize="42sp" />${
                  config.showDate
                    ? `

            <TextClock
                android:id="@+id/widget_date"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="4dp"
                android:fontFamily="sans-serif"
                android:format12Hour="EEE d MMM"
                android:format24Hour="EEE d MMM"
                android:textAllCaps="true"
                android:textColor="${mutedAndroid}"
                android:textSize="11sp" />`
                    : ''
                }

        </LinearLayout>
    </FrameLayout>

</FrameLayout>
`;

  const widgetInfoXml = `<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:description="@string/widget_description"
    android:initialLayout="@layout/widget_digital_clock"
    android:minWidth="270dp"
    android:minHeight="160dp"
    android:resizeMode="horizontal|vertical"
    android:targetCellWidth="4"
    android:targetCellHeight="2"
    android:updatePeriodMillis="1800000"
    android:widgetCategory="home_screen" />
`;

  const providerKt = `package ${packageName}

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.BatteryManager
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class ClockWidgetProvider : AppWidgetProvider() {

    companion object {
        private const val PREFS = "horawidget_prefs"
        private const val DEFAULT_CITY = "${config.city.name.replace(/"/g, '')}"
        private const val DEFAULT_LAT = ${config.city.latitude}
        private const val DEFAULT_LON = ${config.city.longitude}
        private const val USE_FAHRENHEIT = ${config.tempUnit === 'F'}
        private const val RING_COLOR = "${accentAndroid}"
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateAll(context, appWidgetManager, appWidgetIds)
        fetchWeatherAsync(context)
    }

    private fun updateAll(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray
    ) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val battery = readBatteryPercent(context)
        val city = prefs.getString("city", DEFAULT_CITY) ?: DEFAULT_CITY
        val temp = prefs.getString("temp", "--°") ?: "--°"
        val max = prefs.getString("max", "--°") ?: "--°"
        val min = prefs.getString("min", "--°") ?: "--°"

        val arcBitmap = drawProgressArc(battery)

        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_digital_clock)
            views.setImageViewBitmap(R.id.img_battery_arc, arcBitmap)
            views.setTextViewText(R.id.txt_battery_pct, "$battery%")
            views.setTextViewText(R.id.txt_temp_max, "$max ▲")
            views.setTextViewText(R.id.txt_temp_min, "$min ▼")${
              config.showWeather
                ? `
            views.setTextViewText(R.id.txt_city_temp, "$city | $temp")`
                : ''
            }

            val intent = Intent(context, MainActivity::class.java)
            val pending = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            manager.updateAppWidget(id, views)
        }
    }

    private fun readBatteryPercent(context: Context): Int {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val status = context.registerReceiver(null, filter) ?: return 50
        val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else 50
    }

    private fun drawProgressArc(percent: Int): Bitmap {
        val size = 360
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val stroke = 7f
        val pad = 18f
        val rect = RectF(pad, pad, size - pad, size - pad)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = Color.argb(46, 255, 255, 255)
            strokeCap = Paint.Cap.ROUND
        }
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke + 2f
            color = Color.parseColor(RING_COLOR)
            strokeCap = Paint.Cap.ROUND
        }

        val startAngle = 112.5f
        val maxSweep = 315f
        canvas.drawArc(rect, startAngle, maxSweep, false, trackPaint)
        val sweep = maxSweep * (percent.coerceIn(0, 100) / 100f)
        canvas.drawArc(rect, startAngle, sweep, false, arcPaint)
        return bmp
    }

    private fun fetchWeatherAsync(context: Context) {
        thread {
            try {
                val urlStr =
                    "https://api.open-meteo.com/v1/forecast?latitude=$DEFAULT_LAT&longitude=$DEFAULT_LON" +
                        "&current=temperature_2m&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
                val conn = URL(urlStr).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(body)
                val currentC = json.getJSONObject("current").getDouble("temperature_2m")
                val daily = json.getJSONObject("daily")
                val maxC = daily.getJSONArray("temperature_2m_max").getDouble(0)
                val minC = daily.getJSONArray("temperature_2m_min").getDouble(0)

                fun fmt(c: Double): String {
                    val v = if (USE_FAHRENHEIT) c * 9.0 / 5.0 + 32.0 else c
                    return "\${v.roundToInt()}°"
                }

                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString("city", DEFAULT_CITY)
                    .putString("temp", fmt(currentC))
                    .putString("max", fmt(maxC))
                    .putString("min", fmt(minC))
                    .apply()

                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, ClockWidgetProvider::class.java)
                )
                updateAll(context, manager, ids)
            } catch (_: Exception) {
                // Keep cached weather on network error.
            }
        }
    }
}
`;

  const mainActivityKt = `package ${packageName}

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val pinButton = findViewById<Button>(R.id.btn_add_widget)
        pinButton.setOnClickListener {
            // Trigger immediate weather & battery refresh
            val updateIntent = Intent(this, ClockWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                val manager = AppWidgetManager.getInstance(this@MainActivity)
                val ids = manager.getAppWidgetIds(
                    ComponentName(this@MainActivity, ClockWidgetProvider::class.java)
                )
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            sendBroadcast(updateIntent)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = getSystemService(AppWidgetManager::class.java)
                val provider = ComponentName(this, ClockWidgetProvider::class.java)
                if (manager != null && manager.isRequestPinAppWidgetSupported) {
                    manager.requestPinAppWidget(provider, null, null)
                } else {
                    Toast.makeText(
                        this,
                        "Segure o dedo na tela inicial e adicione o widget ${config.appName}.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
}
`;

  const manifestXml = `<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />

    <application
        android:allowBackup="true"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.HoraWidget">

        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <receiver
            android:name=".ClockWidgetProvider"
            android:exported="true"
            android:label="@string/app_name">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data
                android:name="android.appwidget.provider"
                android:resource="@xml/clock_widget_info" />
        </receiver>

    </application>

</manifest>
`;

  const githubWorkflowYml = `name: Gerar APK Android

on:
  workflow_dispatch:
  push:
    branches: [ main, master ]

jobs:
  build-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Baixar codigo
        uses: actions/checkout@v4

      - name: Configurar Java 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Preparar Android SDK 34
        run: |
          SDK_ROOT="\${ANDROID_HOME:-/usr/local/lib/android/sdk}"
          echo "sdk.dir=\$SDK_ROOT" > local.properties
          SDKMANAGER="\$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager"
          if [ -x "\$SDKMANAGER" ]; then
            yes | "\$SDKMANAGER" --licenses > /dev/null 2>&1 || true
            "\$SDKMANAGER" "platform-tools" "platforms;android-34" "build-tools;34.0.0"
          fi

      - name: Instalar Gradle 8.7
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.7'
          validate-wrappers: false

      - name: Compilar APK Debug
        run: gradle assembleDebug --no-daemon --stacktrace

      - name: Enviar APK para Download
        uses: actions/upload-artifact@v4
        with:
          name: ${appName.replace(/[^a-zA-Z0-9_-]/g, '') || 'HoraWidget'}-APK
          path: app/build/outputs/apk/debug/app-debug.apk
          if-no-files-found: error
`;

  const readmeMd = `# ${config.appName || 'HoraWidget'} — Widget Circular com Clima e Bateria (Android)

Projeto Android nativo em **Kotlin + AppWidgetProvider + Canvas + TextClock** com o visual dos três círculos sobrepostos:
- **Esquerda:** temperatura máxima e mínima ao vivo via Open-Meteo (${config.city.name}).
- **Centro:** ícone/temperatura da cidade, relógio digital com \`TextClock\`, data e **arco circular de bateria** desenhado em Canvas.
- **Direita:** porcentagem real da bateria do celular Android.

## Como gerar seu arquivo .APK

### Opção 1: Pelo GitHub (sem instalar Android Studio)
1. Crie um repositório gratuito no [GitHub](https://github.com/new).
2. Envie todos os arquivos deste ZIP (incluindo a pasta \`.github/\`).
3. Abra a aba **Actions** e aguarde o fluxo **Gerar APK Android** finalizar.
4. Baixe o arquivo **app-debug.apk** em **Artifacts** e instale no seu celular Android.

### Opção 2: Pelo Android Studio
1. Abra o Android Studio e escolha **Open** → selecione esta pasta descompactada.
2. Clique em **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
3. Transfira o arquivo \`app-debug.apk\` para o celular e instale.
`;

  return {
    packageName,
    widgetLayoutXml,
    widgetBgXml,
    widgetInfoXml,
    providerKt,
    mainActivityKt,
    manifestXml,
    githubWorkflowYml,
    readmeMd,
  };
}

export async function downloadAndroidProjectZip(config: WidgetConfig): Promise<string> {
  const zip = new JSZip();
  const files = generateAndroidFiles(config);
  const pkgPath = files.packageName.replace(/\./g, '/');
  const appName = escapeXml(config.appName.trim() || 'HoraWidget');

  const rootSettings = `pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "${config.appName.replace(/"/g, '') || 'HoraWidget'}"
include(":app")
`;

  const rootBuild = `plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}
`;

  const gradleProps = `org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
`;

  const appBuild = `plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "${files.packageName}"
    compileSdk = 34

    defaultConfig {
        applicationId = "${files.packageName}"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
}
`;

  const activityMainXml = `<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="#0D1015"
    android:gravity="center"
    android:orientation="vertical"
    android:padding="24dp">

    <TextView
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="@string/app_name"
        android:textColor="#F8FAFC"
        android:textSize="26sp"
        android:textStyle="bold" />

    <TextView
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:layout_marginTop="8dp"
        android:gravity="center"
        android:text="@string/widget_description"
        android:textColor="#94A3B8"
        android:textSize="14sp" />

    <FrameLayout
        android:layout_width="match_parent"
        android:layout_height="180dp"
        android:layout_marginTop="28dp"
        android:layout_marginBottom="28dp">
        <include layout="@layout/widget_digital_clock" />
    </FrameLayout>

    <Button
        android:id="@+id/btn_add_widget"
        android:layout_width="match_parent"
        android:layout_height="52dp"
        android:backgroundTint="#5AC8FA"
        android:text="Adicionar widget na tela"
        android:textAllCaps="false"
        android:textColor="#0D1015"
        android:textStyle="bold" />

</LinearLayout>
`;

  const stringsXml = `<resources>
    <string name="app_name">${appName}</string>
    <string name="widget_description">Widget circular de relógio digital com clima e bateria real.</string>
</resources>
`;

  const themesXml = `<resources>
    <style name="Theme.HoraWidget" parent="Theme.MaterialComponents.DayNight.NoActionBar">
        <item name="android:statusBarColor">#0D1015</item>
        <item name="android:navigationBarColor">#0D1015</item>
    </style>
</resources>
`;

  zip.file('settings.gradle.kts', rootSettings);
  zip.file('build.gradle.kts', rootBuild);
  zip.file('gradle.properties', gradleProps);
  zip.file('LEIA-ME.md', files.readmeMd);
  zip.file('.github/workflows/build-apk.yml', files.githubWorkflowYml);

  zip.file('app/build.gradle.kts', appBuild);
  zip.file('app/src/main/AndroidManifest.xml', files.manifestXml);
  zip.file(`app/src/main/java/${pkgPath}/ClockWidgetProvider.kt`, files.providerKt);
  zip.file(`app/src/main/java/${pkgPath}/MainActivity.kt`, files.mainActivityKt);
  zip.file('app/src/main/res/layout/widget_digital_clock.xml', files.widgetLayoutXml);
  zip.file('app/src/main/res/layout/activity_main.xml', activityMainXml);
  zip.file('app/src/main/res/drawable/circle_bg.xml', files.widgetBgXml);
  zip.file('app/src/main/res/xml/clock_widget_info.xml', files.widgetInfoXml);
  zip.file('app/src/main/res/values/strings.xml', stringsXml);
  zip.file('app/src/main/res/values/themes.xml', themesXml);

  const blob = await zip.generateAsync({ type: 'blob' });
  const fileName = `${(config.appName || 'HoraWidget').replace(/[^a-zA-Z0-9_-]/g, '')}-Android.zip`;
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  window.setTimeout(() => URL.revokeObjectURL(url), 1500);
  return fileName;
}
