import { invoke } from "@tauri-apps/api/core";
import { useEffect } from "react";
import { useAppStore } from "../store/useAppStore";
import type { Track } from "@lunaria/core";

interface ScannedTrackDto {
  id: string;
  path: string;
  title: string;
  artist: string;
  album: string;
  duration_ms: number;
}

function mapLocal(d: ScannedTrackDto): Track {
  return {
    id: d.id,
    title: d.title,
    artist: d.artist,
    album: d.album,
    durationMs: d.duration_ms,
    source: "local",
    ref: d.path,
  };
}

export function useAutoRescan(): void {
  const localFolder = useAppStore((s) => s.localFolder);
  const setLocalTracks = useAppStore((s) => s.setLocalTracks);

  useEffect(() => {
    if (!localFolder) return;
    void invoke<ScannedTrackDto[]>("scan_music_directory", { path: localFolder }).then((rows) => {
      setLocalTracks(rows.map(mapLocal));
    });
  }, [localFolder, setLocalTracks]);
}