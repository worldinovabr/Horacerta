import React, { useId } from 'react';
import { getFontClass } from '../data/presets';
import { formatTemp } from '../hooks/useWeather';
import { WeatherData, WidgetConfig } from '../types/widget';
import {
  DynamicBatteryIcon,
  ThermometerIcon,
  getBatteryZoneColor,
} from './DynamicSideIcons';
import { Icon3D } from './Icon3D';
import { WeatherFxLayer, resolveWeatherCondition } from './WeatherFxLayer';
import { hexToRgba } from '../utils/color';
import { getMoonPhase } from '../utils/moonPhase';

export interface ShowcaseWidgetProps {
  config: WidgetConfig;
  now: Date;
  weather: WeatherData | null;
  batteryLevel: number;
  batteryCharging: boolean;
  scale?: number;
  interactive?: boolean;
  onOpenLocation?: () => void;
  onRefreshWeather?: () => void;
}

const WEEKDAYS_SHORT_PT = ['DOM', 'SEG', 'TER', 'QUA', 'QUI', 'SEX', 'SÁB'];
const WEEKDAYS_FULL_PT = [
  'Domingo', 'Segunda', 'Terça', 'Quarta', 'Quinta', 'Sexta', 'Sábado',
];
const MONTHS_SHORT_PT = [
  'JAN', 'FEV', 'MAR', 'ABR', 'MAI', 'JUN',
  'JUL', 'AGO', 'SET', 'OUT', 'NOV', 'DEZ',
];

function lerp(a: number, b: number, t: number): number {
  return a + (b - a) * t;
}

function heatColor(t: number): string {
  const c = Math.max(0, Math.min(1, t));
  if (c < 0.35) {
    const k = c / 0.35;
    return `rgb(${Math.round(lerp(56, 74, k))}, ${Math.round(lerp(189, 222, k))}, ${Math.round(lerp(248, 222, k))})`;
  }
  if (c < 0.68) {
    const k = (c - 0.35) / 0.33;
    return `rgb(${Math.round(lerp(74, 250, k))}, ${Math.round(lerp(222, 204, k))}, ${Math.round(lerp(222, 92, k))})`;
  }
  const k = (c - 0.68) / 0.32;
  return `rgb(${Math.round(lerp(250, 249, k))}, ${Math.round(lerp(204, 115, k))}, ${Math.round(lerp(92, 68, k))})`;
}

function describeArc(
  cx: number,
  cy: number,
  r: number,
  startDeg: number,
  endDeg: number
): string {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const x1 = cx + r * Math.cos(toRad(startDeg));
  const y1 = cy + r * Math.sin(toRad(startDeg));
  const x2 = cx + r * Math.cos(toRad(endDeg));
  const y2 = cy + r * Math.sin(toRad(endDeg));
  const sweep = endDeg - startDeg;
  const largeArc = Math.abs(sweep) > 180 ? 1 : 0;
  const sweepFlag = sweep >= 0 ? 1 : 0;
  return `M ${x1.toFixed(2)} ${y1.toFixed(2)} A ${r.toFixed(2)} ${r.toFixed(2)} 0 ${largeArc} ${sweepFlag} ${x2.toFixed(2)} ${y2.toFixed(2)}`;
}

function tempSeries(count: number, minT: number, curT: number, maxT: number): number[] {
  const span = Math.max(2, maxT - minT);
  const curNorm = Math.max(0.18, Math.min(0.86, (curT - minT) / span));
  return Array.from({ length: count }, (_, i) => {
    const t = i / (count - 1);
    const rise = 0.14 + 0.72 * Math.pow(t, 1.15);
    const wave =
      Math.sin(t * Math.PI * 3.1 - 0.9) * 0.08 +
      Math.cos(t * Math.PI * 5.2 + 0.3) * 0.035;
    const blend = Math.abs(t - 0.48) < 0.2 ? (1 - Math.abs(t - 0.48) / 0.2) * 0.28 : 0;
    return Math.max(0.06, Math.min(0.98, rise * (1 - blend) + curNorm * blend + wave));
  });
}

function smoothPath(pts: { x: number; y: number }[]): string {
  if (pts.length === 0) return '';
  let d = `M ${pts[0].x.toFixed(1)} ${pts[0].y.toFixed(1)}`;
  for (let i = 1; i < pts.length; i++) {
    const prev = pts[i - 1];
    const curr = pts[i];
    const midX = (prev.x + curr.x) / 2;
    d += ` C ${midX.toFixed(1)} ${prev.y.toFixed(1)}, ${midX.toFixed(1)} ${curr.y.toFixed(1)}, ${curr.x.toFixed(1)} ${curr.y.toFixed(1)}`;
  }
  return d;
}

function radarTickColor(deg: number): string {
  // 0 deg = top (emerald), 90 deg = right (amber/yellow), 180 deg = bottom (emerald), 270 deg = left (cyan)
  const sinA = Math.sin((deg * Math.PI) / 180);
  if (sinA >= 0) {
    const k = sinA;
    return `rgb(${Math.round(lerp(74, 250, k))}, ${Math.round(lerp(222, 204, k))}, ${Math.round(lerp(158, 72, k))})`;
  }
  const k = -sinA;
  return `rgb(${Math.round(lerp(74, 56, k))}, ${Math.round(lerp(222, 198, k))}, ${Math.round(lerp(158, 248, k))})`;
}

function buildMoonLitPath(cx: number, cy: number, r: number, phase: number): string {
  if (phase < 0.015 || phase > 0.985) return '';
  if (phase > 0.485 && phase < 0.515) {
    return `M ${cx} ${cy - r} A ${r} ${r} 0 1 1 ${cx} ${cy + r} A ${r} ${r} 0 1 1 ${cx} ${cy - r} Z`;
  }
  const cosP = Math.cos(phase * Math.PI * 2);
  const rx = Math.max(0.01, Math.abs(cosP) * r);
  const waxing = phase < 0.5;
  if (waxing) {
    // Right semicircle lit; terminator sweeps right->left as cosP goes 1 -> -1
    const innerSweep = cosP >= 0 ? 0 : 1;
    return `M ${cx} ${cy - r} A ${r} ${r} 0 0 1 ${cx} ${cy + r} A ${rx.toFixed(2)} ${r} 0 0 ${innerSweep} ${cx} ${cy - r} Z`;
  }
  // Waning: left semicircle lit; terminator sweeps left->right as cosP goes -1 -> 1
  const innerSweep = cosP >= 0 ? 1 : 0;
  return `M ${cx} ${cy - r} A ${r} ${r} 0 0 0 ${cx} ${cy + r} A ${rx.toFixed(2)} ${r} 0 0 ${innerSweep} ${cx} ${cy - r} Z`;
}

function renderMoonSphere(phase: number, size: number, uid: string, animate = false) {
  const r = 10;
  const litD = buildMoonLitPath(12, 12, r, phase);
  const litGradId = `moon-lit-${uid}`;
  const darkGradId = `moon-dark-${uid}`;
  const clipId = `moon-clip-${uid}`;
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      className={`shrink-0 overflow-visible ${animate ? 'anim-moon-glow' : ''}`}
    >
      <defs>
        <radialGradient id={darkGradId} cx="35%" cy="30%" r="75%">
          <stop offset="0%" stopColor="#334155" />
          <stop offset="70%" stopColor="#1E293B" />
          <stop offset="100%" stopColor="#0F172A" />
        </radialGradient>
        <radialGradient id={litGradId} cx="42%" cy="34%" r="70%">
          <stop offset="0%" stopColor="#FFFDF2" />
          <stop offset="55%" stopColor="#F1E7C8" />
          <stop offset="100%" stopColor="#CBB98E" />
        </radialGradient>
        <clipPath id={clipId}>
          <circle cx="12" cy="12" r={r} />
        </clipPath>
      </defs>
      <circle
        cx="12"
        cy="12"
        r={r + 1.4}
        fill="rgba(253, 240, 196, 0.16)"
        className={animate ? 'anim-gauge-pulse' : undefined}
      />
      <circle
        cx="12"
        cy="12"
        r={r}
        fill={`url(#${darkGradId})`}
        stroke="rgba(226, 232, 240, 0.25)"
        strokeWidth="0.6"
      />
      <g clipPath={`url(#${clipId})`}>
        {litD && <path d={litD} fill={`url(#${litGradId})`} />}
        <g opacity={litD ? 0.26 : 0.08}>
          <circle cx="8.6" cy="8.4" r="1.9" fill="#645A47" />
          <circle cx="14.4" cy="9.2" r="2.2" fill="#6E634D" />
          <circle cx="11.2" cy="13.8" r="1.6" fill="#6E634D" />
          <circle cx="15.8" cy="15.2" r="1.5" fill="#5B513E" />
          <circle cx="8.2" cy="14.8" r="1.2" fill="#7C7058" />
          <circle cx="12.2" cy="6.8" r="1.1" fill="#7C7058" />
        </g>
        <circle
          cx="12"
          cy="12"
          r={r}
          fill="none"
          stroke="rgba(255,255,255,0.18)"
          strokeWidth="0.8"
        />
      </g>
    </svg>
  );
}

function renderWindIcon(size: number, uid: string, animate = false, windKmh: number | null = null) {
  const gId = `wind-g-${uid}`;
  const speedSec = Math.max(1.05, Math.min(2.6, 2.5 - ((windKmh ?? 14) / 45) * 1.3));
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      className={`shrink-0 overflow-visible ${animate ? 'anim-wind-gust' : ''}`}
      style={animate ? { animationDuration: `${speedSec.toFixed(2)}s` } : undefined}
    >
      <defs>
        <linearGradient id={gId} x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#93E2FF" />
          <stop offset="55%" stopColor="#38BDF8" />
          <stop offset="100%" stopColor="#2563EB" />
        </linearGradient>
      </defs>
      <path
        d="M3 9 H14.5 A2.6 2.6 0 1 0 12.1 5.4"
        fill="none"
        stroke={`url(#${gId})`}
        strokeWidth="2.1"
        strokeLinecap="round"
        className={animate ? 'anim-wind-stroke' : undefined}
        style={animate ? { animationDuration: `${(speedSec * 0.72).toFixed(2)}s` } : undefined}
      />
      <path
        d="M2.5 13 H18 A2.5 2.5 0 1 0 15.6 9.8"
        fill="none"
        stroke={`url(#${gId})`}
        strokeWidth="2.1"
        strokeLinecap="round"
        opacity="0.95"
        className={animate ? 'anim-wind-stroke' : undefined}
        style={animate ? { animationDuration: `${(speedSec * 0.62).toFixed(2)}s`, animationDelay: '-0.35s' } : undefined}
      />
      <path
        d="M5 17 H12.5 A2.2 2.2 0 1 1 10.6 20.1"
        fill="none"
        stroke={`url(#${gId})`}
        strokeWidth="2"
        strokeLinecap="round"
        opacity="0.82"
        className={animate ? 'anim-wind-stroke' : undefined}
        style={animate ? { animationDuration: `${(speedSec * 0.85).toFixed(2)}s`, animationDelay: '-0.65s' } : undefined}
      />
    </svg>
  );
}

function renderRainProbIcon(size: number, uid: string, animate = false, rainProb: number | null = null) {
  const cId = `rainc-g-${uid}`;
  const prob = rainProb ?? 35;
  const dropSpeed = prob >= 70 ? 0.78 : prob >= 35 ? 0.98 : 1.25;
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      className={`shrink-0 overflow-visible ${animate ? 'anim-icon-gentle' : ''}`}
    >
      <defs>
        <linearGradient id={cId} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#E2E8F0" />
          <stop offset="60%" stopColor="#94A3B8" />
          <stop offset="100%" stopColor="#64748B" />
        </linearGradient>
      </defs>
      <path
        d="M6.8 14.2 H17.4 A3.5 3.5 0 0 0 17.6 7.3 A5.1 5.1 0 0 0 7.9 6.6 A3.8 3.8 0 0 0 6.8 14.2 Z"
        fill={`url(#${cId})`}
        stroke="rgba(255,255,255,0.45)"
        strokeWidth="0.6"
      />
      <line
        x1="8.2" y1="15.8" x2="7.1" y2="18.8"
        stroke="#60A5FA" strokeWidth="1.65" strokeLinecap="round"
        className={animate ? 'anim-raindrop-mini' : undefined}
        style={animate ? { animationDuration: `${dropSpeed}s`, animationDelay: '0s' } : undefined}
      />
      <line
        x1="12.1" y1="16.0" x2="11.0" y2="19.2"
        stroke="#38BDF8" strokeWidth="1.65" strokeLinecap="round"
        className={animate ? 'anim-raindrop-mini' : undefined}
        style={animate ? { animationDuration: `${dropSpeed}s`, animationDelay: `${(-dropSpeed * 0.36).toFixed(2)}s` } : undefined}
      />
      <line
        x1="16.0" y1="15.8" x2="14.9" y2="18.8"
        stroke="#60A5FA" strokeWidth="1.65" strokeLinecap="round"
        className={animate ? 'anim-raindrop-mini' : undefined}
        style={animate ? { animationDuration: `${dropSpeed}s`, animationDelay: `${(-dropSpeed * 0.72).toFixed(2)}s` } : undefined}
      />
    </svg>
  );
}

