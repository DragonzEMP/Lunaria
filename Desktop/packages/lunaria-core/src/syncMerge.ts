import { mergeRecentPlays, type LunariaSyncDocument } from "./sync";
import type { EqState } from "./types";

function parseTime(iso: string): number {
  const t = Date.parse(iso);
  return Number.isFinite(t) ? t : 0;
}

function newerEq(a: EqState, aAt: number, b: EqState, bAt: number): EqState {
  return bAt > aAt ? b : a;
}

function mergeSearchHistory(a: string[], b: string[]): string[] {
  const seen = new Set<string>();
  const out: string[] = [];
  for (const q of [...a, ...b]) {
    const t = q.trim();
    if (!t) continue;
    const key = t.toLowerCase();
    if (seen.has(key)) continue;
    seen.add(key);
    out.push(t);
  }
  return out.slice(0, 100);
}

type SavedTrack = LunariaSyncDocument["online"]["savedTracks"][number];

function mergeSavedTracks(a: SavedTrack[], b: SavedTrack[]): SavedTrack[] {
  const map = new Map<string, SavedTrack>();
  for (const t of [...b, ...a]) map.set(t.videoId, t);
  const order: string[] = [];
  const seen = new Set<string>();
  for (const t of [...a, ...b]) {
    if (seen.has(t.videoId)) continue;
    seen.add(t.videoId);
    order.push(t.videoId);
  }
  return order.map((id) => map.get(id)!).filter(Boolean);
}

type SyncPlaylist = LunariaSyncDocument["online"]["playlists"][number];

function playlistUpdatedAt(p: SyncPlaylist): number {
  return parseTime(p.updatedAt ?? "");
}

function mergePlaylists(a: SyncPlaylist[], b: SyncPlaylist[]): SyncPlaylist[] {
  const byId = new Map<string, SyncPlaylist>();
  for (const p of [...a, ...b]) {
    const prev = byId.get(p.id);
    if (!prev || playlistUpdatedAt(p) >= playlistUpdatedAt(prev)) {
      byId.set(p.id, p);
    }
  }
  return [...byId.values()].sort((x, y) => playlistUpdatedAt(y) - playlistUpdatedAt(x));
}

function mergeFolderRoots(a: string[], b: string[]): string[] {
  const set = new Set<string>();
  const out: string[] = [];
  for (const p of [...a, ...b]) {
    const n = p.trim();
    if (!n || set.has(n)) continue;
    set.add(n);
    out.push(n);
  }
  return out;
}

/** Bidirectional merge for Desktop ↔ Android sync (same rules on both sides). */
export function mergeSyncDocuments(local: LunariaSyncDocument, remote: LunariaSyncDocument): LunariaSyncDocument {
  const localAt = parseTime(local.updatedAt);
  const remoteAt = parseTime(remote.updatedAt);

  const theme =
    remoteAt > localAt ? remote.theme : local.theme;
  const eq = newerEq(local.eq, localAt, remote.eq, remoteAt);

  return {
    syncVersion: 1,
    updatedAt: new Date(Math.max(localAt, remoteAt, Date.now())).toISOString(),
    deviceId: local.deviceId,
    theme,
    eq,
    online: {
      searchHistory: mergeSearchHistory(
        remoteAt >= localAt ? remote.online.searchHistory : local.online.searchHistory,
        remoteAt >= localAt ? local.online.searchHistory : remote.online.searchHistory,
      ),
      savedTracks: mergeSavedTracks(
        remoteAt >= localAt ? remote.online.savedTracks : local.online.savedTracks,
        remoteAt >= localAt ? local.online.savedTracks : remote.online.savedTracks,
      ),
      playlists: mergePlaylists(local.online.playlists, remote.online.playlists),
      recentPlays: mergeRecentPlays(local.online.recentPlays ?? [], remote.online.recentPlays ?? []),
    },
    localBookmarks: {
      folderRoots: mergeFolderRoots(local.localBookmarks.folderRoots, remote.localBookmarks.folderRoots),
    },
  };
}