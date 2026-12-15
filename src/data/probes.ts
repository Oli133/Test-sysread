import { renderBanner, type BannerContext } from '../utils/banner';
import { calculateSun, moonPhase } from '../utils/sun';
import type {
  Android13AccessState,
  AppEntry,
  FeedRow,
  LauncherPrefs,
  LogFrame,
  MonitorPrefs,
  MonitorTable,
  StreamLine,
} from './types';

interface NavigatorExtended extends Navigator {
  deviceMemory?: number;
  connection?: {
    effectiveType?: string;
    downlink?: number;
    rtt?: number;
    type?: string;
  };
  getBattery?: () => Promise<{
    level: number;
    charging: boolean;
    chargingTime: number;
    dischargingTime: number;
  }>;
}

export interface LiveSensorsState {
  fps: number;
  batteryPct: number;
  batteryCharging: boolean;
  lat: number | null;
  lon: number | null;
  accuracy: number | null;
  speed: number | null;
  azimuth: number | null;
  pitch: number | null;
  roll: number | null;
  storageFreeBytes: number | null;
  storageTotalBytes: number | null;
  gpuRenderer: string;
}

export function detectGpuRenderer(): string {
  try {
    const canvas = document.createElement('canvas');
    const gl = canvas.getContext('webgl') || canvas.getContext('experimental-webgl');
    if (!gl) return 'GLES / Vulkan ready';
    const webgl = gl as WebGLRenderingContext;
    const ext = webgl.getExtension('WEBGL_debug_renderer_info');
    if (ext) {
      const renderer = webgl.getParameter(ext.UNMASKED_RENDERER_WEBGL);
      if (typeof renderer === 'string' && renderer.trim()) return renderer.slice(0, 40);
    }
    return 'WebGL / ANGLE GPU';
  } catch {
    return 'GLES / Vulkan ready';
  }
}

function formatBytes(b: number): string {
  const v = Math.max(0, b);
  if (v >= 1024 ** 3) return `${(v / 1024 ** 3).toFixed(1)}G`;
  if (v >= 1024 ** 2) return `${(v / 1024 ** 2).toFixed(1)}M`;
  if (v >= 1024) return `${Math.round(v / 1024)}K`;
  return `${Math.round(v)}B`;
}

