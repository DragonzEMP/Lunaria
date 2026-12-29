import { formatLyricsOffset, LYRICS_OFFSET_STEP_MS } from "@lunaria/core";
import { Minus, Plus } from "lucide-react";
import { useAppStore } from "../../store/useAppStore";

export function LyricsOffsetBar({ trackKey }: { trackKey: string }) {
  const offsets = useAppStore((s) => s.lyricsOffsetByTrack);
  const global = useAppStore((s) => s.lyricsOffsetMs);
  const nudge = useAppStore((s) => s.nudgeLyricsOffset);
  const offset = trackKey && trackKey in offsets ? offsets[trackKey] : global;
  if (!trackKey) return null;
  return (
    <div className="flex items-center justify-center gap-2 py-1 text-[11px] text-[var(--lunaria-text-muted)]">
      <button
        type="button"
        onClick={() => nudge(trackKey, -LYRICS_OFFSET_STEP_MS)}
        className="grid size-7 place-items-center rounded-full border border-white/10 bg-white/5 hover:bg-white/10"
        aria-label="Nudge lyrics earlier"
        title="−0.5s"
      >
        <Minus className="size-3.5" />
      </button>
      <span className="min-w-[4.5rem] text-center tabular-nums" title="Lyrics sync offset">
        {formatLyricsOffset(offset)}
      </span>
      <button
        type="button"
        onClick={() => nudge(trackKey, LYRICS_OFFSET_STEP_MS)}
        className="grid size-7 place-items-center rounded-full border border-white/10 bg-white/5 hover:bg-white/10"
        aria-label="Nudge lyrics later"
        title="+0.5s"
      >
        <Plus className="size-3.5" />
      </button>
    </div>
  );
}

export function lyricsTrackKey(source?: string, ref?: string): string {
  if (!source || !ref) return "";
  return `${source}:${ref}`;
}
