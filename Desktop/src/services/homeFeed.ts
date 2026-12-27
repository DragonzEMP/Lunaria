import type { Track } from "@lunaria/core";
import { youtubeSearch } from "./onlineApi";

export type MoodChip =
  | "All"
  | "Synthwave"
  | "Lo-Fi"
  | "Bangla"
  | "Hindi"
  | "OST"
  | "Gaming";

export const MOOD_CHIPS: MoodChip[] = ["All", "Synthwave", "Lo-Fi", "Bangla", "Hindi", "OST", "Gaming"];

const MOOD_SUFFIX: Record<MoodChip, string> = {
  All: "",
  Synthwave: " synthwave mix",
  "Lo-Fi": " lo-fi chill",
  Bangla: " bangla song",
  Hindi: " hindi song",
  OST: " game ost",
  Gaming: " gaming music",
};

interface SeedSource {
  label: string;
  artistHint?: string;
  isFromHistory: boolean;
}

function cleanTrackSeed(title: string): string {
  return title.replace(/\s{2,}/g, " ").trim();
}

export function buildSeedPool(history: string[], saved: Track[]): SeedSource[] {
  const seeds: SeedSource[] = [];
  const seen = new Set<string>();
  for (const raw of history.slice(0, 10)) {
    const clean = raw.trim();
    const key = clean.toLowerCase();
    if (clean && !seen.has(key)) {
      seen.add(key);
      seeds.push({ label: clean, isFromHistory: true });
    }
  }
  for (const track of saved.slice(0, 5)) {
    const cleanTitle = cleanTrackSeed(track.title);
    const key = cleanTitle.toLowerCase();
    const artistHint = track.artist.replace(/\s*-\s*Topic$/i, "").trim();
    if (cleanTitle && !seen.has(key)) {
      seen.add(key);
      seeds.push({
        label: cleanTitle,
        artistHint: artistHint && !/youtube/i.test(artistHint) ? artistHint : undefined,
        isFromHistory: false,
      });
    }
  }
  return seeds;
}

const VARIATIONS: ((s: SeedSource) => string)[] = [
  (s) => `${s.label} official audio`,
  (s) => `${s.label} remix`,
  (s) => `${(s.artistHint ?? s.label)} best songs`,
  (s) => `${s.label} vibe`,
  (s) => `${s.label} mix`,
  (s) => `${s.label} acoustic`,
];

export function buildVariedQueries(seeds: SeedSource[], desiredCount: number, startVariation = 0) {
  const chosen: { seed: SeedSource; query: string }[] = [];
  const used = new Set<string>();
  const shuffled = [...seeds].sort(() => Math.random() - 0.5);

  for (let round = 0; round < VARIATIONS.length; round++) {
    const idx = (startVariation + round) % VARIATIONS.length;
    const builder = VARIATIONS[idx];
    for (const seed of shuffled) {
      const query = builder(seed).trim();
      const key = query.toLowerCase();
      if (used.has(key)) continue;
      used.add(key);
      chosen.push({ seed, query });
      if (chosen.length >= desiredCount) return { chosen, nextVariation: (idx + 1) % VARIATIONS.length };
    }
  }
  return { chosen, nextVariation: (startVariation + 1) % VARIATIONS.length };
}

function interleaveLists(buckets: Track[][]): Track[] {
  const out: Track[] = [];
  let depth = 0;
  let added = true;
  while (added) {
    added = false;
    for (const bucket of buckets) {
      if (depth < bucket.length) {
        out.push(bucket[depth]);
        added = true;
      }
    }
    depth++;
  }
  return out;
}

export interface HomeFeedResult {
  quickPicks: Track[];
  seedQuery: string | null;
  seedTracks: Track[];
  tasteTracks: Track[];
  overflow: Track[];
  error?: string;
}

export async function loadHomeFeed(
  history: string[],
  saved: Track[],
  mood: MoodChip,
  seen: Set<string>,
): Promise<HomeFeedResult> {
  const seeds = buildSeedPool(history, saved);
  if (!seeds.length) {
    const fallback = await youtubeSearch("chill synthwave music", 12);
    return {
      quickPicks: fallback.slice(0, 8),
      seedQuery: "Discover",
      seedTracks: fallback.slice(0, 6),
      tasteTracks: fallback.slice(6),
      overflow: [],
    };
  }

  const suffix = MOOD_SUFFIX[mood] ?? "";
  const { chosen } = buildVariedQueries(seeds, 3, 0);
  const buckets: Track[][] = [];
  const historySeeds = seeds.filter((s) => s.isFromHistory);
  const featuredSeed = (historySeeds.length ? historySeeds : seeds)[Math.floor(Math.random() * seeds.length)];

  let featured: Track[] = [];
  let firstError: string | undefined;

  for (const { seed, query } of chosen) {
    try {
      const list = await youtubeSearch(`${query}${suffix}`, 12);
      const deduped = list.filter((t) => {
        if (seen.has(t.ref)) return false;
        seen.add(t.ref);
        return true;
      });
      if (seed.label.toLowerCase() === featuredSeed.label.toLowerCase() && !featured.length && deduped.length) {
        featured = deduped.slice(0, 6);
        const rest = deduped.slice(6);
        if (rest.length) buckets.push(rest);
      } else if (deduped.length) {
        buckets.push(deduped);
      }
    } catch (e) {
      firstError = e instanceof Error ? e.message : String(e);
    }
  }

  const interleaved = interleaveLists(buckets);
  if (!featured.length && interleaved.length) featured = interleaved.slice(0, 6);
  const featuredIds = new Set(featured.map((t) => t.ref));
  const remaining = interleaved.filter((t) => !featuredIds.has(t.ref));
  const quickPicks = [...remaining].sort(() => Math.random() - 0.5).slice(0, 8);
  const quickIds = new Set(quickPicks.map((t) => t.ref));
  const tasteCandidates = remaining.filter((t) => !quickIds.has(t.ref));
  const tasteTracks = tasteCandidates.slice(0, 8);
  const overflow = tasteCandidates.slice(8);

  return {
    quickPicks,
    seedQuery: featuredSeed.label,
    seedTracks: featured,
    tasteTracks,
    overflow,
    error: featured.length || quickPicks.length ? undefined : firstError,
  };
}