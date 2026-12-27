import { useEffect, useRef } from "react";
import { youtubeSearch, youtubeSuggest } from "../services/onlineApi";
import { useAppStore } from "../store/useAppStore";

let suggestEpoch = 0;
let lastCommittedQuery = "";

export function dismissSearchSuggestions() {
  suggestEpoch += 1;
  lastCommittedQuery = useAppStore.getState().searchQuery.trim();
  useAppStore.getState().setSearchSuggestions([]);
}

export function useSearchDebounce(delayMs = 280): void {
  const query = useAppStore((s) => s.searchQuery);
  const loading = useAppStore((s) => s.searchLoading);
  const setSuggestions = useAppStore((s) => s.setSearchSuggestions);
  const setResults = useAppStore((s) => s.setSearchResults);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    if (timer.current) clearTimeout(timer.current);
    const q = query.trim();
    if (!q) {
      lastCommittedQuery = "";
      setSuggestions([]);
      setResults([]);
      return;
    }
    if (loading || q === lastCommittedQuery) return;
    const epoch = suggestEpoch;
    timer.current = setTimeout(() => {
      void youtubeSuggest(q)
        .then((list) => {
          if (epoch !== suggestEpoch) return;
          setSuggestions(list);
        })
        .catch(() => {
          if (epoch !== suggestEpoch) return;
          setSuggestions([]);
        });
    }, delayMs);
    return () => {
      if (timer.current) clearTimeout(timer.current);
    };
  }, [query, delayMs, loading, setSuggestions, setResults]);
}

export async function runSearchQuery(query: string) {
  const store = useAppStore.getState();
  const q = query.trim();
  if (!q) return;
  store.setSearchQuery(q);
  lastCommittedQuery = q;
  dismissSearchSuggestions();
  store.setSearchLoading(true);
  try {
    const tracks = await youtubeSearch(q, 24);
    store.setSearchResults(tracks);
    store.addSearchHistory(q);
  } catch (e) {
    store.setSearchResults([]);
    const message = e instanceof Error ? e.message : String(e);
    const tools = store.onlineTools;
    const missingTool = /yt-dlp not found|ffmpeg missing/i.test(message);
    if (missingTool && tools?.ready) {
      // Binaries are present — skip stale missing-tool toasts.
    } else if (missingTool && tools && (tools.ytdlp.available || tools.ffmpeg.available)) {
      // One binary found; only surface if both are genuinely gone.
    } else {
      store.setToast(message);
    }
  } finally {
    store.setSearchLoading(false);
  }
}
