import type { Track } from "@lunaria/core";
import { Music2, Play, Search } from "lucide-react";
import { useEffect, useMemo, useState } from "react";
import { youtubeSearch, youtubeSuggest } from "../../services/onlineApi";
import { runSearchQuery } from "../../hooks/useSearchDebounce";
import { useAppStore } from "../../store/useAppStore";

function fuzzyScore(query: string, text: string): number {
  const q = query.toLowerCase();
  const t = text.toLowerCase();
  if (!q) return 1;
  if (t.includes(q)) return 100 - t.indexOf(q);
  let qi = 0;
  let score = 0;
  for (let i = 0; i < t.length && qi < q.length; i++) {
    if (t[i] === q[qi]) {
      score += 2;
      qi++;
    }
  }
  return qi === q.length ? score : 0;
}

export function CommandPalette() {
  const open = useAppStore((s) => s.commandPaletteOpen);
  const setOpen = useAppStore((s) => s.setCommandPaletteOpen);
  const localTracks = useAppStore((s) => s.localTracks);
  const savedOnline = useAppStore((s) => s.savedOnline);
  const playlists = useAppStore((s) => s.playlists);
  const playTrack = useAppStore((s) => s.playTrack);
  const setOnlineNav = useAppStore((s) => s.setOnlineNav);
  const setMode = useAppStore((s) => s.setMode);
  const [query, setQuery] = useState("");
  const [onlineHits, setOnlineHits] = useState<Track[]>([]);

  useEffect(() => {
    if (!open) return;
    const q = query.trim();
    if (!q) {
      setOnlineHits([]);
      return;
    }
    const t = setTimeout(() => {
      void youtubeSuggest(q).catch(() => []);
      void youtubeSearch(q, 8)
        .then(setOnlineHits)
        .catch(() => setOnlineHits([]));
    }, 280);
    return () => clearTimeout(t);
  }, [query, open]);

  const results = useMemo(() => {
    type Row = { kind: string; label: string; sub?: string; track?: Track; action?: () => void };
    const rows: Row[] = [];
    for (const t of localTracks) {
      rows.push({
        kind: "Local",
        label: t.title,
        sub: t.artist,
        track: t,
      });
    }
    for (const t of savedOnline) {
      rows.push({ kind: "Saved", label: t.title, sub: t.artist, track: t });
    }
    for (const t of onlineHits) {
      rows.push({ kind: "YouTube", label: t.title, sub: t.artist, track: t });
    }
    if (query.trim()) {
      rows.push({
        kind: "Search",
        label: `Search YouTube for “${query.trim()}”`,
        action: () => {
          setMode("online");
          setOnlineNav("search");
          useAppStore.getState().setSearchQuery(query.trim());
          void runSearchQuery(query.trim());
        },
      });
    }
    for (const p of playlists) {
      rows.push({
        kind: "Playlist",
        label: p.name,
        sub: `${p.tracks.length} tracks`,
        action: () => {
          setMode("online");
          setOnlineNav("playlists");
        },
      });
    }

    return rows
      .map((r) => ({
        ...r,
        score: Math.max(fuzzyScore(query, r.label), fuzzyScore(query, r.sub ?? "")),
      }))
      .filter((r) => r.score > 0 || !query)
      .sort((a, b) => b.score - a.score)
      .slice(0, 12);
  }, [localTracks, savedOnline, playlists, onlineHits, query, setMode, setOnlineNav]);

  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-[80] flex items-start justify-center bg-black/60 p-8 pt-24 backdrop-blur-sm"
      onMouseDown={() => setOpen(false)}
    >
      <div
        className="w-full max-w-xl overflow-hidden rounded-2xl border border-[color-mix(in_srgb,var(--lunaria-primary)_35%,transparent)] bg-[var(--lunaria-surface)] shadow-[0_0_48px_color-mix(in_srgb,var(--lunaria-primary)_25%,transparent)]"
        onMouseDown={(e) => e.stopPropagation()}
      >
        <div className="flex items-center gap-3 border-b border-white/5 px-4 py-3">
          <Search className="size-5 text-[var(--lunaria-secondary)]" />
          <input
            autoFocus
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={(e) => {
              if (e.key !== "Enter") return;
              e.preventDefault();
              const q = query.trim();
              if (!q) return;
              setMode("online");
              setOnlineNav("search");
              useAppStore.getState().setSearchQuery(q);
              void runSearchQuery(q);
              setOpen(false);
              setQuery("");
            }}
            placeholder="Search songs, playlists, commands…"
            className="w-full bg-transparent text-sm outline-none placeholder:text-[var(--lunaria-text-muted)]"
          />
          <kbd className="rounded-md border border-white/10 px-2 py-0.5 text-[10px] text-[var(--lunaria-text-muted)]">
            ESC
          </kbd>
        </div>
        <ul className="max-h-80 overflow-auto p-2">
          {results.length === 0 ? (
            <li className="px-3 py-6 text-center text-sm text-[var(--lunaria-text-muted)]">No matches</li>
          ) : (
            results.map((r, idx) => (
              <li key={`${r.kind}-${r.label}-${idx}`}>
                <button
                  type="button"
                  className="flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left hover:bg-white/5"
                  onClick={() => {
                    if (r.track) {
                      if (r.track.source === "local") setMode("local");
                      playTrack(r.track);
                    } else r.action?.();
                    setOpen(false);
                    setQuery("");
                  }}
                >
                  <Music2 className="size-4 text-[var(--lunaria-primary)]" />
                  <div className="min-w-0 flex-1">
                    <div className="truncate text-sm font-medium">{r.label}</div>
                    <div className="truncate text-xs text-[var(--lunaria-text-muted)]">
                      {r.kind}
                      {r.sub ? ` · ${r.sub}` : ""}
                    </div>
                  </div>
                  {r.track ? <Play className="size-4 opacity-60" /> : null}
                </button>
              </li>
            ))
          )}
        </ul>
      </div>
    </div>
  );
}