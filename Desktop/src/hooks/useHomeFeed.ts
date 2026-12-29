import { useCallback, useEffect, useRef } from "react";
import { fetchMoreHomeTracks, loadHomeFeed } from "../services/homeFeed";
import { useAppStore } from "../store/useAppStore";

export function useHomeFeed(): { refresh: () => Promise<void>; loadMore: () => void } {
  const history = useAppStore((s) => s.searchHistory);
  const saved = useAppStore((s) => s.savedOnline);
  const playlists = useAppStore((s) => s.playlists);
  const recentPlays = useAppStore((s) => s.recentPlays);
  const mood = useAppStore((s) => s.homeMood);
  const setHomeFeed = useAppStore((s) => s.setHomeFeed);
  const setHomeLoading = useAppStore((s) => s.setHomeLoading);
  const appendHomeOverflow = useAppStore((s) => s.appendHomeOverflow);
  const seenRef = useRef(new Set<string>());
  const variationRef = useRef(0);
  const loadingMoreRef = useRef(false);

  const refresh = useCallback(async () => {
    setHomeLoading(true);
    seenRef.current.clear();
    variationRef.current = Math.floor(Math.random() * 6);
    try {
      const data = await loadHomeFeed(history, saved, playlists, recentPlays, mood, seenRef.current);
      setHomeFeed({
        homeJumpBack: data.jumpBackIn,
        homeBecauseLabel: data.becauseLabel,
        homeBecauseTracks: data.becauseTracks,
        homeMadeForYou: data.madeForYou,
        homeTrending: data.trending,
        homeOverflow: data.overflow,
        homeError: data.error ?? null,
      });
    } catch (e) {
      setHomeFeed({ homeError: e instanceof Error ? e.message : String(e) });
    } finally {
      setHomeLoading(false);
    }
  }, [history, saved, playlists, recentPlays, mood, setHomeFeed, setHomeLoading]);

  useEffect(() => {
    void refresh();
  }, [mood, history.length, saved.length, playlists.length, recentPlays.length]);

  const loadMore = useCallback(() => {
    const overflow = useAppStore.getState().homeOverflow;
    if (overflow.length >= 6) {
      appendHomeOverflow(8);
      return;
    }
    if (loadingMoreRef.current) return;
    loadingMoreRef.current = true;
    void (async () => {
      try {
        const { tracks, nextVariation } = await fetchMoreHomeTracks(
          history,
          saved,
          playlists,
          recentPlays,
          mood,
          seenRef.current,
          variationRef.current,
        );
        variationRef.current = nextVariation;
        const currentOverflow = useAppStore.getState().homeOverflow;
        useAppStore.getState().setHomeFeed({ homeOverflow: [...currentOverflow, ...tracks] });
        useAppStore.getState().appendHomeOverflow(8);
      } finally {
        loadingMoreRef.current = false;
      }
    })();
  }, [appendHomeOverflow, history, saved, playlists, recentPlays, mood]);

  return { refresh, loadMore };
}
