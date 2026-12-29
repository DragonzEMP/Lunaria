import {
  applyEqPreset,
  applyPaletteToDocument,
  clampLyricsOffsetMs,
  createDefaultEqState,
  defaultPaletteId,
  getPaletteById,
  LYRICS_OFFSET_STEP_MS,
  RECENT_PLAYS_CAP,
  type LunariaPaletteId,
  type LyricLine,
  type Playlist,
  type QueueItem,
  type RecentPlay,
  type Track,
  type VisualizerStyleId,
  visualizerStyles,
} from "@lunaria/core";
import { create } from "zustand";
import { persist } from "zustand/middleware";
import type { MoodChip } from "../services/homeFeed";
import type { OnlineToolsStatus } from "../services/onlineApi";

export type AppMode = "online" | "local";
export type OnlineNav = "home" | "search" | "saved" | "playlists";
export type LocalNav = "library" | "albums" | "artists" | "folders";
export type RightPanelTab = "queue" | "lyrics";

export interface ContextMenuState {
  open: boolean;
  x: number;
  y: number;
  track: Track | null;
}

interface NavSnapshot {
  mode: AppMode;
  onlineNav: OnlineNav;
  localNav: LocalNav;
}

interface AppState {
  mode: AppMode;
  onlineNav: OnlineNav;
  localNav: LocalNav;
  paletteId: LunariaPaletteId;
  visualizerStyle: VisualizerStyleId;
  eq: ReturnType<typeof createDefaultEqState>;
  eqModalOpen: boolean;

  localFolder: string | null;
  downloadDir: string | null;
  localTracks: Track[];
  searchHistory: string[];
  savedOnline: Track[];
  playlists: Playlist[];
  recentPlays: RecentPlay[];
  onlineTools: OnlineToolsStatus | null;

  homeMood: MoodChip;
  homeJumpBack: Track[];
  homeBecauseLabel: string | null;
  homeBecauseTracks: Track[];
  homeMadeForYou: Track[];
  homeTrending: Track[];
  homeOverflow: Track[];
  homeLoading: boolean;
  homeError: string | null;

  searchQuery: string;
  searchResults: Track[];
  searchSuggestions: string[];
  searchLoading: boolean;

  queue: QueueItem[];
  currentTrack: Track | null;
  isPlaying: boolean;
  playbackTime: number;
  playbackDuration: number;
  volume: number;
  shuffle: boolean;
  repeat: "off" | "all" | "one";

  lyricsLines: LyricLine[];
  lyricsSynced: boolean;
  lyricsLoading: boolean;
  lyricsOffsetMs: number;
  lyricsOffsetByTrack: Record<string, number>;

  rightPanelOpen: boolean;
  rightPanelTab: RightPanelTab;
  nowPlayingOpen: boolean;
  nowPlayingVinyl: boolean;

  commandPaletteOpen: boolean;
  syncModalOpen: boolean;
  settingsOpen: boolean;
  contextMenu: ContextMenuState;
  toastMessage: string | null;

  navBackStack: NavSnapshot[];
  navForwardStack: NavSnapshot[];

  setMode: (mode: AppMode) => void;
  setOnlineNav: (nav: OnlineNav) => void;
  setLocalNav: (nav: LocalNav) => void;
  applyTheme: (id: LunariaPaletteId) => void;
  setVisualizerStyle: (id: VisualizerStyleId) => void;
  cycleVisualizerStyle: () => void;
  setEq: (eq: ReturnType<typeof createDefaultEqState>) => void;
  setEqModalOpen: (open: boolean) => void;

  setLocalFolder: (path: string | null) => void;
  setDownloadDir: (path: string | null) => void;
  setLocalTracks: (tracks: Track[]) => void;
  addSearchHistory: (query: string) => void;
  recordRecentPlay: (track: Track) => void;
  toggleSaveOnline: (track: Track) => void;
  createPlaylist: (name: string) => void;
  renamePlaylist: (id: string, name: string) => void;
  deletePlaylist: (id: string) => void;
  addTrackToPlaylist: (playlistId: string, track: Track) => void;
  removeTrackFromPlaylist: (playlistId: string, trackId: string) => void;
  reorderPlaylistTrack: (playlistId: string, from: number, to: number) => void;

