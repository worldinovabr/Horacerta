import React, { useState } from 'react';
import { Clock, BatteryCharging, Thermometer, CloudSun, Palette } from 'lucide-react';

export type Icon3DName = 'clock' | 'weather' | 'battery' | 'temperature' | 'palette';

const ICON_MAP: Record<
  Icon3DName,
  { src: string; alt: string; animClass: string; Fallback: React.FC<{ className?: string }> }
> = {
  clock: {
    src: './src/assets/images/opt/icon_3d_clock_emblem_1798684865215.jpg',
    alt: 'Ícone 3D de relógio',
    animClass: 'anim-3d-clock',
    Fallback: Clock,
  },
  weather: {
    src: './src/assets/images/opt/icon_3d_weather_suncloud_1798684863613.jpg',
    alt: 'Ícone 3D de clima',
    animClass: 'anim-3d-weather',
    Fallback: CloudSun,
  },
  battery: {
    src: './src/assets/images/opt/icon_3d_battery_glass_1798684864471.jpg',
    alt: 'Ícone 3D de bateria',
    animClass: 'anim-3d-battery',
    Fallback: BatteryCharging,
  },
  temperature: {
    src: './src/assets/images/opt/icon_3d_temperature_dial_1798684864298.jpg',
    alt: 'Ícone 3D de temperatura',
    animClass: 'anim-3d-temp',
    Fallback: Thermometer,
  },
  palette: {
    src: './src/assets/images/opt/icon_3d_palette_wheel_1798684865829.jpg',
    alt: 'Ícone 3D de paleta',
    animClass: 'anim-3d-palette',
    Fallback: Palette,
  },
};

export type Weather3DCondition = 'sun' | 'partly' | 'cloud' | 'rain' | 'storm';

const WEATHER_3D_SRC: Record<Weather3DCondition, { src: string; alt: string }> = {
  sun: {
    src: './src/assets/images/opt/icon_3d_sun_glow_1798842624225.jpg',
    alt: 'Ícone 3D de sol',
  },
  partly: {
    src: './src/assets/images/opt/icon_3d_weather_suncloud_1798684863613.jpg',
    alt: 'Ícone 3D de sol com nuvens',
  },
  cloud: {
    src: './src/assets/images/opt/icon_3d_cloud_fluffy_1798842625003.jpg',
    alt: 'Ícone 3D de nuvens',
  },
  rain: {
    src: './src/assets/images/opt/icon_3d_rain_cloud_1798842625519.jpg',
    alt: 'Ícone 3D de chuva',
  },
  storm: {
    src: './src/assets/images/opt/icon_3d_storm_bolt_1798842625151.jpg',
    alt: 'Ícone 3D de tempestade',
  },
};

interface Icon3DProps {
  name: Icon3DName;
  size?: number;
  animate?: boolean;
  weatherCondition?: Weather3DCondition;
  className?: string;
}

export const Icon3D: React.FC<Icon3DProps> = React.memo(({
  name,
  size = 28,
  animate = true,
  weatherCondition,
  className = '',
}) => {
  const [failed, setFailed] = useState(false);
  const entry = ICON_MAP[name];
  const weatherOverride = name === 'weather' && weatherCondition ? WEATHER_3D_SRC[weatherCondition] : null;
  const imgSrc = weatherOverride?.src ?? entry.src;
  const imgAlt = weatherOverride?.alt ?? entry.alt;
  const Fallback = entry.Fallback;

  if (failed) {
    return (
      <span
        className={`inline-flex shrink-0 items-center justify-center rounded-full bg-[#1C222D] text-sky-400 ring-1 ring-white/10 ${className}`}
        style={{ width: size, height: size }}
      >
        <Fallback className="h-[58%] w-[58%]" />
      </span>
    );
  }

  return (
    <span
      className={`inline-flex shrink-0 items-center justify-center overflow-hidden rounded-full bg-[#181C24] shadow-[0_3px_8px_rgba(0,0,0,0.4)] ring-1 ring-white/15 ${
        animate ? entry.animClass : ''
      } ${className}`}
      style={{ width: size, height: size }}
    >
      <img
        src={imgSrc}
        alt={imgAlt}
        decoding="async"
        draggable={false}
        referrerPolicy="no-referrer"
        onError={() => setFailed(true)}
        className="h-[108%] w-[108%] object-cover"
      />
    </span>
  );
});
