export type FontId = 'outfit' | 'mono' | 'antonio' | 'fraunces';
export type WidgetStyleMode = 'triple' | 'compact';
export type RingMetric = 'battery' | 'seconds' | 'day';
export type TempUnit = 'C' | 'F';
export type ActiveTab = 'studio' | 'presets' | 'export';

export interface SavedCity {
  name: string;
  country?: string;
  latitude: number;
  longitude: number;
}

export interface WeatherData {
  cityName: string;
  temp: number;
  maxTemp: number;
  minTemp: number;
  weatherCode: number;
  isDay: boolean;
  updatedAt: number;
}

export interface WidgetConfig {
  appName: string;
  packageName: string;
  styleMode: WidgetStyleMode;
  fontId: FontId;
  use24Hour: boolean;
  showSeconds: boolean;
  showDate: boolean;
  showWeather: boolean;
  showSideCircles: boolean;
  blinkColon: boolean;
  thinDigits: boolean;
  ringMetric: RingMetric;
  tempUnit: TempUnit;
  textColor: string;
  accentColor: string; // Outer progress arc color (#5AC8FA cyan by default)
  bgColor: string; // Inner circle dial fill
  bezelColor: string; // Thick outer ring frame
  bgOpacity: number; // 40 to 100
  clockScale: number; // 85 to 115 (%)
  previewBattery: number; // Used only when browser does not expose Battery API
  city: SavedCity;
}

export interface WidgetPreset {
  id: string;
  name: string;
  description: string;
  wallpaperId: string;
  config: Partial<WidgetConfig>;
}

export interface WallpaperOption {
  id: string;
  name: string;
  src?: string;
  cssBg: string;
  isLight: boolean;
}
