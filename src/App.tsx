import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Drawer } from './components/Drawer';
import { HomeScreen } from './components/HomeScreen';
import { LockScreen } from './components/LockScreen';
import { LogBackdrop } from './components/LogBackdrop';
import { SettingsModal } from './components/SettingsModal';
import { CrtLayer } from './components/CrtLayer';
import { DEFAULT_APPS, DEFAULT_CONTACTS, DEFAULT_SHORTCUTS } from './data/catalog';
import { detectGpuRenderer, TelemetryEngine, type LiveSensorsState } from './data/probes';
import {
  buildBackupJson,
  ensureFontFaceLoaded,
  loadAccessState,
  loadCrashReport,
  loadCustomFonts,
  loadHistory,
  loadLockWallpaper,
  loadMonitor,
  loadPrefs,
  loadSafeMode,
  loadTheme,
  loadUserPresets,
  parseBackupJson,
  saveAccessState,
  saveCrashReport,
  saveCustomFonts,
  saveHistory,
  saveLockWallpaper,
  saveMonitor,
  savePrefs,
  saveSafeMode,
  saveTheme,
  saveUserPresets,
} from './data/storage';
import { DEFAULT_THEME, withOled, withSpec } from './data/themes';
import type {
  Android13AccessState,
  AppEntry,
  ContactAction,
  ContactEntry,
  CustomFontInfo,
  Gesture,
  LauncherPrefs,
  LogFrame,
  MonitorPrefs,
  Preset,
  ShortcutEntry,
  StyleElement,
  Theme,
  UsageRecord,
} from './data/types';

