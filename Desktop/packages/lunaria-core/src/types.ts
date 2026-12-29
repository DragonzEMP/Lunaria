export type VisualizerStyleId = "led_spectrum" | "aurora_wave" | "cyber_pulse";

export interface VisualizerStyleMeta {
  id: VisualizerStyleId;
  title: string;
  description: string;
}

export const visualizerStyles: VisualizerStyleMeta[] = [
  {
    id: "led_spectrum",
    title: "Neon LED Spectrum",
    description: "Segmented rainbow LED blocks with neon floor reflection",
  },
  {
    id: "aurora_wave",
    title: "Liquid Aurora Wave",
    description: "Flowing cyan, purple & magenta Bezier wave ribbons",
  },
  {
    id: "cyber_pulse",
    title: "Cyber Pulse",
    description: "Sleek neon pulse bars with gravity peak-hold dots",
  },
];

export type PlaybackMode = "local" | "online";

export type TrackSource = "local" | "online";

export interface Track {
  id: string;
  title: string;
  artist: string;
  album: string;
  durationMs: number;
  source: TrackSource;
  /** Local filesystem path or online videoId */
  ref: string;
  thumbnailUrl?: string;
  coverArtUrl?: string;
}

export interface QueueItem {
  id: string;
  track: Track;
  addedAt: number;
}

export interface Playlist {
  id: string;
  name: string;
  tracks: Track[];
  createdAt: number;
  updatedAt: number;
}

export interface EqBandState {
  index: number;
  centerFreqHz: number;
  label: string;
  gainDb: number;
}

export interface EqState {
  enabled: boolean;
  preset: string;
  bands: EqBandState[];
  preampGainDb: number;
  baselinePreampGainDb: number;
  autoPreampEnabled: boolean;
}

export const EQ_TARGET_FREQUENCIES_HZ = [60, 230, 910, 3000, 8000, 12000, 14000, 16000] as const;
export const EQ_FREQUENCY_LABELS = [
  "60Hz",
  "230Hz",
  "910Hz",
  "3kHz",
  "8kHz",
  "12kHz",
  "14kHz",
  "16kHz",
] as const;

export function createDefaultEqState(): EqState {
  return {
    enabled: true,
    preset: "Electronic",
    preampGainDb: 6,
    baselinePreampGainDb: 6,
    autoPreampEnabled: true,
    bands: EQ_TARGET_FREQUENCIES_HZ.map((hz, index) => ({
      index,
      centerFreqHz: hz,
      label: EQ_FREQUENCY_LABELS[index],
      gainDb: 0,
    })),
  };
}

export interface LyricLine {
  timeMs: number;
  text: string;
  /** Empty LRC timestamps (`[01:42.00]` with no words) mark instrumental gaps. */
  instrumental?: boolean;
}