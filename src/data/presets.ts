import { FontId, WallpaperOption, WidgetConfig, WidgetPreset } from '../types/widget';

export const DEFAULT_CITY = {
  name: 'São Paulo',
  country: 'Brasil',
  latitude: -23.5505,
  longitude: -46.6333,
};

export const DEFAULT_CONFIG: WidgetConfig = {
  appName: 'HoraWidget',
  packageName: 'com.horawidget.command',
  styleMode: 'triple',
  fontId: 'outfit',
  use24Hour: true,
  showSeconds: false,
  showDate: true,
  showWeather: true,
  showSideCircles: true,
  blinkColon: false,
  thinDigits: true,
  ringMetric: 'battery',
  tempUnit: 'C',
  textColor: '#F8FAFC',
  accentColor: '#5AC8FA',
  bgColor: '#484B50',
  bezelColor: '#23262A',
  bgOpacity: 96,
  clockScale: 100,
  previewBattery: 43,
  city: DEFAULT_CITY,
};

export const FONT_OPTIONS: {
  id: FontId;
  label: string;
  sampleClass: string;
  androidFamily: string;
  note: string;
}[] = [
  {
    id: 'outfit',
    label: 'Outfit',
    sampleClass: 'font-clock-outfit',
    androidFamily: 'sans-serif-thin',
    note: 'Fina geométrica',
  },
  {
    id: 'mono',
    label: 'JetBrains Mono',
    sampleClass: 'font-clock-mono',
    androidFamily: 'monospace',
    note: 'Tabular precisa',
  },
  {
    id: 'antonio',
    label: 'Antonio',
    sampleClass: 'font-clock-antonio',
    androidFamily: 'sans-serif-condensed',
    note: 'Alta densidade',
  },
  {
    id: 'fraunces',
    label: 'Fraunces',
    sampleClass: 'font-clock-fraunces',
    androidFamily: 'serif',
    note: 'Editorial suave',
  },
];

export const WALLPAPERS: WallpaperOption[] = [
  {
    id: 'travertine',
    name: 'Pedra Clara',
    src: '/src/assets/images/wallpaper_travertine_light_1798682338130.jpg',
    cssBg: 'linear-gradient(160deg, #ecebe7 0%, #dedcd7 100%)',
    isLight: true,
  },
  {
    id: 'obsidian',
    name: 'Curvas Escuras',
    src: '/src/assets/images/wallpaper_obsidian_waves_1798682338107.jpg',
    cssBg: 'linear-gradient(160deg, #1b222c 0%, #0d1015 100%)',
    isLight: false,
  },
  {
    id: 'alpine',
    name: 'Crepuscular',
    src: '/src/assets/images/wallpaper_alpine_dusk_1798682339214.jpg',
    cssBg: 'linear-gradient(180deg, #334155 0%, #111827 100%)',
    isLight: false,
  },
  {
    id: 'oled',
    name: 'Preto OLED',
    cssBg: '#000000',
    isLight: false,
  },
];

export const ACCENT_SWATCHES = [
  { name: 'Ciano', hex: '#5AC8FA' },
  { name: 'Âmbar', hex: '#F59E0B' },
  { name: 'Menta', hex: '#34D399' },
  { name: 'Branco', hex: '#F8FAFC' },
  { name: 'Coral', hex: '#FB7185' },
  { name: 'Lima', hex: '#A3E635' },
];

export const DIAL_SWATCHES = [
  { name: 'Grafite Clássico', bgColor: '#484B50', bezelColor: '#23262A', textColor: '#F8FAFC' },
  { name: 'Preto Fosco', bgColor: '#1E2126', bezelColor: '#0A0C0F', textColor: '#F8FAFC' },
  { name: 'Azul Ardósia', bgColor: '#303B4A', bezelColor: '#18202B', textColor: '#F8FAFC' },
  { name: 'Verde Musgo', bgColor: '#2D3A34', bezelColor: '#161F1B', textColor: '#F1F5F9' },
  { name: 'Marfim Claro', bgColor: '#ECEBE6', bezelColor: '#C9C7BE', textColor: '#18181B' },
  { name: 'Areia Quente', bgColor: '#4F4942', bezelColor: '#2B2722', textColor: '#FAF7F2' },
];

