import React, { useId } from 'react';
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

const BATTERY_SEGMENTS = [
  { start: 0, end: 1 / 3, color: '#EF4444' }, // Vermelho (0–33%)
  { start: 1 / 3, end: 2 / 3, color: '#FACC15' }, // Amarelo (33–66%)
  { start: 2 / 3, end: 1, color: '#22C55E' }, // Verde (66–100%)
] as const;

function describeArc(
  cx: number,
  cy: number,
  radius: number,
  startDeg: number,
  endDeg: number
): string {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const x1 = cx + radius * Math.cos(toRad(startDeg));
  const y1 = cy + radius * Math.sin(toRad(startDeg));
  const x2 = cx + radius * Math.cos(toRad(endDeg));
  const y2 = cy + radius * Math.sin(toRad(endDeg));
  const sweep = endDeg - startDeg;
  const largeArc = Math.abs(sweep) > 180 ? 1 : 0;
  const sweepFlag = sweep >= 0 ? 1 : 0;
  return `M ${x1.toFixed(2)} ${y1.toFixed(2)} A ${radius.toFixed(2)} ${radius.toFixed(2)} 0 ${largeArc} ${sweepFlag} ${x2.toFixed(2)} ${y2.toFixed(2)}`;
}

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

// 10 crisp GPU-composited raindrops (ultra-lightweight on mobile GPUs)
const RAIN_DROPS = Array.from({ length: 10 }, (_, i) => ({
  left: 10 + ((i * 23) % 80),
  delay: (i * 0.27) % 1.5,
  dur: 1.05 + (i % 3) * 0.22,
  h: 12 + (i % 3) * 4,
}));

