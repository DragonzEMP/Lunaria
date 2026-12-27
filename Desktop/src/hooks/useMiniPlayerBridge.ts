import { emit, listen } from "@tauri-apps/api/event";
import { useEffect } from "react";
import { audioEngine } from "../audio/audioEngine";
import type { Track } from "@lunaria/core";
import { useAppStore } from "../store/useAppStore";

export type PlaybackSnapshot = {
  track: Track | null;
  isPlaying: boolean;
};

export type MiniPlayerControl = "toggle" | "next" | "prev";

function snapshotFromStore(): PlaybackSnapshot {
  const s = useAppStore.getState();
  return { track: s.currentTrack, isPlaying: s.isPlaying };
}

/** Main window: broadcast playback state and handle mini-window controls. */
export function useMiniPlayerBridgeMain(): void {
  useEffect(() => {
    const publish = () => void emit("playback-snapshot", snapshotFromStore());
    publish();
    const unsub = useAppStore.subscribe((state, prev) => {
      if (state.currentTrack !== prev.currentTrack || state.isPlaying !== prev.isPlaying) publish();
    });

    const unsubs: (() => void)[] = [];
    void listen("mini-player-ready", () => publish()).then((fn) => unsubs.push(fn));

    void listen<MiniPlayerControl>("mini-player-control", (e) => {
      const action = e.payload;
      if (action === "toggle") {
        useAppStore.setState((s) => ({ isPlaying: !s.isPlaying }));
        return;
      }
      const track = useAppStore.getState().currentTrack;
      const queue = useAppStore.getState().queue;
      if (action === "next") {
        if (!track || queue.length < 2) return;
        const idx = queue.findIndex((q) => q.track.id === track.id);
        const nextIdx = (idx + 1) % queue.length;
        useAppStore.getState().playTrack(queue[nextIdx].track, queue.map((q) => q.track));
        return;
      }
      if (action === "prev") {
        if (useAppStore.getState().playbackTime > 3) {
          audioEngine.seek(0);
          return;
        }
        if (!track || queue.length < 2) return;
        const idx = queue.findIndex((q) => q.track.id === track.id);
        const prevIdx = (idx - 1 + queue.length) % queue.length;
        useAppStore.getState().playTrack(queue[prevIdx].track, queue.map((q) => q.track));
      }
    }).then((fn) => unsubs.push(fn));

    return () => {
      unsub();
      unsubs.forEach((u) => u());
    };
  }, []);
}

/** Mini window: mirror main playback UI; controls are handled in main. */
export function useMiniPlayerBridgeMini(
  setSnapshot: (s: PlaybackSnapshot) => void,
): void {
  useEffect(() => {
    let unlisten: (() => void) | undefined;
    void listen<PlaybackSnapshot>("playback-snapshot", (e) => setSnapshot(e.payload)).then((fn) => {
      unlisten = fn;
    });
    void emit("mini-player-ready", {});
    return () => unlisten?.();
  }, [setSnapshot]);
}

export function emitMiniControl(action: MiniPlayerControl): void {
  void emit("mini-player-control", action);
}