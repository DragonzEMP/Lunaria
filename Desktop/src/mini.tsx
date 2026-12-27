import { Pause, Play, SkipBack, SkipForward, X } from "lucide-react";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { createRoot } from "react-dom/client";
import { useState } from "react";
import { emitMiniControl, useMiniPlayerBridgeMini, type PlaybackSnapshot } from "./hooks/useMiniPlayerBridge";
import "./index.css";

function MiniPlayer() {
  const [snap, setSnap] = useState<PlaybackSnapshot>({ track: null, isPlaying: false });
  useMiniPlayerBridgeMini(setSnap);

  const { track, isPlaying } = snap;
  const close = () => void getCurrentWindow().close();

  return (
    <div className="flex h-screen items-center gap-3 bg-[var(--lunaria-bg)] px-3 text-[var(--lunaria-text)]">
      <div
        className={`size-14 shrink-0 overflow-hidden rounded-full border-2 border-[var(--lunaria-primary)]/50 ${isPlaying ? "vinyl-spin" : "vinyl-spin paused"}`}
      >
        {track?.thumbnailUrl ? (
          <img src={track.thumbnailUrl} alt="" className="size-full object-cover" />
        ) : (
          <div className="size-full bg-gradient-to-br from-[var(--lunaria-primary)] to-[var(--lunaria-deep)]" />
        )}
      </div>
      <div className="min-w-0 flex-1">
        <div className="truncate text-sm font-semibold">{track?.title ?? "Lunaria"}</div>
        <div className="truncate text-xs text-[var(--lunaria-text-muted)]">{track?.artist ?? "—"}</div>
      </div>
      <div className="flex items-center gap-1">
        <MiniBtn label="Previous" onClick={() => emitMiniControl("prev")}>
          <SkipBack className="size-4" />
        </MiniBtn>
        <MiniBtn label="Play" onClick={() => emitMiniControl("toggle")}>
          {isPlaying ? <Pause className="size-4" /> : <Play className="size-4" />}
        </MiniBtn>
        <MiniBtn label="Next" onClick={() => emitMiniControl("next")}>
          <SkipForward className="size-4" />
        </MiniBtn>
        <MiniBtn label="Close" onClick={close}>
          <X className="size-4" />
        </MiniBtn>
      </div>
    </div>
  );
}

function MiniBtn({
  children,
  onClick,
  label,
}: {
  children: React.ReactNode;
  onClick: () => void;
  label: string;
}) {
  return (
    <button
      type="button"
      aria-label={label}
      onClick={onClick}
      className="grid size-8 place-items-center rounded-full hover:bg-white/10"
    >
      {children}
    </button>
  );
}

createRoot(document.getElementById("root")!).render(<MiniPlayer />);