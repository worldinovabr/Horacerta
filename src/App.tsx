import { useEffect, useState } from 'react';
import { Download, LayoutGrid, SlidersHorizontal, WifiOff } from 'lucide-react';
import { ControlPanel } from './components/ControlPanel';
import { ExportApkView } from './components/ExportApkView';
import { FullscreenClock } from './components/FullscreenClock';
import { Icon3D } from './components/Icon3D';
import { LocationModal } from './components/LocationModal';
import { PhonePreview } from './components/PhonePreview';
import { PresetsView } from './components/PresetsView';
import { PWAInstallButton } from './components/PWAInstallButton';
import { DEFAULT_CONFIG, DIAL_SWATCHES } from './data/presets';
import { useBattery } from './hooks/useBattery';
import { useNow } from './hooks/useNow';
import { useOnlineStatus } from './hooks/useOnlineStatus';
import { useWeather } from './hooks/useWeather';
import { ActiveTab, SavedCity, WidgetConfig, WidgetPreset } from './types/widget';

const STORAGE_KEY = 'horawidget_command_v3';
const WALLPAPER_KEY = 'horawidget_wallpaper_v3';

function loadConfig(): WidgetConfig {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return DEFAULT_CONFIG;
    const parsed = JSON.parse(raw) as Partial<WidgetConfig>;
    return {
      ...DEFAULT_CONFIG,
      ...parsed,
      city: parsed.city?.latitude !== undefined ? parsed.city : DEFAULT_CONFIG.city,
    };
  } catch {
    return DEFAULT_CONFIG;
  }
}

function loadWallpaper(): string {
  try {
    return localStorage.getItem(WALLPAPER_KEY) || 'travertine';
  } catch {
    return 'travertine';
  }
}

