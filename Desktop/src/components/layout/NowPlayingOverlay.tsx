import {
  Bookmark,
  ChevronDown,
  Disc3,
  Heart,
  ListMusic,
  Mic2,
  Pause,
  Play,
  Repeat,
  Repeat1,
  Shuffle,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  X,
} from "lucide-react";
import { resolveActiveLyric } from "@lunaria/core";
import { useEffect, useMemo, useRef, useState } from "react";
import { audioEngine } from "../../audio/audioEngine";
import { useAppStore } from "../../store/useAppStore";
import { formatDuration } from "../../utils/format";
import { LyricsOffsetBar, lyricsTrackKey } from "../ui/LyricsOffsetBar";
import { ShimmerLyrics } from "../ui/Shimmer";
import { CosmicParticles } from "../visuals/CosmicParticles";
import { NeonVisualizer } from "../visuals/NeonVisualizer";

type ViewMode = "art" | "disc";

const ICON_BTN =
  "np-icon-btn grid place-items-center rounded-full text-[var(--lunaria-text)] transition-transform duration-150 ease-[cubic-bezier(0.22,1,0.36,1)] hover:scale-110 hover:text-white";

export function NowPlayingOverlay() {
  const open = useAppStore((s) => s.nowPlayingOpen);
  if (!open) return null;
  return <NowPlayingBody />;
}

function NowPlayingBody() {
  const setOpen = useAppStore((s) => s.setNowPlayingOpen);
  const track = useAppStore((s) => s.currentTrack);
  const isPlaying = useAppStore((s) => s.isPlaying);
  const lyricsLoading = useAppStore((s) => s.lyricsLoading);
  const cycleVisualizerStyle = useAppStore((s) => s.cycleVisualizerStyle);
  const visualizerStyle = useAppStore((s) => s.visualizerStyle);
  const queue = useAppStore((s) => s.queue);
  const shuffle = useAppStore((s) => s.shuffle);
  const repeat = useAppStore((s) => s.repeat);
  const toggleShuffle = useAppStore((s) => s.toggleShuffle);
  const cycleRepeat = useAppStore((s) => s.cycleRepeat);
  const toggleSave = useAppStore((s) => s.toggleSaveOnline);
  const saved = useAppStore((s) => s.savedOnline);
  const [view, setView] = useState<ViewMode>("art");

  const next = () => {
    if (!track || queue.length < 2) return;
    const idx = queue.findIndex((q) => q.track.id === track.id);
    const nextIdx = (idx + 1) % queue.length;
    useAppStore.getState().playTrack(
      queue[nextIdx].track,
      queue.map((q) => q.track),
    );
  };

  const prev = () => {
    if (useAppStore.getState().playbackTime > 3) {
      audioEngine.seek(0);
      return;
    }
    if (!track || queue.length < 2) return;
    const idx = queue.findIndex((q) => q.track.id === track.id);
    const prevIdx = (idx - 1 + queue.length) % queue.length;
    useAppStore.getState().playTrack(
      queue[prevIdx].track,
      queue.map((q) => q.track),
    );
  };

  const isSaved = track ? saved.some((t) => t.id === track.id) : false;

  return (
    <div className="fixed inset-0 z-[60] flex flex-col overflow-hidden bg-[var(--lunaria-bg)]">
      <CosmicParticles />
      <NpGradients />
      <header className="relative z-10 flex items-center justify-between px-6 py-4">
        <button
          type="button"
          onClick={() => {
            if (view === "disc") setView("art");
            else setOpen(false);
          }}
          className={`${ICON_BTN} glass-panel size-12`}
          aria-label={view === "disc" ? "Art view" : "Close"}
        >
          {view === "disc" ? <Disc3 className="size-6" /> : <ChevronDown className="size-7" />}
        </button>
        <span className="text-xs font-bold tracking-[0.28em] text-[var(--lunaria-text-muted)]">NOW PLAYING</span>
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setView((v) => (v === "art" ? "disc" : "art"))}
            className={`${ICON_BTN} glass-panel size-12`}
            aria-label={view === "art" ? "Lyrics & vinyl" : "Artwork view"}
            title={view === "art" ? "Lyrics & vinyl" : "Artwork"}
          >
            {view === "art" ? <Mic2 className="size-6" /> : <Disc3 className="size-6" />}
          </button>
          <button
            type="button"
            onClick={cycleVisualizerStyle}
            className="glass-panel np-icon-btn rounded-full px-3 py-2 text-xs font-semibold capitalize hover:brightness-110"
          >
            {visualizerStyle.replace("_", " ")}
          </button>
          <button
            type="button"
            onClick={() => setOpen(false)}
            className={`${ICON_BTN} glass-panel size-12`}
            aria-label="Close"
          >
            <X className="size-6" />
          </button>
        </div>
      </header>

      <div className="relative z-10 flex min-h-0 flex-1 flex-col px-6 pb-5">
        <div key={view} className="np-visual-enter flex min-h-0 flex-1 flex-col">
          {view === "art" ? (
            <ArtVisualizerView
              track={track}
              shuffle={shuffle}
              repeat={repeat}
              isSaved={isSaved}
              onArtClick={() => setView("disc")}
              onToggleShuffle={toggleShuffle}
              onCycleRepeat={cycleRepeat}
              onToggleSave={() => track && toggleSave(track)}
            />
          ) : (
            <DiscLyricsView
              track={track}
              isPlaying={isPlaying}
              lyricsLoading={lyricsLoading}
              isSaved={isSaved}
              onDiscClick={() => setView("art")}
              onToggleSave={() => track && toggleSave(track)}
            />
          )}
        </div>

        <SeekBar />
        <NpControls
          isPlaying={isPlaying}
          shuffle={shuffle}
          repeat={repeat}
          isSaved={isSaved}
          isOnline={track?.source === "online"}
          view={view}
          onPrev={prev}
          onNext={next}
          onToggle={() => useAppStore.setState({ isPlaying: !isPlaying })}
          onShuffle={toggleShuffle}
          onRepeat={cycleRepeat}
          onToggleSave={() => track && toggleSave(track)}
          onToggleView={() => setView((v) => (v === "art" ? "disc" : "art"))}
          onQueue={() => {
            useAppStore.getState().setRightPanelTab("queue");
            useAppStore.getState().setRightPanelOpen(true);
            setOpen(false);
          }}
          onClose={() => setOpen(false)}
        />
      </div>
    </div>
  );
}

