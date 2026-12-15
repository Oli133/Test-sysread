import type { AppEntry, ContactEntry, ShortcutEntry } from './types';

export type ProbeGroup = 'system' | 'cpu' | 'power' | 'network' | 'storage' | 'device' | 'activity';
export type AccessKind =
  | 'none'
  | 'usage'
  | 'shizuku'
  | 'notifications'
  | 'location'
  | 'phone'
  | 'bluetooth'
  | 'activity';

export interface ProbeInfo {
  id: string;
  group: ProbeGroup;
  summary: string;
  needs: AccessKind;
}

export const PROBE_GROUPS: { id: ProbeGroup; title: string }[] = [
  { id: 'system', title: 'system & runtime' },
  { id: 'cpu', title: 'cpu, memory & thermals' },
  { id: 'power', title: 'battery & power' },
  { id: 'network', title: 'network & radio' },
  { id: 'storage', title: 'storage' },
  { id: 'device', title: 'device, sensors & sky' },
  { id: 'activity', title: 'usage & activity' },
];

export const ACCESS_TAGS: Record<AccessKind, string> = {
  none: '',
  usage: 'usage access',
  shizuku: 'shizuku',
  notifications: 'notification access',
  location: 'location',
  phone: 'phone permission',
  bluetooth: 'bluetooth permission',
  activity: 'activity permission',
};

