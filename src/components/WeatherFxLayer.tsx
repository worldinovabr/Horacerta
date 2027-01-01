import React from 'react';
import { WidgetConfig } from '../types/widget';

export type WeatherCondition = 'sun' | 'cloud' | 'rain' | 'storm';

export function resolveWeatherCondition(
  mode: WidgetConfig['weatherEffectMode'],
  weatherCode: number
): WeatherCondition {
  if (mode === 'sun' || mode === 'rain' || mode === 'storm') return mode;
  if (weatherCode === 0 || weatherCode === 1) return 'sun';
  if (weatherCode >= 95) return 'storm';
  if (
    (weatherCode >= 51 && weatherCode <= 67) ||
    (weatherCode >= 80 && weatherCode <= 82)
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

const STORM_DROPS = Array.from({ length: 20 }, (_, i) => ({
  left: 5 + ((i * 19) % 90),
  delay: (i * 0.17) % 1.15,
  dur: 0.68 + (i % 3) * 0.16,
  h: 15 + (i % 3) * 6,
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

  if (condition === 'storm') {
    return (
      <div
        className={`pointer-events-none absolute inset-0 overflow-hidden ${isCircle ? 'rounded-full' : ''}`}
        style={
          showBackdrop
            ? {
                background:
                  'linear-gradient(180deg, rgba(30,41,59,0.34) 0%, rgba(15,23,42,0.18) 52%, rgba(15,23,42,0) 86%)',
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
                'radial-gradient(ellipse at 50% 0%, rgba(71,85,105,0.42) 0%, rgba(15,23,42,0) 78%)',
            }}
          />
        )}

        {/* Distant cloud sheet-lightning subtle illumination (soft radial, never a sharp box) */}
        {animate && (
          <>
            <div
              className="anim-sheet-flash absolute inset-0"
              style={{
                background:
                  'radial-gradient(ellipse at 50% 16%, rgba(165,180,252,0.32) 0%, rgba(56,189,248,0.08) 42%, rgba(15,23,42,0) 74%)',
              }}
            />
            <div
              className="anim-cloud-flash-left absolute rounded-full"
              style={{
                left: isCircle ? '8%' : '12%',
                top: isCircle ? '-4%' : '-8%',
                width: isCircle ? '96px' : '148px',
                height: isCircle ? '84px' : '122px',
                background:
                  'radial-gradient(circle, rgba(224,242,254,0.62) 0%, rgba(129,140,248,0.28) 42%, rgba(56,189,248,0) 76%)',
              }}
            />
            <div
              className="anim-cloud-flash-right absolute rounded-full"
              style={{
                right: isCircle ? '8%' : '12%',
                top: isCircle ? '-4%' : '-8%',
                width: isCircle ? '92px' : '142px',
                height: isCircle ? '80px' : '116px',
                background:
                  'radial-gradient(circle, rgba(224,242,254,0.58) 0%, rgba(96,165,250,0.24) 44%, rgba(56,189,248,0) 76%)',
              }}
            />
          </>
        )}

        {/* Brooding storm clouds */}
        {animate ? (
          <>
            <CloudShape
              tint="storm"
              className="anim-cloud-drift-1 absolute left-0"
              style={{
                top: isCircle ? '2%' : '0%',
                width: isCircle ? '74px' : '86px',
                animationDuration: '14s',
                animationDelay: '-2s',
              }}
            />
            <CloudShape
              tint="storm"
              className="anim-cloud-drift-2 absolute left-0"
              style={{
                top: isCircle ? '14%' : '10%',
                width: isCircle ? '60px' : '70px',
                animationDuration: '19s',
                animationDelay: '-8s',
                opacity: 0.88,
              }}
            />
          </>
        ) : (
          <CloudShape
            tint="storm"
            className="absolute opacity-75"
            style={{ top: '2%', left: '14%', width: isCircle ? '64px' : '74px' }}
          />
        )}

        {/* Realistic forked lightning bolts positioned on the flanks so digits stay readable */}
        <svg
          viewBox="0 0 240 160"
          preserveAspectRatio="xMidYMid meet"
          className="pointer-events-none absolute inset-0 h-full w-full overflow-visible"
          aria-hidden="true"
        >
          <defs>
            <filter id="bolt-glow-sm" x="-40%" y="-20%" width="180%" height="140%">
              <feGaussianBlur stdDeviation="2.6" />
            </filter>
          </defs>

          {/* Left forked lightning bolt */}
          <g className={animate ? 'anim-bolt-left' : 'opacity-35'}>
            <g filter="url(#bolt-glow-sm)" fill="none" strokeLinecap="round" strokeLinejoin="round">
              <path
                d="M58 10 L47 44 L59 48 L43 86 L54 90 L38 134"
                stroke="#818CF8"
                strokeWidth="7.5"
                strokeOpacity="0.65"
              />
              <path
                d="M47 44 L34 64 L38 76"
                stroke="#60A5FA"
                strokeWidth="3.6"
                strokeOpacity="0.55"
              />
              <path
                d="M43 86 L62 108"
                stroke="#60A5FA"
                strokeWidth="3.2"
                strokeOpacity="0.48"
              />
            </g>
            <g fill="none" strokeLinecap="round" strokeLinejoin="round">
              <path
                d="M58 10 L47 44 L59 48 L43 86 L54 90 L38 134"
                stroke="#BAE6FD"
                strokeWidth="3.1"
                strokeOpacity="0.92"
              />
              <path
                d="M58 10 L47 44 L59 48 L43 86 L54 90 L38 134"
                stroke="#FFFFFF"
                strokeWidth="1.45"
              />
              <path
                d="M47 44 L34 64 L38 76"
                stroke="#E0F2FE"
                strokeWidth="1.2"
                strokeOpacity="0.9"
              />
              <path
                d="M43 86 L62 108"
                stroke="#E0F2FE"
                strokeWidth="0.95"
                strokeOpacity="0.78"
              />
            </g>
          </g>

          {/* Right forked lightning bolt */}
          {animate && (
            <g className="anim-bolt-right">
              <g filter="url(#bolt-glow-sm)" fill="none" strokeLinecap="round" strokeLinejoin="round">
                <path
                  d="M184 8 L195 39 L183 45 L199 80 L187 86 L202 128"
                  stroke="#60A5FA"
                  strokeWidth="7.2"
                  strokeOpacity="0.62"
                />
                <path
                  d="M195 39 L209 58 L205 70"
                  stroke="#818CF8"
                  strokeWidth="3.4"
                  strokeOpacity="0.52"
                />
                <path
                  d="M199 80 L178 102"
                  stroke="#60A5FA"
                  strokeWidth="3"
                  strokeOpacity="0.45"
                />
              </g>
              <g fill="none" strokeLinecap="round" strokeLinejoin="round">
                <path
                  d="M184 8 L195 39 L183 45 L199 80 L187 86 L202 128"
                  stroke="#BAE6FD"
                  strokeWidth="2.9"
                  strokeOpacity="0.9"
                />
                <path
                  d="M184 8 L195 39 L183 45 L199 80 L187 86 L202 128"
                  stroke="#FFFFFF"
                  strokeWidth="1.35"
                />
                <path
                  d="M195 39 L209 58 L205 70"
                  stroke="#E0F2FE"
                  strokeWidth="1.1"
                  strokeOpacity="0.88"
                />
                <path
                  d="M199 80 L178 102"
                  stroke="#E0F2FE"
                  strokeWidth="0.9"
                  strokeOpacity="0.74"
                />
              </g>
            </g>
          )}
        </svg>

        {/* Denser heavy diagonal thunderstorm rain */}
        {animate &&
          STORM_DROPS.map((drop, idx) => (
            <span
              key={idx}
              className="anim-rain-drop absolute top-0 rounded-full bg-gradient-to-b from-transparent via-indigo-100/80 to-sky-200/95"
              style={{
                left: `${drop.left}%`,
                width: `${(1.65 * rainScale).toFixed(2)}px`,
                height: `${Math.round(drop.h * rainScale)}px`,
                animationDuration: `${drop.dur}s`,
                animationDelay: `${drop.delay}s`,
              }}
            />
          ))}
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
