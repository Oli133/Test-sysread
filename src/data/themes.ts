import type { CrtConfig, Preset, StyleElement, TextCase, TextSpec, Theme } from './types';

export interface BundledFont {
  id: string;
  name: string;
  cssFamily: string;
  licenseFile: string;
}

export const BUNDLED_FONTS: BundledFont[] = [
  { id: 'ibmplex', name: 'IBM Plex Mono', cssFamily: '"IBM Plex Mono", monospace', licenseFile: 'IBMPlexMono-OFL.txt' },
  { id: 'jetbrains', name: 'JetBrains Mono', cssFamily: '"JetBrains Mono", monospace', licenseFile: 'JetBrainsMono-OFL.txt' },
  { id: 'spacemono', name: 'Space Mono', cssFamily: '"Space Mono", monospace', licenseFile: 'SpaceMono-OFL.txt' },
  { id: 'sharetech', name: 'Share Tech Mono', cssFamily: '"Share Tech Mono", monospace', licenseFile: 'ShareTechMono-OFL.txt' },
  { id: 'majormono', name: 'Major Mono Display', cssFamily: '"Major Mono Display", monospace', licenseFile: 'MajorMonoDisplay-OFL.txt' },
  { id: 'vt323', name: 'VT323', cssFamily: '"VT323", monospace', licenseFile: 'VT323-OFL.txt' },
  { id: 'px437', name: 'IBM VGA 8x16', cssFamily: '"Px437 IBM VGA", monospace', licenseFile: 'Px437-CC-BY-SA-4.0.txt' },
  { id: 'silkscreen', name: 'Silkscreen', cssFamily: '"Silkscreen", monospace', licenseFile: 'Silkscreen-OFL.txt' },
  { id: 'pressstart', name: 'Press Start 2P', cssFamily: '"Press Start 2P", monospace', licenseFile: 'PressStart2P-OFL.txt' },
  { id: 'mono', name: 'System Monospace', cssFamily: 'ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace', licenseFile: '' },
  { id: 'sans', name: 'System Sans', cssFamily: 'system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif', licenseFile: '' },
];

export const PREFIX_CHOICES = ['', '{n}. ', '{n}: ', '[{n}] ', '> ', '$ ', '· ', '- '];

export const CRT_OFF: CrtConfig = {
  glow: 0,
  scanlines: 0,
  vignette: 0,
  curvature: 0,
  fringe: 0,
  flicker: 0,
  grain: 0,
  menuToo: false,
};

export function isCrtOff(crt: CrtConfig): boolean {
  return (
    crt.glow <= 0 &&
    crt.scanlines <= 0 &&
    crt.vignette <= 0 &&
    crt.curvature <= 0 &&
    crt.fringe <= 0 &&
    crt.flicker <= 0 &&
    crt.grain <= 0
  );
}

export function applyTextCase(textCase: TextCase, raw: string): string {
  if (textCase === 'lower') return raw.toLowerCase();
  if (textCase === 'upper') return raw.toUpperCase();
  return raw;
}

export function clampSpec(spec: TextSpec): TextSpec {
  return {
    ...spec,
    size: Math.min(96, Math.max(8, spec.size)),
    spacing: Math.min(0.25, Math.max(-0.05, spec.spacing)),
  };
}

export function specFor(theme: Theme, el: StyleElement): TextSpec {
  return theme[el];
}

export function withSpec(theme: Theme, el: StyleElement, spec: TextSpec): Theme {
  return { ...theme, [el]: clampSpec(spec) };
}

export function withOled(theme: Theme, oled: boolean): Theme {
  if (!oled) return theme;
  return { ...theme, background: '#000000' };
}

export function hexToRgba(hex: string, alpha: number): string {
  const clean = hex.trim().replace('#', '');
  let r = 0;
  let g = 0;
  let b = 0;
  let a = 1;
  if (clean.length === 6) {
    r = parseInt(clean.slice(0, 2), 16) || 0;
    g = parseInt(clean.slice(2, 4), 16) || 0;
    b = parseInt(clean.slice(4, 6), 16) || 0;
  } else if (clean.length === 8) {
    a = (parseInt(clean.slice(0, 2), 16) || 255) / 255;
    r = parseInt(clean.slice(2, 4), 16) || 0;
    g = parseInt(clean.slice(4, 6), 16) || 0;
    b = parseInt(clean.slice(6, 8), 16) || 0;
  }
  return `rgba(${r}, ${g}, ${b}, ${(a * alpha).toFixed(3)})`;
}

export function isValidHexColor(raw: string): boolean {
  return /^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$/.test(raw.trim());
}

