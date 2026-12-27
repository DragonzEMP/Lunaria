import type { Track } from "@lunaria/core";
import { Download, Pause, Play, Shuffle } from "lucide-react";
import { memo } from "react";
import { useAppStore } from "../../store/useAppStore";
import { timeGreeting } from "../../utils/greeting";

export function EqBars({ active }: { active: boolean }) {
  if (!active) return null;
  return (
    <span className="eq-bars inline-flex h-4 items-end gap-[2px]" aria-hidden>
      <span className="eq-bar" />
      <span className="eq-bar eq-bar-delay-1" />
      <span className="eq-bar eq-bar-delay-2" />
      <span className="eq-bar eq-bar-delay-3" />
    </span>
  );
}

export const Thumb = memo(function Thumb({ src, className = "" }: { src?: string; className?: string }) {
  return (
    <img
      src={src}
      alt=""
      className={className}
      loading="lazy"
      decoding="async"
      draggable={false}
    />
  );
});

export function OnlineHeroHeader({ subtitle }: { subtitle?: string }) {
  const greeting = timeGreeting();
  return (
    <div className="online-hero-glow relative overflow-hidden rounded-2xl border border-white/[0.08] bg-[color-mix(in_srgb,var(--lunaria-surface-variant)_70%,#080a15)] p-6">
      <HeroGlow />
      <p className="text-xs font-semibold uppercase tracking-[0.2em] text-[var(--lunaria-secondary)]/80">Online</p>
      <h1 className="mt-1 text-3xl font-bold tracking-tight md:text-4xl">
        {greeting}
        <span className="text-[var(--lunaria-text-muted)]"> — Lunaria</span>
      </h1>
      {subtitle ? <p className="mt-2 max-w-lg text-sm text-[var(--lunaria-text-muted)]">{subtitle}</p> : null}
    </div>
  );
}

function HeroGlow() {
  return (
    <div
      className="hero-ambient absolute -right-20 -top-24 h-56 w-56 rounded-full opacity-50"
      style={{
        background: `radial-gradient(circle, color-mix(in srgb, var(--lunaria-primary) 45%, transparent), transparent 70%)`,
      }}
    />
  );
}

function useActivePlayback(trackId: string) {
  const currentId = useAppStore((s) => s.currentTrack?.id);
  const isPlaying = useAppStore((s) => s.isPlaying);
  return { active: currentId === trackId, playing: currentId === trackId && isPlaying };
}

export const GlassQuickPickTile = memo(function GlassQuickPickTile({
  track,
  onPlay,
  onContext,
}: {
  track: Track;
  onPlay: () => void;
  onContext: (x: number, y: number, t: Track) => void;
}) {
  const { playing } = useActivePlayback(track.id);

  return (
    <button
      type="button"
      onClick={onPlay}
      onContextMenu={(e) => {
        e.preventDefault();
        onContext(e.clientX, e.clientY, track);
      }}
      className="neon-card-lift group relative flex items-center gap-3 rounded-xl border border-white/[0.08] bg-white/[0.05] p-2 text-left"
    >
      <div className="relative size-14 shrink-0 overflow-hidden rounded-lg">
        <Thumb src={track.thumbnailUrl} className="size-full object-cover" />
        <FabPlayPause isActive={playing} isCurrent={playing} />
      </div>
      <div className="min-w-0 flex-1">
        <div className="flex items-center gap-2">
          <span className="truncate text-sm font-semibold">{track.title}</span>
          <EqBars active={playing} />
        </div>
        <div className="truncate text-xs text-[var(--lunaria-text-muted)]">{track.artist}</div>
      </div>
    </button>
  );
});

export const NeonMixCard = memo(function NeonMixCard({
  track,
  onPlay,
  onContext,
}: {
  track: Track;
  onPlay: () => void;
  onContext: (x: number, y: number, t: Track) => void;
}) {
  const { playing } = useActivePlayback(track.id);

  return (
    <div
      className="neon-card-lift group relative rounded-xl border border-white/[0.06] bg-[var(--lunaria-surface-variant)] p-3"
      onContextMenu={(e) => {
        e.preventDefault();
        onContext(e.clientX, e.clientY, track);
      }}
    >
      <div className="relative overflow-hidden rounded-lg">
        <Thumb src={track.thumbnailUrl} className="aspect-square w-full object-cover" />
        <button
          type="button"
          onClick={onPlay}
          className="fab-rise absolute bottom-2 right-2 grid size-11 place-items-center rounded-full bg-[var(--lunaria-primary)] text-white"
          aria-label="Play"
        >
          {playing ? <Pause className="size-5" /> : <Play className="ml-0.5 size-5" />}
        </button>
      </div>
      <button type="button" onClick={onPlay} className="mt-2 truncate text-left text-sm font-semibold hover:underline">
        {track.title}
      </button>
      <div className="truncate text-xs text-[var(--lunaria-text-muted)]">{track.artist}</div>
    </div>
  );
});

