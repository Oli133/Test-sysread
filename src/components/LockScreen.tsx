import React, { useEffect, useMemo, useState } from 'react';
import type { CustomFontInfo, LauncherPrefs, LogFrame, Theme } from '../data/types';
import { filterSnapshotFrame, type BannerContext } from '../utils/banner';
import { buildTextCss, CrtLayer, formatElementText } from './CrtLayer';
import { LogBackdrop } from './LogBackdrop';

interface LockScreenProps {
  prefs: LauncherPrefs;
  theme: Theme;
  customFonts: CustomFontInfo[];
  frame: LogFrame;
  bannerCtx: BannerContext;
  wallpaperDataUrl: string | null;
  onUnlock: () => void;
}

export const LockScreen: React.FC<LockScreenProps> = ({
  prefs,
  theme,
  customFonts,
  frame,
  bannerCtx,
  wallpaperDataUrl,
  onUnlock,
}) => {
  const [now, setNow] = useState(() => new Date());

  useEffect(() => {
    const id = window.setInterval(() => setNow(new Date()), 15_000);
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' || e.key === 'Enter' || e.key === ' ') onUnlock();
    };
    window.addEventListener('keydown', onKey);
    return () => {
      window.clearInterval(id);
      window.removeEventListener('keydown', onKey);
    };
  }, [onUnlock]);

  const snapshotFrame = useMemo(
    () => filterSnapshotFrame(frame, prefs, bannerCtx),
    [frame, prefs, bannerCtx],
  );

  const crt = theme.crt;
  const clockCss = buildTextCss(theme.clock, customFonts, crt.menuToo ? crt.glow : 0);
  const dateCss = buildTextCss(theme.date, customFonts, crt.menuToo ? crt.glow : 0);
  const timeText = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
  const dateText = now.toLocaleDateString(undefined, { weekday: 'short', day: 'numeric', month: 'short' });

  return (
    <div
      role="button"
      tabIndex={0}
      onClick={onUnlock}
      className="fixed inset-0 z-50 cursor-pointer"
      style={{ backgroundColor: theme.background }}
    >
      <CrtLayer crt={crt}>
        <div className="relative w-full h-full flex flex-col items-center justify-between py-12 px-6">
          {prefs.lockMode === 'image' && wallpaperDataUrl && (
            <>
              <img
                src={wallpaperDataUrl}
                alt="Lock screen wallpaper"
                className="absolute inset-0 w-full h-full object-cover"
              />
              <div className="absolute inset-0 bg-black/40" />
            </>
          )}

          {prefs.lockMode === 'snapshot' && (
            <LogBackdrop
              prefs={prefs}
              theme={theme}
              customFonts={customFonts}
              frame={snapshotFrame}
              safeMode={false}
            />
          )}

          <div className="relative z-10 flex flex-col items-center text-center mt-6">
            <div style={{ ...clockCss, lineHeight: 1.05 }}>{formatElementText(theme.clock, timeText)}</div>
            <div className="mt-2" style={dateCss}>
              {formatElementText(theme.date, dateText)}
            </div>
          </div>

          <div
            className="relative z-10 text-xs font-mono opacity-75"
            style={{ color: theme.date.color }}
          >
            tap, swipe up, or press Esc to unlock
          </div>
        </div>
      </CrtLayer>
    </div>
  );
};
