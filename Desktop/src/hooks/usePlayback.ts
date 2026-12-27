import { useEffect } from "react";
import { listen } from "@tauri-apps/api/event";
import { audioEngine } from "../audio/audioEngine";
import { useAppStore } from "../store/useAppStore";

export function usePlayback(): void {
  const eq = useAppStore((s) => s.eq);
  const currentTrack = useAppStore((s) => s.currentTrack);
  const isPlaying = useAppStore((s) => s.isPlaying);
  const volume = useAppStore((s) => s.volume);
  const setPlaybackMeta = useAppStore((s) => s.setPlaybackMeta);
  const setToast = useAppStore((s) => s.setToast);

  useEffect(() => {
    return audioEngine.onError((message) => setToast(message));
  }, [setToast]);

  useEffect(() => {
    audioEngine.applyEq(eq);
  }, [eq]);

  useEffect(() => {
    audioEngine.setVolume(volume);
  }, [volume]);

  useEffect(() => {
    return audioEngine.subscribe(({ isPlaying: playing, currentTime, duration }) => {
      setPlaybackMeta(currentTime, duration, playing);
    });
  }, [setPlaybackMeta]);

  useEffect(() => {
    if (!currentTrack) return;
    void (async () => {
      await audioEngine.loadTrack(currentTrack, eq);
      if (isPlaying) await audioEngine.play();
      else audioEngine.pause();
    })();
  }, [currentTrack?.id, eq]);

  useEffect(() => {
    if (!currentTrack) return;
    if (isPlaying) void audioEngine.play(undefined, eq);
    else audioEngine.pause();
  }, [isPlaying, currentTrack, eq]);

  useEffect(() => {
    let unlisten: (() => void) | undefined;
    void listen("tray-play-pause", () => {
      useAppStore.setState((s) => ({ isPlaying: !s.isPlaying }));
    }).then((fn) => {
      unlisten = fn;
    });
    return () => unlisten?.();
  }, []);
}