export const NeonTrackCard = memo(function NeonTrackCard({
  track,
  onPlay,
  onContext,
}: {
  track: Track;
  onPlay: () => void;
  onContext: (x: number, y: number, t: Track) => void;
}) {
  const { playing } = useActivePlayback(track.id);

  return (
    <button
      type="button"
      onClick={onPlay}
      onContextMenu={(e) => {
        e.preventDefault();
        onContext(e.clientX, e.clientY, track);
      }}
      className="neon-card-lift group relative w-44 shrink-0 text-left"
    >
      <div className="relative overflow-hidden rounded-lg">
        <Thumb src={track.thumbnailUrl} className="aspect-square w-full object-cover" />
        <div className="fab-rise absolute bottom-2 right-2">
          <span className="grid size-10 place-items-center rounded-full bg-[var(--lunaria-primary)]">
            {playing ? <Pause className="size-4 text-white" /> : <Play className="ml-0.5 size-4 text-white" />}
          </span>
        </div>
      </div>
      <div className="mt-2 flex items-center gap-1.5">
        <span className="truncate text-sm font-semibold">{track.title}</span>
        <EqBars active={playing} />
      </div>
      <div className="truncate text-xs text-[var(--lunaria-text-muted)]">{track.artist}</div>
    </button>
  );
});

function FabPlayPause({ isActive, isCurrent }: { isActive: boolean; isCurrent: boolean }) {
  return (
    <span className="fab-rise absolute inset-0 flex items-center justify-center bg-black/35 opacity-0 transition group-hover:opacity-100">
      {isCurrent && isActive ? (
        <Pause className="size-6 text-[var(--lunaria-secondary)]" />
      ) : (
        <Play className="ml-0.5 size-6 text-[var(--lunaria-secondary)]" />
      )}
    </span>
  );
}

export type BrowseMood = {
  id: string;
  label: string;
  query: string;
  gradient: string;
};

export const BROWSE_MOODS: BrowseMood[] = [
  { id: "bangla", label: "Bangla", query: "bangla hits mix", gradient: "from-rose-500/80 to-violet-600/60" },
  { id: "hindi", label: "Hindi", query: "hindi bollywood mix", gradient: "from-orange-500/75 to-pink-600/55" },
  { id: "lofi", label: "Lo-Fi", query: "lo-fi hip hop study beats", gradient: "from-sky-500/70 to-indigo-700/55" },
  { id: "synth", label: "Synthwave", query: "synthwave retrowave mix", gradient: "from-fuchsia-500/75 to-cyan-500/50" },
  { id: "gaming", label: "Gaming OST", query: "video game soundtrack epic", gradient: "from-emerald-500/70 to-teal-700/55" },
  { id: "rock", label: "Rock", query: "alternative rock anthems", gradient: "from-red-600/70 to-amber-700/50" },
  { id: "chill", label: "Chill", query: "chill vibes playlist", gradient: "from-violet-500/65 to-blue-600/50" },
  { id: "workout", label: "Workout", query: "workout hype edm mix", gradient: "from-lime-500/70 to-orange-600/55" },
];

export const MoodBrowseGrid = memo(function MoodBrowseGrid({ onPick }: { onPick: (query: string) => void }) {
  return (
    <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-4">
      {BROWSE_MOODS.map((m) => (
        <button
          key={m.id}
          type="button"
          onClick={() => onPick(m.query)}
          className={`neon-card-lift relative overflow-hidden rounded-2xl border border-white/10 bg-gradient-to-br ${m.gradient} p-5 text-left font-bold`}
        >
          <span className="relative z-10 text-lg">{m.label}</span>
          <span className="relative z-10 mt-1 block text-xs font-normal text-white/80">Browse →</span>
        </button>
      ))}
    </div>
  );
});

