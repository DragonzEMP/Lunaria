package com.lunaria.musicplayer.lyrics

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class LyricsResult(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLines: List<String> = emptyList(),
    val isSynced: Boolean = false
) {
    val isEmpty: Boolean get() = syncedLines.isEmpty() && plainLines.isEmpty()
}

/**
 * Fetches, cleans, parses, and caches synced/plain lyrics via the keyless LRCLIB API.
 */
object LyricsRepository {

    private const val TAG = "LyricsRepository"
    private const val LRCLIB_GET_URL = "https://lrclib.net/api/get"
    private const val LRCLIB_SEARCH_URL = "https://lrclib.net/api/search"
    private const val USER_AGENT = "LunariaMusicPlayer/2.3 (https://github.com/DragonzEMP/Lunaria)"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private val cache = ConcurrentHashMap<String, LyricsResult>()

    private val noiseTagRegex = Regex(
        """[\(\[]\s*(?:official(?:\s+(?:hd|4k|hq|music|lyric|lyrics|audio|visualizer))*\s*(?:video|audio|mv|m/v)?|lyric(?:s)?(?:\s+video)?|audio(?:\s+only)?|visualizer|music\s+video|hd|4k|hq|explicit|clean|live(?:\s+at\s+[^\)\]]*)?|remaster(?:ed)?(?:\s+\d{4})?|acoustic(?:\s+version)?|sped\s+up|slowed(?:\s*\+\s*reverb)?|full\s+song|prod\.?[^\)\]]*|feat\.?[^\)\]]*|ft\.?[^\)\]]*)\s*[\)\]]""",
        RegexOption.IGNORE_CASE
    )

    private val trailingFeatRegex = Regex(
        """\s+(?:feat\.?|ft\.?|featuring)\s+.+$""",
        RegexOption.IGNORE_CASE
    )

    private val lrcTimestampRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    /**
     * Fetches lyrics for the given track, returning cached results immediately when available.
     */
    suspend fun getLyrics(
        rawTitle: String,
        rawArtist: String,
        rawAlbum: String = "",
        durationMs: Long = 0L,
        cacheKeyOverride: String? = null
    ): LyricsResult = withContext(Dispatchers.IO) {
        val cacheKey = (cacheKeyOverride ?: "$rawTitle|$rawArtist").trim().lowercase()
        cache[cacheKey]?.let { return@withContext it }

        val (cleanedTitle, cleanedArtist) = extractCleanTitleAndArtist(rawTitle, rawArtist)
        if (cleanedTitle.isBlank()) {
            return@withContext LyricsResult()
        }

        val cleanAlbum = if (
            rawAlbum.isNotBlank() &&
            !rawAlbum.equals("YouTube Music", ignoreCase = true) &&
            !rawAlbum.equals("<unknown>", ignoreCase = true)
        ) rawAlbum.trim() else ""

        val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt() else 0

        try {
            // 1. Try direct /api/get when both title & artist are present
            var result: LyricsResult? = null
            if (cleanedArtist.isNotBlank()) {
                result = fetchFromGetEndpoint(
                    trackName = cleanedTitle,
                    artistName = cleanedArtist,
                    albumName = cleanAlbum,
                    durationSec = durationSec
                )
                // Retry /api/get without duration/album in case YouTube video intro/outro skews duration
                if (result == null && (durationSec > 0 || cleanAlbum.isNotBlank())) {
                    result = fetchFromGetEndpoint(
                        trackName = cleanedTitle,
                        artistName = cleanedArtist,
                        albumName = "",
                        durationSec = 0
                    )
                }
            }

            // 2. Fallback to /api/search with cleaned title + artist
            if (result == null || result.isEmpty) {
                val query = if (cleanedArtist.isNotBlank()) "$cleanedTitle $cleanedArtist" else cleanedTitle
                result = fetchFromSearchEndpoint(query = query)
            }

            // 3. Final fallback to /api/search with title alone if artist channel name interfered
            if ((result == null || result.isEmpty) && cleanedArtist.isNotBlank()) {
                result = fetchFromSearchEndpoint(query = cleanedTitle)
            }

            val finalResult = result ?: LyricsResult()
            cache[cacheKey] = finalResult
            finalResult
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching lyrics for '$cleanedTitle': ${e.message}")
            LyricsResult()
        }
    }

