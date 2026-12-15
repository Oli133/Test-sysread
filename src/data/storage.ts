import { DEFAULT_BANNER } from '../utils/banner';
import { DEFAULT_THEME } from './themes';
import type {
  Android13AccessState,
  CustomFontInfo,
  LauncherPrefs,
  MonitorPrefs,
  Preset,
  Theme,
  UsageRecord,
} from './types';

export const LOG_INTERVALS = [1, 2, 5, 10, 30];
export const MONITOR_INTERVALS = [2, 5, 10, 30, 60];
export const MAX_MONITOR_ROWS = 12;

export const DEFAULT_PREFS: LauncherPrefs = {
  pinned: [
    'com.termux/.HomeActivity',
    'org.mozilla.fennec_fdroid/.App',
    'md.obsidian/.MainActivity',
    'com.android.camera2/.CameraActivity',
    'com.android.settings/.Settings',
  ],
  hidden: [],
  renames: {},
  entryStyle: 'frosted',
  hAlign: 'start',
  vAlign: 'center',
  showClock: true,
  showDate: true,
  showLog: true,
  oled: false,
  logLayout: 'classic',
  feedNewestAtTop: true,
  showBanner: true,
  banner: DEFAULT_BANNER,
  bannerAlign: 'start',
  logRows: ['os', 'cpu', 'mem', 'bat', 'net', 'wifi', 'disp', 'self', 'apps'],
  logIntervalSec: 2,
  showStream: true,
  streamTimestamps: true,
  autoKeyboard: true,
  autoLaunch: false,
  sortByHistory: true,
  appShortcuts: true,
  webSearch: true,
  searchContacts: true,
  contactAction: 'open',
  hiddenContacts: [],
  doubleTapLock: true,
  swipeLeft: { kind: 'action', action: 'camera' },
  swipeRight: { kind: 'action', action: 'dialer' },
  lockMode: 'snapshot',
  snapshotPrivate: true,
};

export const DEFAULT_MONITOR: MonitorPrefs = {
  intervalSec: 5,
  screenTime: true,
  screenRows: 4,
  traffic: true,
  trafficRows: 4,
  notifTable: false,
  notifRows: 4,
  shizuku: false,
  shizukuTip: false,
  procs: true,
  procSort: 'cpu',
  procRows: 4,
  appsOnly: false,
  conns: false,
  wakelocks: false,
  evApps: true,
  evNotif: true,
  notifTitles: false,
  evSystem: true,
  dnsVpn: false,
};

export const DEFAULT_ACCESS: Android13AccessState = {
  notifications: true,
  usageAccess: true,
  notifListener: true,
  location: false,
  nearbyWifi: true,
  bluetoothConnect: true,
  activityRecognition: true,
  phoneState: true,
  contacts: true,
  shizukuInstalled: true,
  shizukuRunning: true,
  shizukuGranted: false,
  lockAccessibility: false,
};

const KEYS = {
  prefs: 'sysreadout.prefs.v1',
  monitor: 'sysreadout.monitor.v1',
  theme: 'sysreadout.theme.v1',
  presets: 'sysreadout.presets.v1',
  history: 'sysreadout.history.v1',
  fonts: 'sysreadout.fonts.v1',
  wallpaper: 'sysreadout.wallpaper.v1',
  access: 'sysreadout.access.v1',
  safeMode: 'sysreadout.safemode.v1',
  crashReport: 'sysreadout.crashreport.v1',
};

function readJson<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    return { ...fallback, ...(JSON.parse(raw) as Partial<T>) };
  } catch {
    return fallback;
  }
}

function readRawJson<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function writeJson(key: string, value: unknown): void {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // Ignore storage quota issues cleanly
  }
}

export function loadPrefs(): LauncherPrefs {
  return readJson(KEYS.prefs, DEFAULT_PREFS);
}
export function savePrefs(p: LauncherPrefs): void {
  writeJson(KEYS.prefs, p);
}

export function loadMonitor(): MonitorPrefs {
  return readJson(KEYS.monitor, DEFAULT_MONITOR);
}
export function saveMonitor(m: MonitorPrefs): void {
  writeJson(KEYS.monitor, m);
}

export function loadTheme(): Theme {
  const saved = readRawJson<Partial<Theme> | null>(KEYS.theme, null);
  if (!saved) return DEFAULT_THEME;
  return {
    ...DEFAULT_THEME,
    ...saved,
    crt: { ...DEFAULT_THEME.crt, ...(saved.crt ?? {}) },
    clock: { ...DEFAULT_THEME.clock, ...(saved.clock ?? {}) },
    date: { ...DEFAULT_THEME.date, ...(saved.date ?? {}) },
    menu: { ...DEFAULT_THEME.menu, ...(saved.menu ?? {}) },
    log: { ...DEFAULT_THEME.log, ...(saved.log ?? {}) },
    banner: { ...DEFAULT_THEME.banner, ...(saved.banner ?? {}) },
    drawer: { ...DEFAULT_THEME.drawer, ...(saved.drawer ?? {}) },
  };
}
export function saveTheme(t: Theme): void {
  writeJson(KEYS.theme, t);
}

