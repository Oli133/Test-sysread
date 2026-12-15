import React, { useEffect, useState } from 'react';
import {
  ACCESS_TAGS,
  PROBE_BY_ID,
  PROBE_CATALOG,
  PROBE_GROUPS,
  type AccessKind,
} from '../data/catalog';
import { LOG_INTERVALS, MAX_MONITOR_ROWS, MONITOR_INTERVALS } from '../data/storage';
import {
  BUILT_IN_PRESETS,
  BUNDLED_FONTS,
  CRT_OFF,
  fontDisplayName,
  isCrtOff,
  isValidHexColor,
  PREFIX_CHOICES,
  specFor,
  withSpec,
} from '../data/themes';
import type {
  Android13AccessState,
  AppEntry,
  ContactAction,
  ContactEntry,
  CustomFontInfo,
  EntryStyle,
  Gesture,
  GestureActionId,
  HAlign,
  LauncherPrefs,
  LockMode,
  LogLayout,
  MonitorPrefs,
  Preset,
  ProcSort,
  StyleElement,
  TextCase,
  Theme,
  VAlign,
} from '../data/types';
import { BANNER_VARIABLES, DEFAULT_BANNER } from '../utils/banner';

export type SettingsRoute =
  | { page: 'root' }
  | { page: 'log' }
  | { page: 'appearance' }
  | { page: 'element'; element: StyleElement }
  | { page: 'crt' }
  | { page: 'shizuku' }
  | { page: 'about' };

interface SettingsModalProps {
  prefs: LauncherPrefs;
  monitor: MonitorPrefs;
  access: Android13AccessState;
  theme: Theme;
  userPresets: Preset[];
  customFonts: CustomFontInfo[];
  apps: AppEntry[];
  contacts: ContactEntry[];
  safeMode: boolean;
  crashReport: string | null;
  wallpaperDataUrl: string | null;
  appLabel: (app: AppEntry) => string;
  onUpdatePrefs: (fn: (p: LauncherPrefs) => LauncherPrefs) => void;
  onUpdateMonitor: (fn: (m: MonitorPrefs) => MonitorPrefs) => void;
  onUpdateAccess: (fn: (a: Android13AccessState) => Android13AccessState) => void;
  onUpdateTheme: (fn: (t: Theme) => Theme) => void;
  onSavePreset: (name: string) => void;
  onDeletePreset: (name: string) => void;
  onImportFont: (file: File, element: StyleElement) => void;
  onDeleteFont: (id: string) => void;
  onSetWallpaper: (dataUrl: string | null) => void;
  onClearHistory: () => void;
  onExportBackup: () => void;
  onRestoreBackup: (raw: string) => void;
  onLeaveSafeMode: () => void;
  onTriggerTestCrash: () => void;
  onPreviewLock: () => void;
  onClose: () => void;
}

const SWATCHES = [
  '#1AFF80', '#33FF33', '#3DDC84', '#12B85C', '#B4FF39', '#00F0FF',
  '#FFB000', '#FFCC00', '#FF5555', '#FF3EA5', '#7A5CFF', '#5C9DFF',
  '#FFFFFF', '#E8ECE9', '#E8F0FF', '#8A938D', '#4A4A4A', '#1E1E1E',
  '#000000', '#050807', '#020E05', '#0E0800', '#0A0C10', '#0B0221',
];

const GESTURE_ACTIONS: { id: GestureActionId; label: string }[] = [
  { id: 'drawer', label: 'open app drawer' },
  { id: 'notifications', label: 'expand notifications' },
  { id: 'quick_settings', label: 'quick settings' },
  { id: 'launcher_settings', label: 'launcher settings' },
  { id: 'lock', label: 'lock screen' },
  { id: 'flashlight', label: 'toggle flashlight' },
  { id: 'camera', label: 'open camera' },
  { id: 'dialer', label: 'open phone' },
  { id: 'alarms', label: 'open alarms' },
  { id: 'calendar', label: 'open calendar' },
];

const Section: React.FC<{ title: string }> = ({ title }) => (
  <h3 className="text-sm font-semibold text-[#3DDC84] mt-6 mb-1.5 pt-2">{title}</h3>
);

const Note: React.FC<{ text: string }> = ({ text }) => (
  <p className="text-xs text-[#8A938D] leading-relaxed mb-2">{text}</p>
);

const RowButton: React.FC<{
  label: string;
  value: string;
  onClick: () => void;
}> = ({ label, value, onClick }) => (
  <button
    type="button"
    onClick={onClick}
    className="w-full flex items-center justify-between gap-4 py-2.5 px-1 text-left rounded hover:bg-white/5 transition-colors min-h-[42px]"
  >
    <span className="text-sm text-[#E8ECE9] truncate">{label}</span>
    <span className="text-sm text-[#3DDC84] whitespace-nowrap shrink-0">{value}</span>
  </button>
);

const ToggleRow: React.FC<{ label: string; value: boolean; onChange: (v: boolean) => void }> = ({
  label,
  value,
  onChange,
}) => <RowButton label={label} value={value ? '[x]' : '[ ]'} onClick={() => onChange(!value)} />;

function CycleRow<T>({
  label,
  value,
  options,
  format = (x) => String(x).replace(/_/g, ' '),
  onChange,
}: {
  label: string;
  value: T;
  options: readonly T[];
  format?: (v: T) => string;
  onChange: (next: T) => void;
}) {
  return (
    <RowButton
      label={label}
      value={format(value)}
      onClick={() => {
        const idx = options.indexOf(value);
        onChange(options[(idx + 1) % options.length]);
      }}
    />
  );
}

const StepperRow: React.FC<{
  label: string;
  value: string;
  onMinus: () => void;
  onPlus: () => void;
}> = ({ label, value, onMinus, onPlus }) => (
  <div className="flex items-center justify-between gap-3 py-2 px-1 min-h-[42px]">
    <span className="text-sm text-[#E8ECE9] truncate flex-1">{label}</span>
    <span className="text-sm text-[#3DDC84] whitespace-nowrap">{value}</span>
    <button
      type="button"
      onClick={onMinus}
      className="px-2.5 py-1.5 text-sm text-[#E8ECE9] hover:bg-white/10 rounded"
    >
      [−]
    </button>
    <button
      type="button"
      onClick={onPlus}
      className="px-2.5 py-1.5 text-sm text-[#E8ECE9] hover:bg-white/10 rounded"
    >
      [+]
    </button>
  </div>
);