export const WIDGET_PRESETS: WidgetPreset[] = [
  {
    id: 'classic-command',
    name: 'Clássico Ciano',
    description: 'Fiel ao visual circular original com aro ciano e fundo grafite fosco.',
    wallpaperId: 'travertine',
    config: {
      styleMode: 'triple',
      fontId: 'outfit',
      thinDigits: true,
      bgColor: '#484B50',
      bezelColor: '#23262A',
      textColor: '#F8FAFC',
      accentColor: '#5AC8FA',
      bgOpacity: 96,
      showSideCircles: true,
      showWeather: true,
      showDate: true,
      ringMetric: 'battery',
    },
  },
  {
    id: 'oled-amber',
    name: 'Preto Âmbar',
    description: 'Anel âmbar quente sobre mostradores preto fosco para uso noturno.',
    wallpaperId: 'oled',
    config: {
      styleMode: 'triple',
      fontId: 'outfit',
      thinDigits: true,
      bgColor: '#1A1C20',
      bezelColor: '#07080A',
      textColor: '#F8FAFC',
      accentColor: '#F59E0B',
      bgOpacity: 98,
      showSideCircles: true,
      showWeather: true,
      showDate: true,
      ringMetric: 'battery',
    },
  },
  {
    id: 'frosted-slate',
    name: 'Vidro Translúcido',
    description: 'Mostrador semitransparente azul ardósia com aro branco.',
    wallpaperId: 'alpine',
    config: {
      styleMode: 'triple',
      fontId: 'outfit',
      thinDigits: true,
      bgColor: '#2A3442',
      bezelColor: '#141B24',
      textColor: '#FFFFFF',
      accentColor: '#F8FAFC',
      bgOpacity: 74,
      showSideCircles: true,
      showWeather: true,
      showDate: true,
      ringMetric: 'seconds',
    },
  },
  {
    id: 'ivory-day',
    name: 'Marfim Diurno',
    description: 'Mostrador claro suave com números escuros e progresso âmbar.',
    wallpaperId: 'travertine',
    config: {
      styleMode: 'triple',
      fontId: 'outfit',
      thinDigits: false,
      bgColor: '#ECEBE6',
      bezelColor: '#C9C7BE',
      textColor: '#18181B',
      accentColor: '#D97706',
      bgOpacity: 98,
      showSideCircles: true,
      showWeather: true,
      showDate: true,
      ringMetric: 'battery',
    },
  },
  {
    id: 'mint-mono',
    name: 'Menta Técnico',
    description: 'Números monoespaçados e arco menta marcando os segundos.',
    wallpaperId: 'obsidian',
    config: {
      styleMode: 'triple',
      fontId: 'mono',
      thinDigits: true,
      bgColor: '#24302B',
      bezelColor: '#101714',
      textColor: '#ECFEFF',
      accentColor: '#34D399',
      bgOpacity: 94,
      showSideCircles: true,
      showWeather: true,
      showDate: true,
      ringMetric: 'seconds',
    },
  },
  {
    id: 'solo-ring',
    name: 'Círculo Único',
    description: 'Apenas o mostrador central compacto sem os círculos laterais.',
    wallpaperId: 'travertine',
    config: {
      styleMode: 'triple',
      fontId: 'outfit',
      thinDigits: true,
      bgColor: '#484B50',
      bezelColor: '#23262A',
      textColor: '#F8FAFC',
      accentColor: '#5AC8FA',
      bgOpacity: 96,
      showSideCircles: false,
      showWeather: true,
      showDate: true,
      ringMetric: 'battery',
    },
  },
];

export function getFontClass(fontId: FontId): string {
  return FONT_OPTIONS.find((f) => f.id === fontId)?.sampleClass ?? 'font-clock-outfit';
}

export function getAndroidFontFamily(fontId: FontId): string {
  return FONT_OPTIONS.find((f) => f.id === fontId)?.androidFamily ?? 'sans-serif-thin';
}