export const TelemetryStrip: React.FC<{
  weather: WeatherData | null;
  now: Date;
  textColor?: string;
  animate?: boolean;
  iconScale?: number;
  uid?: string;
  compact?: boolean;
}> = ({
  weather,
  now,
  textColor = '#F8FAFC',
  animate = false,
  iconScale = 1,
  uid = 'tel',
  compact = false,
}) => {
  const windKmh =
    typeof weather?.windSpeedKmh === 'number' && Number.isFinite(weather.windSpeedKmh)
      ? Math.round(weather.windSpeedKmh)
      : null;
  const rainProb =
    typeof weather?.rainProbability === 'number' && Number.isFinite(weather.rainProbability)
      ? Math.round(weather.rainProbability)
      : null;
  const moonInfo = getMoonPhase(now);
  const teleScale = Math.min(1.95, Math.max(0.65, iconScale));
  const iconSz = Math.round((compact ? 13 : 14) * teleScale);
  const fontPx = teleScale > 1.55 ? 9.5 : compact ? 10 : 10.5;
  const gapPx = teleScale > 1.5 ? 7 : 11;
  const textStyle: React.CSSProperties = {
    fontSize: `${fontPx}px`,
    color: textColor,
    textShadow: '0 1px 6px rgba(0,0,0,0.85)',
  };
  return (
    <div
      className="pointer-events-none flex max-w-[358px] items-center justify-center whitespace-nowrap select-none overflow-hidden"
      style={{ gap: `${gapPx}px` }}
    >
      <div className="flex items-center gap-1 min-w-0">
        {renderWindIcon(iconSz, `${uid}-tw`, animate, windKmh)}
        <span className="font-medium tabular-nums truncate" style={textStyle}>
          {windKmh !== null ? `${windKmh} km/h` : '-- km/h'}
        </span>
      </div>
      <span className="h-2.5 w-px shrink-0 bg-white/25" />
      <div className="flex items-center gap-1 min-w-0">
        {renderRainProbIcon(iconSz, `${uid}-tr`, animate, rainProb)}
        <span className="font-medium tabular-nums truncate" style={textStyle}>
          {rainProb !== null ? `${rainProb}%` : '--%'}
        </span>
      </div>
      <span className="h-2.5 w-px shrink-0 bg-white/25" />
      <div className="flex items-center gap-1 min-w-0">
        {renderMoonSphere(moonInfo.phase, iconSz, `${uid}-tm`, animate)}
        <span
          className="font-medium truncate max-w-[106px]"
          style={textStyle}
          title={`${moonInfo.label} (${moonInfo.illuminationPct}%)`}
        >
          {moonInfo.label}
        </span>
      </div>
    </div>
  );
};