export function loadUserPresets(): Preset[] {
  return readRawJson<Preset[]>(KEYS.presets, []);
}
export function saveUserPresets(list: Preset[]): void {
  writeJson(KEYS.presets, list);
}

export function loadHistory(): Record<string, UsageRecord> {
  return readRawJson<Record<string, UsageRecord>>(KEYS.history, {});
}
export function saveHistory(h: Record<string, UsageRecord>): void {
  writeJson(KEYS.history, h);
}

export function loadCustomFonts(): CustomFontInfo[] {
  return readRawJson<CustomFontInfo[]>(KEYS.fonts, []);
}
export function saveCustomFonts(list: CustomFontInfo[]): void {
  writeJson(KEYS.fonts, list);
}

export function loadLockWallpaper(): string | null {
  try {
    return localStorage.getItem(KEYS.wallpaper);
  } catch {
    return null;
  }
}
export function saveLockWallpaper(dataUrl: string | null): void {
  try {
    if (dataUrl) localStorage.setItem(KEYS.wallpaper, dataUrl);
    else localStorage.removeItem(KEYS.wallpaper);
  } catch {
    // ignore
  }
}

export function loadAccessState(): Android13AccessState {
  return readJson(KEYS.access, DEFAULT_ACCESS);
}
export function saveAccessState(a: Android13AccessState): void {
  writeJson(KEYS.access, a);
}

export function loadSafeMode(): boolean {
  try {
    return localStorage.getItem(KEYS.safeMode) === '1';
  } catch {
    return false;
  }
}
export function saveSafeMode(active: boolean): void {
  try {
    if (active) localStorage.setItem(KEYS.safeMode, '1');
    else localStorage.removeItem(KEYS.safeMode);
  } catch {
    // ignore
  }
}

export function loadCrashReport(): string | null {
  try {
    return localStorage.getItem(KEYS.crashReport);
  } catch {
    return null;
  }
}
export function saveCrashReport(msg: string | null): void {
  try {
    if (msg) localStorage.setItem(KEYS.crashReport, msg);
    else localStorage.removeItem(KEYS.crashReport);
  } catch {
    // ignore
  }
}

const registeredFontIds = new Set<string>();
export function ensureFontFaceLoaded(font: CustomFontInfo): void {
  if (registeredFontIds.has(font.id) || typeof FontFace === 'undefined') return;
  registeredFontIds.add(font.id);
  try {
    const face = new FontFace(`custom-${font.id}`, `url(${font.dataUrl})`);
    face
      .load()
      .then((loaded) => {
        document.fonts.add(loaded);
      })
      .catch(() => {
        // Ignore malformed custom font
      });
  } catch {
    // Ignore unsupported font
  }
}

export interface BackupPayload {
  version: number;
  targetSdk: number;
  exportedAt: string;
  prefs: LauncherPrefs;
  monitor: MonitorPrefs;
  theme: Theme;
  userPresets: Preset[];
  history: Record<string, UsageRecord>;
  customFonts: CustomFontInfo[];
}

export function buildBackupJson(data: Omit<BackupPayload, 'version' | 'targetSdk' | 'exportedAt'>): string {
  const payload: BackupPayload = {
    version: 1,
    targetSdk: 33,
    exportedAt: new Date().toISOString(),
    ...data,
  };
  return JSON.stringify(payload, null, 2);
}

export function parseBackupJson(raw: string): BackupPayload {
  const obj = JSON.parse(raw) as Partial<BackupPayload>;
  if (!obj || typeof obj !== 'object' || !obj.prefs || !obj.theme) {
    throw new Error('Invalid SysReadout backup file');
  }
  return {
    version: obj.version ?? 1,
    targetSdk: obj.targetSdk ?? 33,
    exportedAt: obj.exportedAt ?? new Date().toISOString(),
    prefs: { ...DEFAULT_PREFS, ...obj.prefs },
    monitor: { ...DEFAULT_MONITOR, ...(obj.monitor ?? {}) },
    theme: {
      ...DEFAULT_THEME,
      ...obj.theme,
      crt: { ...DEFAULT_THEME.crt, ...(obj.theme.crt ?? {}) },
      clock: { ...DEFAULT_THEME.clock, ...(obj.theme.clock ?? {}) },
      date: { ...DEFAULT_THEME.date, ...(obj.theme.date ?? {}) },
      menu: { ...DEFAULT_THEME.menu, ...(obj.theme.menu ?? {}) },
      log: { ...DEFAULT_THEME.log, ...(obj.theme.log ?? {}) },
      banner: { ...DEFAULT_THEME.banner, ...(obj.theme.banner ?? {}) },
      drawer: { ...DEFAULT_THEME.drawer, ...(obj.theme.drawer ?? {}) },
    },
    userPresets: Array.isArray(obj.userPresets) ? obj.userPresets : [],
    history: obj.history && typeof obj.history === 'object' ? obj.history : {},
    customFonts: Array.isArray(obj.customFonts) ? obj.customFonts : [],
  };
}