export const PROBE_CATALOG: ProbeInfo[] = [
  // system
  { id: 'time', group: 'system', summary: 'wall clock, timezone offset & epoch', needs: 'none' },
  { id: 'up', group: 'system', summary: 'uptime since boot & awake percentage', needs: 'none' },
  { id: 'boot', group: 'system', summary: 'boot counter & boot timestamp', needs: 'none' },
  { id: 'os', group: 'system', summary: 'Android 13 API 33 release & security patch', needs: 'none' },
  { id: 'kern', group: 'system', summary: 'Linux kernel version string', needs: 'none' },
  { id: 'props', group: 'system', summary: 'build type, primary ABI & debug state', needs: 'none' },
  { id: 'dev', group: 'system', summary: 'device manufacturer, model & codename', needs: 'none' },
  { id: 'self', group: 'system', summary: 'launcher heap, active threads & frame rate', needs: 'none' },

  // cpu, memory & thermals
  { id: 'cpu', group: 'cpu', summary: 'online cores, min..max clock & governor', needs: 'none' },
  { id: 'cores', group: 'cpu', summary: 'per-core current MHz frequency', needs: 'none' },
  { id: 'load', group: 'cpu', summary: '/proc/loadavg 1m 5m 15m runqueue', needs: 'shizuku' },
  { id: 'soc', group: 'cpu', summary: 'SoC model & CPU architecture', needs: 'none' },
  { id: 'gpu', group: 'cpu', summary: 'graphics board & WebGL / Vulkan renderer', needs: 'none' },
  { id: 'mem', group: 'cpu', summary: 'available RAM / total RAM', needs: 'none' },
  { id: 'vm', group: 'cpu', summary: 'kernel cached, active & dirty pages', needs: 'none' },
  { id: 'swap', group: 'cpu', summary: 'zram / swap used vs total', needs: 'none' },
  { id: 'therm', group: 'cpu', summary: 'Android PowerManager thermal headroom', needs: 'none' },
  { id: 'temps', group: 'cpu', summary: 'hardware thermal_zone temperatures', needs: 'shizuku' },

  // battery & power
  { id: 'bat', group: 'power', summary: 'battery %, charging state, temp & health', needs: 'none' },
  { id: 'pwr', group: 'power', summary: 'voltage, current draw, wattage & source', needs: 'none' },
  { id: 'chg', group: 'power', summary: 'charge counter mAh & time to full', needs: 'none' },
  { id: 'mode', group: 'power', summary: 'battery saver, doze, DND & ringer mode', needs: 'none' },

  // network & radio
  { id: 'net', group: 'network', summary: 'active transport, VPN & live Rx/Tx rate', needs: 'none' },
  { id: 'wifi', group: 'network', summary: 'Wi-Fi RSSI dBm, link speed & band', needs: 'none' },
  { id: 'cell', group: 'network', summary: 'carrier name & 5G/LTE data generation', needs: 'phone' },
  { id: 'ip', group: 'network', summary: 'local IPv4/IPv6 & default gateway', needs: 'none' },
  { id: 'radio', group: 'network', summary: 'airplane, Bluetooth, NFC & location toggles', needs: 'none' },
  { id: 'rf', group: 'network', summary: 'serving cellular RSRP / RSRQ / SINR', needs: 'location' },
  { id: 'link', group: 'network', summary: 'cellular data & voice radio types', needs: 'phone' },
  { id: 'tower', group: 'network', summary: 'serving LTE PCI / TAC or 5G NR cell', needs: 'location' },
  { id: 'ssid', group: 'network', summary: 'connected Wi-Fi SSID & Wi-Fi standard', needs: 'location' },
  { id: 'aps', group: 'network', summary: 'nearby Wi-Fi AP count & strongest RSSI', needs: 'location' },
  { id: 'data', group: 'network', summary: 'total & mobile traffic since boot', needs: 'none' },

  // storage
  { id: 'fs', group: 'storage', summary: 'internal /data free & total space', needs: 'none' },
  { id: 'sd', group: 'storage', summary: 'external SD / removable volume space', needs: 'none' },

  // device, sensors & sky
  { id: 'disp', group: 'device', summary: 'display resolution, refresh rate, DPI & brightness', needs: 'none' },
  { id: 'audio', group: 'device', summary: 'media/ring volumes & active output route', needs: 'none' },
  { id: 'media', group: 'device', summary: 'active media session track', needs: 'notifications' },
  { id: 'alarm', group: 'device', summary: 'next scheduled alarm clock', needs: 'none' },
  { id: 'env', group: 'device', summary: 'ambient light lux & barometric pressure hPa', needs: 'none' },
  { id: 'compass', group: 'device', summary: 'azimuth heading, pitch & roll', needs: 'none' },
  { id: 'moon', group: 'device', summary: 'lunar phase, illumination & age in days', needs: 'none' },
  { id: 'bt', group: 'device', summary: 'paired & active Bluetooth devices', needs: 'bluetooth' },
  { id: 'debug', group: 'device', summary: 'developer options & ADB enabled flags', needs: 'none' },
  { id: 'apps', group: 'device', summary: 'launchable, hidden & Android 13 work profile apps', needs: 'none' },
  { id: 'gps', group: 'device', summary: 'latitude, longitude, accuracy & speed', needs: 'location' },
  { id: 'gnss', group: 'device', summary: 'GNSS satellites used / in view', needs: 'location' },
  { id: 'sun', group: 'device', summary: 'sunrise, sunset & daylight length', needs: 'location' },

  // usage & activity
  { id: 'today', group: 'activity', summary: 'today screen-on time & unlock count', needs: 'usage' },
  { id: 'month', group: 'activity', summary: 'monthly Wi-Fi & mobile data usage', needs: 'usage' },
  { id: 'steps', group: 'activity', summary: 'step counter since boot', needs: 'activity' },
  { id: 'ntf', group: 'activity', summary: 'active & today notification counts', needs: 'notifications' },
];

export const PROBE_BY_ID: Record<string, ProbeInfo> = Object.fromEntries(
  PROBE_CATALOG.map((p) => [p.id, p]),
);

