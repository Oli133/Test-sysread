# SysReadout Launcher

**A minimal terminal launcher and live system monitor** — featuring both an interactive **React + TypeScript + Vite** web build for live preview and the complete **Android 13 (`targetSdk = 33`, Kotlin + Jetpack Compose)** native project in `app/`.

## Features

- **Minimal Home Screen**: Live clock, date, and pinned entries with four visual styles (`frosted`, `highlight`, `inverted`, `bare`), customizable `{n}` prefix interpolation, horizontal/vertical alignment, and gesture navigation (`↑` app drawer, `↓` notifications, `←`/`→` configurable actions, double-tap lock, right-click/long-press settings).
- **Live Telemetry Backdrop (`Classic` & `Feed` Modes)**:
  - **Classic**: Custom `{variable}` banner, 52 selectable & reorderable status probes, 7 live monitor tables (screen time, traffic, notifications, processes, sockets, wakelocks, battery), and scrolling event stream.
  - **Feed**: Headerless live-changing readout where updated rows slide in at the top or bottom and drop off at capacity.
- **Instant App Drawer**: Multi-tier ranked fuzzy/prefix/initials/typo search, inline ghost completion, decaying 7-day `# frequent` launch history, `# all`, `# shortcuts`, `# contacts`, optional web search fallback, and auto-launch on unique strong match.
- **CRT Effects, Themes & Fonts**: 12 built-in themes + user-saved presets, OLED pure-black mode, 11 bundled monospace/pixel fonts + custom `.ttf`/`.otf` import, and real-time CRT glow, scanlines, vignette, curvature, chromatic fringe, flicker, and phosphor grain.
- **Lock Screen, CrashGuard & Backup**: Wallpaper image or privacy-filtered `snapshot` lock screen, CrashGuard safe-mode recovery, Android 13 permission & Shizuku controls, and full `.json` backup export/restore.

## Running the Web Preview

```bash
npm install
npm run dev     # runs on http://0.0.0.0:3000
npm run lint    # runs tsc --noEmit
npm run build   # builds production bundle to dist/
```

## Native Android 13 Build (`app/`)

Open the root folder in Android Studio (or run `gradle assembleDebug` locally with JDK 21 and Android SDK 36 installed):

- **Application ID**: `com.sysreadout.app`
- **Target SDK**: Android 13 (API 33) | **Min SDK**: API 26 | **Compile SDK**: API 36

## License

GNU General Public License v3.0 — see [LICENSE](LICENSE). Bundled font licenses are preserved in `public/licenses/` and `app/src/main/assets/licenses/`.
