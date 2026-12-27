import { invoke } from "@tauri-apps/api/core";
import { useEffect, useRef } from "react";
import { useAppStore } from "../store/useAppStore";

function buildSnapshot() {
  const s = useAppStore.getState();
  const track = s.currentTrack;
  let remoteTrack: Record<string, unknown> | null = null;
  if (track) {
    remoteTrack = {
      id: track.id,
      videoId: track.source === "online" ? track.ref : undefined,
      title: track.title,
      artist: track.artist,
      album: track.album || undefined,
      thumbnailUrl: track.thumbnailUrl ?? track.coverArtUrl,
      duration: track.durationMs / 1000,
      source: track.source,
    };
  }
  return {
    track: remoteTrack,
    isPlaying: s.isPlaying,
    positionSec: s.playbackTime,
    volume: s.volume,
    shuffle: s.shuffle,
    repeatMode: s.repeat,
    updatedAt: new Date().toISOString(),
  };
}

export function useRemoteSnapshot(): void {
  const lastPush = useRef(0);

  useEffect(() => {
    const push = () => {
      const now = Date.now();
      if (now - lastPush.current < 450) return;
      lastPush.current = now;
      void invoke("push_remote_playback_snapshot", { snapshot: buildSnapshot() });
    };

    push();
    const id = window.setInterval(push, 1000);
    const unsub = useAppStore.subscribe((state, prev) => {
      const playingChanged = state.isPlaying !== prev.isPlaying;
      const trackChanged = state.currentTrack?.id !== prev.currentTrack?.id;
      const volChanged = state.volume !== prev.volume;
      const shuffleChanged = state.shuffle !== prev.shuffle;
      const repeatChanged = state.repeat !== prev.repeat;
      if (playingChanged || trackChanged || volChanged || shuffleChanged || repeatChanged) {
        lastPush.current = 0;
        push();
      }
    });

    return () => {
      clearInterval(id);
      unsub();
    };
  }, []);
}