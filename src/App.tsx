import { Component, ErrorInfo, ReactNode, useEffect, useState } from 'react';
import { Check, Download, LayoutGrid, SlidersHorizontal, WifiOff } from 'lucide-react';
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
import {
  FloatingWidgetState,
  applyNativeWallpaper,
  applyNativeWidget,
  getFloatingWidgetState,
  getNativeDeviceInfo,
  getNativeSettingsPatch,
  isNativeAndroidApp,
  isNativeConfigureMode,
  mapNativeJsonToConfigPatch,
  setFloatingWidgetLocked,
  setFloatingWidgetScale,
  supportsFloatingWidget,
  syncNativeSettings,
  toggleFloatingWidget,
} from './utils/androidBridge';

const STORAGE_KEY = 'horawidget_command_v4';
const WALLPAPER_KEY = 'horawidget_wallpaper_v4';

function clampNum(val: unknown, fallback: number, min: number, max: number): number {
  return typeof val === 'number' && Number.isFinite(val)
    ? Math.max(min, Math.min(max, val))
    : fallback;
}

function loadConfig(): WidgetConfig {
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
      bgOpacity: clampNum(merged.bgOpacity, DEFAULT_CONFIG.bgOpacity, 0, 100),
      bezelWidth: clampNum(merged.bezelWidth, DEFAULT_CONFIG.bezelWidth, 0, 12),
      clockScale: clampNum(merged.clockScale, DEFAULT_CONFIG.clockScale, 60, 300),
      cityFontScale: clampNum(merged.cityFontScale, DEFAULT_CONFIG.cityFontScale, 75, 260),
      iconScale: clampNum(merged.iconScale, DEFAULT_CONFIG.iconScale, 60, 220),
      sideSpread: clampNum(merged.sideSpread, DEFAULT_CONFIG.sideSpread, 0, 48),
      radarSpeed: clampNum(merged.radarSpeed, DEFAULT_CONFIG.radarSpeed, 25, 1200),
      previewBattery: clampNum(merged.previewBattery, DEFAULT_CONFIG.previewBattery, 0, 100),
      city: merged.city?.latitude !== undefined ? merged.city : DEFAULT_CONFIG.city,
    };
  } catch {
    return DEFAULT_CONFIG;
  }
}

interface ErrorBoundaryProps {
  onReset: () => void;
  children: ReactNode;
}

interface ErrorBoundaryState {
  hasError: boolean;
}

class StudioErrorBoundary extends Component<ErrorBoundaryProps, ErrorBoundaryState> {
  state: ErrorBoundaryState = { hasError: false };

  static getDerivedStateFromError(): ErrorBoundaryState {
    return { hasError: true };
  }

  componentDidCatch(_error: Error, _info: ErrorInfo) {
    // Handled via recovery fallback UI.
  }

  render() {
    if (this.state.hasError) {
      return (
        <div className="mx-auto my-12 max-w-md rounded-2xl border border-rose-500/35 bg-[#141922] p-6 text-center shadow-xl">
          <h2 className="text-base font-semibold text-white">Algo deu errado ao renderizar o modelo</h2>
          <p className="mt-2 text-xs leading-relaxed text-slate-400">
            Restaure as configurações padrão para continuar editando seu widget com segurança.
          </p>
          <button
            type="button"
            onClick={() => {
              this.props.onReset();
              this.setState({ hasError: false });
            }}
            className="mt-4 inline-flex min-h-[40px] items-center justify-center rounded-lg bg-sky-400 px-4 text-xs font-semibold text-[#0D1015] hover:bg-sky-300 transition-colors"
          >
            Restaurar padrão
          </button>
        </div>
      );
    }
    return this.props.children;
  }
}

function loadWallpaper(): string {
  try {
    return localStorage.getItem(WALLPAPER_KEY) || localStorage.getItem('horawidget_wallpaper_v3') || 'travertine';
  } catch {
    return 'travertine';
  }
}

