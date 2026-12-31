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

interface Icon3DProps {
  name: Icon3DName;
  size?: number;
  animate?: boolean;
  className?: string;
}

export const Icon3D: React.FC<Icon3DProps> = React.memo(({
  name,
  size = 28,
  animate = true,
  className = '',
}) => {
  const [failed, setFailed] = useState(false);
  const entry = ICON_MAP[name];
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
        src={entry.src}
        alt={entry.alt}
        decoding="async"
        draggable={false}
        referrerPolicy="no-referrer"
        onError={() => setFailed(true)}
        className="h-[108%] w-[108%] object-cover"
      />
    </span>
  );
});
