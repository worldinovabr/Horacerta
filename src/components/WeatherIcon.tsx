import React from 'react';
import {
  Cloud,
  CloudDrizzle,
  CloudFog,
  CloudLightning,
  CloudMoon,
  CloudRain,
  CloudSnow,
  CloudSun,
  Moon,
  Sun,
} from 'lucide-react';

interface WeatherIconProps {
  code: number;
  isDay: boolean;
  className?: string;
}

export const WeatherIcon: React.FC<WeatherIconProps> = ({
  code,
  isDay,
  className = 'h-7 w-7',
}) => {
  const strokeWidth = 1.4;
  if (code === 0) {
    return isDay ? (
      <Sun className={className} strokeWidth={strokeWidth} />
    ) : (
      <Moon className={className} strokeWidth={strokeWidth} />
    );
  }
  if (code <= 2) {
    return isDay ? (
      <CloudSun className={className} strokeWidth={strokeWidth} />
    ) : (
      <CloudMoon className={className} strokeWidth={strokeWidth} />
    );
  }
  if (code === 3) {
    return <Cloud className={className} strokeWidth={strokeWidth} />;
  }
  if (code === 45 || code === 48) {
    return <CloudFog className={className} strokeWidth={strokeWidth} />;
  }
  if (code >= 51 && code <= 57) {
    return <CloudDrizzle className={className} strokeWidth={strokeWidth} />;
  }
  if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) {
    return <CloudRain className={className} strokeWidth={strokeWidth} />;
  }
  if ((code >= 71 && code <= 77) || code === 85 || code === 86) {
    return <CloudSnow className={className} strokeWidth={strokeWidth} />;
  }
  if (code >= 95) {
    return <CloudLightning className={className} strokeWidth={strokeWidth} />;
  }
  return <CloudSun className={className} strokeWidth={strokeWidth} />;
};
