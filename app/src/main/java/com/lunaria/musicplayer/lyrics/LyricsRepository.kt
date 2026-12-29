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
import kotlin.math.abs
import kotlin.math.max

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val instrumental: Boolean = false,
)

data class LyricsResult(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLines: List<String> = emptyList(),
    val isSynced: Boolean = false,
) {
    val isEmpty: Boolean get() = syncedLines.isEmpty() && plainLines.isEmpty()
}

data class ActiveLyricState(
    val index: Int,
    val instrumental: Boolean,
)

private data class LrcCandidate(
    val trackName: String,
    val artistName: String,
    val duration: Int,
    val instrumental: Boolean,
    val result: LyricsResult,
)

/**
 * Fetches, cleans, parses, and caches synced/plain lyrics via the keyless LRCLIB API.
 * Scoring / gap rules stay in sync with Desktop `packages/lunaria-core/src/lyrics.ts`.
 */
object LyricsRepository {

    private const val TAG = "LyricsRepository"
    private const val LOG_TAG = "LunariaLyrics"
    private const val LYRICS_CACHE_VERSION = 4
    private const val LRCLIB_GET_URL = "https://lrclib.net/api/get"
    private const val LRCLIB_SEARCH_URL = "https://lrclib.net/api/search"
    private const val USER_AGENT = "LunariaMusicPlayer/3.1.2 (https://github.com/DragonzEMP/Lunaria)"

    const val OFFSET_STEP_MS = 500L
    const val OFFSET_MIN_MS = -8000L
    const val OFFSET_MAX_MS = 8000L
    const val GAP_THRESHOLD_MS = 10_000L
    @Deprecated("No longer used; lines stay active until the next LRC timestamp.")
    const val LINE_HOLD_MS = 5500L

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private val cache = ConcurrentHashMap<String, LyricsResult>()

    private val noiseTagRegex = Regex(
        """[\(\[]\s*(?:official(?:\s+(?:hd|4k|hq|music|lyric|lyrics|audio|visualizer|upgrade))*\s*(?:video|audio|mv|m/v)?|4k\s*upgrade|lyric(?:s)?(?:\s+video)?|audio(?:\s+only)?|visualizer|music\s+video|hd|4k|hq|upgrade|explicit|clean|live(?:\s+at\s+[^\)\]]*)?|remaster(?:ed)?(?:\s+\d{4})?|acoustic(?:\s+version)?|sped\s+up|slowed(?:\s*\+\s*reverb)?|full\s+song|prod\.?[^\)\]]*|feat\.?[^\)\]]*|ft\.?[^\)\]]*)\s*[\)\]]""",
        RegexOption.IGNORE_CASE,
    )

    private val residualBracketNoiseRegex = Regex(
        """[\(\[][^\)\]]*(?:official|video|audio|lyric|visualizer|\bhd\b|\b4k\b|upgrade|remaster|explicit|clean|music\s+video)[^\)\]]*[\)\]]""",
        RegexOption.IGNORE_CASE,
    )

    private val trailingFeatRegex = Regex(
        """\s+(?:feat\.?|ft\.?|featuring)\s+.+$""",
        RegexOption.IGNORE_CASE,
    )