  setHomeFeed: (
    data: Partial<
      Pick<
        AppState,
        | "homeJumpBack"
        | "homeBecauseLabel"
        | "homeBecauseTracks"
        | "homeMadeForYou"
        | "homeTrending"
        | "homeOverflow"
        | "homeError"
      >
    >,
  ) => void;
  appendHomeOverflow: (count: number) => void;
  setHomeMood: (mood: MoodChip) => void;
  setHomeLoading: (v: boolean) => void;

  setSearchQuery: (q: string) => void;
  setSearchResults: (tracks: Track[]) => void;
  setSearchSuggestions: (s: string[]) => void;
  setSearchLoading: (v: boolean) => void;
  setOnlineTools: (status: OnlineToolsStatus | null) => void;

  playTrack: (track: Track, queue?: Track[]) => void;
  setPlaybackMeta: (time: number, duration: number, isPlaying: boolean) => void;
  setVolume: (v: number) => void;
  toggleShuffle: () => void;
  cycleRepeat: () => void;

  setLyrics: (lines: LyricLine[], synced: boolean) => void;
  setLyricsLoading: (lyricsLoading: boolean) => void;
  lyricsOffsetFor: (trackKey: string) => number;
  nudgeLyricsOffset: (trackKey: string, deltaMs?: number) => void;
  setRightPanelOpen: (open: boolean) => void;
  setRightPanelTab: (tab: RightPanelTab) => void;
  setNowPlayingOpen: (open: boolean) => void;
  setNowPlayingVinyl: (vinyl: boolean) => void;

  setCommandPaletteOpen: (open: boolean) => void;
  setSyncModalOpen: (open: boolean) => void;
  setSettingsOpen: (open: boolean) => void;
  openContextMenu: (x: number, y: number, track: Track) => void;
  closeContextMenu: () => void;
  setToast: (message: string | null) => void;

  queuePlayNext: (track: Track) => void;
  queueAdd: (track: Track) => void;
  queueRemove: (id: string) => void;
  queueMove: (from: number, to: number) => void;
  seekToLyric: (timeMs: number) => void;

  navBack: () => void;
  navForward: () => void;
  pushNavHistory: () => void;
}

function uid() {
  return crypto.randomUUID();
}

