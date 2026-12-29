import { resolveActiveLyric } from "@lunaria/core";
import { memo, useMemo } from "react";
import { GripVertical, ListMusic, Mic2, X } from "lucide-react";
import { useAppStore } from "../../store/useAppStore";
import { formatDuration } from "../../utils/format";
import { LyricsOffsetBar, lyricsTrackKey } from "../ui/LyricsOffsetBar";
import { EqBars } from "../ui/OnlineUi";
import { ShimmerLyrics } from "../ui/Shimmer";

export function RightPanel() {
  const open = useAppStore((s) => s.rightPanelOpen);
  const tab = useAppStore((s) => s.rightPanelTab);
  const setOpen = useAppStore((s) => s.setRightPanelOpen);
  const setTab = useAppStore((s) => s.setRightPanelTab);

  if (!open) return null;

  return (
    <aside className="flex w-[300px] shrink-0 flex-col border-l border-white/5 bg-[var(--lunaria-surface)]/80 lunaria-scroll">
      <div className="flex items-center justify-between border-b border-white/5 px-3 py-2">
        <div className="flex gap-1 rounded-lg bg-white/5 p-0.5 text-xs">
          <TabBtn active={tab === "queue"} onClick={() => setTab("queue")}>
            <ListMusic className="size-3.5" /> Queue
          </TabBtn>
          <TabBtn active={tab === "lyrics"} onClick={() => setTab("lyrics")}>
            <Mic2 className="size-3.5" /> Lyrics
          </TabBtn>
        </div>
        <button type="button" onClick={() => setOpen(false)} className="rounded p-1 hover:bg-white/10">
          <X className="size-4" />
        </button>
      </div>
      {tab === "queue" ? <QueueList /> : <LyricsPanel />}
    </aside>
  );
}

const QueueList = memo(function QueueList() {
  const queue = useAppStore((s) => s.queue);
  const currentId = useAppStore((s) => s.currentTrack?.id);
  const isPlaying = useAppStore((s) => s.isPlaying);
  const queueRemove = useAppStore((s) => s.queueRemove);
  const queueMove = useAppStore((s) => s.queueMove);

  return (
    <ul className="lunaria-scroll flex-1 overflow-auto p-2 text-sm">
      {queue.length === 0 ? (
        <li className="p-4 text-center text-[var(--lunaria-text-muted)]">Queue empty</li>
      ) : (
        queue.map((item, index) => (
          <QueueRow
            key={item.id}
            id={item.id}
            title={item.track.title}
            artist={item.track.artist}
            durationMs={item.track.durationMs}
            active={currentId === item.track.id}
            playing={currentId === item.track.id && isPlaying}
            index={index}
            last={index >= queue.length - 1}
            onMoveUp={() => queueMove(index, index - 1)}
            onMoveDown={() => queueMove(index, index + 1)}
            onRemove={() => queueRemove(item.id)}
          />
        ))
      )}
    </ul>
  );
});

const QueueRow = memo(function QueueRow({
  title,
  artist,
  durationMs,
  active,
  playing,
  index,
  last,
  onMoveUp,
  onMoveDown,
  onRemove,
}: {
  id: string;
  title: string;
  artist: string;
  durationMs: number;
  active: boolean;
  playing: boolean;
  index: number;
  last: boolean;
  onMoveUp: () => void;
  onMoveDown: () => void;
  onRemove: () => void;
}) {
  return (
    <li className={`mb-1 flex items-center gap-2 rounded-lg px-2 py-2 ${active ? "bg-white/10" : "hover:bg-white/5"}`}>
      <GripVertical className="size-4 shrink-0 cursor-grab opacity-40" />
      <div className="flex flex-col text-[10px] text-[var(--lunaria-text-muted)]">
        <button type="button" disabled={index === 0} onClick={onMoveUp}>
          ▲
        </button>
        <button type="button" disabled={last} onClick={onMoveDown}>
          ▼
        </button>
      </div>
      <div className="min-w-0 flex-1">
        <div className="flex items-center gap-2 truncate font-medium">
          {title}
          <EqBars active={playing} />
        </div>
        <div className="truncate text-xs text-[var(--lunaria-text-muted)]">
          {artist} · {formatDuration(durationMs / 1000)}
        </div>
      </div>
      <button
        type="button"
        onClick={onRemove}
        className="rounded px-1 text-xs text-[var(--lunaria-text-muted)] hover:text-red-300"
      >
        ✕
      </button>
    </li>
  );
});

function LyricsPanel() {
  const playbackTime = useAppStore((s) => s.playbackTime);
  const demoLyrics = useAppStore((s) => s.lyricsLines);
  const lyricsSynced = useAppStore((s) => s.lyricsSynced);
  const lyricsLoading = useAppStore((s) => s.lyricsLoading);
  const seekToLyric = useAppStore((s) => s.seekToLyric);
  const track = useAppStore((s) => s.currentTrack);
  const offsets = useAppStore((s) => s.lyricsOffsetByTrack);
  const globalOffset = useAppStore((s) => s.lyricsOffsetMs);
  const trackKey = lyricsTrackKey(track?.source, track?.ref);
  const offsetMs = trackKey && trackKey in offsets ? offsets[trackKey] : globalOffset;

  const active = useMemo(() => {
    if (!lyricsSynced || demoLyrics.length === 0) return { index: -1, instrumental: false };
    return resolveActiveLyric(demoLyrics, playbackTime * 1000 + offsetMs);
  }, [demoLyrics, lyricsSynced, playbackTime, offsetMs]);

  return (
    <div className="lunaria-scroll flex-1 overflow-auto p-4">
      <p className="mb-1 text-xs text-[var(--lunaria-text-muted)]">
        {lyricsLoading ? "Loading from LRCLIB…" : lyricsSynced ? "LRCLIB synced lyrics" : "Plain lyrics"}
      </p>
      <LyricsOffsetBar trackKey={trackKey} />
      {lyricsLoading ? (
        <ShimmerLyrics />
      ) : (
        <ul className="space-y-3">
          {demoLyrics.map((line, i) => {
            const isActive = lyricsSynced && i === active.index && !active.instrumental;
            const label = line.instrumental || !line.text.trim() ? "♪" : line.text;
            return (
              <li key={`${line.timeMs}-${i}`}>
                <button
                  type="button"
                  onClick={() => seekToLyric(Math.max(0, line.timeMs - offsetMs))}
                  className={`text-left text-sm transition ${isActive ? "text-xl font-bold text-[var(--lunaria-secondary)]" : "text-[var(--lunaria-text-muted)] hover:text-[var(--lunaria-text)]"}`}
                >
                  {label}
                </button>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}

function TabBtn({
  active,
  onClick,
  children,
}: {
  active: boolean;
  onClick: () => void;
  children: React.ReactNode;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`inline-flex items-center gap-1 rounded-md px-2 py-1 ${active ? "bg-[var(--lunaria-surface-variant)]" : ""}`}
    >
      {children}
    </button>
  );
}