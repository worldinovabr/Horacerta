import React from 'react';
import { MapPin } from 'lucide-react';
import { getFontClass } from '../data/presets';
import { formatTemp } from '../hooks/useWeather';
import { WeatherData, WidgetConfig } from '../types/widget';
import { getRelativeLuminance, hexToRgb, hexToRgba } from '../utils/color';
import { Icon3D } from './Icon3D';

interface TripleCircleWidgetProps {
  config: WidgetConfig;
  now: Date;
  weather: WeatherData | null;
  batteryLevel: number;
  batteryCharging: boolean;
  scale?: number;
  interactive?: boolean;
  onToggleSides?: () => void;
  onOpenLocation?: () => void;
  onCyclePalette?: () => void;
  onRefreshWeather?: () => void;
}

const WEEKDAYS_SHORT_PT = ['DOM', 'SEG', 'TER', 'QUA', 'QUI', 'SEX', 'SÁB'];
const MONTHS_SHORT_PT = [
  'JAN', 'FEV', 'MAR', 'ABR', 'MAI', 'JUN',
  'JUL', 'AGO', 'SET', 'OUT', 'NOV', 'DEZ',
];

function lightenOrDarken(hex: string, amount: number): string {
  const { r, g, b } = hexToRgb(hex);
  const clamp = (v: number) => Math.max(0, Math.min(255, Math.round(v)));
  return `rgb(${clamp(r + amount)}, ${clamp(g + amount)}, ${clamp(b + amount)})`;
}

function resolveWeatherCondition(
  mode: WidgetConfig['weatherEffectMode'],
  weatherCode: number
): 'sun' | 'rain' | 'cloud' {
  if (mode === 'sun' || mode === 'rain') return mode;
  if (weatherCode === 0 || weatherCode === 1) return 'sun';
  if (
    (weatherCode >= 51 && weatherCode <= 67) ||
    (weatherCode >= 80 && weatherCode <= 82) ||
    weatherCode >= 95
  ) {
    return 'rain';
  }
  return 'cloud';
}

