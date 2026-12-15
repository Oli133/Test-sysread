export interface SunResult {
  kind: 'normal' | 'always_up' | 'always_down';
  rise?: Date;
  set?: Date;
}

function toRad(d: number): number {
  return (d * Math.PI) / 180;
}
function toDeg(r: number): number {
  return (r * 180) / Math.PI;
}

function dayOfYear(d: Date): number {
  const start = new Date(d.getFullYear(), 0, 0);
  return Math.floor((d.getTime() - start.getTime()) / 86_400_000);
}

export function calculateSun(lat: number, lon: number, now: Date = new Date()): SunResult {
  const n = dayOfYear(now);
  const lngHour = lon / 15.0;

  const calc = (rising: boolean): Date | null => {
    const t = n + ((rising ? 6 : 18) - lngHour) / 24.0;
    const m = 0.9856 * t - 3.289;
    let l = m + 1.916 * Math.sin(toRad(m)) + 0.02 * Math.sin(toRad(2 * m)) + 282.634;
    l = ((l % 360) + 360) % 360;
    let ra = toDeg(Math.atan(0.91764 * Math.tan(toRad(l))));
    ra = ((ra % 360) + 360) % 360;
    const lQuad = Math.floor(l / 90) * 90;
    const raQuad = Math.floor(ra / 90) * 90;
    ra = (ra + (lQuad - raQuad)) / 15.0;
    const sinDec = 0.39782 * Math.sin(toRad(l));
    const cosDec = Math.cos(Math.asin(sinDec));
    const cosH = (Math.cos(toRad(90.833)) - sinDec * Math.sin(toRad(lat))) / (cosDec * Math.cos(toRad(lat)));
    if (cosH > 1 || cosH < -1) return null;
    const h = rising ? 360.0 - toDeg(Math.acos(cosH)) : toDeg(Math.acos(cosH));
    const hHours = h / 15.0;
    const localT = hHours + ra - 0.06571 * t - 6.622;
    const utcHours = (((localT - lngHour) % 24) + 24) % 24;
    const d = new Date(now);
    const hrs = Math.floor(utcHours);
    const mins = Math.floor((utcHours - hrs) * 60);
    d.setUTCHours(hrs, mins, 0, 0);
    return d;
  };

  const rise = calc(true);
  const set = calc(false);
  if (!rise || !set) {
    const declApprox = 23.44 * Math.sin(toRad(((360 / 365) * (n - 81))));
    return lat * declApprox >= 0 ? { kind: 'always_up' } : { kind: 'always_down' };
  }
  return { kind: 'normal', rise, set };
}

export function moonPhase(now: Date = new Date()): string {
  const knownNewMoon = Date.UTC(2000, 0, 6, 18, 14, 0);
  const synodicMs = 29.53058867 * 86_400_000;
  const age = (((now.getTime() - knownNewMoon) % synodicMs) + synodicMs) % synodicMs;
  const frac = age / synodicMs;
  const illum = Math.round(((1 - Math.cos(frac * 2 * Math.PI)) / 2) * 100);
  let name = 'new moon';
  if (frac < 0.0625 || frac >= 0.9375) name = 'new moon';
  else if (frac < 0.1875) name = 'waxing crescent';
  else if (frac < 0.3125) name = 'first quarter';
  else if (frac < 0.4375) name = 'waxing gibbous';
  else if (frac < 0.5625) name = 'full moon';
  else if (frac < 0.6875) name = 'waning gibbous';
  else if (frac < 0.8125) name = 'last quarter';
  else name = 'waning crescent';
  const day = (frac * 29.53).toFixed(1);
  return `${name} · ${illum}% · day ${day}`;
}
