import React, { useEffect, useMemo, useRef, useState } from 'react';
import { hexToRgba } from '../data/themes';
import type { AppEntry, CustomFontInfo, EntryStyle, LauncherPrefs, Theme } from '../data/types';
import { buildTextCss, formatElementText } from './CrtLayer';

function chipColors(style: EntryStyle, theme: Theme, elementColor: string): { color: string; background: string; backdropFilter?: string } {
  switch (style) {
    case 'frosted':
      return {
        color: elementColor,
        background: hexToRgba(theme.backing, 0.72),
        backdropFilter: 'blur(6px)',
      };
    case 'highlight':
      return {
        color: elementColor,
        background: hexToRgba(theme.backing, 0.88),
      };
    case 'inverted':
      return {
        color: theme.background,
        background: hexToRgba(elementColor, 0.94),
      };
    case 'bare':
      return {
        color: elementColor,
        background: 'transparent',
      };
  }
}

interface HomeScreenProps {
  prefs: LauncherPrefs;
  theme: Theme;
  customFonts: CustomFontInfo[];
  apps: AppEntry[];
  safeMode: boolean;
  torchOn: boolean;
  appLabel: (app: AppEntry) => string;
  onLaunchApp: (app: AppEntry) => void;
  onMovePinned: (key: string, delta: number) => void;
  onUnpin: (key: string) => void;
  onRename: (key: string, label: string) => void;
  onOpenDrawer: () => void;
  onSwipeDown: () => void;
  onSwipeLeft: () => void;
  onSwipeRight: () => void;
  onLock: () => void;
  onOpenSettings: () => void;
  onLeaveSafeMode: () => void;
}

