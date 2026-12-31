import React, { useId } from 'react';

interface ThermometerIconProps {
  /** Real temperature in Celsius (e.g. 24). Mapped from 0°C..42°C for the red liquid level. */
  tempC: number;
  /** Rendered height in pixels. Width scales proportionally (~0.56 ratio). */
  height?: number;
  animate?: boolean;
}

export function getBatteryZoneColor(level: number): {
  main: string;
  light: string;
  deep: string;
  glow: string;
} {
  const pct = Math.max(0, Math.min(100, level));
  if (pct <= 33) {
    return {
      main: '#EF4444',
      light: '#FCA5A5',
      deep: '#B91C1C',
      glow: 'rgba(239, 68, 68, 0.55)',
    };
  }
  if (pct <= 66) {
    return {
      main: '#FACC15',
      light: '#FEF08A',
      deep: '#CA8A04',
      glow: 'rgba(250, 204, 21, 0.5)',
    };
  }
  return {
    main: '#22C55E',
    light: '#86EFAC',
    deep: '#15803D',
    glow: 'rgba(34, 197, 94, 0.5)',
  };
}

export function getTempLiquidRatio(tempC: number): number {
  if (!Number.isFinite(tempC)) return 0.5;
  // Map 0°C -> 0.16 (cold low red bulb/stem) up to 42°C -> 0.94 (hot near top)
  const clamped = Math.max(0, Math.min(42, tempC));
  return 0.16 + (clamped / 42) * 0.78;
}

export const ThermometerIcon: React.FC<ThermometerIconProps> = React.memo(
  ({ tempC, height = 48, animate = true }) => {
    const uid = useId();
    const tubeGradId = `thermo-tube-${uid}`;
    const liqGradId = `thermo-liq-${uid}`;
    const bulbGlowId = `thermo-glow-${uid}`;

    const ratio = getTempLiquidRatio(tempC);
    const width = Math.round(height * 0.58);

    // Coordinate system: 0..32 x 0..56
    const tubeTop = 6;
    const tubeBottom = 38;
    const tubeHeight = tubeBottom - tubeTop;
    const fillH = Math.max(4, tubeHeight * ratio);
    const fillY = tubeBottom - fillH;

    return (
      <svg
        width={width}
        height={height}
        viewBox="0 0 32 56"
        className="shrink-0 overflow-visible"
        aria-label={`Termômetro em ${Math.round(tempC)} graus`}
      >
        <defs>
          <linearGradient id={tubeGradId} x1="0%" y1="0%" x2="100%" y2="0%">
            <stop offset="0%" stopColor="rgba(255,255,255,0.42)" />
            <stop offset="35%" stopColor="rgba(255,255,255,0.10)" />
            <stop offset="100%" stopColor="rgba(15,23,42,0.52)" />
          </linearGradient>
          <linearGradient id={liqGradId} x1="0%" y1="100%" x2="0%" y2="0%">
            <stop offset="0%" stopColor="#B91C1C" />
            <stop offset="55%" stopColor="#EF4444" />
            <stop offset="100%" stopColor="#FF6B6B" />
          </linearGradient>
          <radialGradient id={bulbGlowId} cx="50%" cy="50%" r="50%">
            <stop offset="0%" stopColor="#FF5252" stopOpacity="0.65" />
            <stop offset="100%" stopColor="#EF4444" stopOpacity="0" />
          </radialGradient>
        </defs>

        {/* Warm ambient glow behind bulb */}
        <circle
          cx="16"
          cy="43"
          r="12.5"
          fill={`url(#${bulbGlowId})`}
          className={animate ? 'anim-thermo-bulb' : ''}
          style={{ transformOrigin: '16px 43px' }}
        />

        {/* Metallic outer glass body */}
        <rect
          x="10.2"
          y="3.2"
          width="11.6"
          height="36"
          rx="5.8"
          fill="rgba(15,23,42,0.58)"
          stroke="rgba(255,255,255,0.6)"
          strokeWidth="1.35"
        />
        <circle
          cx="16"
          cy="43"
          r="9.4"
          fill="rgba(15,23,42,0.65)"
          stroke="rgba(255,255,255,0.6)"
          strokeWidth="1.35"
        />

        {/* Inner dark track for contrast */}
        <rect x="13" y={tubeTop} width="6" height={tubeHeight + 2} rx="3" fill="rgba(0,0,0,0.45)" />

        {/* Subtle temperature tick marks on the glass */}
        {[11, 17, 23, 29, 35].map((y) => (
          <line
            key={y}
            x1="21.5"
            y1={y}
            x2="24.2"
            y2={y}
            stroke="rgba(255,255,255,0.55)"
            strokeWidth="1"
            strokeLinecap="round"
          />
        ))}

        {/* Rising/falling red liquid column driven by real temperature */}
        <rect
          x="13.2"
          y={fillY}
          width="5.6"
          height={fillH + 5}
          rx="2.8"
          fill={`url(#${liqGradId})`}
          style={{ transition: 'y 700ms ease-out, height 700ms ease-out' }}
        />

        {/* Meniscus highlight pulsing softly */}
        <ellipse
          cx="16"
          cy={fillY + 1.2}
          rx="2.6"
          ry="1.2"
          fill="#FFC4C4"
          fillOpacity="0.9"
          className={animate ? 'anim-thermo-meniscus' : ''}
        />

        {/* Red bulb core */}
        <circle cx="16" cy="43" r="6.7" fill={`url(#${liqGradId})`} />
        <circle cx="13.6" cy="40.6" r="2.1" fill="rgba(255,255,255,0.55)" />

        {/* Glossy glass reflection overlay */}
        <rect x="10.8" y="4" width="10.4" height="33" rx="5.2" fill={`url(#${tubeGradId})`} />
        <line
          x1="12.6"
          y1="8"
          x2="12.6"
          y2="33"
          stroke="rgba(255,255,255,0.5)"
          strokeWidth="1.2"
          strokeLinecap="round"
        />
      </svg>
    );
  }
);