function makeTheme(p: {
  bg: string;
  accent: string;
  backing?: string;
  prefix?: string;
  crt?: Partial<CrtConfig>;
  clockColor: string;
  dateColor: string;
  menuColor: string;
  logColor: string;
  bannerColor?: string;
  drawerColor: string;
  clockFont?: string;
  menuFont?: string;
  logFont?: string;
  clockSize?: number;
  menuSize?: number;
  logSize?: number;
  clockBold?: boolean;
  menuBold?: boolean;
  caseMode?: TextCase;
}): Theme {
  const clockFont = p.clockFont ?? 'ibmplex';
  const menuFont = p.menuFont ?? 'ibmplex';
  const logFont = p.logFont ?? 'ibmplex';
  const caseMode = p.caseMode ?? 'as_is';
  return {
    background: p.bg,
    accent: p.accent,
    backing: p.backing ?? '#000000',
    prefix: p.prefix ?? '> ',
    crt: { ...CRT_OFF, ...(p.crt ?? {}) },
    clock: { font: clockFont, size: p.clockSize ?? 52, bold: p.clockBold ?? false, spacing: 0.02, case: caseMode, color: p.clockColor },
    date: { font: menuFont, size: 14, bold: false, spacing: 0.04, case: caseMode, color: p.dateColor },
    menu: { font: menuFont, size: p.menuSize ?? 22, bold: p.menuBold ?? false, spacing: 0.01, case: caseMode, color: p.menuColor },
    log: { font: logFont, size: p.logSize ?? 11, bold: false, spacing: 0, case: 'as_is', color: p.logColor },
    banner: { font: logFont, size: p.logSize ?? 11, bold: true, spacing: 0.02, case: 'as_is', color: p.bannerColor ?? p.accent },
    drawer: { font: menuFont, size: 17, bold: false, spacing: 0.01, case: caseMode, color: p.drawerColor },
  };
}