    /**
     * Strips YouTube/release noise tags and splits "Artist - Title" patterns when applicable.
     */
    internal fun extractCleanTitleAndArtist(rawTitle: String, rawArtist: String): Pair<String, String> {
        var title = rawTitle
            .substringBefore(" | ")
            .replace(noiseTagRegex, " ")
            .replace(trailingFeatRegex, "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .trim('-', '–', '—', '"', '\'')

        var artist = cleanArtistName(rawArtist)

        // Handle YouTube-style "Artist - Song Title" format
        val dashSeparators = listOf(" - ", " – ", " — ")
        for (sep in dashSeparators) {
            val idx = title.indexOf(sep)
            if (idx > 0) {
                val left = title.substring(0, idx).trim()
                val right = title.substring(idx + sep.length).trim()
                if (left.isNotBlank() && right.isNotBlank()) {
                    // Use the parsed artist if rawArtist is generic or matches/extends the parsed artist
                    if (artist.isBlank() ||
                        rawArtist.contains("Topic", ignoreCase = true) ||
                        rawArtist.contains("VEVO", ignoreCase = true) ||
                        artist.equals("YouTube", ignoreCase = true) ||
                        left.equals(artist, ignoreCase = true)
                    ) {
                        artist = cleanArtistName(left)
                    }
                    title = right
                    break
                }
            }
        }

        // Re-clean title after potential split
        title = title
            .replace(noiseTagRegex, " ")
            .replace(trailingFeatRegex, "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .trim('-', '–', '—')

        return title to artist
    }

    private fun cleanArtistName(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.equals("<unknown>", ignoreCase = true) ||
            trimmed.equals("Unknown Artist", ignoreCase = true) ||
            trimmed.equals("Unknown", ignoreCase = true)
        ) {
            return ""
        }
        var cleaned = trimmed
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+Official$""", RegexOption.IGNORE_CASE), "")
            .replace(trailingFeatRegex, "")
            .trim()
        if (cleaned.length > 4 && cleaned.endsWith("VEVO", ignoreCase = true)) {
            cleaned = cleaned.dropLast(4).trim()
        }
        return cleaned
    }

    private fun fetchFromGetEndpoint(
        trackName: String,
        artistName: String,
        albumName: String,
        durationSec: Int
    ): LyricsResult? {
        val urlBuilder = LRCLIB_GET_URL.toHttpUrl().newBuilder()
            .addQueryParameter("track_name", trackName)
            .addQueryParameter("artist_name", artistName)
        if (albumName.isNotBlank()) {
            urlBuilder.addQueryParameter("album_name", albumName)
        }
        if (durationSec > 0) {
            urlBuilder.addQueryParameter("duration", durationSec.toString())
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            val json = gson.fromJson(body, JsonObject::class.java) ?: return null
            return parseTrackJson(json)
        }
    }

    private fun fetchFromSearchEndpoint(query: String): LyricsResult? {
        val url = LRCLIB_SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            val results = gson.fromJson(body, JsonArray::class.java) ?: return null
            if (results.size() == 0) return null

            // Prefer the first hit that has syncedLyrics; otherwise fall back to first hit with plainLyrics
            var plainCandidate: LyricsResult? = null
            for (element in results) {
                if (!element.isJsonObject) continue
                val parsed = parseTrackJson(element.asJsonObject)
                if (parsed.isSynced && parsed.syncedLines.isNotEmpty()) {
                    return parsed
                }
                if (plainCandidate == null && !parsed.isEmpty) {
                    plainCandidate = parsed
                }
            }
            return plainCandidate
        }
    }

    private fun parseTrackJson(obj: JsonObject): LyricsResult {
        val syncedRaw = obj.get("syncedLyrics")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        if (syncedRaw.isNotBlank()) {
            val parsedSynced = parseSyncedLrc(syncedRaw)
            if (parsedSynced.isNotEmpty()) {
                return LyricsResult(syncedLines = parsedSynced, isSynced = true)
            }
        }

        val plainRaw = obj.get("plainLyrics")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        if (plainRaw.isNotBlank()) {
            val plainLines = plainRaw.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (plainLines.isNotEmpty()) {
                return LyricsResult(plainLines = plainLines, isSynced = false)
            }
        }

        return LyricsResult()
    }

    /**
     * Parses standard LRC `[mm:ss.xx]` or `[mm:ss.xxx]` lines into sorted LyricLine entries.
     */
    internal fun parseSyncedLrc(lrcContent: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        for (rawLine in lrcContent.lines()) {
            val matches = lrcTimestampRegex.findAll(rawLine).toList()
            if (matches.isEmpty()) continue

            val text = rawLine.replace(lrcTimestampRegex, "").trim()
            if (text.isEmpty()) continue

            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                val fracStr = match.groupValues[3]
                val millis = when (fracStr.length) {
                    0 -> 0L
                    1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                    else -> fracStr.take(3).toLongOrNull() ?: 0L
                }
                val totalMs = minutes * 60_000L + seconds * 1_000L + millis
                lines.add(LyricLine(timeMs = totalMs, text = text))
            }
        }
        return lines.sortedBy { it.timeMs }
    }
}