function ArtVisualizerView({
  track,
  shuffle,
  repeat,
  isSaved,
  onArtClick,
  onToggleShuffle,
  onCycleRepeat,
  onToggleSave,
}: {
  track: ReturnType<typeof useAppStore.getState>["currentTrack"];
  shuffle: boolean;
  repeat: "off" | "all" | "one";
  isSaved: boolean;
  onArtClick: () => void;
  onToggleShuffle: () => void;
  onCycleRepeat: () => void;
  onToggleSave: () => void;
}) {
  return (
    <>
      <button
        type="button"
        onClick={onArtClick}
        className="np-icon-btn mx-auto mb-3 size-[min(38vh,320px)] w-full max-w-sm overflow-hidden rounded-[28px] shadow-[0_0_48px_color-mix(in_srgb,var(--lunaria-primary)_40%,transparent)] ring-2 ring-[color-mix(in_srgb,var(--lunaria-primary)_55%,var(--lunaria-secondary))]"
      >
        {track?.thumbnailUrl ? (
          <img src={track.thumbnailUrl} alt="" className="size-full object-cover" loading="eager" decoding="async" />
        ) : (
          <div className="flex size-full items-center justify-center bg-[linear-gradient(135deg,var(--lunaria-primary),var(--lunaria-deep))] text-lg font-semibold">
            {track?.title ?? "Lunaria"}
          </div>
        )}
      </button>

      <div className="relative min-h-[160px] flex-1 overflow-hidden">
        <div className="pointer-events-none absolute inset-x-0 bottom-0 top-1">
          <NeonVisualizer />
        </div>
        <div className="relative z-10 flex h-full flex-col justify-evenly px-2 py-2">
          <div className="text-center">
            <h2
              className="text-[1.55rem] font-bold text-white"
              style={{ textShadow: "0 2px 14px rgba(0,0,0,0.92)" }}
            >
              {track?.title ?? "No track"}
            </h2>
            <p
              className="mt-1 text-base font-medium text-[var(--lunaria-text)]/90"
              style={{ textShadow: "0 2px 12px rgba(0,0,0,0.92)" }}
            >
              {track?.artist}
              {track?.album ? ` • ${track.album}` : ""}
            </p>
          </div>
          <UtilityIconRow
            shuffle={shuffle}
            repeat={repeat}
            isSaved={isSaved}
            isOnline={track?.source === "online"}
            onToggleShuffle={onToggleShuffle}
            onCycleRepeat={onCycleRepeat}
            onToggleSave={onToggleSave}
          />
        </div>
      </div>
    </>
  );
}

