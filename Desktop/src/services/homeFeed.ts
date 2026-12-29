import { recentPlayToTrack, type Playlist, type RecentPlay, type Track } from "@lunaria/core";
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

const TRENDING_QUERY: Record<MoodChip, string> = {
  All: "trending music this week",
  Synthwave: "synthwave retrowave mix",
  "Lo-Fi": "lo-fi hip hop beats",
  Bangla: "bangla hits mix",
  Hindi: "bollywood hits mix",
  OST: "best game ost mix",
  Gaming: "gaming music mix",
};

interface SeedSource {
  label: string;
  artistHint?: string;
  isFromHistory: boolean;
  kind: "search" | "saved" | "playlist" | "recent" | "artist";
}

function cleanTrackSeed(title: string): string {
  return title
    .replace(/\s{2,}/g, " ")
    .replace(/\([^)]*official[^)]*\)/gi, " ")
    .trim();
}

function artistHintFrom(raw: string): string | undefined {
  const cleaned = raw.replace(/\s*-\s*Topic$/i, "").trim();
  if (!cleaned || /youtube/i.test(cleaned)) return undefined;
  return cleaned;
}

/** Same seed strategy as Android `OnlineViewModel.buildSeedPool`. */
export function buildSeedPool(
  history: string[],
  saved: Track[],
  playlists: Playlist[],
  recentPlays: RecentPlay[],
): SeedSource[] {
  const seeds: SeedSource[] = [];
  const seen = new Set<string>();

  const push = (seed: SeedSource) => {
    const key = seed.label.toLowerCase();
    if (!seed.label || seen.has(key)) return;
    seen.add(key);
    seeds.push(seed);
  };

  for (const raw of history.slice(0, 15)) {
    const clean = raw.trim();
    if (clean) push({ label: clean, isFromHistory: true, kind: "search" });
  }

  for (const track of saved.slice(0, 10)) {
    push({
      label: cleanTrackSeed(track.title),
      artistHint: artistHintFrom(track.artist),
      isFromHistory: false,
      kind: "saved",
    });
  }

  const playlistTracks = playlists.flatMap((p) => p.tracks);
  for (const track of playlistTracks.slice(0, 12)) {
    push({
      label: cleanTrackSeed(track.title),
      artistHint: artistHintFrom(track.artist),
      isFromHistory: false,
      kind: "playlist",
    });
  }

  for (const play of recentPlays.slice(0, 12)) {
    push({
      label: cleanTrackSeed(play.title),
      artistHint: artistHintFrom(play.channel),
      isFromHistory: false,
      kind: "recent",
    });
  }

  const artistCounts = new Map<string, number>();
  const bump = (name?: string) => {
    if (!name) return;
    const key = name.toLowerCase();
    artistCounts.set(key, (artistCounts.get(key) ?? 0) + 1);
  };
  for (const t of saved) bump(artistHintFrom(t.artist));
  for (const t of playlistTracks) bump(artistHintFrom(t.artist));
  for (const p of recentPlays) bump(artistHintFrom(p.channel));
  const topArtists = [...artistCounts.entries()]
    .sort((a, b) => b[1] - a[1])
    .slice(0, 6)
    .map(([name]) => name);
  for (const artist of topArtists) {
    push({
      label: artist,
      artistHint: artist,
      isFromHistory: false,
      kind: "artist",
    });
  }

  return seeds;
}

const VARIATIONS: ((s: SeedSource) => string)[] = [
  (s) => `${s.artistHint ?? s.label} official audio`,
  (s) => `${s.artistHint ?? s.label} mix`,
  (s) => `${s.artistHint ?? s.label} best songs`,
  (s) => `${s.label} vibe`,
  (s) => `${s.label} similar songs`,
  (s) => `${s.label} acoustic`,
];

