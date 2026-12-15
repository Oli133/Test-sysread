import React from 'react';
import { hexToRgba } from '../data/themes';
import type { CustomFontInfo, LauncherPrefs, LogFrame, Theme } from '../data/types';
import { buildTextCss, formatElementText } from './CrtLayer';

const SAFE_MODE_LINES = [
  'safe  sysreadout crashed twice right after starting,',
  '      so it started in safe mode: the log, the system',
  '      monitor, shizuku, the dns monitor and your look',
  '      are paused. tap "resume" on the home screen to',
  '      switch them back on. the crash report is in',
  '      settings > about.',
];

function formatStamp(ms: number): string {
  const d = new Date(ms);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}

interface LogBackdropProps {
  prefs: LauncherPrefs;
  theme: Theme;
  customFonts: CustomFontInfo[];
  frame: LogFrame;
  safeMode: boolean;
}

export const LogBackdrop: React.FC<LogBackdropProps> = ({
  prefs,
  theme,
  customFonts,
  frame,
  safeMode,
}) => {
  const crt = theme.crt;
  const logCss = buildTextCss(theme.log, customFonts, crt.glow, crt.fringe);
  const bannerCss = buildTextCss(theme.banner, customFonts, crt.glow, crt.fringe);
  const dimColor = hexToRgba(theme.log.color, 0.55);
  const oldStreamColor = hexToRgba(theme.log.color, 0.62);

  const padX = Math.round(16 + 22 * crt.curvature);
  const padY = Math.round(14 + 26 * crt.curvature);

  const alignClass =
    prefs.bannerAlign === 'center'
      ? 'text-center'
      : prefs.bannerAlign === 'end'
        ? 'text-right'
        : 'text-left';

  if (safeMode) {
    return (
      <div
        className="pointer-events-none absolute inset-0 overflow-hidden flex flex-col"
        style={{ padding: `${padY}px ${padX}px`, ...logCss, lineHeight: 1.35 }}
      >
        {SAFE_MODE_LINES.map((line, i) => (
          <div key={i} className="whitespace-pre truncate">
            {formatElementText(theme.log, line)}
          </div>
        ))}
      </div>
    );
  }

  const feedRows = prefs.feedNewestAtTop ? frame.feed : [...frame.feed].reverse();

  return (
    <div
      className="pointer-events-none absolute inset-0 overflow-hidden flex flex-col"
      style={{ padding: `${padY}px ${padX}px`, ...logCss, lineHeight: 1.32 }}
    >
      {frame.banner.length > 0 && prefs.logLayout === 'classic' && (
        <div className={`mb-2 ${alignClass}`} style={{ ...bannerCss, lineHeight: 1.3 }}>
          {frame.banner.map((line, idx) => (
            <div key={idx} className="whitespace-pre truncate">
              {formatElementText(theme.banner, line)}
            </div>
          ))}
        </div>
      )}

      {prefs.logLayout === 'feed' ? (
        <div
          className={`flex-1 flex flex-col overflow-hidden ${
            prefs.feedNewestAtTop ? 'justify-start' : 'justify-end'
          }`}
        >
          {feedRows.map((item) => {
            const text =
              prefs.streamTimestamps && item.time
                ? `${formatStamp(item.time)} ${item.text}`
                : item.text;
            return (
              <div key={item.key} className="whitespace-pre truncate">
                {formatElementText(theme.log, text)}
              </div>
            );
          })}
        </div>
      ) : (
        <div className="flex-1 flex flex-col overflow-hidden">
          {frame.pinned.map((row, i) => (
            <div key={i} className="whitespace-pre truncate">
              {formatElementText(theme.log, row)}
            </div>
          ))}

          {frame.tables.map((tbl) => (
            <div key={tbl.id} className="mt-1.5">
              <div className="whitespace-pre truncate" style={{ color: dimColor }}>
                {formatElementText(theme.log, `── ${tbl.title} ${'─'.repeat(48)}`)}
              </div>
              {tbl.header && (
                <div className="whitespace-pre truncate" style={{ color: dimColor }}>
                  {formatElementText(theme.log, tbl.header)}
                </div>
              )}
              {tbl.rows.map((r, ri) => (
                <div key={ri} className="whitespace-pre truncate">
                  {formatElementText(theme.log, r)}
                </div>
              ))}
            </div>
          ))}

          {prefs.showStream && (
            <div className="mt-auto pt-2 flex flex-col justify-end">
              {(frame.pinned.length > 0 || frame.tables.length > 0) && (
                <div className="whitespace-pre truncate mb-0.5" style={{ color: dimColor }}>
                  {'─'.repeat(72)}
                </div>
              )}
              {frame.stream.map((line, idx) => {
                const newest = idx === frame.stream.length - 1;
                const text = prefs.streamTimestamps
                  ? `${formatStamp(line.time)} ${line.text}`
                  : line.text;
                return (
                  <div
                    key={line.id}
                    className="whitespace-pre truncate"
                    style={{ color: newest ? theme.log.color : oldStreamColor }}
                  >
                    {formatElementText(theme.log, text)}
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}
    </div>
  );
};