function UtilityIconRow({
  shuffle,
  repeat,
  isSaved,
  isOnline,
  onToggleShuffle,
  onCycleRepeat,
  onToggleSave,
}: {
  shuffle: boolean;
  repeat: "off" | "all" | "one";
  isSaved: boolean;
  isOnline: boolean;
  onToggleShuffle: () => void;
  onCycleRepeat: () => void;
  onToggleSave: () => void;
}) {
  const halo =
    "np-icon-btn grid size-12 place-items-center rounded-full bg-[#080A15]/56 ring-1 ring-white/10 hover:brightness-110";
  return (
    <div className="flex items-center justify-between gap-2 px-2">
      <button type="button" className={halo} onClick={onToggleShuffle} aria-label="Shuffle">
        <Shuffle className={`size-6 ${shuffle ? "text-[var(--lunaria-secondary)]" : "text-[var(--lunaria-text-muted)]"}`} />
      </button>
      <button type="button" className={halo} onClick={onCycleRepeat} aria-label="Repeat">
        {repeat === "one" ? (
          <Repeat1 className="size-6 text-[var(--lunaria-primary)]" />
        ) : (
          <Repeat className={`size-6 ${repeat === "all" ? "text-[var(--lunaria-secondary)]" : "text-[var(--lunaria-text-muted)]/55"}`} />
        )}
      </button>
      {isOnline ? (
        <button type="button" className={halo} onClick={onToggleSave} aria-label="Save">
          <Bookmark
            className={`size-6 ${isSaved ? "fill-[var(--lunaria-secondary)] text-[var(--lunaria-secondary)]" : "text-[var(--lunaria-text-muted)]"}`}
          />
        </button>
      ) : null}
      <button
        type="button"
        className={halo}
        onClick={() => useAppStore.getState().setEqModalOpen(true)}
        aria-label="Equalizer"
      >
        <SlidersHorizontal className="size-6 text-[var(--lunaria-secondary)]" />
      </button>
    </div>
  );
}

function DiscLyricsView({
  track,
  isPlaying,
  lyricsLoading,
  isSaved,
  onDiscClick,
  onToggleSave,
}: {
  track: ReturnType<typeof useAppStore.getState>["currentTrack"];
  isPlaying: boolean;
  lyricsLoading: boolean;
  isSaved: boolean;
  onDiscClick: () => void;
  onToggleSave: () => void;
}) {
  const playbackTime = useAppStore((s) => s.playbackTime);
  const lyricsLines = useAppStore((s) => s.lyricsLines);
  const lyricsSynced = useAppStore((s) => s.lyricsSynced);
  const seekToLyric = useAppStore((s) => s.seekToLyric);
  const offsets = useAppStore((s) => s.lyricsOffsetByTrack);
  const globalOffset = useAppStore((s) => s.lyricsOffsetMs);
  const lineRefs = useRef<(HTMLButtonElement | null)[]>([]);
  const scrollerRef = useRef<HTMLDivElement>(null);
  const trackKey = lyricsTrackKey(track?.source, track?.ref);
  const offsetMs = trackKey && trackKey in offsets ? offsets[trackKey] : globalOffset;

  const active = useMemo(() => {
    if (!lyricsSynced || lyricsLines.length === 0) return { index: -1, instrumental: false };
    return resolveActiveLyric(lyricsLines, playbackTime * 1000 + offsetMs);
  }, [lyricsLines, lyricsSynced, playbackTime, offsetMs]);

  useEffect(() => {
    if (active.instrumental || active.index < 0) return;
    const el = lineRefs.current[active.index];
    if (!el) return;
    el.scrollIntoView({ behavior: "smooth", block: "center" });
  }, [active.index, active.instrumental]);

  return (
    <div className="flex min-h-0 flex-1 flex-col items-center">
      <SpinningVinylDisc
        thumbnailUrl={track?.thumbnailUrl}
        title={track?.title}
        isPlaying={isPlaying}
        onClick={onDiscClick}
      />
      <div className="mt-3 flex w-full max-w-2xl items-center justify-center gap-2 px-2">
        <div className="min-w-0 flex-1 text-center">
          <p className="truncate text-xl font-bold text-[var(--lunaria-text)]">{track?.title}</p>
          <p className="truncate text-base text-[var(--lunaria-text-muted)]">{track?.artist}</p>
        </div>
        {track?.source === "online" ? (
          <button
            type="button"
            onClick={onToggleSave}
            className={`${ICON_BTN} size-11 bg-white/5`}
            aria-label="Save"
          >
            <Bookmark
              className={`size-6 ${isSaved ? "fill-[var(--lunaria-secondary)] text-[var(--lunaria-secondary)]" : "text-[var(--lunaria-text-muted)]"}`}
            />
          </button>
        ) : null}
      </div>
      <LyricsOffsetBar trackKey={trackKey} />
      <div
        ref={scrollerRef}
        className="lunaria-scroll relative mt-3 min-h-0 w-full max-w-2xl flex-1 overflow-auto px-4 text-center [scroll-behavior:smooth] [mask-image:linear-gradient(to_bottom,transparent,black_10%,black_90%,transparent)]"
      >
        {lyricsLoading ? (
          <ShimmerLyrics />
        ) : lyricsLines.length === 0 ? (
          <p className="py-8 text-lg text-[var(--lunaria-text-muted)]">No synced lyrics yet — try another track.</p>
        ) : (
          <>
            {lyricsLines.map((line, i) => {
              const isActive = lyricsSynced && i === active.index && !active.instrumental;
              const isGap = lyricsSynced && i === active.index && active.instrumental;
              const label = line.instrumental || !line.text.trim() ? "♪" : line.text;
              return (
                <button
                  key={`${line.timeMs}-${i}`}
                  ref={(el) => {
                    lineRefs.current[i] = el;
                  }}
                  type="button"
                  onClick={() => seekToLyric(Math.max(0, line.timeMs - offsetMs))}
                  className={`block w-full py-3.5 leading-snug transition-all duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${
                    isActive
                      ? "scale-[1.03] text-[1.85rem] font-bold text-white"
                      : isGap
                        ? "text-[1.6rem] text-[var(--lunaria-secondary)]/80"
                        : "text-[1.2rem] font-medium text-[var(--lunaria-text-muted)]/70 hover:text-[var(--lunaria-text)]"
                  }`}
                  style={
                    isActive
                      ? {
                          textShadow:
                            "0 0 22px color-mix(in srgb, var(--lunaria-secondary) 70%, transparent), 0 0 48px color-mix(in srgb, var(--lunaria-primary) 40%, transparent)",
                        }
                      : undefined
                  }
                >
                  {label}
                </button>
              );
            })}
          </>
        )}
      </div>
    </div>
  );
}

