package com.lunaria.musicplayer.online

import androidx.core.text.HtmlCompat
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.lunaria.musicplayer.online.model.OnlineTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

object YouTubeApiConfig {
    const val INNERTUBE_SEARCH_URL = "https://www.youtube.com/youtubei/v1/search?prettyPrint=false"
    const val SUGGEST_URL = "https://suggestqueries.google.com/complete/search"
    const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"

    /** Tier 1 = official audio / Topic; 2 = verified or official video; 3 = everything else. */
    fun officialSearchTier(title: String, channel: String, verifiedChannel: Boolean): Int {
        val t = title.lowercase()
        val c = channel.trim().lowercase()

        if (c.endsWith(" - topic") || channel.trimEnd().endsWith("- Topic", ignoreCase = true)) return 1
        if (containsOfficialAudio(t)) return 1
        if (verifiedChannel || containsOfficialVideo(t)) return 2
        return 3
    }

    private fun containsOfficialAudio(t: String): Boolean =
        t.contains("(official audio)") ||
            t.contains("[official audio]") ||
            t.contains("official audio")

    private fun containsOfficialVideo(t: String): Boolean =
        t.contains("(official video)") ||
            t.contains("[official video]") ||
            t.contains("official music video") ||
            t.contains("(official lyric video)") ||
            t.contains("[official lyric video]")
}