export const HomeScreen: React.FC<HomeScreenProps> = ({
  prefs,
  theme,
  customFonts,
  apps,
  safeMode,
  torchOn,
  appLabel,
  onLaunchApp,
  onMovePinned,
  onUnpin,
  onRename,
  onOpenDrawer,
  onSwipeDown,
  onSwipeLeft,
  onSwipeRight,
  onLock,
  onOpenSettings,
  onLeaveSafeMode,
}) => {
  const [now, setNow] = useState(() => new Date());
  const [menuAppKey, setMenuAppKey] = useState<string | null>(null);
  const [renamingApp, setRenamingApp] = useState<AppEntry | null>(null);
  const [renameDraft, setRenameDraft] = useState('');
  const dragStartRef = useRef<{ x: number; y: number } | null>(null);
  const lastTapRef = useRef<number>(0);

  useEffect(() => {
    const id = window.setInterval(() => setNow(new Date()), 15_000);
    return () => window.clearInterval(id);
  }, []);

  const crt = theme.crt;
  const homeGlow = crt.menuToo ? crt.glow : 0;
  const homeFringe = crt.menuToo ? crt.fringe : 0;
  const clockCss = buildTextCss(theme.clock, customFonts, homeGlow, homeFringe);
  const dateCss = buildTextCss(theme.date, customFonts, homeGlow, homeFringe);
  const menuCss = buildTextCss(theme.menu, customFonts, homeGlow, homeFringe);

  const byKey = useMemo(() => new Map(apps.map((a) => [a.key, a])), [apps]);
  const pinnedApps = useMemo(
    () => prefs.pinned.map((k) => byKey.get(k)).filter((a): a is AppEntry => Boolean(a)),
    [prefs.pinned, byKey],
  );

  const timeText = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
  const dateText = now.toLocaleDateString(undefined, { weekday: 'short', day: 'numeric', month: 'short' });

  const hAlignClass =
    prefs.hAlign === 'center'
      ? 'items-center text-center'
      : prefs.hAlign === 'end'
        ? 'items-end text-right'
        : 'items-start text-left';

  const vAlignClass =
    prefs.vAlign === 'top'
      ? 'justify-start'
      : prefs.vAlign === 'bottom'
        ? 'justify-end'
        : 'justify-center';

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if ((e.target as HTMLElement).closest('button, a, input')) return;
    dragStartRef.current = { x: e.clientX, y: e.clientY };
  };

  const handlePointerUp = (e: React.PointerEvent<HTMLDivElement>) => {
    const start = dragStartRef.current;
    dragStartRef.current = null;
    if (!start) return;
    const dx = e.clientX - start.x;
    const dy = e.clientY - start.y;
    const threshold = 55;
    if (Math.abs(dy) > Math.abs(dx) && Math.abs(dy) > threshold) {
      if (dy < 0) onOpenDrawer();
      else onSwipeDown();
      return;
    }
    if (Math.abs(dx) > Math.abs(dy) && Math.abs(dx) > threshold) {
      if (dx < 0) onSwipeLeft();
      else onSwipeRight();
      return;
    }
    if (Math.abs(dx) < 8 && Math.abs(dy) < 8) {
      const t = Date.now();
      if (prefs.doubleTapLock && t - lastTapRef.current < 300) {
        onLock();
        lastTapRef.current = 0;
      } else {
        lastTapRef.current = t;
      }
    }
  };

  const clockColors = chipColors(prefs.entryStyle, theme, theme.clock.color);
  const dateColors = chipColors(prefs.entryStyle, theme, theme.date.color);
  const menuColors = chipColors(prefs.entryStyle, theme, theme.menu.color);

  return (
    <div
      className="relative z-10 w-full h-full flex flex-col justify-between px-6 py-6 sm:px-10 sm:py-8"
      onPointerDown={handlePointerDown}
      onPointerUp={handlePointerUp}
      onContextMenu={(e) => {
        if (!(e.target as HTMLElement).closest('[data-entry-chip]')) {
          e.preventDefault();
          onOpenSettings();
        }
      }}
    >
      <div className={`flex-1 flex flex-col ${vAlignClass} ${hAlignClass} min-h-0`}>
        {safeMode && (
          <button
            type="button"
            onClick={onLeaveSafeMode}
            style={{ ...dateCss, ...dateColors }}
            className="mb-3 px-2.5 py-1 rounded-[2px] cursor-pointer hover:opacity-85 transition-opacity"
          >
            {formatElementText(theme.date, 'safe mode after crashes · tap to resume')}
          </button>
        )}

        {prefs.showClock && (
          <button
            type="button"
            onClick={onSwipeRight}
            onContextMenu={(e) => {
              e.preventDefault();
              onOpenSettings();
            }}
            style={{ ...clockCss, ...clockColors, lineHeight: 1.05 }}
            className="px-2.5 py-0.5 rounded-[2px] cursor-pointer hover:opacity-90 transition-opacity"
          >
            {formatElementText(theme.clock, timeText)}
          </button>
        )}

        {prefs.showDate && (
          <button
            type="button"
            onClick={onOpenDrawer}
            onContextMenu={(e) => {
              e.preventDefault();
              onOpenSettings();
            }}
            style={{ ...dateCss, ...dateColors }}
            className="mt-1.5 px-2.5 py-1 rounded-[2px] cursor-pointer hover:opacity-90 transition-opacity"
          >
            {formatElementText(theme.date, dateText)}
          </button>
        )}

        <div className={`mt-5 flex flex-col gap-1.5 max-w-full ${hAlignClass}`}>
          {pinnedApps.length === 0 ? (
            <button
              type="button"
              onClick={onOpenDrawer}
              style={{ ...dateCss, ...dateColors }}
              className="px-2.5 py-1 rounded-[2px] cursor-pointer hover:opacity-90"
            >
              {formatElementText(theme.date, 'open apps · right-click any entry to pin or configure')}
            </button>
          ) : (
            pinnedApps.map((app, idx) => {
              const prefix = theme.prefix.replace('{n}', String(idx + 1));
              const isOpen = menuAppKey === app.key;
              return (
                <div key={app.key} className="relative" data-entry-chip>
                  <button
                    type="button"
                    onClick={() => onLaunchApp(app)}
                    onContextMenu={(e) => {
                      e.preventDefault();
                      setMenuAppKey(isOpen ? null : app.key);
                    }}
                    style={{ ...menuCss, ...menuColors, lineHeight: 1.25 }}
                    className="px-2.5 py-1 rounded-[2px] cursor-pointer hover:opacity-90 transition-opacity whitespace-nowrap max-w-full truncate min-h-[40px] flex items-center"
                  >
                    {prefix + formatElementText(theme.menu, appLabel(app))}
                  </button>

                  {isOpen && (
                    <div
                      className="absolute left-0 top-full mt-1 z-40 min-w-[180px] bg-[#0C120F] border border-[#8A938D]/35 rounded-md shadow-xl py-1 text-left font-mono text-xs text-[#E8ECE9]"
                      onClick={(e) => e.stopPropagation()}
                    >
                      <button
                        type="button"
                        onClick={() => {
                          setRenamingApp(app);
                          setRenameDraft(appLabel(app));
                          setMenuAppKey(null);
                        }}
                        className="w-full px-3 py-2 text-left hover:bg-white/10"
                      >
                        rename
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          onMovePinned(app.key, -1);
                          setMenuAppKey(null);
                        }}
                        className="w-full px-3 py-2 text-left hover:bg-white/10"
                      >
                        move up
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          onMovePinned(app.key, 1);
                          setMenuAppKey(null);
                        }}
                        className="w-full px-3 py-2 text-left hover:bg-white/10"
                      >
                        move down
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          onUnpin(app.key);
                          setMenuAppKey(null);
                        }}
                        className="w-full px-3 py-2 text-left text-rose-400 hover:bg-white/10"
                      >
                        remove from home
                      </button>
                    </div>
                  )}
                </div>
              );
            })
          )}
        </div>
      </div>

      {/* Subtle ergonomic launcher bar for instant click/touch access */}
      <div className="pt-3 flex flex-wrap items-center justify-between gap-2 text-xs font-mono">
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onOpenDrawer}
            style={{
              background: hexToRgba(theme.backing, 0.8),
              color: theme.accent,
              borderColor: hexToRgba(theme.accent, 0.35),
            }}
            className="px-3.5 py-2 min-h-[40px] rounded border backdrop-blur-sm hover:opacity-90 transition-opacity whitespace-nowrap"
          >
            [apps / search]
          </button>
          <button
            type="button"
            onClick={onOpenSettings}
            style={{
              background: hexToRgba(theme.backing, 0.8),
              color: theme.menu.color,
              borderColor: hexToRgba(theme.menu.color, 0.22),
            }}
            className="px-3.5 py-2 min-h-[40px] rounded border backdrop-blur-sm hover:opacity-90 transition-opacity whitespace-nowrap"
          >
            [settings]
          </button>
        </div>

        <div className="flex items-center gap-2">
          {torchOn && (
            <span
              style={{
                background: hexToRgba(theme.accent, 0.2),
                color: theme.accent,
              }}
              className="px-2.5 py-1.5 rounded text-[11px]"
            >
              torch on
            </span>
          )}
          <button
            type="button"
            onClick={onLock}
            style={{
              background: hexToRgba(theme.backing, 0.8),
              color: theme.date.color,
              borderColor: hexToRgba(theme.date.color, 0.22),
            }}
            className="px-3.5 py-2 min-h-[40px] rounded border backdrop-blur-sm hover:opacity-90 transition-opacity whitespace-nowrap"
          >
            [lock]
          </button>
        </div>
      </div>

      {renamingApp && (
        <div
          className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4"
          onClick={() => setRenamingApp(null)}
        >
          <div
            className="w-full max-w-sm bg-[#0C120F] border border-[#8A938D]/35 rounded-lg p-5 font-mono text-[#E8ECE9]"
            onClick={(e) => e.stopPropagation()}
          >
            <h3 className="text-sm text-[#3DDC84] mb-3">rename {renamingApp.label}</h3>
            <input
              autoFocus
              value={renameDraft}
              onChange={(e) => setRenameDraft(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter') {
                  onRename(renamingApp.key, renameDraft);
                  setRenamingApp(null);
                }
              }}
              className="w-full bg-[#050807] border border-[#8A938D]/40 rounded px-3 py-2 text-sm text-[#E8ECE9] focus:outline-none focus:border-[#3DDC84]"
            />
            <div className="mt-4 flex justify-end gap-2 text-xs">
              <button
                type="button"
                onClick={() => {
                  onRename(renamingApp.key, '');
                  setRenamingApp(null);
                }}
                className="px-3 py-2 rounded text-[#8A938D] hover:bg-white/5"
              >
                reset
              </button>
              <button
                type="button"
                onClick={() => setRenamingApp(null)}
                className="px-3 py-2 rounded text-[#8A938D] hover:bg-white/5"
              >
                cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  onRename(renamingApp.key, renameDraft);
                  setRenamingApp(null);
                }}
                className="px-3 py-2 rounded bg-[#3DDC84] text-black font-semibold"
              >
                save
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