export const ShowcaseWidget: React.FC<ShowcaseWidgetProps> = React.memo(({
  config,
  now,
  weather,
  batteryLevel,
  batteryCharging,
  scale = 1,
  interactive = true,
  onOpenLocation,
  onRefreshWeather,
}) => {
  const uid = useId().replace(/:/g, '');
  const radarSyncRef = React.useRef<{ cycleSec: number; animOn: boolean; delaySec: number } | null>(null);
  const speedPct = Math.max(25, Math.min(1200, config.radarSpeed ?? 100));
  const radarCycleSec = 60 / (speedPct / 100);
  const radarAnimActive = Boolean(config.animRing);
  if (
    !radarSyncRef.current ||
    Math.abs(radarSyncRef.current.cycleSec - radarCycleSec) > 0.001 ||
    radarSyncRef.current.animOn !== radarAnimActive
  ) {
    const liveNow = new Date();
    const delaySec =
      speedPct === 100
        ? liveNow.getSeconds() + liveNow.getMilliseconds() / 1000
        : (liveNow.getTime() / 1000) % radarCycleSec;
    radarSyncRef.current = { cycleSec: radarCycleSec, animOn: radarAnimActive, delaySec };
  }
  const rawHours = now.getHours();
  const displayHours = config.use24Hour
    ? rawHours.toString()
    : (rawHours % 12 || 12).toString();
  const minutes = now.getMinutes().toString().padStart(2, '0');
  const secondsNum = now.getSeconds();
  const seconds = secondsNum.toString().padStart(2, '0');
  const colonVisible = !config.blinkColon || secondsNum % 2 === 0;
  const dateLabel = `${WEEKDAYS_SHORT_PT[now.getDay()]}. ${now.getDate()} ${MONTHS_SHORT_PT[now.getMonth()]}.`;
  const fullDateLabel = `${WEEKDAYS_FULL_PT[now.getDay()]}, ${now.getDate()} ${MONTHS_SHORT_PT[now.getMonth()].charAt(0)}${MONTHS_SHORT_PT[now.getMonth()].slice(1).toLowerCase()}`;

  const clampedBatt = Math.max(0, Math.min(100, Math.round(batteryLevel)));
  const battZone = getBatteryZoneColor(clampedBatt);
  const battFrac = clampedBatt / 100;
  const isChargingVisual = batteryCharging || Boolean(config.previewChargingAnim);

  const minC = weather?.minTemp ?? 24;
  const curC = weather?.temp ?? 28;
  const maxC = weather?.maxTemp ?? 30;
  const midC = Math.round((minC + maxC) / 2);
  const tempText = weather ? formatTemp(curC, config.tempUnit) : '28°';
  const maxText = weather ? formatTemp(maxC, config.tempUnit) : '30°';
  const minText = weather ? formatTemp(minC, config.tempUnit) : '24°';
  const midText = weather ? formatTemp(midC, config.tempUnit) : '26°';
  const cityLabel = weather?.cityName || config.city.name;
  const tempFrac = Math.max(0.05, Math.min(0.95, (curC - minC) / Math.max(1, maxC - minC)));
  const windKmh =
    typeof weather?.windSpeedKmh === 'number' && Number.isFinite(weather.windSpeedKmh)
      ? Math.round(weather.windSpeedKmh)
      : null;
  const rainProb =
    typeof weather?.rainProbability === 'number' && Number.isFinite(weather.rainProbability)
      ? Math.round(weather.rainProbability)
      : null;
  const moonInfo = getMoonPhase(now);

  const condition = resolveWeatherCondition(
    config.weatherEffectMode,
    weather?.weatherCode ?? 2
  );
  const weatherIconCondition =
    config.weatherEffectMode === 'auto' && (weather?.weatherCode ?? 2) === 2
      ? 'partly'
      : condition;

  const sizeMultiplier =
    config.widgetSize === 'small'
      ? 0.78
      : config.widgetSize === 'medium'
        ? 0.94
        : config.widgetSize === 'large'
          ? 1.12
          : config.widgetSize === 'xlarge'
            ? 1.28
            : 1.0;
  const finalScale = scale * sizeMultiplier;
  const fontClass = getFontClass(config.fontId);
  const digitWeight = config.thinDigits ? 'font-light' : 'font-normal';
  const clockScaleBoost = Math.max(0.75, Math.min(2.6, (config.clockScale ?? 100) / 100));
  const cityFontFactor = Math.max(0.8, Math.min(2.6, (config.cityFontScale ?? 100) / 100));
  const dateFontFactor = Math.min(1.85, cityFontFactor);
  const iconFactor = Math.max(0.6, Math.min(2.2, (config.iconScale ?? 100) / 100));
  const sideSpreadPx = Math.max(0, Math.min(48, config.sideSpread ?? 0));
  const spreadShift = Math.round(sideSpreadPx * 0.42);
  const dayProgress = (now.getHours() * 60 + now.getMinutes()) / 1440;
  const activeRingFrac =
    config.ringMetric === 'battery'
      ? battFrac
      : config.ringMetric === 'day'
        ? dayProgress
        : secondsNum / 60;
  const ringSweepDeg = Math.max(0.5, activeRingFrac * 360);
  const daySweepDeg = Math.max(0.5, dayProgress * 360);
  const showDayInner = Boolean(config.showDayWithSeconds);
  const clockAbove = config.clockPosition === 'above';
  const cityBelow = config.cityPosition === 'below';
  const animIcons = Boolean(config.animIcons3d);
  const animFx = Boolean(config.animWeatherFx);
  const animOn = animIcons || animFx || Boolean(config.animRing);
  const showSides = Boolean(config.showSideCircles);

  const animBatt = animIcons || Boolean(config.animCharging3d);
  const isRadarTelemetry = config.styleMode === 'radarpro' || config.styleMode === 'radarglow';
  const showFooterTelemetry = config.showWeather && !isRadarTelemetry;
  const telemetryFooterH = showFooterTelemetry
    ? Math.round(20 + Math.max(0, iconFactor - 1) * 14)
    : 0;
  const baseW = 368;
  const baseH = 216 + telemetryFooterH;
  const rawOpacityPct = Math.max(0, Math.min(100, config.bgOpacity ?? 26));
  const isFullyClear = rawOpacityPct <= 4;
  const glassOpacity = rawOpacityPct / 100;
  const strokePx = Math.max(0, config.bezelWidth ?? 1.5);
  const fillBase = config.bgColor || '#1C2636';
  const bezelBase = config.bezelColor || '#FFFFFF';
  const dialBorderColor = strokePx <= 0.1 ? 'transparent' : hexToRgba(bezelBase, isFullyClear ? 52 : 68);
  const dialFillCenter = isFullyClear ? 'rgba(0,0,0,0)' : hexToRgba(fillBase, Math.min(96, Math.round(rawOpacityPct * 0.92)));
  const dialFillOuter = isFullyClear ? 'rgba(0,0,0,0)' : hexToRgba(fillBase, Math.min(100, Math.round(rawOpacityPct * 1.05)));

  const renderClock = (fontSizePx: number, extraStyle?: React.CSSProperties) => (
    <div
      className={`${fontClass} ${digitWeight} flex items-baseline leading-none tracking-[-0.03em] tabular-nums select-none whitespace-nowrap`}
      style={{
        fontSize: `${Math.round(fontSizePx)}px`,
        color: config.textColor || '#F8FAFC',
        textShadow: '0 2px 16px rgba(0, 0, 0, 0.58)',
        ...extraStyle,
      }}
    >
      <span>{displayHours}</span>
      <span style={{ opacity: colonVisible ? 0.94 : 0.2 }} className="mx-[0.025em]">
        :
      </span>
      <span>{minutes}</span>
      {config.showSeconds && (
        <span className="ml-[0.08em] opacity-75" style={{ fontSize: '0.4em' }}>
          {seconds}
        </span>
      )}
    </div>
  );

  const fitTextPx = (text: string, targetPx: number, maxWidthPx: number, minPx = 8) => {
    const estW = Math.max(1, text.length * targetPx * 0.56);
    if (estW <= maxWidthPx) return Math.round(targetPx);
    return Math.max(minPx, Math.floor((targetPx * maxWidthPx) / estW));
  };

  const renderWeatherPill = (
    size = 30,
    textPx = 13.5,
    stackVertical = false,
    maxWidthPx = 126
  ) => {
    const labelStr = `${cityLabel} | ${tempText}`;
    const iconSz = Math.round(size * Math.min(1.95, Math.max(0.65, iconFactor)));
    const textBudget = stackVertical
      ? maxWidthPx
      : Math.max(48, maxWidthPx - (config.showIcons3d ? iconSz + 8 : 0));
    const fittedPx = fitTextPx(labelStr, textPx * cityFontFactor, textBudget, 8);
    const content = (
      <div
        className={`flex max-w-full ${
          stackVertical ? 'flex-col items-center gap-0.5' : 'flex-row items-center gap-1.5'
        }`}
        style={{ maxWidth: `${maxWidthPx}px` }}
      >
        {config.showIcons3d && (
          <div className={`shrink-0 ${animIcons ? 'anim-icon-gentle' : ''}`}>
            <Icon3D name="weather" weatherCondition={weatherIconCondition} size={iconSz} animate={animIcons} />
          </div>
        )}
        <span
          className="block truncate font-medium tracking-tight"
          style={{
            maxWidth: `${textBudget}px`,
            fontSize: `${fittedPx}px`,
            color: config.textColor || '#F8FAFC',
            textShadow: '0 1px 10px rgba(0, 0, 0, 0.82)',
          }}
        >
          {labelStr}
        </span>
      </div>
    );
    if (!interactive) return content;
    return (
      <button
        type="button"
        onClick={onRefreshWeather ?? onOpenLocation}
        className="max-w-full cursor-pointer transition-opacity hover:opacity-100 opacity-95"
      >
        {content}
      </button>
    );
  };

  // Realistic 3D frosted glass card that cleanly strips fill/sheen/border when bgOpacity=0
  const renderGlassCard = (children: React.ReactNode, accentEdges = true) => (
    <div
      className="relative h-full w-full overflow-hidden rounded-[22px]"
      style={
        isFullyClear
          ? {
              border:
                strokePx > 0.1
                  ? `${Math.min(4, strokePx).toFixed(1)}px solid ${dialBorderColor}`
                  : 'none',
            }
          : {
              background: `linear-gradient(148deg, ${hexToRgba(fillBase, Math.round(rawOpacityPct * 0.85))} 0%, ${hexToRgba(fillBase, Math.min(96, Math.round(rawOpacityPct * 0.98)))} 52%, rgba(10, 14, 22, ${Math.min(0.92, glassOpacity * 1.02).toFixed(2)}) 100%)`,
              border:
                strokePx > 0.1
                  ? `${Math.min(5, strokePx).toFixed(1)}px solid ${dialBorderColor}`
                  : 'none',
              boxShadow:
                '0 18px 42px rgba(0, 0, 0, 0.48), inset 0 1.5px 0 rgba(255, 255, 255, 0.28), inset 0 -1.5px 0 rgba(0, 0, 0, 0.36)',
              backdropFilter: 'blur(10px)',
              WebkitBackdropFilter: 'blur(10px)',
            }
      }
    >
      {!isFullyClear && (
        <>
          <div
            className="pointer-events-none absolute inset-x-0 top-0 h-[44%]"
            style={{
              background:
                'linear-gradient(180deg, rgba(255,255,255,0.16) 0%, rgba(255,255,255,0.03) 65%, rgba(255,255,255,0) 100%)',
            }}
          />
          {animOn && (
            <div
              className="anim-glass-sheen pointer-events-none absolute -top-6 h-[150%] w-24"
              style={{
                background:
                  'linear-gradient(90deg, rgba(255,255,255,0) 0%, rgba(255,255,255,0.18) 50%, rgba(255,255,255,0) 100%)',
              }}
            />
          )}
          {accentEdges && (
            <>
              <div
                className="pointer-events-none absolute -left-8 -top-8 h-24 w-48 rounded-full blur-2xl"
                style={{ background: 'rgba(56, 189, 248, 0.28)' }}
              />
              <div
                className="pointer-events-none absolute -bottom-10 right-2 h-24 w-48 rounded-full blur-2xl"
                style={{ background: 'rgba(251, 191, 36, 0.24)' }}
              />
            </>
          )}
        </>
      )}
      {config.showWeather && (
        <WeatherFxLayer
          condition={condition}
          animate={animFx}
          variant="card"
          sunTopPx={-46}
          sunSizePx={195}
          rainScale={1.0}
          showBackdrop={!isFullyClear}
        />
      )}
      {children}
    </div>
  );

  let body: React.ReactNode;

  if (config.styleMode === 'gauges') {
    const tempDeg = 228 - tempFrac * 150;
    const battDeg = -48 + battFrac * 150;
    const secSweep = (secondsNum / 60) * 360;
    const tColor = heatColor(tempFrac);
    const bColor = battZone.main;
    body = (
      <div className="relative h-full w-full overflow-hidden rounded-[24px]">
        {/* Ambient weather backdrop behind & softly around the metallic dials */}
        {config.showWeather && (
          <WeatherFxLayer
            condition={condition}
            animate={animFx}
            variant="wide"
            sunTopPx={-24}
            sunSizePx={190}
            rainScale={0.95}
            showBackdrop={false}
          />
        )}
        <svg className="relative z-10 h-full w-full overflow-visible" viewBox="0 0 368 216">
          <defs>
            <linearGradient id={`tg-${uid}`} x1="0" y1="1" x2="0" y2="0">
              <stop offset="0%" stopColor="#38BDF8" />
              <stop offset="55%" stopColor="#FDE68A" />
              <stop offset="100%" stopColor="#FB7185" />
            </linearGradient>
            <linearGradient id={`bg-${uid}`} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="#EF4444" />
              <stop offset="50%" stopColor="#FACC15" />
              <stop offset="100%" stopColor="#22C55E" />
            </linearGradient>
            <radialGradient id={`gc-${uid}`} cx="50%" cy="22%" r="76%">
              <stop offset="0%" stopColor={dialFillCenter} />
              <stop offset="100%" stopColor={dialFillOuter} />
            </radialGradient>
            <linearGradient id={`rim-${uid}`} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor={dialBorderColor} />
              <stop offset="50%" stopColor={strokePx <= 0.1 ? 'transparent' : hexToRgba(bezelBase, 24)} />
              <stop offset="100%" stopColor={dialBorderColor} />
            </linearGradient>
            <mask id={`gm-${uid}`}>
              <rect x="0" y="0" width="368" height="216" fill="white" />
              <circle cx="184" cy="96" r="72" fill="black" />
            </mask>
          </defs>

          {showSides && (
          <g mask={`url(#gm-${uid})`}>
            {/* Left Temperature Gauge Dial (3D metallic bevel) */}
            <g transform={`translate(${-spreadShift} 0)`}>
            <circle cx="76" cy="96" r="68" fill={isFullyClear ? 'none' : `url(#gc-${uid})`} stroke={strokePx > 0.1 ? `url(#rim-${uid})` : 'none'} strokeWidth={Math.min(4.5, strokePx || 0)} />
            <circle cx="76" cy="96" r="64.5" fill="none" stroke="rgba(255,255,255,0.12)" strokeWidth="0.9" />
            <path d={describeArc(76, 96, 56, 112, 248)} fill="none" stroke={`url(#tg-${uid})`} strokeWidth="5.2" strokeLinecap="round" opacity="0.22" />
            <path d={describeArc(76, 96, 56, 112, 112 + tempFrac * 136)} fill="none" stroke={`url(#tg-${uid})`} strokeWidth="4.6" strokeLinecap="round" />
            {Array.from({ length: 24 }, (_, i) => {
              const a = ((112 + (i / 23) * 136) * Math.PI) / 180;
              const major = i % 6 === 0;
              const r1 = major ? 45 : 49;
              const r2 = 53;
              return (
                <line
                  key={i}
                  x1={76 + r1 * Math.cos(a)}
                  y1={96 + r1 * Math.sin(a)}
                  x2={76 + r2 * Math.cos(a)}
                  y2={96 + r2 * Math.sin(a)}
                  stroke="rgba(255,255,255,0.58)"
                  strokeWidth={major ? 1.5 : 0.75}
                />
              );
            })}
            <text x="64" y="48" fill="#FCA5A5" fontSize="10" fontWeight="600" textAnchor="middle">{maxText} ▲</text>
            <text x="48" y="99" fill="#E2E8F0" fontSize="9.5" textAnchor="middle">{midText}</text>
            <text x="62" y="143" fill="#7DD3FC" fontSize="10" fontWeight="500" textAnchor="middle">{minText}</text>
            <g className={animOn ? 'anim-needle-breathe' : ''} style={{ transformOrigin: '76px 96px' }}>
              <g transform={`rotate(${tempDeg - 90} 76 96)`}>
                <line x1="76" y1="96" x2="76" y2="45" stroke={tColor} strokeWidth="4.8" strokeLinecap="round" opacity="0.34" />
                <line x1="76" y1="96" x2="76" y2="45" stroke={tColor} strokeWidth="2.8" strokeLinecap="round" />
                <line x1="76" y1="96" x2="76" y2="47" stroke="#FFFFFF" strokeWidth="1.0" strokeLinecap="round" opacity="0.9" />
              </g>
            </g>
            <circle cx="76" cy="96" r="8" fill={tColor} opacity="0.36" className={animOn ? 'anim-gauge-pulse' : ''} />
            <circle cx="76" cy="96" r="4.4" fill="#FFFFFF" stroke={tColor} strokeWidth="2" />
            </g>

            {/* Right Battery Gauge Dial (3D metallic bevel) */}
            <g transform={`translate(${spreadShift} 0)`}>
            <circle cx="292" cy="96" r="68" fill={isFullyClear ? 'none' : `url(#gc-${uid})`} stroke={strokePx > 0.1 ? `url(#rim-${uid})` : 'none'} strokeWidth={Math.min(4.5, strokePx || 0)} />
            <circle cx="292" cy="96" r="64.5" fill="none" stroke="rgba(255,255,255,0.12)" strokeWidth="0.9" />
            <path d={describeArc(292, 96, 56, -68, 68)} fill="none" stroke={`url(#bg-${uid})`} strokeWidth="5.2" strokeLinecap="round" opacity="0.2" />
            <path d={describeArc(292, 96, 56, -68, -68 + battFrac * 136)} fill="none" stroke={bColor} strokeWidth="4.6" strokeLinecap="round" />
            {Array.from({ length: 24 }, (_, i) => {
              const a = ((-68 + (i / 23) * 136) * Math.PI) / 180;
              const major = i % 6 === 0;
              const r1 = major ? 45 : 49;
              const r2 = 53;
              return (
                <line
                  key={i}
                  x1={292 + r1 * Math.cos(a)}
                  y1={96 + r1 * Math.sin(a)}
                  x2={292 + r2 * Math.cos(a)}
                  y2={96 + r2 * Math.sin(a)}
                  stroke="rgba(255,255,255,0.58)"
                  strokeWidth={major ? 1.5 : 0.75}
                />
              );
            })}
            <text x="303" y="48" fill="#E2E8F0" fontSize="9" textAnchor="middle">0%</text>
            <text x="322" y="99" fill="#E2E8F0" fontSize="9" textAnchor="middle">50%</text>
            <text x="302" y="143" fill="#E2E8F0" fontSize="9" textAnchor="middle">100%</text>
            <text x="292" y="79" fill={bColor} fontSize="14.5" fontWeight="600" textAnchor="middle">{clampedBatt}%{isChargingVisual ? '⚡' : ''}</text>
            <g className={animBatt ? 'anim-needle-breathe' : ''} style={{ transformOrigin: '292px 96px', animationDelay: '-1.2s' }}>
              <g transform={`rotate(${battDeg + 90} 292 96)`}>
                <line x1="292" y1="96" x2="292" y2="45" stroke={bColor} strokeWidth="4.8" strokeLinecap="round" opacity="0.34" />
                <line x1="292" y1="96" x2="292" y2="45" stroke={bColor} strokeWidth="2.8" strokeLinecap="round" />
                <line x1="292" y1="96" x2="292" y2="47" stroke="#FFFFFF" strokeWidth="1.0" strokeLinecap="round" opacity="0.92" />
              </g>
            </g>
            <circle cx="292" cy="96" r="8" fill={bColor} opacity="0.36" className={animBatt ? 'anim-gauge-pulse' : ''} />
            <circle cx="292" cy="96" r="4.4" fill="#FFFFFF" stroke={bColor} strokeWidth="2" />
            </g>
          </g>
          )}

          {/* Center Analog-Digital Chronometer Ring with specular bezel */}
          <circle cx="184" cy="96" r="72" fill={isFullyClear ? 'none' : `url(#gc-${uid})`} stroke={strokePx > 0.1 ? `url(#rim-${uid})` : 'none'} strokeWidth={Math.min(5, strokePx || 0)} />
          <circle cx="184" cy="96" r="68.5" fill="none" stroke="rgba(255,255,255,0.14)" strokeWidth="0.9" />
          <path d={describeArc(184, 96, 67.5, -90, -90 + ringSweepDeg)} fill="none" stroke={config.accentColor} strokeWidth="5.4" strokeLinecap="round" opacity="0.24" />
          <path d={describeArc(184, 96, 67.5, -90, -90 + ringSweepDeg)} fill="none" stroke={config.accentColor} strokeWidth="2.8" strokeLinecap="round" />
          {showDayInner && (
            <>
              <circle cx="184" cy="96" r="56.5" fill="none" stroke="rgba(245,158,11,0.18)" strokeWidth="2.0" />
              <path d={describeArc(184, 96, 56.5, -90, -90 + daySweepDeg)} fill="none" stroke="#F59E0B" strokeWidth="2.3" strokeLinecap="round" />
            </>
          )}
          {Array.from({ length: 48 }, (_, i) => {
            const a = ((i / 48) * 360 * Math.PI) / 180;
            const major = i % 12 === 0;
            const r1 = major ? 58 : 62;
            const r2 = 66;
            return (
              <line
                key={i}
                x1={184 + r1 * Math.cos(a)}
                y1={96 + r1 * Math.sin(a)}
                x2={184 + r2 * Math.cos(a)}
                y2={96 + r2 * Math.sin(a)}
                stroke={major ? 'rgba(255,255,255,0.9)' : 'rgba(255,255,255,0.34)'}
                strokeWidth={major ? 1.8 : 0.8}
              />
            );
          })}
          {/* Specular glass arc across upper center dial */}
          <path d={describeArc(184, 96, 60, -145, -35)} fill="none" stroke="rgba(255,255,255,0.22)" strokeWidth="2.2" strokeLinecap="round" />
        </svg>

        {/* Animated 3D thermometer & battery icons inside side dials */}
        {showSides && config.showIcons3d && (
          <>
            <div className="pointer-events-none absolute top-[118px] z-20" style={{ left: `${64 - spreadShift}px` }}>
              <ThermometerIcon tempC={curC} height={Math.round(28 * Math.min(1.9, Math.max(0.65, iconFactor)))} animate={animIcons} />
            </div>
            <div className="pointer-events-none absolute top-[116px] z-20" style={{ right: `${66 - spreadShift}px` }}>
              <DynamicBatteryIcon
                level={clampedBatt}
                charging={isChargingVisual}
                height={Math.round(26 * Math.min(1.9, Math.max(0.65, iconFactor)))}
                animate={animBatt}
              />
            </div>
          </>
        )}

        {clockAbove ? (
          <>
            <div className="pointer-events-none absolute inset-x-0 top-[2px] z-20 flex justify-center">
              {renderClock(Math.min(72, 40 * clockScaleBoost), { fontWeight: 500 })}
            </div>
            <div className="pointer-events-none absolute left-1/2 top-[96px] z-20 -translate-x-1/2 -translate-y-1/2 flex flex-col items-center gap-1">
              {config.showDate && (
                <span
                  className="font-medium tracking-[0.09em] text-slate-200/92"
                  style={{ fontSize: `${Math.round(11 * dateFontFactor)}px` }}
                >
                  {dateLabel}
                </span>
              )}
              {config.showWeather && !cityBelow && (
                <div className="pointer-events-auto">{renderWeatherPill(24, 11.5, true, 108)}</div>
              )}
            </div>
          </>
        ) : (
          <div className="pointer-events-none absolute left-1/2 top-[94px] z-20 -translate-x-1/2 -translate-y-1/2 flex flex-col items-center">
            {renderClock(Math.min(72, 44 * clockScaleBoost), { fontWeight: 500 })}
            {config.showDate && (
              <span
                className="mt-1.5 font-medium tracking-[0.09em] text-slate-200/90"
                style={{ fontSize: `${Math.round(10.5 * dateFontFactor)}px` }}
              >
                {dateLabel}
              </span>
            )}
            {config.showWeather && !cityBelow && (
              <div className="pointer-events-auto mt-1">{renderWeatherPill(20, 10.5, false, 116)}</div>
            )}
          </div>
        )}

        {config.showWeather && cityBelow && (
          <div className="absolute bottom-1 left-1/2 z-20 flex max-w-[344px] -translate-x-1/2 items-center justify-center">
            {renderWeatherPill(28, 14.5, false, 336)}
          </div>
        )}
      </div>
    );
  } else if (config.styleMode === 'matrix') {
    const cols = 30;
    const rows = 9;
    const vals = tempSeries(cols, minC, curC, maxC);
    const minIdx = vals.indexOf(Math.min(...vals));
    const maxIdx = vals.indexOf(Math.max(...vals));
    const midIdx = Math.round(cols * 0.48);
    body = renderGlassCard(
      <div className="relative z-10 flex h-full w-full p-4 gap-3">
        <div className="flex flex-1 flex-col justify-between min-w-0">
          <div className="flex items-start justify-between gap-2">
            <div>
              {renderClock(Math.min(82, 52 * clockScaleBoost), { fontWeight: 500, letterSpacing: '-0.03em' })}
              {config.showDate && (
                <div
                  className="mt-1 font-medium tracking-[0.08em] text-slate-200/90"
                  style={{ fontSize: `${Math.round(11 * dateFontFactor)}px` }}
                >
                  {dateLabel}
                </div>
              )}
            </div>
            <div className="pt-0.5 flex items-center gap-1.5 max-w-[138px]">
              {config.showIcons3d && (
                <ThermometerIcon tempC={curC} height={Math.round(30 * Math.min(1.9, Math.max(0.65, iconFactor)))} animate={animIcons} />
              )}
              {renderWeatherPill(38, 12.2, true, 104)}
            </div>
          </div>

          <div className="relative flex-1 pt-2">
            <svg className="h-full w-full overflow-visible" viewBox="0 0 280 98">
              <text x="2" y="22" fill="rgba(226,232,240,0.58)" fontSize="8">{maxText}</text>
              <text x="2" y="54" fill="rgba(226,232,240,0.58)" fontSize="8">{midText}</text>
              <text x="2" y="86" fill="rgba(226,232,240,0.58)" fontSize="8">{minText}</text>
              {Array.from({ length: cols }, (_, c) => {
                const filled = Math.max(1, Math.round(vals[c] * rows));
                const colColor = heatColor(c / (cols - 1));
                return Array.from({ length: rows }, (_, r) => {
                  const active = r < filled;
                  const isTop = active && r === filled - 1;
                  const x = 22 + c * 8.5;
                  const y = 84 - r * 7.8;
                  return (
                    <rect
                      key={`${c}-${r}`}
                      x={x}
                      y={y}
                      width="6.2"
                      height="5.6"
                      rx="1.3"
                      className={animOn && isTop && c % 4 === 0 ? 'anim-led-pulse' : ''}
                      fill={active ? colColor : 'rgba(255,255,255,0.06)'}
                      opacity={active ? 0.38 + (r / rows) * 0.62 : 1}
                    />
                  );
                });
              })}
              {[
                { idx: minIdx, label: `${minText} ▼`, color: '#38BDF8' },
                { idx: midIdx, label: tempText, color: '#FDE047' },
                { idx: maxIdx, label: `${maxText} ▲`, color: '#FB923C' },
              ].map((m) => {
                const px = 25 + m.idx * 8.5;
                const py = 86 - Math.round(vals[m.idx] * rows) * 7.8;
                return (
                  <g key={m.label}>
                    <circle cx={px} cy={py} r="5.6" fill={m.color} opacity="0.34" className={animOn ? 'anim-gauge-pulse' : ''} />
                    <circle cx={px} cy={py} r="2.7" fill="#FFFFFF" stroke={m.color} strokeWidth="1.5" />
                    <text x={px} y={Math.max(10, py - 9)} fill={m.color} fontSize="10" fontWeight="600" textAnchor="middle">
                      {m.label}
                    </text>
                  </g>
                );
              })}
            </svg>
          </div>
        </div>

        {/* Right 3D liquid glass battery capsule + animated icon */}
        {showSides && (
        <div
          className="flex w-10 shrink-0 flex-col items-center justify-between border-l border-white/15 pl-3"
          style={{ marginLeft: `${Math.round(spreadShift * 0.45)}px` }}
        >
          <div className="text-[11px] font-semibold tabular-nums" style={{ color: battZone.main }}>
            {clampedBatt}%
          </div>
          <div className="relative h-28 w-4 overflow-hidden rounded-full border border-white/35 bg-black/45 p-0.5 shadow-[inset_0_2px_6px_rgba(0,0,0,0.65)]">
            <div
              className={`absolute bottom-0.5 left-0.5 right-0.5 overflow-hidden rounded-full ${animBatt ? 'anim-batt-liquid' : ''}`}
              style={{
                height: `calc(${Math.max(10, clampedBatt)}% - 4px)`,
                background: `linear-gradient(180deg, ${battZone.light} 0%, ${battZone.main} 55%, ${battZone.deep} 100%)`,
                boxShadow: `0 0 14px ${battZone.main}`,
              }}
            >
              {animBatt && (
                <div
                  className="anim-liquid-shimmer h-2 w-full"
                  style={{ background: 'linear-gradient(90deg, transparent, rgba(255,255,255,0.65), transparent)' }}
                />
              )}
            </div>
            {/* Vertical glossy glass reflection */}
            <div className="pointer-events-none absolute left-[2px] top-1 bottom-1 w-[2px] rounded-full bg-white/40" />
          </div>
          {config.showIcons3d ? (
            <DynamicBatteryIcon
              level={clampedBatt}
              charging={isChargingVisual}
              height={Math.round(22 * Math.min(1.85, Math.max(0.65, iconFactor)))}
              animate={animBatt}
            />
          ) : (
            <div className="text-[9px] text-slate-300/80">{isChargingVisual ? '⚡' : 'BAT'}</div>
          )}
        </div>
        )}
      </div>
    );
  } else if (config.styleMode === 'waves') {
    const pts = tempSeries(18, minC, curC, maxC);
    const makeWave = (offsetY: number, amp: number) =>
      pts.map((v, i) => ({ x: 50 + (i / (pts.length - 1)) * 224, y: 84 - v * amp + offsetY }));
    const w1 = makeWave(-8, 48);
    const w2 = makeWave(4, 38);
    const w3 = makeWave(14, 28);
    const d1 = smoothPath(w1);
    const d2 = smoothPath(w2);
    const d3 = smoothPath(w3);
    const segs = 20;
    const filledSegs = Math.round(battFrac * segs);
    body = renderGlassCard(
      <div className="relative z-10 flex h-full w-full p-4 gap-3">
        <div className="flex flex-1 flex-col justify-between min-w-0">
          <div className="flex items-start justify-between gap-2">
            <div>
              {renderClock(Math.min(82, 52 * clockScaleBoost), { fontWeight: 400 })}
              {config.showDate && (
                <div
                  className="mt-1 font-medium tracking-[0.08em] text-slate-200/90"
                  style={{ fontSize: `${Math.round(11 * dateFontFactor)}px` }}
                >
                  {dateLabel}
                </div>
              )}
            </div>
            <div className="pt-0.5 max-w-[126px]">{renderWeatherPill(40, 12.5, true, 122)}</div>
          </div>

          <div className="relative flex items-end gap-2 pt-2">
            <div className="flex flex-col items-center gap-1 pb-2 shrink-0">
              {config.showIcons3d && (
                <ThermometerIcon tempC={curC} height={Math.round(36 * Math.min(1.85, Math.max(0.65, iconFactor)))} animate={animIcons} />
              )}
              <div className="text-[10px] font-semibold leading-tight text-amber-300">{maxText} ▲</div>
              <div className="text-[10px] font-medium leading-tight text-sky-300">{minText} ▼</div>
            </div>
            <svg className={`h-[94px] flex-1 overflow-visible ${animOn ? 'anim-wave-drift' : ''}`} viewBox="48 16 232 82">
              <defs>
                <linearGradient id={`wg1-${uid}`} x1="0" y1="0" x2="1" y2="0">
                  <stop offset="0%" stopColor="#FB7185" />
                  <stop offset="55%" stopColor="#F59E0B" />
                  <stop offset="100%" stopColor="#FDE047" />
                </linearGradient>
                <linearGradient id={`wf1-${uid}`} x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor="rgba(251,146,60,0.4)" />
                  <stop offset="100%" stopColor="rgba(251,146,60,0)" />
                </linearGradient>
                <linearGradient id={`wf2-${uid}`} x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor="rgba(52,211,153,0.34)" />
                  <stop offset="100%" stopColor="rgba(52,211,153,0)" />
                </linearGradient>
                <linearGradient id={`wf3-${uid}`} x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor="rgba(56,189,248,0.38)" />
                  <stop offset="100%" stopColor="rgba(56,189,248,0)" />
                </linearGradient>
              </defs>
              <line x1="50" y1="32" x2="274" y2="32" stroke="rgba(255,255,255,0.09)" />
              <line x1="50" y1="58" x2="274" y2="58" stroke="rgba(255,255,255,0.09)" />
              <line x1="50" y1="84" x2="274" y2="84" stroke="rgba(255,255,255,0.12)" />

              <path d={`${d1} L 274 96 L 50 96 Z`} fill={`url(#wf1-${uid})`} />
              <path d={d1} fill="none" stroke={`url(#wg1-${uid})`} strokeWidth="5.4" strokeLinecap="round" opacity="0.22" />
              <path d={d1} fill="none" stroke={`url(#wg1-${uid})`} strokeWidth="2.6" strokeLinecap="round" />

              <path d={`${d2} L 274 96 L 50 96 Z`} fill={`url(#wf2-${uid})`} />
              <path d={d2} fill="none" stroke="#34D399" strokeWidth="2.1" strokeLinecap="round" opacity="0.92" />

              <path d={`${d3} L 274 96 L 50 96 Z`} fill={`url(#wf3-${uid})`} />
              <path d={d3} fill="none" stroke="#38BDF8" strokeWidth="2.1" strokeLinecap="round" />

              <circle cx={w1[w1.length - 3].x} cy={w1[w1.length - 3].y} r="6" fill="#FDE047" opacity="0.3" className={animOn ? 'anim-gauge-pulse' : ''} />
              <circle cx={w1[w1.length - 3].x} cy={w1[w1.length - 3].y} r="3.2" fill="#FFFFFF" stroke="#FDE047" strokeWidth="1.4" />
              <text x={w1[w1.length - 3].x} y={w1[w1.length - 3].y - 9} fill="#FDBA74" fontSize="9.5" fontWeight="600" textAnchor="middle">{maxText} ▲</text>
              <circle cx={w3[2].x} cy={w3[2].y} r="5.5" fill="#38BDF8" opacity="0.3" className={animOn ? 'anim-gauge-pulse' : ''} />
              <circle cx={w3[2].x} cy={w3[2].y} r="3.0" fill="#FFFFFF" stroke="#38BDF8" strokeWidth="1.4" />
              <text x={w3[2].x} y={w3[2].y + 13} fill="#7DD3FC" fontSize="9.5" fontWeight="500" textAnchor="middle">{minText} ▼</text>
            </svg>
          </div>
        </div>

        {/* Right vertical segmented 3D LED battery bar + animated icon */}
        {showSides && (
        <div
          className="flex w-10 shrink-0 flex-col items-center justify-between pl-1"
          style={{ marginLeft: `${Math.round(spreadShift * 0.45)}px` }}
        >
          <div className="text-[10.5px] font-semibold tabular-nums" style={{ color: battZone.main }}>{clampedBatt}%</div>
          <div className="flex h-[118px] w-5 flex-col-reverse gap-[2.5px] rounded-md border border-white/25 bg-black/40 p-1 shadow-[inset_0_2px_6px_rgba(0,0,0,0.55)]">
            {Array.from({ length: segs }, (_, i) => {
              const on = i < filledSegs;
              const isPeak = on && i === filledSegs - 1;
              const segCol = i < 6 ? '#EF4444' : i < 13 ? '#FACC15' : '#22C55E';
              return (
                <div
                  key={i}
                  className={`flex-1 rounded-[1px] ${animBatt && isPeak ? 'anim-led-pulse' : ''}`}
                  style={{
                    backgroundColor: on ? segCol : 'rgba(255,255,255,0.1)',
                    boxShadow: isPeak ? `0 0 10px ${segCol}` : undefined,
                  }}
                />
              );
            })}
          </div>
          {config.showIcons3d && (
            <DynamicBatteryIcon
              level={clampedBatt}
              charging={isChargingVisual}
              height={Math.round(22 * Math.min(1.85, Math.max(0.65, iconFactor)))}
              animate={animBatt}
            />
          )}
        </div>
        )}
      </div>
    );
  } else if (config.styleMode === 'radar') {
    const wavePts = Array.from({ length: 64 }, (_, i) => {
      const a = (i / 64) * Math.PI * 2;
      const rad = 52 + Math.sin(a * 5 + 0.5) * 6 + Math.cos(a * 8) * 3.5;
      return `${(184 + rad * Math.cos(a)).toFixed(1)},${(108 + rad * Math.sin(a)).toFixed(1)}`;
    }).join(' ');
    const segs = 14;
    const filledSegs = Math.round(battFrac * segs);
    body = (
      <div className="relative h-full w-full overflow-hidden rounded-[24px]">
        {config.showWeather && (
          <WeatherFxLayer
            condition={condition}
            animate={animFx}
            variant="wide"
            sunTopPx={-24}
            sunSizePx={195}
            rainScale={1.0}
            showBackdrop={false}
          />
        )}
        <svg className="relative z-10 h-full w-full overflow-visible" viewBox="0 0 368 216">
          <defs>
            <linearGradient id={`rg-${uid}`} x1="0" y1="0" x2="1" y2="1">
              <stop offset="0%" stopColor={config.accentColor || '#38BDF8'} />
              <stop offset="55%" stopColor="#5EEAD4" />
              <stop offset="100%" stopColor="#F59E0B" />
            </linearGradient>
            <linearGradient id={`rt-${uid}`} x1="0" y1="1" x2="0" y2="0">
              <stop offset="0%" stopColor="#38BDF8" />
              <stop offset="55%" stopColor="#FBBF24" />
              <stop offset="100%" stopColor="#FB7185" />
            </linearGradient>
            <radialGradient id={`rfill-${uid}`} cx="50%" cy="30%" r="72%">
              <stop offset="0%" stopColor={dialFillCenter} />
              <stop offset="100%" stopColor={dialFillOuter} />
            </radialGradient>
          </defs>

          {/* Left curved vertical thermal arc */}
          {showSides && (
            <g transform={`translate(${-Math.round(spreadShift * 0.6)} 0)`}>
              <path d={describeArc(152, 108, 108, 152, 208)} fill="none" stroke={`url(#rt-${uid})`} strokeWidth="6.2" strokeLinecap="round" opacity="0.22" />
              <path d={describeArc(152, 108, 108, 208 - tempFrac * 56, 208)} fill="none" stroke={`url(#rt-${uid})`} strokeWidth="5.8" strokeLinecap="round" />
              <text x="64" y="47" fill="#FCA5A5" fontSize="11" fontWeight="600" textAnchor="middle">{maxText} ▲</text>
              <text x="64" y="177" fill="#7DD3FC" fontSize="11" fontWeight="600" textAnchor="middle">{minText} ▼</text>
            </g>
          )}

          {/* Center Orbital 3D HUD Dial */}
          <circle cx="184" cy="108" r="82" fill={isFullyClear ? 'none' : `url(#rfill-${uid})`} stroke={strokePx > 0.1 ? `url(#rg-${uid})` : 'none'} strokeWidth={Math.min(5, strokePx || 0)} />
          <circle cx="184" cy="108" r="78.5" fill="none" stroke="rgba(255,255,255,0.18)" strokeWidth="0.9" />
          <circle cx="184" cy="108" r="72" fill="none" stroke="rgba(255,255,255,0.22)" strokeWidth="1" />
          {/* Ring metric arc (seconds / battery / day) */}
          <path d={describeArc(184, 108, 75.5, -90, -90 + ringSweepDeg)} fill="none" stroke={config.accentColor || '#38BDF8'} strokeWidth="2.8" strokeLinecap="round" opacity="0.9" />
          {showDayInner && (
            <>
              <circle cx="184" cy="108" r="65" fill="none" stroke="rgba(245,158,11,0.18)" strokeWidth="2.0" />
              <path d={describeArc(184, 108, 65, -90, -90 + daySweepDeg)} fill="none" stroke="#F59E0B" strokeWidth="2.3" strokeLinecap="round" />
            </>
          )}
          <circle cx="184" cy="108" r="42" fill="none" stroke="rgba(56,189,248,0.28)" strokeWidth="0.9" strokeDasharray="3 3" />
          <polygon points={wavePts} fill="rgba(56,189,248,0.12)" stroke={`url(#rg-${uid})`} strokeWidth="2.0" />
          {Array.from({ length: 60 }, (_, i) => {
            const a = ((i / 60) * 360 * Math.PI) / 180;
            const major = i % 5 === 0;
            const r1 = major ? 74 : 77;
            const r2 = 81;
            return (
              <line
                key={i}
                x1={184 + r1 * Math.cos(a)}
                y1={108 + r1 * Math.sin(a)}
                x2={184 + r2 * Math.cos(a)}
                y2={108 + r2 * Math.sin(a)}
                stroke={major ? 'rgba(253,224,71,0.8)' : 'rgba(255,255,255,0.28)'}
                strokeWidth={major ? 1.3 : 0.7}
              />
            );
          })}
          {/* Rotating radar sweep beam (controlled by radarSpeed) */}
          <g
            key={`hud-sweep-${speedPct}`}
            className={config.animRing ? 'anim-radar-sweep' : ''}
            style={
              config.animRing
                ? {
                    transformOrigin: '184px 108px',
                    animationDuration: `${radarCycleSec.toFixed(3)}s`,
                    animationDelay: `-${(radarSyncRef.current?.delaySec ?? 0).toFixed(3)}s`,
                  }
                : { transformOrigin: '184px 108px', transform: `rotate(${secondsNum * 6}deg)` }
            }
          >
            <path d="M 184 108 L 184 30 A 78 78 0 0 1 242 56 Z" fill={hexToRgba(config.accentColor || '#FDE047', 24)} />
            <line x1="184" y1="108" x2="242" y2="56" stroke={config.accentColor || '#FDE047'} strokeWidth="2.0" opacity="0.95" />
            <circle cx="242" cy="56" r="5.5" fill={config.accentColor || '#FDE047'} opacity="0.35" />
            <circle cx="242" cy="56" r="3.4" fill="#FFFFFF" />
          </g>
          {/* Glass top specular arc */}
          <path d={describeArc(184, 108, 66, -140, -40)} fill="none" stroke="rgba(255,255,255,0.2)" strokeWidth="2" strokeLinecap="round" />
        </svg>

        {/* Left animated thermometer icon */}
        {showSides && config.showIcons3d && (
          <div className="absolute top-1/2 z-20 -translate-y-1/2" style={{ left: `${Math.max(0, 12 - Math.round(spreadShift * 0.6))}px` }}>
            <ThermometerIcon tempC={curC} height={Math.round(40 * Math.min(1.9, Math.max(0.65, iconFactor)))} animate={animIcons} />
          </div>
        )}

        {/* Center GIANT clock (or moved above when clockPosition === 'above') */}
        {clockAbove ? (
          <>
            <div className="pointer-events-none absolute inset-x-0 top-[2px] z-20 flex justify-center">
              {renderClock(Math.min(72, 42 * clockScaleBoost), {
                fontWeight: 600,
                textShadow: '0 0 20px rgba(56,189,248,0.6), 0 2px 10px rgba(0,0,0,0.75)',
              })}
            </div>
            <div className="pointer-events-none absolute left-1/2 top-1/2 z-20 -translate-x-1/2 -translate-y-1/2 flex flex-col items-center gap-1">
              {config.showDate && (
                <span
                  className="font-medium tracking-[0.09em] text-slate-200/95"
                  style={{ fontSize: `${Math.round(11 * dateFontFactor)}px` }}
                >
                  {dateLabel}
                </span>
              )}
              {config.showWeather && !cityBelow && (
                <div className="pointer-events-auto">{renderWeatherPill(26, 11, true, 114)}</div>
              )}
            </div>
          </>
        ) : (
          <div className="pointer-events-none absolute left-1/2 top-1/2 z-20 -translate-x-1/2 -translate-y-1/2 flex flex-col items-center">
            {renderClock(Math.min(76, 46 * clockScaleBoost), {
              fontWeight: 600,
              textShadow: '0 0 20px rgba(56,189,248,0.6), 0 2px 10px rgba(0,0,0,0.75)',
            })}
            {config.showDate && (
              <span
                className="mt-1.5 font-medium tracking-[0.09em] text-slate-200/95"
                style={{ fontSize: `${Math.round(10.5 * dateFontFactor)}px` }}
              >
                {dateLabel}
              </span>
            )}
            {config.showWeather && !cityBelow && (
              <div className="pointer-events-auto mt-1">{renderWeatherPill(20, 10, false, 124)}</div>
            )}
          </div>
        )}

        {/* Right vertical LED battery + animated icon + 3D weather */}
        <div
          className="absolute top-3 bottom-3 z-20 flex w-[92px] flex-col items-end justify-between"
          style={{ right: `${Math.max(2, 8 - Math.round(spreadShift * 0.5))}px` }}
        >
          {showSides ? (
          <div className="flex w-[74px] flex-col items-center gap-1 self-end">
            <div className="flex items-center gap-1">
              {config.showIcons3d && (
                <DynamicBatteryIcon
                  level={clampedBatt}
                  charging={isChargingVisual}
                  height={Math.round(18 * Math.min(1.85, Math.max(0.65, iconFactor)))}
                  animate={animBatt}
                />
              )}
              <span className="text-[11px] font-semibold tabular-nums" style={{ color: battZone.main }}>{clampedBatt}%</span>
            </div>
            <div
              className="flex h-[74px] w-6 flex-col-reverse gap-[2px] rounded border bg-black/50 p-1 shadow-[inset_0_2px_6px_rgba(0,0,0,0.6)]"
              style={{ borderColor: hexToRgba(battZone.main, 45) }}
            >
              {Array.from({ length: segs }, (_, i) => {
                const on = i < filledSegs;
                const isPeak = on && i === filledSegs - 1;
                const segCol = i < 4 ? '#EF4444' : i < 10 ? '#FACC15' : '#22C55E';
                return (
                  <div
                    key={i}
                    className={`flex-1 rounded-[1px] ${animBatt && isPeak ? 'anim-led-pulse' : ''}`}
                    style={{
                      backgroundColor: on ? segCol : 'rgba(255,255,255,0.08)',
                      boxShadow: isPeak ? `0 0 8px ${segCol}` : undefined,
                    }}
                  />
                );
              })}
            </div>
          </div>
          ) : <div />}
          {config.showWeather && cityBelow && renderWeatherPill(38, 10.5, true, 90)}
        </div>
      </div>
    );
  } else if (config.styleMode === 'mesh') {
    body = (
      <div className="relative h-full w-full overflow-hidden rounded-[24px]">
        {config.showWeather && (
          <WeatherFxLayer
            condition={condition}
            animate={animFx}
            variant="wide"
            sunTopPx={-32}
            sunSizePx={210}
            rainScale={1.0}
            showBackdrop={false}
          />
        )}
        <svg className="relative z-10 h-full w-full overflow-visible" viewBox="0 0 368 216">
          <defs>
            <linearGradient id={`mt-${uid}`} x1="0" y1="1" x2="0" y2="0">
              <stop offset="0%" stopColor="#38BDF8" />
              <stop offset="55%" stopColor="#FDE047" />
              <stop offset="100%" stopColor="#FB7185" />
            </linearGradient>
            <linearGradient id={`mm-${uid}`} x1="0" y1="0" x2="1" y2="0">
              <stop offset="0%" stopColor={config.accentColor || '#38BDF8'} />
              <stop offset="50%" stopColor="#7DD3FC" />
              <stop offset="100%" stopColor="#FBBF24" />
            </linearGradient>
          </defs>

          {/* Left curved glowing thermal arc */}
          {showSides && (
            <>
              <path d={describeArc(166, 102, 118, 152, 208)} fill="none" stroke={`url(#mt-${uid})`} strokeWidth="8.5" strokeLinecap="round" opacity="0.22" />
              <path d={describeArc(166, 102, 118, 208 - tempFrac * 56, 208)} fill="none" stroke={`url(#mt-${uid})`} strokeWidth="6.5" strokeLinecap="round" />
              <text x="86" y="88" fill="#FCA5A5" fontSize="11.5" fontWeight="600">{maxText} ▲</text>
              <text x="86" y="108" fill="#7DD3FC" fontSize="11.5" fontWeight="600">{minText} ▼</text>
            </>
          )}

          {/* 3D wireframe undulating mesh wave along bottom with soft glow pass */}
          <g className={animOn ? 'anim-wave-drift' : ''}>
            {Array.from({ length: 7 }, (_, row) => {
              const yBase = 166 + row * 4.5;
              const amp = 14 - row * 1.1;
              const pts = Array.from({ length: 24 }, (_, c) => {
                const t = c / 23;
                const x = 44 + t * 238;
                const y =
                  yBase -
                  Math.sin(t * Math.PI * 2.1 - 0.5) * amp -
                  t * 16 +
                  Math.cos(t * Math.PI * 4 + row * 0.4) * 3.5;
                return { x, y };
              });
              const pathD = smoothPath(pts);
              return (
                <g key={row}>
                  {row === 0 && (
                    <path d={pathD} fill="none" stroke={`url(#mm-${uid})`} strokeWidth="5.4" opacity="0.25" />
                  )}
                  <path
                    d={pathD}
                    fill="none"
                    stroke={`url(#mm-${uid})`}
                    strokeWidth={row === 0 ? 2.2 : 0.95}
                    opacity={row === 0 ? 0.98 : 0.36 + (7 - row) * 0.06}
                  />
                </g>
              );
            })}
            <circle cx="96" cy="176" r="6.5" fill="#38BDF8" opacity="0.28" className={animOn ? 'anim-gauge-pulse' : ''} />
            <circle cx="96" cy="176" r="3.8" fill="#FFFFFF" stroke="#38BDF8" strokeWidth="1.4" />
            <text x="96" y="156" fill="#7DD3FC" fontSize="11" fontWeight="600" textAnchor="middle">{minText} ▼</text>
            <circle cx="242" cy="144" r="6.8" fill="#FDE047" opacity="0.3" className={animOn ? 'anim-gauge-pulse' : ''} />
            <circle cx="242" cy="144" r="4.0" fill="#FFFFFF" stroke="#FDE047" strokeWidth="1.4" />
            <text x="242" y="128" fill="#FDBA74" fontSize="11" fontWeight="600" textAnchor="middle">{maxText} ▲</text>
          </g>
        </svg>

        {/* Left animated thermometer icon */}
        {showSides && config.showIcons3d && (
          <div className="absolute left-3 top-[66px] z-20">
            <ThermometerIcon tempC={curC} height={Math.round(40 * Math.min(1.9, Math.max(0.65, iconFactor)))} animate={animIcons} />
          </div>
        )}

        {/* Center GIANT liquid-glass/chrome clock + beveled pill date badge */}
        <div className="pointer-events-none absolute left-1/2 top-[30px] z-20 -translate-x-1/2 flex flex-col items-center">
          {renderClock(Math.min(92, 62 * clockScaleBoost), {
            fontWeight: 600,
            backgroundImage: 'linear-gradient(180deg, #FFFFFF 0%, #BAE6FD 45%, #E2E8F0 72%, #94A3B8 100%)',
            WebkitBackgroundClip: 'text',
            WebkitTextFillColor: 'transparent',
            filter: 'drop-shadow(0 0 14px rgba(125,211,252,0.52))',
          })}
          {config.showDate && (
            <div
              className="mt-1.5 rounded-full border border-white/35 bg-slate-900/58 px-3.5 py-0.5 font-medium tracking-[0.09em] text-slate-100 shadow-[0_6px_16px_rgba(0,0,0,0.45),inset_0_1px_0_rgba(255,255,255,0.28)]"
              style={{ fontSize: `${Math.round(10.5 * dateFontFactor)}px` }}
            >
              {dateLabel}
            </div>
          )}
        </div>

        {/* Right 3D liquid glass battery tube with meniscus shimmer + weather */}
        {showSides && (
        <div className="absolute right-3 top-[66px] z-20 flex items-center gap-2">
          <span className="text-[13px] font-semibold tabular-nums" style={{ color: battZone.main }}>{clampedBatt}%{isChargingVisual ? '⚡' : ''}</span>
          <div
            className="relative h-14 w-9 overflow-hidden rounded-lg border bg-black/45 p-0.5 shadow-[inset_0_2px_6px_rgba(0,0,0,0.65)]"
            style={{ borderColor: hexToRgba(battZone.main, 62), boxShadow: `0 0 20px ${battZone.glow}, inset 0 2px 6px rgba(0,0,0,0.65)` }}
          >
            <div
              className={`absolute bottom-0.5 left-0.5 right-0.5 overflow-hidden rounded-[5px] ${animBatt ? 'anim-batt-liquid' : ''}`}
              style={{
                height: `calc(${Math.max(12, clampedBatt)}% - 4px)`,
                background: `linear-gradient(180deg, ${battZone.light} 0%, ${battZone.main} 68%, ${battZone.deep} 100%)`,
              }}
            >
              {animBatt && (
                <div
                  className="anim-liquid-shimmer h-2 w-full"
                  style={{ background: 'linear-gradient(90deg, transparent, rgba(255,255,255,0.7), transparent)' }}
                />
              )}
            </div>
            <div className="pointer-events-none absolute left-1 top-1 bottom-1 w-1 rounded-full bg-white/35" />
          </div>
        </div>
        )}
        {config.showWeather && (
          <div className="absolute bottom-2 right-2 z-20 max-w-[104px]">
            {renderWeatherPill(38, 12, true, 102)}
          </div>
        )}
      </div>
    );
  } else if (config.styleMode === 'radarpro' || config.styleMode === 'radarglow') {
    const isGlow = config.styleMode === 'radarglow';
    const dialSize = 134;
    const dialCx = 67;
    const dialCy = 67;
    const dialTop = 61;
    const dialCenterY = dialTop + dialCy; // 128
    const segCount = 5;
    const filledSegs = Math.max(isChargingVisual ? 1 : 0, Math.round(battFrac * segCount));
    const segColor = battZone.main;
    const sweepColor = config.accentColor || '#FACC15';
    const sweepAngleDeg =
      speedPct === 100
        ? secondsNum * 6
        : (((now.getTime() / 1000) % radarCycleSec) / radarCycleSec) * 360;
    const sweepDelaySec = radarSyncRef.current?.delaySec ?? 0;
    const durCss = `${radarCycleSec.toFixed(3)}s`;
    const dateDelay = `-${sweepDelaySec.toFixed(3)}s`;
    const cityDelay = `-${((sweepDelaySec + radarCycleSec * 0.5) % radarCycleSec).toFixed(3)}s`;
    const thermoHeight = Math.round(48 * Math.min(1.8, Math.max(0.7, iconFactor)));
    const teleScale = Math.min(1.85, Math.max(0.65, iconFactor));
    const miniIconSize = Math.round(20 * teleScale);
    const moonSize = Math.round(20 * teleScale);
    const battBadgeScale = Math.min(1.24, Math.max(0.85, iconFactor));
    const rightColW = Math.round(86 + Math.max(0, teleScale - 1) * 24);
    // Exact vertical left-side crescent aligned concentrically to lowered dial center (cy = 128)
    const arcCx = isGlow ? 184 : 176;
    const arcCy = dialCenterY;
    const arcR = isGlow ? 144 : 104;
    const arcStartDeg = isGlow ? 155 : 146;
    const arcEndDeg = isGlow ? 205 : 214;
    const arcD = describeArc(arcCx, arcCy, arcR, arcStartDeg, arcEndDeg);
    const arcTopY = arcCy + arcR * Math.sin((arcEndDeg * Math.PI) / 180);
    const arcBotY = arcCy + arcR * Math.sin((arcStartDeg * Math.PI) / 180);
    const beadDeg = arcStartDeg + tempFrac * (arcEndDeg - arcStartDeg);
    const beadRad = (beadDeg * Math.PI) / 180;
    const beadX = arcCx + arcR * Math.cos(beadRad);
    const beadY = arcCy + arcR * Math.sin(beadRad);
    const beadColor = heatColor(tempFrac);
    const arcGradId = `rp-arc-${uid}`;
    const ringGradId = `rp-ring-${uid}`;
    const sweepGradId = `rp-sweep-${uid}`;
    const borderCss =
      strokePx <= 0.1
        ? 'none'
        : `${Math.min(4.5, strokePx).toFixed(1)}px solid ${dialBorderColor}`;

    body = (
      <div
        className="relative h-full w-full overflow-hidden rounded-[22px]"
        style={
          isFullyClear
            ? { border: borderCss }
            : {
                background: isGlow
                  ? `linear-gradient(155deg, ${hexToRgba(fillBase, Math.round(rawOpacityPct * 0.9))} 0%, ${hexToRgba('#0E151E', Math.min(96, Math.round(rawOpacityPct * 1.05)))} 100%)`
                  : `linear-gradient(160deg, ${hexToRgba(fillBase, Math.min(96, Math.round(rawOpacityPct * 1.02)))} 0%, ${hexToRgba('#151C24', Math.min(98, Math.round(rawOpacityPct * 1.08)))} 100%)`,
                border: borderCss,
                boxShadow: isGlow
                  ? '0 18px 42px rgba(0, 0, 0, 0.5), inset 0 1px 0 rgba(255, 255, 255, 0.24)'
                  : '0 18px 42px rgba(0, 0, 0, 0.52), inset 0 1px 0 rgba(255, 255, 255, 0.18), inset 0 -1px 0 rgba(0, 0, 0, 0.4)',
                backdropFilter: 'blur(10px)',
                WebkitBackdropFilter: 'blur(10px)',
              }
        }
      >
        {/* Subtle technical grid / circuit backdrop on Radar Prisma when background is visible */}
        {isGlow && !isFullyClear && (
          <svg
            className="pointer-events-none absolute inset-0 opacity-30"
            width={baseW}
            height={baseH}
            viewBox={`0 0 ${baseW} ${baseH}`}
          >
            <g stroke="rgba(148, 163, 184, 0.28)" strokeWidth="0.7" fill="none">
              <path d="M 88 46 H 122 V 62 M 74 88 H 104 M 72 132 H 106 V 150 H 126" />
              <path d="M 282 52 H 256 V 76 M 286 112 H 262 M 280 156 H 252 V 142" />
              <line x1="94" y1="32" x2="94" y2="184" opacity="0.4" />
              <line x1="274" y1="32" x2="274" y2="184" opacity="0.4" />
              <line x1="64" y1="68" x2="304" y2="68" opacity="0.25" />
              <line x1="64" y1="148" x2="304" y2="148" opacity="0.25" />
              <circle cx="88" cy="46" r="1.6" fill="rgba(125,211,252,0.55)" />
              <circle cx="282" cy="52" r="1.6" fill="rgba(250,204,21,0.55)" />
              <circle cx="72" cy="132" r="1.5" fill="rgba(52,211,153,0.5)" />
              <circle cx="280" cy="156" r="1.5" fill="rgba(250,204,21,0.45)" />
            </g>
          </svg>
        )}

        {/* Weather ambient effects clipped inside card */}
        {config.showWeather && (
          <div className="pointer-events-none absolute inset-0 overflow-hidden rounded-[22px]">
            <WeatherFxLayer
              condition={condition}
              animate={animFx}
              variant="card"
              sunTopPx={-46}
              sunSizePx={195}
              rainScale={0.95}
              showBackdrop={!isFullyClear}
            />
          </div>
        )}

        {/* Left thermal curved gauge + 3D thermometer */}
        {showSides && (
          <div
            className="pointer-events-none absolute inset-y-0 w-[108px] z-10"
            style={{ left: `${Math.max(-4, -Math.round(spreadShift * 0.35))}px` }}
          >
            <svg width="108" height={baseH} viewBox={`0 0 108 ${baseH}`} className="overflow-visible">
              <defs>
                <linearGradient
                  id={arcGradId}
                  gradientUnits="userSpaceOnUse"
                  x1="0"
                  y1={arcBotY.toFixed(1)}
                  x2="0"
                  y2={arcTopY.toFixed(1)}
                >
                  <stop offset="0%" stopColor="#3B82F6" />
                  <stop offset="34%" stopColor="#38BDF8" />
                  <stop offset="68%" stopColor="#FACC15" />
                  <stop offset="100%" stopColor="#EF4444" />
                </linearGradient>
              </defs>
              {/* Soft glow halo behind curved thermal arc */}
              <path
                d={arcD}
                fill="none"
                stroke={`url(#${arcGradId})`}
                strokeWidth={isGlow ? 8.5 : 9}
                strokeLinecap="round"
                opacity={isGlow ? 0.34 : 0.24}
                className={animIcons ? 'anim-gauge-pulse' : undefined}
              />
              {/* Main curved thermal arc */}
              <path
                d={arcD}
                fill="none"
                stroke={`url(#${arcGradId})`}
                strokeWidth={isGlow ? 4.2 : 5.2}
                strokeLinecap="round"
              />
              {/* Current-temperature glowing indicator bead on the arc */}
              <circle
                cx={beadX.toFixed(2)}
                cy={beadY.toFixed(2)}
                r="6.2"
                fill={beadColor}
                opacity="0.34"
                className={animIcons ? 'anim-gauge-pulse' : undefined}
              />
              <circle
                cx={beadX.toFixed(2)}
                cy={beadY.toFixed(2)}
                r="2.9"
                fill="#FFFFFF"
                stroke={beadColor}
                strokeWidth="1.2"
              />
              {/* Subtle vertical meniscus ticks beside the thermometer */}
              <g stroke="rgba(226,232,240,0.46)" strokeWidth="1" strokeLinecap="round">
                {Array.from({ length: 7 }, (_, i) => {
                  const tx = isGlow ? 81 : 44;
                  const ty = dialCenterY - 22 + i * 7.2;
                  const len = i % 3 === 0 ? 7 : 4;
                  const isActive = Math.abs(1 - i / 6 - tempFrac) < 0.12;
                  return (
                    <line
                      key={i}
                      x1={tx}
                      y1={ty}
                      x2={tx + len}
                      y2={ty}
                      stroke={isActive ? '#FB7185' : 'rgba(226,232,240,0.46)'}
                      strokeWidth={isActive ? 1.5 : 1}
                      className={animIcons && isActive ? 'anim-gauge-pulse' : undefined}
                    />
                  );
                })}
              </g>
            </svg>

            {/* Max / Min temperature labels aligned cleanly with arc ends */}
            <div
              className={`absolute ${isGlow ? 'left-[22px] top-[46px]' : 'left-[48px] top-[46px]'} flex items-center gap-1 text-[11.5px] font-medium tabular-nums`}
              style={{ color: config.textColor || '#F8FAFC', textShadow: '0 1px 8px rgba(0,0,0,0.85)' }}
            >
              <span>{maxText}</span>
              <span className="text-[8px] text-rose-400">▲</span>
            </div>
            <div
              className={`absolute ${isGlow ? 'left-[22px] bottom-[12px]' : 'left-[48px] bottom-[14px]'} flex items-center gap-1 text-[11.5px] font-medium tabular-nums`}
              style={{ color: config.textColor || '#F8FAFC', textShadow: '0 1px 8px rgba(0,0,0,0.85)' }}
            >
              <span>{minText}</span>
              <span className="text-[8px] text-sky-400">▼</span>
            </div>

            {/* 3D Thermometer positioned concentrically at cy = 128 */}
            {config.showIcons3d && (
              <div
                className={`absolute -translate-y-1/2 ${isGlow ? 'left-[53px]' : 'left-[16px]'} ${animIcons ? 'anim-icon-gentle' : ''}`}
                style={{ top: `${dialCenterY}px` }}
              >
                <ThermometerIcon
                  tempC={curC}
                  height={thermoHeight}
                  animate={animIcons}
                />
              </div>
            )}
          </div>
        )}

        {/* Clock placed OUTSIDE ABOVE the circular radar dial */}
        {(() => {
          const radarClockPx = Math.min(78, 39 * clockScaleBoost);
          return (
            <div
              className="absolute inset-x-0 z-20 flex items-center justify-center pointer-events-none"
              style={{ top: radarClockPx > 54 ? '0px' : radarClockPx > 46 ? '3px' : '8px' }}
            >
              {renderClock(radarClockPx, {
                fontWeight: config.thinDigits ? 300 : 600,
                letterSpacing: '-0.02em',
              })}
            </div>
          );
        })()}

        {/* Center Circular Radar Dial — shifted cleanly beneath clock (center 184, 128) */}
        <div
          className="absolute z-10 flex items-center justify-center"
          style={{
            width: `${dialSize}px`,
            height: `${dialSize}px`,
            left: `${(baseW - dialSize) / 2}px`,
            top: `${dialTop}px`,
          }}
        >
          {/* Dial backing circle + range rings + 60 ticks */}
          <svg
            width={dialSize}
            height={dialSize}
            viewBox={`0 0 ${dialSize} ${dialSize}`}
            className="absolute inset-0 overflow-visible"
          >
            <defs>
              <linearGradient id={ringGradId} x1="0" y1="0.5" x2="1" y2="0.5">
                <stop offset="0%" stopColor="#38BDF8" />
                <stop offset="50%" stopColor="#34D399" />
                <stop offset="100%" stopColor="#FACC15" />
              </linearGradient>
              <radialGradient id={`rp-fill-${uid}`} cx="50%" cy="45%" r="55%">
                <stop offset="0%" stopColor={hexToRgba(fillBase, isFullyClear ? 0 : Math.min(92, Math.round(rawOpacityPct * 0.88)))} />
                <stop offset="100%" stopColor={hexToRgba('#0B1118', isFullyClear ? 0 : Math.min(96, Math.round(rawOpacityPct * 1.05)))} />
              </radialGradient>
            </defs>

            {/* Glow halo on Radar Prisma */}
            {isGlow && (
              <circle
                cx={dialCx}
                cy={dialCy}
                r="63.5"
                fill="none"
                stroke={`url(#${ringGradId})`}
                strokeWidth="6.5"
                opacity="0.24"
              />
            )}

            {/* Inner dial circle */}
            <circle
              cx={dialCx}
              cy={dialCy}
              r="63"
              fill={isFullyClear ? 'rgba(0,0,0,0)' : `url(#rp-fill-${uid})`}
            />

            {/* Concentric range rings + crosshair */}
            <g stroke="rgba(148,163,184,0.22)" strokeWidth="0.7" fill="none">
              <circle cx={dialCx} cy={dialCy} r="49" />
              <circle cx={dialCx} cy={dialCy} r="33" />
              <circle cx={dialCx} cy={dialCy} r="18" />
              <line x1={dialCx - 59} y1={dialCy} x2={dialCx + 59} y2={dialCy} opacity="0.65" />
              <line x1={dialCx} y1={dialCy - 59} x2={dialCx} y2={dialCy + 59} opacity="0.65" />
            </g>

            {/* 60 color-graded radial ticks */}
            {Array.from({ length: 60 }, (_, i) => {
              const deg = i * 6;
              const rad = ((deg - 90) * Math.PI) / 180;
              const isMajor = i % 5 === 0;
              const isCardinal = i % 15 === 0;
              const rOut = 59;
              const rIn = isCardinal ? 51 : isMajor ? 53.5 : 55.2;
              return (
                <line
                  key={i}
                  x1={(dialCx + Math.cos(rad) * rIn).toFixed(2)}
                  y1={(dialCy + Math.sin(rad) * rIn).toFixed(2)}
                  x2={(dialCx + Math.cos(rad) * rOut).toFixed(2)}
                  y2={(dialCy + Math.sin(rad) * rOut).toFixed(2)}
                  stroke={radarTickColor(deg)}
                  strokeWidth={isCardinal ? 2.2 : isMajor ? 1.45 : 0.8}
                  strokeLinecap="round"
                  opacity={isMajor ? 0.96 : 0.62}
                />
              );
            })}

            {/* Outer dial bezel */}
            {isGlow ? (
              <circle
                cx={dialCx}
                cy={dialCy}
                r="63.5"
                fill="none"
                stroke={`url(#${ringGradId})`}
                strokeWidth="2.6"
              />
            ) : (
              <>
                <circle
                  cx={dialCx}
                  cy={dialCy}
                  r="64"
                  fill="none"
                  stroke={hexToRgba(bezelBase, isFullyClear ? 52 : 76)}
                  strokeWidth="2.4"
                />
                <circle
                  cx={dialCx}
                  cy={dialCy}
                  r="61.8"
                  fill="none"
                  stroke="rgba(2, 6, 12, 0.7)"
                  strokeWidth="1.2"
                />
              </>
            )}
            {/* Ring metric arc (when battery/day selected) + optional golden 24h inner day ring */}
            {(config.ringMetric === 'battery' || config.ringMetric === 'day') && (
              <path
                d={describeArc(dialCx, dialCy, 61.2, -90, -90 + ringSweepDeg)}
                fill="none"
                stroke={config.accentColor || '#FACC15'}
                strokeWidth="2.4"
                strokeLinecap="round"
                opacity="0.92"
              />
            )}
            {showDayInner && (
              <>
                <circle cx={dialCx} cy={dialCy} r="50.5" fill="none" stroke="rgba(245,158,11,0.18)" strokeWidth="2.0" />
                <path
                  d={describeArc(dialCx, dialCy, 50.5, -90, -90 + daySweepDeg)}
                  fill="none"
                  stroke="#F59E0B"
                  strokeWidth="2.2"
                  strokeLinecap="round"
                />
              </>
            )}
          </svg>

          {/* Synchronized radar sweep cone + glowing needle + tip dot (speed configurable) */}
          <div
            key={`sweep-${speedPct}-${radarAnimActive ? 1 : 0}`}
            className={`pointer-events-none absolute inset-0 ${radarAnimActive ? 'anim-radar-sweep' : ''}`}
            style={
              radarAnimActive
                ? { animationDuration: durCss, animationDelay: dateDelay }
                : { transform: `rotate(${sweepAngleDeg}deg) translateZ(0)`, transformOrigin: 'center center' }
            }
          >
            <svg
              width={dialSize}
              height={dialSize}
              viewBox={`0 0 ${dialSize} ${dialSize}`}
              className="overflow-visible"
            >
              <defs>
                <linearGradient id={sweepGradId} x1="0.2" y1="0.9" x2="0.8" y2="0.1">
                  <stop offset="0%" stopColor={sweepColor} stopOpacity="0" />
                  <stop offset="55%" stopColor={sweepColor} stopOpacity="0.16" />
                  <stop offset="100%" stopColor={sweepColor} stopOpacity="0.52" />
                </linearGradient>
              </defs>
              {/* Translucent trailing sweep sector (~50 deg wide leading up to 12 o'clock) */}
              <path
                d={`M ${dialCx} ${dialCy} L ${(dialCx + Math.cos((-140 * Math.PI) / 180) * 60).toFixed(2)} ${(dialCy + Math.sin((-140 * Math.PI) / 180) * 60).toFixed(2)} A 60 60 0 0 1 ${dialCx} ${dialCy - 60} Z`}
                fill={`url(#${sweepGradId})`}
              />
              {/* Leading luminous radar needle */}
              <line
                x1={dialCx}
                y1={dialCy}
                x2={dialCx}
                y2={dialCy - 60}
                stroke="#FEF08A"
                strokeWidth="2.0"
                strokeLinecap="round"
                opacity="0.96"
              />
              {/* Tip halo + bright glowing dot */}
              <circle cx={dialCx} cy={dialCy - 57} r="6.0" fill={sweepColor} opacity="0.34" />
              <circle cx={dialCx} cy={dialCy - 57} r="3.0" fill="#FEF9C3" />
            </svg>
          </div>

          {/* Inside circle: Date with full weekday name (TOP, reveals at 0s) & City (BOTTOM, reveals at half-cycle) */}
          <div className="relative z-10 flex h-full w-full flex-col items-center justify-between py-[23px] px-[14px] pointer-events-none">
            {config.showDate ? (
              <div
                key={`date-${speedPct}-${radarAnimActive ? 1 : 0}`}
                className={`max-w-[96px] truncate text-center font-semibold tracking-[0.02em] leading-tight ${radarAnimActive ? 'anim-radar-phosphor' : ''}`}
                style={{
                  fontSize: `${fitTextPx(fullDateLabel, 11.5 * Math.min(1.85, cityFontFactor), 94, 8)}px`,
                  color: config.textColor || '#F8FAFC',
                  textShadow: `0 0 10px ${hexToRgba(sweepColor, 72)}, 0 1px 6px rgba(0,0,0,0.9)`,
                  animationDuration: radarAnimActive ? durCss : undefined,
                  animationDelay: radarAnimActive ? dateDelay : undefined,
                  opacity: radarAnimActive ? undefined : 0.92,
                }}
              >
                {fullDateLabel}
              </div>
            ) : (
              <div />
            )}

            {config.showWeather ? (
              <div
                key={`city-${speedPct}-${radarAnimActive ? 1 : 0}`}
                className={`max-w-[92px] truncate text-center font-semibold tracking-[0.02em] ${radarAnimActive ? 'anim-radar-phosphor' : ''}`}
                style={{
                  fontSize: `${fitTextPx(cityLabel, 12 * Math.min(1.85, cityFontFactor), 90, 8)}px`,
                  color: config.textColor || '#F8FAFC',
                  textShadow: `0 0 10px ${hexToRgba(sweepColor, 72)}, 0 1px 6px rgba(0,0,0,0.9)`,
                  animationDuration: radarAnimActive ? durCss : undefined,
                  animationDelay: radarAnimActive ? cityDelay : undefined,
                  opacity: radarAnimActive ? undefined : 0.92,
                }}
              >
                {cityLabel}
              </div>
            ) : (
              <div />
            )}
          </div>
        </div>

        {/* Right Dashboard Column: Battery, Temp, Wind, Rain %, Real Moon Phase */}
        {showSides && (
          <div
            className="absolute top-[22px] bottom-[18px] z-10 flex flex-col justify-between"
            style={{
              width: `${rightColW}px`,
              right: `${Math.max(4, 10 - Math.round(spreadShift * 0.35))}px`,
            }}
          >
            {/* Horizontal 3D segmented battery bar + % */}
            <div className="flex items-center gap-1.5">
              <div className="relative flex items-center shrink-0">
                <div
                  className="flex items-center gap-[1.8px] rounded-[3.5px] border border-slate-300/60 bg-slate-950/65 p-[2px]"
                  style={{
                    width: `${Math.round(28 * battBadgeScale)}px`,
                    height: `${Math.round(15 * battBadgeScale)}px`,
                    boxShadow: 'inset 0 1px 2px rgba(0,0,0,0.75)',
                  }}
                >
                  {Array.from({ length: segCount }, (_, i) => {
                    const active = i < filledSegs;
                    return (
                      <div
                        key={i}
                        className={`h-full flex-1 rounded-[1px] ${
                          animBatt && active ? 'anim-led-pulse' : ''
                        }`}
                        style={{
                          backgroundColor: active ? segColor : 'rgba(255,255,255,0.12)',
                          boxShadow: active ? `0 0 6px ${hexToRgba(segColor, 65)}` : undefined,
                          animationDelay: animBatt ? `${(i * 0.14).toFixed(2)}s` : undefined,
                        }}
                      />
                    );
                  })}
                </div>
                <div className="h-[7px] w-[2.5px] rounded-r-[1.5px] bg-slate-300/65" />
                {isChargingVisual && (
                  <span
                    className={`absolute -right-0.5 -top-2 text-[9px] text-amber-300 drop-shadow ${animBatt ? 'anim-gauge-pulse' : ''}`}
                  >
                    ⚡
                  </span>
                )}
              </div>
              <span
                className={`text-[12px] font-semibold tabular-nums ${animBatt ? 'anim-gauge-pulse' : ''}`}
                style={{ color: segColor, textShadow: '0 1px 8px rgba(0,0,0,0.8)' }}
              >
                {clampedBatt}%
              </span>
            </div>

            {/* Current temperature (city now lives inside radar sweep circle) */}
            {config.showWeather && (
              <div
                className="font-semibold tracking-tight tabular-nums truncate"
                style={{
                  fontSize: `${Math.round(14 * Math.min(1.22, cityFontFactor))}px`,
                  color: config.textColor || '#F8FAFC',
                  textShadow: '0 1px 8px rgba(0,0,0,0.85)',
                }}
              >
                {interactive ? (
                  <button
                    type="button"
                    onClick={onRefreshWeather ?? onOpenLocation}
                    className="cursor-pointer flex items-baseline gap-1 hover:opacity-100 opacity-95"
                  >
                    <span>{tempText}</span>
                    <span className="text-[10px] font-normal opacity-75">agora</span>
                  </button>
                ) : (
                  <span className="flex items-baseline gap-1">
                    <span>{tempText}</span>
                    <span className="text-[10px] font-normal opacity-75">agora</span>
                  </span>
                )}
              </div>
            )}

            {/* Wind speed (real km/h) */}
            <div className="flex items-center gap-1.5 min-w-0">
              {renderWindIcon(miniIconSize, `${uid}-w`, animIcons, windKmh)}
              <span
                className="min-w-0 truncate text-[11.5px] font-medium tabular-nums"
                style={{ color: config.textColor || '#F8FAFC', textShadow: '0 1px 8px rgba(0,0,0,0.8)' }}
              >
                {windKmh !== null ? `${windKmh} km/h` : '-- km/h'}
              </span>
            </div>

            {/* Rain probability (real %) */}
            <div className="flex items-center gap-1.5 min-w-0">
              {renderRainProbIcon(miniIconSize, `${uid}-r`, animIcons, rainProb)}
              <span
                className="min-w-0 truncate text-[11.5px] font-medium tabular-nums"
                style={{ color: config.textColor || '#F8FAFC', textShadow: '0 1px 8px rgba(0,0,0,0.8)' }}
              >
                {rainProb !== null ? `${rainProb}%` : '--%'}
              </span>
            </div>

            {/* Moon phase (real astronomical synodic cycle) */}
            <div className="flex items-center gap-1.5 min-w-0">
              {renderMoonSphere(moonInfo.phase, moonSize, `${uid}-m`, animIcons)}
              <span
                className="min-w-0 truncate text-[10.5px] font-medium leading-tight"
                style={{ color: config.textColor || '#F8FAFC', textShadow: '0 1px 8px rgba(0,0,0,0.8)' }}
                title={`${moonInfo.label} (${moonInfo.illuminationPct}%)`}
              >
                {moonInfo.label}
              </span>
            </div>
          </div>
        )}
      </div>
    );
  } else {
    // 'candles' — frosted glass candlestick thermal chart + dual LED battery bars
    const count = 18;
    const vals = tempSeries(count, minC, curC, maxC);
    const linePts = vals.map((v, i) => ({ x: 16 + i * 14.5, y: 84 - v * 58 }));
    const curveD = smoothPath(linePts);
    const segs = 14;
    const filledSegs = Math.round(battFrac * segs);
    body = renderGlassCard(
      <div className="relative z-10 flex h-full w-full p-4 gap-3">
        <div className="flex flex-1 flex-col justify-between min-w-0">
          <div className="flex items-start justify-between gap-2">
            <div>
              {renderClock(Math.min(82, 52 * clockScaleBoost), { fontWeight: 500 })}
              {config.showDate && (
                <div
                  className="mt-1 font-medium tracking-[0.08em] text-slate-200/90"
                  style={{ fontSize: `${Math.round(11 * dateFontFactor)}px` }}
                >
                  {dateLabel}
                </div>
              )}
            </div>
            <div className="pt-0.5 flex items-center gap-1.5 max-w-[138px]">
              {config.showIcons3d && (
                <ThermometerIcon tempC={curC} height={Math.round(28 * Math.min(1.9, Math.max(0.65, iconFactor)))} animate={animIcons} />
              )}
              {renderWeatherPill(36, 12.2, false, 108)}
            </div>
          </div>

          <div className="relative flex-1 pt-2">
            <svg className="h-full w-full overflow-visible" viewBox="0 10 278 86">
              <defs>
                <linearGradient id={`cl-${uid}`} x1="0" y1="0" x2="1" y2="0">
                  <stop offset="0%" stopColor="#38BDF8" />
                  <stop offset="50%" stopColor="#FDE047" />
                  <stop offset="100%" stopColor="#FB923C" />
                </linearGradient>
              </defs>
              {[28, 48, 68, 86].map((y) => (
                <line key={y} x1="8" y1={y} x2="268" y2={y} stroke="rgba(255,255,255,0.09)" />
              ))}
              {vals.map((v, i) => {
                const cx = 16 + i * 14.5;
                const cy = 84 - v * 58;
                const barH = 8 + (i % 3) * 4.5;
                const col = heatColor(i / (count - 1));
                return (
                  <g key={i}>
                    <line x1={cx} y1={cy - barH * 0.9} x2={cx} y2={cy + barH * 0.9} stroke={col} strokeWidth="1" opacity="0.72" />
                    <rect x={cx - 2.6} y={cy - barH * 0.5} width="5.2" height={barH} rx="1.2" fill={col} opacity="0.68" />
                  </g>
                );
              })}
              <path d={curveD} fill="none" stroke={`url(#cl-${uid})`} strokeWidth="5" strokeLinecap="round" opacity="0.22" />
              <path d={curveD} fill="none" stroke={`url(#cl-${uid})`} strokeWidth="2.4" strokeLinecap="round" />
              <circle cx={linePts[1].x} cy={linePts[1].y} r="3.4" fill="#38BDF8" />
              <text x={linePts[1].x} y={94} fill="#7DD3FC" fontSize="9.5" fontWeight="600" textAnchor="middle">{minText} ▼</text>
              <circle cx={linePts[8].x} cy={linePts[8].y} r="3.4" fill="#FDE047" />
              <text x={linePts[8].x} y={linePts[8].y - 9} fill="#FDE047" fontSize="9.5" fontWeight="600" textAnchor="middle">{tempText}</text>
              <circle cx={linePts[count - 1].x} cy={linePts[count - 1].y} r="6.2" fill="#FB923C" opacity="0.34" className={animOn ? 'anim-gauge-pulse' : ''} />
              <circle cx={linePts[count - 1].x} cy={linePts[count - 1].y} r="3.5" fill="#FFFFFF" stroke="#FB923C" strokeWidth="1.5" />
              <text x={linePts[count - 1].x - 2} y={Math.max(12, linePts[count - 1].y - 10)} fill="#FDBA74" fontSize="10" fontWeight="600" textAnchor="end">{maxText} ▲</text>
            </svg>
          </div>
        </div>

        {/* Right dual-column 3D LED equalizer battery bar + animated icon */}
        {showSides && (
        <div
          className="flex w-12 shrink-0 flex-col items-center justify-between pl-1"
          style={{ marginLeft: `${Math.round(spreadShift * 0.4)}px` }}
        >
          <span className="text-[11px] font-semibold tabular-nums" style={{ color: battZone.main }}>{clampedBatt}%</span>
          <div className="flex h-[116px] gap-1.5 rounded-md border border-white/15 bg-black/30 p-1 shadow-[inset_0_2px_6px_rgba(0,0,0,0.5)]">
            {[0, 1].map((col) => (
              <div key={col} className="flex w-4 flex-col-reverse gap-[2.5px]">
                {Array.from({ length: segs }, (_, i) => {
                  const on = i < filledSegs;
                  const isPeak = on && i === filledSegs - 1;
                  const segCol = i < 4 ? '#EF4444' : i < 9 ? '#FACC15' : '#22C55E';
                  return (
                    <div
                      key={i}
                      className={`flex-1 rounded-[1.5px] ${animBatt && isPeak ? 'anim-led-pulse' : ''}`}
                      style={{
                        backgroundColor: on ? segCol : 'rgba(255,255,255,0.12)',
                        boxShadow: isPeak ? `0 0 10px ${segCol}` : undefined,
                      }}
                    />
                  );
                })}
              </div>
            ))}
          </div>
          {config.showIcons3d ? (
            <DynamicBatteryIcon
              level={clampedBatt}
              charging={isChargingVisual}
              height={Math.round(22 * Math.min(1.85, Math.max(0.65, iconFactor)))}
              animate={animBatt}
            />
          ) : (
            <span className="text-[9px] text-amber-300/90">{isChargingVisual ? '⚡' : 'BAT'}</span>
          )}
        </div>
        )}
      </div>
    );
  }

  return (
    <div
      className="relative flex shrink-0 items-center justify-center select-none"
      style={{
        width: `${Math.round(baseW * finalScale)}px`,
        height: `${Math.round(baseH * finalScale)}px`,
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
        <div className="relative h-[216px] w-full">
          {body}
        </div>
        {showFooterTelemetry && (
          <div
            className="flex w-full items-center justify-center pt-[2px]"
            style={{ height: `${telemetryFooterH}px` }}
          >
            <TelemetryStrip
              weather={weather}
              now={now}
              textColor={config.textColor || '#F8FAFC'}
              animate={animIcons}
              iconScale={iconFactor}
              uid={uid}
              compact
            />
          </div>
        )}
      </div>
    </div>
  );
});
