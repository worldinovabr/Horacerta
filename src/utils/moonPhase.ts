export interface MoonPhaseInfo {
  /** Normalized lunar cycle position: 0 = New, 0.25 = First Quarter, 0.5 = Full, 0.75 = Last Quarter */
  phase: number;
  /** Illuminated fraction 0..1 */
  illumination: number;
  /** Integer percentage 0..100 */
  illuminationPct: number;
  /** Short Portuguese label matching compact widget layouts */
  label: string;
  /** True while waxing (New -> Full), false while waning (Full -> New) */
  isWaxing: boolean;
}

const SYNODIC_MONTH_DAYS = 29.53058867;
// Reference New Moon: 2000-01-06 18:14:00 UTC (JD 2451550.1)
const REF_NEW_MOON_MS = Date.UTC(2000, 0, 6, 18, 14, 0);
const MS_PER_DAY = 86_400_000;

export function getMoonPhase(date: Date = new Date()): MoonPhaseInfo {
  const daysSinceRef = (date.getTime() - REF_NEW_MOON_MS) / MS_PER_DAY;
  let phase = (daysSinceRef % SYNODIC_MONTH_DAYS) / SYNODIC_MONTH_DAYS;
  if (phase < 0) phase += 1;

  const illumination = (1 - Math.cos(phase * Math.PI * 2)) * 0.5;
  const illuminationPct = Math.round(illumination * 100);
  const isWaxing = phase < 0.5;

  let label: string;
  if (phase < 0.035 || phase >= 0.965) {
    label = 'Nova';
  } else if (phase < 0.215) {
    label = 'Crescente';
  } else if (phase < 0.285) {
    label = 'Q. Crescente';
  } else if (phase < 0.465) {
    label = 'Gibosa Cresc.';
  } else if (phase < 0.535) {
    label = 'Cheia';
  } else if (phase < 0.715) {
    label = 'Gibosa Ming.';
  } else if (phase < 0.785) {
    label = 'Q. Minguante';
  } else {
    label = 'Minguante';
  }

  return {
    phase,
    illumination,
    illuminationPct,
    label,
    isWaxing,
  };
}
