import { fetchLyrics, type LyricLine } from "@lunaria/core";
import { useEffect } from "react";
import { useAppStore } from "../store/useAppStore";

export function useLyrics(): void {
  const track = useAppStore((s) => s.currentTrack);
  const setLyrics = useAppStore((s) => s.setLyrics);
  const setLyricsLoading = useAppStore((s) => s.setLyricsLoading);

  useEffect(() => {
    if (!track) {
      setLyrics([], false);
      return;
    }
    let cancelled = false;
    setLyricsLoading(true);
    void fetchLyrics(track.title, track.artist, track.album, track.durationMs, `${track.source}:${track.ref}`).then(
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
  }, [track?.id, setLyrics, setLyricsLoading]);
}