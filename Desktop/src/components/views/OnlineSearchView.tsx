import { Loader2, Search, Sparkles } from "lucide-react";
import { dismissSearchSuggestions, runSearchQuery, useSearchDebounce } from "../../hooks/useSearchDebounce";
import { MoodBrowseGrid, SearchResultRow } from "../../components/ui/OnlineUi";
import { ShimmerListRows } from "../../components/ui/Shimmer";
import { useAppStore } from "../../store/useAppStore";

export function OnlineSearchView() {
  useSearchDebounce();
  const query = useAppStore((s) => s.searchQuery);
  const setQuery = useAppStore((s) => s.setSearchQuery);
  const suggestions = useAppStore((s) => s.searchSuggestions);
  const results = useAppStore((s) => s.searchResults);
  const loading = useAppStore((s) => s.searchLoading);
  const history = useAppStore((s) => s.searchHistory);
  const playTrack = useAppStore((s) => s.playTrack);
  const openContextMenu = useAppStore((s) => s.openContextMenu);

  const showBrowse = !results.length && !loading && !query.trim();

  const runMood = (q: string) => {
    setQuery(q);
    void runSearchQuery(q);
  };

  return (
    <div className="lunaria-scroll p-6 pb-10">
      <h1 className="mb-1 flex items-center gap-2 text-2xl font-bold tracking-tight">
        <Search className="size-6 text-[var(--lunaria-secondary)]" /> Search
      </h1>
      <p className="mb-4 text-sm text-[var(--lunaria-text-muted)]">Find tracks, explore moods, build your queue.</p>

      <div className="relative max-w-2xl">
        <input
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          onKeyDown={(e) => {
            if (e.key !== "Enter") return;
            e.preventDefault();
            e.stopPropagation();
            dismissSearchSuggestions();
            void runSearchQuery(query);
          }}
          placeholder="Search songs, artists, videos…"
          className="w-full rounded-xl border border-white/10 bg-[var(--lunaria-surface-variant)]/80 px-4 py-3 text-sm outline-none transition focus:border-[var(--lunaria-primary)] focus:shadow-[0_0_0_3px_color-mix(in_srgb,var(--lunaria-primary)_20%,transparent)]"
        />
        {loading ? <Loader2 className="absolute right-3 top-3 size-5 animate-spin opacity-60" /> : null}
        {suggestions.length > 0 && query.trim() && !loading ? (
          <ul className="lunaria-scroll absolute z-10 mt-1 max-h-64 w-full overflow-auto rounded-xl border border-white/10 bg-[var(--lunaria-surface)] py-1 shadow-xl">
            {suggestions.map((s) => (
              <li key={s}>
                <button
                  type="button"
                  className="w-full px-4 py-2 text-left text-sm hover:bg-white/5"
                  onClick={() => {
                    dismissSearchSuggestions();
                    setQuery(s);
                    void runSearchQuery(s);
                  }}
                >
                  {s}
                </button>
              </li>
            ))}
          </ul>
        ) : null}
      </div>

      {showBrowse ? (
        <div className="mt-10">
          <h2 className="mb-1 flex items-center gap-2 text-lg font-semibold">
            <Sparkles className="size-5 text-[var(--lunaria-primary)]" /> Browse by mood
          </h2>
          <p className="mb-4 text-sm text-[var(--lunaria-text-muted)]">Tap a vibe to start listening instantly.</p>
          <MoodBrowseGrid onPick={runMood} />
        </div>
      ) : null}

      {!results.length && history.length > 0 && !query.trim() ? (
        <div className="mt-8">
          <h2 className="mb-2 text-xs font-semibold uppercase tracking-wider text-[var(--lunaria-text-muted)]">Recent searches</h2>
          <div className="flex flex-wrap gap-2">
            {history.slice(0, 12).map((h) => (
              <button
                key={h}
                type="button"
                onClick={() => {
                  setQuery(h);
                  void runSearchQuery(h);
                }}
                className="rounded-full border border-white/10 px-3 py-1 text-xs transition hover:border-[var(--lunaria-secondary)]"
              >
                {h}
              </button>
            ))}
          </div>
        </div>
      ) : null}

      {loading && query.trim() ? <div className="mt-8"><ShimmerListRows count={8} /></div> : null}

      <ul className="mt-6 space-y-1">
        {results.map((t) => (
          <li key={t.id}>
            <SearchResultRow track={t} onPlay={() => playTrack(t)} onContext={openContextMenu} />
          </li>
        ))}
      </ul>
    </div>
  );
}