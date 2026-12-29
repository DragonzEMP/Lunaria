import { fetchLyrics, type LyricLine } from "@lunaria/core";
import { useEffect } from "react";
import { useAppStore } from "../store/useAppStore";

export function useLyrics(): void {
  const track = useAppStore((s) => s.currentTrack);
  const playbackDuration = useAppStore((s) => s.playbackDuration);
  const setLyrics = useAppStore((s) => s.setLyrics);
  const setLyricsLoading = useAppStore((s) => s.setLyricsLoading);

  const durationMs =
    track && track.durationMs > 0 ? track.durationMs : Math.floor((playbackDuration || 0) * 1000);
  const durationSec = durationMs > 0 ? Math.floor(durationMs / 1000) : 0;

  useEffect(() => {
    if (!track) {
      setLyrics([], false);
      return;
    }
    let cancelled = false;
    setLyricsLoading(true);
    const cacheKey = `${track.source}:${track.ref}`;
    void fetchLyrics(track.title, track.artist, track.album, durationMs, cacheKey).then(
      (res) => {
        if (cancelled) return;
        if (res.isSynced && res.syncedLines.length) {
          setLyrics(res.syncedLines, true);
        } else if (res.plainLines.length) {
          const lines: LyricLine[] = res.plainLines.map((text, i) => ({ timeMs: i * 4000, text }));
          setLyrics(lines, false);
        } else {
          setLyrics([], false);
        }
      },
      () => {
        if (!cancelled) setLyrics([], false);
      },
    );
    return () => {
      cancelled = true;
    };
  }, [track?.id, durationSec, setLyrics, setLyricsLoading]);
}
