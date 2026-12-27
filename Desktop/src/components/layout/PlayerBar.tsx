import {
  Heart,
  ListMusic,
  Maximize2,
  Mic2,
  Pause,
  PictureInPicture2,
  Play,
  Repeat,
  Shuffle,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Volume2,
} from "lucide-react";
import { audioEngine } from "../../audio/audioEngine";
import { openMiniPlayer } from "../../services/onlineApi";
import { useAppStore } from "../../store/useAppStore";
import { formatDuration } from "../../utils/format";

export function PlayerBar() {
  const track = useAppStore((s) => s.currentTrack);
  const isPlaying = useAppStore((s) => s.isPlaying);
  const playbackTime = useAppStore((s) => s.playbackTime);
  const playbackDuration = useAppStore((s) => s.playbackDuration);
  const volume = useAppStore((s) => s.volume);
  const setVolume = useAppStore((s) => s.setVolume);
  const shuffle = useAppStore((s) => s.shuffle);
  const repeat = useAppStore((s) => s.repeat);
  const toggleShuffle = useAppStore((s) => s.toggleShuffle);
  const cycleRepeat = useAppStore((s) => s.cycleRepeat);
  const setIsPlaying = (v: boolean) => useAppStore.setState({ isPlaying: v });
  const setRightPanelTab = useAppStore((s) => s.setRightPanelTab);
  const setRightPanelOpen = useAppStore((s) => s.setRightPanelOpen);
  const setNowPlayingOpen = useAppStore((s) => s.setNowPlayingOpen);
  const toggleSave = useAppStore((s) => s.toggleSaveOnline);
  const saved = useAppStore((s) => s.savedOnline);
  const queue = useAppStore((s) => s.queue);

  const seek = (value: number) => audioEngine.seek(value);

  const next = () => {
    if (!track || queue.length < 2) return;
    const idx = queue.findIndex((q) => q.track.id === track.id);
  const nextIdx = (idx + 1) % queue.length;
    useAppStore.getState().playTrack(queue[nextIdx].track, queue.map((q) => q.track));
  };

  const prev = () => {
    if (playbackTime > 3) {
      seek(0);
      return;
    }
    if (!track || queue.length < 2) return;
    const idx = queue.findIndex((q) => q.track.id === track.id);
    const prevIdx = (idx - 1 + queue.length) % queue.length;
    useAppStore.getState().playTrack(queue[prevIdx].track, queue.map((q) => q.track));
  };

  const isSaved = track ? saved.some((t) => t.id === track.id) : false;

  return (
    <footer className="grid h-[84px] shrink-0 grid-cols-[1fr_2fr_1fr] items-center gap-2 border-t border-white/5 bg-[color-mix(in_srgb,var(--lunaria-deep)_55%,var(--lunaria-bg))] px-4">
      <div className="flex min-w-0 items-center gap-3">
        <button
          type="button"
          onClick={() => setNowPlayingOpen(true)}
          className="size-14 shrink-0 overflow-hidden rounded-md bg-[var(--lunaria-surface-variant)] shadow-lg"
        >
          {track?.thumbnailUrl ? (
            <img src={track.thumbnailUrl} alt="" className="size-full object-cover" />
          ) : (
            <div className="size-full bg-[linear-gradient(135deg,var(--lunaria-primary),var(--lunaria-deep))]" />
          )}
        </button>
        <div className="min-w-0">
          <div className="truncate text-sm font-semibold">{track?.title ?? "Nothing playing"}</div>
          <div className="truncate text-xs text-[var(--lunaria-text-muted)]">{track?.artist ?? "Select a track"}</div>
          {track?.source === "online" ? (
            <button
              type="button"
              onClick={() => track && toggleSave(track)}
              className="mt-0.5 inline-flex items-center gap-1 text-xs text-[var(--lunaria-text-muted)]"
            >
              <Heart className={`size-3.5 ${isSaved ? "fill-[var(--lunaria-neon-pink)] text-[var(--lunaria-neon-pink)]" : ""}`} />
              {isSaved ? "Saved" : "Save"}
            </button>
          ) : null}
        </div>
      </div>

      <div className="flex flex-col items-center gap-1">
        <TransportCluster
          isPlaying={isPlaying}
          shuffle={shuffle}
          repeat={repeat}
          onToggle={() => setIsPlaying(!isPlaying)}
          onPrev={prev}
          onNext={next}
          onShuffle={toggleShuffle}
          onRepeat={cycleRepeat}
        />
        <div className="flex w-full max-w-lg items-center gap-2 text-[10px] text-[var(--lunaria-text-muted)]">
          <span className="w-9 text-right">{formatDuration(playbackTime)}</span>
          <input
            type="range"
            min={0}
            max={playbackDuration > 0 ? playbackDuration : 100}
            step={0.1}
            value={Math.min(playbackTime, playbackDuration || playbackTime)}
            onChange={(e) => seek(Number(e.target.value))}
            className="h-1 flex-1 cursor-pointer appearance-none rounded-full bg-white/15 accent-[var(--lunaria-secondary)]"
          />
          <span className="w-9">{formatDuration(playbackDuration > 0 ? playbackDuration : 0)}</span>
        </div>
      </div>

      <div className="flex items-center justify-end gap-1">
        <GhostBtn
          title="Lyrics"
          onClick={() => {
            setRightPanelTab("lyrics");
            setRightPanelOpen(true);
          }}
        >
          <Mic2 className="size-4" />
        </GhostBtn>
        <GhostBtn
          title="Queue"
          onClick={() => {
            setRightPanelTab("queue");
            setRightPanelOpen(true);
          }}
        >
          <ListMusic className="size-4" />
        </GhostBtn>
        <GhostBtn title="Now Playing" onClick={() => setNowPlayingOpen(true)}>
          <Maximize2 className="size-4" />
        </GhostBtn>
      <GhostBtn title="Mini player" onClick={() => void openMiniPlayer()}>
        <PictureInPicture2 className="size-4" />
      </GhostBtn>
      <GhostBtn title="Equalizer" onClick={() => useAppStore.getState().setEqModalOpen(true)}>
        <SlidersHorizontal className="size-4" />
      </GhostBtn>
        <Volume2 className="size-4 text-[var(--lunaria-text-muted)]" />
        <input
          type="range"
          min={0}
          max={1}
          step={0.01}
          value={volume}
          onChange={(e) => {
            const v = Number(e.target.value);
            setVolume(v);
            audioEngine.setVolume(v);
          }}
          className="w-24 accent-[var(--lunaria-primary)]"
        />
      </div>
    </footer>
  );
}