export const BUILT_IN_PRESETS: Preset[] = [
  {
    name: 'phosphor',
    theme: makeTheme({
      bg: '#020E05',
      accent: '#1AFF80',
      backing: '#020E05',
      prefix: '> ',
      crt: { glow: 0.65, scanlines: 0.35, vignette: 0.45, curvature: 0.25, fringe: 0.2, flicker: 0.12, grain: 0.15, menuToo: true },
      clockColor: '#1AFF80',
      dateColor: '#12B85C',
      menuColor: '#33FF99',
      logColor: '#12B85C',
      drawerColor: '#33FF99',
    }),
  },
  {
    name: 'clean',
    theme: makeTheme({
      bg: '#050807',
      accent: '#3DDC84',
      backing: '#0C120F',
      prefix: '',
      clockColor: '#E8ECE9',
      dateColor: '#8A938D',
      menuColor: '#E8ECE9',
      logColor: '#8A938D',
      drawerColor: '#E8ECE9',
    }),
  },
  {
    name: 'amber',
    theme: makeTheme({
      bg: '#0E0800',
      accent: '#FFB000',
      backing: '#0E0800',
      prefix: '[{n}] ',
      crt: { glow: 0.6, scanlines: 0.32, vignette: 0.4, curvature: 0.22, fringe: 0.15, flicker: 0.1, grain: 0.12, menuToo: true },
      clockColor: '#FFB000',
      dateColor: '#CC8800',
      menuColor: '#FFCC55',
      logColor: '#CC8800',
      drawerColor: '#FFCC55',
      logFont: 'px437',
    }),
  },
  {
    name: 'paper',
    theme: makeTheme({
      bg: '#F4F1EA',
      accent: '#1A1A1A',
      backing: '#F4F1EA',
      prefix: '{n}. ',
      clockColor: '#111111',
      dateColor: '#555555',
      menuColor: '#1A1A1A',
      logColor: '#6E6A60',
      bannerColor: '#1A1A1A',
      drawerColor: '#111111',
      clockFont: 'jetbrains',
      menuFont: 'jetbrains',
    }),
  },
  {
    name: 'sysreadout',
    theme: makeTheme({
      bg: '#060B09',
      accent: '#00F0FF',
      backing: '#0A1412',
      prefix: '$ ',
      crt: { glow: 0.35, scanlines: 0.2, vignette: 0.3, curvature: 0.1, fringe: 0.1, flicker: 0, grain: 0.08, menuToo: false },
      clockColor: '#E8F6F8',
      dateColor: '#6BB8C2',
      menuColor: '#C5F6FA',
      logColor: '#3BA3AD',
      drawerColor: '#E8F6F8',
      clockFont: 'sharetech',
      logFont: 'jetbrains',
    }),
  },
  {
    name: 'lime',
    theme: makeTheme({
      bg: '#040802',
      accent: '#B4FF39',
      backing: '#0A1206',
      prefix: '· ',
      crt: { glow: 0.45, scanlines: 0.25, vignette: 0.35, curvature: 0.15, fringe: 0, flicker: 0, grain: 0.1, menuToo: true },
      clockColor: '#D2FF72',
      dateColor: '#88C425',
      menuColor: '#E4FFB0',
      logColor: '#72A81D',
      drawerColor: '#D2FF72',
      clockFont: 'spacemono',
      menuFont: 'spacemono',
    }),
  },
  {
    name: 'arcade',
    theme: makeTheme({
      bg: '#0B0221',
      accent: '#FF3EA5',
      backing: '#140538',
      prefix: '> ',
      crt: { glow: 0.7, scanlines: 0.45, vignette: 0.5, curvature: 0.3, fringe: 0.35, flicker: 0.1, grain: 0.2, menuToo: true },
      clockColor: '#00F0FF',
      dateColor: '#FF3EA5',
      menuColor: '#FFF36D',
      logColor: '#A98CFF',
      drawerColor: '#00F0FF',
      clockFont: 'pressstart',
      menuFont: 'silkscreen',
      logFont: 'vt323',
      clockSize: 34,
      menuSize: 18,
      logSize: 14,
    }),
  },
  {
    name: 'minimal',
    theme: makeTheme({
      bg: '#0B0C0E',
      accent: '#FFFFFF',
      backing: '#16181D',
      prefix: '',
      clockColor: '#FFFFFF',
      dateColor: '#8A8F99',
      menuColor: '#E2E4E9',
      logColor: '#565B66',
      drawerColor: '#FFFFFF',
      clockFont: 'sans',
      menuFont: 'sans',
      logFont: 'jetbrains',
      caseMode: 'lower',
    }),
  },
  {
    name: 'ice',
    theme: makeTheme({
      bg: '#070E17',
      accent: '#5C9DFF',
      backing: '#0D1929',
      prefix: '- ',
      crt: { glow: 0.3, scanlines: 0.15, vignette: 0.3, curvature: 0.1, fringe: 0, flicker: 0, grain: 0.05, menuToo: false },
      clockColor: '#E8F0FF',
      dateColor: '#7DA8E8',
      menuColor: '#CCE0FF',
      logColor: '#5678AD',
      drawerColor: '#E8F0FF',
      clockFont: 'majormono',
      clockSize: 54,
    }),
  },
  {
    name: 'blood',
    theme: makeTheme({
      bg: '#0F0204',
      accent: '#FF4545',
      backing: '#1C0508',
      prefix: '[{n}] ',
      crt: { glow: 0.55, scanlines: 0.3, vignette: 0.55, curvature: 0.2, fringe: 0.2, flicker: 0.08, grain: 0.15, menuToo: true },
      clockColor: '#FF6B6B',
      dateColor: '#CC3333',
      menuColor: '#FFA8A8',
      logColor: '#B52B2B',
      drawerColor: '#FF8585',
    }),
  },
  {
    name: 'dos',
    theme: makeTheme({
      bg: '#0000AA',
      accent: '#FFFF55',
      backing: '#000080',
      prefix: '',
      crt: { glow: 0.25, scanlines: 0.35, vignette: 0.2, curvature: 0.15, fringe: 0, flicker: 0, grain: 0.08, menuToo: true },
      clockColor: '#FFFFFF',
      dateColor: '#55FFFF',
      menuColor: '#FFFF55',
      logColor: '#AAAAAA',
      drawerColor: '#FFFFFF',
      clockFont: 'px437',
      menuFont: 'px437',
      logFont: 'px437',
      clockSize: 44,
      menuSize: 20,
      logSize: 13,
    }),
  },
  {
    name: 'slate',
    theme: makeTheme({
      bg: '#121417',
      accent: '#94A3B8',
      backing: '#1C2026',
      prefix: '{n}: ',
      clockColor: '#F1F5F9',
      dateColor: '#94A3B8',
      menuColor: '#CBD5E1',
      logColor: '#64748B',
      drawerColor: '#E2E8F0',
      clockFont: 'jetbrains',
      menuFont: 'ibmplex',
    }),
  },
];

export const DEFAULT_THEME: Theme = BUILT_IN_PRESETS[0].theme;

export function resolveFontFamily(fontId: string, customFonts: { id: string; name: string }[]): string {
  const custom = customFonts.find((f) => f.id === fontId);
  if (custom) return `"custom-${custom.id}", monospace`;
  return BUNDLED_FONTS.find((b) => b.id === fontId)?.cssFamily ?? BUNDLED_FONTS[0].cssFamily;
}

export function fontDisplayName(fontId: string, customFonts: { id: string; name: string }[]): string {
  const custom = customFonts.find((f) => f.id === fontId);
  if (custom) return custom.name;
  return BUNDLED_FONTS.find((b) => b.id === fontId)?.name ?? fontId;
}
