import { WeatherData, WidgetConfig } from '../types/widget';

interface NativeHoraWidgetBridge {
  getSettingsJson: () => string;
  getDeviceInfoJson: () => string;
  syncSettings: (json: string) => void;
  applyAndClose: () => void;
  applyWallpaper?: (wallpaperId: string) => void;
  isConfigureMode: () => boolean;
  isFloatingMode?: () => boolean;
  getFloatingStateJson?: () => string;
  toggleFloatingWidget?: () => boolean;
  setFloatingLocked?: (locked: boolean) => void;
  setFloatingScale?: (percent: number) => void;
}

declare global {
  interface Window {
    HoraWidgetBridge?: NativeHoraWidgetBridge;
  }
}

export interface NativeDeviceInfo {
  batteryPercent: number;
  isCharging: boolean;
}

export interface FloatingWidgetState {
  running: boolean;
  locked: boolean;
  hasPermission: boolean;
  scalePercent: number;
}

export function isNativeAndroidApp(): boolean {
  return typeof window !== 'undefined' && Boolean(window.HoraWidgetBridge);
}

export function isNativeConfigureMode(): boolean {
  try {
    return Boolean(window.HoraWidgetBridge?.isConfigureMode());
  } catch {
    return false;
  }
}

export function getNativeDeviceInfo(): NativeDeviceInfo | null {
  try {
    const raw = window.HoraWidgetBridge?.getDeviceInfoJson();
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<NativeDeviceInfo>;
    if (typeof parsed.batteryPercent !== 'number') return null;
    return {
      batteryPercent: parsed.batteryPercent,
      isCharging: Boolean(parsed.isCharging),
    };
  } catch {
    return null;
  }
}

export function mapNativeJsonToConfigPatch(
  p: Record<string, unknown>
): Partial<WidgetConfig> | null {
  if (!p || typeof p !== 'object') return null;
  const ringMode = p.ringMode as string | undefined;
  const cityPosition = p.cityPosition as string | undefined;
  const clockPosition = p.clockPosition as string | undefined;
  const cityName = p.cityName as string | undefined;
  const latitude = p.latitude as number | undefined;
  const longitude = p.longitude as number | undefined;

  return {
    styleMode: p.styleMode as WidgetConfig['styleMode'] | undefined,
    bgColor: p.fillHex as string | undefined,
    bezelColor: p.bezelHex as string | undefined,
    bezelWidth: typeof p.bezelWidthDp === 'number' ? p.bezelWidthDp : undefined,
    textColor: p.textHex as string | undefined,
    accentColor: p.accentHex as string | undefined,
    bgOpacity: typeof p.opacityPercent === 'number' ? p.opacityPercent : undefined,
    clockScale: typeof p.clockScalePercent === 'number' ? p.clockScalePercent : undefined,
    cityFontScale: typeof p.cityFontScalePercent === 'number' ? p.cityFontScalePercent : undefined,
    iconScale: typeof p.iconScalePercent === 'number' ? p.iconScalePercent : undefined,
    sideSpread: typeof p.sideSpread === 'number' ? p.sideSpread : undefined,
    cityPosition:
      cityPosition === 'below' ? 'below' : cityPosition === 'inside' ? 'inside' : undefined,
    clockPosition:
      clockPosition === 'above' ? 'above' : clockPosition === 'inside' ? 'inside' : undefined,
    widgetSize: p.widgetSize as WidgetConfig['widgetSize'] | undefined,
    weatherEffectMode: p.weatherEffectMode as WidgetConfig['weatherEffectMode'] | undefined,
    previewChargingAnim:
      typeof p.previewChargingAnim === 'boolean' ? p.previewChargingAnim : undefined,
    animRing: typeof p.animRing === 'boolean' ? p.animRing : undefined,
    radarSpeed: typeof p.radarSpeedPercent === 'number' ? p.radarSpeedPercent : undefined,
    animIcons3d: typeof p.animIcons3d === 'boolean' ? p.animIcons3d : undefined,
    animWeatherFx: typeof p.animWeatherFx === 'boolean' ? p.animWeatherFx : undefined,
    animCharging3d: typeof p.animCharging3d === 'boolean' ? p.animCharging3d : undefined,
    ringMetric:
      ringMode === 'minute'
        ? 'seconds'
        : ringMode === 'day'
          ? 'day'
          : ringMode === 'battery'
            ? 'battery'
            : undefined,
    showDayWithSeconds:
      typeof p.showDayWithSeconds === 'boolean' ? p.showDayWithSeconds : undefined,
    fontId: p.fontId as WidgetConfig['fontId'] | undefined,
    thinDigits: typeof p.thinDigits === 'boolean' ? p.thinDigits : undefined,
    showSeconds: typeof p.showSeconds === 'boolean' ? p.showSeconds : undefined,
    showSideCircles: typeof p.showSides === 'boolean' ? p.showSides : undefined,
    showWeather: typeof p.showWeather === 'boolean' ? p.showWeather : undefined,
    showDate: typeof p.showDate === 'boolean' ? p.showDate : undefined,
    showIcons3d: typeof p.showIcons3d === 'boolean' ? p.showIcons3d : undefined,
    use24Hour: typeof p.use24Hour === 'boolean' ? p.use24Hour : undefined,
    tempUnit: typeof p.useFahrenheit === 'boolean' ? (p.useFahrenheit ? 'F' : 'C') : undefined,
    city:
      cityName && typeof latitude === 'number' && typeof longitude === 'number'
        ? { name: cityName, latitude, longitude }
        : undefined,
  };
}