export const App: React.FC = () => {
  const [prefs, setPrefs] = useState<LauncherPrefs>(() => loadPrefs());
  const [monitor, setMonitor] = useState<MonitorPrefs>(() => loadMonitor());
  const [access, setAccess] = useState<Android13AccessState>(() => loadAccessState());
  const [savedTheme, setSavedTheme] = useState<Theme>(() => loadTheme());
  const [userPresets, setUserPresets] = useState<Preset[]>(() => loadUserPresets());
  const [history, setHistory] = useState<Record<string, UsageRecord>>(() => loadHistory());
  const [customFonts, setCustomFonts] = useState<CustomFontInfo[]>(() => {
    const loaded = loadCustomFonts();
    loaded.forEach(ensureFontFaceLoaded);
    return loaded;
  });
  const [wallpaperDataUrl, setWallpaperDataUrl] = useState<string | null>(() => loadLockWallpaper());
  const [safeMode, setSafeMode] = useState<boolean>(() => loadSafeMode());
  const [crashReport, setCrashReport] = useState<string | null>(() => loadCrashReport());

  const [screen, setScreen] = useState<'home' | 'drawer' | 'settings'>('home');
  const [locked, setLocked] = useState(false);
  const [torchOn, setTorchOn] = useState(false);
  const [toastMsg, setToastMsg] = useState<string | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const engineRef = useRef<TelemetryEngine | null>(null);
  if (!engineRef.current) engineRef.current = new TelemetryEngine();

  const [sensors, setSensors] = useState<LiveSensorsState>(() => ({
    fps: 60,
    batteryPct: 86,
    batteryCharging: false,
    lat: 37.7749,
    lon: -122.4194,
    accuracy: 12,
    speed: 0,
    azimuth: null,
    pitch: null,
    roll: null,
    storageFreeBytes: null,
    storageTotalBytes: null,
    gpuRenderer: detectGpuRenderer(),
  }));

  const [frame, setFrame] = useState<LogFrame>(() =>
    engineRef.current!.sample(prefs, monitor, access, DEFAULT_APPS, sensors),
  );

  const toast = useCallback((msg: string) => {
    setToastMsg(msg);
    if (toastTimerRef.current !== null) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setToastMsg(null), 2600);
  }, []);

  const effectiveTheme = useMemo(
    () => withOled(safeMode ? DEFAULT_THEME : savedTheme, prefs.oled),
    [safeMode, savedTheme, prefs.oled],
  );

  // Live FPS counter + browser Battery / Storage / Orientation / Geolocation hooks
  useEffect(() => {
    let frames = 0;
    let lastTime = performance.now();
    let rafId = 0;
    const onRaf = (now: number) => {
      frames++;
      const dt = now - lastTime;
      if (dt >= 1000) {
        const currentFps = Math.round((frames * 1000) / dt);
        frames = 0;
        lastTime = now;
        setSensors((s) => (s.fps === currentFps ? s : { ...s, fps: currentFps }));
      }
      rafId = requestAnimationFrame(onRaf);
    };
    rafId = requestAnimationFrame(onRaf);

    const nav = navigator as Navigator & {
      getBattery?: () => Promise<{
        level: number;
        charging: boolean;
        addEventListener: (ev: string, fn: () => void) => void;
        removeEventListener: (ev: string, fn: () => void) => void;
      }>;
    };

    let batteryObj: Awaited<ReturnType<NonNullable<typeof nav.getBattery>>> | null = null;
    const updateBat = () => {
      if (!batteryObj) return;
      setSensors((s) => ({
        ...s,
        batteryPct: Math.round(batteryObj!.level * 100),
        batteryCharging: batteryObj!.charging,
      }));
    };
    nav.getBattery?.().then((b) => {
      batteryObj = b;
      updateBat();
      b.addEventListener('levelchange', updateBat);
      b.addEventListener('chargingchange', updateBat);
    }).catch(() => {});

    navigator.storage?.estimate?.().then((est) => {
      if (est.quota && est.usage !== undefined) {
        setSensors((s) => ({
          ...s,
          storageTotalBytes: est.quota ?? null,
          storageFreeBytes: Math.max(0, (est.quota ?? 0) - (est.usage ?? 0)),
        }));
      }
    }).catch(() => {});

    const onOrient = (ev: DeviceOrientationEvent) => {
      if (ev.alpha !== null) {
        setSensors((s) => ({
          ...s,
          azimuth: (360 - ev.alpha!) % 360,
          pitch: ev.beta,
          roll: ev.gamma,
        }));
      }
    };
    window.addEventListener('deviceorientation', onOrient);

    return () => {
      cancelAnimationFrame(rafId);
      window.removeEventListener('deviceorientation', onOrient);
      if (batteryObj) {
        batteryObj.removeEventListener('levelchange', updateBat);
        batteryObj.removeEventListener('chargingchange', updateBat);
      }
    };
  }, []);

  // Telemetry sampling loop
  useEffect(() => {
    if (safeMode || !prefs.showLog) return;
    const sample = () => {
      setFrame(engineRef.current!.sample(prefs, monitor, access, DEFAULT_APPS, sensors));
    };
    sample();
    const id = window.setInterval(sample, Math.max(1, prefs.logIntervalSec) * 1000);
    return () => window.clearInterval(id);
  }, [safeMode, prefs, monitor, access, sensors]);

  const updatePrefs = useCallback((fn: (p: LauncherPrefs) => LauncherPrefs) => {
    setPrefs((prev) => {
      const next = fn(prev);
      savePrefs(next);
      return next;
    });
  }, []);

  const updateMonitor = useCallback((fn: (m: MonitorPrefs) => MonitorPrefs) => {
    setMonitor((prev) => {
      const next = fn(prev);
      saveMonitor(next);
      return next;
    });
  }, []);

  const updateAccess = useCallback((fn: (a: Android13AccessState) => Android13AccessState) => {
    setAccess((prev) => {
      const next = fn(prev);
      saveAccessState(next);
      return next;
    });
  }, []);

  const updateTheme = useCallback((fn: (t: Theme) => Theme) => {
    setSavedTheme((prev) => {
      const next = fn(prev);
      saveTheme(next);
      return next;
    });
  }, []);

  const appLabel = useCallback((app: AppEntry) => prefs.renames[app.key] || app.label, [prefs.renames]);

  const bumpHistory = useCallback(
    (histKey: string) => {
      if (!prefs.sortByHistory) return;
      setHistory((prev) => {
        const cur = prev[histKey];
        const next: Record<string, UsageRecord> = {
          ...prev,
          [histKey]: { count: (cur?.count ?? 0) + 1, lastUsedMs: Date.now() },
        };
        saveHistory(next);
        return next;
      });
    },
    [prefs.sortByHistory],
  );

  const launchApp = useCallback(
    (app: AppEntry) => {
      bumpHistory(`app:${app.key}`);
      if (monitor.evApps) {
        engineRef.current?.pushEvent(`open  ${appLabel(app)} (${app.packageName})`);
      }
      setScreen('home');
      toast(`launched ${appLabel(app)}`);
    },
    [bumpHistory, monitor.evApps, appLabel, toast],
  );

  const launchShortcut = useCallback(
    (sc: ShortcutEntry) => {
      bumpHistory(`sc:${sc.key}`);
      if (monitor.evApps) {
        engineRef.current?.pushEvent(`sc    ${sc.label}`);
      }
      setScreen('home');
      toast(`launched ${sc.label}`);
    },
    [bumpHistory, monitor.evApps, toast],
  );

  const openContact = useCallback(
    (c: ContactEntry, action: ContactAction) => {
      engineRef.current?.pushEvent(`call  ${action} ${c.name}`);
      setScreen('home');
      toast(`${action}: ${c.name}${c.number ? ` (${c.number})` : ''}`);
    },
    [toast],
  );

  const triggerLock = useCallback(() => {
    if (prefs.lockMode === 'off') {
      toast('enable snapshot or image lock mode in settings');
      return;
    }
    setLocked(true);
  }, [prefs.lockMode, toast]);

  const performGesture = useCallback(
    (g: Gesture) => {
      if (g.kind === 'none') return;
      if (g.kind === 'app') {
        const target = DEFAULT_APPS.find((a) => a.key === g.appKey);
        if (target) launchApp(target);
        else toast('app not installed');
        return;
      }
      switch (g.action) {
        case 'drawer':
          setScreen('drawer');
          break;
        case 'notifications':
          engineRef.current?.pushEvent('sys   notification shade opened');
          toast('notifications: 3 active');
          break;
        case 'quick_settings':
          engineRef.current?.pushEvent('sys   quick settings opened');
          toast('quick settings');
          break;
        case 'launcher_settings':
          setScreen('settings');
          break;
        case 'lock':
          triggerLock();
          break;
        case 'flashlight':
          setTorchOn((t) => {
            const next = !t;
            toast(next ? 'flashlight on' : 'flashlight off');
            return next;
          });
          break;
        case 'camera':
          launchApp(DEFAULT_APPS.find((a) => a.packageName === 'com.android.camera2') ?? DEFAULT_APPS[2]);
          break;
        case 'dialer':
          launchApp(DEFAULT_APPS.find((a) => a.packageName === 'com.google.android.dialer') ?? DEFAULT_APPS[3]);
          break;
        case 'alarms':
          launchApp(DEFAULT_APPS.find((a) => a.packageName === 'com.android.deskclock') ?? DEFAULT_APPS[9]);
          break;
        case 'calendar':
          launchApp(DEFAULT_APPS.find((a) => a.packageName === 'com.simplemobiletools.calendar.pro') ?? DEFAULT_APPS[10]);
          break;
      }
    },
    [launchApp, toast, triggerLock],
  );

  const movePinned = useCallback(
    (key: string, delta: number) => {
      updatePrefs((p) => {
        const list = [...p.pinned];
        const idx = list.indexOf(key);
        const to = idx + delta;
        if (idx < 0 || to < 0 || to >= list.length) return p;
        list.splice(idx, 1);
        list.splice(to, 0, key);
        return { ...p, pinned: list };
      });
    },
    [updatePrefs],
  );

  const bannerCtx = useMemo(
    () => engineRef.current!.readBannerContext(sensors),
    [sensors],
  );

  const handleExportBackup = () => {
    const json = buildBackupJson({
      prefs,
      monitor,
      theme: savedTheme,
      userPresets,
      history,
      customFonts,
    });
    const blob = new Blob([json], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'sysreadout-backup.json';
    a.click();
    URL.revokeObjectURL(url);
    toast('backup exported');
  };

  const handleRestoreBackup = (raw: string) => {
    try {
      const parsed = parseBackupJson(raw);
      parsed.customFonts.forEach(ensureFontFaceLoaded);
      setCustomFonts(parsed.customFonts);
      saveCustomFonts(parsed.customFonts);
      setPrefs(parsed.prefs);
      savePrefs(parsed.prefs);
      setMonitor(parsed.monitor);
      saveMonitor(parsed.monitor);
      setSavedTheme(parsed.theme);
      saveTheme(parsed.theme);
      setUserPresets(parsed.userPresets);
      saveUserPresets(parsed.userPresets);
      setHistory(parsed.history);
      saveHistory(parsed.history);
      toast('backup restored');
    } catch {
      toast('invalid backup json');
    }
  };

  const handleImportFont = (file: File, element: StyleElement) => {
    if (file.size > 8 * 1024 * 1024) {
      toast('font exceeds 8MB limit');
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result !== 'string') return;
      const id = `cf_${Date.now().toString(36)}`;
      const name = file.name.replace(/\.(ttf|otf)$/i, '');
      const info: CustomFontInfo = { id, name, dataUrl: reader.result };
      ensureFontFaceLoaded(info);
      setCustomFonts((prev) => {
        const next = [...prev, info];
        saveCustomFonts(next);
        return next;
      });
      updateTheme((t) => withSpec(t, element, { ...t[element], font: id }));
      toast(`imported ${name}`);
    };
    reader.readAsDataURL(file);
  };

  const renderHomeAndLog = () => (
    <>
      {prefs.showLog && (
        <LogBackdrop
          prefs={prefs}
          theme={effectiveTheme}
          customFonts={customFonts}
          frame={frame}
          safeMode={safeMode}
        />
      )}
      <HomeScreen
        prefs={prefs}
        theme={effectiveTheme}
        customFonts={customFonts}
        apps={DEFAULT_APPS}
        safeMode={safeMode}
        torchOn={torchOn}
        appLabel={appLabel}
        onLaunchApp={launchApp}
        onMovePinned={movePinned}
        onUnpin={(k) => updatePrefs((p) => ({ ...p, pinned: p.pinned.filter((x) => x !== k) }))}
        onRename={(k, lbl) =>
          updatePrefs((p) => {
            const next = { ...p.renames };
            if (!lbl.trim()) delete next[k];
            else next[k] = lbl.trim();
            return { ...p, renames: next };
          })
        }
        onOpenDrawer={() => setScreen('drawer')}
        onSwipeDown={() => performGesture({ kind: 'action', action: 'notifications' })}
        onSwipeLeft={() => performGesture(prefs.swipeLeft)}
        onSwipeRight={() => performGesture(prefs.swipeRight)}
        onLock={triggerLock}
        onOpenSettings={() => setScreen('settings')}
        onLeaveSafeMode={() => {
          saveSafeMode(false);
          setSafeMode(false);
          toast('resumed normal mode');
        }}
      />
    </>
  );

  return (
    <div
      className="relative w-screen h-screen overflow-hidden"
      style={{ backgroundColor: effectiveTheme.background }}
    >
      {effectiveTheme.crt.menuToo ? (
        <CrtLayer crt={effectiveTheme.crt}>{renderHomeAndLog()}</CrtLayer>
      ) : (
        <>
          <div className="absolute inset-0">
            <CrtLayer crt={effectiveTheme.crt}>
              {prefs.showLog && (
                <LogBackdrop
                  prefs={prefs}
                  theme={effectiveTheme}
                  customFonts={customFonts}
                  frame={frame}
                  safeMode={safeMode}
                />
              )}
            </CrtLayer>
          </div>
          <HomeScreen
            prefs={prefs}
            theme={effectiveTheme}
            customFonts={customFonts}
            apps={DEFAULT_APPS}
            safeMode={safeMode}
            torchOn={torchOn}
            appLabel={appLabel}
            onLaunchApp={launchApp}
            onMovePinned={movePinned}
            onUnpin={(k) => updatePrefs((p) => ({ ...p, pinned: p.pinned.filter((x) => x !== k) }))}
            onRename={(k, lbl) =>
              updatePrefs((p) => {
                const next = { ...p.renames };
                if (!lbl.trim()) delete next[k];
                else next[k] = lbl.trim();
                return { ...p, renames: next };
              })
            }
            onOpenDrawer={() => setScreen('drawer')}
            onSwipeDown={() => performGesture({ kind: 'action', action: 'notifications' })}
            onSwipeLeft={() => performGesture(prefs.swipeLeft)}
            onSwipeRight={() => performGesture(prefs.swipeRight)}
            onLock={triggerLock}
            onOpenSettings={() => setScreen('settings')}
            onLeaveSafeMode={() => {
              saveSafeMode(false);
              setSafeMode(false);
              toast('resumed normal mode');
            }}
          />
        </>
      )}

      {screen === 'drawer' && (
        <Drawer
          prefs={prefs}
          theme={effectiveTheme}
          customFonts={customFonts}
          apps={DEFAULT_APPS}
          shortcuts={DEFAULT_SHORTCUTS}
          contacts={DEFAULT_CONTACTS}
          history={history}
          appLabel={appLabel}
          onLaunchApp={launchApp}
          onLaunchShortcut={launchShortcut}
          onOpenContact={openContact}
          onPinApp={(k) => {
            updatePrefs((p) => (p.pinned.includes(k) ? p : { ...p, pinned: [...p.pinned, k] }));
            toast('pinned to home');
          }}
          onUnpinApp={(k) => updatePrefs((p) => ({ ...p, pinned: p.pinned.filter((x) => x !== k) }))}
          onRenameApp={(k, lbl) =>
            updatePrefs((p) => {
              const next = { ...p.renames };
              if (!lbl.trim()) delete next[k];
              else next[k] = lbl.trim();
              return { ...p, renames: next };
            })
          }
          onHideApp={(k) =>
            updatePrefs((p) => ({
              ...p,
              hidden: [...p.hidden, k],
              pinned: p.pinned.filter((x) => x !== k),
            }))
          }
          onHideContact={(lk) =>
            updatePrefs((p) => ({ ...p, hiddenContacts: [...p.hiddenContacts, lk] }))
          }
          onWebSearch={(q) => {
            engineRef.current?.pushEvent(`web   search "${q}"`);
            setScreen('home');
            toast(`web search queued: "${q}"`);
          }}
          onClose={() => setScreen('home')}
        />
      )}

      {screen === 'settings' && (
        <SettingsModal
          prefs={prefs}
          monitor={monitor}
          access={access}
          theme={savedTheme}
          userPresets={userPresets}
          customFonts={customFonts}
          apps={DEFAULT_APPS}
          contacts={DEFAULT_CONTACTS}
          safeMode={safeMode}
          crashReport={crashReport}
          wallpaperDataUrl={wallpaperDataUrl}
          appLabel={appLabel}
          onUpdatePrefs={updatePrefs}
          onUpdateMonitor={updateMonitor}
          onUpdateAccess={updateAccess}
          onUpdateTheme={updateTheme}
          onSavePreset={(name) => {
            const clean = name.trim();
            if (!clean) return;
            setUserPresets((prev) => {
              const next = [...prev.filter((p) => p.name !== clean), { name: clean, theme: savedTheme }];
              saveUserPresets(next);
              return next;
            });
            toast(`preset "${clean}" saved`);
          }}
          onDeletePreset={(name) => {
            setUserPresets((prev) => {
              const next = prev.filter((p) => p.name !== name);
              saveUserPresets(next);
              return next;
            });
            toast('preset deleted');
          }}
          onImportFont={handleImportFont}
          onDeleteFont={(id) => {
            setCustomFonts((prev) => {
              const next = prev.filter((f) => f.id !== id);
              saveCustomFonts(next);
              return next;
            });
            toast('font deleted');
          }}
          onSetWallpaper={(dataUrl) => {
            setWallpaperDataUrl(dataUrl);
            saveLockWallpaper(dataUrl);
            toast(dataUrl ? 'lock image saved' : 'lock image cleared');
          }}
          onClearHistory={() => {
            setHistory({});
            saveHistory({});
            toast('launch history cleared');
          }}
          onExportBackup={handleExportBackup}
          onRestoreBackup={handleRestoreBackup}
          onLeaveSafeMode={() => {
            saveSafeMode(false);
            setSafeMode(false);
            toast('resumed normal mode');
          }}
          onTriggerTestCrash={() => {
            const report = `${new Date().toISOString()} · SimulatedCrash: SafeMode recovery triggered`;
            saveCrashReport(report);
            setCrashReport(report);
            saveSafeMode(true);
            setSafeMode(true);
            setScreen('home');
            toast('safe mode active');
          }}
          onPreviewLock={() => {
            setScreen('home');
            setLocked(true);
          }}
          onClose={() => setScreen('home')}
        />
      )}

      {locked && (
        <LockScreen
          prefs={prefs}
          theme={effectiveTheme}
          customFonts={customFonts}
          frame={frame}
          bannerCtx={bannerCtx}
          wallpaperDataUrl={wallpaperDataUrl}
          onUnlock={() => setLocked(false)}
        />
      )}

      {toastMsg && (
        <div className="fixed bottom-16 left-1/2 -translate-x-1/2 z-50 px-4 py-2 rounded bg-[#0C120F] border border-[#3DDC84]/50 text-[#E8ECE9] font-mono text-xs shadow-lg">
          {toastMsg}
        </div>
      )}
    </div>
  );
};

export default App;
