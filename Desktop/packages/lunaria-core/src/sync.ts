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
    /** Last 20 online plays — merged by videoId, newest playedAt wins. */
    recentPlays: Array<{
      videoId: string;
      title: string;
      channel: string;
      thumbnailUrl: string;
      playedAt: string;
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
      recentPlays: [],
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

export type RecentPlay = LunariaSyncDocument["online"]["recentPlays"][number];

export const RECENT_PLAYS_CAP = 20;

export function recentPlayToTrack(item: RecentPlay): Track {
  return onlineSavedToTrack(item);
}

/** Merge by videoId, keep newest playedAt, sort desc, cap at 20. */
export function mergeRecentPlays(a: RecentPlay[], b: RecentPlay[]): RecentPlay[] {
  const map = new Map<string, RecentPlay>();
  for (const item of [...a, ...b]) {
    const id = item.videoId?.trim();
    if (!id) continue;
    const prev = map.get(id);
    const at = Date.parse(item.playedAt) || 0;
    const prevAt = prev ? Date.parse(prev.playedAt) || 0 : -1;
    if (!prev || at >= prevAt) map.set(id, item);
  }
  return [...map.values()]
    .sort((x, y) => (Date.parse(y.playedAt) || 0) - (Date.parse(x.playedAt) || 0))
    .slice(0, RECENT_PLAYS_CAP);
}