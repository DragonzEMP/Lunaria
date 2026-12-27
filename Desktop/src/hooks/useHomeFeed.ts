import { useCallback, useEffect, useRef } from "react";
import { loadHomeFeed } from "../services/homeFeed";
import { useAppStore } from "../store/useAppStore";

export function useHomeFeed(): { refresh: () => Promise<void>; loadMore: () => void } {
  const history = useAppStore((s) => s.searchHistory);
  const saved = useAppStore((s) => s.savedOnline);
  const mood = useAppStore((s) => s.homeMood);
  const setHomeFeed = useAppStore((s) => s.setHomeFeed);
  const setHomeLoading = useAppStore((s) => s.setHomeLoading);
  const appendHomeOverflow = useAppStore((s) => s.appendHomeOverflow);
  const seenRef = useRef(new Set<string>());

  const refresh = useCallback(async () => {
    setHomeLoading(true);
    seenRef.current.clear();
    try {
      const data = await loadHomeFeed(history, saved, mood, seenRef.current);
      setHomeFeed({
        homeQuickPicks: data.quickPicks,
        homeSeedQuery: data.seedQuery,
        homeSeedTracks: data.seedTracks,
        homeTasteTracks: data.tasteTracks,
        homeOverflow: data.overflow,
        homeError: data.error ?? null,
      });
    } catch (e) {
      setHomeFeed({ homeError: e instanceof Error ? e.message : String(e) });
    } finally {
      setHomeLoading(false);
    }
  }, [history, saved, mood, setHomeFeed, setHomeLoading]);

  useEffect(() => {
    void refresh();
  }, [mood, history.length, saved.length]);

  return {
    refresh,
    loadMore: () => appendHomeOverflow(8),
  };
}