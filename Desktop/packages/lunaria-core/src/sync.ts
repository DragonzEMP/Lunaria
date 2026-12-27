import type { LunariaPaletteId } from "./themes";
import type { EqState, Track, VisualizerStyleId } from "./types";
import { createDefaultEqState } from "./types";

export const LUNARIA_SYNC_VERSION = 1;

export interface LunariaSyncDocument {
  syncVersion: typeof LUNARIA_SYNC_VERSION;
  updatedAt: string;
  deviceId: string;
  theme: {
    paletteId: LunariaPaletteId;
    visualizerStyle: VisualizerStyleId;
  };
  eq: EqState;
  online: {
    searchHistory: string[];
    savedTracks: Array<{
      videoId: string;
      title: string;
      channel: string;
      thumbnailUrl: string;
    }>;
    playlists: Array<{
      id: string;
      name: string;
      /** ISO-8601 — used for merge (newer wins per playlist id). */
      updatedAt?: string;
      tracks: Array<{
        videoId: string;
        title: string;
        channel: string;
        thumbnailUrl: string;
      }>;
    }>;
  };
  localBookmarks: {
    folderRoots: string[];
  };
}

export function createEmptySyncDocument(deviceId: string): LunariaSyncDocument {
  return {
    syncVersion: LUNARIA_SYNC_VERSION,
    updatedAt: new Date().toISOString(),
    deviceId,
    theme: {
      paletteId: "celestial",
      visualizerStyle: "led_spectrum",
    },
    eq: createDefaultEqState(),
    online: {
      searchHistory: [],
      savedTracks: [],
      playlists: [],
    },
    localBookmarks: {
      folderRoots: [],
    },
  };
}

/** Map online saved shape to desktop `Track` for Phase 3 import. */
export function onlineSavedToTrack(item: LunariaSyncDocument["online"]["savedTracks"][number]): Track {
  return {
    id: item.videoId,
    title: item.title,
    artist: item.channel,
    album: "YouTube",
    durationMs: 0,
    source: "online",
    ref: item.videoId,
    thumbnailUrl: item.thumbnailUrl,
  };
}