export default function App() {
  const inNativeApk = isNativeAndroidApp();
  const configureMode = inNativeApk && isNativeConfigureMode();

  const now = useNow();
  const isOnline = useOnlineStatus();
  const [config, setConfig] = useState<WidgetConfig>(loadConfig);
  const [wallpaperId, setWallpaperId] = useState<string>(loadWallpaper);
  const [activeTab, setActiveTab] = useState<ActiveTab>('studio');
  const [fullscreen, setFullscreen] = useState(false);
  const [locationOpen, setLocationOpen] = useState(false);
  const [nativeToastMsg, setNativeToastMsg] = useState<string | null>(null);
  const [nativeBattery, setNativeBattery] = useState(() =>
    inNativeApk ? getNativeDeviceInfo() : null
  );
  const floatingSupported = inNativeApk && supportsFloatingWidget();
  const [floatingState, setFloatingState] = useState<FloatingWidgetState | null>(() =>
    floatingSupported ? getFloatingWidgetState() : null
  );

  const webBattery = useBattery(config.previewBattery);
  const batteryLevel = nativeBattery ? nativeBattery.batteryPercent : webBattery.level;
  const batteryCharging = nativeBattery ? nativeBattery.isCharging : webBattery.charging;
  const batterySupported = inNativeApk || webBattery.supported;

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

  // Periodically refresh real Android battery info and floating overlay state when inside the APK
  useEffect(() => {
    if (!inNativeApk) return;
    const id = window.setInterval(() => {
      const info = getNativeDeviceInfo();
      if (info) setNativeBattery(info);
      if (floatingSupported) {
        const fs = getFloatingWidgetState();
        if (fs) setFloatingState(fs);
      }
    }, 2000);
    return () => window.clearInterval(id);
  }, [inNativeApk, floatingSupported]);

  // Live sync every adjustment directly to the native Android home-screen widget
  useEffect(() => {
    if (!inNativeApk) return;
    const timer = window.setTimeout(() => {
      syncNativeSettings(config, weather);
    }, 180);
    return () => window.clearTimeout(timer);
  }, [inNativeApk, config, weather]);

  // Listen for native settings pushes when MainActivity resumes or receives a new intent
  useEffect(() => {
    if (!inNativeApk) return;
    const w = window as unknown as {
      __horaWidgetSyncFromNative?: (rawJson: string | Record<string, unknown>) => void;
    };
    w.__horaWidgetSyncFromNative = (rawJson) => {
      try {
        const parsed =
          typeof rawJson === 'string'
            ? (JSON.parse(rawJson) as Record<string, unknown>)
            : rawJson;
        const patch = mapNativeJsonToConfigPatch(parsed);
        if (!patch) return;
        const cleanPatch = Object.fromEntries(
          Object.entries(patch).filter(([, v]) => v !== undefined)
        ) as Partial<WidgetConfig>;
        setConfig((prev) => ({ ...prev, ...cleanPatch }));
      } catch {
        // Ignore malformed native sync payloads.
      }
    };
    return () => {
      delete w.__horaWidgetSyncFromNative;
    };
  }, [inNativeApk]);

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

  const handleApplyNative = () => {
    syncNativeSettings(config, weather);
    applyNativeWidget();
    setNativeToastMsg('Widget atualizado!');
    window.setTimeout(() => setNativeToastMsg(null), 2200);
  };

  const handleApplyWallpaper = () => {
    if (applyNativeWallpaper(wallpaperId)) {
      setNativeToastMsg('Aplicando fundo na tela inicial…');
      window.setTimeout(() => setNativeToastMsg(null), 2400);
    }
  };

  const handleToggleFloating = () => {
    syncNativeSettings(config, weather);
    toggleFloatingWidget();
    window.setTimeout(() => {
      const fs = getFloatingWidgetState();
      if (fs) setFloatingState(fs);
    }, 300);
  };

  const handleToggleFloatingLock = () => {
    if (!floatingState) return;
    const nextLocked = !floatingState.locked;
    setFloatingWidgetLocked(nextLocked);
    setFloatingState({ ...floatingState, locked: nextLocked });
  };

  const handleChangeFloatingScale = (percent: number) => {
    setFloatingWidgetScale(percent);
    setFloatingState((prev) => (prev ? { ...prev, scalePercent: percent } : prev));
  };

  const navItems: { id: ActiveTab; label: string; Icon: React.FC<{ className?: string }> }[] = inNativeApk
    ? [
        { id: 'studio', label: 'Estúdio', Icon: SlidersHorizontal },
        { id: 'presets', label: 'Estilos', Icon: LayoutGrid },
      ]
    : [
        { id: 'studio', label: 'Estúdio', Icon: SlidersHorizontal },
        { id: 'presets', label: 'Estilos', Icon: LayoutGrid },
        { id: 'export', label: 'Baixar APK', Icon: Download },
      ];

  return (
    <div className="min-h-dvh bg-[#0D1015] text-[#F1F5F9]">
      {/* Top Bar Contract: 3 zones separated by gap-8 */}
      <header className="sticky top-0 z-30 border-b border-[#1E2430] bg-[#0D1015]/90 backdrop-blur-md">
        <div className="mx-auto flex h-14 max-w-6xl items-center justify-between gap-4 px-4 sm:px-6 lg:h-16">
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

          {/* Zone 3: Primary action */}
          <div className="flex items-center shrink-0">
            {inNativeApk ? (
              <button
                type="button"
                onClick={handleApplyNative}
                className="inline-flex min-h-[38px] items-center gap-1.5 rounded-lg bg-sky-400 px-3.5 text-xs font-semibold text-[#0D1015] hover:bg-sky-300 transition-colors whitespace-nowrap shrink-0"
              >
                <Check className="h-3.5 w-3.5 stroke-[2.6]" />
                {configureMode ? 'Salvar' : 'Aplicar no widget'}
              </button>
            ) : (
              <PWAInstallButton compact />
            )}
          </div>
        </div>
      </header>

      {/* Main Content */}
      <main className="mx-auto max-w-6xl px-4 pt-6 pb-28 sm:px-6 md:pb-16 lg:pt-10">
        <StudioErrorBoundary onReset={handleReset}>
        {activeTab === 'studio' && (
          <div className="space-y-8">
            <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
              <div className="flex items-start gap-4">
                <Icon3D name="clock" size={48} animate className="mt-1 hidden sm:inline-flex" />
                <div>
                  <h1 className="font-display text-2xl font-semibold tracking-tight text-white sm:text-4xl [text-wrap:balance]">
                    Relógio circular com clima e bateria
                  </h1>
                  <p className="mt-1.5 max-w-xl text-sm leading-relaxed text-slate-400 sm:text-base">
                    {inNativeApk
                      ? 'Cada ajuste abaixo atualiza o widget na sua tela inicial em tempo real.'
                      : 'Três mostradores interativos com ícones 3D animados, anel preenchido por minuto, temperatura ao vivo e leitura real da bateria.'}
                  </p>
                </div>
              </div>
              {!inNativeApk && (
                <button
                  type="button"
                  onClick={() => setActiveTab('export')}
                  className="inline-flex min-h-[44px] w-fit items-center gap-2 rounded-lg border border-[#2A3342] bg-[#141922] px-4 text-sm font-medium text-slate-100 hover:border-sky-400/70 transition-colors whitespace-nowrap shrink-0"
                >
                  <Download className="h-4 w-4 text-sky-400" />
                  Gerar projeto APK
                </button>
              )}
            </div>

            <div className="grid grid-cols-1 gap-10 lg:grid-cols-12 lg:items-start">
              <div className="lg:col-span-5 lg:sticky lg:top-24">
                <PhonePreview
                  config={config}
                  now={now}
                  weather={weather}
                  batteryLevel={batteryLevel}
                  batteryCharging={batteryCharging}
                  wallpaperId={wallpaperId}
                  isNativeApk={inNativeApk}
                  onChangeWallpaper={setWallpaperId}
                  onApplyWallpaper={handleApplyWallpaper}
                  onToggleSides={handleToggleSides}
                  onOpenLocation={() => setLocationOpen(true)}
                  onCyclePalette={handleCyclePalette}
                  onRefreshWeather={refreshWeather}
                  onOpenFullscreen={() => setFullscreen(true)}
                  floatingSupported={floatingSupported}
                  floatingState={floatingState}
                  onToggleFloating={handleToggleFloating}
                  onToggleFloatingLock={handleToggleFloatingLock}
                  onChangeFloatingScale={handleChangeFloatingScale}
                />
              </div>

              <div className="lg:col-span-7">
                <ControlPanel
                  config={config}
                  batterySupported={batterySupported}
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
            batteryLevel={batteryLevel}
            batteryCharging={batteryCharging}
            onApplyPreset={handleApplyPreset}
          />
        )}

        {!inNativeApk && activeTab === 'export' && (
          <ExportApkView
            config={config}
            onChange={handleUpdateConfig}
            onOpenFullscreen={() => setFullscreen(true)}
          />
        )}
        </StudioErrorBoundary>
      </main>

      {nativeToastMsg && (
        <div className="fixed bottom-20 left-1/2 -translate-x-1/2 z-50 flex items-center gap-2 rounded-lg border border-sky-400/50 bg-[#141A24] px-4 py-2 text-xs font-medium text-sky-300 shadow-xl">
          <Check className="h-3.5 w-3.5" />
          <span>{nativeToastMsg}</span>
        </div>
      )}

      {!isOnline && (
        <div className="fixed bottom-20 md:bottom-5 left-4 z-40 flex items-center gap-2 rounded-lg border border-sky-400/40 bg-[#181D26] px-3.5 py-2 text-xs font-medium text-sky-300 shadow-lg">
          <WifiOff className="h-3.5 w-3.5 shrink-0" />
          <span>Sem internet — usando último clima salvo</span>
        </div>
      )}

      {/* Mobile Bottom Tab Bar */}
      <nav
        aria-label="Navegação principal"
        className={`fixed bottom-0 inset-x-0 z-30 grid ${
          inNativeApk ? 'grid-cols-3' : 'grid-cols-3'
        } border-t border-[#1E2430] bg-[#0D1015]/95 backdrop-blur-md md:hidden pb-safe`}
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
        {inNativeApk && (
          <button
            type="button"
            onClick={handleApplyNative}
            className="flex min-h-[54px] flex-col items-center justify-center gap-1 text-sky-400 font-semibold"
          >
            <Check className="h-5 w-5 stroke-[2.5]" />
            <span className="text-[11px] whitespace-nowrap">
              {configureMode ? 'Salvar' : 'Aplicar'}
            </span>
          </button>
        )}
      </nav>

      {fullscreen && (
        <FullscreenClock
          config={config}
          now={now}
          weather={weather}
          batteryLevel={batteryLevel}
          batteryCharging={batteryCharging}
          wallpaperId={wallpaperId}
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
