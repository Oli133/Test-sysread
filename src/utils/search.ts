import type { UsageRecord } from '../data/types';

export function normalizeSearch(raw: string): string {
  return raw
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()
    .replace(/[^a-z0-9]/g, '');
}

export function extractInitials(label: string): string {
  return label
    .split(/[^a-zA-Z0-9]+/)
    .filter(Boolean)
    .map((w) => w[0]?.toLowerCase() ?? '')
    .join('');
}

export function levenshtein(a: string, b: string): number {
  if (a === b) return 0;
  if (!a.length) return b.length;
  if (!b.length) return a.length;
  const prev = Array.from({ length: b.length + 1 }, (_, i) => i);
  const curr = new Array<number>(b.length + 1);
  for (let i = 1; i <= a.length; i++) {
    curr[0] = i;
    for (let j = 1; j <= b.length; j++) {
      const cost = a[i - 1] === b[j - 1] ? 0 : 1;
      curr[j] = Math.min(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost);
    }
    for (let j = 0; j <= b.length; j++) prev[j] = curr[j];
  }
  return prev[b.length];
}

export function decayWeight(rec: UsageRecord | undefined, nowMs: number): number {
  if (!rec) return 0;
  const days = Math.max(0, (nowMs - rec.lastUsedMs) / 86_400_000);
  return rec.count * Math.pow(0.5, days / 7);
}

export interface SearchableItem<T> {
  item: T;
  label: string;
  norm: string;
  initials: string;
  extras: string[];
  weight: number;
}

export function searchCompletion(label: string, query: string): string | null {
  const q = query.trim();
  if (!q) return null;
  if (label.toLowerCase().startsWith(q.toLowerCase()) && label.length > q.length) {
    return label.slice(q.length);
  }
  return null;
}

export function searchRank<T>(
  items: SearchableItem<T>[],
  rawQuery: string,
): { items: T[]; fuzzy: boolean; matchedAlias: Map<T, string> } {
  const q = normalizeSearch(rawQuery);
  const matchedAlias = new Map<T, string>();
  if (!q) {
    const sorted = [...items].sort((a, b) => a.label.localeCompare(b.label));
    return { items: sorted.map((s) => s.item), fuzzy: false, matchedAlias };
  }

  interface Scored {
    item: T;
    tier: number;
    weight: number;
    label: string;
  }
  const strong: Scored[] = [];
  const fuzzy: Scored[] = [];

  for (const s of items) {
    let tier = -1;
    if (s.norm === q) tier = 0;
    else if (s.norm.startsWith(q)) tier = 1;
    else if (s.initials.startsWith(q)) tier = 2;
    else if (s.norm.includes(q)) tier = 3;
    else {
      const aliasHit = s.extras.find((ex) => normalizeSearch(ex).includes(q));
      if (aliasHit) {
        tier = 4;
        matchedAlias.set(s.item, aliasHit);
      }
    }

    if (tier >= 0) {
      strong.push({ item: s.item, tier, weight: s.weight, label: s.label });
    } else if (q.length >= 3) {
      const slice = s.norm.slice(0, Math.min(s.norm.length, q.length + 1));
      const dist = Math.min(levenshtein(q, slice), levenshtein(q, s.norm));
      if (dist <= (q.length >= 5 ? 2 : 1)) {
        fuzzy.push({ item: s.item, tier: 5 + dist, weight: s.weight, label: s.label });
      }
    }
  }

  const cmp = (a: Scored, b: Scored) => {
    if (a.tier !== b.tier) return a.tier - b.tier;
    if (b.weight !== a.weight) return b.weight - a.weight;
    return a.label.localeCompare(b.label);
  };

  if (strong.length > 0) {
    strong.sort(cmp);
    return { items: strong.map((x) => x.item), fuzzy: false, matchedAlias };
  }
  fuzzy.sort(cmp);
  return { items: fuzzy.map((x) => x.item), fuzzy: true, matchedAlias };
}