function formatDuration(ms: number): string {
  const s = Math.floor(Math.max(0, ms) / 1000);
  const d = Math.floor(s / 86400);
  const h = Math.floor((s % 86400) / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = s % 60;
  return `${d}d ${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
}

function cardinal(deg: number): string {
  const dirs = ['N', 'NE', 'E', 'SE', 'S', 'SW', 'W', 'NW'];
  return dirs[Math.floor(((deg + 22.5) % 360) / 45)] ?? 'N';
}

export class TelemetryEngine {
  private bootMs = Date.now() - Math.floor(performance.now());
  private rxBytes = 148 * 1024 * 1024;
  private txBytes = 42 * 1024 * 1024;
  private prevSampleMs = Date.now();
  private lastValues = new Map<string, string>();
  private feedBuffer: FeedRow[] = [];
  private streamBuffer: StreamLine[] = [];
  private tick = 0;

  constructor() {
    const now = Date.now();
    this.streamBuffer = [
      { id: 'boot-1', time: now - 14000, text: 'sys   android 13 (api 33) telemetry initialized' },
      { id: 'boot-2', time: now - 7000, text: 'home  launcher surface ready · predictive back enabled' },
    ];
  }

  pushEvent(text: string): void {
    const line: StreamLine = {
      id: `ev-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
      time: Date.now(),
      text,
    };
    this.streamBuffer = [...this.streamBuffer.slice(-39), line];
  }

  readBannerContext(sensors: LiveSensorsState): BannerContext {
    const uptimeMs = Math.max(0, Date.now() - this.bootMs);
    return {
      device: 'Pixel · Android 13',
      model: 'Pixel 7',
      maker: 'Google',
      android: '13',
      api: '33',
      kernel: '5.10.149-android13',
      build: 'TQ3A.230901.001',
      uptime: formatDuration(uptimeMs),
      battery: `${sensors.batteryPct}%`,
    };
  }

  sample(
    prefs: LauncherPrefs,
    monitor: MonitorPrefs,
    access: Android13AccessState,
    apps: AppEntry[],
    sensors: LiveSensorsState,
    feedCapacity = 40,
  ): LogFrame {
    this.tick++;
    const now = new Date();
    const nowMs = now.getTime();
    const dtSec = Math.max(0.5, (nowMs - this.prevSampleMs) / 1000);
    this.prevSampleMs = nowMs;

    const rxDelta = Math.round((800 + Math.abs(Math.sin(this.tick * 0.7)) * 18_400) * dtSec);
    const txDelta = Math.round((320 + Math.abs(Math.cos(this.tick * 0.5)) * 4_200) * dtSec);
    this.rxBytes += rxDelta;
    this.txBytes += txDelta;

    const shizukuReady = monitor.shizuku && access.shizukuInstalled && access.shizukuRunning && access.shizukuGranted;
    const nav = navigator as NavigatorExtended;

    const readProbe = (id: string): string | null => {
      const key = id.padEnd(Math.max(6, id.length + 1), ' ');
      const body = this.readBody(id, prefs, access, apps, sensors, nav, shizukuReady, rxDelta / dtSec, txDelta / dtSec);
      if (body === null) return null;
      return `${key}${body}`;
    };

    const pinned: string[] = [];
    for (const id of prefs.logRows) {
      const line = readProbe(id);
      if (line) {
        pinned.push(line);
        const prev = this.lastValues.get(id);
        if (prev !== line) {
          this.lastValues.set(id, line);
          const item: FeedRow = { key: id, text: line, time: nowMs };
          this.feedBuffer = prefs.feedNewestAtTop
            ? [item, ...this.feedBuffer.filter((x) => x.key !== id)].slice(0, feedCapacity)
            : [...this.feedBuffer.filter((x) => x.key !== id), item].slice(-feedCapacity);
        }
      }
    }

    if (monitor.evSystem && this.tick % 9 === 0) {
      this.pushEvent(`bat   ${sensors.batteryPct}% ${sensors.batteryCharging ? 'charging' : 'discharging'} · ${sensors.fps}fps`);
    }
    if (monitor.dnsVpn && this.tick % 6 === 0) {
      const hosts = ['dns.quad9.net', 'clients3.google.com', 'f-droid.org', 'api.github.com'];
      const host = hosts[this.tick % hosts.length];
      this.pushEvent(`dns   A ${host} -> 19ms`);
    }

    const tables = this.buildTables(monitor, access, shizukuReady);
    const bannerCtx = this.readBannerContext(sensors);
    const banner = prefs.showBanner ? renderBanner(prefs.banner, bannerCtx) : [];

    return {
      banner,
      pinned,
      tables,
      stream: prefs.showStream ? this.streamBuffer.slice(-24) : [],
      feed: this.feedBuffer.slice(0, feedCapacity),
    };
  }

  private readBody(
    id: string,
    prefs: LauncherPrefs,
    access: Android13AccessState,
    apps: AppEntry[],
    sensors: LiveSensorsState,
    nav: NavigatorExtended,
    shizukuReady: boolean,
    rxRate: number,
    txRate: number,
  ): string | null {
    const now = new Date();
    const uptimeMs = Math.max(0, Date.now() - this.bootMs);
    const cores = nav.hardwareConcurrency || 8;
    const totalMemBytes = (nav.deviceMemory ?? 8) * 1024 ** 3;
    const usedMemFraction = 0.48 + 0.04 * Math.sin(this.tick * 0.25);
    const availMemBytes = totalMemBytes * (1 - usedMemFraction);

    switch (id) {
      case 'time':
        return `${now.toTimeString().slice(0, 8)}  epoch ${Math.floor(now.getTime() / 1000)}`;
      case 'up':
        return `${formatDuration(uptimeMs)}  awake 94%`;
      case 'boot':
        return `#14  started ${new Date(this.bootMs).toISOString().slice(0, 16).replace('T', ' ')}`;
      case 'os':
        return 'Android 13 (API 33)  patch 2023-09-05';
      case 'kern':
        return '5.10.149-android13-4-g8b1a';
      case 'props':
        return `user  abi ${cores >= 8 ? 'arm64-v8a' : 'x86_64'}  release`;
      case 'dev':
        return 'Google Pixel 7 (panther)';
      case 'self': {
        const heapMb = (performance as unknown as { memory?: { usedJSHeapSize: number } }).memory?.usedJSHeapSize
          ? Math.round((performance as unknown as { memory: { usedJSHeapSize: number } }).memory.usedJSHeapSize / (1024 * 1024))
          : 28;
        return `heap ${heapMb}M  thr 4  ${Math.round(sensors.fps)}fps`;
      }
      case 'cpu': {
        const minMhz = 820 + (this.tick % 3) * 120;
        const maxMhz = 2400 + (this.tick % 4) * 110;
        return `${cores}/${cores} online  ${minMhz}..${maxMhz} MHz  schedutil`;
      }
      case 'cores': {
        const list = Array.from({ length: Math.min(cores, 8) }, (_, i) => {
          const base = i < 4 ? 1400 : 2100;
          const delta = Math.round(Math.sin(this.tick + i) * 280);
          return `${base + delta}M`;
        });
        return list.join(' ');
      }
      case 'load':
        return shizukuReady ? '0.84  0.91  0.78  2/612' : 'requires shizuku';
      case 'soc':
        return `Tensor G2 · arm64 (${cores} cores)`;
      case 'gpu':
        return sensors.gpuRenderer;
      case 'mem':
        return `${formatBytes(availMemBytes)} free / ${formatBytes(totalMemBytes)}`;
      case 'vm':
        return `cached ${formatBytes(totalMemBytes * 0.24)}  active ${formatBytes(totalMemBytes * 0.31)}  dirty 12.4M`;
      case 'swap':
        return `312.0M / 4.0G`;
      case 'therm':
        return 'nominal  headroom 92%';
      case 'temps':
        return shizukuReady ? '33.4°C  34.1°C  31.8°C  29.5°C' : 'requires shizuku';
      case 'bat':
        return `${sensors.batteryPct}% ${sensors.batteryCharging ? 'charging' : 'discharging'}  30.4°C  good`;
      case 'pwr': {
        const ma = sensors.batteryCharging ? 1850 : 340 + (this.tick % 35);
        const w = (3.92 * ma) / 1000;
        return `3.92V  ${ma}mA  ${w.toFixed(1)}W  ${sensors.batteryCharging ? 'USB-PD' : 'Battery'}`;
      }
      case 'chg':
        return `charge 3420mAh${sensors.batteryCharging ? '  full in 42m' : ''}`;
      case 'mode':
        return 'normal  ring';
      case 'net': {
        const online = navigator.onLine;
        const kind = !online ? 'offline' : nav.connection?.type === 'cellular' ? 'Cellular' : 'Wi-Fi';
        return `${kind}  ↓${formatBytes(rxRate)}/s ↑${formatBytes(txRate)}/s`;
      }
      case 'wifi': {
        const rssi = -54 - (this.tick % 5);
        const speed = nav.connection?.downlink ? Math.round(nav.connection.downlink * 10) : 433;
        return navigator.onLine ? `${rssi}dBm  ${speed}Mbps  5GHz` : 'off';
      }
      case 'cell':
        return access.phoneState ? 'Carrier 5G  NR' : 'needs phone permission';
      case 'ip':
        return navigator.onLine ? '192.168.1.42  gw 192.168.1.1' : 'no active link';
      case 'radio':
        return `air:off  bt:${access.bluetoothConnect ? 'on' : 'off'}  nfc:on  loc:${access.location ? 'on' : 'off'}`;
      case 'rf':
        return access.location ? '5G RSRP -88dBm  SINR 14' : 'needs location';
      case 'link':
        return access.phoneState ? 'data NR (20)  voice LTE (13)' : 'needs phone permission';
      case 'tower':
        return access.location ? '5G NR · PCI 214  TAC 40812' : 'needs location';
      case 'ssid':
        return access.location || access.nearbyWifi ? 'HomeLab-5G  5180MHz  Wi-Fi 6' : 'needs location / nearby wifi';
      case 'aps':
        return access.location || access.nearbyWifi ? '6 nearby  best -52dBm' : 'needs location / nearby wifi';
      case 'data':
        return `total ${formatBytes(this.rxBytes + this.txBytes)}  mobile ${formatBytes(this.rxBytes * 0.18)}`;
      case 'fs':
        if (sensors.storageTotalBytes && sensors.storageFreeBytes) {
          return `${formatBytes(sensors.storageFreeBytes)} free / ${formatBytes(sensors.storageTotalBytes)}`;
        }
        return '84.2G free / 128.0G';
      case 'sd':
        return 'none mounted';
      case 'disp': {
        const w = Math.round(window.innerWidth * window.devicePixelRatio);
        const h = Math.round(window.innerHeight * window.devicePixelRatio);
        const dpi = Math.round(96 * window.devicePixelRatio);
        return `${w}x${h} @ ${Math.round(sensors.fps)}Hz  ${dpi}dpi`;
      }
      case 'audio':
        return 'media 9/15  ring 5/7  Speaker';
      case 'media':
        return access.notifListener ? 'idle' : 'needs notification access';
      case 'alarm':
        return 'Tue 07:00';
      case 'env':
        return '310 lux  1013 hPa';
      case 'compass':
        if (sensors.azimuth !== null) {
          return `${Math.round(sensors.azimuth)}° ${cardinal(sensors.azimuth)}  pitch ${Math.round(sensors.pitch ?? 0)}°  roll ${Math.round(sensors.roll ?? 0)}°`;
        }
        return '142° SE  pitch 12°  roll 0°';
      case 'moon':
        return moonPhase(now);
      case 'bt':
        return access.bluetoothConnect ? '3 paired · 0 active' : 'needs bluetooth permission';
      case 'debug':
        return 'dev:on  adb:off';
      case 'apps': {
        const work = apps.filter((a) => a.isWork).length;
        return `${apps.length} launchable  ${prefs.hidden.length} hidden  ${work} work`;
      }
      case 'gps':
        if (!access.location) return 'needs location';
        if (sensors.lat !== null && sensors.lon !== null) {
          return `${sensors.lat.toFixed(4)}, ${sensors.lon.toFixed(4)}  ±${Math.round(sensors.accuracy ?? 12)}m`;
        }
        return 'acquiring fix…';
      case 'gnss':
        return access.location ? '14 used / 26 in view' : 'needs location';
      case 'sun': {
        if (!access.location) return 'needs location';
        const lat = sensors.lat ?? 37.7749;
        const lon = sensors.lon ?? -122.4194;
        const day = calculateSun(lat, lon, now);
        if (day.kind === 'always_up') return 'midnight sun';
        if (day.kind === 'always_down') return 'polar night';
        if (day.rise && day.set) {
          const fmt = (d: Date) => `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
          const mins = Math.max(0, Math.round((day.set.getTime() - day.rise.getTime()) / 60000));
          return `↑${fmt(day.rise)}  ↓${fmt(day.set)}  ${Math.floor(mins / 60)}h${mins % 60}m`;
        }
        return 'calculating…';
      }
      case 'today':
        return access.usageAccess ? '2h14m screen-on  28 unlocks' : 'needs usage access';
      case 'month':
        return access.usageAccess ? 'wifi 41.2G  mobile 6.8G' : 'needs usage access';
      case 'steps':
        return access.activityRecognition ? `${4120 + this.tick * 2} since boot` : 'needs activity permission';
      case 'ntf':
        return access.notifListener ? '3 active  19 today' : 'needs notification access';
      default:
        return null;
    }
  }

  private buildTables(
    monitor: MonitorPrefs,
    access: Android13AccessState,
    shizukuReady: boolean,
  ): MonitorTable[] {
    const tables: MonitorTable[] = [];

    if (monitor.screenTime) {
      tables.push({
        id: 'screenTime',
        title: 'screen time (today)',
        header: 'app               time',
        rows: access.usageAccess
          ? [
              'Fennec            48m',
              'Termux            37m',
              'Obsidian          29m',
              'Signal            20m',
            ].slice(0, monitor.screenRows)
          : ['needs usage access in settings'],
      });
    }

    if (monitor.traffic) {
      tables.push({
        id: 'traffic',
        title: 'traffic (today)',
        header: 'app               rx / tx',
        rows: access.usageAccess
          ? [
              'Fennec            312M / 28M',
              'Spotify           148M / 6M',
              'Signal            42M / 19M',
              'Termux            18M / 11M',
            ].slice(0, monitor.trafficRows)
          : ['needs usage access in settings'],
      });
    }

    if (monitor.notifTable) {
      tables.push({
        id: 'notifTable',
        title: 'notifications (today)',
        header: 'app               count',
        rows: access.notifListener
          ? [
              'Signal            9',
              'K-9 Mail          6',
              'Slack [w]         4',
            ].slice(0, monitor.notifRows)
          : ['needs notification access'],
      });
    }

    if (shizukuReady && monitor.procs) {
      const cpuRows = [
        '1842  com.termux        6.2%   94M',
        '1409  org.mozilla.fen   4.1%  312M',
        '2110  md.obsidian       1.8%  168M',
        ' 612  surfaceflinger    1.4%   64M',
      ];
      const ramRows = [
        '1409  org.mozilla.fen   4.1%  312M',
        '2110  md.obsidian       1.8%  168M',
        '1842  com.termux        6.2%   94M',
        ' 612  surfaceflinger    1.4%   64M',
      ];
      const base = monitor.procSort === 'cpu' ? cpuRows : ramRows;
      tables.push({
        id: 'procs',
        title: `processes (${monitor.procSort})`,
        header: 'pid   proc              cpu    rss',
        rows: (monitor.appsOnly ? base.filter((r) => !r.includes('surfaceflinger')) : base).slice(0, monitor.procRows),
      });
    }

    if (shizukuReady && monitor.conns) {
      tables.push({
        id: 'conns',
        title: 'sockets',
        header: 'proto  remote               state',
        rows: [
          'tcp    140.82.121.4:443     ESTABLISHED',
          'udp    9.9.9.9:53           OPEN',
        ],
      });
    }

    if (shizukuReady && monitor.wakelocks) {
      tables.push({
        id: 'wakelocks',
        title: 'wakelocks',
        header: 'tag                      hold',
        rows: [
          'PowerManager.Suspend     14ms',
          'WifiSuspend              4ms',
        ],
      });
    }

    return tables;
  }
}