class YouTubeSearchService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val gson: Gson = Gson()
) {
    suspend fun searchMusic(query: String): Result<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.success(emptyList())
        }

        // Append 'audio' unless already specified to optimize search for audio/music tracks
        val searchQuery = if (trimmed.lowercase().contains("audio")) trimmed else "$trimmed audio"

        // Build InnerTube WEB client JSON payload
        val contextObj = JsonObject().apply {
            val clientObj = JsonObject().apply {
                addProperty("clientName", "WEB")
                addProperty("clientVersion", "2.20240501.00.00")
                addProperty("hl", "en")
                addProperty("gl", "US")
            }
            add("client", clientObj)
        }

        val requestPayload = JsonObject().apply {
            add("context", contextObj)
            addProperty("query", searchQuery)
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = requestPayload.toString().toRequestBody(mediaType)

        val request = Request.Builder()
            .url(YouTubeApiConfig.INNERTUBE_SEARCH_URL)
            .post(requestBody)
            .header("Content-Type", "application/json")
            .header("User-Agent", YouTubeApiConfig.USER_AGENT)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        Exception("HTTP ${response.code}: ${response.message}")
                    )
                }

                val rootElement = try {
                    gson.fromJson(bodyString, JsonElement::class.java)
                } catch (e: Exception) {
                    return@withContext Result.failure(Exception("Failed to parse YouTube response: ${e.message}"))
                }

                val videoRenderers = mutableListOf<JsonObject>()
                extractVideoRenderers(rootElement, videoRenderers)

                val indexed = mutableListOf<Triple<Int, Int, OnlineTrack>>()
                val seenVideoIds = mutableSetOf<String>()

                for (vr in videoRenderers) {
                    val videoId = vr.get("videoId")?.asString?.trim() ?: continue
                    if (videoId.isEmpty() || seenVideoIds.contains(videoId)) continue
                    seenVideoIds.add(videoId)

                    val rawTitle = extractTitle(vr) ?: continue
                    val rawChannel = extractChannel(vr) ?: "YouTube"

                    val cleanTitle = HtmlCompat.fromHtml(rawTitle, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
                    val cleanChannel = HtmlCompat.fromHtml(rawChannel, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
                    val thumbUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                    val verified = extractVerifiedChannel(vr)
                    val tier = YouTubeApiConfig.officialSearchTier(cleanTitle, cleanChannel, verified)

                    indexed.add(
                        Triple(
                            tier,
                            indexed.size,
                            OnlineTrack(
                                videoId = videoId,
                                title = cleanTitle,
                                channel = cleanChannel,
                                thumbnailUrl = thumbUrl,
                                durationMs = extractDurationMs(vr),
                            ),
                        )
                    )

                    if (indexed.size >= 20) {
                        break
                    }
                }

                val tracks = indexed
                    .sortedWith(compareBy({ it.first }, { it.second }))
                    .map { it.third }

                Result.success(tracks)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Recursively traverses JSON elements to discover all videoRenderer objects.
     */
    private fun extractVideoRenderers(element: JsonElement?, outList: MutableList<JsonObject>, limit: Int = 30) {
        if (element == null || outList.size >= limit) return

        when {
            element.isJsonObject -> {
                val obj = element.asJsonObject
                if (obj.has("videoRenderer")) {
                    val vr = obj.getAsJsonObject("videoRenderer")
                    if (vr != null) {
                        outList.add(vr)
                        if (outList.size >= limit) return
                    }
                }
                for (entry in obj.entrySet()) {
                    extractVideoRenderers(entry.value, outList, limit)
                    if (outList.size >= limit) return
                }
            }
            element.isJsonArray -> {
                for (item in element.asJsonArray) {
                    extractVideoRenderers(item, outList, limit)
                    if (outList.size >= limit) return
                }
            }
        }
    }

    private fun extractDurationMs(vr: JsonObject): Long {
        val lengthObj = vr.getAsJsonObject("lengthText") ?: return 0L
        val text = lengthObj.get("simpleText")?.asString
            ?: lengthObj.get("runs")?.takeIf { it.isJsonArray && it.asJsonArray.size() > 0 }
                ?.asJsonArray?.get(0)?.asJsonObject?.get("text")?.asString
            ?: return 0L
        val parts = text.trim().split(":").mapNotNull { it.toLongOrNull() }
        val secs = when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            1 -> parts[0]
            else -> 0L
        }
        return secs * 1000L
    }

    private fun extractTitle(vr: JsonObject): String? {
        val titleObj = vr.getAsJsonObject("title") ?: return null
        val runs = titleObj.getAsJsonArray("runs")
        if (runs != null && runs.size() > 0) {
            val text = runs.get(0)?.asJsonObject?.get("text")?.asString
            if (!text.isNullOrBlank()) return text
        }
        val simpleText = titleObj.get("simpleText")?.asString
        if (!simpleText.isNullOrBlank()) return simpleText

        val accessibility = vr.getAsJsonObject("accessibility")
        val label = accessibility?.getAsJsonObject("accessibilityData")?.get("label")?.asString
        if (!label.isNullOrBlank()) return label

        return null
    }

    private fun extractVerifiedChannel(vr: JsonObject): Boolean {
        fun checkBadges(el: JsonElement?): Boolean {
            val arr = el?.takeIf { it.isJsonArray }?.asJsonArray ?: return false
            for (entry in arr) {
                val badge = entry.takeIf { it.isJsonObject }?.asJsonObject
                    ?.getAsJsonObject("metadataBadgeRenderer") ?: continue
                val style = badge.get("style")?.asString.orEmpty()
                if (style.contains("VERIFIED", ignoreCase = true) ||
                    style.contains("OFFICIAL", ignoreCase = true)
                ) {
                    return true
                }
                val iconType = badge.getAsJsonObject("icon")?.get("iconType")?.asString.orEmpty()
                if (iconType.contains("VERIFIED", ignoreCase = true) ||
                    iconType.contains("OFFICIAL", ignoreCase = true)
                ) {
                    return true
                }
            }
            return false
        }
        return checkBadges(vr.get("ownerBadges")) || checkBadges(vr.get("badges"))
    }

    private fun extractChannel(vr: JsonObject): String? {
        val ownerText = vr.getAsJsonObject("ownerText")
        val runs = ownerText?.getAsJsonArray("runs")
        if (runs != null && runs.size() > 0) {
            val text = runs.get(0)?.asJsonObject?.get("text")?.asString
            if (!text.isNullOrBlank()) return text
        }

        val shortByline = vr.getAsJsonObject("shortBylineText")
        val shortRuns = shortByline?.getAsJsonArray("runs")
        if (shortRuns != null && shortRuns.size() > 0) {
            val text = shortRuns.get(0)?.asJsonObject?.get("text")?.asString
            if (!text.isNullOrBlank()) return text
        }

        val longByline = vr.getAsJsonObject("longBylineText")
        val longRuns = longByline?.getAsJsonArray("runs")
        if (longRuns != null && longRuns.size() > 0) {
            val text = longRuns.get(0)?.asJsonObject?.get("text")?.asString
            if (!text.isNullOrBlank()) return text
        }

        return null
    }

    /**
     * Fetches YouTube-style live autocomplete suggestions for a partial query.
     */
    suspend fun fetchSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        try {
            val url = YouTubeApiConfig.SUGGEST_URL.toHttpUrl().newBuilder()
                .addQueryParameter("client", "youtube")
                .addQueryParameter("ds", "yt")
                .addQueryParameter("alt", "json")
                .addQueryParameter("q", trimmed)
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", YouTubeApiConfig.USER_AGENT)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val rawBody = response.body?.string()?.trim().orEmpty()
                if (rawBody.isEmpty()) return@withContext emptyList()

                // Strip optional JSONP wrapper if returned (e.g. window.google.ac.h([...]))
                val jsonPayload = if (rawBody.startsWith("[")) {
                    rawBody
                } else {
                    val startIdx = rawBody.indexOf('[')
                    val endIdx = rawBody.lastIndexOf(']')
                    if (startIdx >= 0 && endIdx > startIdx) {
                        rawBody.substring(startIdx, endIdx + 1)
                    } else {
                        return@withContext emptyList()
                    }
                }

                val rootArray = gson.fromJson(jsonPayload, JsonElement::class.java)?.asJsonArray
                    ?: return@withContext emptyList()
                if (rootArray.size() < 2 || !rootArray.get(1).isJsonArray) {
                    return@withContext emptyList()
                }

                val suggestionsArray = rootArray.get(1).asJsonArray
                val parsed = mutableListOf<String>()
                val seen = mutableSetOf<String>()

                for (entry in suggestionsArray) {
                    val suggestionText = when {
                        entry.isJsonPrimitive -> entry.asString
                        entry.isJsonArray && entry.asJsonArray.size() > 0 ->
                            entry.asJsonArray.get(0)?.takeIf { it.isJsonPrimitive }?.asString
                        else -> null
                    }?.trim()

                    if (!suggestionText.isNullOrBlank() && seen.add(suggestionText.lowercase())) {
                        parsed.add(suggestionText)
                        if (parsed.size >= 10) break
                    }
                }
                parsed
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
