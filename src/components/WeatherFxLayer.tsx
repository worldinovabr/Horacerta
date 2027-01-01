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
  const fills =
    tint === 'sunlit'
      ? {
          top: 'rgba(255, 248, 225, 0.72)',
          mid: 'rgba(253, 230, 178, 0.42)',
          bot: 'rgba(217, 175, 110, 0.2)',
        }
      : tint === 'storm'
        ? {
            top: 'rgba(148, 163, 184, 0.56)',
            mid: 'rgba(71, 85, 105, 0.48)',
            bot: 'rgba(15, 23, 42, 0.34)',
          }
        : {
            top: 'rgba(241, 245, 249, 0.62)',
            mid: 'rgba(203, 213, 225, 0.42)',
            bot: 'rgba(100, 116, 139, 0.2)',
          };

  return (
    <svg
      viewBox="0 0 120 48"
      className={`pointer-events-none ${className}`}
      style={style}
      aria-hidden="true"
    >
      <path
        d="M22 40h72c11 0 19-7 19-16s-8-15-17-15c-2.8-5.5-9.5-9-16.5-9-8.8 0-16.3 5.5-18.8 13-2.1-.9-4.5-1.3-7-1.3-8.6 0-15.7 5.8-17 13.5C19 25.5 13 30 13 35c0 3 4 5 9 5Z"
        fill={fills.bot}
        transform="translate(0 3)"
      />
      <path
        d="M22 39h72c10.5 0 18.5-6.6 18.5-15.2 0-8.1-7.4-14.5-16.6-14.7-2.8-5.4-9.3-9-16.4-9-8.6 0-15.9 5.3-18.5 12.6-2-.8-4.3-1.2-6.7-1.2-8.4 0-15.4 5.6-16.7 13.1C19.6 25 13.5 29.4 13.5 34.4c0 2.7 3.8 4.6 8.5 4.6Z"
        fill={fills.mid}
      />
      <ellipse cx="64" cy="14" rx="22" ry="8.5" fill={fills.top} opacity="0.6" />
      <ellipse cx="42" cy="21" rx="15" ry="6.5" fill={fills.top} opacity="0.45" />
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
  const glowSize = sunSizePx ?? (isCircle ? 142 : 210);
  const raysSize = Math.round(glowSize * 0.88);
  const topPx = sunTopPx ?? (isCircle ? 6 : -44);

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

        {/* Soft sunlit volumetric clouds drifting past */}
        {animate ? (
          <>
            <CloudShape
              tint="sunlit"
              className="anim-cloud-sun absolute left-0"
              style={{
                top: isCircle ? '12%' : '10%',
                width: isCircle ? '76px' : '106px',
                animationDelay: '-2s',
              }}
            />
            <CloudShape
              tint="sunlit"
              className="anim-cloud-sun absolute left-0"
              style={{
                top: isCircle ? '42%' : '46%',
                width: isCircle ? '58px' : '82px',
                animationDuration: '28s',
                animationDelay: '-14s',
              }}
            />
          </>
        ) : (
          <CloudShape
            tint="sunlit"
            className="absolute opacity-30"
            style={{
              top: isCircle ? '14%' : '14%',
              left: '16%',
              width: isCircle ? '64px' : '90px',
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
                  'linear-gradient(180deg, rgba(148,163,184,0.22) 0%, rgba(100,116,139,0.08) 54%, rgba(15,23,42,0) 100%)',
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
                top: isCircle ? '10%' : '8%',
                width: isCircle ? '92px' : '132px',
                animationDelay: '-3s',
              }}
            />
            <CloudShape
              tint="cool"
              className="anim-cloud-drift-2 absolute left-0"
              style={{
                top: isCircle ? '34%' : '36%',
                width: isCircle ? '80px' : '116px',
                animationDelay: '-11s',
              }}
            />
            <CloudShape
              tint="cool"
              className="anim-cloud-drift-1 absolute left-0"
              style={{
                top: isCircle ? '58%' : '62%',
                width: isCircle ? '68px' : '98px',
                animationDuration: '24s',
                animationDelay: '-15s',
                opacity: 0.45,
              }}
            />
          </>
        ) : (
          <>
            <CloudShape
              tint="cool"
              className="absolute opacity-55"
              style={{ top: '12%', left: '8%', width: isCircle ? '82px' : '112px' }}
            />
            <CloudShape
              tint="cool"
              className="absolute opacity-38"
              style={{ top: '42%', right: '8%', width: isCircle ? '70px' : '96px' }}
            />
          </>
        )}
      </div>
    );
  }

  // 'rain' — storm mist + drifting dark rain clouds + diagonal falling drops
  return (
    <div
      className={`pointer-events-none absolute inset-0 overflow-hidden ${isCircle ? 'rounded-full' : ''}`}
      style={
        showBackdrop
          ? {
              background:
                'linear-gradient(180deg, rgba(56,189,248,0.22) 0%, rgba(15,23,42,0.16) 44%, rgba(15,23,42,0) 78%)',
            }
          : undefined
      }
    >
      {showBackdrop && (
        <div
          className={`absolute inset-x-0 top-0 ${animate ? 'anim-storm-mist' : ''}`}
          style={{
            height: '46%',
            background:
              'radial-gradient(ellipse at 50% 0%, rgba(148,163,184,0.34) 0%, rgba(30,41,59,0) 76%)',
          }}
        />
      )}

      {animate ? (
        <>
          <CloudShape
            tint="storm"
            className="anim-cloud-drift-1 absolute left-0"
            style={{
              top: isCircle ? '4%' : '4%',
              width: isCircle ? '96px' : '138px',
              animationDuration: '14s',
              animationDelay: '-2s',
            }}
          />
          <CloudShape
            tint="storm"
            className="anim-cloud-drift-2 absolute left-0"
            style={{
              top: isCircle ? '20%' : '18%',
              width: isCircle ? '80px' : '118px',
              animationDuration: '20s',
              animationDelay: '-9s',
            }}
          />
          {RAIN_DROPS.map((drop, idx) => (
            <span
              key={idx}
              className="anim-rain-drop absolute top-0 rounded-full bg-gradient-to-b from-transparent via-sky-200/85 to-sky-300"
              style={{
                left: `${drop.left}%`,
                width: `${(1.65 * rainScale).toFixed(2)}px`,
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
          style={{ top: '6%', left: '14%', width: isCircle ? '84px' : '120px' }}
        />
      )}
    </div>
  );
});
