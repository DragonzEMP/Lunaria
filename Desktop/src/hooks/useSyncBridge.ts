import { listen } from "@tauri-apps/api/event";
import type { LunariaSyncDocument } from "@lunaria/core";
import { useEffect } from "react";
import { invoke } from "@tauri-apps/api/core";
import { applySyncDocumentToStore, buildSyncDocumentFromStore } from "../services/syncDocument";
import { useAppStore } from "../store/useAppStore";

export async function publishSyncDocumentToBackend(): Promise<void> {
  const doc = buildSyncDocumentFromStore();
  await invoke("publish_sync_document", { documentJson: JSON.stringify(doc) });
}

function syncFingerprint(s: ReturnType<typeof useAppStore.getState>): string {
  return [
    s.paletteId,
    s.visualizerStyle,
    s.eq.enabled,
    s.eq.preset,
    s.eq.preampGainDb,
    s.localFolder ?? "",
    s.savedOnline.length,
    s.playlists.length,
    s.searchHistory.length,
    s.recentPlays.length,
    s.recentPlays[0]?.videoId ?? "",
    s.playlists.map((p) => `${p.id}:${p.updatedAt}:${p.tracks.length}`).join(","),
    s.savedOnline.map((t) => t.id).join(","),
  ].join("|");
}

export function useSyncBridge(): void {
  useEffect(() => {
    const publish = () => void publishSyncDocumentToBackend();
    publish();
    let debounce: ReturnType<typeof setTimeout> | null = null;
    const unsub = useAppStore.subscribe((state, prev) => {
      if (syncFingerprint(state) === syncFingerprint(prev)) return;
      if (debounce) clearTimeout(debounce);
      debounce = setTimeout(publish, 400);
    });

    const unsubs: (() => void)[] = [];
    void listen("sync-publish-requested", publish).then((u) => unsubs.push(u));
    void listen<LunariaSyncDocument>("sync-document-updated", (e) => {
      applySyncDocumentToStore(e.payload);
      void publishSyncDocumentToBackend();
    }).then((u) => unsubs.push(u));

    return () => {
      if (debounce) clearTimeout(debounce);
      unsub();
      unsubs.forEach((u) => u());
    };
  }, []);
}