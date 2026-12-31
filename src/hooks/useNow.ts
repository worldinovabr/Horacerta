import { useEffect, useState } from 'react';

export function useNow(): Date {
  const [now, setNow] = useState(() => new Date());

  useEffect(() => {
    let timeoutId: number | undefined;

    const scheduleNext = () => {
      const current = new Date();
      setNow(current);
      // Sync cleanly to the next full second so React re-renders only 1x/sec instead of 10x/sec
      const msUntilNextSecond = 1000 - current.getMilliseconds() + 8;
      timeoutId = window.setTimeout(scheduleNext, msUntilNextSecond);
    };

    const initialMs = 1000 - new Date().getMilliseconds() + 8;
    timeoutId = window.setTimeout(scheduleNext, initialMs);

    return () => {
      if (timeoutId !== undefined) window.clearTimeout(timeoutId);
    };
  }, []);

  return now;
}