export const CollectionHero = memo(function CollectionHero({
  title,
  subtitle,
  tracks,
  onPlayAll,
  onShuffle,
  onDownloadAll,
  downloading,
}: {
  title: string;
  subtitle: string;
  tracks: Track[];
  onPlayAll: () => void;
  onShuffle: () => void;
  onDownloadAll: () => void;
  downloading?: boolean;
}) {
  const covers = tracks.slice(0, 4);
  const pad = Math.max(0, 4 - covers.length);

  return (
    <section className="relative mb-8 overflow-hidden rounded-2xl border border-white/[0.08] bg-[var(--lunaria-surface-variant)] p-6 md:p-8">
      <div
        className="hero-ambient absolute inset-0 opacity-35"
        style={{
          background: `radial-gradient(ellipse 80% 60% at 20% 0%, color-mix(in srgb, var(--lunaria-primary) 35%, transparent), transparent 65%)`,
        }}
      />
      <div className="relative flex flex-col gap-6 md:flex-row md:items-end">
        <CoverMosaic covers={covers} pad={pad} />
        <div className="min-w-0 flex-1">
          <p className="text-xs font-semibold uppercase tracking-wider text-[var(--lunaria-secondary)]">Collection</p>
          <h1 className="mt-1 text-3xl font-bold md:text-4xl">{title}</h1>
          <p className="mt-2 text-sm text-[var(--lunaria-text-muted)]">{subtitle}</p>
          <div className="mt-5 flex flex-wrap items-center gap-2">
            <button
              type="button"
              disabled={!tracks.length}
              onClick={onPlayAll}
              className="inline-flex items-center gap-2 rounded-full bg-[var(--lunaria-secondary)] px-6 py-2.5 text-sm font-bold text-[#080A15] hover:brightness-110 disabled:opacity-40"
            >
              <Play className="size-4 fill-current" /> Play
            </button>
            <button
              type="button"
              disabled={!tracks.length}
              onClick={onShuffle}
              className="inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/5 px-5 py-2.5 text-sm font-semibold hover:border-[var(--lunaria-primary)]"
            >
              <Shuffle className="size-4" /> Shuffle
            </button>
            <button
              type="button"
              disabled={!tracks.length || downloading}
              onClick={onDownloadAll}
              className="inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/5 px-5 py-2.5 text-sm font-semibold hover:border-[var(--lunaria-primary)] disabled:opacity-40"
            >
              <Download className="size-4" /> {downloading ? "Downloading…" : "Download All"}
            </button>
          </div>
        </div>
      </div>
    </section>
  );
});

function CoverMosaic({ covers, pad }: { covers: Track[]; pad: number }) {
  return (
    <div className="grid h-36 w-36 shrink-0 grid-cols-2 grid-rows-2 gap-1 overflow-hidden rounded-xl ring-1 ring-white/10 md:h-44 md:w-44">
      {covers.map((t) => (
        <Thumb key={t.id} src={t.thumbnailUrl} className="size-full object-cover" />
      ))}
      {Array.from({ length: pad }, (_, i) => (
        <div
          key={`pad-${i}`}
          className="size-full bg-[linear-gradient(135deg,var(--lunaria-primary),var(--lunaria-deep))]"
        />
      ))}
    </div>
  );
}

export const SearchResultRow = memo(function SearchResultRow({
  track,
  onPlay,
  onContext,
}: {
  track: Track;
  onPlay: () => void;
  onContext: (x: number, y: number, t: Track) => void;
}) {
  const { playing } = useActivePlayback(track.id);

  return (
    <div className="w-full">
      <button
        type="button"
        onClick={onPlay}
        onContextMenu={(e) => {
          e.preventDefault();
          onContext(e.clientX, e.clientY, track);
        }}
        className={`flex w-full items-center gap-3 rounded-lg px-2 py-2 transition hover:bg-white/5 ${playing ? "bg-white/[0.07]" : ""}`}
      >
        <Thumb src={track.thumbnailUrl} className="size-12 rounded-md object-cover" />
        <div className="min-w-0 flex-1 text-left">
          <div className="flex items-center gap-2 truncate font-medium">
            {track.title}
            <EqBars active={playing} />
          </div>
          <div className="truncate text-xs text-[var(--lunaria-text-muted)]">{track.artist}</div>
        </div>
      </button>
    </div>
  );
});