import type { LyricLine } from "./types";

export interface LyricsResult {
  syncedLines: LyricLine[];
  plainLines: string[];
  isSynced: boolean;
}

const USER_AGENT = "LunariaDesktop/0.2 (https://github.com/DragonzEMP/Lunaria)";

const noiseTagRegex =
  /[\(\[]\s*(?:official(?:\s+(?:hd|4k|hq|music|lyric|lyrics|audio|visualizer))*\s*(?:video|audio|mv|m\/v)?|lyric(?:s)?(?:\s+video)?|audio(?:\s+only)?|visualizer|music\s+video|hd|4k|hq|explicit|clean|live(?:\s+at\s+[^\)\]]*)?|remaster(?:ed)?(?:\s+\d{4})?|acoustic(?:\s+version)?|sped\s+up|slowed(?:\s*\+\s*reverb)?|full\s+song|prod\.?[^\)\]]*|feat\.?[^\)\]]*|ft\.?[^\)\]]*)\s*[\)\]]/gi;

const trailingFeatRegex = /\s+(?:feat\.?|ft\.?|featuring)\s+.+$/i;
const lrcTimestampRegex = /\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]/g;

const cache = new Map<string, LyricsResult>();

export function extractCleanTitleAndArtist(rawTitle: string, rawArtist: string): { title: string; artist: string } {
  let title = rawTitle
    .split(" | ")[0]
    .replace(noiseTagRegex, " ")
    .replace(trailingFeatRegex, "")
    .replace(/\s{2,}/g, " ")
    .trim()
    .replace(/^[-–—"' ]+|[-–—"' ]+$/g, "");

  let artist = cleanArtistName(rawArtist);

  for (const sep of [" - ", " – ", " — "]) {
    const idx = title.indexOf(sep);
    if (idx > 0) {
      const left = title.slice(0, idx).trim();
      const right = title.slice(idx + sep.length).trim();
      if (left && right) {
        if (
          !artist ||
          /topic|vevo|youtube/i.test(rawArtist) ||
          left.toLowerCase() === artist.toLowerCase()
        ) {
          artist = cleanArtistName(left);
        }
        title = right;
        break;
      }
    }
  }

  title = title
    .replace(noiseTagRegex, " ")
    .replace(trailingFeatRegex, "")
    .replace(/\s{2,}/g, " ")
    .trim();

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
    if (!text) continue;
    for (const match of matches) {
      const minutes = Number(match[1]);
      const seconds = Number(match[2]);
      const fracStr = match[3] ?? "";
      let millis = 0;
      if (fracStr.length === 1) millis = Number(fracStr) * 100;
      else if (fracStr.length === 2) millis = Number(fracStr) * 10;
      else if (fracStr.length >= 3) millis = Number(fracStr.slice(0, 3));
      lines.push({ timeMs: minutes * 60_000 + seconds * 1_000 + millis, text });
    }
  }
  return lines.sort((a, b) => a.timeMs - b.timeMs);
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

async function fetchFromGet(
  title: string,
  artist: string,
  album: string,
  durationSec: number,
): Promise<LyricsResult | null> {
  const params = new URLSearchParams({
    track_name: title,
    artist_name: artist,
  });
  if (album) params.set("album_name", album);
  if (durationSec > 0) params.set("duration", String(durationSec));
  const res = await fetch(`https://lrclib.net/api/get?${params}`, {
    headers: { "User-Agent": USER_AGENT },
  });
  if (!res.ok) return null;
  return parseTrackJson((await res.json()) as Record<string, unknown>);
}

async function fetchFromSearch(query: string): Promise<LyricsResult | null> {
  const res = await fetch(`https://lrclib.net/api/search?${new URLSearchParams({ q: query })}`, {
    headers: { "User-Agent": USER_AGENT },
  });
  if (!res.ok) return null;
  const results = (await res.json()) as Record<string, unknown>[];
  if (!Array.isArray(results) || !results.length) return null;
  let plainCandidate: LyricsResult | null = null;
  for (const item of results) {
    const parsed = parseTrackJson(item);
    if (parsed.isSynced && parsed.syncedLines.length) return parsed;
    if (!plainCandidate && (parsed.plainLines.length || parsed.syncedLines.length)) plainCandidate = parsed;
  }
  return plainCandidate;
}

export async function fetchLyrics(
  rawTitle: string,
  rawArtist: string,
  rawAlbum = "",
  durationMs = 0,
  cacheKeyOverride?: string,
): Promise<LyricsResult> {
  const cacheKey = (cacheKeyOverride ?? `${rawTitle}|${rawArtist}`).trim().toLowerCase();
  const hit = cache.get(cacheKey);
  if (hit) return hit;

  const { title, artist } = extractCleanTitleAndArtist(rawTitle, rawArtist);
  if (!title) return { syncedLines: [], plainLines: [], isSynced: false };

  const album =
    rawAlbum && !/youtube music|<unknown>/i.test(rawAlbum) ? rawAlbum.trim() : "";
  const durationSec = durationMs > 0 ? Math.floor(durationMs / 1000) : 0;

  let result: LyricsResult | null = null;
  if (artist) {
    result = await fetchFromGet(title, artist, album, durationSec);
    if ((!result || !result.syncedLines.length) && (durationSec > 0 || album)) {
      result = await fetchFromGet(title, artist, "", 0);
    }
  }
  if (!result || (!result.syncedLines.length && !result.plainLines.length)) {
    const q = artist ? `${title} ${artist}` : title;
    result = await fetchFromSearch(q);
  }
  if ((!result || !result.syncedLines.length) && artist) {
    result = await fetchFromSearch(title);
  }

  const finalResult = result ?? { syncedLines: [], plainLines: [], isSynced: false };
  cache.set(cacheKey, finalResult);
  return finalResult;
}