const RAIN_DROPS = Array.from({ length: 16 }, (_, i) => ({
  left: 6 + ((i * 19) % 88),
  delay: (i * 0.21) % 1.4,
  dur: 0.95 + (i % 4) * 0.18,
  h: 11 + (i % 3) * 5,
}));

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

  const dayMinutes = now.getHours() * 60 + now.getMinutes();
  const smoothMinuteProgress = (now.getSeconds() + now.getMilliseconds() / 1000) / 60;
  const progress =
    config.ringMetric === 'seconds'
      ? smoothMinuteProgress
      : config.ringMetric === 'day'
        ? dayMinutes / 1440
        : Math.max(0, Math.min(100, batteryLevel)) / 100;

  const sizeMultiplier =
    config.widgetSize === 'small' ? 0.8 : config.widgetSize === 'large' ? 1.07 : 0.94;
  const finalScale = scale * sizeMultiplier;
  const iconFactor = Math.max(0.6, Math.min(1.6, config.iconScale / 100));

  const baseW = 330;
  const baseH = 204;

  const r = 90;
  const circumference = 2 * Math.PI * r;
  const isMinuteMode = config.ringMetric === 'seconds';
  const usableSweep = isMinuteMode ? 1.0 : 0.875;
  const startRotate = isMinuteMode ? -90 : 112.5;
  const trackLength = circumference * usableSweep;
  const arcLength = Math.max(
    isMinuteMode ? 0 : circumference * 0.02,
    trackLength * progress
  );

  const isTransparent = config.bgOpacity <= 35;
  const isFullyClear = config.bgOpacity <= 4;
  const isLightDial = !isTransparent && getRelativeLuminance(config.bgColor) > 0.55;

  const strokePx = Math.max(0, config.bezelWidth ?? (isTransparent ? 1.8 : 5));
  const bezelStroke =
    strokePx > 0.1
      ? `${strokePx}px solid ${hexToRgba(config.bezelColor, isTransparent ? 0.36 : 1)}`
      : 'none';
  const centerBezelStroke = bezelStroke;

  const innerRim = isLightDial
    ? 'rgba(0, 0, 0, 0.12)'
    : isTransparent
      ? 'rgba(255, 255, 255, 0.22)'
      : 'rgba(255, 255, 255, 0.18)';

  const capBg = isFullyClear
    ? 'rgba(255, 255, 255, 0.08)'
    : isTransparent
      ? 'rgba(255, 255, 255, 0.12)'
      : isLightDial
        ? hexToRgba(
            lightenOrDarken(config.bgColor, -24),
            Math.min(100, config.bgOpacity + 4)
          )
        : 'rgba(62, 65, 70, 0.72)';

  const sideFooterBg = isFullyClear
    ? 'rgba(255, 255, 255, 0.05)'
    : isTransparent
      ? 'rgba(255, 255, 255, 0.09)'
      : isLightDial
        ? 'rgba(0, 0, 0, 0.08)'
        : 'rgba(20, 22, 26, 0.28)';

  const dialHighlight = lightenOrDarken(config.bgColor, isLightDial ? 8 : 22);
  const dialDeep = lightenOrDarken(config.bgColor, isLightDial ? -12 : -18);
  const dialGradient = isFullyClear
    ? 'transparent'
    : `radial-gradient(circle at 50% 24%, ${hexToRgba(
        dialHighlight,
        config.bgOpacity
      )} 0%, ${hexToRgba(config.bgColor, config.bgOpacity)} 56%, ${hexToRgba(
        dialDeep,
        config.bgOpacity
      )} 100%)`;

  const glassBlur =
    !isFullyClear && config.bgOpacity < 95 ? 'blur(16px)' : undefined;

  const textShadowStyle = isTransparent
    ? '0 1px 10px rgba(0, 0, 0, 0.65)'
    : undefined;

  const fontClass = getFontClass(config.fontId);
  const digitWeightClass = config.thinDigits ? 'font-extralight' : 'font-normal';
  const tempText = weather ? formatTemp(weather.temp, config.tempUnit) : '--°';
  const maxText = weather ? formatTemp(weather.maxTemp, config.tempUnit) : '--°';
  const minText = weather ? formatTemp(weather.minTemp, config.tempUnit) : '--°';
  const cityLabel = weather?.cityName || config.city.name;
  const clampedBatt = Math.max(0, Math.min(100, batteryLevel));

  const isWrapping =
    isMinuteMode && now.getSeconds() === 0 && now.getMilliseconds() < 250;

  const condition = resolveWeatherCondition(
    config.weatherEffectMode,
    weather?.weatherCode ?? 2
  );

  const needsCharge = clampedBatt <= 20;
  const showCharge3d = batteryCharging || needsCharge || config.previewChargingAnim;
  const chargeColor = batteryCharging || config.previewChargingAnim ? '#34D399' : '#FB7185';

  // Exact radial mask to punch out center circle (center at x=165, y=102, r=98)
  // Left circle is at left=6, width=142 -> center circle relative center is (159, 71)
  // Right circle is at right=6 (left=182), width=142 -> center circle relative center is (-17, 71)
  const leftPunchMask = 'radial-gradient(circle 98px at 159px 71px, transparent 97.5px, black 98.5px)';
  const rightPunchMask = 'radial-gradient(circle 98px at -17px 71px, transparent 97.5px, black 98.5px)';

  return (
    <div
      className="relative flex items-center justify-center select-none"
      style={{
        width: `${Math.round(baseW * finalScale)}px`,
        height: `${Math.round(baseH * finalScale)}px`,
      }}
    >
      <div
        className="relative origin-center"
        style={{
          width: `${baseW}px`,
          height: `${baseH}px`,
          transform: `scale(${finalScale})`,
        }}
      >
        {/* LEFT CIRCLE (masked so border NEVER crosses inside transparent center circle!) */}
        <div
          className={`absolute top-1/2 left-[6px] -translate-y-1/2 z-10 h-[142px] w-[142px] overflow-hidden rounded-full transition-all duration-300 ease-out ${
            config.showSideCircles
              ? 'opacity-100 translate-x-0 scale-100'
              : 'opacity-0 translate-x-14 scale-75 pointer-events-none'
          }`}
          style={{
            background: dialGradient,
            border: bezelStroke,
            boxShadow: isFullyClear ? 'none' : '0 10px 26px rgba(0, 0, 0, 0.3)',
            color: config.textColor,
            backdropFilter: glassBlur,
            WebkitBackdropFilter: glassBlur,
            textShadow: textShadowStyle,
            maskImage: leftPunchMask,
            WebkitMaskImage: leftPunchMask,
          }}
        >
          {!isTransparent && (
            <div
              className="pointer-events-none absolute inset-[2px] rounded-full"
              style={{ border: `1px solid ${innerRim}` }}
            />
          )}

          <div className="relative z-10 flex h-full flex-col justify-between pt-[18px]">
            <div className="flex flex-col items-start pl-[18px] gap-1 text-[13.5px] leading-none tabular-nums">
              {config.showIcons3d && (
                <Icon3D
                  name="temperature"
                  size={Math.round(24 * iconFactor)}
                  animate
                />
              )}
              <div className="mt-0.5 flex items-center gap-1.5 font-light">
                <span className="w-[24px] text-right">{maxText}</span>
                <svg
                  className="h-2 w-2 shrink-0 text-amber-400"
                  viewBox="0 0 10 8"
                  fill="currentColor"
                  aria-label="Máxima"
                >
                  <path d="M5 0L10 8H0L5 0Z" />
                </svg>
              </div>
              <div className="flex items-center gap-1.5 font-light opacity-90">
                <span className="w-[24px] text-right">{minText}</span>
                <svg
                  className="h-2 w-2 shrink-0 text-sky-400"
                  viewBox="0 0 10 8"
                  fill="currentColor"
                  aria-label="Mínima"
                >
                  <path d="M5 8L0 0H10L5 8Z" />
                </svg>
              </div>
            </div>

            <button
              type="button"
              disabled={!interactive}
              onClick={onOpenLocation}
              aria-label="Trocar cidade do clima"
              title="Trocar cidade"
              className={`flex h-[34px] w-full items-center justify-center pr-[14px] pb-1 transition-colors ${
                interactive ? 'hover:bg-black/15 cursor-pointer' : 'cursor-default'
              }`}
              style={{ backgroundColor: sideFooterBg }}
            >
              <MapPin
                className="h-[14px] w-[14px] opacity-85"
                fill="currentColor"
                strokeWidth={1.6}
              />
            </button>
          </div>
        </div>

        {/* RIGHT CIRCLE (masked cleanly + 3D charging / low-battery animation!) */}
        <div
          className={`absolute top-1/2 right-[6px] -translate-y-1/2 z-10 h-[142px] w-[142px] overflow-hidden rounded-full transition-all duration-300 ease-out ${
            config.showSideCircles
              ? 'opacity-100 translate-x-0 scale-100'
              : 'opacity-0 -translate-x-14 scale-75 pointer-events-none'
          }`}
          style={{
            background: dialGradient,
            border: bezelStroke,
            boxShadow: isFullyClear ? 'none' : '0 10px 26px rgba(0, 0, 0, 0.3)',
            color: config.textColor,
            backdropFilter: glassBlur,
            WebkitBackdropFilter: glassBlur,
            textShadow: textShadowStyle,
            maskImage: rightPunchMask,
            WebkitMaskImage: rightPunchMask,
          }}
        >
          {!isTransparent && (
            <div
              className="pointer-events-none absolute inset-[2px] rounded-full"
              style={{ border: `1px solid ${innerRim}` }}
            />
          )}

          <div className="relative z-10 flex h-full flex-col justify-between pt-[22px]">
            <div className="flex flex-col items-end pr-[16px] gap-1.5">
              <div className="relative flex flex-col items-center gap-1">
                {showCharge3d && (
                  <>
                    {/* Glowing aura + rotating 3D energy ring around battery icon */}
                    <span
                      className="pointer-events-none absolute -top-2 h-[48px] w-[48px] rounded-full blur-md opacity-45"
                      style={{ backgroundColor: chargeColor }}
                    />
                    <span
                      className="anim-charge-orbit pointer-events-none absolute -top-[7px] h-[46px] w-[46px] rounded-full border-2 border-transparent"
                      style={{
                        borderTopColor: chargeColor,
                        borderBottomColor: hexToRgba(chargeColor, 40),
                      }}
                    />
                    {[0, 1, 2].map((idx) => (
                      <span
                        key={idx}
                        className="anim-spark-rise pointer-events-none absolute h-1.5 w-1.5 rounded-full"
                        style={{
                          backgroundColor: chargeColor,
                          left: `${8 + idx * 11}px`,
                          top: '16px',
                          animationDelay: `${idx * 0.45}s`,
                        }}
                      />
                    ))}
                  </>
                )}

                {config.showIcons3d && (
                  <div className={showCharge3d ? 'anim-charge-battery-3d relative z-10' : 'relative z-10'}>
                    <Icon3D
                      name="battery"
                      size={Math.round(31 * iconFactor)}
                      animate={!showCharge3d}
                    />
                  </div>
                )}
                <span
                  className="relative z-10 text-[13.5px] font-light leading-none tabular-nums"
                  style={{
                    color: showCharge3d && !batteryCharging && !config.previewChargingAnim
                      ? chargeColor
                      : undefined,
                  }}
                  title={batteryCharging ? 'Carregando' : 'Nível da bateria'}
                >
                  {clampedBatt}%{batteryCharging ? ' ⚡' : ''}
                </span>
              </div>
            </div>

            <button
              type="button"
              disabled={!interactive}
              onClick={onCyclePalette}
              aria-label="Trocar cor do mostrador"
              title="Trocar cor do mostrador"
              className={`flex h-[34px] w-full items-center justify-center pl-[14px] pb-1 transition-colors ${
                interactive ? 'hover:bg-black/15 cursor-pointer' : 'cursor-default'
              }`}
              style={{ backgroundColor: sideFooterBg }}
            >
              <Icon3D name="palette" size={20} animate />
            </button>
          </div>
        </div>

        {/* CENTER PRIMARY CIRCLE */}
        <div
          className="absolute top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 z-20 h-[196px] w-[196px] overflow-hidden rounded-full"
          style={{
            background: dialGradient,
            border: centerBezelStroke,
            boxShadow: isFullyClear ? 'none' : '0 14px 36px rgba(0, 0, 0, 0.36)',
            color: config.textColor,
            backdropFilter: glassBlur,
            WebkitBackdropFilter: glassBlur,
            textShadow: textShadowStyle,
          }}
        >
          {/* Weather atmospheric effects (clipped strictly inside center circle) */}
          {config.showWeather && condition === 'sun' && (
            <div className="pointer-events-none absolute inset-0 overflow-hidden rounded-full">
              <div
                className="anim-sun-glow absolute -top-6 left-1/2 -translate-x-1/2 h-[145px] w-[145px] rounded-full"
                style={{
                  background:
                    'radial-gradient(circle, rgba(255,224,130,0.48) 0%, rgba(255,178,48,0.2) 48%, rgba(255,167,38,0) 74%)',
                }}
              />
              <svg
                className="anim-sun-rays absolute -top-[28px] left-1/2 -ml-[62px] h-[124px] w-[124px] opacity-40"
                viewBox="0 0 120 120"
                aria-hidden="true"
              >
                {Array.from({ length: 10 }, (_, i) => (
                  <line
                    key={i}
                    x1="60"
                    y1="26"
                    x2="60"
                    y2="6"
                    stroke="#FFE082"
                    strokeWidth="2.5"
                    strokeLinecap="round"
                    transform={`rotate(${i * 36} 60 60)`}
                  />
                ))}
              </svg>
            </div>
          )}

          {config.showWeather && condition === 'rain' && (
            <div
              className="pointer-events-none absolute inset-0 overflow-hidden rounded-full"
              style={{
                background:
                  'linear-gradient(180deg, rgba(56,189,248,0.22) 0%, rgba(15,23,42,0) 58%)',
              }}
            >
              {RAIN_DROPS.map((drop, idx) => (
                <span
                  key={idx}
                  className="anim-rain-drop absolute top-0 w-[1.6px] rounded-full bg-gradient-to-b from-transparent via-sky-200/80 to-sky-300"
                  style={{
                    left: `${drop.left}%`,
                    height: `${drop.h}px`,
                    animationDuration: `${drop.dur}s`,
                    animationDelay: `${drop.delay}s`,
                  }}
                />
              ))}
            </div>
          )}

          {/* SVG Animated Border Progress Ring (Minute / Battery / Day) */}
          <svg
            className="pointer-events-none absolute inset-0 h-full w-full"
            viewBox="0 0 196 196"
            aria-hidden="true"
          >
            <circle
              cx="98"
              cy="98"
              r={r}
              fill="none"
              stroke={innerRim}
              strokeWidth="2.5"
              strokeDasharray={`${trackLength} ${circumference}`}
              strokeLinecap="round"
              transform={`rotate(${startRotate} 98 98)`}
            />
            <circle
              cx="98"
              cy="98"
              r={r}
              fill="none"
              stroke={config.accentColor}
              strokeWidth="3.6"
              strokeDasharray={`${arcLength} ${circumference}`}
              strokeLinecap="round"
              transform={`rotate(${startRotate} 98 98)`}
              style={{
                filter: `drop-shadow(0 0 5px ${hexToRgba(config.accentColor, 0.55)})`,
                transition: isWrapping
                  ? 'none'
                  : isMinuteMode
                    ? 'stroke-dasharray 110ms linear'
                    : 'stroke-dasharray 500ms cubic-bezier(0.16, 1, 0.3, 1)',
              }}
            />
            {isMinuteMode && (
              <circle
                cx={98 + r * Math.cos(((progress * 360 - 90) * Math.PI) / 180)}
                cy={98 + r * Math.sin(((progress * 360 - 90) * Math.PI) / 180)}
                r="4.2"
                fill={config.accentColor}
                style={{
                  filter: `drop-shadow(0 0 6px ${config.accentColor})`,
                }}
              />
            )}
          </svg>

          {/* Inner Content */}
          <div className="relative z-10 flex h-full flex-col items-center justify-between pt-[15px]">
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
                {config.showIcons3d && (
                  <Icon3D
                    name="weather"
                    size={Math.round(30 * iconFactor)}
                    animate
                  />
                )}
                <span className="max-w-[138px] truncate text-[11px] font-normal tracking-tight opacity-90">
                  {cityLabel} | {tempText}
                </span>
              </button>
            ) : (
              <div className="h-[28px]" />
            )}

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
