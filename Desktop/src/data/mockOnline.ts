import type { Track } from "@lunaria/core";

function ytThumb(seed: string) {
  return `https://picsum.photos/seed/${encodeURIComponent(seed)}/400/400`;
}

export const mockJumpBackIn: Track[] = [
  {
    id: "mock-1",
    title: "Neon Nights",
    artist: "DRAGONzEMP",
    album: "Midnight Mix",
    durationMs: 214000,
    source: "online",
    ref: "mock_video_1",
    thumbnailUrl: ytThumb("neon-nights"),
  },
  {
    id: "mock-2",
    title: "Aurora Pulse",
    artist: "Synth Collective",
    album: "Phase 1 Demo",
    durationMs: 198000,
    source: "online",
    ref: "mock_video_2",
    thumbnailUrl: ytThumb("aurora-pulse"),
  },
  {
    id: "mock-3",
    title: "Cyber Rain",
    artist: "Lunaria FM",
    album: "Streams",
    durationMs: 245000,
    source: "online",
    ref: "mock_video_3",
    thumbnailUrl: ytThumb("cyber-rain"),
  },
  {
    id: "mock-4",
    title: "Vinyl Dreams",
    artist: "Celestial Neon",
    album: "Home Feed",
    durationMs: 221000,
    source: "online",
    ref: "mock_video_4",
    thumbnailUrl: ytThumb("vinyl-dreams"),
  },
];

export const moodChips = [
  "Chill",
  "Focus",
  "Workout",
  "Night Drive",
  "Synthwave",
  "Lo-Fi",
  "Bangla",
  "OST",
];

export const mockShowMore: Track[] = [
  ...mockJumpBackIn,
  {
    id: "mock-5",
    title: "Liquid Bezier",
    artist: "Visualizer Lab",
    album: "Mock",
    durationMs: 186000,
    source: "online",
    ref: "mock_video_5",
    thumbnailUrl: ytThumb("liquid-bezier"),
  },
  {
    id: "mock-6",
    title: "LED Spectrum",
    artist: "FFT Unit",
    album: "Mock",
    durationMs: 203000,
    source: "online",
    ref: "mock_video_6",
    thumbnailUrl: ytThumb("led-spectrum"),
  },
];