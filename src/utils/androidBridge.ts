import { WeatherData, WidgetConfig } from '../types/widget';

interface NativeHoraWidgetBridge {
  getSettingsJson: () => string;
  getDeviceInfoJson: () => string;
  syncSettings: (json: string) => void;
  applyAndClose: () => void;
  applyWallpaper?: (wallpaperId: string) => void;
  isConfigureMode: () => boolean;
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

export function getNativeSettingsPatch(): Partial<WidgetConfig> | null {
  try {
    const raw = window.HoraWidgetBridge?.getSettingsJson();
    if (!raw) return null;
    const p = JSON.parse(raw) as {
      styleMode?: WidgetConfig['styleMode'];
      fillHex?: string;
      bezelHex?: string;
      bezelWidthDp?: number;
      textHex?: string;
      accentHex?: string;
      opacityPercent?: number;
      clockScalePercent?: number;
      cityFontScalePercent?: number;
      iconScalePercent?: number;
      sideSpread?: number;
      cityPosition?: 'inside' | 'below';
      clockPosition?: 'inside' | 'above';
      widgetSize?: 'small' | 'medium' | 'large';
      weatherEffectMode?: 'auto' | 'sun' | 'rain';
      previewChargingAnim?: boolean;
      animRing?: boolean;
      animIcons3d?: boolean;
      animWeatherFx?: boolean;
      animCharging3d?: boolean;
      ringMode?: 'minute' | 'battery' | 'day';
      showDayWithSeconds?: boolean;
      fontId?: 'outfit' | 'mono' | 'antonio' | 'fraunces';
      thinDigits?: boolean;
      showSeconds?: boolean;
      showSides?: boolean;
      showWeather?: boolean;
      showDate?: boolean;
      showIcons3d?: boolean;
      use24Hour?: boolean;
      useFahrenheit?: boolean;
      cityName?: string;
      latitude?: number;
      longitude?: number;
    };
    return {
      styleMode: p.styleMode,
      bgColor: p.fillHex,
      bezelColor: p.bezelHex,
      bezelWidth: typeof p.bezelWidthDp === 'number' ? p.bezelWidthDp : undefined,
      textColor: p.textHex,
      accentColor: p.accentHex,
      bgOpacity: typeof p.opacityPercent === 'number' ? p.opacityPercent : undefined,
      clockScale: typeof p.clockScalePercent === 'number' ? p.clockScalePercent : undefined,
      cityFontScale: typeof p.cityFontScalePercent === 'number' ? p.cityFontScalePercent : undefined,
      iconScale: typeof p.iconScalePercent === 'number' ? p.iconScalePercent : undefined,
      sideSpread: typeof p.sideSpread === 'number' ? p.sideSpread : undefined,
      cityPosition: p.cityPosition === 'below' ? 'below' : p.cityPosition === 'inside' ? 'inside' : undefined,
      clockPosition: p.clockPosition === 'above' ? 'above' : p.clockPosition === 'inside' ? 'inside' : undefined,
      widgetSize: p.widgetSize,
      weatherEffectMode: p.weatherEffectMode,
      previewChargingAnim: typeof p.previewChargingAnim === 'boolean' ? p.previewChargingAnim : undefined,
      animRing: typeof p.animRing === 'boolean' ? p.animRing : undefined,
      animIcons3d: typeof p.animIcons3d === 'boolean' ? p.animIcons3d : undefined,
      animWeatherFx: typeof p.animWeatherFx === 'boolean' ? p.animWeatherFx : undefined,
      animCharging3d: typeof p.animCharging3d === 'boolean' ? p.animCharging3d : undefined,
      ringMetric: p.ringMode === 'minute' ? 'seconds' : p.ringMode === 'day' ? 'day' : p.ringMode === 'battery' ? 'battery' : undefined,
      showDayWithSeconds: typeof p.showDayWithSeconds === 'boolean' ? p.showDayWithSeconds : undefined,
      fontId: p.fontId,
      thinDigits: typeof p.thinDigits === 'boolean' ? p.thinDigits : undefined,
      showSeconds: typeof p.showSeconds === 'boolean' ? p.showSeconds : undefined,
      showSideCircles: typeof p.showSides === 'boolean' ? p.showSides : undefined,
      showWeather: typeof p.showWeather === 'boolean' ? p.showWeather : undefined,
      showDate: typeof p.showDate === 'boolean' ? p.showDate : undefined,
      showIcons3d: typeof p.showIcons3d === 'boolean' ? p.showIcons3d : undefined,
      use24Hour: typeof p.use24Hour === 'boolean' ? p.use24Hour : undefined,
      tempUnit: typeof p.useFahrenheit === 'boolean' ? (p.useFahrenheit ? 'F' : 'C') : undefined,
      city:
        p.cityName && typeof p.latitude === 'number' && typeof p.longitude === 'number'
          ? { name: p.cityName, latitude: p.latitude, longitude: p.longitude }
          : undefined,
    };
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
