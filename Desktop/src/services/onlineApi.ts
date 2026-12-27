import type { Track } from "@lunaria/core";
import { invoke } from "@tauri-apps/api/core";

export interface OnlineTrackDto {
  video_id: string;
  title: string;
  channel: string;
  duration_ms: number;
  thumbnail_url: string;
}

export interface ToolStatus {
  available: boolean;
  path: string | null;
  bundled: boolean;
  version: string | null;
}

export interface OnlineToolsStatus {
  ytdlp: ToolStatus;
  ffmpeg: ToolStatus;
  ready: boolean;
}

export function trackFromDto(d: OnlineTrackDto): Track {
  return {
    id: d.video_id,
    title: d.title,
    artist: d.channel,
    album: "YouTube",
    durationMs: d.duration_ms,
    source: "online",
    ref: d.video_id,
    thumbnailUrl: d.thumbnail_url,
  };
}

export async function checkOnlineTools(): Promise<OnlineToolsStatus> {
  return invoke<OnlineToolsStatus>("check_online_tools");
}

export async function youtubeSearch(query: string, limit = 20): Promise<Track[]> {
  const rows = await invoke<OnlineTrackDto[]>("youtube_search", { query, limit });
  return rows.map(trackFromDto);
}

export async function youtubeSuggest(query: string): Promise<string[]> {
  return invoke<string[]>("youtube_suggest", { query });
}

export async function getStreamProxyPort(): Promise<number> {
  return invoke<number>("get_stream_proxy_port");
}

export async function getStreamProxyUrl(videoId: string): Promise<string> {
  const port = await getStreamProxyPort();
  return `http://127.0.0.1:${port}/stream/${encodeURIComponent(videoId)}`;
}

/** Same-origin CORS proxy for local files so AnalyserNode is not silenced by taint. */
export async function getLocalProxyUrl(filePath: string): Promise<string> {
  const port = await getStreamProxyPort();
  return `http://127.0.0.1:${port}/local?path=${encodeURIComponent(filePath)}`;
}

export async function downloadTrackMp3(track: Track, outputDir: string): Promise<string> {
  return invoke<string>("download_track_mp3_cmd", {
    videoId: track.ref,
    title: track.title,
    artist: track.artist,
    album: track.album,
    thumbnailUrl: track.thumbnailUrl ?? "",
    outputDir,
  });
}

export async function getDefaultDownloadDir(): Promise<string> {
  return invoke<string>("get_default_download_dir");
}

export async function openMiniPlayer(): Promise<void> {
  return invoke("open_mini_player");
}