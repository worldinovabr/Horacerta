import React from 'react';
import { MapPin, Palette, Zap } from 'lucide-react';
import { getFontClass } from '../data/presets';
import { formatTemp } from '../hooks/useWeather';
import { WeatherData, WidgetConfig } from '../types/widget';
import { getRelativeLuminance, hexToRgb, hexToRgba } from '../utils/color';
import { WeatherIcon } from './WeatherIcon';

interface TripleCircleWidgetProps {
  config: WidgetConfig;
  now: Date;
  weather: WeatherData | null;
  batteryLevel: number;
  batteryCharging: boolean;
  scale?: number; // Visual scale factor for preview / card / fullscreen
  interactive?: boolean;
  onToggleSides?: () => void;
  onOpenLocation?: () => void;
  onCyclePalette?: () => void;
  onRefreshWeather?: () => void;
}

const WEEKDAYS_SHORT_PT = ['DOM', 'SEG', 'TER', 'QUA', 'QUI', 'SEX', 'SÁB'];
const MONTHS_SHORT_PT = [
  'JAN',
  'FEV',
  'MAR',
  'ABR',
  'MAI',
  'JUN',
  'JUL',
  'AGO',
  'SET',
  'OUT',
  'NOV',
  'DEZ',
];

function lightenOrDarken(hex: string, amount: number): string {
  const { r, g, b } = hexToRgb(hex);
  const clamp = (v: number) => Math.max(0, Math.min(255, Math.round(v)));
  return `rgb(${clamp(r + amount)}, ${clamp(g + amount)}, ${clamp(b + amount)})`;
}

