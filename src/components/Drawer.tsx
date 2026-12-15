import React, { useEffect, useMemo, useRef, useState } from 'react';
import { hexToRgba } from '../data/themes';
import type {
  AppEntry,
  ContactAction,
  ContactEntry,
  CustomFontInfo,
  LauncherPrefs,
  ShortcutEntry,
  Theme,
  UsageRecord,
} from '../data/types';
import { decayWeight, extractInitials, normalizeSearch, searchCompletion, searchRank, type SearchableItem } from '../utils/search';
import { buildTextCss, formatElementText } from './CrtLayer';

interface DrawerProps {
  prefs: LauncherPrefs;
  theme: Theme;
  customFonts: CustomFontInfo[];
  apps: AppEntry[];
  shortcuts: ShortcutEntry[];
  contacts: ContactEntry[];
  history: Record<string, UsageRecord>;
  appLabel: (app: AppEntry) => string;
  onLaunchApp: (app: AppEntry) => void;
  onLaunchShortcut: (sc: ShortcutEntry) => void;
  onOpenContact: (c: ContactEntry, action: ContactAction) => void;
  onPinApp: (key: string) => void;
  onUnpinApp: (key: string) => void;
  onRenameApp: (key: string, label: string) => void;
  onHideApp: (key: string) => void;
  onHideContact: (lookupKey: string) => void;
  onWebSearch: (query: string) => void;
  onClose: () => void;
}