export const TripleCircleWidget: React.FC<TripleCircleWidgetProps> = React.memo(({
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
  const uid = useId().replace(/:/g, '');
  const maskId = `hw-punch-${uid}`;
  const gradId = `hw-grad-${uid}`;

  const rawHours = now.getHours();
  const displayHours = config.use24Hour
    ? rawHours.toString()
    : (rawHours % 12 || 12).toString();
  const minutes = now.getMinutes().toString().padStart(2, '0');
  const secondsNum = now.getSeconds();
  const seconds = secondsNum.toString().padStart(2, '0');
  const colonVisible = !config.blinkColon || secondsNum % 2 === 0;

  const weekdayShort = WEEKDAYS_SHORT_PT[now.getDay()];
  const dayNum = now.getDate().toString();
  const monthShort = MONTHS_SHORT_PT[now.getMonth()];

  const dayMinutes = now.getHours() * 60 + now.getMinutes();
  const minuteProgress = secondsNum / 60;
  const progress =
    config.ringMetric === 'seconds'
      ? minuteProgress
      : config.ringMetric === 'day'
        ? dayMinutes / 1440
        : Math.max(0, Math.min(100, batteryLevel)) / 100;

  const sizeMultiplier =
    config.widgetSize === 'small' ? 0.8 : config.widgetSize === 'large' ? 1.06 : 0.94;
  const iconFactor = Math.max(0.6, Math.min(1.6, config.iconScale / 100));

  const spread = Math.max(0, Math.min(48, config.sideSpread ?? 0));
  const cityBelow = config.showWeather && config.cityPosition === 'below';

  // Side circles grow smoothly along with 3D icon size and separate with sideSpread!
  const sideGrow =
    iconFactor > 1 ? 1 + (iconFactor - 1) * 0.5 : 1 - (1 - iconFactor) * 0.14;
  const sideSize = Math.round(142 * sideGrow);
  const sideR = sideSize / 2;
  const centerR = 98;
  const sideCenterOffset = 88 + (sideSize - 142) * 0.36 + spread;

  const baseW = 330;
  const baseH = cityBelow ? 232 : 204;
  const centerX = baseW / 2;
  const centerY = 102;
  const leftCx = centerX - sideCenterOffset;
  const rightCx = centerX + sideCenterOffset;
  const leftCircleX = leftCx - sideR;
  const rightCircleX = rightCx - sideR;

  const requiredWidth = (sideCenterOffset + sideR) * 2 + 16;
  const fitFactor = requiredWidth > baseW ? baseW / requiredWidth : 1;
  const finalScale = scale * sizeMultiplier * fitFactor;

  const isTransparent = config.bgOpacity <= 35;
  const isFullyClear = config.bgOpacity <= 4;
  const isLightDial = !isTransparent && getRelativeLuminance(config.bgColor) > 0.55;

  const strokePx = Math.max(0, config.bezelWidth ?? (isTransparent ? 1.8 : 4.5));
  const strokeColor = hexToRgba(config.bezelColor, isTransparent ? 0.38 : 1);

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
        ? hexToRgba(lightenOrDarken(config.bgColor, -24), Math.min(100, config.bgOpacity + 4))
        : 'rgba(62, 65, 70, 0.72)';

  const dialHighlight = lightenOrDarken(config.bgColor, isLightDial ? 8 : 22);
  const dialDeep = lightenOrDarken(config.bgColor, isLightDial ? -12 : -18);
  const dialOpacity = Math.max(0, Math.min(1, config.bgOpacity / 100));

  const textShadowStyle = isTransparent
    ? '0 1px 6px rgba(0, 0, 0, 0.7)'
    : undefined;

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
  const dotAngleDeg = progress * 360;
  const isWrapping = isMinuteMode && secondsNum === 0;

  const fontClass = getFontClass(config.fontId);
  const digitWeightClass = config.thinDigits ? 'font-extralight' : 'font-normal';
  const tempText = weather ? formatTemp(weather.temp, config.tempUnit) : '--°';
  const maxText = weather ? formatTemp(weather.maxTemp, config.tempUnit) : '--°';
  const minText = weather ? formatTemp(weather.minTemp, config.tempUnit) : '--°';
  const cityLabel = weather?.cityName || config.city.name;
  const clampedBatt = Math.max(0, Math.min(100, batteryLevel));

  const condition = resolveWeatherCondition(
    config.weatherEffectMode,
    weather?.weatherCode ?? 2
  );

  const needsCharge = clampedBatt <= 20;
  const showCharge3d = batteryCharging || needsCharge || config.previewChargingAnim;
  const chargeColor = batteryCharging || config.previewChargingAnim ? '#34D399' : '#FB7185';
  const battIconSize = Math.round(30 * iconFactor);
  const tempIconSize = Math.round(24 * iconFactor);
  const weatherIconSize = Math.round(28 * iconFactor);
  const paletteIconSize = Math.round(20 * iconFactor);
  const sunGlowSize = Math.round(142 * Math.max(0.75, Math.min(1.45, iconFactor)));
  const sunRaysSize = Math.round(124 * Math.max(0.75, Math.min(1.45, iconFactor)));
  const weatherIconCenterY = 15 + weatherIconSize / 2;
  const sunGlowTop = Math.round(weatherIconCenterY - sunGlowSize / 2 + 12);
  const sunRaysTop = Math.round(weatherIconCenterY - sunRaysSize / 2 + 4);
  const rainScale = 1 + (iconFactor - 1) * 0.25;

  const btnOffsetY = Math.max(0, sideR - Math.max(18, Math.round(paletteIconSize * 0.9)));
  const leftOuterXAtBtn = leftCx - Math.sqrt(Math.max(0, sideR * sideR - btnOffsetY * btnOffsetY));
  const centerLeftXAtBtn = centerX - Math.sqrt(Math.max(0, centerR * centerR - btnOffsetY * btnOffsetY));
  const overlapsCenter = leftCx + sideR > centerX - centerR + 4;
  const btnShiftPx = overlapsCenter
    ? Math.max(0, Math.round((leftCx - (leftOuterXAtBtn + centerLeftXAtBtn) / 2) * 2))
    : 0;

  // Battery circle divided progress ring geometry (Red 0-33%, Yellow 33-66%, Green 66-100%)
  const battProgress = clampedBatt / 100;
  const battArcR = Math.max(24, sideR - Math.max(strokePx, 1.4) - 4.5);
  const battStartDeg = 92;
  const battTotalSweep = overlapsCenter ? -184 : -340;
  const battGapDeg = overlapsCenter ? 4 : 6;
  const battSegCount = BATTERY_SEGMENTS.length;
  const battSegSpan =
    (Math.abs(battTotalSweep) - battGapDeg * (battSegCount - 1)) / battSegCount;
  const battActiveColor =
    clampedBatt <= 33
      ? BATTERY_SEGMENTS[0].color
      : clampedBatt <= 66
        ? BATTERY_SEGMENTS[1].color
        : BATTERY_SEGMENTS[2].color;
  const battDotZoneIdx = clampedBatt <= 33 ? 0 : clampedBatt <= 66 ? 1 : 2;
  const battDotZone = BATTERY_SEGMENTS[battDotZoneIdx];
  const battDotZoneFrac = Math.max(
    0,
    Math.min(1, (battProgress - battDotZone.start) / (battDotZone.end - battDotZone.start))
  );
  const battDotAngleDeg =
    battStartDeg - (battDotZoneIdx * (battSegSpan + battGapDeg) + battDotZoneFrac * battSegSpan);
  const battDotRad = (battDotAngleDeg * Math.PI) / 180;
  const battDotX = rightCx + battArcR * Math.cos(battDotRad);
  const battDotY = centerY + battArcR * Math.sin(battDotRad);

  // Expand SVG viewBox horizontally if side circles grow past baseW
  const svgPadX = Math.max(12, Math.ceil((requiredWidth - baseW) / 2) + 12);
  const svgPadY = Math.max(12, Math.ceil(Math.max(0, sideR - centerR)) + 12);
  const svgW = baseW + svgPadX * 2;
  const svgH = baseH + svgPadY * 2;

  return (
    <div
      className="relative flex shrink-0 items-center justify-center select-none"
      style={{
        width: `${Math.round(baseW * scale * sizeMultiplier)}px`,
        height: `${Math.round(baseH * scale * sizeMultiplier)}px`,
      }}
    >
      <div
        className="relative shrink-0 origin-center"
        style={{
          width: `${baseW}px`,
          height: `${baseH}px`,
          transform: `translate3d(0, 0, 0) scale(${finalScale})`,
        }}
      >
        {/* LAYER 1: SINGLE STATIC SVG BACKDROP (zero backdrop-filter, zero per-frame mask cost!) */}
        <svg
          className="pointer-events-none absolute overflow-visible"
          style={{
            left: `-${svgPadX}px`,
            top: `-${svgPadY}px`,
            width: `${svgW}px`,
            height: `${svgH}px`,
          }}
          viewBox={`${-svgPadX} ${-svgPadY} ${svgW} ${svgH}`}
          preserveAspectRatio="xMidYMid meet"
          aria-hidden="true"
        >
          <defs>
            <radialGradient id={gradId} cx="50%" cy="24%" r="76%">
              <stop offset="0%" stopColor={dialHighlight} stopOpacity={isFullyClear ? 0 : dialOpacity} />
              <stop offset="56%" stopColor={config.bgColor} stopOpacity={isFullyClear ? 0 : dialOpacity} />
              <stop offset="100%" stopColor={dialDeep} stopOpacity={isFullyClear ? 0 : dialOpacity} />
            </radialGradient>
            {/* Punches out exact center disk from side circles so ZERO lines ever cross behind the clock! */}
            <mask
              id={maskId}
              maskUnits="userSpaceOnUse"
              maskContentUnits="userSpaceOnUse"
              x={-svgPadX}
              y={-svgPadY}
              width={svgW}
              height={svgH}
            >
              <rect x={-svgPadX} y={-svgPadY} width={svgW} height={svgH} fill="white" />
              <circle cx={centerX} cy={centerY} r={centerR} fill="black" />
            </mask>
          </defs>

          {config.showSideCircles && (
            <g mask={`url(#${maskId})`}>
              {!isFullyClear && (
                <>
                  <circle cx={leftCx} cy={centerY} r={sideR - strokePx / 2} fill={`url(#${gradId})`} />
                  <circle cx={rightCx} cy={centerY} r={sideR - strokePx / 2} fill={`url(#${gradId})`} />
                </>
              )}
              {strokePx > 0.1 && (
                <>
                  <circle
                    cx={leftCx}
                    cy={centerY}
                    r={sideR - strokePx / 2}
                    fill="none"
                    stroke={strokeColor}
                    strokeWidth={strokePx}
                  />
                  <circle
                    cx={rightCx}
                    cy={centerY}
                    r={sideR - strokePx / 2}
                    fill="none"
                    stroke={strokeColor}
                    strokeWidth={strokePx}
                  />
                </>
              )}

              {/* Battery circle segmented progress ring: Red (0-33%), Yellow (33-66%), Green (66-100%) */}
              <g aria-hidden="true">
                {BATTERY_SEGMENTS.map((seg, idx) => {
                  const segStartDeg = battStartDeg - idx * (battSegSpan + battGapDeg);
                  const segEndDeg = segStartDeg - battSegSpan;
                  const trackD = describeArc(rightCx, centerY, battArcR, segStartDeg, segEndDeg);
                  const fillFrac = Math.max(
                    0,
                    Math.min(1, (battProgress - seg.start) / (seg.end - seg.start))
                  );
                  const fillEndDeg = segStartDeg - battSegSpan * fillFrac;
                  const fillD =
                    fillFrac > 0.01
                      ? describeArc(rightCx, centerY, battArcR, segStartDeg, fillEndDeg)
                      : null;

                  return (
                    <g key={seg.color}>
                      <path
                        d={trackD}
                        fill="none"
                        stroke={seg.color}
                        strokeWidth="2.4"
                        strokeOpacity="0.22"
                        strokeLinecap="round"
                      />
                      {fillD && (
                        <>
                          <path
                            d={fillD}
                            fill="none"
                            stroke={seg.color}
                            strokeWidth="6.2"
                            strokeOpacity="0.24"
                            strokeLinecap="round"
                          />
                          <path
                            d={fillD}
                            fill="none"
                            stroke={seg.color}
                            strokeWidth="3.4"
                            strokeLinecap="round"
                          />
                        </>
                      )}
                    </g>
                  );
                })}
                <circle cx={battDotX} cy={battDotY} r="6.5" fill={battActiveColor} fillOpacity="0.3" />
                <circle cx={battDotX} cy={battDotY} r="3.6" fill={battActiveColor} />
              </g>
            </g>
          )}

          {/* Center primary circle */}
          {!isFullyClear && (
            <circle cx={centerX} cy={centerY} r={centerR - strokePx / 2} fill={`url(#${gradId})`} />
          )}
          {strokePx > 0.1 && (
            <circle
              cx={centerX}
              cy={centerY}
              r={centerR - strokePx / 2}
              fill="none"
              stroke={strokeColor}
              strokeWidth={strokePx}
            />
          )}
        </svg>

        {/* LAYER 2: LEFT CIRCLE CONTENT (Temperature + Location pin) */}
        {config.showSideCircles && (
          <div
            className="absolute -translate-y-1/2 z-10 flex flex-col justify-between pt-[16px]"
            style={{
              top: `${centerY}px`,
              left: `${leftCircleX}px`,
              width: `${sideSize}px`,
              height: `${sideSize}px`,
              color: config.textColor,
              textShadow: textShadowStyle,
            }}
          >
            <div
              className="flex flex-col items-start gap-1 text-[13.5px] leading-none tabular-nums"
              style={{ paddingLeft: `${Math.round(16 * sideGrow)}px` }}
            >
              {config.showIcons3d && (
                <Icon3D name="temperature" size={tempIconSize} animate={config.animIcons3d} />
              )}
              <div className="mt-0.5 flex items-center gap-1.5 font-light">
                <span className="w-[24px] text-right">{maxText}</span>
                <svg className="h-2 w-2 shrink-0 text-amber-400" viewBox="0 0 10 8" fill="currentColor">
                  <path d="M5 0L10 8H0L5 0Z" />
                </svg>
              </div>
              <div className="flex items-center gap-1.5 font-light opacity-90">
                <span className="w-[24px] text-right">{minText}</span>
                <svg className="h-2 w-2 shrink-0 text-sky-400" viewBox="0 0 10 8" fill="currentColor">
                  <path d="M5 8L0 0H10L5 8Z" />
                </svg>
              </div>
            </div>

            {interactive ? (
              <button
                type="button"
                onClick={onOpenLocation}
                aria-label="Trocar cidade do clima"
                title="Trocar cidade"
                className="flex h-[32px] w-full items-center justify-center pb-1 transition-colors hover:opacity-100 opacity-85 cursor-pointer"
                style={{ paddingRight: `${btnShiftPx}px` }}
              >
                <MapPin className="h-[14px] w-[14px]" fill="currentColor" strokeWidth={1.6} />
              </button>
            ) : (
              <div
                aria-hidden="true"
                className="flex h-[32px] w-full items-center justify-center pb-1 opacity-85"
                style={{ paddingRight: `${btnShiftPx}px` }}
              >
                <MapPin className="h-[14px] w-[14px]" fill="currentColor" strokeWidth={1.6} />
              </div>
            )}
          </div>
        )}

        {/* LAYER 3: RIGHT CIRCLE CONTENT (Battery + 3D Charging Animation + Palette) */}
        {config.showSideCircles && (
          <div
            className="absolute -translate-y-1/2 z-10 flex flex-col justify-between pt-[18px]"
            style={{
              top: `${centerY}px`,
              left: `${rightCircleX}px`,
              width: `${sideSize}px`,
              height: `${sideSize}px`,
              color: config.textColor,
              textShadow: textShadowStyle,
            }}
          >
            <div
              className="flex flex-col items-end gap-1.5"
              style={{ paddingRight: `${Math.round(16 * sideGrow)}px` }}
            >
              <div className="relative flex flex-col items-center gap-1">
                {showCharge3d && (
                  <>
                    <span
                      className="pointer-events-none absolute left-1/2 top-1/2 -translate-x-1/2 -translate-y-[62%] rounded-full opacity-35"
                      style={{
                        width: `${Math.round(battIconSize * 1.7)}px`,
                        height: `${Math.round(battIconSize * 1.7)}px`,
                        background: `radial-gradient(circle, ${chargeColor} 0%, transparent 72%)`,
                      }}
                    />
                    <span
                      className={`${config.animCharging3d ? 'anim-charge-orbit ' : ''}pointer-events-none absolute left-1/2 top-0 rounded-full border-2 border-transparent`}
                      style={{
                        width: `${Math.round(battIconSize + 14)}px`,
                        height: `${Math.round(battIconSize + 14)}px`,
                        marginLeft: `-${Math.round((battIconSize + 14) / 2)}px`,
                        marginTop: '-7px',
                        borderTopColor: chargeColor,
                        borderBottomColor: hexToRgba(chargeColor, 40),
                      }}
                    />
                    {config.animCharging3d && [0, 1, 2].map((idx) => {
                      const sparkSize = Math.max(4, Math.round(6 * iconFactor));
                      return (
                        <span
                          key={idx}
                          className="anim-spark-rise pointer-events-none absolute rounded-full"
                          style={{
                            width: `${sparkSize}px`,
                            height: `${sparkSize}px`,
                            backgroundColor: chargeColor,
                            left: `${Math.round(battIconSize * (0.18 + idx * 0.32))}px`,
                            top: `${Math.round(battIconSize * 0.45)}px`,
                            animationDelay: `${idx * 0.5}s`,
                          }}
                        />
                      );
                    })}
                  </>
                )}

                {config.showIcons3d && (
                  <div className={showCharge3d && config.animCharging3d ? 'anim-charge-battery-3d relative z-10' : 'relative z-10'}>
                    <Icon3D name="battery" size={battIconSize} animate={config.animIcons3d && !(showCharge3d && config.animCharging3d)} />
                  </div>
                )}
                <span
                  className="relative z-10 text-[13.5px] font-light leading-none tabular-nums"
                  style={{
                    color: showCharge3d && !batteryCharging && !config.previewChargingAnim
                      ? chargeColor
                      : undefined,
                  }}
                >
                  {clampedBatt}%{batteryCharging ? ' ⚡' : ''}
                </span>
              </div>
            </div>

            {interactive ? (
              <button
                type="button"
                onClick={onCyclePalette}
                aria-label="Trocar cor do mostrador"
                title="Trocar cor do mostrador"
                className="flex w-full items-center justify-center pb-1 transition-opacity hover:opacity-100 opacity-90 cursor-pointer"
                style={{
                  height: `${Math.max(32, paletteIconSize + 10)}px`,
                  paddingLeft: `${btnShiftPx}px`,
                }}
              >
                <Icon3D name="palette" size={paletteIconSize} animate={config.animIcons3d} />
              </button>
            ) : (
              <div
                aria-hidden="true"
                className="flex w-full items-center justify-center pb-1 opacity-90"
                style={{
                  height: `${Math.max(32, paletteIconSize + 10)}px`,
                  paddingLeft: `${btnShiftPx}px`,
                }}
              >
                <Icon3D name="palette" size={paletteIconSize} animate={config.animIcons3d} />
              </div>
            )}
          </div>
        )}

        {/* LAYER 4: CENTER CIRCLE (Weather FX + Ring + Clock) */}
        <div
          className="absolute left-1/2 -translate-x-1/2 -translate-y-1/2 z-20 h-[196px] w-[196px] overflow-hidden rounded-full"
          style={{
            top: `${centerY}px`,
            color: config.textColor,
            textShadow: textShadowStyle,
          }}
        >
          {/* Weather effects (pure GPU transforms; static fallback when animWeatherFx is off) */}
          {config.showWeather && condition === 'sun' && (
            <div className="pointer-events-none absolute inset-0 overflow-hidden rounded-full">
              <div
                className={`${config.animWeatherFx ? 'anim-sun-glow ' : '-translate-x-1/2 '}absolute left-1/2 rounded-full`}
                style={{
                  top: `${sunGlowTop}px`,
                  width: `${sunGlowSize}px`,
                  height: `${sunGlowSize}px`,
                  background:
                    'radial-gradient(circle, rgba(255,224,130,0.46) 0%, rgba(255,178,48,0.16) 48%, rgba(255,167,38,0) 74%)',
                }}
              />
              {config.animWeatherFx && (
                <svg
                  className="anim-sun-rays absolute left-1/2 opacity-38"
                  style={{
                    top: `${sunRaysTop}px`,
                    marginLeft: `-${Math.round(sunRaysSize / 2)}px`,
                    width: `${sunRaysSize}px`,
                    height: `${sunRaysSize}px`,
                  }}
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
              )}
            </div>
          )}

          {config.showWeather && condition === 'rain' && (
            <div
              className="pointer-events-none absolute inset-0 overflow-hidden rounded-full"
              style={{
                background:
                  'linear-gradient(180deg, rgba(56,189,248,0.2) 0%, rgba(15,23,42,0) 56%)',
              }}
            >
              {config.animWeatherFx && RAIN_DROPS.map((drop, idx) => (
                <span
                  key={idx}
                  className="anim-rain-drop absolute top-0 rounded-full bg-gradient-to-b from-transparent via-sky-200/85 to-sky-300"
                  style={{
                    left: `${drop.left}%`,
                    width: `${(1.6 * rainScale).toFixed(2)}px`,
                    height: `${Math.round(drop.h * rainScale)}px`,
                    animationDuration: `${drop.dur}s`,
                    animationDelay: `${drop.delay}s`,
                  }}
                />
              ))}
            </div>
          )}

          {/* Crisp SVG progress ring (no stroke-dasharray transition = zero CPU repaint lag!) + GPU rotated dot */}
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
              strokeWidth="7"
              strokeOpacity="0.2"
              strokeDasharray={`${arcLength} ${circumference}`}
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
            />
            {isMinuteMode && (
              <g
                style={{
                  transform: `rotate(${dotAngleDeg}deg)`,
                  transformOrigin: '98px 98px',
                  transition: !config.animRing || isWrapping ? 'none' : 'transform 1000ms linear',
                }}
              >
                <circle cx="98" cy={98 - r} r="7.5" fill={config.accentColor} fillOpacity="0.3" />
                <circle cx="98" cy={98 - r} r="4.2" fill={config.accentColor} />
              </g>
            )}
          </svg>

          {/* Inner Clock Content */}
          <div className="relative z-10 flex h-full flex-col items-center justify-between pt-[15px]">
            {config.showWeather ? (
              interactive ? (
                <button
                  type="button"
                  onClick={onRefreshWeather}
                  title="Atualizar clima"
                  className="flex flex-col items-center gap-0.5 px-3 transition-opacity hover:opacity-100 cursor-pointer"
                >
                  {config.showIcons3d && (
                    <Icon3D name="weather" size={weatherIconSize} animate={config.animIcons3d} />
                  )}
                  {!cityBelow && (
                    <span
                      className="max-w-[152px] truncate text-[12px] font-medium tracking-tight"
                      style={{ textShadow: '0 1px 6px rgba(0, 0, 0, 0.75)' }}
                    >
                      {cityLabel} | {tempText}
                    </span>
                  )}
                </button>
              ) : (
                <div className="flex flex-col items-center gap-0.5 px-3">
                  {config.showIcons3d && (
                    <Icon3D name="weather" size={weatherIconSize} animate={config.animIcons3d} />
                  )}
                  {!cityBelow && (
                    <span
                      className="max-w-[152px] truncate text-[12px] font-medium tracking-tight"
                      style={{ textShadow: '0 1px 6px rgba(0, 0, 0, 0.75)' }}
                    >
                      {cityLabel} | {tempText}
                    </span>
                  )}
                </div>
              )
            ) : (
              <div className="h-[28px]" />
            )}

            <div
              className={`${fontClass} ${digitWeightClass} flex items-baseline justify-center leading-none tracking-[-0.02em] tabular-nums -mt-1`}
              style={{
                fontSize: `${Math.round(
                  (config.showSeconds ? 38 : 54) * (config.clockScale / 100)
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

              {interactive ? (
                <button
                  type="button"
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
                  className="flex h-[24px] w-[72px] items-center justify-center rounded-t-[36px] transition-colors hover:bg-black/25 cursor-pointer"
                  style={{ backgroundColor: capBg }}
                >
                  <span
                    className="h-[2px] w-[14px] rounded-full opacity-55"
                    style={{ backgroundColor: config.textColor }}
                  />
                </button>
              ) : (
                <div
                  aria-hidden="true"
                  className="flex h-[24px] w-[72px] items-center justify-center rounded-t-[36px]"
                  style={{ backgroundColor: capBg }}
                >
                  <span
                    className="h-[2px] w-[14px] rounded-full opacity-55"
                    style={{ backgroundColor: config.textColor }}
                  />
                </div>
              )}
            </div>
          </div>
        </div>

        {/* Optional city & temperature placed cleanly outside below the center circle */}
        {cityBelow && (
          <div
            className="pointer-events-none absolute left-1/2 -translate-x-1/2 z-30 flex w-full items-center justify-center px-2"
            style={{
              top: `${centerY + centerR + 6}px`,
              color: config.textColor,
              textShadow: '0 1px 8px rgba(0, 0, 0, 0.85)',
            }}
          >
            <span className="truncate text-[13px] font-medium tracking-tight">
              {cityLabel} | {tempText}
            </span>
          </div>
        )}
      </div>
    </div>
  );
});
