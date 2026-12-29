import type { LyricLine } from "./types";

export interface LyricsResult {
  syncedLines: LyricLine[];
  plainLines: string[];
  isSynced: boolean;
}

export interface ActiveLyricState {
  /** Index of the sung line, or -1 when none / instrumental gap. */
  index: number;
  instrumental: boolean;
}

export const LYRICS_OFFSET_STEP_MS = 500;
export const LYRICS_OFFSET_MIN_MS = -8000;
export const LYRICS_OFFSET_MAX_MS = 8000;
export const LYRICS_GAP_THRESHOLD_MS = 10_000;
/** @deprecated No longer used; lines stay active until the next LRC timestamp. */
export const LYRICS_LINE_HOLD_MS = 5500;

const LYRICS_CACHE_VERSION = 4;
const USER_AGENT = "LunariaDesktop/3.1.2 (https://github.com/DragonzEMP/Lunaria)";
const LOG_TAG = "LunariaLyrics";

const noiseTagRegex =
  /[\(\[]\s*(?:official(?:\s+(?:hd|4k|hq|music|lyric|lyrics|audio|visualizer|upgrade))*\s*(?:video|audio|mv|m\/v)?|4k\s*upgrade|lyric(?:s)?(?:\s+video)?|audio(?:\s+only)?|visualizer|music\s+video|hd|4k|hq|upgrade|explicit|clean|live(?:\s+at\s+[^\)\]]*)?|remaster(?:ed)?(?:\s+\d{4})?|acoustic(?:\s+version)?|sped\s+up|slowed(?:\s*\+\s*reverb)?|full\s+song|prod\.?[^\)\]]*|feat\.?[^\)\]]*|ft\.?[^\)\]]*)\s*[\)\]]/gi;

const residualBracketNoiseRegex =
  /[\(\[][^\)\]]*(?:official|video|audio|lyric|visualizer|\bhd\b|\b4k\b|upgrade|remaster|explicit|clean|music\s+video)[^\)\]]*[\)\]]/gi;

const trailingFeatRegex = /\s+(?:feat\.?|ft\.?|featuring)\s+.+$/i;
const lrcTimestampRegex = /\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]/g;
const variantNoiseRegex = /\b(slowed|sped up|speed up|nightcore|live|karaoke|instrumental|8d audio|cover)\b/i;

const cache = new Map<string, LyricsResult>();

export function clampLyricsOffsetMs(ms: number): number {
  const stepped = Math.round(ms / LYRICS_OFFSET_STEP_MS) * LYRICS_OFFSET_STEP_MS;
  return Math.max(LYRICS_OFFSET_MIN_MS, Math.min(LYRICS_OFFSET_MAX_MS, stepped));
}

export function formatLyricsOffset(ms: number): string {
  const sec = ms / 1000;
  if (sec === 0) return "0.0s";
  const sign = sec > 0 ? "+" : "−";
  return `${sign}${Math.abs(sec).toFixed(1)}s`;
}

/**
 * Maps playback time to the active lyric. Empty LRC timestamps and long intros
 * (>10s before the first line) show as instrumental; sung lines stay highlighted
 * until the next timestamp. Keep in sync with Android `resolveActiveLyric`.
 */
export function resolveActiveLyric(
  lines: LyricLine[],
  timeMs: number,
  gapMs = LYRICS_GAP_THRESHOLD_MS,
): ActiveLyricState {
  if (!lines.length) return { index: -1, instrumental: false };

  if (timeMs < lines[0].timeMs) {
    const intro = lines[0].timeMs;
    if (intro >= gapMs && timeMs < intro) {
      return { index: -1, instrumental: timeMs > 400 };
    }
    return { index: -1, instrumental: false };
  }

  let idx = -1;
  for (let i = 0; i < lines.length; i++) {
    if (lines[i].timeMs <= timeMs) idx = i;
    else break;
  }
  if (idx < 0) return { index: -1, instrumental: false };

  const line = lines[idx];
  if (line.instrumental || !line.text.trim()) {
    return { index: idx, instrumental: true };
  }
  return { index: idx, instrumental: false };
}

