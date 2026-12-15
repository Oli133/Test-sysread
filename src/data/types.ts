export type EntryStyle = 'frosted' | 'highlight' | 'inverted' | 'bare';
export type HAlign = 'start' | 'center' | 'end';
export type VAlign = 'top' | 'center' | 'bottom';
export type TextCase = 'as_is' | 'lower' | 'upper';
export type LogLayout = 'classic' | 'feed';
export type LockMode = 'off' | 'snapshot' | 'image';
export type ContactAction = 'open' | 'call' | 'text';
export type ProcSort = 'cpu' | 'ram';

export type StyleElement = 'clock' | 'date' | 'menu' | 'log' | 'banner' | 'drawer';

export type GestureActionId =
  | 'drawer'
  | 'notifications'
  | 'quick_settings'
  | 'launcher_settings'
  | 'lock'
  | 'flashlight'
  | 'camera'
  | 'dialer'
  | 'alarms'
  | 'calendar';

export type Gesture =
  | { kind: 'none' }
  | { kind: 'action'; action: GestureActionId }
  | { kind: 'app'; appKey: string };

export interface TextSpec {
  font: string;
  size: number;
  bold: boolean;
  spacing: number;
  case: TextCase;
  color: string;
}

export interface CrtConfig {
  glow: number;
  scanlines: number;
  vignette: number;
  curvature: number;
  fringe: number;
  flicker: number;
  grain: number;
  menuToo: boolean;
}

export interface Theme {
  background: string;
  accent: string;
  backing: string;
  prefix: string;
  crt: CrtConfig;
  clock: TextSpec;
  date: TextSpec;
  menu: TextSpec;
  log: TextSpec;
  banner: TextSpec;
  drawer: TextSpec;
}

export interface Preset {
  name: string;
  theme: Theme;
}

export interface CustomFontInfo {
  id: string;
  name: string;
  dataUrl: string;
}

export interface UsageRecord {
  count: number;
  lastUsedMs: number;
}

export interface LauncherPrefs {
  pinned: string[];
  hidden: string[];
  renames: Record<string, string>;
  entryStyle: EntryStyle;
  hAlign: HAlign;
  vAlign: VAlign;
  showClock: boolean;
  showDate: boolean;
  showLog: boolean;
  oled: boolean;
  logLayout: LogLayout;
  feedNewestAtTop: boolean;
  showBanner: boolean;
  banner: string;
  bannerAlign: HAlign;
  logRows: string[];
  logIntervalSec: number;
  showStream: boolean;
  streamTimestamps: boolean;
  autoKeyboard: boolean;
  autoLaunch: boolean;
  sortByHistory: boolean;
  appShortcuts: boolean;
  webSearch: boolean;
  searchContacts: boolean;
  contactAction: ContactAction;
  hiddenContacts: string[];
  doubleTapLock: boolean;
  swipeLeft: Gesture;
  swipeRight: Gesture;
  lockMode: LockMode;
  snapshotPrivate: boolean;
}

export interface MonitorPrefs {
  intervalSec: number;
  screenTime: boolean;
  screenRows: number;
  traffic: boolean;
  trafficRows: number;
  notifTable: boolean;
  notifRows: number;
  shizuku: boolean;
  shizukuTip: boolean;
  procs: boolean;
  procSort: ProcSort;
  procRows: number;
  appsOnly: boolean;
  conns: boolean;
  wakelocks: boolean;
  evApps: boolean;
  evNotif: boolean;
  notifTitles: boolean;
  evSystem: boolean;
  dnsVpn: boolean;
}

export interface Android13AccessState {
  notifications: boolean;
  usageAccess: boolean;
  notifListener: boolean;
  location: boolean;
  nearbyWifi: boolean;
  bluetoothConnect: boolean;
  activityRecognition: boolean;
  phoneState: boolean;
  contacts: boolean;
  shizukuInstalled: boolean;
  shizukuRunning: boolean;
  shizukuGranted: boolean;
  lockAccessibility: boolean;
}

export interface AppEntry {
  key: string;
  packageName: string;
  label: string;
  category: string;
  isWork?: boolean;
  url?: string;
}

export interface ShortcutEntry {
  key: string;
  packageName: string;
  label: string;
  pinned: boolean;
  isWork?: boolean;
  actionUrl?: string;
}

export interface ContactEntry {
  id: string;
  lookupKey: string;
  name: string;
  number?: string;
  aliases: string[];
}

export interface StreamLine {
  id: string;
  time: number;
  text: string;
}

export interface FeedRow {
  key: string;
  text: string;
  time?: number;
}

export interface MonitorTable {
  id: string;
  title: string;
  header: string;
  rows: string[];
}

export interface LogFrame {
  banner: string[];
  pinned: string[];
  tables: MonitorTable[];
  stream: StreamLine[];
  feed: FeedRow[];
}
