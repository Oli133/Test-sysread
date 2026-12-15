import type { LauncherPrefs, LogFrame } from '../data/types';

export interface BannerContext {
  device: string;
  model: string;
  maker: string;
  android: string;
  api: string;
  kernel: string;
  build: string;
  uptime: string;
  battery: string;
}

export const BANNER_VARIABLES = [
  'device',
  'model',
  'maker',
  'android',
  'api',
  'kernel',
  'build',
  'uptime',
  'battery',
  'date',
  'time',
] as const;

export const DEFAULT_BANNER = '{device} · Android {android} (API {api})\nup {uptime} · bat {battery}';

const PRIVATE_KEYS = new Set(['device', 'model', 'maker', 'build']);

export function renderBanner(template: string, ctx: BannerContext, safeOnly = false): string[] {
  const now = new Date();
  const pad = (n: number) => String(n).padStart(2, '0');
  const timeStr = `${pad(now.getHours())}:${pad(now.getMinutes())}`;
  const dateStr = now.toLocaleDateString(undefined, { weekday: 'short', month: 'short', day: 'numeric' });

  const map: Record<string, string> = {
    device: ctx.device,
    model: ctx.model,
    maker: ctx.maker,
    android: ctx.android,
    api: ctx.api,
    kernel: ctx.kernel,
    build: ctx.build,
    uptime: ctx.uptime,
    battery: ctx.battery,
    date: dateStr,
    time: timeStr,
  };

  return template
    .split('\n')
    .map((line) =>
      line.replace(/\{([a-zA-Z0-9_]+)\}/g, (_, k: string) => {
        if (safeOnly && PRIVATE_KEYS.has(k)) return '***';
        return map[k] ?? `{${k}}`;
      }),
    )
    .filter((l) => l.trim().length > 0);
}

const SAFE_SNAPSHOT_ROWS = new Set([
  'time',
  'moon',
  'self',
  'cpu',
  'cores',
  'load',
  'mem',
  'vm',
  'swap',
  'therm',
  'temps',
  'bat',
  'pwr',
  'fs',
  'sd',
  'disp',
  'compass',
]);

export function filterSnapshotFrame(
  full: LogFrame,
  prefs: LauncherPrefs,
  bannerCtx: BannerContext,
): LogFrame {
  if (!prefs.snapshotPrivate) return full;
  const pinned = full.pinned.filter((line) => {
    const key = line.trim().split(/\s+/)[0] ?? '';
    return SAFE_SNAPSHOT_ROWS.has(key);
  });
  const banner = prefs.showBanner ? renderBanner(prefs.banner, bannerCtx, true) : [];
  return {
    banner,
    pinned,
    tables: [],
    stream: [],
    feed: [],
  };
}
