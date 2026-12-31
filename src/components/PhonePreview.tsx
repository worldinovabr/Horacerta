import React, { useState } from 'react';
import {
  BatteryCharging,
  Camera,
  Image as ImageIcon,
  Mail,
  Maximize2,
  MessageSquare,
  Phone,
  Search,
  Settings,
  Signal,
  Wifi,
} from 'lucide-react';
import { WALLPAPERS } from '../data/presets';
import { WeatherData, WidgetConfig } from '../types/widget';
import { TripleCircleWidget } from './TripleCircleWidget';

interface PhonePreviewProps {
  config: WidgetConfig;
  now: Date;
  weather: WeatherData | null;
  batteryLevel: number;
  batteryCharging: boolean;
  wallpaperId: string;
  isNativeApk?: boolean;
  onChangeWallpaper: (id: string) => void;
  onApplyWallpaper?: () => void;
  onToggleSides: () => void;
  onOpenLocation: () => void;
  onCyclePalette: () => void;
  onRefreshWeather: () => void;
  onOpenFullscreen: () => void;
}

export const PhonePreview: React.FC<PhonePreviewProps> = ({
  config,
  now,
  weather,
  batteryLevel,
  batteryCharging,
  wallpaperId,
  isNativeApk = false,
  onChangeWallpaper,
  onApplyWallpaper,
  onToggleSides,
  onOpenLocation,
  onCyclePalette,
  onRefreshWeather,
  onOpenFullscreen,
}) => {
  const [imgFailed, setImgFailed] = useState<Record<string, boolean>>({});
  const activeWallpaper = WALLPAPERS.find((w) => w.id === wallpaperId) ?? WALLPAPERS[0];
  const isLightWall = activeWallpaper.isLight;
  const statusTextColor = isLightWall ? 'text-slate-900' : 'text-white';
  const showImage = activeWallpaper.src && !imgFailed[activeWallpaper.id];

  const statusTime = `${now.getHours().toString().padStart(2, '0')}:${now
    .getMinutes()
    .toString()
    .padStart(2, '0')}`;

  return (
    <div className="flex flex-col items-center">
      {/* Realistic Android Phone Frame */}
      <div className="relative w-full max-w-[338px] rounded-[42px] border-[7px] border-[#1E2430] bg-[#0B0E13] shadow-[0_28px_70px_-20px_rgba(0,0,0,0.8)] overflow-hidden aspect-[9/19]">
        {/* Wallpaper Background */}
        <div
          className="absolute inset-0 transition-opacity duration-300"
          style={{ background: activeWallpaper.cssBg }}
        >
          {showImage && (
            <img
              src={activeWallpaper.src}
              alt={`Papel de parede ${activeWallpaper.name}`}
              referrerPolicy="no-referrer"
              onError={() =>
                setImgFailed((prev) => ({ ...prev, [activeWallpaper.id]: true }))
              }
              className="h-full w-full object-cover"
            />
          )}
          <div
            className={`absolute inset-x-0 top-0 h-16 ${
              isLightWall
                ? 'bg-gradient-to-b from-white/45 to-transparent'
                : 'bg-gradient-to-b from-black/45 to-transparent'
            }`}
          />
        </div>

        {/* Camera Punch-hole */}
        <div className="absolute top-3 left-1/2 -translate-x-1/2 z-30 h-3.5 w-3.5 rounded-full bg-[#07090D] ring-1 ring-white/10" />

        {/* Screen Content */}
        <div className="relative z-10 flex h-full flex-col justify-between px-3 pt-3 pb-4">
          {/* Android Status Bar */}
          <div
            className={`flex items-center justify-between px-2 text-[11px] font-semibold tabular-nums ${statusTextColor}`}
          >
            <span>{statusTime}</span>
            <div className="flex items-center gap-1.5 opacity-90">
              <Signal className="h-3 w-3" />
              <Wifi className="h-3 w-3" />
              <BatteryCharging className="h-3.5 w-3.5" />
            </div>
          </div>

          {/* Centered Triple-Circle Widget */}
          <div className="flex flex-1 flex-col items-center justify-start pt-10">
            <TripleCircleWidget
              config={config}
              now={now}
              weather={weather}
              batteryLevel={batteryLevel}
              batteryCharging={batteryCharging}
              scale={0.9}
              interactive
              onToggleSides={onToggleSides}
              onOpenLocation={onOpenLocation}
              onCyclePalette={onCyclePalette}
              onRefreshWeather={onRefreshWeather}
            />

            <p
              className={`mt-3 text-[10.5px] font-medium ${
                isLightWall ? 'text-slate-600' : 'text-white/60'
              }`}
            >
              Toque no pino, na paleta ou na barra inferior
            </p>

            {/* Simulated Home App Row */}
            <div className="mt-auto mb-5 grid w-full grid-cols-4 gap-3 px-2">
              {[
                { icon: Mail, label: 'Email', bg: 'bg-sky-600/90 text-white' },
                { icon: ImageIcon, label: 'Galeria', bg: 'bg-emerald-600/90 text-white' },
                { icon: Camera, label: 'Câmera', bg: 'bg-slate-700/90 text-white' },
                { icon: Settings, label: 'Ajustes', bg: 'bg-zinc-600/90 text-white' },
              ].map((app) => (
                <div key={app.label} className="flex flex-col items-center gap-1.5">
                  <div
                    className={`flex h-11 w-11 items-center justify-center rounded-[14px] shadow-sm backdrop-blur-sm ${app.bg}`}
                  >
                    <app.icon className="h-5 w-5" />
                  </div>
                  <span
                    className={`text-[10px] font-medium truncate ${
                      isLightWall ? 'text-slate-800' : 'text-white/85'
                    }`}
                  >
                    {app.label}
                  </span>
                </div>
              ))}
            </div>
          </div>

          {/* Search bar & Dock */}
          <div className="space-y-3.5 px-1">
            <div
              className={`flex items-center gap-2.5 rounded-full px-3.5 py-2 text-[11px] backdrop-blur-md ${
                isLightWall
                  ? 'bg-white/70 text-slate-700'
                  : 'bg-black/35 text-white/75'
              }`}
            >
              <Search className="h-3.5 w-3.5 shrink-0" />
              <span className="truncate">Pesquisar no celular</span>
            </div>

            <div
              className={`flex items-center justify-around rounded-[22px] px-3 py-2.5 backdrop-blur-md ${
                isLightWall ? 'bg-white/60' : 'bg-black/30'
              }`}
            >
              <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-emerald-500 text-white">
                <Phone className="h-5 w-5" />
              </div>
              <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-blue-500 text-white">
                <MessageSquare className="h-5 w-5" />
              </div>
              <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-sky-500 text-white">
                <Camera className="h-5 w-5" />
              </div>
              <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-slate-800 text-white">
                <Settings className="h-5 w-5" />
              </div>
            </div>

            <div className="flex justify-center pt-1">
              <div
                className={`h-1 w-24 rounded-full ${
                  isLightWall ? 'bg-slate-900/45' : 'bg-white/45'
                }`}
              />
            </div>
          </div>
        </div>
      </div>

      {/* Preview toolbar below phone */}
      <div className="mt-5 flex w-full max-w-[338px] flex-col gap-3">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-1 rounded-lg bg-[#161B24] p-1">
            <button
              type="button"
              onClick={onToggleSides}
              className={`min-h-[36px] rounded-md px-3 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                config.showSideCircles
                  ? 'bg-sky-400 text-[#0D1015]'
                  : 'text-slate-300 hover:text-white'
              }`}
            >
              {config.showSideCircles ? '3 círculos' : '1 círculo'}
            </button>
            <button
              type="button"
              onClick={onOpenLocation}
              className="min-h-[36px] rounded-md px-3 text-xs font-medium text-slate-300 hover:text-white transition-colors whitespace-nowrap shrink-0 truncate max-w-[115px]"
            >
              {config.city.name}
            </button>
          </div>

          <button
            type="button"
            onClick={onOpenFullscreen}
            className="inline-flex min-h-[44px] items-center gap-2 rounded-lg border border-[#262E3D] bg-[#161B24] px-3.5 text-xs font-medium text-slate-100 hover:border-slate-500 transition-colors whitespace-nowrap shrink-0"
          >
            <Maximize2 className="h-3.5 w-3.5" />
            Tela cheia
          </button>
        </div>

        {/* Wallpaper swatches */}
        <div className="space-y-2.5 border-t border-[#1F2633] pt-3">
          <div className="flex items-center justify-between gap-2">
            <span className="text-xs text-slate-400">Fundo da tela</span>
            <div className="flex items-center gap-2">
              {WALLPAPERS.map((wp) => {
                const active = wp.id === wallpaperId;
                return (
                  <button
                    key={wp.id}
                    type="button"
                    onClick={() => onChangeWallpaper(wp.id)}
                    title={wp.name}
                    aria-label={`Fundo ${wp.name}`}
                    className={`h-8 w-8 overflow-hidden rounded-full transition-transform focus-visible:outline-2 focus-visible:outline-sky-400 ${
                      active
                        ? 'ring-2 ring-sky-400 ring-offset-2 ring-offset-[#0D1015] scale-105'
                        : 'ring-1 ring-white/15 hover:scale-105'
                    }`}
                    style={{ background: wp.cssBg }}
                  >
                    {wp.src && !imgFailed[wp.id] && (
                      <img
                        src={wp.src}
                        alt=""
                        referrerPolicy="no-referrer"
                        className="h-full w-full object-cover"
                      />
                    )}
                  </button>
                );
              })}
            </div>
          </div>

          {isNativeApk && onApplyWallpaper ? (
            <button
              type="button"
              onClick={onApplyWallpaper}
              className="flex min-h-[40px] w-full items-center justify-center gap-2 rounded-lg border border-[#2A3342] bg-[#161B24] px-3 text-xs font-medium text-slate-100 hover:border-sky-400/70 transition-colors"
            >
              <ImageIcon className="h-3.5 w-3.5 text-sky-400" />
              Aplicar fundo na tela inicial do celular
            </button>
          ) : (
            <p className="text-[11px] leading-snug text-slate-500">
              Usado na prévia e em Tela cheia. No APK instalado, permite aplicar este fundo na tela inicial do celular.
            </p>
          )}
        </div>
      </div>
    </div>
  );
};