export function getNativeSettingsPatch(): Partial<WidgetConfig> | null {
  try {
    const raw = window.HoraWidgetBridge?.getSettingsJson();
    if (!raw) return null;
    const p = JSON.parse(raw) as Record<string, unknown>;
    return mapNativeJsonToConfigPatch(p);
  } catch {
    return null;
  }
}

export function syncNativeSettings(config: WidgetConfig, weather?: WeatherData | null): void {
  try {
    if (!window.HoraWidgetBridge) return;
    const fmtTemp = (c?: number) => {
      if (typeof c !== 'number' || !Number.isFinite(c)) return undefined;
      const v = config.tempUnit === 'F' ? (c * 9) / 5 + 32 : c;
      return `${Math.round(v)}°`;
    };
    const payload = {
      styleMode: config.styleMode,
      fillHex: config.bgColor,
      bezelHex: config.bezelColor,
      bezelWidthDp: config.bezelWidth,
      textHex: config.textColor,
      accentHex: config.accentColor,
      opacityPercent: Math.round(config.bgOpacity),
      clockScalePercent: Math.round(config.clockScale),
      cityFontScalePercent: Math.round(config.cityFontScale),
      iconScalePercent: Math.round(config.iconScale),
      sideSpread: Math.round(config.sideSpread),
      cityPosition: config.cityPosition,
      clockPosition: config.clockPosition,
      widgetSize: config.widgetSize,
      weatherEffectMode: config.weatherEffectMode,
      previewChargingAnim: config.previewChargingAnim,
      animRing: config.animRing,
      radarSpeedPercent: Math.round(config.radarSpeed ?? 100),
      animIcons3d: config.animIcons3d,
      animWeatherFx: config.animWeatherFx,
      animCharging3d: config.animCharging3d,
      ringMode: config.ringMetric === 'seconds' ? 'minute' : config.ringMetric,
      showDayWithSeconds: config.showDayWithSeconds,
      fontId: config.fontId,
      thinDigits: config.thinDigits,
      showSeconds: config.showSeconds,
      showSides: config.showSideCircles,
      showWeather: config.showWeather,
      showDate: config.showDate,
      showIcons3d: config.showIcons3d,
      use24Hour: config.use24Hour,
      useFahrenheit: config.tempUnit === 'F',
      cityName: config.city.name,
      latitude: config.city.latitude,
      longitude: config.city.longitude,
      weatherCode: weather?.weatherCode,
      currentTempC: weather?.temp,
      tempText: fmtTemp(weather?.temp),
      maxText: fmtTemp(weather?.maxTemp),
      minText: fmtTemp(weather?.minTemp),
      windSpeedKmh: weather?.windSpeedKmh,
      rainProbability: weather?.rainProbability,
    };
    window.HoraWidgetBridge.syncSettings(JSON.stringify(payload));
  } catch {
    // Ignore bridge errors in browser previews.
  }
}

export function applyNativeWidget(): void {
  try {
    window.HoraWidgetBridge?.applyAndClose();
  } catch {
    // Ignore outside APK.
  }
}

export function applyNativeWallpaper(wallpaperId: string): boolean {
  try {
    if (!window.HoraWidgetBridge?.applyWallpaper) return false;
    window.HoraWidgetBridge.applyWallpaper(wallpaperId);
    return true;
  } catch {
    return false;
  }
}

export function supportsFloatingWidget(): boolean {
  return Boolean(window.HoraWidgetBridge?.toggleFloatingWidget);
}

export function getFloatingWidgetState(): FloatingWidgetState | null {
  try {
    const raw = window.HoraWidgetBridge?.getFloatingStateJson?.();
    if (!raw) return null;
    const p = JSON.parse(raw) as Partial<FloatingWidgetState>;
    return {
      running: Boolean(p.running),
      locked: Boolean(p.locked),
      hasPermission: Boolean(p.hasPermission),
      scalePercent: typeof p.scalePercent === 'number' ? p.scalePercent : 85,
    };
  } catch {
    return null;
  }
}

export function toggleFloatingWidget(): boolean {
  try {
    return Boolean(window.HoraWidgetBridge?.toggleFloatingWidget?.());
  } catch {
    return false;
  }
}

export function setFloatingWidgetLocked(locked: boolean): void {
  try {
    window.HoraWidgetBridge?.setFloatingLocked?.(locked);
  } catch {
    // Ignore outside APK.
  }
}

export function setFloatingWidgetScale(percent: number): void {
  try {
    window.HoraWidgetBridge?.setFloatingScale?.(Math.round(percent));
  } catch {
    // Ignore outside APK.
  }
}