const SliderRow: React.FC<{
  label: string;
  value: number;
  min?: number;
  max?: number;
  step?: number;
  format?: (v: number) => string;
  onChange: (v: number) => void;
}> = ({ label, value, min = 0, max = 1, step = 0.01, format = (v) => `${Math.round(v * 100)}%`, onChange }) => (
  <div className="py-2 px-1">
    <div className="flex items-center justify-between text-sm mb-1">
      <span className="text-[#E8ECE9]">{label}</span>
      <span className="text-[#3DDC84]">{format(value)}</span>
    </div>
    <input
      type="range"
      min={min}
      max={max}
      step={step}
      value={value}
      onChange={(e) => onChange(parseFloat(e.target.value))}
      className="w-full accent-[#3DDC84] cursor-pointer"
    />
  </div>
);

export const SettingsModal: React.FC<SettingsModalProps> = ({
  prefs,
  monitor,
  access,
  theme,
  userPresets,
  customFonts,
  apps,
  contacts,
  safeMode,
  crashReport,
  wallpaperDataUrl,
  appLabel,
  onUpdatePrefs,
  onUpdateMonitor,
  onUpdateAccess,
  onUpdateTheme,
  onSavePreset,
  onDeletePreset,
  onImportFont,
  onDeleteFont,
  onSetWallpaper,
  onClearHistory,
  onExportBackup,
  onRestoreBackup,
  onLeaveSafeMode,
  onTriggerTestCrash,
  onPreviewLock,
  onClose,
}) => {
  const [stack, setStack] = useState<SettingsRoute[]>([{ page: 'root' }]);
  const [colorEdit, setColorEdit] = useState<{ title: string; initial: string; onSave: (hex: string) => void } | null>(null);
  const [colorDraft, setColorDraft] = useState('');
  const [pickingGestureSide, setPickingGestureSide] = useState<'left' | 'right' | null>(null);
  const [editingBanner, setEditingBanner] = useState(false);
  const [bannerDraft, setBannerDraft] = useState(prefs.banner);
  const [savingPreset, setSavingPreset] = useState(false);
  const [presetName, setPresetName] = useState('');
  const [licenseView, setLicenseView] = useState<{ title: string; text: string } | null>(null);

  const current = stack[stack.length - 1] ?? { page: 'root' };
  const push = (r: SettingsRoute) => setStack((s) => [...s, r]);
  const pop = () => {
    if (stack.length > 1) setStack((s) => s.slice(0, -1));
    else onClose();
  };

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        if (colorEdit) setColorEdit(null);
        else if (pickingGestureSide) setPickingGestureSide(null);
        else if (editingBanner) setEditingBanner(false);
        else if (savingPreset) setSavingPreset(false);
        else if (licenseView) setLicenseView(null);
        else pop();
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  });

  const breadcrumbs: string[] = [];
  if (current.page === 'log') breadcrumbs.push('log');
  else if (current.page === 'appearance') breadcrumbs.push('appearance');
  else if (current.page === 'crt') breadcrumbs.push('appearance', 'crt');
  else if (current.page === 'element') breadcrumbs.push('appearance', current.element);
  else if (current.page === 'shizuku') breadcrumbs.push('log', 'shizuku & android 13');
  else if (current.page === 'about') breadcrumbs.push('about');

  const appByKey = new Map(apps.map((a) => [a.key, a]));
  const contactByKey = new Map(contacts.map((c) => [c.lookupKey, c]));

  const gestureSummary = (g: Gesture): string => {
    if (g.kind === 'none') return 'nothing';
    if (g.kind === 'app') return appByKey.get(g.appKey) ? appLabel(appByKey.get(g.appKey)!) : '(missing)';
    return GESTURE_ACTIONS.find((a) => a.id === g.action)?.label ?? g.action;
  };

  const hasAccess = (kind: AccessKind): boolean => {
    switch (kind) {
      case 'none':
        return true;
      case 'usage':
        return access.usageAccess;
      case 'shizuku':
        return monitor.shizuku && access.shizukuInstalled && access.shizukuRunning && access.shizukuGranted;
      case 'notifications':
        return access.notifListener;
      case 'location':
        return access.location;
      case 'phone':
        return access.phoneState;
      case 'bluetooth':
        return access.bluetoothConnect;
      case 'activity':
        return access.activityRecognition;
    }
  };

  const toggleLogRow = (id: string) =>
    onUpdatePrefs((p) => ({
      ...p,
      logRows: p.logRows.includes(id) ? p.logRows.filter((x) => x !== id) : [...p.logRows, id],
    }));

  const moveLogRow = (id: string, delta: number) =>
    onUpdatePrefs((p) => {
      const next = [...p.logRows];
      const idx = next.indexOf(id);
      const to = idx + delta;
      if (idx < 0 || to < 0 || to >= next.length) return p;
      next.splice(idx, 1);
      next.splice(to, 0, id);
      return { ...p, logRows: next };
    });

  const openColorDialog = (title: string, initial: string, onSave: (hex: string) => void) => {
    setColorDraft(initial);
    setColorEdit({ title, initial, onSave });
  };

  const loadLicense = async (name: string, file: string) => {
    try {
      const res = await fetch(`/licenses/${file}`);
      const text = res.ok ? await res.text() : 'License file unavailable.';
      setLicenseView({ title: name, text });
    } catch {
      setLicenseView({ title: name, text: 'Could not load license text.' });
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-[#050807] text-[#E8ECE9] font-mono flex flex-col">
      <div className="max-w-3xl w-full mx-auto flex flex-col h-full px-5 py-5 min-h-0">
        <div className="flex items-start justify-between gap-4 pb-3 border-b border-[#8A938D]/25">
          <button type="button" onClick={pop} className="text-left flex-1 min-w-0">
            <div className="text-base sm:text-lg text-[#3DDC84] truncate">
              sysreadout --config{breadcrumbs.map((b) => ` › ${b}`).join('')}
            </div>
            <div className="text-xs text-[#8A938D] mt-0.5">
              {stack.length > 1 ? 'click here or press Esc to go up' : 'click here or press Esc to return home'}
            </div>
          </button>
          <button
            type="button"
            onClick={onClose}
            className="px-3 py-2 text-xs text-[#8A938D] hover:text-[#E8ECE9] hover:bg-white/5 rounded whitespace-nowrap"
          >
            [home]
          </button>
        </div>

        <div className="flex-1 overflow-y-auto sys-scrollbar pb-10">
          {current.page === 'root' && (
            <>
              {safeMode && (
                <>
                  <Section title="safe mode" />
                  <Note text="live backdrop and custom theme are paused after startup crashes." />
                  <RowButton label="resume normal mode" value="resume" onClick={onLeaveSafeMode} />
                </>
              )}

              <Section title="screens" />
              <ToggleRow label="show clock" value={prefs.showClock} onChange={(v) => onUpdatePrefs((p) => ({ ...p, showClock: v }))} />
              <ToggleRow label="show date" value={prefs.showDate} onChange={(v) => onUpdatePrefs((p) => ({ ...p, showDate: v }))} />
              <ToggleRow label="show live log" value={prefs.showLog} onChange={(v) => onUpdatePrefs((p) => ({ ...p, showLog: v }))} />
              <RowButton label="log (banner, rows, sampling)" value={`${prefs.logRows.length} rows ›`} onClick={() => push({ page: 'log' })} />
              <RowButton label="appearance (presets, crt, fonts)" value="›" onClick={() => push({ page: 'appearance' })} />

              <Section title="home" />
              <CycleRow<EntryStyle>
                label="entry style"
                value={prefs.entryStyle}
                options={['frosted', 'highlight', 'inverted', 'bare']}
                onChange={(v) => onUpdatePrefs((p) => ({ ...p, entryStyle: v }))}
              />
              <CycleRow<HAlign>
                label="horizontal alignment"
                value={prefs.hAlign}
                options={['start', 'center', 'end']}
                onChange={(v) => onUpdatePrefs((p) => ({ ...p, hAlign: v }))}
              />
              <CycleRow<VAlign>
                label="vertical alignment"
                value={prefs.vAlign}
                options={['top', 'center', 'bottom']}
                onChange={(v) => onUpdatePrefs((p) => ({ ...p, vAlign: v }))}
              />

              <Section title="lock screen" />
              <CycleRow<LockMode>
                label="mode"
                value={prefs.lockMode}
                options={['off', 'snapshot', 'image']}
                onChange={(v) => onUpdatePrefs((p) => ({ ...p, lockMode: v }))}
              />
              {prefs.lockMode === 'snapshot' && (
                <ToggleRow
                  label="snapshot hides private info"
                  value={prefs.snapshotPrivate}
                  onChange={(v) => onUpdatePrefs((p) => ({ ...p, snapshotPrivate: v }))}
                />
              )}
              {prefs.lockMode === 'image' && (
                <div className="py-2 px-1 flex items-center justify-between gap-3">
                  <label className="text-sm text-[#E8ECE9] cursor-pointer hover:text-[#3DDC84]">
                    {wallpaperDataUrl ? 'change wallpaper image ›' : 'pick wallpaper image ›'}
                    <input
                      type="file"
                      accept="image/*"
                      className="hidden"
                      onChange={(e) => {
                        const file = e.target.files?.[0];
                        if (!file) return;
                        const reader = new FileReader();
                        reader.onload = () => {
                          if (typeof reader.result === 'string') onSetWallpaper(reader.result);
                        };
                        reader.readAsDataURL(file);
                      }}
                    />
                  </label>
                  {wallpaperDataUrl && (
                    <button
                      type="button"
                      onClick={() => onSetWallpaper(null)}
                      className="text-xs text-rose-400 hover:underline"
                    >
                      clear
                    </button>
                  )}
                </div>
              )}
              {prefs.lockMode !== 'off' && (
                <RowButton label="preview lock screen" value="open ›" onClick={onPreviewLock} />
              )}

              <Section title="drawer" />
              <ToggleRow label="open keyboard automatically" value={prefs.autoKeyboard} onChange={(v) => onUpdatePrefs((p) => ({ ...p, autoKeyboard: v }))} />
              <ToggleRow label="open single match" value={prefs.autoLaunch} onChange={(v) => onUpdatePrefs((p) => ({ ...p, autoLaunch: v }))} />
              <ToggleRow label="frequent apps first" value={prefs.sortByHistory} onChange={(v) => onUpdatePrefs((p) => ({ ...p, sortByHistory: v }))} />
              <ToggleRow label="app shortcuts" value={prefs.appShortcuts} onChange={(v) => onUpdatePrefs((p) => ({ ...p, appShortcuts: v }))} />
              <ToggleRow label="search the web" value={prefs.webSearch} onChange={(v) => onUpdatePrefs((p) => ({ ...p, webSearch: v }))} />
              <ToggleRow label="search contacts" value={prefs.searchContacts} onChange={(v) => onUpdatePrefs((p) => ({ ...p, searchContacts: v }))} />
              {prefs.searchContacts && (
                <>
                  <CycleRow<ContactAction>
                    label="tapping a contact"
                    value={prefs.contactAction}
                    options={['open', 'call', 'text']}
                    onChange={(v) => onUpdatePrefs((p) => ({ ...p, contactAction: v }))}
                  />
                  {prefs.hiddenContacts.map((lk) => (
                    <RowButton
                      key={lk}
                      label={`hidden: ${contactByKey.get(lk)?.name ?? lk}`}
                      value="unhide"
                      onClick={() =>
                        onUpdatePrefs((p) => ({ ...p, hiddenContacts: p.hiddenContacts.filter((x) => x !== lk) }))
                      }
                    />
                  ))}
                </>
              )}
              <RowButton label="clear launch history" value="reset" onClick={onClearHistory} />

              <Section title="gestures" />
              <ToggleRow label="double-tap to lock" value={prefs.doubleTapLock} onChange={(v) => onUpdatePrefs((p) => ({ ...p, doubleTapLock: v }))} />
              <RowButton label="swipe left" value={`${gestureSummary(prefs.swipeLeft)} ›`} onClick={() => setPickingGestureSide('left')} />
              <RowButton label="swipe right" value={`${gestureSummary(prefs.swipeRight)} ›`} onClick={() => setPickingGestureSide('right')} />

              {prefs.hidden.length > 0 && (
                <>
                  <Section title="hidden apps" />
                  {prefs.hidden.map((k) => (
                    <RowButton
                      key={k}
                      label={appByKey.get(k) ? appLabel(appByKey.get(k)!) : k}
                      value="unhide"
                      onClick={() => onUpdatePrefs((p) => ({ ...p, hidden: p.hidden.filter((x) => x !== k) }))}
                    />
                  ))}
                </>
              )}

              <Section title="backup" />
              <RowButton label="export backup (.json)" value="save" onClick={onExportBackup} />
              <label className="w-full flex items-center justify-between gap-4 py-2.5 px-1 rounded hover:bg-white/5 cursor-pointer min-h-[42px]">
                <span className="text-sm text-[#E8ECE9]">restore backup (.json)</span>
                <span className="text-sm text-[#3DDC84]">load</span>
                <input
                  type="file"
                  accept="application/json,.json"
                  className="hidden"
                  onChange={(e) => {
                    const file = e.target.files?.[0];
                    if (!file) return;
                    file.text().then(onRestoreBackup);
                  }}
                />
              </label>

              <Section title="about" />
              <RowButton label="sysreadout, android 13 & licenses" value="›" onClick={() => push({ page: 'about' })} />
            </>
          )}

          {current.page === 'log' && (
            <>
              <Section title="banner" />
              <ToggleRow label="show banner" value={prefs.showBanner} onChange={(v) => onUpdatePrefs((p) => ({ ...p, showBanner: v }))} />
              {prefs.showBanner && (
                <>
                  <RowButton
                    label="edit banner text"
                    value="edit ›"
                    onClick={() => {
                      setBannerDraft(prefs.banner);
                      setEditingBanner(true);
                    }}
                  />
                  <CycleRow<HAlign>
                    label="banner alignment"
                    value={prefs.bannerAlign}
                    options={['start', 'center', 'end']}
                    onChange={(v) => onUpdatePrefs((p) => ({ ...p, bannerAlign: v }))}
                  />
                </>
              )}

              <Section title="layout" />
              <CycleRow<LogLayout>
                label="log layout"
                value={prefs.logLayout}
                options={['classic', 'feed']}
                onChange={(v) => onUpdatePrefs((p) => ({ ...p, logLayout: v }))}
              />
              {prefs.logLayout === 'feed' && (
                <CycleRow<boolean>
                  label="new rows appear at"
                  value={prefs.feedNewestAtTop}
                  options={[true, false]}
                  format={(v) => (v ? 'top' : 'bottom')}
                  onChange={(v) => onUpdatePrefs((p) => ({ ...p, feedNewestAtTop: v }))}
                />
              )}

              <Section title="pinned rows · shown" />
              <Note text="tap to turn off · ↑ / ↓ reorders" />
              {prefs.logRows.length === 0 ? (
                <Note text="nothing shown — pick from below" />
              ) : (
                prefs.logRows.map((id, idx) => {
                  const p = PROBE_BY_ID[id];
                  if (!p) return null;
                  return (
                    <div key={id} className="flex items-center gap-2 py-1.5 px-1">
                      <button
                        type="button"
                        onClick={() => toggleLogRow(id)}
                        className="flex-1 text-left min-w-0 hover:bg-white/5 rounded p-1"
                      >
                        <div className="text-sm text-[#E8ECE9]">[x] {p.id}</div>
                        <div className="text-xs text-[#8A938D] truncate pl-7">{p.summary}</div>
                      </button>
                      <button
                        type="button"
                        disabled={idx === 0}
                        onClick={() => moveLogRow(id, -1)}
                        className="px-2.5 py-1.5 text-sm text-[#3DDC84] disabled:opacity-25 hover:bg-white/10 rounded"
                      >
                        ↑
                      </button>
                      <button
                        type="button"
                        disabled={idx === prefs.logRows.length - 1}
                        onClick={() => moveLogRow(id, 1)}
                        className="px-2.5 py-1.5 text-sm text-[#3DDC84] disabled:opacity-25 hover:bg-white/10 rounded"
                      >
                        ↓
                      </button>
                    </div>
                  );
                })
              )}

              <Section title="pinned rows · available (52 probes)" />
              {PROBE_GROUPS.map((grp) => {
                const items = PROBE_CATALOG.filter((p) => p.group === grp.id && !prefs.logRows.includes(p.id));
                if (items.length === 0) return null;
                return (
                  <div key={grp.id} className="mt-2">
                    <div className="text-xs text-[#8A938D] mb-1">— {grp.title}</div>
                    {items.map((p) => {
                      const ok = hasAccess(p.needs);
                      return (
                        <button
                          key={p.id}
                          type="button"
                          onClick={() => {
                            if (ok) toggleLogRow(p.id);
                            else push({ page: 'shizuku' });
                          }}
                          className="w-full text-left py-1.5 px-1 rounded hover:bg-white/5"
                        >
                          <div className="flex items-center gap-2 text-sm">
                            <span className="text-[#8A938D]">[ ]</span>
                            <span className="text-[#E8ECE9]">{p.id}</span>
                            {p.needs !== 'none' && (
                              <span className={`text-xs ${ok ? 'text-[#3DDC84]' : 'text-[#8A938D]'}`}>
                                · {ACCESS_TAGS[p.needs]}
                                {!ok ? ' (needs access)' : ''}
                              </span>
                            )}
                          </div>
                          <div className="text-xs text-[#8A938D] pl-7">{p.summary}</div>
                        </button>
                      );
                    })}
                  </div>
                );
              })}

              <Section title="sampling" />
              <CycleRow<number>
                label="refresh interval"
                value={prefs.logIntervalSec}
                options={LOG_INTERVALS}
                format={(v) => `${v}s`}
                onChange={(v) => onUpdatePrefs((p) => ({ ...p, logIntervalSec: v }))}
              />

              <Section title="system monitor & android 13 access" />
              <RowButton
                label="shizuku & android 13 permissions"
                value={monitor.shizuku && access.shizukuGranted ? 'ready ›' : 'configure ›'}
                onClick={() => push({ page: 'shizuku' })}
              />
              <CycleRow<number>
                label="monitor refresh"
                value={monitor.intervalSec}
                options={MONITOR_INTERVALS}
                format={(v) => `${v}s`}
                onChange={(v) => onUpdateMonitor((m) => ({ ...m, intervalSec: v }))}
              />

              <Section title="monitor tables" />
              <ToggleRow label="screen time" value={monitor.screenTime} onChange={(v) => onUpdateMonitor((m) => ({ ...m, screenTime: v }))} />
              {monitor.screenTime && (
                <StepperRow
                  label="screen time rows"
                  value={String(monitor.screenRows)}
                  onMinus={() => onUpdateMonitor((m) => ({ ...m, screenRows: Math.max(1, m.screenRows - 1) }))}
                  onPlus={() => onUpdateMonitor((m) => ({ ...m, screenRows: Math.min(MAX_MONITOR_ROWS, m.screenRows + 1) }))}
                />
              )}
              <ToggleRow label="traffic" value={monitor.traffic} onChange={(v) => onUpdateMonitor((m) => ({ ...m, traffic: v }))} />
              {monitor.traffic && (
                <StepperRow
                  label="traffic rows"
                  value={String(monitor.trafficRows)}
                  onMinus={() => onUpdateMonitor((m) => ({ ...m, trafficRows: Math.max(1, m.trafficRows - 1) }))}
                  onPlus={() => onUpdateMonitor((m) => ({ ...m, trafficRows: Math.min(MAX_MONITOR_ROWS, m.trafficRows + 1) }))}
                />
              )}
              <ToggleRow label="notifications today" value={monitor.notifTable} onChange={(v) => onUpdateMonitor((m) => ({ ...m, notifTable: v }))} />
              {monitor.notifTable && (
                <StepperRow
                  label="notification rows"
                  value={String(monitor.notifRows)}
                  onMinus={() => onUpdateMonitor((m) => ({ ...m, notifRows: Math.max(1, m.notifRows - 1) }))}
                  onPlus={() => onUpdateMonitor((m) => ({ ...m, notifRows: Math.min(MAX_MONITOR_ROWS, m.notifRows + 1) }))}
                />
              )}
              {monitor.shizuku && (
                <>
                  <ToggleRow label="processes (shizuku)" value={monitor.procs} onChange={(v) => onUpdateMonitor((m) => ({ ...m, procs: v }))} />
                  {monitor.procs && (
                    <>
                      <CycleRow<ProcSort>
                        label="sort processes by"
                        value={monitor.procSort}
                        options={['cpu', 'ram']}
                        onChange={(v) => onUpdateMonitor((m) => ({ ...m, procSort: v }))}
                      />
                      <StepperRow
                        label="process rows"
                        value={String(monitor.procRows)}
                        onMinus={() => onUpdateMonitor((m) => ({ ...m, procRows: Math.max(1, m.procRows - 1) }))}
                        onPlus={() => onUpdateMonitor((m) => ({ ...m, procRows: Math.min(MAX_MONITOR_ROWS, m.procRows + 1) }))}
                      />
                      <ToggleRow label="apps only" value={monitor.appsOnly} onChange={(v) => onUpdateMonitor((m) => ({ ...m, appsOnly: v }))} />
                    </>
                  )}
                  <ToggleRow label="connections (shizuku)" value={monitor.conns} onChange={(v) => onUpdateMonitor((m) => ({ ...m, conns: v }))} />
                  <ToggleRow label="wakelocks (shizuku)" value={monitor.wakelocks} onChange={(v) => onUpdateMonitor((m) => ({ ...m, wakelocks: v }))} />
                </>
              )}

              <Section title="monitor events & stream" />
              <ToggleRow label="app opened / closed" value={monitor.evApps} onChange={(v) => onUpdateMonitor((m) => ({ ...m, evApps: v }))} />
              <ToggleRow label="notifications" value={monitor.evNotif} onChange={(v) => onUpdateMonitor((m) => ({ ...m, evNotif: v }))} />
              <ToggleRow label="system events (battery)" value={monitor.evSystem} onChange={(v) => onUpdateMonitor((m) => ({ ...m, evSystem: v }))} />
              <ToggleRow label="dns queries (local vpn)" value={monitor.dnsVpn} onChange={(v) => onUpdateMonitor((m) => ({ ...m, dnsVpn: v }))} />
              <ToggleRow label="show stream" value={prefs.showStream} onChange={(v) => onUpdatePrefs((p) => ({ ...p, showStream: v }))} />
              <ToggleRow label="stream timestamps" value={prefs.streamTimestamps} onChange={(v) => onUpdatePrefs((p) => ({ ...p, streamTimestamps: v }))} />
            </>
          )}

          {current.page === 'appearance' && (
            <>
              <Section title="presets (12 built-in)" />
              <Note text="click to apply. delete user presets with the × button." />
              <div className="space-y-1.5">
                {BUILT_IN_PRESETS.map((pr) => {
                  const active = JSON.stringify(pr.theme) === JSON.stringify(theme);
                  return (
                    <button
                      key={pr.name}
                      type="button"
                      onClick={() => onUpdateTheme(() => pr.theme)}
                      className="w-full flex items-center gap-2.5 py-1 text-left hover:opacity-90"
                    >
                      <span className="text-sm text-[#3DDC84] w-4">{active ? '*' : ' '}</span>
                      <div
                        className="flex-1 px-3 py-1.5 rounded truncate"
                        style={{
                          backgroundColor: pr.theme.background,
                          color: pr.theme.menu.color,
                          fontFamily: BUNDLED_FONTS.find((f) => f.id === pr.theme.menu.font)?.cssFamily,
                        }}
                      >
                        {pr.theme.prefix.replace('{n}', '1')}
                        {pr.name}
                      </div>
                      <span
                        className="w-4 h-4 rounded-sm border border-[#8A938D]/40 shrink-0"
                        style={{ backgroundColor: pr.theme.accent }}
                      />
                    </button>
                  );
                })}
                {userPresets.map((pr) => {
                  const active = JSON.stringify(pr.theme) === JSON.stringify(theme);
                  return (
                    <div key={pr.name} className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => onUpdateTheme(() => pr.theme)}
                        className="flex-1 flex items-center gap-2.5 py-1 text-left hover:opacity-90"
                      >
                        <span className="text-sm text-[#3DDC84] w-4">{active ? '*' : ' '}</span>
                        <div
                          className="flex-1 px-3 py-1.5 rounded truncate"
                          style={{ backgroundColor: pr.theme.background, color: pr.theme.menu.color }}
                        >
                          {pr.theme.prefix.replace('{n}', '1')}
                          {pr.name}
                        </div>
                      </button>
                      <button
                        type="button"
                        onClick={() => onDeletePreset(pr.name)}
                        className="px-2 py-1 text-xs text-rose-400 hover:bg-white/10 rounded"
                      >
                        ×
                      </button>
                    </div>
                  );
                })}
              </div>
              <RowButton
                label="save current as preset…"
                value="+"
                onClick={() => {
                  setPresetName('');
                  setSavingPreset(true);
                }}
              />

              <Section title="screen" />
              <ToggleRow label="oled black" value={prefs.oled} onChange={(v) => onUpdatePrefs((p) => ({ ...p, oled: v }))} />
              <RowButton label="crt effects" value={isCrtOff(theme.crt) ? 'off ›' : 'on ›'} onClick={() => push({ page: 'crt' })} />

              <Section title="colours" />
              <RowButton label="background" value={theme.background} onClick={() => openColorDialog('background', theme.background, (c) => onUpdateTheme((t) => ({ ...t, background: c })))} />
              <RowButton label="accent" value={theme.accent} onClick={() => openColorDialog('accent', theme.accent, (c) => onUpdateTheme((t) => ({ ...t, accent: c })))} />
              <RowButton label="backing" value={theme.backing} onClick={() => openColorDialog('backing', theme.backing, (c) => onUpdateTheme((t) => ({ ...t, backing: c })))} />

              <Section title="text elements" />
              {(['clock', 'date', 'menu', 'log', 'banner', 'drawer'] as StyleElement[]).map((el) => {
                const sp = specFor(theme, el);
                return (
                  <RowButton
                    key={el}
                    label={el}
                    value={`${fontDisplayName(sp.font, customFonts)} · ${Math.round(sp.size)}px ›`}
                    onClick={() => push({ page: 'element', element: el })}
                  />
                );
              })}

              <Section title="menu entries" />
              <CycleRow<string>
                label="prefix"
                value={theme.prefix}
                options={PREFIX_CHOICES.includes(theme.prefix) ? PREFIX_CHOICES : [...PREFIX_CHOICES, theme.prefix]}
                format={(v) => (v === '' ? 'none' : `"${v.replace('{n}', '1')}"`)}
                onChange={(v) => onUpdateTheme((t) => ({ ...t, prefix: v }))}
              />
            </>
          )}

          {current.page === 'element' && (() => {
            const el = current.element;
            const sp = specFor(theme, el);
            const updateEl = (fn: (s: typeof sp) => typeof sp) =>
              onUpdateTheme((t) => withSpec(t, el, fn(specFor(t, el))));
            return (
              <>
                <Section title={`${el} · size & style`} />
                <StepperRow
                  label="size"
                  value={`${Math.round(sp.size)}px`}
                  onMinus={() => updateEl((s) => ({ ...s, size: s.size - (el === 'clock' ? 2 : 1) }))}
                  onPlus={() => updateEl((s) => ({ ...s, size: s.size + (el === 'clock' ? 2 : 1) }))}
                />
                <ToggleRow label="bold" value={sp.bold} onChange={(v) => updateEl((s) => ({ ...s, bold: v }))} />
                <CycleRow<TextCase>
                  label="case"
                  value={sp.case}
                  options={['as_is', 'lower', 'upper']}
                  onChange={(v) => updateEl((s) => ({ ...s, case: v }))}
                />
                <SliderRow
                  label="letter spacing"
                  value={sp.spacing}
                  min={-0.05}
                  max={0.25}
                  step={0.01}
                  format={(v) => v.toFixed(2)}
                  onChange={(v) => updateEl((s) => ({ ...s, spacing: v }))}
                />
                <RowButton
                  label="color"
                  value={sp.color}
                  onClick={() => openColorDialog(`${el} color`, sp.color, (c) => updateEl((s) => ({ ...s, color: c })))}
                />

                <Section title="bundled fonts (11 families)" />
                {BUNDLED_FONTS.map((f) => {
                  const selected = sp.font === f.id;
                  return (
                    <button
                      key={f.id}
                      type="button"
                      onClick={() => updateEl((s) => ({ ...s, font: f.id }))}
                      className="w-full flex items-center justify-between py-2 px-1 rounded hover:bg-white/5 text-left"
                      style={{ fontFamily: f.cssFamily }}
                    >
                      <span className={selected ? 'text-[#3DDC84]' : 'text-[#E8ECE9]'}>{f.name}</span>
                      <span className="text-[#3DDC84]">{selected ? '*' : ''}</span>
                    </button>
                  );
                })}

                {customFonts.length > 0 && (
                  <>
                    <Section title="imported fonts" />
                    {customFonts.map((cf) => (
                      <div key={cf.id} className="flex items-center justify-between py-1.5">
                        <button
                          type="button"
                          onClick={() => updateEl((s) => ({ ...s, font: cf.id }))}
                          className="flex-1 text-left text-sm"
                        >
                          <span className={sp.font === cf.id ? 'text-[#3DDC84]' : 'text-[#E8ECE9]'}>{cf.name}</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => onDeleteFont(cf.id)}
                          className="px-2 py-1 text-xs text-rose-400 hover:bg-white/10 rounded"
                        >
                          delete
                        </button>
                      </div>
                    ))}
                  </>
                )}

                <label className="mt-2 w-full flex items-center justify-between py-2.5 px-1 rounded hover:bg-white/5 cursor-pointer">
                  <span className="text-sm text-[#E8ECE9]">import .ttf / .otf font…</span>
                  <span className="text-sm text-[#3DDC84]">+</span>
                  <input
                    type="file"
                    accept=".ttf,.otf"
                    className="hidden"
                    onChange={(e) => {
                      const f = e.target.files?.[0];
                      if (f) onImportFont(f, el);
                    }}
                  />
                </label>
              </>
            );
          })()}

          {current.page === 'crt' && (
            <>
              <Section title="crt phosphor effects" />
              <Note text="all seven CRT layers are GPU-friendly and can be toggled on home entries too." />
              <SliderRow label="phosphor glow" value={theme.crt.glow} onChange={(v) => onUpdateTheme((t) => ({ ...t, crt: { ...t.crt, glow: v } }))} />
              <SliderRow label="scanlines" value={theme.crt.scanlines} onChange={(v) => onUpdateTheme((t) => ({ ...t, crt: { ...t.crt, scanlines: v } }))} />
              <SliderRow label="vignette" value={theme.crt.vignette} onChange={(v) => onUpdateTheme((t) => ({ ...t, crt: { ...t.crt, vignette: v } }))} />
              <SliderRow label="screen curvature" value={theme.crt.curvature} onChange={(v) => onUpdateTheme((t) => ({ ...t, crt: { ...t.crt, curvature: v } }))} />
              <SliderRow label="chromatic fringe" value={theme.crt.fringe} onChange={(v) => onUpdateTheme((t) => ({ ...t, crt: { ...t.crt, fringe: v } }))} />
              <SliderRow label="flicker" value={theme.crt.flicker} onChange={(v) => onUpdateTheme((t) => ({ ...t, crt: { ...t.crt, flicker: v } }))} />
              <SliderRow label="phosphor grain" value={theme.crt.grain} onChange={(v) => onUpdateTheme((t) => ({ ...t, crt: { ...t.crt, grain: v } }))} />
              <ToggleRow
                label="apply glow to clock & menu too"
                value={theme.crt.menuToo}
                onChange={(v) => onUpdateTheme((t) => ({ ...t, crt: { ...t.crt, menuToo: v } }))}
              />
              <RowButton label="turn off all crt effects" value="reset" onClick={() => onUpdateTheme((t) => ({ ...t, crt: CRT_OFF }))} />
            </>
          )}

          {current.page === 'shizuku' && (
            <>
              <Section title="shizuku bridge" />
              <Note text="shizuku lets Android 13 apps run read-only shell checks (ps, /proc, dumpsys) without root." />
              <ToggleRow label="use shizuku" value={monitor.shizuku} onChange={(v) => onUpdateMonitor((m) => ({ ...m, shizuku: v }))} />
              <ToggleRow label="1. shizuku installed" value={access.shizukuInstalled} onChange={(v) => onUpdateAccess((a) => ({ ...a, shizukuInstalled: v }))} />
              <ToggleRow label="2. shizuku running" value={access.shizukuRunning} onChange={(v) => onUpdateAccess((a) => ({ ...a, shizukuRunning: v }))} />
              <ToggleRow label="3. sysreadout allowed" value={access.shizukuGranted} onChange={(v) => onUpdateAccess((a) => ({ ...a, shizukuGranted: v }))} />

              <Section title="android 13 runtime & special permissions" />
              <ToggleRow label="POST_NOTIFICATIONS (API 33)" value={access.notifications} onChange={(v) => onUpdateAccess((a) => ({ ...a, notifications: v }))} />
              <ToggleRow label="NEARBY_WIFI_DEVICES (API 33)" value={access.nearbyWifi} onChange={(v) => onUpdateAccess((a) => ({ ...a, nearbyWifi: v }))} />
              <ToggleRow label="BLUETOOTH_CONNECT" value={access.bluetoothConnect} onChange={(v) => onUpdateAccess((a) => ({ ...a, bluetoothConnect: v }))} />
              <ToggleRow label="ACCESS_FINE_LOCATION" value={access.location} onChange={(v) => onUpdateAccess((a) => ({ ...a, location: v }))} />
              <ToggleRow label="ACTIVITY_RECOGNITION" value={access.activityRecognition} onChange={(v) => onUpdateAccess((a) => ({ ...a, activityRecognition: v }))} />
              <ToggleRow label="READ_PHONE_STATE" value={access.phoneState} onChange={(v) => onUpdateAccess((a) => ({ ...a, phoneState: v }))} />
              <ToggleRow label="PACKAGE_USAGE_STATS" value={access.usageAccess} onChange={(v) => onUpdateAccess((a) => ({ ...a, usageAccess: v }))} />
              <ToggleRow label="BIND_NOTIFICATION_LISTENER_SERVICE" value={access.notifListener} onChange={(v) => onUpdateAccess((a) => ({ ...a, notifListener: v }))} />
            </>
          )}

          {current.page === 'about' && (
            <>
              <Section title="sysreadout launcher" />
              <RowButton label="version" value="0.2.6-android13" onClick={() => {}} />
              <RowButton label="android target" value="Android 13 (API 33)" onClick={() => {}} />
              <RowButton label="license" value="GPL-3.0" onClick={() => {}} />

              <Section title="crashguard safe mode" />
              <Note text={crashReport ? `last crash: ${crashReport}` : 'no crashes recorded in this workspace.'} />
              <RowButton label="simulate startup crash (test safe mode)" value="test" onClick={onTriggerTestCrash} />

              <Section title="bundled font licenses" />
              {BUNDLED_FONTS.filter((f) => f.licenseFile).map((f) => (
                <RowButton key={f.id} label={f.name} value="view ›" onClick={() => loadLicense(f.name, f.licenseFile)} />
              ))}
            </>
          )}
        </div>
      </div>

      {colorEdit && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4" onClick={() => setColorEdit(null)}>
          <div className="w-full max-w-sm bg-[#0C120F] border border-[#8A938D]/35 rounded-lg p-5 font-mono" onClick={(e) => e.stopPropagation()}>
            <h4 className="text-sm text-[#3DDC84] mb-3">{colorEdit.title}</h4>
            <div className="grid grid-cols-6 gap-2 mb-3">
              {SWATCHES.map((sw) => (
                <button
                  key={sw}
                  type="button"
                  onClick={() => setColorDraft(sw)}
                  className={`h-8 rounded-sm border ${colorDraft.toUpperCase() === sw ? 'border-white ring-1 ring-white' : 'border-[#8A938D]/40'}`}
                  style={{ backgroundColor: sw }}
                />
              ))}
            </div>
            <input
              value={colorDraft}
              onChange={(e) => setColorDraft(e.target.value)}
              placeholder="#RRGGBB"
              className="w-full bg-[#050807] border border-[#8A938D]/40 rounded px-3 py-2 text-sm text-[#E8ECE9] focus:outline-none focus:border-[#3DDC84]"
            />
            <div className="mt-4 flex justify-end gap-2 text-xs">
              <button type="button" onClick={() => setColorEdit(null)} className="px-3 py-2 text-[#8A938D]">
                cancel
              </button>
              <button
                type="button"
                disabled={!isValidHexColor(colorDraft)}
                onClick={() => {
                  colorEdit.onSave(colorDraft.trim().toUpperCase());
                  setColorEdit(null);
                }}
                className="px-3 py-2 rounded bg-[#3DDC84] text-black font-semibold disabled:opacity-40"
              >
                apply
              </button>
            </div>
          </div>
        </div>
      )}

      {pickingGestureSide && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4" onClick={() => setPickingGestureSide(null)}>
          <div className="w-full max-w-sm bg-[#0C120F] border border-[#8A938D]/35 rounded-lg p-5 font-mono max-h-[80vh] overflow-y-auto sys-scrollbar" onClick={(e) => e.stopPropagation()}>
            <h4 className="text-sm text-[#3DDC84] mb-3">swipe {pickingGestureSide}</h4>
            <button
              type="button"
              onClick={() => {
                onUpdatePrefs((p) => (pickingGestureSide === 'left' ? { ...p, swipeLeft: { kind: 'none' } } : { ...p, swipeRight: { kind: 'none' } }));
                setPickingGestureSide(null);
              }}
              className="w-full text-left py-2 text-sm hover:bg-white/5 rounded px-1"
            >
              nothing
            </button>
            {GESTURE_ACTIONS.map((act) => (
              <button
                key={act.id}
                type="button"
                onClick={() => {
                  const g: Gesture = { kind: 'action', action: act.id };
                  onUpdatePrefs((p) => (pickingGestureSide === 'left' ? { ...p, swipeLeft: g } : { ...p, swipeRight: g }));
                  setPickingGestureSide(null);
                }}
                className="w-full text-left py-2 text-sm hover:bg-white/5 rounded px-1"
              >
                {act.label}
              </button>
            ))}
            <div className="text-xs text-[#8A938D] mt-3 mb-1">or launch app</div>
            {apps.map((a) => (
              <button
                key={a.key}
                type="button"
                onClick={() => {
                  const g: Gesture = { kind: 'app', appKey: a.key };
                  onUpdatePrefs((p) => (pickingGestureSide === 'left' ? { ...p, swipeLeft: g } : { ...p, swipeRight: g }));
                  setPickingGestureSide(null);
                }}
                className="w-full text-left py-2 text-sm hover:bg-white/5 rounded px-1"
              >
                {appLabel(a)}
              </button>
            ))}
          </div>
        </div>
      )}

      {editingBanner && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4" onClick={() => setEditingBanner(false)}>
          <div className="w-full max-w-md bg-[#0C120F] border border-[#8A938D]/35 rounded-lg p-5 font-mono" onClick={(e) => e.stopPropagation()}>
            <h4 className="text-sm text-[#3DDC84] mb-3">edit banner</h4>
            <textarea
              rows={3}
              value={bannerDraft}
              onChange={(e) => setBannerDraft(e.target.value)}
              className="w-full bg-[#050807] border border-[#8A938D]/40 rounded px-3 py-2 text-sm text-[#E8ECE9] focus:outline-none focus:border-[#3DDC84]"
            />
            <div className="flex flex-wrap gap-1.5 mt-2">
              {BANNER_VARIABLES.map((v) => (
                <button
                  key={v}
                  type="button"
                  onClick={() => setBannerDraft((d) => `${d}{${v}}`)}
                  className="px-2 py-1 text-xs text-[#3DDC84] bg-white/5 rounded hover:bg-white/10"
                >
                  {`{${v}}`}
                </button>
              ))}
            </div>
            <div className="mt-4 flex justify-end gap-2 text-xs">
              <button type="button" onClick={() => setBannerDraft(DEFAULT_BANNER)} className="px-3 py-2 text-[#8A938D]">
                reset
              </button>
              <button type="button" onClick={() => setEditingBanner(false)} className="px-3 py-2 text-[#8A938D]">
                cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  onUpdatePrefs((p) => ({ ...p, banner: bannerDraft }));
                  setEditingBanner(false);
                }}
                className="px-3 py-2 rounded bg-[#3DDC84] text-black font-semibold"
              >
                save
              </button>
            </div>
          </div>
        </div>
      )}

      {savingPreset && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4" onClick={() => setSavingPreset(false)}>
          <div className="w-full max-w-sm bg-[#0C120F] border border-[#8A938D]/35 rounded-lg p-5 font-mono" onClick={(e) => e.stopPropagation()}>
            <h4 className="text-sm text-[#3DDC84] mb-3">save preset</h4>
            <input
              autoFocus
              value={presetName}
              onChange={(e) => setPresetName(e.target.value)}
              placeholder="preset name"
              className="w-full bg-[#050807] border border-[#8A938D]/40 rounded px-3 py-2 text-sm text-[#E8ECE9] focus:outline-none focus:border-[#3DDC84]"
            />
            <div className="mt-4 flex justify-end gap-2 text-xs">
              <button type="button" onClick={() => setSavingPreset(false)} className="px-3 py-2 text-[#8A938D]">
                cancel
              </button>
              <button
                type="button"
                disabled={!presetName.trim()}
                onClick={() => {
                  onSavePreset(presetName);
                  setSavingPreset(false);
                }}
                className="px-3 py-2 rounded bg-[#3DDC84] text-black font-semibold disabled:opacity-40"
              >
                save
              </button>
            </div>
          </div>
        </div>
      )}

      {licenseView && (
        <div className="fixed inset-0 z-50 bg-black/80 flex items-center justify-center p-4" onClick={() => setLicenseView(null)}>
          <div className="w-full max-w-xl bg-[#0C120F] border border-[#8A938D]/35 rounded-lg p-5 font-mono max-h-[80vh] flex flex-col" onClick={(e) => e.stopPropagation()}>
            <div className="flex items-center justify-between mb-3">
              <h4 className="text-sm text-[#3DDC84]">{licenseView.title}</h4>
              <button type="button" onClick={() => setLicenseView(null)} className="text-xs text-[#8A938D]">
                [close]
              </button>
            </div>
            <pre className="text-xs text-[#E8ECE9]/85 whitespace-pre-wrap overflow-y-auto sys-scrollbar flex-1">
              {licenseView.text}
            </pre>
          </div>
        </div>
      )}
    </div>
  );
};
