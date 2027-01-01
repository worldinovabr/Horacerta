export type FontId = 'outfit' | 'mono' | 'antonio' | 'fraunces';
export type WidgetStyleMode =
  | 'triple'
  | 'compact'
  | 'gauges'
  | 'matrix'
  | 'waves'
  | 'radar'
  | 'mesh'
  | 'candles'
  | 'radarpro'
  | 'radarglow';
export type RingMetric = 'battery' | 'seconds' | 'day';
export type TempUnit = 'C' | 'F';
export type WidgetSize = 'small' | 'medium' | 'large' | 'xlarge' | 'auto';
export type WeatherEffectMode = 'auto' | 'sun' | 'rain' | 'storm';
export type CityPosition = 'inside' | 'below';
export type ClockPosition = 'inside' | 'above';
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
  windSpeedKmh?: number;
  rainProbability?: number;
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
  showIcons3d: boolean;
  blinkColon: boolean;
  thinDigits: boolean;
  ringMetric: RingMetric;
  showDayWithSeconds: boolean; // Show 24h day progress bar together with seconds ring
  tempUnit: TempUnit;
  widgetSize: WidgetSize;
  weatherEffectMode: WeatherEffectMode;
  previewChargingAnim: boolean;
  animRing: boolean;
  radarSpeed: number; // 25 to 600 (%, 100 = 60s real clock seconds)
  animIcons3d: boolean;
  animWeatherFx: boolean;
  animCharging3d: boolean;
  textColor: string;
  accentColor: string; // Outer progress arc color (#5AC8FA cyan by default)
  bgColor: string; // Inner circle dial fill
  bezelColor: string; // Outer ring frame
  bezelWidth: number; // 0 to 7 dp
  bgOpacity: number; // 0 to 100
  clockScale: number; // 75 to 200 (%) inside, up to 240 (%) above
  cityFontScale: number; // 80 to 220 (%)
  iconScale: number; // 60 to 160 (%)
  sideSpread: number; // 0 to 48 px separation between side circles and center circle
  cityPosition: CityPosition; // 'inside' top of center circle or 'below' outside after date
  clockPosition: ClockPosition; // 'inside' center circle or 'above' outside on top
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
