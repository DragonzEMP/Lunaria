package com.lunaria.musicplayer.online

import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.IOException
import java.util.concurrent.TimeUnit

class OkHttpDownloader(private val client: OkHttpClient) : Downloader() {
    companion object {
        const val DEFAULT_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    }

    @Throws(IOException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod().uppercase()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBuilder = okhttp3.Request.Builder().url(url)

        var hasUserAgent = false
        headers?.forEach { (headerName, headerValues) ->
            if (headerName.equals("User-Agent", ignoreCase = true)) {
                hasUserAgent = true
            }
            headerValues?.forEach { value ->
                requestBuilder.addHeader(headerName, value)
            }
        }

        if (!hasUserAgent) {
            requestBuilder.header("User-Agent", DEFAULT_USER_AGENT)
        }

        val requestBody = when {
            dataToSend != null -> dataToSend.toRequestBody(null)
            httpMethod == "POST" || httpMethod == "PUT" || httpMethod == "PATCH" -> ByteArray(0).toRequestBody(null)
            else -> null
        }

        requestBuilder.method(httpMethod, requestBody)

        val okResponse = client.newCall(requestBuilder.build()).execute()
        val responseBodyString = okResponse.body?.string().orEmpty()
        val responseCode = okResponse.code
        val responseMessage = okResponse.message
        val responseHeaders = okResponse.headers.toMultimap()
        val latestUrl = okResponse.request.url.toString()

        return Response(responseCode, responseMessage, responseHeaders, responseBodyString, latestUrl)
    }
}

data class ExtractedAudioStream(
    val url: String,
    val formatName: String,
    val bitrate: Int,
    val isProgressive: Boolean,
    val releaseYear: Int? = null,
    val highResThumbnailUrl: String? = null
)

object YouTubeStreamExtractor {
    private const val TAG = "LunariaDownload"
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var isInitialized = false

    fun init() {
        if (!isInitialized) {
            synchronized(this) {
                if (!isInitialized) {
                    NewPipe.init(OkHttpDownloader(client))
                    isInitialized = true
                }
            }
        }
    }

    suspend fun extractAudioStreamUrl(videoId: String): Result<String> {
        Log.i(TAG, "Resolving playback stream for videoId=$videoId")
        return extractDownloadAudioStream(videoId).map { extracted ->
            Log.i(
                TAG,
                "Playback stream ready for $videoId: format=${extracted.formatName}, bitrate=${extracted.bitrate}, progressive=${extracted.isProgressive}, urlHost=${runCatching { Uri.parse(extracted.url).host }.getOrNull()}"
            )
            extracted.url
        }.onFailure { error ->
            Log.e(TAG, "Playback stream resolve failed for $videoId: ${error.message}", error)
        }
    }

    /**
     * Extracts the best progressive audio stream for playback or MP3 downloading,
     * strongly prioritizing PROGRESSIVE_HTTP M4A/AAC streams for reliable MediaCodec decoding.
     */
    suspend fun extractDownloadAudioStream(videoId: String): Result<ExtractedAudioStream> = withContext(Dispatchers.IO) {
        init()
        var lastError: Throwable? = null

        for (attempt in 1..2) {
            try {
                val watchUrl = "https://www.youtube.com/watch?v=$videoId"
                val streamInfo = StreamInfo.getInfo(watchUrl)

                val audioStreams = streamInfo.audioStreams
                if (audioStreams.isNullOrEmpty()) {
                    Log.e(TAG, "No audio streams available for $videoId")
                    return@withContext Result.failure(Exception("No audio streams available for this track"))
                }

                // NewPipe Stream.getContent() is NOT always a URL. When isUrl=false, content is
                // a DASH/SABR manifest payload. Feeding that to ExoPlayer fails silently.
                val validStreams = audioStreams.filter { stream ->
                    stream.isUrl && stream.content?.startsWith("http") == true
                }
                if (validStreams.isEmpty()) {
                    val nonUrlCount = audioStreams.count { !it.isUrl }
                    Log.e(
                        TAG,
                        "No playable HTTP audio URLs for $videoId (total=${audioStreams.size}, nonUrl=$nonUrlCount)"
                    )
                    return@withContext Result.failure(
                        Exception("No playable audio stream URLs found for this track")
                    )
                }

                val bestStream = validStreams.maxByOrNull { stream ->
                    var score = stream.bitrate.toLong()
                    val formatName = stream.format?.name.orEmpty()
                    val isProgressive = stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
                    if (isProgressive) {
                        score += 10_000_000L
                    }
                    if (formatName.contains("M4A", ignoreCase = true) ||
                        formatName.contains("MP4", ignoreCase = true)
                    ) {
                        score += 1_000_000L
                    }
                    score
                } ?: validStreams.first()

                val streamUrl = bestStream.content?.ifBlank { null }
                if (streamUrl.isNullOrBlank() || !streamUrl.startsWith("http")) {
                    Log.e(TAG, "Extracted stream URL is empty or not HTTP for $videoId")
                    return@withContext Result.failure(Exception("Extracted stream URL is empty or unavailable"))
                }

                val formatName = bestStream.format?.name ?: "UNKNOWN"
                val isProgressive = bestStream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
                val host = runCatching { Uri.parse(streamUrl).host }.getOrNull() ?: "unknown"
                val releaseYear = runCatching {
                    streamInfo.uploadDate?.offsetDateTime()?.year
                        ?: streamInfo.textualUploadDate?.let { dateStr ->
                            Regex("""(19|20)\d{2}""").find(dateStr)?.value?.toIntOrNull()
                        }
                }.getOrNull()
                val highResThumb = runCatching {
                    streamInfo.thumbnails.maxByOrNull { it.width * it.height }?.url
                }.getOrNull()

                Log.d(
                    TAG,
                    "Selected stream for $videoId: format=$formatName, bitrate=${bestStream.bitrate}, progressive=$isProgressive, year=$releaseYear, host=$host"
                )

                return@withContext Result.success(
                    ExtractedAudioStream(
                        url = streamUrl,
                        formatName = formatName,
                        bitrate = bestStream.bitrate,
                        isProgressive = isProgressive,
                        releaseYear = releaseYear,
                        highResThumbnailUrl = highResThumb
                    )
                )
            } catch (e: Throwable) {
                lastError = e
                Log.e(TAG, "Stream extraction attempt $attempt failed for $videoId: ${e.message}", e)
                val isReloadError = e.message?.contains("The page needs to be reloaded", ignoreCase = true) == true ||
                        e.cause?.message?.contains("The page needs to be reloaded", ignoreCase = true) == true ||
                        e is ContentNotAvailableException

                if (attempt == 1 && isReloadError) {
                    synchronized(this@YouTubeStreamExtractor) {
                        isInitialized = false
                        init()
                    }
                    continue
                } else {
                    break
                }
            }
        }

        Result.failure(lastError ?: Exception("Unknown error extracting audio stream for $videoId"))
    }
}
