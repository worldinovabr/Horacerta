import React, { useId } from 'react';
import { MapPin } from 'lucide-react';
import { getFontClass } from '../data/presets';
import { formatTemp } from '../hooks/useWeather';
import { WeatherData, WidgetConfig } from '../types/widget';
import { getRelativeLuminance, hexToRgb, hexToRgba } from '../utils/color';
import {
  DynamicBatteryIcon,
  ThermometerIcon,
  getBatteryZoneColor,
} from './DynamicSideIcons';
import { Icon3D } from './Icon3D';
import { ShowcaseWidget } from './ShowcaseWidgets';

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
  if (config.styleMode !== 'triple' && config.styleMode !== 'compact') {
    return (
      <ShowcaseWidget
        config={config}
        now={now}
        weather={weather}
        batteryLevel={batteryLevel}
        batteryCharging={batteryCharging}
        scale={scale}
        interactive={interactive}
        onOpenLocation={onOpenLocation}
        onRefreshWeather={onRefreshWeather}
      />
    );
  }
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
  const dayProgress = dayMinutes / 1440;
  const minuteProgress = secondsNum / 60;
  const progress =
    config.ringMetric === 'seconds'
      ? minuteProgress
      : config.ringMetric === 'day'
        ? dayProgress
        : Math.max(0, Math.min(100, batteryLevel)) / 100;

  const sizeMultiplier =
    config.widgetSize === 'small' ? 0.76 : config.widgetSize === 'large' ? 1.04 : 0.9;
  const iconFactor = Math.max(0.6, Math.min(1.6, config.iconScale / 100));
  const clockAbove = config.clockPosition === 'above';
  const clockMaxFactor = clockAbove ? 2.4 : 1.65;
  const clockFactor = Math.max(0.75, Math.min(clockMaxFactor, config.clockScale / 100));
  const cityFontFactor = Math.max(0.8, Math.min(1.8, (config.cityFontScale ?? 100) / 100));

  const spread = Math.max(0, Math.min(48, config.sideSpread ?? 0));
  const cityBelow = config.showWeather && config.cityPosition === 'below';

  // Center circle grows smoothly with clock font size ONLY when clock is inside!
  const centerGrow = clockAbove
    ? 1
    : clockFactor > 1
      ? 1 + (clockFactor - 1) * 0.72
      : 1 - (1 - clockFactor) * 0.22;
  const centerR = Math.round((clockAbove ? 88 : 98) * centerGrow);
  const centerSize = centerR * 2;

  // Side circles stay large and bold independently of center circle growth!
  const sideGrow =
    iconFactor > 1 ? 1 + (iconFactor - 1) * 0.42 : 1 - (1 - iconFactor) * 0.14;
  const sideSize = Math.round((clockAbove ? 148 : 158) * sideGrow);
  const sideR = sideSize / 2;
  const baseSideOffset = clockAbove ? 90 : 98;
  const baseSideSize = clockAbove ? 148 : 158;
  const baseCenterR = clockAbove ? 88 : 98;
  const sideCenterOffset = Math.round(
    baseSideOffset + (centerR - baseCenterR) * 0.78 + (sideSize - baseSideSize) * 0.36 + spread
  );

  const topClockFontPx = Math.round((config.showSeconds ? 36 : 46) * clockFactor);
  const topClockExtraH = clockAbove ? Math.round(topClockFontPx * 0.94 + 10) : 0;
  const cityExtraH = cityBelow ? Math.round(20 * cityFontFactor) + 4 : 2;
  const maxCircleR = config.showSideCircles ? Math.max(centerR, sideR) : centerR;
  const baseW = 368;
  const centerY = topClockExtraH + maxCircleR + 2;
  const baseH = centerY + maxCircleR + cityExtraH;
  const centerX = baseW / 2;
  const leftCx = centerX - sideCenterOffset;
  const rightCx = centerX + sideCenterOffset;
  const leftCircleX = leftCx - sideR;
  const rightCircleX = rightCx - sideR;

  const requiredWidth = config.showSideCircles
    ? (sideCenterOffset + sideR) * 2 + 4
    : centerSize + 4;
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
  const showDualDayRing = isMinuteMode && Boolean(config.showDayWithSeconds);
  const usableSweep = isMinuteMode ? 1.0 : 0.875;
  const startRotate = isMinuteMode ? -90 : 112.5;
  const trackLength = circumference * usableSweep;
  const arcLength = Math.max(
    isMinuteMode ? 0 : circumference * 0.02,
    trackLength * progress
  );
  const dotAngleDeg = progress * 360;
  const isWrapping = isMinuteMode && secondsNum === 0;

  // Inner 24h day progress bar (optional alongside seconds ring)
  const dayR = 81.5;
  const dayCircumference = 2 * Math.PI * dayR;
  const dayArcLength = Math.max(dayCircumference * 0.015, dayCircumference * dayProgress);
  const dayDotAngleDeg = dayProgress * 360;

  const fontClass = getFontClass(config.fontId);
  const digitWeightClass = config.thinDigits ? 'font-extralight' : 'font-normal';
  const tempText = weather ? formatTemp(weather.temp, config.tempUnit) : '--°';
  const maxText = weather ? formatTemp(weather.maxTemp, config.tempUnit) : '--°';
  const minText = weather ? formatTemp(weather.minTemp, config.tempUnit) : '--°';
  const cityLabel = weather?.cityName || config.city.name;
  const realTempC = weather?.temp ?? 24;
  const clampedBatt = Math.max(0, Math.min(100, batteryLevel));
  const battZone = getBatteryZoneColor(clampedBatt);

  const condition = resolveWeatherCondition(
    config.weatherEffectMode,
    weather?.weatherCode ?? 2
  );

  const needsCharge = clampedBatt <= 20;
  const showCharge3d = batteryCharging || needsCharge || config.previewChargingAnim;
  const chargeColor = batteryCharging || config.previewChargingAnim ? battZone.main : '#FB7185';
  const battIconHeight = Math.round(46 * iconFactor);
  const thermoHeight = Math.round(48 * iconFactor);
  const weatherIconSize = Math.round((clockAbove ? 38 : 28) * iconFactor);
  const paletteIconSize = Math.round(20 * iconFactor);
  const sunGlowSize = Math.round(142 * Math.max(0.75, Math.min(1.45, iconFactor)) * centerGrow);
  const sunRaysSize = Math.round(124 * Math.max(0.75, Math.min(1.45, iconFactor)) * centerGrow);
  const weatherTopPx = clockAbove ? Math.round(28 * centerGrow) : Math.round(14 * centerGrow);
  const weatherIconCenterY = weatherTopPx + weatherIconSize / 2;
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
  const battActiveColor = battZone.main;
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

  // Horizontal side-by-side placement inside visible side crescents
  const leftCrescentOuterX = leftCx - sideR + 8;
  const leftCrescentInnerX = overlapsCenter ? centerX - centerR - 6 : leftCx + sideR - 8;
  const leftCrescentW = Math.max(54, leftCrescentInnerX - leftCrescentOuterX);
  const rightCrescentInnerX = overlapsCenter ? centerX + centerR + 6 : rightCx - sideR + 8;
  const rightCrescentOuterX = rightCx + sideR - 8;
  const rightCrescentW = Math.max(54, rightCrescentOuterX - rightCrescentInnerX);

  // Expand SVG viewBox horizontally if side circles grow past baseW
  const svgPadX = Math.max(8, Math.ceil((requiredWidth - baseW) / 2) + 8);
  const svgPadY = Math.max(8, Math.ceil(Math.max(0, sideR - centerR)) + 8);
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
        {/* OPTIONAL EXTERNAL GIANT CLOCK ABOVE THE TRIPLE CIRCLES */}
        {clockAbove && (
          <div
            className="pointer-events-none absolute left-0 top-0 z-30 flex w-full items-end justify-center whitespace-nowrap"
            style={{
              height: `${topClockExtraH}px`,
              paddingBottom: '4px',
              color: config.textColor,
              textShadow: '0 2px 14px rgba(0, 0, 0, 0.72)',
            }}
          >
            <div
              className={`${fontClass} ${digitWeightClass} flex items-baseline justify-center leading-[0.88] tracking-[-0.03em] tabular-nums`}
              style={{ fontSize: `${topClockFontPx}px` }}
            >
              <span>{displayHours}</span>
              <span
                className="mx-[0.03em] transition-opacity duration-150"
                style={{ opacity: colonVisible ? 0.94 : 0.22 }}
              >
                :
              </span>
              <span>{minutes}</span>
              {config.showSeconds && (
                <span className="ml-[0.08em] opacity-80" style={{ fontSize: '0.42em' }}>
                  {seconds}
                </span>
              )}
            </div>
          </div>
        )}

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

        {/* LAYER 2: LEFT CIRCLE CONTENT (Larger animated Thermometer BESIDE max/min + Location pin) */}
        {config.showSideCircles && (
          <div
            className="absolute -translate-y-1/2 z-10 flex flex-col justify-between"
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
              className="flex items-center justify-center gap-1 pt-2"
              style={{
                position: 'absolute',
                left: `${Math.round(leftCrescentOuterX - leftCircleX)}px`,
                width: `${Math.round(leftCrescentW)}px`,
                top: '44%',
                transform: 'translateY(-50%)',
              }}
            >
              {config.showIcons3d && (
                <ThermometerIcon
                  tempC={realTempC}
                  height={thermoHeight}
                  animate={config.animIcons3d}
                />
              )}
              <div className="flex flex-col items-start gap-1 text-[12.5px] leading-none tabular-nums">
                <div className="flex items-center gap-1 font-medium">
                  <span>{maxText}</span>
                  <svg className="h-2 w-2 shrink-0 text-amber-400" viewBox="0 0 10 8" fill="currentColor">
                    <path d="M5 0L10 8H0L5 0Z" />
                  </svg>
                </div>
                <div className="flex items-center gap-1 font-light opacity-90">
                  <span>{minText}</span>
                  <svg className="h-2 w-2 shrink-0 text-sky-400" viewBox="0 0 10 8" fill="currentColor">
                    <path d="M5 8L0 0H10L5 8Z" />
                  </svg>
                </div>
              </div>
            </div>

            {interactive ? (
              <button
                type="button"
                onClick={onOpenLocation}
                aria-label="Trocar cidade do clima"
                title="Trocar cidade"
                className="absolute bottom-0 left-0 flex h-[30px] w-full items-center justify-center pb-1 transition-colors hover:opacity-100 opacity-85 cursor-pointer"
                style={{ paddingRight: `${btnShiftPx}px` }}
              >
                <MapPin className="h-[14px] w-[14px]" fill="currentColor" strokeWidth={1.6} />
              </button>
            ) : (
              <div
                aria-hidden="true"
                className="absolute bottom-0 left-0 flex h-[30px] w-full items-center justify-center pb-1 opacity-85"
                style={{ paddingRight: `${btnShiftPx}px` }}
              >
                <MapPin className="h-[14px] w-[14px]" fill="currentColor" strokeWidth={1.6} />
              </div>
            )}
          </div>
        )}

        {/* LAYER 3: RIGHT CIRCLE CONTENT (Percentage BESIDE larger Green/Yellow/Red animated Battery + Palette) */}
        {config.showSideCircles && (
          <div
            className="absolute -translate-y-1/2 z-10 flex flex-col justify-between"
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
              className="flex items-center justify-center gap-1.5 pt-2"
              style={{
                position: 'absolute',
                left: `${Math.round(rightCrescentInnerX - rightCircleX)}px`,
                width: `${Math.round(rightCrescentW)}px`,
                top: '44%',
                transform: 'translateY(-50%)',
              }}
            >
              <span
                className="relative z-10 text-[13px] font-medium leading-none tabular-nums whitespace-nowrap"
                style={{
                  color:
                    showCharge3d && !batteryCharging && !config.previewChargingAnim
                      ? chargeColor
                      : undefined,
                }}
              >
                {clampedBatt}%{batteryCharging ? '⚡' : ''}
              </span>

              <div className="relative flex shrink-0 items-center justify-center">
                {showCharge3d && (
                  <>
                    <span
                      className={`${config.animCharging3d ? 'anim-charge-orbit ' : ''}pointer-events-none absolute left-1/2 top-1/2 rounded-full border-2 border-transparent`}
                      style={{
                        width: `${Math.round(battIconHeight + 8)}px`,
                        height: `${Math.round(battIconHeight + 8)}px`,
                        marginLeft: `-${Math.round((battIconHeight + 8) / 2)}px`,
                        marginTop: `-${Math.round((battIconHeight + 8) / 2)}px`,
                        borderTopColor: chargeColor,
                        borderBottomColor: hexToRgba(chargeColor, 45),
                      }}
                    />
                    {config.animCharging3d && [0, 1, 2].map((idx) => {
                      const sparkSize = Math.max(4, Math.round(5.5 * iconFactor));
                      return (
                        <span
                          key={idx}
                          className="anim-spark-rise pointer-events-none absolute rounded-full"
                          style={{
                            width: `${sparkSize}px`,
                            height: `${sparkSize}px`,
                            backgroundColor: chargeColor,
                            left: `${Math.round(idx * 9 - 2)}px`,
                            top: `${Math.round(battIconHeight * 0.48)}px`,
                            animationDelay: `${idx * 0.45}s`,
                          }}
                        />
                      );
                    })}
                  </>
                )}

                {config.showIcons3d && (
                  <div className={showCharge3d && config.animCharging3d ? 'anim-charge-battery-3d relative z-10' : 'relative z-10'}>
                    <DynamicBatteryIcon
                      level={clampedBatt}
                      charging={batteryCharging || config.previewChargingAnim}
                      height={battIconHeight}
                      animate={config.animIcons3d || (showCharge3d && config.animCharging3d)}
                    />
                  </div>
                )}
              </div>
            </div>

            {interactive ? (
              <button
                type="button"
                onClick={onCyclePalette}
                aria-label="Trocar cor do mostrador"
                title="Trocar cor do mostrador"
                className="absolute bottom-0 left-0 flex w-full items-center justify-center pb-1 transition-opacity hover:opacity-100 opacity-90 cursor-pointer"
                style={{
                  height: `${Math.max(30, paletteIconSize + 10)}px`,
                  paddingLeft: `${btnShiftPx}px`,
                }}
              >
                <Icon3D name="palette" size={paletteIconSize} animate={config.animIcons3d} />
              </button>
            ) : (
              <div
                aria-hidden="true"
                className="absolute bottom-0 left-0 flex w-full items-center justify-center pb-1 opacity-90"
                style={{
                  height: `${Math.max(30, paletteIconSize + 10)}px`,
                  paddingLeft: `${btnShiftPx}px`,
                }}
              >
                <Icon3D name="palette" size={paletteIconSize} animate={config.animIcons3d} />
              </div>
            )}
          </div>
        )}

        {/* LAYER 4: CENTER CIRCLE (Weather FX + Ring + optional inner Day Ring + Clock) */}
        <div
          className="absolute left-1/2 -translate-x-1/2 -translate-y-1/2 z-20 overflow-hidden rounded-full"
          style={{
            top: `${centerY}px`,
            width: `${centerSize}px`,
            height: `${centerSize}px`,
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

            {/* Optional inner 24h day progress bar when enabled alongside seconds ring */}
            {showDualDayRing && (
              <>
                <circle
                  cx="98"
                  cy="98"
                  r={dayR}
                  fill="none"
                  stroke="#FBBF24"
                  strokeOpacity="0.18"
                  strokeWidth="2.1"
                />
                <circle
                  cx="98"
                  cy="98"
                  r={dayR}
                  fill="none"
                  stroke="#FBBF24"
                  strokeWidth="2.6"
                  strokeOpacity="0.9"
                  strokeDasharray={`${dayArcLength} ${dayCircumference}`}
                  strokeLinecap="round"
                  transform="rotate(-90 98 98)"
                />
                <g
                  style={{
                    transform: `rotate(${dayDotAngleDeg}deg)`,
                    transformOrigin: '98px 98px',
                  }}
                >
                  <circle cx="98" cy={98 - dayR} r="4.8" fill="#FBBF24" fillOpacity="0.3" />
                  <circle cx="98" cy={98 - dayR} r="2.7" fill="#FBBF24" />
                </g>
              </>
            )}
          </svg>

          {/* Inner Clock Content */}
          <div
            className="relative z-10 flex h-full flex-col items-center justify-between"
            style={{ paddingTop: `${weatherTopPx}px` }}
          >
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
                      className="truncate font-medium tracking-tight"
                      style={{
                        maxWidth: `${Math.round(152 * centerGrow)}px`,
                        fontSize: `${Math.round(12 * cityFontFactor)}px`,
                        lineHeight: 1.15,
                        textShadow: '0 1px 6px rgba(0, 0, 0, 0.78)',
                      }}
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
                      className="truncate font-medium tracking-tight"
                      style={{
                        maxWidth: `${Math.round(152 * centerGrow)}px`,
                        fontSize: `${Math.round(12 * cityFontFactor)}px`,
                        lineHeight: 1.15,
                        textShadow: '0 1px 6px rgba(0, 0, 0, 0.78)',
                      }}
                    >
                      {cityLabel} | {tempText}
                    </span>
                  )}
                </div>
              )
            ) : (
              <div className="h-[28px]" />
            )}

            {!clockAbove && (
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
            )}

            <div className="flex flex-col items-center w-full">
              {config.showDate && (
                <div
                  className={`flex items-baseline gap-1.5 tracking-[0.06em] opacity-90 ${
                    clockAbove ? 'text-[11.5px] mb-3' : 'text-[10px] mb-2'
                  }`}
                >
                  <span>{weekdayShort}</span>
                  <span
                    className={`${
                      clockAbove ? 'text-[22px]' : 'text-[16px]'
                    } font-light leading-none tabular-nums`}
                  >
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
              top: `${centerY + centerR + 4}px`,
              color: config.textColor,
              textShadow: '0 1px 8px rgba(0, 0, 0, 0.85)',
            }}
          >
            <span
              className="truncate font-medium tracking-tight"
              style={{ fontSize: `${Math.round(13 * cityFontFactor)}px`, lineHeight: 1.15 }}
            >
              {cityLabel} | {tempText}
            </span>
          </div>
        )}
      </div>
    </div>
  );
});
