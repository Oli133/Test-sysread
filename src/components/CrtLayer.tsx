import React, { useEffect, useState } from 'react';
import { applyTextCase, hexToRgba, isCrtOff, resolveFontFamily } from '../data/themes';
import type { CrtConfig, CustomFontInfo, TextSpec } from '../data/types';

export function buildTextCss(
  spec: TextSpec,
  customFonts: CustomFontInfo[],
  glow = 0,
  fringe = 0,
  overrideColor?: string,
): React.CSSProperties {
  const color = overrideColor ?? spec.color;
  const shadows: string[] = [];
  if (glow > 0) {
    const blur = Math.max(4, spec.size * 0.55 * glow);
    shadows.push(`0 0 ${blur.toFixed(1)}px ${hexToRgba(color, Math.min(0.95, 0.45 + 0.45 * glow))}`);
  }
  if (fringe > 0) {
    const px = (fringe * 2.5).toFixed(1);
    shadows.push(`${px}px 0 1px rgba(255, 50, 50, ${(0.45 * fringe).toFixed(2)})`);
    shadows.push(`-${px}px 0 1px rgba(40, 150, 255, ${(0.45 * fringe).toFixed(2)})`);
  }
  return {
    fontFamily: resolveFontFamily(spec.font, customFonts),
    fontSize: `${spec.size}px`,
    fontWeight: spec.bold ? 700 : 400,
    letterSpacing: `${spec.spacing}em`,
    color,
    textShadow: shadows.length ? shadows.join(', ') : undefined,
  };
}

export function formatElementText(spec: TextSpec, raw: string): string {
  return applyTextCase(spec.case, raw);
}

interface CrtLayerProps {
  crt: CrtConfig;
  children: React.ReactNode;
  className?: string;
}

export const CrtLayer: React.FC<CrtLayerProps> = ({ crt, children, className = '' }) => {
  const off = isCrtOff(crt);
  const [flickerOpacity, setFlickerOpacity] = useState(1);

  useEffect(() => {
    if (off || crt.flicker <= 0) {
      setFlickerOpacity(1);
      return;
    }
    let phase = 0;
    const id = window.setInterval(() => {
      phase += 0.15;
      const mod = 1 - crt.flicker * 0.06 * (0.5 + 0.5 * Math.sin(phase * 37));
      setFlickerOpacity(mod);
    }, 65);
    return () => window.clearInterval(id);
  }, [off, crt.flicker]);

  if (off) {
    return <div className={`relative w-full h-full ${className}`}>{children}</div>;
  }

  const radius = Math.round(crt.curvature * 28);
  const scale = crt.curvature > 0 ? 1 - crt.curvature * 0.015 : 1;

  return (
    <div
      className={`relative w-full h-full overflow-hidden ${className}`}
      style={{
        borderRadius: `${radius}px`,
        transform: scale < 1 ? `scale(${scale.toFixed(4)})` : undefined,
        opacity: flickerOpacity,
        border: crt.curvature > 0 ? `1px solid rgba(255,255,255,${(0.08 * crt.curvature).toFixed(3)})` : undefined,
      }}
    >
      {children}

      {crt.scanlines > 0 && (
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 z-30"
          style={{
            backgroundImage: `repeating-linear-gradient(to bottom, rgba(0,0,0,${(0.42 * crt.scanlines).toFixed(3)}) 0px, rgba(0,0,0,${(0.42 * crt.scanlines).toFixed(3)}) 1px, transparent 1px, transparent 3px)`,
          }}
        />
      )}

      {crt.vignette > 0 && (
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 z-30"
          style={{
            background: `radial-gradient(circle at center, transparent 48%, rgba(0,0,0,${(0.8 * crt.vignette).toFixed(3)}) 100%)`,
          }}
        />
      )}

      {crt.fringe > 0 && (
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 z-30"
          style={{
            boxShadow: `inset 3px 0 8px rgba(255,34,68,${(0.18 * crt.fringe).toFixed(3)}), inset -3px 0 8px rgba(34,136,255,${(0.18 * crt.fringe).toFixed(3)})`,
          }}
        />
      )}

      {crt.grain > 0 && (
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 z-30 mix-blend-overlay"
          style={{
            opacity: 0.25 * crt.grain,
            backgroundImage:
              'radial-gradient(rgba(255,255,255,0.65) 1px, transparent 0), radial-gradient(rgba(0,0,0,0.75) 1px, transparent 0)',
            backgroundSize: '6px 6px',
            backgroundPosition: '0 0, 3px 3px',
          }}
        />
      )}
    </div>
  );
};
