import { useEffect, useState } from 'react';

interface BatteryManagerLike extends EventTarget {
  level: number;
  charging: boolean;
  addEventListener: (type: string, listener: EventListener) => void;
  removeEventListener: (type: string, listener: EventListener) => void;
}

export interface BatteryState {
  supported: boolean;
  level: number; // 0..100
  charging: boolean;
}

export function useBattery(fallbackLevel: number): BatteryState {
  const [state, setState] = useState<BatteryState>({
    supported: false,
    level: fallbackLevel,
    charging: false,
  });

  useEffect(() => {
    const nav = navigator as Navigator & {
      getBattery?: () => Promise<BatteryManagerLike>;
    };
    if (typeof nav.getBattery !== 'function') {
      return;
    }

    let battery: BatteryManagerLike | null = null;
    let cancelled = false;

    const update = () => {
      if (!battery || cancelled) return;
      setState({
        supported: true,
        level: Math.round(battery.level * 100),
        charging: battery.charging,
      });
    };

    nav
      .getBattery()
      .then((b) => {
        if (cancelled) return;
        battery = b;
        update();
        b.addEventListener('levelchange', update);
        b.addEventListener('chargingchange', update);
      })
      .catch(() => {
        // Browser blocked Battery Status API — keep fallback.
      });

    return () => {
      cancelled = true;
      if (battery) {
        battery.removeEventListener('levelchange', update);
        battery.removeEventListener('chargingchange', update);
      }
    };
  }, []);

  return state.supported ? state : { supported: false, level: fallbackLevel, charging: false };
}