export const useAppStore = create<AppState>()(
  persist(
    (set, get) => ({
      mode: "online",
      onlineNav: "home",
      localNav: "library",
      paletteId: defaultPaletteId,
      visualizerStyle: "led_spectrum",
      eq: createDefaultEqState(),
      eqModalOpen: false,

      localFolder: null,
      downloadDir: null,
      localTracks: [],
      searchHistory: [],
      savedOnline: [],
      playlists: [],
      recentPlays: [],
      onlineTools: null,

      homeMood: "All",
      homeJumpBack: [],
      homeBecauseLabel: null,
      homeBecauseTracks: [],
      homeMadeForYou: [],
      homeTrending: [],
      homeOverflow: [],
      homeLoading: false,
      homeError: null,

      searchQuery: "",
      searchResults: [],
      searchSuggestions: [],
      searchLoading: false,

      queue: [],
      currentTrack: null,
      isPlaying: false,
      playbackTime: 0,
      playbackDuration: 0,
      volume: 0.85,
      shuffle: false,
      repeat: "off",

      lyricsLines: [],
      lyricsSynced: false,
      lyricsLoading: false,
      lyricsOffsetMs: 0,
      lyricsOffsetByTrack: {},

      rightPanelOpen: true,
      rightPanelTab: "queue",
      nowPlayingOpen: false,
      nowPlayingVinyl: false,

      commandPaletteOpen: false,
      syncModalOpen: false,
      settingsOpen: false,
      contextMenu: { open: false, x: 0, y: 0, track: null },
      toastMessage: null,

      navBackStack: [],
      navForwardStack: [],

      setMode: (mode) => {
        get().pushNavHistory();
        set({ mode });
      },
      setOnlineNav: (onlineNav) => {
        get().pushNavHistory();
        set({ onlineNav });
      },
      setLocalNav: (localNav) => {
        get().pushNavHistory();
        set({ localNav });
      },

      applyTheme: (id) => {
        applyPaletteToDocument(getPaletteById(id));
        set({ paletteId: id });
      },
      setVisualizerStyle: (visualizerStyle) => set({ visualizerStyle }),
      cycleVisualizerStyle: () => {
        const idx = visualizerStyles.findIndex((s) => s.id === get().visualizerStyle);
        const next = visualizerStyles[(idx + 1) % visualizerStyles.length]?.id ?? "led_spectrum";
        set({ visualizerStyle: next });
      },
      setEq: (eq) => set({ eq }),
      setEqModalOpen: (eqModalOpen) => set({ eqModalOpen }),

      setLocalFolder: (localFolder) => set({ localFolder }),
      setDownloadDir: (downloadDir) => set({ downloadDir }),
      setLocalTracks: (localTracks) => set({ localTracks }),

      addSearchHistory: (query) =>
        set((s) => {
          const trimmed = query.trim();
          if (!trimmed) return s;
          const next = [trimmed, ...s.searchHistory.filter((q) => q.toLowerCase() !== trimmed.toLowerCase())].slice(
            0,
            100,
          );
          return { searchHistory: next };
        }),

      recordRecentPlay: (track) => {
        if (track.source !== "online" || !track.ref) return;
        set((s) => {
          const entry: RecentPlay = {
            videoId: track.ref,
            title: track.title,
            channel: track.artist,
            thumbnailUrl: track.thumbnailUrl ?? "",
            playedAt: new Date().toISOString(),
          };
          const rest = s.recentPlays.filter((p) => p.videoId !== track.ref);
          return { recentPlays: [entry, ...rest].slice(0, RECENT_PLAYS_CAP) };
        });
      },

      toggleSaveOnline: (track) =>
        set((s) => {
          const exists = s.savedOnline.some((t) => t.id === track.id);
          return {
            savedOnline: exists
              ? s.savedOnline.filter((t) => t.id !== track.id)
              : [track, ...s.savedOnline],
          };
        }),

      createPlaylist: (name) =>
        set((s) => ({
          playlists: [
            { id: uid(), name, tracks: [], createdAt: Date.now(), updatedAt: Date.now() },
            ...s.playlists,
          ],
        })),
      renamePlaylist: (id, name) =>
        set((s) => ({
          playlists: s.playlists.map((p) =>
            p.id === id ? { ...p, name, updatedAt: Date.now() } : p,
          ),
        })),
      deletePlaylist: (id) => set((s) => ({ playlists: s.playlists.filter((p) => p.id !== id) })),
      addTrackToPlaylist: (playlistId, track) =>
        set((s) => ({
          playlists: s.playlists.map((p) => {
            if (p.id !== playlistId) return p;
            const exists = p.tracks.some((t) => t.id === track.id);
            return {
              ...p,
              tracks: exists ? p.tracks : [track, ...p.tracks],
              updatedAt: Date.now(),
            };
          }),
        })),
      removeTrackFromPlaylist: (playlistId, trackId) =>
        set((s) => ({
          playlists: s.playlists.map((p) =>
            p.id === playlistId
              ? { ...p, tracks: p.tracks.filter((t) => t.id !== trackId), updatedAt: Date.now() }
              : p,
          ),
        })),
      reorderPlaylistTrack: (playlistId, from, to) =>
        set((s) => ({
          playlists: s.playlists.map((p) => {
            if (p.id !== playlistId) return p;
            const tracks = [...p.tracks];
            const [item] = tracks.splice(from, 1);
            tracks.splice(to, 0, item);
            return { ...p, tracks, updatedAt: Date.now() };
          }),
        })),

      setHomeFeed: (data) => set(data),
      appendHomeOverflow: (count) =>
        set((s) => {
          const slice = s.homeOverflow.slice(0, count);
          return {
            homeMadeForYou: [...s.homeMadeForYou, ...slice],
            homeOverflow: s.homeOverflow.slice(count),
          };
        }),
      setHomeMood: (homeMood) => set({ homeMood }),
      setHomeLoading: (homeLoading) => set({ homeLoading }),

      setSearchQuery: (searchQuery) => set({ searchQuery }),
      setSearchResults: (searchResults) => set({ searchResults }),
      setSearchSuggestions: (searchSuggestions) => set({ searchSuggestions }),
      setSearchLoading: (searchLoading) => set({ searchLoading }),
      setOnlineTools: (onlineTools) => set({ onlineTools }),

      playTrack: (track, queue) => {
        const q = queue ?? get().queue.map((i) => i.track);
        const items: QueueItem[] =
          q.length > 0
            ? q.map((t) => ({ id: uid(), track: t, addedAt: Date.now() }))
            : [{ id: uid(), track, addedAt: Date.now() }];
        set({ currentTrack: track, queue: items, isPlaying: true });
      },

      setPlaybackMeta: (playbackTime, playbackDuration, isPlaying) =>
        set({ playbackTime, playbackDuration, isPlaying }),

      setVolume: (volume) => set({ volume }),
      toggleShuffle: () => set((s) => ({ shuffle: !s.shuffle })),
      cycleRepeat: () =>
        set((s) => ({
          repeat: s.repeat === "off" ? "all" : s.repeat === "all" ? "one" : "off",
        })),

      setLyrics: (lyricsLines, lyricsSynced) => set({ lyricsLines, lyricsSynced, lyricsLoading: false }),
      setLyricsLoading: (lyricsLoading) => set({ lyricsLoading }),
      lyricsOffsetFor: (trackKey) => {
        const s = get();
        if (trackKey && trackKey in s.lyricsOffsetByTrack) return s.lyricsOffsetByTrack[trackKey];
        return s.lyricsOffsetMs;
      },
      nudgeLyricsOffset: (trackKey, deltaMs = LYRICS_OFFSET_STEP_MS) => {
        set((s) => {
          const current = trackKey in s.lyricsOffsetByTrack ? s.lyricsOffsetByTrack[trackKey] : s.lyricsOffsetMs;
          const next = clampLyricsOffsetMs(current + deltaMs);
          return {
            lyricsOffsetByTrack: { ...s.lyricsOffsetByTrack, [trackKey]: next },
          };
        });
      },
      setRightPanelOpen: (rightPanelOpen) => set({ rightPanelOpen }),
      setRightPanelTab: (rightPanelTab) => set({ rightPanelTab, rightPanelOpen: true }),
      setNowPlayingOpen: (nowPlayingOpen) => set({ nowPlayingOpen }),
      setNowPlayingVinyl: (nowPlayingVinyl) => set({ nowPlayingVinyl }),

      setCommandPaletteOpen: (commandPaletteOpen) => set({ commandPaletteOpen }),
      setSyncModalOpen: (syncModalOpen) => set({ syncModalOpen }),
      setSettingsOpen: (settingsOpen) => set({ settingsOpen }),
      openContextMenu: (x, y, track) => set({ contextMenu: { open: true, x, y, track } }),
      closeContextMenu: () => set((s) => ({ contextMenu: { ...s.contextMenu, open: false, track: null } })),
      setToast: (toastMessage) => set({ toastMessage }),

      queuePlayNext: (track) =>
        set((s) => {
          const filtered = s.queue.filter((q) => q.track.id !== track.id);
          return { queue: [{ id: uid(), track, addedAt: Date.now() }, ...filtered] };
        }),
      queueAdd: (track) =>
        set((s) => ({
          queue: [...s.queue, { id: uid(), track, addedAt: Date.now() }],
        })),
      queueRemove: (id) => set((s) => ({ queue: s.queue.filter((q) => q.id !== id) })),
      queueMove: (from, to) =>
        set((s) => {
          const next = [...s.queue];
          const [item] = next.splice(from, 1);
          next.splice(to, 0, item);
          return { queue: next };
        }),

      seekToLyric: (timeMs) => {
        import("../audio/audioEngine").then(({ audioEngine }) => {
          audioEngine.seek(timeMs / 1000);
        });
      },

      pushNavHistory: () => {
        const { mode, onlineNav, localNav, navBackStack } = get();
        set({
          navBackStack: [...navBackStack, { mode, onlineNav, localNav }].slice(-30),
          navForwardStack: [],
        });
      },

      navBack: () => {
        const { navBackStack, mode, onlineNav, localNav, navForwardStack } = get();
        const prev = navBackStack[navBackStack.length - 1];
        if (!prev) return;
        set({
          navBackStack: navBackStack.slice(0, -1),
          navForwardStack: [...navForwardStack, { mode, onlineNav, localNav }],
          mode: prev.mode,
          onlineNav: prev.onlineNav,
          localNav: prev.localNav,
        });
      },

      navForward: () => {
        const { navForwardStack, mode, onlineNav, localNav, navBackStack } = get();
        const next = navForwardStack[navForwardStack.length - 1];
        if (!next) return;
        set({
          navForwardStack: navForwardStack.slice(0, -1),
          navBackStack: [...navBackStack, { mode, onlineNav, localNav }],
          mode: next.mode,
          onlineNav: next.onlineNav,
          localNav: next.localNav,
        });
      },
    }),
    {
      name: "lunaria-desktop-v2",
      partialize: (s) => ({
        paletteId: s.paletteId,
        visualizerStyle: s.visualizerStyle,
        eq: s.eq,
        localFolder: s.localFolder,
        downloadDir: s.downloadDir,
        savedOnline: s.savedOnline,
        playlists: s.playlists,
        searchHistory: s.searchHistory,
        recentPlays: s.recentPlays,
        lyricsOffsetMs: s.lyricsOffsetMs,
        lyricsOffsetByTrack: s.lyricsOffsetByTrack,
        volume: s.volume,
        rightPanelOpen: s.rightPanelOpen,
      }),
      onRehydrateStorage: () => (state) => {
        if (state) {
          applyPaletteToDocument(getPaletteById(state.paletteId));
          if (!state.eq.autoPreampEnabled) state.eq.autoPreampEnabled = true;
          if (!state.recentPlays) state.recentPlays = [];
          if (!state.lyricsOffsetByTrack) state.lyricsOffsetByTrack = {};
          if (typeof state.lyricsOffsetMs !== "number") state.lyricsOffsetMs = 0;
        }
      },
      version: 3,
      migrate: (persisted, fromVersion) => {
        const state = persisted as Record<string, unknown>;
        if (fromVersion < 2 && state.eq && typeof state.eq === "object") {
          const eq = state.eq as Record<string, unknown>;
          if (eq.autoPreampEnabled === undefined) eq.autoPreampEnabled = true;
        }
        if (fromVersion < 3) {
          if (!Array.isArray(state.recentPlays)) state.recentPlays = [];
          if (!state.lyricsOffsetByTrack || typeof state.lyricsOffsetByTrack !== "object") {
            state.lyricsOffsetByTrack = {};
          }
          if (typeof state.lyricsOffsetMs !== "number") state.lyricsOffsetMs = 0;
        }
        return state as unknown as AppState;
      },
    },
  ),
);

export function applyEqPresetToStore(preset: Parameters<typeof applyEqPreset>[1]) {
  useAppStore.setState((s) => ({ eq: applyEqPreset(s.eq, preset) }));
}