function SpinningVinylDisc({
  thumbnailUrl,
  title,
  isPlaying,
  onClick,
}: {
  thumbnailUrl?: string;
  title?: string;
  isPlaying: boolean;
  onClick: () => void;
}) {
  const discRef = useRef<HTMLButtonElement>(null);
  const angleRef = useRef(0);
  const playingRef = useRef(isPlaying);

  useEffect(() => {
    playingRef.current = isPlaying;
  }, [isPlaying]);

  useEffect(() => {
    let raf = 0;
    let last = performance.now();
    const tick = (now: number) => {
      const el = discRef.current;
      if (el && playingRef.current) {
        const dt = (now - last) / 1000;
        angleRef.current = (angleRef.current + (360 / 18) * dt) % 360;
        el.style.transform = `rotate(${angleRef.current}deg)`;
      }
      last = now;
      raf = requestAnimationFrame(tick);
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, []);

  return (
    <button
      type="button"
      ref={discRef}
      onClick={onClick}
      className="relative mx-auto size-52 shrink-0 rounded-full border-4 border-[color-mix(in_srgb,var(--lunaria-primary)_45%,#000)] bg-[radial-gradient(circle_at_50%_50%,#111_0%,#05070f_55%,#000_100%)] shadow-[0_0_32px_color-mix(in_srgb,var(--lunaria-primary)_30%,transparent)]"
      aria-label="Return to artwork view"
    >
      <div className="absolute inset-[18%] rounded-full border border-white/10 bg-[var(--lunaria-deep)]" />
      <div className="absolute inset-[30%] overflow-hidden rounded-full border-2 border-white/10">
        {thumbnailUrl ? (
          <img src={thumbnailUrl} alt="" className="size-full object-cover" />
        ) : (
          <div className="flex size-full items-center justify-center bg-[linear-gradient(135deg,var(--lunaria-primary),var(--lunaria-secondary))] text-xs font-semibold">
            {(title?.trim().charAt(0) || "L").toUpperCase()}
          </div>
        )}
      </div>
      <div className="absolute left-1/2 top-1/2 size-5 -translate-x-1/2 -translate-y-1/2 rounded-full bg-[#080A15]" />
    </button>
  );
}

function SeekBar() {
  const playbackTime = useAppStore((s) => s.playbackTime);
  const playbackDuration = useAppStore((s) => s.playbackDuration);
  const dur = playbackDuration > 0 ? playbackDuration : 0;
  return (
    <div className="relative z-10 mt-3 flex w-full max-w-xl items-center gap-3 self-center px-4 text-sm text-[var(--lunaria-text-muted)]">
      <span className="tabular-nums">{formatDuration(playbackTime)}</span>
      <input
        type="range"
        className="h-1.5 flex-1 accent-[var(--lunaria-secondary)]"
        min={0}
        max={dur || 100}
        step={0.1}
        value={Math.min(playbackTime, dur || playbackTime)}
        onChange={(e) => audioEngine.seek(Number(e.target.value))}
      />
      <span className="tabular-nums">{formatDuration(dur)}</span>
    </div>
  );
}

function NpGradients() {
  return (
    <>
      <div
        className="hero-ambient absolute inset-0 opacity-50"
        style={{
          background: `radial-gradient(ellipse 70% 50% at 50% 0%, color-mix(in srgb, var(--lunaria-primary) 28%, transparent), transparent)`,
        }}
      />
      <div className="pointer-events-none absolute inset-x-0 bottom-0 h-48 bg-gradient-to-t from-[#080A15] to-transparent" />
    </>
  );
}

function NpControls({
  isPlaying,
  shuffle,
  repeat,
  isSaved,
  isOnline,
  view,
  onPrev,
  onNext,
  onToggle,
  onShuffle,
  onRepeat,
  onToggleSave,
  onToggleView,
  onQueue,
  onClose,
}: {
  isPlaying: boolean;
  shuffle: boolean;
  repeat: "off" | "all" | "one";
  isSaved: boolean;
  isOnline: boolean;
  view: ViewMode;
  onPrev: () => void;
  onNext: () => void;
  onToggle: () => void;
  onShuffle: () => void;
  onRepeat: () => void;
  onToggleSave: () => void;
  onToggleView: () => void;
  onQueue: () => void;
  onClose: () => void;
}) {
  return (
    <div className="relative z-10 mt-4 flex flex-col items-center gap-3 self-center">
      <div className="glass-panel flex items-center gap-3 rounded-full px-5 py-3">
        <button
          type="button"
          onClick={onShuffle}
          className={`${ICON_BTN} size-12`}
          aria-label="Shuffle"
        >
          <Shuffle className={`size-6 ${shuffle ? "text-[var(--lunaria-secondary)]" : ""}`} />
        </button>
        <button type="button" onClick={onPrev} className={`${ICON_BTN} size-14`} aria-label="Previous">
          <SkipBack className="size-8" />
        </button>
        <button
          type="button"
          onClick={onToggle}
          className="np-icon-btn grid size-16 place-items-center rounded-full bg-[var(--lunaria-secondary)] text-[#080A15] shadow-[0_0_28px_color-mix(in_srgb,var(--lunaria-secondary)_55%,transparent)]"
          aria-label={isPlaying ? "Pause" : "Play"}
        >
          {isPlaying ? <Pause className="size-8" /> : <Play className="ml-0.5 size-8" />}
        </button>
        <button type="button" onClick={onNext} className={`${ICON_BTN} size-14`} aria-label="Next">
          <SkipForward className="size-8" />
        </button>
        <button type="button" onClick={onRepeat} className={`${ICON_BTN} size-12`} aria-label={`Repeat ${repeat}`}>
          {repeat === "one" ? (
            <Repeat1 className="size-6 text-[var(--lunaria-primary)]" />
          ) : (
            <Repeat className={`size-6 ${repeat === "all" ? "text-[var(--lunaria-secondary)]" : ""}`} />
          )}
        </button>
      </div>
      <div className="flex items-center gap-2">
        <button type="button" onClick={onToggleView} className={`${ICON_BTN} glass-panel size-11`} aria-label="Lyrics">
          {view === "art" ? <Mic2 className="size-5" /> : <Disc3 className="size-5" />}
        </button>
        {isOnline ? (
          <button type="button" onClick={onToggleSave} className={`${ICON_BTN} glass-panel size-11`} aria-label="Like">
            <Heart className={`size-5 ${isSaved ? "fill-[var(--lunaria-neon-pink)] text-[var(--lunaria-neon-pink)]" : ""}`} />
          </button>
        ) : null}
        <button type="button" onClick={onQueue} className={`${ICON_BTN} glass-panel size-11`} aria-label="Queue">
          <ListMusic className="size-5" />
        </button>
        <button type="button" onClick={onClose} className={`${ICON_BTN} glass-panel size-11`} aria-label="Close">
          <X className="size-5" />
        </button>
      </div>
    </div>
  );
}
