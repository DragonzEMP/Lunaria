import {
  applyPaletteToDocument,
  createEmptySyncDocument,
  getPaletteById,
  mergeSyncDocuments,
  onlineSavedToTrack,
  type LunariaSyncDocument,
  type RecentPlay,
  type Track,
} from "@lunaria/core";
import { useAppStore } from "../store/useAppStore";

const DEVICE_ID_KEY = "lunaria-device-id";

export function getOrCreateDeviceId(): string {
  if (typeof localStorage === "undefined") return "desktop-anon";
  let id = localStorage.getItem(DEVICE_ID_KEY);
  if (!id) {
    id = crypto.randomUUID();
    localStorage.setItem(DEVICE_ID_KEY, id);
  }
  return id;
}

export function buildSyncDocumentFromStore(): LunariaSyncDocument {
  const s = useAppStore.getState();
  const base = createEmptySyncDocument(getOrCreateDeviceId());
  return {
    ...base,
    updatedAt: new Date().toISOString(),
    theme: {
      paletteId: s.paletteId,
      visualizerStyle: s.visualizerStyle,
    },
    eq: s.eq,
    online: {
      searchHistory: [...s.searchHistory],
      savedTracks: s.savedOnline.map((t) => ({
        videoId: t.ref,
        title: t.title,
        channel: t.artist,
        thumbnailUrl: t.thumbnailUrl ?? "",
      })),
      playlists: s.playlists.map((p) => ({
        id: p.id,
        name: p.name,
        updatedAt: new Date(p.updatedAt).toISOString(),
        tracks: p.tracks.map((t) => ({
          videoId: t.ref,
          title: t.title,
          channel: t.artist,
          thumbnailUrl: t.thumbnailUrl ?? "",
        })),
      })),
      recentPlays: s.recentPlays.map((p) => ({
        videoId: p.videoId,
        title: p.title,
        channel: p.channel,
        thumbnailUrl: p.thumbnailUrl,
        playedAt: p.playedAt,
      })),
    },
    localBookmarks: {
      folderRoots: s.localFolder ? [s.localFolder] : [],
    },
  };
}

export function applySyncDocumentToStore(doc: LunariaSyncDocument): void {
  const palette = getPaletteById(doc.theme.paletteId);
  applyPaletteToDocument(palette);

  const savedOnline: Track[] = doc.online.savedTracks.map(onlineSavedToTrack);
  const playlists = doc.online.playlists.map((p) => ({
    id: p.id,
    name: p.name,
    createdAt: parseTime(p.updatedAt),
    updatedAt: parseTime(p.updatedAt),
    tracks: p.tracks.map(
      (t): Track => ({
        id: t.videoId,
        title: t.title,
        artist: t.channel,
        album: "YouTube",
        durationMs: 0,
        source: "online",
        ref: t.videoId,
        thumbnailUrl: t.thumbnailUrl,
      }),
    ),
  }));

  const recentPlays: RecentPlay[] = (doc.online.recentPlays ?? []).map((p) => ({
    videoId: p.videoId,
    title: p.title,
    channel: p.channel,
    thumbnailUrl: p.thumbnailUrl,
    playedAt: p.playedAt,
  }));

  const localFolder = doc.localBookmarks.folderRoots[0] ?? useAppStore.getState().localFolder;

  useAppStore.setState({
    paletteId: doc.theme.paletteId,
    visualizerStyle: doc.theme.visualizerStyle,
    eq: doc.eq,
    searchHistory: doc.online.searchHistory,
    savedOnline,
    playlists,
    recentPlays,
    localFolder,
  });
}

function parseTime(iso?: string): number {
  if (!iso) return Date.now();
  const t = Date.parse(iso);
  return Number.isFinite(t) ? t : Date.now();
}

export function mergeIntoStore(remote: LunariaSyncDocument): LunariaSyncDocument {
  const local = buildSyncDocumentFromStore();
  const merged = mergeSyncDocuments(local, remote);
  applySyncDocumentToStore(merged);
  return merged;
}