export const TripleCircleWidget: React.FC<TripleCircleWidgetProps> = ({
  config,
  now,
  weather,
  batteryLevel,
  batteryCharging,
  scale = 1,
  interactive = true,
  onToggleSides,
  onOpenLocation,
  onCyclePalette,
  onRefreshWeather,
}) => {
  const rawHours = now.getHours();
  const displayHours = config.use24Hour
    ? rawHours.toString()
    : (rawHours % 12 || 12).toString();
  const minutes = now.getMinutes().toString().padStart(2, '0');
  const seconds = now.getSeconds().toString().padStart(2, '0');
  const colonVisible = !config.blinkColon || now.getMilliseconds() < 500;

  const weekdayShort = WEEKDAYS_SHORT_PT[now.getDay()];
  const dayNum = now.getDate().toString();
  const monthShort = MONTHS_SHORT_PT[now.getMonth()];

  // Compute progress arc fraction (0..1)
  const dayMinutes = now.getHours() * 60 + now.getMinutes();
  const progress =
    config.ringMetric === 'seconds'
      ? (now.getSeconds() + now.getMilliseconds() / 1000) / 60
      : config.ringMetric === 'day'
        ? dayMinutes / 1440
        : Math.max(0, Math.min(100, batteryLevel)) / 100;

  // Exact base pixel dimensions (matches the attached proportions closely)
  // Center diameter = 196, Side diameter = 140, overlapping symmetrically
  const baseW = 330;
  const baseH = 204;

  const r = 90;
  const circumference = 2 * Math.PI * r;
  // Sweep starts around bottom-left (just beside the bottom cap) up clockwise to ~316° max
  const usableSweep = 0.875; // 315 degrees usable track
  const arcLength = circumference * usableSweep * Math.max(0.02, progress);
  const trackLength = circumference * usableSweep;

  const isLightDial = getRelativeLuminance(config.bgColor) > 0.55;
  const innerRim = isLightDial ? 'rgba(0, 0, 0, 0.12)' : 'rgba(255, 255, 255, 0.18)';
  const capBg = isLightDial
    ? hexToRgba(lightenOrDarken(config.bgColor, -24), Math.min(100, config.bgOpacity + 4))
    : 'rgba(62, 65, 70, 0.72)';
  const dialHighlight = lightenOrDarken(config.bgColor, isLightDial ? 8 : 22);
  const dialDeep = lightenOrDarken(config.bgColor, isLightDial ? -12 : -18);
  const dialGradient = `radial-gradient(circle at 50% 24%, ${hexToRgba(
    dialHighlight,
    config.bgOpacity
  )} 0%, ${hexToRgba(config.bgColor, config.bgOpacity)} 56%, ${hexToRgba(
    dialDeep,
    config.bgOpacity
  )} 100%)`;

  const fontClass = getFontClass(config.fontId);
  const digitWeightClass = config.thinDigits ? 'font-extralight' : 'font-normal';
  const tempText = weather ? formatTemp(weather.temp, config.tempUnit) : '--°';
  const maxText = weather ? formatTemp(weather.maxTemp, config.tempUnit) : '--°';
  const minText = weather ? formatTemp(weather.minTemp, config.tempUnit) : '--°';
  const cityLabel = weather?.cityName || config.city.name;

  // Battery inner fill height (0..100%)
  const clampedBatt = Math.max(0, Math.min(100, batteryLevel));

  return (
    <div
      className="relative flex items-center justify-center select-none"
      style={{
        width: `${Math.round(baseW * scale)}px`,
        height: `${Math.round(baseH * scale)}px`,
      }}
    >
      <div
        className="relative origin-center"
        style={{
          width: `${baseW}px`,
          height: `${baseH}px`,
          transform: `scale(${scale})`,
        }}
      >
        {/* LEFT CIRCLE: Weather Min / Max + Location pin */}
        <div
          className={`absolute top-1/2 left-[6px] -translate-y-1/2 z-10 h-[142px] w-[142px] overflow-hidden rounded-full transition-all duration-300 ease-out ${
            config.showSideCircles
              ? 'opacity-100 translate-x-0 scale-100'
              : 'opacity-0 translate-x-14 scale-75 pointer-events-none'
          }`}
          style={{
            background: dialGradient,
            border: `5px solid ${config.bezelColor}`,
            boxShadow: '0 10px 26px rgba(0, 0, 0, 0.34)',
            color: config.textColor,
            backdropFilter: config.bgOpacity < 95 ? 'blur(14px)' : undefined,
          }}
        >
          {/* Thin inner highlight ring */}
          <div
            className="pointer-events-none absolute inset-[2px] rounded-full"
            style={{ border: `1px solid ${innerRim}` }}
          />

          {/* Min / Max temps shifted cleanly to visible left half */}
          <div className="relative z-10 flex h-full flex-col justify-between pt-[36px]">
            <div className="flex flex-col items-start pl-[24px] gap-1.5 text-[15px] leading-none tabular-nums">
              <div className="flex items-center gap-2 font-light">
                <span className="w-[26px] text-right">{maxText}</span>
                <svg
                  className="h-2 w-2.5 shrink-0"
                  viewBox="0 0 10 8"
                  fill="currentColor"
                  aria-label="Máxima"
                >
                  <path d="M5 0L10 8H0L5 0Z" />
                </svg>
              </div>
              <div className="flex items-center gap-2 font-light opacity-90">
                <span className="w-[26px] text-right">{minText}</span>
                <svg
                  className="h-2 w-2.5 shrink-0"
                  viewBox="0 0 10 8"
                  fill="currentColor"
                  aria-label="Mínima"
                >
                  <path d="M5 8L0 0H10L5 8Z" />
                </svg>
              </div>
            </div>

            {/* Bottom Location Band */}
            <button
              type="button"
              disabled={!interactive}
              onClick={onOpenLocation}
              aria-label="Trocar cidade do clima"
              title="Trocar cidade"
              className={`flex h-[38px] w-full items-center justify-center pr-[12px] pb-1 transition-colors ${
                interactive ? 'hover:bg-black/15 cursor-pointer' : 'cursor-default'
              }`}
              style={{
                backgroundColor: isLightDial
                  ? 'rgba(0,0,0,0.08)'
                  : 'rgba(20, 22, 26, 0.28)',
              }}
            >
              <MapPin className="h-[15px] w-[15px] opacity-80" fill="currentColor" strokeWidth={1.6} />
            </button>
          </div>
        </div>

        {/* RIGHT CIRCLE: Battery Level + Palette Switcher */}
        <div
          className={`absolute top-1/2 right-[6px] -translate-y-1/2 z-10 h-[142px] w-[142px] overflow-hidden rounded-full transition-all duration-300 ease-out ${
            config.showSideCircles
              ? 'opacity-100 translate-x-0 scale-100'
              : 'opacity-0 -translate-x-14 scale-75 pointer-events-none'
          }`}
          style={{
            background: dialGradient,
            border: `5px solid ${config.bezelColor}`,
            boxShadow: '0 10px 26px rgba(0, 0, 0, 0.34)',
            color: config.textColor,
            backdropFilter: config.bgOpacity < 95 ? 'blur(14px)' : undefined,
          }}
        >
          {/* Thin inner highlight ring */}
          <div
            className="pointer-events-none absolute inset-[2px] rounded-full"
            style={{ border: `1px solid ${innerRim}` }}
          />

          <div className="relative z-10 flex h-full flex-col justify-between pt-[34px]">
            {/* Battery Icon & Percentage shifted to visible right half */}
            <div className="flex flex-col items-end pr-[26px] gap-1.5">
              <div className="flex flex-col items-center gap-1.5">
                {/* Crisp vertical battery icon with real level fill */}
                <div className="relative flex flex-col items-center" aria-label={`Bateria ${clampedBatt}%`}>
                  <div
                    className="h-[2.5px] w-[6px] rounded-t-[1px] opacity-80"
                    style={{ backgroundColor: config.textColor }}
                  />
                  <div
                    className="relative flex h-[18px] w-[11px] flex-col justify-end overflow-hidden rounded-[2px] p-[1.5px]"
                    style={{ border: `1.2px solid ${hexToRgba(config.textColor, 0.65)}` }}
                  >
                    <div
                      className="w-full rounded-[0.5px] transition-all duration-300"
                      style={{
                        height: `${clampedBatt}%`,
                        backgroundColor:
                          clampedBatt <= 15 && !batteryCharging
                            ? '#FB7185'
                            : batteryCharging
                              ? config.accentColor
                              : hexToRgba(config.textColor, 0.88),
                      }}
                    />
                    {batteryCharging && (
                      <Zap
                        className="absolute inset-0 m-auto h-3 w-3 text-[#0D1015] drop-shadow"
                        fill="currentColor"
                        strokeWidth={1.5}
                      />
                    )}
                  </div>
                </div>

                <span className="text-[15px] font-light leading-none tabular-nums">
                  {clampedBatt}%
                </span>
              </div>
            </div>

            {/* Bottom Palette Band */}
            <button
              type="button"
              disabled={!interactive}
              onClick={onCyclePalette}
              aria-label="Trocar cor do mostrador"
              title="Trocar cor do mostrador"
              className={`flex h-[38px] w-full items-center justify-center pl-[12px] pb-1 transition-colors ${
                interactive ? 'hover:bg-black/15 cursor-pointer' : 'cursor-default'
              }`}
              style={{
                backgroundColor: isLightDial
                  ? 'rgba(0,0,0,0.08)'
                  : 'rgba(20, 22, 26, 0.28)',
              }}
            >
              <Palette className="h-[15px] w-[15px] opacity-80" strokeWidth={1.8} />
            </button>
          </div>
        </div>

        {/* CENTER PRIMARY CIRCLE */}
        <div
          className="absolute top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 z-20 h-[196px] w-[196px] overflow-hidden rounded-full"
          style={{
            background: dialGradient,
            border: `5.5px solid ${config.bezelColor}`,
            boxShadow: '0 14px 36px rgba(0, 0, 0, 0.42)',
            color: config.textColor,
            backdropFilter: config.bgOpacity < 95 ? 'blur(16px)' : undefined,
          }}
        >
          {/* SVG Outer Progress Ring (Battery / Seconds / Day) */}
          <svg
            className="pointer-events-none absolute inset-0 h-full w-full"
            viewBox="0 0 196 196"
            aria-hidden="true"
          >
            {/* Subtle track circle */}
            <circle
              cx="98"
              cy="98"
              r={r}
              fill="none"
              stroke={innerRim}
              strokeWidth="2.5"
              strokeDasharray={`${trackLength} ${circumference}`}
              strokeLinecap="round"
              transform="rotate(112.5 98 98)"
            />
            {/* Glowing cyan/accent progress arc */}
            <circle
              cx="98"
              cy="98"
              r={r}
              fill="none"
              stroke={config.accentColor}
              strokeWidth="3.2"
              strokeDasharray={`${arcLength} ${circumference}`}
              strokeLinecap="round"
              transform="rotate(112.5 98 98)"
              style={{
                transition:
                  config.ringMetric === 'seconds'
                    ? 'stroke-dasharray 300ms linear'
                    : 'stroke-dasharray 500ms cubic-bezier(0.16, 1, 0.3, 1)',
              }}
            />
          </svg>

          {/* Inner Content */}
          <div className="relative z-10 flex h-full flex-col items-center justify-between pt-[18px]">
            {/* Weather Icon & Location | Temp */}
            {config.showWeather ? (
              <button
                type="button"
                disabled={!interactive}
                onClick={onRefreshWeather}
                title="Atualizar clima"
                className={`flex flex-col items-center gap-0.5 px-3 transition-opacity ${
                  interactive ? 'hover:opacity-100 cursor-pointer' : 'cursor-default'
                }`}
              >
                <WeatherIcon
                  code={weather?.weatherCode ?? 2}
                  isDay={weather?.isDay ?? true}
                  className="h-[26px] w-[26px] opacity-90"
                />
                <span className="max-w-[138px] truncate text-[11px] font-normal tracking-tight opacity-90">
                  {cityLabel} | {tempText}
                </span>
              </button>
            ) : (
              <div className="h-[28px]" />
            )}

            {/* Main Digital Clock */}
            <div
              className={`${fontClass} ${digitWeightClass} flex items-baseline justify-center leading-none tracking-[-0.02em] tabular-nums -mt-1`}
              style={{
                fontSize: `${Math.round(
                  (config.showSeconds ? 40 : 54) * (config.clockScale / 100)
                )}px`,
              }}
            >
              <span>{displayHours}</span>
              <span
                className="mx-[0.03em] transition-opacity duration-150"
                style={{ opacity: colonVisible ? 0.92 : 0.2 }}
              >
                :
              </span>
              <span>{minutes}</span>
              {config.showSeconds && (
                <span className="ml-[0.08em] opacity-75" style={{ fontSize: '0.45em' }}>
                  {seconds}
                </span>
              )}
            </div>

            {/* Date Row: SAT 1 APR */}
            <div className="flex flex-col items-center w-full">
              {config.showDate && (
                <div className="flex items-baseline gap-1.5 text-[10px] tracking-[0.06em] opacity-85 mb-2">
                  <span>{weekdayShort}</span>
                  <span className="text-[16px] font-light leading-none tabular-nums">
                    {dayNum}
                  </span>
                  <span>{monthShort}</span>
                </div>
              )}

              {/* Bottom Curved Toggle Cap with dash */}
              <button
                type="button"
                disabled={!interactive}
                onClick={onToggleSides}
                aria-label={
                  config.showSideCircles
                    ? 'Recolher círculos laterais'
                    : 'Mostrar círculos laterais'
                }
                title={
                  config.showSideCircles
                    ? 'Recolher círculos laterais'
                    : 'Mostrar círculos laterais'
                }
                className={`flex h-[24px] w-[72px] items-center justify-center rounded-t-[36px] transition-colors ${
                  interactive ? 'hover:bg-black/25 cursor-pointer' : 'cursor-default'
                }`}
                style={{ backgroundColor: capBg }}
              >
                <span
                  className="h-[2px] w-[14px] rounded-full opacity-55"
                  style={{ backgroundColor: config.textColor }}
                />
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