export const DEFAULT_APPS: AppEntry[] = [
  { key: 'com.termux/.HomeActivity', packageName: 'com.termux', label: 'Termux', category: 'dev', url: 'https://termux.dev' },
  { key: 'org.mozilla.fennec_fdroid/.App', packageName: 'org.mozilla.fennec_fdroid', label: 'Fennec', category: 'web', url: 'https://f-droid.org' },
  { key: 'com.android.camera2/.CameraActivity', packageName: 'com.android.camera2', label: 'Camera', category: 'media' },
  { key: 'com.google.android.dialer/.DialtactsActivity', packageName: 'com.google.android.dialer', label: 'Phone', category: 'comm' },
  { key: 'com.android.mms/.ui.ConversationList', packageName: 'com.android.mms', label: 'Messages', category: 'comm' },
  { key: 'org.fdroid.fdroid/.views.main.MainActivity', packageName: 'org.fdroid.fdroid', label: 'F-Droid', category: 'system', url: 'https://f-droid.org' },
  { key: 'com.fsck.k9/.activity.Accounts', packageName: 'com.fsck.k9', label: 'K-9 Mail', category: 'comm' },
  { key: 'org.thoughtcrime.securesms/.RoutingActivity', packageName: 'org.thoughtcrime.securesms', label: 'Signal', category: 'comm' },
  { key: 'net.osmand.plus/.activities.MapActivity', packageName: 'net.osmand.plus', label: 'OsmAnd~', category: 'maps' },
  { key: 'com.android.deskclock/.DeskClock', packageName: 'com.android.deskclock', label: 'Clock', category: 'utility' },
  { key: 'com.simplemobiletools.calendar.pro/.MainActivity', packageName: 'com.simplemobiletools.calendar.pro', label: 'Calendar', category: 'utility' },
  { key: 'com.android.settings/.Settings', packageName: 'com.android.settings', label: 'Settings', category: 'system' },
  { key: 'md.obsidian/.MainActivity', packageName: 'md.obsidian', label: 'Obsidian', category: 'notes' },
  { key: 'com.spotify.music/.MainActivity', packageName: 'com.spotify.music', label: 'Spotify', category: 'media' },
  { key: 'org.videolan.vlc/.StartActivity', packageName: 'org.videolan.vlc', label: 'VLC', category: 'media' },
  { key: 'com.github.android/.HomeActivity', packageName: 'com.github.android', label: 'GitHub', category: 'dev' },
  { key: 'moe.shizuku.privileged.api/.MainActivity', packageName: 'moe.shizuku.privileged.api', label: 'Shizuku', category: 'system', url: 'https://shizuku.rikka.app' },
  { key: 'com.wireguard.android/.activity.MainActivity', packageName: 'com.wireguard.android', label: 'WireGuard', category: 'net' },
  { key: 'com.slack/.MainActivity', packageName: 'com.slack', label: 'Slack', category: 'work', isWork: true },
  { key: 'com.google.android.gm/.WorkMail', packageName: 'com.google.android.gm', label: 'Work Mail', category: 'work', isWork: true },
];

export const DEFAULT_SHORTCUTS: ShortcutEntry[] = [
  { key: 'sc:termux_ssh', packageName: 'com.termux', label: 'SSH Workstation', pinned: true },
  { key: 'sc:wireguard_home', packageName: 'com.wireguard.android', label: 'Toggle Home VPN', pinned: true },
  { key: 'sc:obsidian_daily', packageName: 'md.obsidian', label: 'Daily Note', pinned: true },
  { key: 'sc:settings_wifi', packageName: 'com.android.settings', label: 'Wi-Fi Settings', pinned: false },
  { key: 'sc:settings_apps', packageName: 'com.android.settings', label: 'Android 13 App Info', pinned: false },
];

export const DEFAULT_CONTACTS: ContactEntry[] = [
  { id: 'c1', lookupKey: 'lk_ada', name: 'Ada Lovelace', number: '+1 555 0142', aliases: ['ada', 'ops'] },
  { id: 'c2', lookupKey: 'lk_linus', name: 'Linus Torvalds', number: '+1 555 0199', aliases: ['kernel', 'git'] },
  { id: 'c3', lookupKey: 'lk_grace', name: 'Grace Hopper', number: '+1 555 0174', aliases: ['cobol', 'debug'] },
  { id: 'c4', lookupKey: 'lk_ken', name: 'Ken Thompson', number: '+1 555 0131', aliases: ['unix', 'plan9'] },
];
