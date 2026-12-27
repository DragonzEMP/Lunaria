import type { Track } from "@lunaria/core";
import { listen } from "@tauri-apps/api/event";
import { useEffect } from "react";
import { audioEngine } from "../audio/audioEngine";
import { useAppStore } from "../store/useAppStore";

type RemoteCommandPayload = { type: string } & Record<string, unknown>;

function trackFromRemotePlay(payload: Record<string, unknown>): Track | null {
  const videoId = String(payload.videoId ?? "");
  if (!videoId) return null;
  const durationSec = Number(payload.duration ?? 0);
  const durationMs =
    durationSec > 0 && durationSec < 86_400 ? Math.round(durationSec * 1000) : durationSec > 1000 ? durationSec : 0;
  return {
    id: videoId,
    ref: videoId,
    source: "online",
    title: String(payload.title ?? "Unknown"),
    artist: String(payload.artist ?? payload.channel ?? ""),
    album: "",
    durationMs: durationMs || 180_000,
    thumbnailUrl: payload.thumbnailUrl ? String(payload.thumbnailUrl) : undefined,
  };
}

function playNextInQueue(): void {
  const { currentTrack, queue, shuffle } = useAppStore.getState();
  if (!currentTrack || queue.length < 2) return;
  if (shuffle) {
    const others = queue.filter((q) => q.track.id !== currentTrack.id);
    const pick = others[Math.floor(Math.random() * others.length)];
    if (pick) useAppStore.getState().playTrack(pick.track, queue.map((q) => q.track));
    return;
  }
  const idx = queue.findIndex((q) => q.track.id === currentTrack.id);
  const nextIdx = (idx + 1) % queue.length;
  useAppStore.getState().playTrack(queue[nextIdx].track, queue.map((q) => q.track));
}

function playPrevInQueue(): void {
  if (useAppStore.getState().playbackTime > 3) {
    audioEngine.seek(0);
    return;
  }
  const { currentTrack, queue } = useAppStore.getState();
  if (!currentTrack || queue.length < 2) return;
  const idx = queue.findIndex((q) => q.track.id === currentTrack.id);
  const prevIdx = (idx - 1 + queue.length) % queue.length;
  useAppStore.getState().playTrack(queue[prevIdx].track, queue.map((q) => q.track));
}

function applyRemoteCommand(cmd: RemoteCommandPayload): void {
  const store = useAppStore.getState();
  switch (cmd.type) {
    case "play_track": {
      const trackPayload = cmd.track;
      if (!trackPayload || typeof trackPayload !== "object") return;
      const track = trackFromRemotePlay(trackPayload as Record<string, unknown>);
      if (track) store.playTrack(track);
      break;
    }
    case "play":
      useAppStore.setState({ isPlaying: true });
      break;
    case "pause":
      useAppStore.setState({ isPlaying: false });
      break;
    case "toggle":
      useAppStore.setState({ isPlaying: !store.isPlaying });
      break;
    case "next":
      playNextInQueue();
      break;
    case "prev":
      playPrevInQueue();
      break;
    case "seek": {
      const pos = Number(cmd.positionSec);
      if (Number.isFinite(pos)) audioEngine.seek(pos);
      break;
    }
    case "volume": {
      const vol = Number(cmd.volume);
      if (Number.isFinite(vol)) store.setVolume(Math.max(0, Math.min(1, vol)));
      break;
    }
    case "shuffle": {
      const enabled = Boolean(cmd.enabled);
      useAppStore.setState({ shuffle: enabled });
      break;
    }
    case "repeat": {
      const mode = String(cmd.mode ?? "off");
      if (mode === "one" || mode === "all" || mode === "off") {
        useAppStore.setState({ repeat: mode });
      }
      break;
    }
    default:
      break;
  }
}

export function useRemoteBridge(): void {
  useEffect(() => {
    let unlisten: (() => void) | undefined;
    void listen<RemoteCommandPayload>("remote-command", (e) => {
      applyRemoteCommand(e.payload);
    }).then((fn) => {
      unlisten = fn;
    });
    return () => unlisten?.();
  }, []);
}