interface DynamicBatteryIconProps {
  level: number;
  charging?: boolean;
  height?: number;
  animate?: boolean;
}

export const DynamicBatteryIcon: React.FC<DynamicBatteryIconProps> = React.memo(
  ({ level, charging = false, height = 46, animate = true }) => {
    const uid = useId();
    const fillGradId = `batt-fill-${uid}`;
    const glassGradId = `batt-glass-${uid}`;
    const glowId = `batt-glow-${uid}`;

    const clamped = Math.max(0, Math.min(100, level));
    const palette = getBatteryZoneColor(clamped);
    const width = Math.round(height * 0.62);

    // Coordinate system: 0..32 x 0..52
    const innerTop = 10.5;
    const innerBottom = 45.5;
    const innerMaxH = innerBottom - innerTop;
    const fillH = Math.max(3, (innerMaxH * clamped) / 100);
    const fillY = innerBottom - fillH;

    return (
      <svg
        width={width}
        height={height}
        viewBox="0 0 32 52"
        className="shrink-0 overflow-visible"
        aria-label={`Bateria em ${clamped}%`}
      >
        <defs>
          <linearGradient id={fillGradId} x1="0%" y1="100%" x2="0%" y2="0%">
            <stop offset="0%" stopColor={palette.deep} />
            <stop offset="60%" stopColor={palette.main} />
            <stop offset="100%" stopColor={palette.light} />
          </linearGradient>
          <linearGradient id={glassGradId} x1="0%" y1="0%" x2="100%" y2="0%">
            <stop offset="0%" stopColor="rgba(255,255,255,0.34)" />
            <stop offset="35%" stopColor="rgba(255,255,255,0.06)" />
            <stop offset="100%" stopColor="rgba(15,23,42,0.45)" />
          </linearGradient>
          <radialGradient id={glowId} cx="50%" cy="62%" r="52%">
            <stop offset="0%" stopColor={palette.main} stopOpacity="0.48" />
            <stop offset="100%" stopColor={palette.main} stopOpacity="0" />
          </radialGradient>
        </defs>

        {/* Ambient color aura matching green / yellow / red level */}
        <ellipse
          cx="16"
          cy="30"
          rx="16"
          ry="21"
          fill={`url(#${glowId})`}
          className={animate ? 'anim-batt-liquid' : ''}
          style={{ transformOrigin: '16px 30px' }}
        />

        {/* Metallic battery cap */}
        <rect
          x="10.5"
          y="2.5"
          width="11"
          height="4.4"
          rx="1.8"
          fill="rgba(226,232,240,0.78)"
        />

        {/* Outer glass casing */}
        <rect
          x="4.5"
          y="6.8"
          width="23"
          height="42"
          rx="5.2"
          fill="rgba(15,23,42,0.62)"
          stroke="rgba(255,255,255,0.62)"
          strokeWidth="1.5"
        />

        {/* Dark chamber track */}
        <rect x="7.8" y={innerTop} width="16.4" height={innerMaxH} rx="2.8" fill="rgba(0,0,0,0.48)" />

        {/* Dynamic colored level fill (Red 0-33%, Yellow 34-66%, Green 67-100%) */}
        <rect
          x="8.2"
          y={fillY}
          width="15.6"
          height={fillH}
          rx="2.6"
          fill={`url(#${fillGradId})`}
          className={animate ? 'anim-batt-liquid' : ''}
          style={{
            transformOrigin: `16px ${innerBottom}px`,
            transition: 'y 600ms ease-out, height 600ms ease-out, fill 450ms ease',
          }}
        />

        {/* Glowing top liquid surface line */}
        <rect
          x="8.6"
          y={Math.max(innerTop, fillY)}
          width="14.8"
          height="2.1"
          rx="1"
          fill={palette.light}
          fillOpacity="0.92"
        />

        {/* Subtle divider ticks showing the 3 color zones */}
        <line x1="8" y1={innerBottom - innerMaxH / 3} x2="24" y2={innerBottom - innerMaxH / 3} stroke="rgba(15,23,42,0.55)" strokeWidth="0.9" />
        <line x1="8" y1={innerBottom - (innerMaxH * 2) / 3} x2="24" y2={innerBottom - (innerMaxH * 2) / 3} stroke="rgba(15,23,42,0.55)" strokeWidth="0.9" />

        {/* Subtle glass reflection overlay */}
        <rect x="5.2" y="7.5" width="21.6" height="40.6" rx="4.5" fill={`url(#${glassGradId})`} />
        <line
          x1="9.8"
          y1="11.5"
          x2="9.8"
          y2="43.5"
          stroke="rgba(255,255,255,0.42)"
          strokeWidth="1.4"
          strokeLinecap="round"
        />

        {/* Crisp lightning bolt overlay when charging */}
        {charging && (
          <path
            d="M18.2 19 L11.5 29.2 H16.2 L13.8 37.5 L20.5 26.8 H15.8 Z"
            fill="#FFFFFF"
            stroke="rgba(15,23,42,0.55)"
            strokeWidth="0.9"
            strokeLinejoin="round"
          />
        )}
      </svg>
    );
  }
);