function stripYouTubeNoise(raw: string): string {
  return raw
    .replace(noiseTagRegex, " ")
    .replace(residualBracketNoiseRegex, " ")
    .replace(trailingFeatRegex, "")
    .replace(/\s{2,}/g, " ")
    .trim()
    .replace(/^[-–—"' ]+|[-–—"' ]+$/g, "");
}

function artistNamesMatch(a: string, b: string): boolean {
  const ca = cleanArtistName(a);
  const cb = cleanArtistName(b);
  if (!ca || !cb) return false;
  const na = normalizeName(ca);
  const nb = normalizeName(cb);
  if (na === nb) return true;
  if (na.length >= 3 && nb.includes(na)) return true;
  if (nb.length >= 3 && na.includes(nb)) return true;
  return tokenOverlap(ca, cb) >= 0.75;
}

/** Resolves both `Title - Artist` and `Artist - Title` using channel / metadata artist. */
function splitDashTitleAndArtist(
  workingTitle: string,
  rawArtist: string,
  knownArtist: string,
): { title: string; artist: string } | null {
  for (const sep of [" - ", " – ", " — "]) {
    const idx = workingTitle.indexOf(sep);
    if (idx <= 0) continue;
    const left = workingTitle.slice(0, idx).trim();
    const right = workingTitle.slice(idx + sep.length).trim();
    if (!left || !right) continue;

    const metaArtist = cleanArtistName(knownArtist);
    const leftIsArtist = artistNamesMatch(left, metaArtist);
    const rightIsArtist = artistNamesMatch(right, metaArtist);
    const weakChannel =
      !metaArtist || /topic|vevo|youtube/i.test(rawArtist) || /^unknown/i.test(rawArtist);

    if (rightIsArtist && !leftIsArtist) {
      return { title: stripYouTubeNoise(left), artist: cleanArtistName(right) };
    }
    if (leftIsArtist && !rightIsArtist) {
      return { title: stripYouTubeNoise(right), artist: cleanArtistName(left) };
    }
    if (weakChannel) {
      return { title: stripYouTubeNoise(left), artist: cleanArtistName(right) };
    }
    if (leftIsArtist && rightIsArtist) {
      return { title: stripYouTubeNoise(right), artist: cleanArtistName(left) };
    }
    return { title: stripYouTubeNoise(left), artist: cleanArtistName(right) };
  }
  return null;
}

export function extractCleanTitleAndArtist(rawTitle: string, rawArtist: string): { title: string; artist: string } {
  const head = rawTitle.split(" | ")[0];
  let working = stripYouTubeNoise(head);
  let artist = cleanArtistName(rawArtist);

  const split = splitDashTitleAndArtist(working, rawArtist, artist);
  if (split) {
    working = split.title;
    artist = split.artist || artist;
  }

  const title = stripYouTubeNoise(working);
  return { title, artist };
}

function cleanArtistName(raw: string): string {
  let cleaned = raw.trim();
  if (/^(unknown|unknown artist|<unknown>)$/i.test(cleaned)) return "";
  cleaned = cleaned.replace(/\s*-\s*Topic$/i, "").replace(/\s+Official$/i, "").trim();
  if (cleaned.length > 4 && /vevo$/i.test(cleaned)) cleaned = cleaned.slice(0, -4).trim();
  return cleaned.replace(trailingFeatRegex, "").trim();
}

export function parseSyncedLrc(lrcContent: string): LyricLine[] {
  const lines: LyricLine[] = [];
  for (const rawLine of lrcContent.split("\n")) {
    const matches = [...rawLine.matchAll(lrcTimestampRegex)];
    if (!matches.length) continue;
    const text = rawLine.replace(lrcTimestampRegex, "").trim();
    const instrumental = !text;
    for (const match of matches) {
      const minutes = Number(match[1]);
      const seconds = Number(match[2]);
      const fracStr = match[3] ?? "";
      let millis = 0;
      if (fracStr.length === 1) millis = Number(fracStr) * 100;
      else if (fracStr.length === 2) millis = Number(fracStr) * 10;
      else if (fracStr.length >= 3) millis = Number(fracStr.slice(0, 3));
      lines.push({
        timeMs: minutes * 60_000 + seconds * 1_000 + millis,
        text,
        instrumental,
      });
    }
  }
  return lines.sort((a, b) => a.timeMs - b.timeMs);
}

interface LrcCandidate {
  trackName: string;
  artistName: string;
  duration: number;
  instrumental: boolean;
  result: LyricsResult;
}

function parseCandidate(obj: Record<string, unknown>): LrcCandidate {
  const trackName = typeof obj.trackName === "string" ? obj.trackName : typeof obj.name === "string" ? obj.name : "";
  const artistName = typeof obj.artistName === "string" ? obj.artistName : "";
  const duration = typeof obj.duration === "number" ? obj.duration : Number(obj.duration) || 0;
  const instrumentalFlag = obj.instrumental === true;
  return {
    trackName,
    artistName,
    duration,
    instrumental: instrumentalFlag,
    result: parseTrackJson(obj),
  };
}

function parseTrackJson(obj: Record<string, unknown>): LyricsResult {
  const syncedRaw = typeof obj.syncedLyrics === "string" ? obj.syncedLyrics : "";
  if (syncedRaw.trim()) {
    const syncedLines = parseSyncedLrc(syncedRaw);
    if (syncedLines.length) return { syncedLines, plainLines: [], isSynced: true };
  }
  const plainRaw = typeof obj.plainLyrics === "string" ? obj.plainLyrics : "";
  if (plainRaw.trim()) {
    const plainLines = plainRaw
      .split("\n")
      .map((l) => l.trim())
      .filter(Boolean);
    if (plainLines.length) return { syncedLines: [], plainLines, isSynced: false };
  }
  return { syncedLines: [], plainLines: [], isSynced: false };
}

function normalizeName(s: string): string {
  return s
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, " ")
    .replace(/\s{2,}/g, " ")
    .trim();
}

function tokenOverlap(a: string, b: string): number {
  const ta = new Set(normalizeName(a).split(" ").filter(Boolean));
  const tb = new Set(normalizeName(b).split(" ").filter(Boolean));
  if (!ta.size || !tb.size) return 0;
  let hit = 0;
  for (const t of ta) if (tb.has(t)) hit++;
  return hit / Math.max(ta.size, tb.size);
}

/** Title-only gate; artist match never substitutes for a failed title check. */
export function passesTitleGate(trackName: string, queryTitle: string): boolean {
  const nt = normalizeName(queryTitle);
  const nc = normalizeName(trackName);
  if (!nt || !nc) return false;
  if (nc === nt) return true;

  const overlap = tokenOverlap(trackName, queryTitle);
  if (overlap >= 0.5) return true;

  const shorter = nt.length <= nc.length ? nt : nc;
  const longer = nt.length > nc.length ? nt : nc;
  if (shorter.length >= 5 && longer.includes(shorter)) {
    const words = shorter.split(" ").filter(Boolean);
    if (words.length >= 2) return true;
  }
  return false;
}

/** Reject LRCLIB hits that do not strongly match the cleaned query title (and artist when known). */
export function passesLrcMatchGate(
  trackName: string,
  artistName: string,
  queryTitle: string,
  queryArtist: string,
): boolean {
  if (!passesTitleGate(trackName, queryTitle)) return false;

  const qa = queryArtist.trim();
  if (!qa) return true;

  const artistOverlap = tokenOverlap(artistName, qa);
  const na = normalizeName(qa);
  const nca = normalizeName(artistName);
  return (
    artistOverlap >= 0.4 ||
    na === nca ||
    (na.length >= 3 && nca.includes(na)) ||
    (nca.length >= 3 && na.includes(nca))
  );
}

function candidateHasLyrics(c: LrcCandidate): boolean {
  return (c.result.isSynced && c.result.syncedLines.length > 0) || c.result.plainLines.length > 0;
}

function lyricsLog(message: string, detail?: unknown): void {
  if (typeof console !== "undefined") {
    if (detail !== undefined) console.info(`[${LOG_TAG}]`, message, detail);
    else console.info(`[${LOG_TAG}]`, message);
  }
}

/** Title/artist-first scoring; duration is only a tie-breaker. Keep in sync with Android. */
export function scoreLrcCandidate(
  trackName: string,
  artistName: string,
  durationSec: number,
  queryTitle: string,
  queryArtist: string,
  wantDurationSec: number,
  hasSynced: boolean,
  isInstrumentalHit: boolean,
): number {
  if (!passesLrcMatchGate(trackName, artistName, queryTitle, queryArtist)) {
    return Number.NEGATIVE_INFINITY;
  }

  let score = 0;
  score += tokenOverlap(trackName, queryTitle) * 100;
  if (queryArtist.trim()) score += tokenOverlap(artistName, queryArtist) * 80;

  if (wantDurationSec > 0 && durationSec > 0) {
    const delta = Math.abs(durationSec - wantDurationSec);
    if (delta <= 2) score += 25;
    else if (delta <= 5) score += 18;
    else if (delta <= 10) score += 10;
    else if (delta <= 15) score += 4;
  }

  const blob = `${trackName} ${artistName}`;
  const queryBlob = `${queryTitle} ${queryArtist}`;
  if (!variantNoiseRegex.test(queryBlob) && variantNoiseRegex.test(blob)) score -= 40;
  if (isInstrumentalHit) score -= 80;
  if (hasSynced) score += 20;
  return score;
}

function formatCandidateLabel(c: LrcCandidate): string {
  return `${c.trackName} — ${c.artistName} (${c.duration}s)`;
}

function pickBest(
  candidates: LrcCandidate[],
  title: string,
  artist: string,
  durationSec: number,
): { result: LyricsResult; label: string; score: number; reason: string } | null {
  const scored: { c: LrcCandidate; score: number }[] = [];
  for (const c of candidates) {
    if (!candidateHasLyrics(c)) continue;
    const score = scoreLrcCandidate(
      c.trackName,
      c.artistName,
      c.duration,
      title,
      artist,
      durationSec,
      c.result.isSynced,
      c.instrumental,
    );
    if (!Number.isFinite(score)) continue;
    scored.push({ c, score });
  }
  if (!scored.length) return null;

  scored.sort((a, b) => b.score - a.score);
  const top = scored.slice(0, 6).map(({ c, score }) => ({ label: formatCandidateLabel(c), score }));
  lyricsLog("scored candidates", top);

  const bestSynced = scored.find(({ c }) => c.result.isSynced && c.result.syncedLines.length > 0);
  const pick = bestSynced ?? scored[0];
  const via = bestSynced ? "best synced match" : "best plain match";
  return {
    result: pick.c.result,
    label: formatCandidateLabel(pick.c),
    score: pick.score,
    reason: via,
  };
}

function tryAcceptGetCandidate(c: LrcCandidate | null, title: string, artist: string): LyricsResult | null {
  if (!c || !candidateHasLyrics(c)) return null;
  lyricsLog(`/api/get response: ${formatCandidateLabel(c)}`);
  if (!passesLrcMatchGate(c.trackName, c.artistName, title, artist)) {
    const titleOk = passesTitleGate(c.trackName, title);
    lyricsLog(
      `rejected /api/get hit (gate): ${formatCandidateLabel(c)} titleGate=${titleOk} queryTitle="${title}"`,
    );
    return null;
  }
  return c.result;
}

async function fetchJson(url: string): Promise<unknown | null> {
  const res = await fetch(url, { headers: { "User-Agent": USER_AGENT } });
  if (!res.ok) return null;
  return res.json();
}

async function fetchFromGet(
  title: string,
  artist: string,
  album: string,
  durationSec: number,
): Promise<LrcCandidate | null> {
  const params = new URLSearchParams({
    track_name: title,
    artist_name: artist,
  });
  if (album) params.set("album_name", album);
  if (durationSec > 0) params.set("duration", String(durationSec));
  const json = await fetchJson(`https://lrclib.net/api/get?${params}`);
  if (!json || typeof json !== "object") return null;
  return parseCandidate(json as Record<string, unknown>);
}

async function fetchFromSearch(params: URLSearchParams): Promise<LrcCandidate[]> {
  const json = await fetchJson(`https://lrclib.net/api/search?${params}`);
  if (!Array.isArray(json)) return [];
  return json.filter((item) => item && typeof item === "object").map((item) => parseCandidate(item as Record<string, unknown>));
}

export async function fetchLyrics(
  rawTitle: string,
  rawArtist: string,
  rawAlbum = "",
  durationMs = 0,
  cacheKeyOverride?: string,
): Promise<LyricsResult> {
  const durationSec = durationMs > 0 ? Math.floor(durationMs / 1000) : 0;
  const cacheKey = `v${LYRICS_CACHE_VERSION}|${(cacheKeyOverride ?? `${rawTitle}|${rawArtist}`).trim().toLowerCase()}|${durationSec}`;
  const hit = cache.get(cacheKey);
  if (hit) return hit;

  const { title, artist } = extractCleanTitleAndArtist(rawTitle, rawArtist);
  if (!title) return { syncedLines: [], plainLines: [], isSynced: false };

  const album =
    rawAlbum && !/youtube music|<unknown>/i.test(rawAlbum) ? rawAlbum.trim() : "";

  lyricsLog("query", {
    rawTitle,
    rawArtist,
    cleanedTitle: title,
    cleanedArtist: artist,
    durationSec,
    album: album || undefined,
  });

  const empty: LyricsResult = { syncedLines: [], plainLines: [], isSynced: false };
  let finalResult = empty;

  if (artist) {
    if (durationSec > 0) {
      const withDur = await fetchFromGet(title, artist, album, durationSec);
      const accepted = tryAcceptGetCandidate(withDur, title, artist);
      if (accepted) {
        lyricsLog(`chosen via /api/get (with duration): ${withDur ? formatCandidateLabel(withDur) : ""}`);
        finalResult = accepted;
      }
    }
    if (!finalResult.isSynced && !finalResult.plainLines.length) {
      const noDur = await fetchFromGet(title, artist, "", 0);
      const accepted = tryAcceptGetCandidate(noDur, title, artist);
      if (accepted) {
        lyricsLog(`chosen via /api/get (no duration): ${noDur ? formatCandidateLabel(noDur) : ""}`);
        finalResult = accepted;
      }
    }
  }

  if (!finalResult.isSynced && !finalResult.plainLines.length) {
    const pool: LrcCandidate[] = [];
    if (artist) {
      pool.push(...(await fetchFromSearch(new URLSearchParams({ track_name: title, artist_name: artist }))));
    }
    pool.push(
      ...(await fetchFromSearch(new URLSearchParams({ q: artist ? `${title} ${artist}` : title }))),
    );
    if (artist) {
      pool.push(...(await fetchFromSearch(new URLSearchParams({ q: title }))));
    }

    const picked = pickBest(pool, title, artist, durationSec);
    if (picked) {
      lyricsLog(`chosen via search (${picked.reason}, score=${picked.score}): ${picked.label}`);
      finalResult = picked.result;
    } else {
      lyricsLog("no matching lyrics after search");
    }
  }

  cache.set(cacheKey, finalResult);
  return finalResult;
}