export const Drawer: React.FC<DrawerProps> = ({
  prefs,
  theme,
  customFonts,
  apps,
  shortcuts,
  contacts,
  history,
  appLabel,
  onLaunchApp,
  onLaunchShortcut,
  onOpenContact,
  onPinApp,
  onUnpinApp,
  onRenameApp,
  onHideApp,
  onHideContact,
  onWebSearch,
  onClose,
}) => {
  const [query, setQuery] = useState('');
  const [menuKey, setMenuKey] = useState<string | null>(null);
  const [renamingApp, setRenamingApp] = useState<AppEntry | null>(null);
  const [renameDraft, setRenameDraft] = useState('');
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (prefs.autoKeyboard) {
      const t = window.setTimeout(() => inputRef.current?.focus(), 40);
      return () => window.clearTimeout(t);
    }
  }, [prefs.autoKeyboard]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        if (query) setQuery('');
        else onClose();
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [query, onClose]);

  const nowMs = useMemo(() => Date.now(), []);
  const qNorm = normalizeSearch(query);

  const visibleApps = useMemo(
    () => apps.filter((a) => !prefs.hidden.includes(a.key)),
    [apps, prefs.hidden],
  );

  const appSearchables: SearchableItem<AppEntry>[] = useMemo(
    () =>
      visibleApps.map((a) => {
        const lbl = appLabel(a);
        return {
          item: a,
          label: lbl,
          norm: normalizeSearch(lbl),
          initials: extractInitials(lbl),
          extras: [a.packageName, a.category],
          weight: prefs.sortByHistory ? decayWeight(history[`app:${a.key}`], nowMs) : 0,
        };
      }),
    [visibleApps, appLabel, prefs.sortByHistory, history, nowMs],
  );

  const shortcutList = useMemo(
    () => (prefs.appShortcuts ? shortcuts : shortcuts.filter((s) => s.pinned)),
    [shortcuts, prefs.appShortcuts],
  );

  const linkSearchables: SearchableItem<ShortcutEntry>[] = useMemo(() => {
    const base = qNorm ? shortcutList : shortcutList.filter((s) => s.pinned);
    return base.map((s) => ({
      item: s,
      label: s.label,
      norm: normalizeSearch(s.label),
      initials: extractInitials(s.label),
      extras: [s.packageName],
      weight: prefs.sortByHistory ? decayWeight(history[`sc:${s.key}`], nowMs) : 0,
    }));
  }, [shortcutList, qNorm, prefs.sortByHistory, history, nowMs]);

  const contactSearchables: SearchableItem<ContactEntry>[] = useMemo(() => {
    if (!qNorm || !prefs.searchContacts) return [];
    return contacts
      .filter((c) => !prefs.hiddenContacts.includes(c.lookupKey))
      .map((c) => ({
        item: c,
        label: c.name,
        norm: normalizeSearch(c.name),
        initials: extractInitials(c.name),
        extras: [c.number ?? '', ...c.aliases].filter(Boolean),
        weight: 0,
      }));
  }, [contacts, qNorm, prefs.searchContacts, prefs.hiddenContacts]);

  const foundApps = useMemo(() => searchRank(appSearchables, query), [appSearchables, query]);
  const foundLinks = useMemo(() => searchRank(linkSearchables, query), [linkSearchables, query]);
  const foundContacts = useMemo(() => searchRank(contactSearchables, query), [contactSearchables, query]);

  const anyStrong =
    (foundApps.items.length > 0 && !foundApps.fuzzy) ||
    (foundLinks.items.length > 0 && !foundLinks.fuzzy) ||
    (foundContacts.items.length > 0 && !foundContacts.fuzzy);

  const results = foundApps.fuzzy && anyStrong ? [] : foundApps.items;
  const links = foundLinks.fuzzy && anyStrong ? [] : foundLinks.items;
  const people = (foundContacts.fuzzy && anyStrong ? [] : foundContacts.items).slice(0, 15);
  const onlyGuesses = !anyStrong;
  const trimmed = query.trim();
  const offerWeb = prefs.webSearch && qNorm.length > 0 && onlyGuesses;

  // Auto-launch unique strong match if enabled
  useEffect(() => {
    if (!prefs.autoLaunch || !qNorm || onlyGuesses) return;
    const total = results.length + links.length + people.length;
    if (total === 1) {
      const t = window.setTimeout(() => {
        if (results[0]) onLaunchApp(results[0]);
        else if (links[0]) onLaunchShortcut(links[0]);
        else if (people[0]) onOpenContact(people[0], prefs.contactAction);
      }, 90);
      return () => window.clearTimeout(t);
    }
  }, [prefs.autoLaunch, qNorm, onlyGuesses, results, links, people, onLaunchApp, onLaunchShortcut, onOpenContact, prefs.contactAction]);

  const frequent = useMemo(() => {
    if (qNorm || !prefs.sortByHistory) return [];
    const rankedApps = visibleApps
      .map((a) => ({ kind: 'app' as const, entry: a, label: appLabel(a), w: decayWeight(history[`app:${a.key}`], nowMs) }))
      .filter((x) => x.w >= 0.5);
    const rankedLinks = shortcutList
      .filter((s) => s.pinned)
      .map((s) => ({ kind: 'sc' as const, entry: s, label: s.label, w: decayWeight(history[`sc:${s.key}`], nowMs) }))
      .filter((x) => x.w >= 0.5);
    return [...rankedApps, ...rankedLinks].sort((a, b) => b.w - a.w).slice(0, 6);
  }, [qNorm, prefs.sortByHistory, visibleApps, shortcutList, appLabel, history, nowMs]);

  const drawerCss = buildTextCss(theme.drawer, customFonts);
  const dimColor = hexToRgba(theme.drawer.color, 0.45);

  const topLabel = results[0]
    ? appLabel(results[0])
    : links[0]?.label ?? people[0]?.name ?? null;
  const completion = topLabel ? searchCompletion(topLabel, query) : null;
  const ghost = !topLabel || !trimmed
    ? ''
    : completion !== null
      ? completion
      : `  → ${formatElementText(theme.drawer, topLabel)}`;

  const handleGo = () => {
    if (results[0]) onLaunchApp(results[0]);
    else if (links[0]) onLaunchShortcut(links[0]);
    else if (people[0]) onOpenContact(people[0], prefs.contactAction);
    else if (offerWeb) onWebSearch(trimmed);
  };

  return (
    <div
      className="fixed inset-0 z-40 flex flex-col px-6 py-6 sm:px-10 sm:py-8 backdrop-blur-md"
      style={{ backgroundColor: hexToRgba(theme.background, 0.92), ...drawerCss }}
    >
      <div className="max-w-3xl w-full mx-auto flex flex-col h-full min-h-0">
        <div className="flex items-center gap-2 pb-3 border-b" style={{ borderColor: hexToRgba(theme.drawer.color, 0.16) }}>
          <span style={{ color: theme.accent }}>&gt;</span>
          <div className="relative flex-1 min-w-0 flex items-center">
            {query.length === 0 ? (
              <span className="pointer-events-none absolute inset-y-0 left-0 flex items-center" style={{ color: dimColor }}>
                {formatElementText(theme.drawer, 'search apps, shortcuts, contacts')}
              </span>
            ) : (
              ghost && (
                <div className="pointer-events-none absolute inset-y-0 left-0 flex items-center whitespace-pre overflow-hidden">
                  <span className="text-transparent">{query}</span>
                  <span style={{ color: dimColor }}>{ghost}</span>
                </div>
              )
            )}
            <input
              ref={inputRef}
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter') handleGo();
              }}
              aria-label="Search apps"
              className="w-full bg-transparent focus:outline-none min-h-[40px]"
              style={{ color: theme.drawer.color, caretColor: theme.accent }}
            />
          </div>
          {query && (
            <button
              type="button"
              onClick={() => setQuery('')}
              style={{ color: dimColor }}
              className="px-2.5 py-2 text-xs hover:opacity-80 whitespace-nowrap"
            >
              clear
            </button>
          )}
          <button
            type="button"
            onClick={onClose}
            style={{ color: theme.accent }}
            className="px-2.5 py-2 text-xs hover:opacity-80 whitespace-nowrap"
          >
            [close]
          </button>
        </div>

        <div className="flex-1 overflow-y-auto sys-scrollbar pt-3 pb-8 space-y-1">
          {frequent.length > 0 && (
            <div className="mb-4">
              <div className="text-xs mb-1" style={{ color: dimColor }}>
                {formatElementText(theme.drawer, '# frequent')}
              </div>
              {frequent.map((f) => (
                <button
                  key={`freq_${f.kind}_${f.entry.key}`}
                  type="button"
                  onClick={() => (f.kind === 'app' ? onLaunchApp(f.entry) : onLaunchShortcut(f.entry))}
                  className="w-full text-left py-2 px-1 rounded hover:bg-white/5 transition-colors flex items-center justify-between"
                >
                  <span className="truncate">{formatElementText(theme.drawer, f.label)}</span>
                </button>
              ))}
              <div className="text-xs mt-3 mb-1" style={{ color: dimColor }}>
                {formatElementText(theme.drawer, '# all')}
              </div>
            </div>
          )}

          {results.map((app) => {
            const isPinned = prefs.pinned.includes(app.key);
            const isMenuOpen = menuKey === app.key;
            return (
              <div key={app.key} className="relative">
                <div className="flex items-center justify-between gap-2 rounded hover:bg-white/5 transition-colors">
                  <button
                    type="button"
                    onClick={() => onLaunchApp(app)}
                    onContextMenu={(e) => {
                      e.preventDefault();
                      setMenuKey(isMenuOpen ? null : app.key);
                    }}
                    className="flex-1 text-left py-2 px-1 min-h-[42px] truncate"
                  >
                    {formatElementText(theme.drawer, appLabel(app))}
                    {app.isWork ? ' [w]' : ''}
                  </button>
                  <button
                    type="button"
                    onClick={() => setMenuKey(isMenuOpen ? null : app.key)}
                    style={{ color: dimColor }}
                    className="px-2.5 py-2 text-xs hover:opacity-100 whitespace-nowrap shrink-0"
                    aria-label={`Actions for ${appLabel(app)}`}
                  >
                    {isPinned ? '★' : '···'}
                  </button>
                </div>

                {isMenuOpen && (
                  <div className="mt-1 mb-2 p-1 bg-[#0C120F] border border-[#8A938D]/35 rounded-md flex flex-wrap gap-1 text-xs font-mono text-[#E8ECE9]">
                    {isPinned ? (
                      <button
                        type="button"
                        onClick={() => {
                          onUnpinApp(app.key);
                          setMenuKey(null);
                        }}
                        className="px-2.5 py-1.5 rounded hover:bg-white/10"
                      >
                        unpin
                      </button>
                    ) : (
                      <button
                        type="button"
                        onClick={() => {
                          onPinApp(app.key);
                          setMenuKey(null);
                        }}
                        className="px-2.5 py-1.5 rounded text-[#3DDC84] hover:bg-white/10"
                      >
                        pin to home
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => {
                        setRenamingApp(app);
                        setRenameDraft(appLabel(app));
                        setMenuKey(null);
                      }}
                      className="px-2.5 py-1.5 rounded hover:bg-white/10"
                    >
                      rename
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        onHideApp(app.key);
                        setMenuKey(null);
                      }}
                      className="px-2.5 py-1.5 rounded text-rose-400 hover:bg-white/10"
                    >
                      hide
                    </button>
                    <span className="px-2.5 py-1.5 text-[#8A938D] truncate">{app.packageName}</span>
                  </div>
                )}
              </div>
            );
          })}

          {links.length > 0 && (
            <div className="pt-3">
              <div className="text-xs mb-1" style={{ color: dimColor }}>
                {formatElementText(theme.drawer, '# shortcuts')}
              </div>
              {links.map((sc) => (
                <button
                  key={sc.key}
                  type="button"
                  onClick={() => onLaunchShortcut(sc)}
                  className="w-full text-left py-2 px-1 min-h-[42px] rounded hover:bg-white/5 transition-colors truncate"
                >
                  {formatElementText(theme.drawer, sc.label)}
                  {sc.isWork ? ' [w]' : ''}
                </button>
              ))}
            </div>
          )}

          {people.length > 0 && (
            <div className="pt-3">
              <div className="text-xs mb-1" style={{ color: dimColor }}>
                {formatElementText(theme.drawer, '# contacts')}
              </div>
              {people.map((c) => {
                const alias = foundContacts.matchedAlias.get(c);
                return (
                  <div key={c.lookupKey} className="flex items-center justify-between gap-2 rounded hover:bg-white/5">
                    <button
                      type="button"
                      onClick={() => onOpenContact(c, prefs.contactAction)}
                      className="flex-1 text-left py-2 px-1 min-h-[42px] truncate"
                    >
                      {formatElementText(theme.drawer, c.name + (alias ? ` · ${alias}` : ''))}
                    </button>
                    <button
                      type="button"
                      onClick={() => onHideContact(c.lookupKey)}
                      style={{ color: dimColor }}
                      className="px-2.5 py-2 text-xs hover:opacity-100 whitespace-nowrap"
                    >
                      hide
                    </button>
                  </div>
                );
              })}
            </div>
          )}

          {offerWeb && (
            <button
              type="button"
              onClick={() => onWebSearch(trimmed)}
              style={{ color: theme.accent }}
              className="w-full text-left py-3 px-1 hover:underline"
            >
              {formatElementText(theme.drawer, `search google for "${trimmed}" ›`)}
            </button>
          )}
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
                  onRenameApp(renamingApp.key, renameDraft);
                  setRenamingApp(null);
                }
              }}
              className="w-full bg-[#050807] border border-[#8A938D]/40 rounded px-3 py-2 text-sm text-[#E8ECE9] focus:outline-none focus:border-[#3DDC84]"
            />
            <div className="mt-4 flex justify-end gap-2 text-xs">
              <button
                type="button"
                onClick={() => {
                  onRenameApp(renamingApp.key, '');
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
                  onRenameApp(renamingApp.key, renameDraft);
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