function TransportCluster({
  isPlaying,
  shuffle,
  repeat,
  onToggle,
  onPrev,
  onNext,
  onShuffle,
  onRepeat,
}: {
  isPlaying: boolean;
  shuffle: boolean;
  repeat: string;
  onToggle: () => void;
  onPrev: () => void;
  onNext: () => void;
  onShuffle: () => void;
  onRepeat: () => void;
}) {
  return (
    <div className="flex items-center gap-3">
      <TransportBtn active={shuffle} onClick={onShuffle} label="Shuffle">
        <Shuffle className="size-4" />
      </TransportBtn>
      <TransportBtn onClick={onPrev} label="Previous">
        <SkipBack className="size-5" />
      </TransportBtn>
      <button
        type="button"
        onClick={onToggle}
        className="grid size-9 place-items-center rounded-full bg-[var(--lunaria-text)] text-[#080A15] hover:scale-105"
      >
        {isPlaying ? <Pause className="size-5" /> : <Play className="size-5 pl-0.5" />}
      </button>
      <TransportBtn onClick={onNext} label="Next">
        <SkipForward className="size-5" />
      </TransportBtn>
      <TransportBtn active={repeat !== "off"} onClick={onRepeat} label={`Repeat ${repeat}`}>
        <Repeat className="size-4" />
      </TransportBtn>
    </div>
  );
}

function TransportBtn({
  children,
  onClick,
  label,
  active,
}: {
  children: React.ReactNode;
  onClick: () => void;
  label: string;
  active?: boolean;
}) {
  return (
    <button
      type="button"
      aria-label={label}
      onClick={onClick}
      className={`grid size-8 place-items-center rounded-full text-[var(--lunaria-text-muted)] hover:text-[var(--lunaria-text)] ${active ? "text-[var(--lunaria-secondary)]" : ""}`}
    >
      {children}
    </button>
  );
}

function GhostBtn({
  children,
  title,
  onClick,
}: {
  children: React.ReactNode;
  title: string;
  onClick: () => void;
}) {
  return (
    <button type="button" title={title} onClick={onClick} className="grid size-8 place-items-center rounded-full hover:bg-white/10">
      {children}
    </button>
  );
}