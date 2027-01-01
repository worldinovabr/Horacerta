import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { TripleCircleWidget } from './TripleCircleWidget';
import { DEFAULT_CONFIG } from '../data/presets';
import { useBattery } from '../hooks/useBattery';
import { useNow } from '../hooks/useNow';
import { useWeather } from '../hooks/useWeather';
import { WeatherData, WidgetConfig } from '../types/widget';
import {
  getNativeDeviceInfo,
  getNativeSettingsPatch,
  isNativeAndroidApp,
  mapNativeJsonToConfigPatch,
} from '../utils/androidBridge';

const STORAGE_KEY = 'horawidget_command_v4';

interface NativeWeatherCache {
  weatherCode?: number;
  currentTempC?: number;
  maxC?: number;
  minC?: number;
  windSpeedKmh?: number;
  rainProbability?: number;
}

declare global {
  interface Window {
    __horaWidgetApplyOverlayConfig?: (jsonStr: string) => void;
    __horaWidgetRefreshDevice?: () => void;
  }
}

function loadFloatingConfig(): WidgetConfig {
  try {
    const raw = localStorage.getItem(STORAGE_KEY) || localStorage.getItem('horawidget_command_v3');
    const localParsed = raw ? (JSON.parse(raw) as Partial<WidgetConfig>) : {};
    const nativePatch = isNativeAndroidApp() ? getNativeSettingsPatch() : null;
    const merged: WidgetConfig = {
      ...DEFAULT_CONFIG,
      ...localParsed,
      ...(nativePatch
        ? Object.fromEntries(Object.entries(nativePatch).filter(([, v]) => v !== undefined))
        : {}),
    };
    return {
      ...merged,
      city: merged.city?.latitude !== undefined ? merged.city : DEFAULT_CONFIG.city,
    };
  } catch {
    return DEFAULT_CONFIG;
  }
}

function parseNumericTemp(val?: string | number | null): number | undefined {
  if (typeof val === 'number' && Number.isFinite(val)) return val;
  if (typeof val === 'string') {
    const n = Number.parseFloat(val.replace(/[^\d.-]/g, ''));
    if (Number.isFinite(n)) return n;
  }
  return undefined;
}