    private val lrcTimestampRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val variantNoiseRegex = Regex(
        """\b(slowed|sped up|speed up|nightcore|live|karaoke|instrumental|8d audio|cover)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun clampOffset(ms: Long): Long {
        val stepped = ((ms + (if (ms >= 0) OFFSET_STEP_MS / 2 else -OFFSET_STEP_MS / 2)) / OFFSET_STEP_MS) * OFFSET_STEP_MS
        return stepped.coerceIn(OFFSET_MIN_MS, OFFSET_MAX_MS)
    }

    fun formatOffset(ms: Long): String {
        val sec = ms / 1000.0
        if (sec == 0.0) return "0.0s"
        val sign = if (sec > 0) "+" else "−"
        return "$sign${"%.1f".format(java.util.Locale.US, kotlin.math.abs(sec))}s"
    }

    /**
     * Maps playback time to the active lyric. Long gaps and empty LRC timestamps
     * become an instrumental state instead of leaving the last line lit.
     */
    fun resolveActiveLyric(
        lines: List<LyricLine>,
        timeMs: Long,
        gapMs: Long = GAP_THRESHOLD_MS,
    ): ActiveLyricState {
        if (lines.isEmpty()) return ActiveLyricState(-1, false)
        if (timeMs < lines[0].timeMs) {
            val intro = lines[0].timeMs
            if (intro >= gapMs && timeMs < intro) {
                return ActiveLyricState(-1, timeMs > 400L)
            }
            return ActiveLyricState(-1, false)
        }
        var idx = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= timeMs) idx = i else break
        }
        if (idx < 0) return ActiveLyricState(-1, false)
        val line = lines[idx]
        if (line.instrumental || line.text.isBlank()) {
            return ActiveLyricState(idx, true)
        }
        return ActiveLyricState(idx, false)
    }

    suspend fun getLyrics(
        rawTitle: String,
        rawArtist: String,
        rawAlbum: String = "",
        durationMs: Long = 0L,
        cacheKeyOverride: String? = null,
    ): LyricsResult = withContext(Dispatchers.IO) {
        val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt() else 0
        val cacheKey =
            "v$LYRICS_CACHE_VERSION|${(cacheKeyOverride ?: "$rawTitle|$rawArtist").trim().lowercase()}|$durationSec"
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

        Log.i(
            LOG_TAG,
            "query rawTitle=$rawTitle rawArtist=$rawArtist cleanedTitle=$cleanedTitle " +
                "cleanedArtist=$cleanedArtist durationSec=$durationSec album=${cleanAlbum.ifBlank { "—" }}",
        )

        try {
            var finalResult = LyricsResult()

            if (cleanedArtist.isNotBlank()) {
                if (durationSec > 0) {
                    val withDur = fetchFromGetEndpoint(cleanedTitle, cleanedArtist, cleanAlbum, durationSec)
                    tryAcceptGetCandidate(withDur, cleanedTitle, cleanedArtist)?.let { result ->
                        Log.i(LOG_TAG, "chosen via /api/get (with duration): ${formatCandidateLabel(withDur)}")
                        finalResult = result
                    }
                }
                if (finalResult.isEmpty) {
                    val noDur = fetchFromGetEndpoint(cleanedTitle, cleanedArtist, "", 0)
                    tryAcceptGetCandidate(noDur, cleanedTitle, cleanedArtist)?.let { result ->
                        Log.i(LOG_TAG, "chosen via /api/get (no duration): ${formatCandidateLabel(noDur)}")
                        finalResult = result
                    }
                }
            }

            if (finalResult.isEmpty) {
                val pool = mutableListOf<LrcCandidate>()
                if (cleanedArtist.isNotBlank()) {
                    pool.addAll(
                        fetchFromSearchEndpoint(
                            trackName = cleanedTitle,
                            artistName = cleanedArtist,
                            q = null,
                        ),
                    )
                }
                val q = if (cleanedArtist.isNotBlank()) "$cleanedTitle $cleanedArtist" else cleanedTitle
                pool.addAll(fetchFromSearchEndpoint(trackName = null, artistName = null, q = q))
                if (cleanedArtist.isNotBlank()) {
                    pool.addAll(fetchFromSearchEndpoint(trackName = null, artistName = null, q = cleanedTitle))
                }

                val picked = pickBest(pool, cleanedTitle, cleanedArtist, durationSec)
                if (picked != null) {
                    Log.i(
                        LOG_TAG,
                        "chosen via search (${picked.reason}, score=${picked.score}): ${picked.label}",
                    )
                    finalResult = picked.result
                } else {
                    Log.i(LOG_TAG, "no matching lyrics after search")
                }
            }

            cache[cacheKey] = finalResult
            finalResult
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching lyrics for '$cleanedTitle': ${e.message}")
            LyricsResult()
        }
    }

    private fun stripYouTubeNoise(raw: String): String {
        return raw
            .replace(noiseTagRegex, " ")
            .replace(residualBracketNoiseRegex, " ")
            .replace(trailingFeatRegex, "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .trim('-', '–', '—', '"', '\'')
    }

    private fun artistNamesMatch(a: String, b: String): Boolean {
        val ca = cleanArtistName(a)
        val cb = cleanArtistName(b)
        if (ca.isBlank() || cb.isBlank()) return false
        val na = normalizeName(ca)
        val nb = normalizeName(cb)
        if (na == nb) return true
        if (na.length >= 3 && nb.contains(na)) return true
        if (nb.length >= 3 && na.contains(nb)) return true
        return tokenOverlap(ca, cb) >= 0.75
    }

    private fun splitDashTitleAndArtist(
        workingTitle: String,
        rawArtist: String,
        knownArtist: String,
    ): Pair<String, String>? {
        val dashSeparators = listOf(" - ", " – ", " — ")
        for (sep in dashSeparators) {
            val idx = workingTitle.indexOf(sep)
            if (idx <= 0) continue
            val left = workingTitle.substring(0, idx).trim()
            val right = workingTitle.substring(idx + sep.length).trim()
            if (left.isBlank() || right.isBlank()) continue

            val metaArtist = cleanArtistName(knownArtist)
            val leftIsArtist = artistNamesMatch(left, metaArtist)
            val rightIsArtist = artistNamesMatch(right, metaArtist)
            val weakChannel = metaArtist.isBlank() ||
                rawArtist.contains("Topic", ignoreCase = true) ||
                rawArtist.contains("VEVO", ignoreCase = true) ||
                rawArtist.equals("YouTube", ignoreCase = true) ||
                metaArtist.equals("Unknown", ignoreCase = true)

            return when {
                rightIsArtist && !leftIsArtist ->
                    stripYouTubeNoise(left) to cleanArtistName(right)
                leftIsArtist && !rightIsArtist ->
                    stripYouTubeNoise(right) to cleanArtistName(left)
                weakChannel ->
                    stripYouTubeNoise(left) to cleanArtistName(right)
                leftIsArtist && rightIsArtist ->
                    stripYouTubeNoise(right) to cleanArtistName(left)
                else ->
                    stripYouTubeNoise(left) to cleanArtistName(right)
            }
        }
        return null
    }

    internal fun extractCleanTitleAndArtist(rawTitle: String, rawArtist: String): Pair<String, String> {
        var working = stripYouTubeNoise(rawTitle.substringBefore(" | "))
        var artist = cleanArtistName(rawArtist)

        splitDashTitleAndArtist(working, rawArtist, artist)?.let { (t, a) ->
            working = t
            if (a.isNotBlank()) artist = a
        }

        val title = stripYouTubeNoise(working)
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
        durationSec: Int,
    ): LrcCandidate? {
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
            return parseCandidate(json)
        }
    }

    private fun fetchFromSearchEndpoint(
        trackName: String?,
        artistName: String?,
        q: String?,
    ): List<LrcCandidate> {
        val urlBuilder = LRCLIB_SEARCH_URL.toHttpUrl().newBuilder()
        when {
            !q.isNullOrBlank() -> urlBuilder.addQueryParameter("q", q)
            !trackName.isNullOrBlank() && !artistName.isNullOrBlank() -> {
                urlBuilder.addQueryParameter("track_name", trackName)
                urlBuilder.addQueryParameter("artist_name", artistName)
            }
            else -> return emptyList()
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string() ?: return emptyList()
            val results = gson.fromJson(body, JsonArray::class.java) ?: return emptyList()
            return results.mapNotNull { el ->
                if (!el.isJsonObject) null else parseCandidate(el.asJsonObject)
            }
        }
    }

    private fun parseCandidate(obj: JsonObject): LrcCandidate {
        val trackName = obj.get("trackName")?.takeIf { !it.isJsonNull }?.asString
            ?: obj.get("name")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        val artistName = obj.get("artistName")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        val duration = obj.get("duration")?.takeIf { !it.isJsonNull }?.asInt ?: 0
        val instrumental = obj.get("instrumental")?.takeIf { !it.isJsonNull }?.asBoolean == true
        return LrcCandidate(trackName, artistName, duration, instrumental, parseTrackJson(obj))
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

    internal fun parseSyncedLrc(lrcContent: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        for (rawLine in lrcContent.lines()) {
            val matches = lrcTimestampRegex.findAll(rawLine).toList()
            if (matches.isEmpty()) continue

            val text = rawLine.replace(lrcTimestampRegex, "").trim()
            val instrumental = text.isEmpty()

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
                lines.add(LyricLine(timeMs = totalMs, text = text, instrumental = instrumental))
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    private fun normalizeName(s: String): String {
        return s.lowercase()
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    private fun tokenOverlap(a: String, b: String): Double {
        val ta = normalizeName(a).split(" ").filter { it.isNotBlank() }.toSet()
        val tb = normalizeName(b).split(" ").filter { it.isNotBlank() }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        val hit = ta.count { it in tb }
        return hit.toDouble() / max(ta.size, tb.size)
    }

    internal fun passesTitleGate(trackName: String, queryTitle: String): Boolean {
        val nt = normalizeName(queryTitle)
        val nc = normalizeName(trackName)
        if (nt.isBlank() || nc.isBlank()) return false
        if (nc == nt) return true

        val overlap = tokenOverlap(trackName, queryTitle)
        if (overlap >= 0.5) return true

        val shorter = if (nt.length <= nc.length) nt else nc
        val longer = if (nt.length > nc.length) nt else nc
        if (shorter.length >= 5 && longer.contains(shorter)) {
            val words = shorter.split(" ").filter { it.isNotBlank() }
            if (words.size >= 2) return true
        }
        return false
    }

    internal fun passesLrcMatchGate(
        trackName: String,
        artistName: String,
        queryTitle: String,
        queryArtist: String,
    ): Boolean {
        if (!passesTitleGate(trackName, queryTitle)) return false

        if (queryArtist.isBlank()) return true

        val artistOverlap = tokenOverlap(artistName, queryArtist)
        val na = normalizeName(queryArtist)
        val nca = normalizeName(artistName)
        return artistOverlap >= 0.4 ||
            na == nca ||
            (na.length >= 3 && nca.contains(na)) ||
            (nca.length >= 3 && na.contains(nca))
    }

    private fun candidateHasLyrics(c: LrcCandidate): Boolean =
        (c.result.isSynced && c.result.syncedLines.isNotEmpty()) || c.result.plainLines.isNotEmpty()

    private fun formatCandidateLabel(c: LrcCandidate?): String {
        if (c == null) return "—"
        return "${c.trackName} — ${c.artistName} (${c.duration}s)"
    }

    private fun tryAcceptGetCandidate(
        c: LrcCandidate?,
        title: String,
        artist: String,
    ): LyricsResult? {
        if (c == null || !candidateHasLyrics(c)) return null
        Log.i(LOG_TAG, "/api/get response: ${formatCandidateLabel(c)}")
        if (!passesLrcMatchGate(c.trackName, c.artistName, title, artist)) {
            val titleOk = passesTitleGate(c.trackName, title)
            Log.i(
                LOG_TAG,
                "rejected /api/get hit (gate): ${formatCandidateLabel(c)} titleGate=$titleOk queryTitle=\"$title\"",
            )
            return null
        }
        return c.result
    }

    private data class PickResult(
        val result: LyricsResult,
        val label: String,
        val score: Int,
        val reason: String,
    )

    internal fun scoreLrcCandidate(
        trackName: String,
        artistName: String,
        durationSec: Int,
        queryTitle: String,
        queryArtist: String,
        wantDurationSec: Int,
        hasSynced: Boolean,
        isInstrumentalHit: Boolean,
    ): Int {
        if (!passesLrcMatchGate(trackName, artistName, queryTitle, queryArtist)) {
            return Int.MIN_VALUE
        }

        var score = 0.0
        score += tokenOverlap(trackName, queryTitle) * 100
        if (queryArtist.isNotBlank()) score += tokenOverlap(artistName, queryArtist) * 80

        if (wantDurationSec > 0 && durationSec > 0) {
            val delta = abs(durationSec - wantDurationSec)
            score += when {
                delta <= 2 -> 25.0
                delta <= 5 -> 18.0
                delta <= 10 -> 10.0
                delta <= 15 -> 4.0
                else -> 0.0
            }
        }

        val blob = "$trackName $artistName"
        val queryBlob = "$queryTitle $queryArtist"
        if (!variantNoiseRegex.containsMatchIn(queryBlob) && variantNoiseRegex.containsMatchIn(blob)) {
            score -= 40
        }
        if (isInstrumentalHit) score -= 80
        if (hasSynced) score += 20
        return score.toInt()
    }

    private fun pickBest(
        candidates: List<LrcCandidate>,
        title: String,
        artist: String,
        durationSec: Int,
    ): PickResult? {
        val scored = candidates.mapNotNull { c ->
            if (!candidateHasLyrics(c)) return@mapNotNull null
            val score = scoreLrcCandidate(
                c.trackName,
                c.artistName,
                c.duration,
                title,
                artist,
                durationSec,
                c.result.isSynced,
                c.instrumental,
            )
            if (score == Int.MIN_VALUE) return@mapNotNull null
            c to score
        }
        if (scored.isEmpty()) return null

        val sorted = scored.sortedByDescending { it.second }
        val topLog = sorted.take(6).joinToString { (c, score) ->
            "${formatCandidateLabel(c)}=$score"
        }
        Log.i(LOG_TAG, "scored candidates: $topLog")

        val bestSynced = sorted.firstOrNull { (c, _) ->
            c.result.isSynced && c.result.syncedLines.isNotEmpty()
        }
        val pick = bestSynced ?: sorted.first()
        val reason = if (bestSynced != null) "best synced match" else "best plain match"
        return PickResult(
            result = pick.first.result,
            label = formatCandidateLabel(pick.first),
            score = pick.second,
            reason = reason,
        )
    }
}
