import React from 'react';
import { WidgetConfig } from '../types/widget';

export type WeatherCondition = 'sun' | 'cloud' | 'rain';

export function resolveWeatherCondition(
  mode: WidgetConfig['weatherEffectMode'],
  weatherCode: number
): WeatherCondition {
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

const RAIN_DROPS = Array.from({ length: 14 }, (_, i) => ({
  left: 8 + ((i * 21) % 86),
  delay: (i * 0.23) % 1.4,
  dur: 0.95 + (i % 3) * 0.22,
  h: 13 + (i % 3) * 5,
}));

const CloudShape: React.FC<{
  className?: string;
  style?: React.CSSProperties;
  tint?: 'sunlit' | 'cool' | 'storm';
}> = ({ className = '', style, tint = 'cool' }) => {
  const uid = React.useId().replace(/:/g, '');
  const gradTop = `cl-top-${uid}`;
  const gradBot = `cl-bot-${uid}`;
  const blurId = `cl-blur-${uid}`;

  const fills =
    tint === 'sunlit'
      ? {
          hi: 'rgba(255, 250, 232, 0.78)',
          mid: 'rgba(253, 230, 178, 0.36)',
          bot: 'rgba(217, 175, 110, 0.24)',
        }
      : tint === 'storm'
        ? {
            hi: 'rgba(186, 200, 218, 0.52)',
            mid: 'rgba(100, 116, 139, 0.34)',
            bot: 'rgba(30, 41, 59, 0.38)',
          }
        : {
            hi: 'rgba(248, 250, 252, 0.68)',
            mid: 'rgba(203, 213, 225, 0.32)',
            bot: 'rgba(100, 116, 139, 0.22)',
          };

  return (
    <svg
      viewBox="0 0 120 52"
      className={`pointer-events-none overflow-visible ${className}`}
      style={style}
      aria-hidden="true"
    >
      <defs>
        <filter id={blurId} x="-25%" y="-25%" width="150%" height="150%">
          <feGaussianBlur stdDeviation="2.4" />
        </filter>
        <radialGradient id={gradTop} cx="50%" cy="32%" r="58%">
          <stop offset="0%" stopColor={fills.hi} />
          <stop offset="60%" stopColor={fills.mid} />
          <stop offset="100%" stopColor={fills.mid} stopOpacity="0" />
        </radialGradient>
        <radialGradient id={gradBot} cx="50%" cy="55%" r="55%">
          <stop offset="0%" stopColor={fills.bot} />
          <stop offset="100%" stopColor={fills.bot} stopOpacity="0" />
        </radialGradient>
      </defs>
      <g filter={`url(#${blurId})`}>
        {/* Soft shaded underbelly */}
        <ellipse cx="60" cy="36" rx="44" ry="11" fill={`url(#${gradBot})`} />
        {/* Outer wispy billows */}
        <ellipse cx="32" cy="30" rx="22" ry="12" fill={`url(#${gradTop})`} opacity="0.72" />
        <ellipse cx="86" cy="31" rx="21" ry="11" fill={`url(#${gradTop})`} opacity="0.68" />
        {/* Main sunlit volumetric crown */}
        <ellipse cx="52" cy="21" rx="24" ry="15" fill={`url(#${gradTop})`} opacity="0.92" />
        <ellipse cx="70" cy="24" rx="20" ry="13" fill={`url(#${gradTop})`} opacity="0.84" />
      </g>
    </svg>
  );
};

interface WeatherFxLayerProps {
  condition: WeatherCondition;
  animate: boolean;
  variant?: 'circle' | 'card' | 'wide';
  sunTopPx?: number;
  sunSizePx?: number;
  rainScale?: number;
  showBackdrop?: boolean;
}

export const WeatherFxLayer: React.FC<WeatherFxLayerProps> = React.memo(({
  condition,
  animate,
  variant = 'card',
  sunTopPx,
  sunSizePx,
  rainScale = 1,
  showBackdrop = true,
}) => {
  const isCircle = variant === 'circle';
  const glowSize = sunSizePx ?? (isCircle ? 142 : 196);
  const raysSize = Math.round(glowSize * 0.88);
  const topPx = sunTopPx ?? (isCircle ? 6 : -40);

  if (condition === 'sun') {
    return (
      <div
        className={`pointer-events-none absolute inset-0 overflow-hidden ${isCircle ? 'rounded-full' : ''}`}
      >
        {/* Warm sunlit bloom */}
        <div
          className={`${animate ? 'anim-sun-glow ' : '-translate-x-1/2 '}absolute rounded-full`}
          style={{
            left: variant === 'card' ? '74%' : '50%',
            top: `${topPx}px`,
            width: `${glowSize}px`,
            height: `${glowSize}px`,
            background:
              'radial-gradient(circle, rgba(255,224,130,0.44) 0%, rgba(255,178,48,0.18) 46%, rgba(255,167,38,0) 74%)',
          }}
        />

        {/* Slowly rotating golden rays */}
        {animate && (
          <svg
            className="anim-sun-rays absolute opacity-35"
            style={{
              left: variant === 'card' ? '74%' : '50%',
              top: `${topPx + Math.round((glowSize - raysSize) * 0.5)}px`,
              marginLeft: `-${Math.round(raysSize / 2)}px`,
              width: `${raysSize}px`,
              height: `${raysSize}px`,
            }}
            viewBox="0 0 120 120"
            aria-hidden="true"
          >
            {Array.from({ length: 12 }, (_, i) => (
              <line
                key={i}
                x1="60"
                y1="26"
                x2="60"
                y2="5"
                stroke="#FFE082"
                strokeWidth={i % 2 === 0 ? '2.4' : '1.4'}
                strokeLinecap="round"
                transform={`rotate(${i * 30} 60 60)`}
              />
            ))}
          </svg>
        )}

        {/* Delicate sunlit wisps drifting past */}
        {animate ? (
          <>
            <CloudShape
              tint="sunlit"
              className="anim-cloud-sun absolute left-0"
              style={{
                top: isCircle ? '10%' : '6%',
                width: isCircle ? '56px' : '64px',
                animationDelay: '-2s',
              }}
            />
            <CloudShape
              tint="sunlit"
              className="anim-cloud-sun absolute left-0"
              style={{
                top: isCircle ? '34%' : '26%',
                width: isCircle ? '42px' : '48px',
                animationDuration: '28s',
                animationDelay: '-14s',
                opacity: 0.72,
              }}
            />
          </>
        ) : (
          <CloudShape
            tint="sunlit"
            className="absolute opacity-35"
            style={{
              top: isCircle ? '12%' : '8%',
              left: '18%',
              width: isCircle ? '48px' : '56px',
            }}
          />
        )}
      </div>
    );
  }

  if (condition === 'cloud') {
    return (
      <div
        className={`pointer-events-none absolute inset-0 overflow-hidden ${isCircle ? 'rounded-full' : ''}`}
        style={
          showBackdrop
            ? {
                background:
                  'linear-gradient(180deg, rgba(148,163,184,0.18) 0%, rgba(100,116,139,0.06) 52%, rgba(15,23,42,0) 100%)',
              }
            : undefined
        }
      >
        {animate ? (
          <>
            <CloudShape
              tint="cool"
              className="anim-cloud-drift-1 absolute left-0"
              style={{
                top: isCircle ? '8%' : '4%',
                width: isCircle ? '66px' : '74px',
                animationDelay: '-3s',
              }}
            />
            <CloudShape
              tint="cool"
              className="anim-cloud-drift-2 absolute left-0"
              style={{
                top: isCircle ? '28%' : '20%',
                width: isCircle ? '54px' : '62px',
                animationDelay: '-11s',
                opacity: 0.8,
              }}
            />
            <CloudShape
              tint="cool"
              className="anim-cloud-drift-1 absolute left-0"
              style={{
                top: isCircle ? '48%' : '34%',
                width: isCircle ? '46px' : '52px',
                animationDuration: '26s',
                animationDelay: '-15s',
                opacity: 0.52,
              }}
            />
          </>
        ) : (
          <>
            <CloudShape
              tint="cool"
              className="absolute opacity-60"
              style={{ top: '8%', left: '10%', width: isCircle ? '58px' : '68px' }}
            />
            <CloudShape
              tint="cool"
              className="absolute opacity-42"
              style={{ top: '26%', right: '10%', width: isCircle ? '48px' : '56px' }}
            />
          </>
        )}
      </div>
    );
  }

  // 'rain' — subtle storm mist + smaller realistic dark clouds + diagonal falling drops
  return (
    <div
      className={`pointer-events-none absolute inset-0 overflow-hidden ${isCircle ? 'rounded-full' : ''}`}
      style={
        showBackdrop
          ? {
              background:
                'linear-gradient(180deg, rgba(56,189,248,0.18) 0%, rgba(15,23,42,0.12) 44%, rgba(15,23,42,0) 78%)',
            }
          : undefined
      }
    >
      {showBackdrop && (
        <div
          className={`absolute inset-x-0 top-0 ${animate ? 'anim-storm-mist' : ''}`}
          style={{
            height: '40%',
            background:
              'radial-gradient(ellipse at 50% 0%, rgba(148,163,184,0.28) 0%, rgba(30,41,59,0) 76%)',
          }}
        />
      )}

      {animate ? (
        <>
          <CloudShape
            tint="storm"
            className="anim-cloud-drift-1 absolute left-0"
            style={{
              top: isCircle ? '4%' : '2%',
              width: isCircle ? '68px' : '78px',
              animationDuration: '16s',
              animationDelay: '-2s',
            }}
          />
          <CloudShape
            tint="storm"
            className="anim-cloud-drift-2 absolute left-0"
            style={{
              top: isCircle ? '18%' : '14%',
              width: isCircle ? '54px' : '62px',
              animationDuration: '22s',
              animationDelay: '-9s',
              opacity: 0.78,
            }}
          />
          {RAIN_DROPS.map((drop, idx) => (
            <span
              key={idx}
              className="anim-rain-drop absolute top-0 rounded-full bg-gradient-to-b from-transparent via-sky-200/85 to-sky-300"
              style={{
                left: `${drop.left}%`,
                width: `${(1.55 * rainScale).toFixed(2)}px`,
                height: `${Math.round(drop.h * rainScale)}px`,
                animationDuration: `${drop.dur}s`,
                animationDelay: `${drop.delay}s`,
              }}
            />
          ))}
        </>
      ) : (
        <CloudShape
          tint="storm"
          className="absolute opacity-60"
          style={{ top: '4%', left: '14%', width: isCircle ? '60px' : '68px' }}
        />
      )}
    </div>
  );
});