export function buildVariedQueries(seeds: SeedSource[], desiredCount: number, startVariation = 0) {
  const chosen: { seed: SeedSource; query: string }[] = [];
  const used = new Set<string>();
  const shuffled = [...seeds].sort(() => Math.random() - 0.5);

  for (let round = 0; round < VARIATIONS.length + 1; round++) {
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

function takeUnique(tracks: Track[], seen: Set<string>, limit: number): Track[] {
  const out: Track[] = [];
  for (const t of tracks) {
    if (seen.has(t.ref)) continue;
    seen.add(t.ref);
    out.push(t);
    if (out.length >= limit) break;
  }
  return out;
}

export interface HomeFeedResult {
  jumpBackIn: Track[];
  becauseLabel: string | null;
  becauseTracks: Track[];
  madeForYou: Track[];
  trending: Track[];
  overflow: Track[];
  error?: string;
}

export async function loadHomeFeed(
  history: string[],
  saved: Track[],
  playlists: Playlist[],
  recentPlays: RecentPlay[],
  mood: MoodChip,
  seen: Set<string>,
): Promise<HomeFeedResult> {
  const seeds = buildSeedPool(history, saved, playlists, recentPlays);
  const jumpSeen = new Set<string>();
  const jumpBackIn = takeUnique(
    [
      ...recentPlays.map(recentPlayToTrack),
      ...saved,
      ...playlists.flatMap((p) => p.tracks),
    ],
    jumpSeen,
    12,
  );

  const suffix = MOOD_SUFFIX[mood] ?? "";
  const trendingQuery = TRENDING_QUERY[mood] ?? TRENDING_QUERY.All;
  const { chosen } = buildVariedQueries(seeds, 5, 0);

  const featuredSeed =
    seeds.find((s) => s.kind === "recent" || s.kind === "saved" || s.kind === "artist") ??
    seeds.find((s) => s.isFromHistory) ??
    seeds[0];

  const queryJobs: { seed: SeedSource | null; query: string; bucket: "because" | "taste" | "trending" }[] = [
    ...chosen.slice(0, 2).map((c) => ({ seed: c.seed, query: `${c.query}${suffix}`, bucket: "because" as const })),
    ...chosen.slice(2, 4).map((c) => ({ seed: c.seed, query: `${c.query}${suffix}`, bucket: "taste" as const })),
    { seed: null, query: trendingQuery, bucket: "trending" as const },
  ];
  if (chosen[4]) {
    queryJobs.push({ seed: chosen[4].seed, query: `${chosen[4].query}${suffix}`, bucket: "taste" });
  }
  if (queryJobs.length < 5) {
    queryJobs.push({ seed: null, query: "chill synthwave music", bucket: "trending" });
  }

  const becauseBuckets: Track[][] = [];
  const tasteBuckets: Track[][] = [];
  const trendingBuckets: Track[][] = [];
  let firstError: string | undefined;

  const results = await Promise.all(
    queryJobs.map(async (job) => {
      try {
        const list = await youtubeSearch(job.query, 16);
        return { job, list, error: undefined as string | undefined };
      } catch (e) {
        return { job, list: [] as Track[], error: e instanceof Error ? e.message : String(e) };
      }
    }),
  );

  for (const { job, list, error } of results) {
    if (error && !firstError) firstError = error;
    const deduped = list.filter((t) => {
      if (seen.has(t.ref)) return false;
      seen.add(t.ref);
      return true;
    });
    if (!deduped.length) continue;
    if (job.bucket === "because") becauseBuckets.push(deduped);
    else if (job.bucket === "trending") trendingBuckets.push(deduped);
    else tasteBuckets.push(deduped);
  }

  let becauseTracks = interleaveLists(becauseBuckets).slice(0, 12);
  let madeForYou = interleaveLists(tasteBuckets).slice(0, 16);
  let trending = interleaveLists(trendingBuckets).slice(0, 16);

  if (!becauseTracks.length && madeForYou.length) {
    becauseTracks = madeForYou.slice(0, 8);
    madeForYou = madeForYou.slice(8);
  }
  if (!trending.length) {
    const rest = [...madeForYou.slice(12), ...becauseTracks.slice(8)];
    trending = rest.slice(0, 12);
  }

  const used = new Set([...becauseTracks, ...madeForYou, ...trending].map((t) => t.ref));
  const overflowPool = interleaveLists([...becauseBuckets, ...tasteBuckets, ...trendingBuckets]).filter(
    (t) => !used.has(t.ref),
  );

  const uniqueCount = new Set([...jumpBackIn, ...becauseTracks, ...madeForYou, ...trending, ...overflowPool].map((t) => t.ref))
    .size;
  if (uniqueCount < 40 && overflowPool.length < 8) {
    try {
      const extra = await youtubeSearch(`${trendingQuery} 2024`, 16);
      for (const t of extra) {
        if (seen.has(t.ref)) continue;
        seen.add(t.ref);
        overflowPool.push(t);
      }
    } catch {
      /* ignore extra fill errors */
    }
  }

  const becauseLabel = featuredSeed
    ? featuredSeed.artistHint || featuredSeed.label
    : seeds[0]?.label ?? null;

  const hasRows = becauseTracks.length || madeForYou.length || trending.length || jumpBackIn.length;
  return {
    jumpBackIn,
    becauseLabel,
    becauseTracks,
    madeForYou,
    trending,
    overflow: overflowPool.slice(0, 40),
    error: hasRows ? undefined : firstError,
  };
}

export async function fetchMoreHomeTracks(
  history: string[],
  saved: Track[],
  playlists: Playlist[],
  recentPlays: RecentPlay[],
  mood: MoodChip,
  seen: Set<string>,
  startVariation: number,
): Promise<{ tracks: Track[]; nextVariation: number }> {
  const seeds = buildSeedPool(history, saved, playlists, recentPlays);
  const suffix = MOOD_SUFFIX[mood] ?? "";
  const { chosen, nextVariation } = buildVariedQueries(seeds.length ? seeds : [{ label: "music", isFromHistory: false, kind: "search" }], 2, startVariation);
  const buckets: Track[][] = [];
  await Promise.all(
    chosen.map(async ({ query }) => {
      try {
        const list = await youtubeSearch(`${query}${suffix}`, 16);
        const deduped = list.filter((t) => {
          if (seen.has(t.ref)) return false;
          seen.add(t.ref);
          return true;
        });
        if (deduped.length) buckets.push(deduped);
      } catch {
        /* skip failed extra query */
      }
    }),
  );
  return { tracks: interleaveLists(buckets), nextVariation };
}
