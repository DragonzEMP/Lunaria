import { RefreshCw } from "lucide-react";
import { useHomeFeed } from "../../hooks/useHomeFeed";
import {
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
  const jumpBack = useAppStore((s) => s.homeJumpBack);
  const becauseLabel = useAppStore((s) => s.homeBecauseLabel);
  const becauseTracks = useAppStore((s) => s.homeBecauseTracks);
  const madeForYou = useAppStore((s) => s.homeMadeForYou);
  const trending = useAppStore((s) => s.homeTrending);
  const overflow = useAppStore((s) => s.homeOverflow);
  const tools = useAppStore((s) => s.onlineTools);

  const hasRows = jumpBack.length + becauseTracks.length + madeForYou.length + trending.length > 0;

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
        <OnlineHeroHeader subtitle="A bigger mix from your plays, saves, playlists, and searches." />
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-sm font-semibold uppercase tracking-wider text-[var(--lunaria-text-muted)]">
            For You
          </h2>
          <button
            type="button"
            onClick={() => void refresh()}
            className="inline-flex items-center gap-2 rounded-full border border-white/10 px-3 py-1.5 text-xs hover:bg-white/5"
          >
            <RefreshCw className={`size-3.5 ${loading ? "animate-spin" : ""}`} /> Shuffle / Refresh
          </button>
        </div>
        {error ? <p className="text-sm text-red-300">{error}</p> : null}
      </section>

      {jumpBack.length > 0 ? (
        <section>
          <div className="mb-3">
            <h2 className="text-lg font-semibold tracking-tight">Jump Back In</h2>
            <p className="text-sm text-[var(--lunaria-text-muted)]">Recent plays and saved favorites</p>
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

      {becauseLabel || becauseTracks.length ? (
        <section>
          <h2 className="mb-3 text-lg font-semibold tracking-tight">
            Because you listened to {becauseLabel ? `“${becauseLabel}”` : "your mix"}
          </h2>
          {loading && !becauseTracks.length ? (
            <ShimmerCardGrid count={4} />
          ) : (
            <div className="flex gap-4 overflow-x-auto pb-2">
              {becauseTracks.map((t) => (
                <NeonTrackCard key={t.id} track={t} onPlay={() => playTrack(t)} onContext={openContextMenu} />
              ))}
            </div>
          )}
        </section>
      ) : null}

      <section>
        <h2 className="mb-3 text-lg font-semibold tracking-tight">Made For You</h2>
        {loading && !madeForYou.length ? (
          <ShimmerCardGrid count={8} />
        ) : (
          <div className="grid grid-cols-2 gap-3 md:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5">
            {madeForYou.map((t) => (
              <NeonMixCard key={t.id} track={t} onPlay={() => playTrack(t)} onContext={openContextMenu} />
            ))}
          </div>
        )}
        {overflow.length > 0 || madeForYou.length > 0 ? (
          <button
            type="button"
            onClick={loadMore}
            className="mt-4 rounded-full border border-[color-mix(in_srgb,var(--lunaria-secondary)_40%,transparent)] px-5 py-2 text-sm font-medium hover:bg-white/5"
          >
            Show More
          </button>
        ) : null}
      </section>

      <section>
        <h2 className="mb-3 text-lg font-semibold tracking-tight">
          {mood === "All" ? "Trending / Explore" : `Explore · ${mood}`}
        </h2>
        {loading && !trending.length && !hasRows ? (
          <ShimmerCardGrid count={6} />
        ) : (
          <div className="flex gap-4 overflow-x-auto pb-2">
            {trending.map((t) => (
              <NeonTrackCard key={t.id} track={t} onPlay={() => playTrack(t)} onContext={openContextMenu} />
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
