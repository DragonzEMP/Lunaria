import { RefreshCw } from "lucide-react";
import { useHomeFeed } from "../../hooks/useHomeFeed";
import {
  GlassQuickPickTile,
  NeonMixCard,
  NeonTrackCard,
  OnlineHeroHeader,
} from "../../components/ui/OnlineUi";
import { ShimmerCardGrid } from "../../components/ui/Shimmer";
import { MOOD_CHIPS, type MoodChip } from "../../services/homeFeed";
import { useAppStore } from "../../store/useAppStore";

export function OnlineHomeView() {
  const { refresh, loadMore } = useHomeFeed();
  const playTrack = useAppStore((s) => s.playTrack);
  const openContextMenu = useAppStore((s) => s.openContextMenu);
  const setHomeMood = useAppStore((s) => s.setHomeMood);
  const mood = useAppStore((s) => s.homeMood);
  const loading = useAppStore((s) => s.homeLoading);
  const error = useAppStore((s) => s.homeError);
  const quick = useAppStore((s) => s.homeQuickPicks);
  const seedQuery = useAppStore((s) => s.homeSeedQuery);
  const seedTracks = useAppStore((s) => s.homeSeedTracks);
  const taste = useAppStore((s) => s.homeTasteTracks);
  const overflow = useAppStore((s) => s.homeOverflow);
  const tools = useAppStore((s) => s.onlineTools);

  const jumpBack = [...seedTracks, ...quick].slice(0, 8);
  const quickGrid = quick.length >= 6 ? quick.slice(0, 8) : jumpBack.slice(0, 8);

  return (
    <div className="lunaria-scroll space-y-10 p-6 pb-10">
      {tools && !tools.ready ? (
        <div className="rounded-xl border border-amber-400/30 bg-amber-400/10 px-4 py-3 text-sm text-amber-100">
          Online tools missing: {!tools.ytdlp.available ? "yt-dlp " : ""}
          {!tools.ffmpeg.available ? "ffmpeg " : ""}— install and add to PATH or place in{" "}
          <code className="text-xs">src-tauri/resources/bin/</code>
        </div>
      ) : null}

      <section className="space-y-4">
        <OnlineHeroHeader subtitle="Quick picks tuned to your searches, saves, and mood." />
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-sm font-semibold uppercase tracking-wider text-[var(--lunaria-text-muted)]">Quick Picks</h2>
          <button
            type="button"
            onClick={() => void refresh()}
            className="inline-flex items-center gap-2 rounded-full border border-white/10 px-3 py-1.5 text-xs hover:bg-white/5"
          >
            <RefreshCw className={`size-3.5 ${loading ? "animate-spin" : ""}`} /> Refresh
          </button>
        </div>
        {error ? <p className="text-sm text-red-300">{error}</p> : null}
        {loading && !quickGrid.length ? (
          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-4">
            {Array.from({ length: 8 }, (_, i) => (
              <div key={i} className="h-[4.5rem] rounded-xl bg-white/[0.04]" />
            ))}
          </div>
        ) : (
          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-4">
            {quickGrid.map((t) => (
              <GlassQuickPickTile
                key={t.id}
                track={t}
                onPlay={() => playTrack(t)}
                onContext={openContextMenu}
              />
            ))}
          </div>
        )}
      </section>

      {jumpBack.length > 0 ? (
        <section>
          <div className="mb-3">
            <h2 className="text-lg font-semibold tracking-tight">Jump Back In</h2>
            <p className="text-sm text-[var(--lunaria-text-muted)]">Picks from recent discovery</p>
          </div>
          <div className="flex gap-4 overflow-x-auto pb-2">
            {jumpBack.map((t) => (
              <NeonTrackCard key={t.id} track={t} onPlay={() => playTrack(t)} onContext={openContextMenu} />
            ))}
          </div>
        </section>
      ) : null}

      <section>
        <h2 className="mb-3 text-lg font-semibold tracking-tight">Mood & genre</h2>
        <div className="flex flex-wrap gap-2">
          {MOOD_CHIPS.map((chip) => (
            <button
              key={chip}
              type="button"
              onClick={() => setHomeMood(chip as MoodChip)}
              className={`rounded-full border px-4 py-1.5 text-sm transition ${
                mood === chip
                  ? "border-[var(--lunaria-secondary)] bg-white/10 shadow-[0_0_16px_color-mix(in_srgb,var(--lunaria-secondary)_20%,transparent)]"
                  : "border-white/10 bg-[var(--lunaria-surface-variant)]/60 hover:border-white/20"
              }`}
            >
              {chip}
            </button>
          ))}
        </div>
      </section>

      {seedQuery ? (
        <section>
          <h2 className="mb-3 text-lg font-semibold tracking-tight">Because you searched “{seedQuery}”</h2>
          {loading && !seedTracks.length ? (
            <ShimmerCardGrid count={4} />
          ) : (
            <div className="grid grid-cols-2 gap-3 md:grid-cols-3 lg:grid-cols-4">
              {seedTracks.map((t) => (
                <NeonMixCard key={t.id} track={t} onPlay={() => playTrack(t)} onContext={openContextMenu} />
              ))}
            </div>
          )}
        </section>
      ) : null}

      <section>
        <h2 className="mb-3 text-lg font-semibold tracking-tight">Made for your taste</h2>
        {loading && !taste.length ? (
          <ShimmerCardGrid count={8} />
        ) : (
          <div className="grid grid-cols-2 gap-3 md:grid-cols-3 lg:grid-cols-4">
            {taste.map((t) => (
              <NeonMixCard key={t.id} track={t} onPlay={() => playTrack(t)} onContext={openContextMenu} />
            ))}
          </div>
        )}
        {overflow.length > 0 ? (
          <button
            type="button"
            onClick={loadMore}
            className="mt-4 rounded-full border border-[color-mix(in_srgb,var(--lunaria-secondary)_40%,transparent)] px-5 py-2 text-sm font-medium hover:bg-white/5"
          >
            Show More
          </button>
        ) : null}
      </section>
    </div>
  );
}