export function FloatingWidgetApp() {
  const inNativeApk = isNativeAndroidApp();
  const now = useNow();
  const [config, setConfig] = useState<WidgetConfig>(loadFloatingConfig);
  const [nativeBattery, setNativeBattery] = useState(() =>
    inNativeApk ? getNativeDeviceInfo() : null
  );
  const [nativeWeatherFallback, setNativeWeatherFallback] = useState<NativeWeatherCache | null>(null);
  const [fitScale, setFitScale] = useState(0.88);

  const stageRef = useRef<HTMLDivElement | null>(null);
  const contentRef = useRef<HTMLDivElement | null>(null);

  const webBattery = useBattery(config.previewBattery);
  const batteryLevel = nativeBattery ? nativeBattery.batteryPercent : webBattery.level;
  const batteryCharging = nativeBattery ? nativeBattery.isCharging : webBattery.charging;

  const { weather } = useWeather(config.city);

  const effectiveWeather: WeatherData | null =
    weather ??
    (nativeWeatherFallback && typeof nativeWeatherFallback.currentTempC === 'number'
      ? {
          cityName: config.city.name,
          temp: nativeWeatherFallback.currentTempC,
          maxTemp: nativeWeatherFallback.maxC ?? nativeWeatherFallback.currentTempC,
          minTemp: nativeWeatherFallback.minC ?? nativeWeatherFallback.currentTempC,
          weatherCode: nativeWeatherFallback.weatherCode ?? 2,
          isDay: true,
          windSpeedKmh: nativeWeatherFallback.windSpeedKmh,
          rainProbability: nativeWeatherFallback.rainProbability,
          updatedAt: Date.now(),
        }
      : null);

  // Apply transparent background class to root HTML/body
  useEffect(() => {
    document.documentElement.classList.add('floating-mode');
    return () => {
      document.documentElement.classList.remove('floating-mode');
    };
  }, []);

  const applyJsonPayload = useCallback((jsonStr: string) => {
    try {
      const parsed = JSON.parse(jsonStr) as Record<string, unknown>;
      const patch = mapNativeJsonToConfigPatch(parsed);
      if (patch) {
        const cleanPatch = Object.fromEntries(
          Object.entries(patch).filter(([, v]) => v !== undefined)
        );
        setConfig((prev) => ({
          ...prev,
          ...cleanPatch,
          city: (cleanPatch.city as WidgetConfig['city'] | undefined) ?? prev.city,
        }));
      }
      const curC = parseNumericTemp(parsed.currentTempC as number | string | null | undefined);
      const maxC = parseNumericTemp(parsed.maxText as number | string | null | undefined);
      const minC = parseNumericTemp(parsed.minText as number | string | null | undefined);
      const code =
        typeof parsed.weatherCode === 'number' && Number.isFinite(parsed.weatherCode)
          ? parsed.weatherCode
          : undefined;
      const wind =
        typeof parsed.windSpeedKmh === 'number' && Number.isFinite(parsed.windSpeedKmh)
          ? parsed.windSpeedKmh
          : undefined;
      const rain =
        typeof parsed.rainProbability === 'number' && Number.isFinite(parsed.rainProbability)
          ? parsed.rainProbability
          : undefined;
      if (curC !== undefined || code !== undefined || wind !== undefined || rain !== undefined) {
        setNativeWeatherFallback((prev) => ({
          weatherCode: code ?? prev?.weatherCode,
          currentTempC: curC ?? prev?.currentTempC,
          maxC: maxC ?? prev?.maxC,
          minC: minC ?? prev?.minC,
          windSpeedKmh: wind ?? prev?.windSpeedKmh,
          rainProbability: rain ?? prev?.rainProbability,
        }));
      }
    } catch {
      // Ignore malformed overlay config updates.
    }
  }, []);

  // Expose live update hooks for Android FloatingWidgetService
  useEffect(() => {
    window.__horaWidgetApplyOverlayConfig = applyJsonPayload;
    window.__horaWidgetRefreshDevice = () => {
      const info = getNativeDeviceInfo();
      if (info) setNativeBattery(info);
    };

    const onStorage = (e: StorageEvent) => {
      if (e.key === STORAGE_KEY && e.newValue) {
        try {
          const parsed = JSON.parse(e.newValue) as Partial<WidgetConfig>;
          setConfig((prev) => ({ ...prev, ...parsed }));
        } catch {
          // Ignore invalid JSON.
        }
      }
    };
    window.addEventListener('storage', onStorage);

    return () => {
      delete window.__horaWidgetApplyOverlayConfig;
      delete window.__horaWidgetRefreshDevice;
      window.removeEventListener('storage', onStorage);
    };
  }, [applyJsonPayload]);

  // Periodically refresh real Android battery info
  useEffect(() => {
    if (!inNativeApk) return;
    const refresh = () => {
      const info = getNativeDeviceInfo();
      if (info) setNativeBattery(info);
    };
    refresh();
    const id = window.setInterval(refresh, 5000);
    return () => window.clearInterval(id);
  }, [inNativeApk]);

  // Auto-scale the widget to fit cleanly inside the transparent floating window with zero clipping
  const recalcScale = useCallback(() => {
    const stage = stageRef.current;
    const content = contentRef.current;
    if (!stage || !content) return;
    const sw = Math.max(80, stage.clientWidth - 10);
    const sh = Math.max(80, stage.clientHeight - 10);
    const cw = Math.max(1, content.offsetWidth);
    const ch = Math.max(1, content.offsetHeight);
    const next = Math.min(sw / cw, sh / ch);
    if (Number.isFinite(next) && next > 0.15) {
      setFitScale((prev) => (Math.abs(prev - next) > 0.008 ? next : prev));
    }
  }, []);

  useLayoutEffect(() => {
    recalcScale();
  }, [
    recalcScale,
    config.styleMode,
    config.clockPosition,
    config.cityPosition,
    config.showSideCircles,
    config.clockScale,
    config.iconScale,
    config.cityFontScale,
    config.sideSpread,
    config.widgetSize,
    config.showWeather,
    config.showDate,
  ]);

  useEffect(() => {
    const stage = stageRef.current;
    const content = contentRef.current;
    if (!stage || !content) return;
    const ro = new ResizeObserver(() => {
      recalcScale();
    });
    ro.observe(stage);
    ro.observe(content);
    return () => ro.disconnect();
  }, [recalcScale]);

  return (
    <div
      ref={stageRef}
      className="fixed inset-0 flex h-dvh w-screen items-center justify-center overflow-hidden bg-transparent select-none"
    >
      <div
        ref={contentRef}
        className="flex items-center justify-center origin-center bg-transparent"
        style={{
          transform: `translate3d(0, 0, 0) scale(${fitScale})`,
        }}
      >
        <TripleCircleWidget
          config={config}
          now={now}
          weather={effectiveWeather}
          batteryLevel={batteryLevel}
          batteryCharging={batteryCharging}
          scale={1}
          interactive={false}
        />
      </div>
    </div>
  );
}