export default function App() {
  const now = useNow();
  const isOnline = useOnlineStatus();
  const [config, setConfig] = useState<WidgetConfig>(loadConfig);
  const [wallpaperId, setWallpaperId] = useState<string>(loadWallpaper);
  const [activeTab, setActiveTab] = useState<ActiveTab>('studio');
  const [fullscreen, setFullscreen] = useState(false);
  const [locationOpen, setLocationOpen] = useState(false);

  const battery = useBattery(config.previewBattery);
  const { weather, loading: weatherLoading, refresh: refreshWeather } = useWeather(
    config.city
  );

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(config));
    } catch {
      // Ignore storage quota errors.
    }
  }, [config]);

  useEffect(() => {
    try {
      localStorage.setItem(WALLPAPER_KEY, wallpaperId);
    } catch {
      // Ignore storage errors.
    }
  }, [wallpaperId]);

  const handleUpdateConfig = (patch: Partial<WidgetConfig>) => {
    setConfig((prev) => ({ ...prev, ...patch }));
  };

  const handleApplyPreset = (preset: WidgetPreset) => {
    setConfig((prev) => ({ ...prev, ...preset.config }));
    setWallpaperId(preset.wallpaperId);
    setActiveTab('studio');
  };

  const handleToggleSides = () => {
    setConfig((prev) => ({ ...prev, showSideCircles: !prev.showSideCircles }));
  };

  const handleCyclePalette = () => {
    setConfig((prev) => {
      const idx = DIAL_SWATCHES.findIndex(
        (s) => s.bgColor.toLowerCase() === prev.bgColor.toLowerCase()
      );
      const next = DIAL_SWATCHES[(idx + 1) % DIAL_SWATCHES.length];
      return {
        ...prev,
        bgColor: next.bgColor,
        bezelColor: next.bezelColor,
        textColor: next.textColor,
      };
    });
  };

  const handleSelectCity = (city: SavedCity) => {
    setConfig((prev) => ({ ...prev, city }));
  };

  const handleReset = () => {
    setConfig(DEFAULT_CONFIG);
    setWallpaperId('travertine');
  };

  const navItems: { id: ActiveTab; label: string; Icon: React.FC<{ className?: string }> }[] = [
    { id: 'studio', label: 'Estúdio', Icon: SlidersHorizontal },
    { id: 'presets', label: 'Estilos', Icon: LayoutGrid },
    { id: 'export', label: 'Baixar APK', Icon: Download },
  ];

  return (
    <div className="min-h-dvh bg-[#0D1015] text-[#F1F5F9]">
      {/* Top Bar Contract: 3 zones separated by gap-8 */}
      <header className="sticky top-0 z-30 border-b border-[#1E2430] bg-[#0D1015]/90 backdrop-blur-md">
        <div className="mx-auto flex h-14 max-w-6xl items-center justify-between gap-8 px-4 sm:px-6 lg:h-16">
          {/* Zone 1: Brand wordmark */}
          <button
            type="button"
            onClick={() => setActiveTab('studio')}
            className="font-display text-lg font-bold tracking-tight text-white whitespace-nowrap shrink-0 rounded-md"
          >
            HoraWidget
          </button>

          {/* Zone 2: Clean single-line nav links (desktop) */}
          <nav className="hidden md:flex items-center gap-7 text-sm font-medium">
            {navItems.map((item) => {
              const active = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setActiveTab(item.id)}
                  className={`relative py-1 transition-colors whitespace-nowrap shrink-0 rounded-sm ${
                    active ? 'text-white' : 'text-slate-400 hover:text-slate-100'
                  }`}
                >
                  {item.label}
                  {active && (
                    <span className="absolute inset-x-0 -bottom-[19px] h-0.5 bg-sky-400" />
                  )}
                </button>
              );
            })}
          </nav>

          {/* Zone 3: 1 primary action */}
          <div className="flex items-center shrink-0">
            <PWAInstallButton compact />
          </div>
        </div>
      </header>

      {/* Main Content */}
      <main className="mx-auto max-w-6xl px-4 pt-8 pb-28 sm:px-6 md:pb-16 lg:pt-10">
        {activeTab === 'studio' && (
          <div className="space-y-10">
            <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
              <div className="flex items-start gap-4">
                <Icon3D name="clock" size={52} animate className="mt-1 hidden sm:inline-flex" />
                <div>
                  <h1 className="font-display text-3xl font-semibold tracking-tight text-white sm:text-4xl [text-wrap:balance]">
                    Relógio circular com clima e bateria
                  </h1>
                  <p className="mt-2 max-w-xl text-sm leading-relaxed text-slate-400 sm:text-base">
                    Três mostradores interativos com ícones 3D animados, anel preenchido por minuto, temperatura ao vivo e leitura real da bateria.
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setActiveTab('export')}
                className="inline-flex min-h-[44px] w-fit items-center gap-2 rounded-lg border border-[#2A3342] bg-[#141922] px-4 text-sm font-medium text-slate-100 hover:border-sky-400/70 transition-colors whitespace-nowrap shrink-0"
              >
                <Download className="h-4 w-4 text-sky-400" />
                Gerar projeto APK
              </button>
            </div>

            <div className="grid grid-cols-1 gap-10 lg:grid-cols-12 lg:items-start">
              <div className="lg:col-span-5 lg:sticky lg:top-24">
                <PhonePreview
                  config={config}
                  now={now}
                  weather={weather}
                  batteryLevel={battery.level}
                  batteryCharging={battery.charging}
                  wallpaperId={wallpaperId}
                  onChangeWallpaper={setWallpaperId}
                  onToggleSides={handleToggleSides}
                  onOpenLocation={() => setLocationOpen(true)}
                  onCyclePalette={handleCyclePalette}
                  onRefreshWeather={refreshWeather}
                  onOpenFullscreen={() => setFullscreen(true)}
                />
              </div>

              <div className="lg:col-span-7">
                <ControlPanel
                  config={config}
                  batterySupported={battery.supported}
                  weatherLoading={weatherLoading}
                  onChange={handleUpdateConfig}
                  onOpenLocation={() => setLocationOpen(true)}
                  onRefreshWeather={refreshWeather}
                  onReset={handleReset}
                />
              </div>
            </div>
          </div>
        )}

        {activeTab === 'presets' && (
          <PresetsView
            currentConfig={config}
            now={now}
            weather={weather}
            batteryLevel={battery.level}
            batteryCharging={battery.charging}
            onApplyPreset={handleApplyPreset}
          />
        )}

        {activeTab === 'export' && (
          <ExportApkView
            config={config}
            onChange={handleUpdateConfig}
            onOpenFullscreen={() => setFullscreen(true)}
          />
        )}
      </main>

      {!isOnline && (
        <div className="fixed bottom-20 md:bottom-5 left-4 z-40 flex items-center gap-2 rounded-lg border border-sky-400/40 bg-[#181D26] px-3.5 py-2 text-xs font-medium text-sky-300 shadow-lg">
          <WifiOff className="h-3.5 w-3.5 shrink-0" />
          <span>Sem internet — usando último clima salvo</span>
        </div>
      )}

      {/* Mobile Bottom Tab Bar */}
      <nav
        aria-label="Navegação principal"
        className="fixed bottom-0 inset-x-0 z-30 grid grid-cols-3 border-t border-[#1E2430] bg-[#0D1015]/95 backdrop-blur-md md:hidden pb-safe"
      >
        {navItems.map(({ id, label, Icon }) => {
          const active = activeTab === id;
          return (
            <button
              key={id}
              type="button"
              onClick={() => setActiveTab(id)}
              className={`flex min-h-[54px] flex-col items-center justify-center gap-1 transition-colors ${
                active ? 'text-sky-400' : 'text-slate-400'
              }`}
            >
              <Icon className="h-5 w-5" />
              <span className="text-[11px] font-medium whitespace-nowrap">
                {label}
              </span>
            </button>
          );
        })}
      </nav>

      {fullscreen && (
        <FullscreenClock
          config={config}
          now={now}
          weather={weather}
          batteryLevel={battery.level}
          batteryCharging={battery.charging}
          onToggleSides={handleToggleSides}
          onOpenLocation={() => setLocationOpen(true)}
          onCyclePalette={handleCyclePalette}
          onRefreshWeather={refreshWeather}
          onClose={() => setFullscreen(false)}
        />
      )}

      {locationOpen && (
        <LocationModal
          currentCity={config.city}
          onSelectCity={handleSelectCity}
          onClose={() => setLocationOpen(false)}
        />
      )}
    </div>
  );
}
