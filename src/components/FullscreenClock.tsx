import React, { useEffect, useState } from 'react';
import { Lock, Sun, Unlock, X } from 'lucide-react';
import { WALLPAPERS } from '../data/presets';
import { WeatherData, WidgetConfig } from '../types/widget';
import { TripleCircleWidget } from './TripleCircleWidget';

interface FullscreenClockProps {
  config: WidgetConfig;
  now: Date;
  weather: WeatherData | null;
  batteryLevel: number;
  batteryCharging: boolean;
  wallpaperId: string;
  onToggleSides: () => void;
  onOpenLocation: () => void;
  onCyclePalette: () => void;
  onRefreshWeather: () => void;
  onClose: () => void;
}

export const FullscreenClock: React.FC<FullscreenClockProps> = ({
  config,
  now,
  weather,
  batteryLevel,
  batteryCharging,
  wallpaperId,
  onToggleSides,
  onOpenLocation,
  onCyclePalette,
  onRefreshWeather,
  onClose,
}) => {
  const activeWallpaper = WALLPAPERS.find((w) => w.id === wallpaperId) ?? WALLPAPERS[3];
  const [showHud, setShowHud] = useState(true);
  const [brightness, setBrightness] = useState(100);
  const [wakeLockActive, setWakeLockActive] = useState(false);
  const [viewportScale, setViewportScale] = useState(1);
  const [wakeLockSupported] = useState(
    () => typeof navigator !== 'undefined' && 'wakeLock' in navigator
  );

  // Subtle pixel drift for OLED burn-in protection
  const driftX = (now.getMinutes() % 5) - 2;
  const driftY = (now.getMinutes() % 3) - 1;

  useEffect(() => {
    const updateScale = () => {
      const vw = window.innerWidth;
      const vh = window.innerHeight;
      const fitW = (vw - 32) / 330;
      const fitH = (vh - 140) / 204;
      setViewportScale(Math.max(0.85, Math.min(2.1, Math.min(fitW, fitH))));
    };
    updateScale();
    window.addEventListener('resize', updateScale);
    return () => window.removeEventListener('resize', updateScale);
  }, []);

  useEffect(() => {
    const handleKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [onClose]);

  useEffect(() => {
    if (!wakeLockActive || !wakeLockSupported) return;
    let sentinel: { release: () => Promise<void> } | null = null;
    let cancelled = false;

    const acquire = async () => {
      try {
        const wl = (
          navigator as unknown as {
            wakeLock: {
              request: (type: string) => Promise<{ release: () => Promise<void> }>;
            };
          }
        ).wakeLock;
        const lock = await wl.request('screen');
        if (cancelled) {
          await lock.release();
        } else {
          sentinel = lock;
        }
      } catch {
        setWakeLockActive(false);
      }
    };

    acquire();

    return () => {
      cancelled = true;
      if (sentinel) {
        sentinel.release().catch(() => {});
      }
    };
  }, [wakeLockActive, wakeLockSupported]);

  return (
    <div
      className="fixed inset-0 z-50 flex flex-col items-center justify-center bg-[#000000] select-none overflow-hidden"
      style={{ background: activeWallpaper.cssBg }}
      onClick={() => setShowHud((prev) => !prev)}
    >
      {activeWallpaper.src && (
        <img
          src={activeWallpaper.src}
          alt=""
          referrerPolicy="no-referrer"
          className="pointer-events-none absolute inset-0 h-full w-full object-cover"
        />
      )}
      <div
        className="pointer-events-none absolute inset-0 bg-black transition-opacity duration-200"
        style={{ opacity: (100 - brightness) / 100 }}
      />

      <div
        className="relative z-10 transition-transform duration-1000"
        style={{ transform: `translate(${driftX * 3}px, ${driftY * 3}px)` }}
        onClick={(e) => e.stopPropagation()}
      >
        <TripleCircleWidget
          config={config}
          now={now}
          weather={weather}
          batteryLevel={batteryLevel}
          batteryCharging={batteryCharging}
          scale={viewportScale}
          interactive
          onToggleSides={onToggleSides}
          onOpenLocation={onOpenLocation}
          onCyclePalette={onCyclePalette}
          onRefreshWeather={onRefreshWeather}
        />
      </div>

      <div
        className={`fixed inset-x-0 bottom-0 z-20 flex flex-wrap items-center justify-between gap-4 bg-gradient-to-t from-black/90 via-black/70 to-transparent px-6 pt-10 pb-safe transition-opacity duration-200 ${
          showHud ? 'opacity-100' : 'opacity-0 pointer-events-none'
        }`}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center gap-3 min-w-[180px] max-w-[260px] flex-1">
          <Sun className="h-4 w-4 shrink-0 text-slate-400" />
          <input
            type="range"
            min={20}
            max={100}
            value={brightness}
            aria-label="Brilho da tela do relógio"
            onChange={(e) => setBrightness(Number(e.target.value))}
            className="studio-range"
          />
          <span className="w-10 text-right font-mono text-xs tabular-nums text-slate-400">
            {brightness}%
          </span>
        </div>

        <div className="flex items-center gap-2.5">
          {wakeLockSupported && (
            <button
              type="button"
              onClick={() => setWakeLockActive((prev) => !prev)}
              className={`inline-flex min-h-[42px] items-center gap-2 rounded-lg border px-3.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                wakeLockActive
                  ? 'border-sky-400 bg-sky-400/15 text-sky-300'
                  : 'border-white/15 bg-white/5 text-slate-200 hover:bg-white/10'
              }`}
            >
              {wakeLockActive ? (
                <Lock className="h-3.5 w-3.5" />
              ) : (
                <Unlock className="h-3.5 w-3.5" />
              )}
              {wakeLockActive ? 'Tela sempre ativa' : 'Manter tela acesa'}
            </button>
          )}

          <button
            type="button"
            onClick={onClose}
            className="inline-flex min-h-[42px] items-center gap-1.5 rounded-lg bg-white/10 px-4 text-xs font-medium text-white hover:bg-white/20 transition-colors whitespace-nowrap shrink-0"
          >
            <X className="h-4 w-4" />
            Sair
          </button>
        </div>
      </div>

      {showHud && (
        <p className="fixed top-6 left-1/2 -translate-x-1/2 z-20 text-xs text-slate-500 pointer-events-none">
          Toque fora do widget para ocultar os controles
        </p>
      )}
    </div>
  );
};
