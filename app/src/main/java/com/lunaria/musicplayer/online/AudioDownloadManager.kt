package com.lunaria.musicplayer.online

import android.content.ContentValues
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.lunaria.musicplayer.online.model.OnlineTrack
import com.naman14.androidlame.AndroidLame
import com.naman14.androidlame.LameBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class DownloadFeedback(
    val id: Long = System.currentTimeMillis(),
    val message: String,
    val isError: Boolean = false
)

/**
 * Extracts, downloads, decodes via native Android MediaExtractor/MediaCodec,
 * encodes directly to .mp3 via TAndroidLame, embeds full ID3v2.3 tags + cover art,
 * and saves tracks into Download/Lunaria.
 */
object AudioDownloadManager {

    private const val TAG = "LunariaDownload"
    private const val SUBFOLDER = "Lunaria"
    private const val CODEC_TIMEOUT_US = 10_000L
    private const val CHUNK_SIZE_BYTES = 512L * 1024L
    private const val DOWNLOAD_TIMEOUT_MS = 90_000L
    private const val ENCODE_TIMEOUT_MS = 90_000L

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Uncaught coroutine failure in AudioDownloadManager: ${throwable.message}", throwable)
        _activeDownloadVideoId.value = null
        _downloadStatusText.value = null
        _feedbackEvent.value = DownloadFeedback(
            message = "Download failed: ${throwable.message ?: throwable.javaClass.simpleName}",
            isError = true
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    private val _activeDownloadVideoId = MutableStateFlow<String?>(null)
    val activeDownloadVideoId: StateFlow<String?> = _activeDownloadVideoId.asStateFlow()

    private val _downloadStatusText = MutableStateFlow<String?>(null)
    val downloadStatusText: StateFlow<String?> = _downloadStatusText.asStateFlow()

    private val _feedbackEvent = MutableStateFlow<DownloadFeedback?>(null)
    val feedbackEvent: StateFlow<DownloadFeedback?> = _feedbackEvent.asStateFlow()

    private var activeDownloadJob: Job? = null

    fun consumeFeedback() {
        _feedbackEvent.value = null
    }

    fun cancelDownload() {
        val job = activeDownloadJob
        if (job != null && job.isActive) {
            Log.d(TAG, "User cancelled active download")
            job.cancel()
        } else {
            _activeDownloadVideoId.value = null
            _downloadStatusText.value = null
        }
    }

    fun startDownloadAsMp3(context: Context, track: OnlineTrack) {
        if (_activeDownloadVideoId.value != null && activeDownloadJob?.isActive == true) {
            _feedbackEvent.value = DownloadFeedback(
                message = "Another download is already in progress.",
                isError = false
            )
            return
        }

        val appContext = context.applicationContext
        val sanitizedTitle = sanitizeFilename(track.title)
        _activeDownloadVideoId.value = track.videoId
        _downloadStatusText.value = "Extracting stream..."

        activeDownloadJob = scope.launch {
            var tempInputFile: File? = null
            var tempMp3File: File? = null
            var taggedMp3File: File? = null

            try {
                Log.d(TAG, "Starting MP3 download for videoId=${track.videoId}, title='${track.title}'")

                // Step 1: Extract stream URL + metadata
                _downloadStatusText.value = "Extracting stream..."
                val streamInfo = withTimeout(30_000L) {
                    YouTubeStreamExtractor.extractDownloadAudioStream(track.videoId)
                }.getOrElse { err ->
                    throw Exception("Stream extraction failed: ${err.message ?: "Unavailable"}")
                }
                Log.d(
                    TAG,
                    "Stream extracted: format=${streamInfo.formatName}, bitrate=${streamInfo.bitrate}, progressive=${streamInfo.isProgressive}, year=${streamInfo.releaseYear}"
                )

                // Step 2: Download raw audio stream with timeouts & chunked range support
                _downloadStatusText.value = "Downloading audio..."
                tempInputFile = File(appContext.cacheDir, "dl_${track.videoId}_${System.currentTimeMillis()}.tmp")
                withTimeout(DOWNLOAD_TIMEOUT_MS) {
                    downloadAudioStreamToFile(streamInfo.url, tempInputFile)
                }

                if (!tempInputFile.exists() || tempInputFile.length() == 0L) {
                    throw Exception("Downloaded audio stream is 0 bytes.")
                }
                Log.d(TAG, "Download finished: ${tempInputFile.length()} bytes -> ${tempInputFile.absolutePath}")

                // Step 3: Decode via MediaExtractor/MediaCodec and encode pure MP3 frames via TAndroidLame
                // Note: Do NOT pass LameBuilder.setId3tag* because TAndroidLame JNI passes UTF-16LE chars
                // into LAME C strings, truncating titles/artists to their first character.
                _downloadStatusText.value = "Encoding MP3..."
                tempMp3File = File(appContext.cacheDir, "enc_${track.videoId}_${System.currentTimeMillis()}.mp3")
                withTimeout(ENCODE_TIMEOUT_MS) {
                    transcodeToMp3(
                        inputFile = tempInputFile,
                        outputFile = tempMp3File
                    )
                }

                if (!tempMp3File.exists() || tempMp3File.length() == 0L) {
                    throw Exception("MP3 encoding produced an empty file.")
                }
                Log.d(TAG, "MP3 encoding finished: ${tempMp3File.length()} bytes -> ${tempMp3File.absolutePath}")

                // Step 4: Embed full ID3v2.3 tags (TIT2, TPE1, TALB, TYER, TCON, COMM) & Cover Art (APIC)
                _downloadStatusText.value = "Embedding tags & cover art..."
                val metadata = Mp3MetadataWriter.buildCleanMetadata(
                    rawTitle = track.title,
                    rawArtist = track.channel,
                    releaseYear = streamInfo.releaseYear
                )
                taggedMp3File = Mp3MetadataWriter.embedId3v23Tags(
                    mp3File = tempMp3File,
                    videoId = track.videoId,
                    primaryThumbnailUrl = track.thumbnailUrl,
                    highResThumbnailUrl = streamInfo.highResThumbnailUrl,
                    metadata = metadata
                )

                // Step 5: Save <Sanitized Title>.mp3 to Download/Lunaria and index in MediaStore
                _downloadStatusText.value = "Saving to Download/Lunaria..."
                val savedLocation = saveMp3ToDownloads(
                    context = appContext,
                    mp3File = taggedMp3File,
                    fileNameBase = sanitizedTitle,
                    metadata = metadata
                )
                Log.d(TAG, "Saved MP3 successfully to $savedLocation")

                _feedbackEvent.value = DownloadFeedback(
                    message = "Saved to Download/Lunaria/$sanitizedTitle.mp3",
                    isError = false
                )
            } catch (ce: CancellationException) {
                Log.d(TAG, "Download cancelled for ${track.videoId}")
                _feedbackEvent.value = DownloadFeedback(
                    message = "Download cancelled.",
                    isError = false
                )
            } catch (t: Throwable) {
                Log.e(TAG, "Download/MP3 pipeline error for ${track.videoId}: ${t.message}", t)
                _feedbackEvent.value = DownloadFeedback(
                    message = "Download failed: ${t.message ?: t.javaClass.simpleName}",
                    isError = true
                )
            } finally {
                runCatching { if (tempInputFile?.exists() == true) tempInputFile.delete() }
                runCatching { if (tempMp3File?.exists() == true) tempMp3File.delete() }
                runCatching { if (taggedMp3File?.exists() == true) taggedMp3File.delete() }
                activeDownloadJob = null
                _activeDownloadVideoId.value = null
                _downloadStatusText.value = null
            }
        }
    }

    private suspend fun downloadAudioStreamToFile(streamUrl: String, targetFile: File) {
        val totalLenFromQuery = runCatching {
            Uri.parse(streamUrl).getQueryParameter("clen")?.toLongOrNull()
        }.getOrNull()

        Log.d(TAG, "Preparing HTTP download (clen=$totalLenFromQuery)")

        FileOutputStream(targetFile).use { output ->
            if (totalLenFromQuery != null && totalLenFromQuery > 0L) {
                var offset = 0L
                while (offset < totalLenFromQuery) {
                    coroutineContext.ensureActive()
                    val end = (offset + CHUNK_SIZE_BYTES - 1L).coerceAtMost(totalLenFromQuery - 1L)
                    val request = Request.Builder()
                        .url(streamUrl)
                        .header("User-Agent", OkHttpDownloader.DEFAULT_USER_AGENT)
                        .header("Range", "bytes=$offset-$end")
                        .get()
                        .build()

                    val writtenChunk = client.newCall(request).execute().use { response ->
                        val code = response.code
                        Log.d(TAG, "Range GET bytes=$offset-$end -> HTTP $code")
                        if (!response.isSuccessful && code != 206) {
                            throw Exception("HTTP $code while downloading audio chunk.")
                        }
                        val body = response.body ?: throw Exception("Empty response body from stream.")

                        var chunkBytes = 0L
                        body.byteStream().use { input ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                chunkBytes += read
                            }
                        }
                        if (code == 200) {
                            offset = totalLenFromQuery
                        } else {
                            offset += chunkBytes
                        }
                        chunkBytes
                    }

                    if (writtenChunk == 0L && offset < totalLenFromQuery) {
                        throw Exception("Stream stalled at $offset / $totalLenFromQuery bytes.")
                    }

                    val pct = ((offset.toDouble() / totalLenFromQuery.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                    _downloadStatusText.value = "Downloading audio... $pct%"
                }
                output.flush()
                Log.d(TAG, "Chunked download complete: $offset bytes")
            } else {
                val request = Request.Builder()
                    .url(streamUrl)
                    .header("User-Agent", OkHttpDownloader.DEFAULT_USER_AGENT)
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    val code = response.code
                    val contentLength = response.body?.contentLength() ?: -1L
                    Log.d(TAG, "Direct GET -> HTTP $code, contentLength=$contentLength")
                    if (!response.isSuccessful) {
                        throw Exception("HTTP $code while downloading audio stream.")
                    }
                    val body = response.body ?: throw Exception("Empty response body from audio stream.")
                    var totalWritten = 0L
                    body.byteStream().use { input ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            totalWritten += read
                            if (contentLength > 0L) {
                                val pct = ((totalWritten.toDouble() / contentLength.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                                _downloadStatusText.value = "Downloading audio... $pct%"
                            }
                        }
                    }
                    output.flush()
                    Log.d(TAG, "Direct download complete: $totalWritten bytes")
                }
            }
        }
    }

    private suspend fun transcodeToMp3(
        inputFile: File,
        outputFile: File
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var lame: AndroidLame? = null
        var fos: FileOutputStream? = null

        try {
            extractor.setDataSource(inputFile.absolutePath)

            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            var mime = ""
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val trackMime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (trackMime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    mime = trackMime
                    break
                }
            }

            if (audioTrackIndex == -1 || trackFormat == null) {
                throw Exception("No decodable audio track found in downloaded file.")
            }

            extractor.selectTrack(audioTrackIndex)
            var sampleRate = trackFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
            var channelCount = trackFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2)
            var pcmEncoding = trackFormat.getIntegerOrDefault(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)

            Log.d(TAG, "Encoder pipeline starting: mime=$mime, sampleRate=$sampleRate, channels=$channelCount")

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(trackFormat, null, null, 0)
                start()
            }

            fos = FileOutputStream(outputFile)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var mp3Buffer = ByteArray(16 * 1024)
            var eosWaitIterations = 0
            var totalFramesEncoded = 0L

            while (!outputDone) {
                coroutineContext.ensureActive()

                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                                Log.d(TAG, "MediaExtractor reached EOS input")
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (inputDone) {
                            eosWaitIterations++
                            if (eosWaitIterations > 400) {
                                if (totalFramesEncoded > 0L) {
                                    Log.w(TAG, "Decoder EOS wait timed out after $totalFramesEncoded frames; finalizing MP3")
                                    outputDone = true
                                } else {
                                    throw Exception("Audio decoder ($mime) stalled before producing any PCM frames.")
                                }
                            }
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        sampleRate = outFmt.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channelCount = outFmt.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channelCount)
                        pcmEncoding = outFmt.getIntegerOrDefault(MediaFormat.KEY_PCM_ENCODING, pcmEncoding)
                        Log.d(TAG, "Decoder output format changed: sampleRate=$sampleRate, channels=$channelCount, pcmEncoding=$pcmEncoding")
                    }
                    outIdx >= 0 -> {
                        eosWaitIterations = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val chunk = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN)

                            val outChannels = channelCount.coerceIn(1, 2)
                            if (lame == null) {
                                lame = try {
                                    LameBuilder()
                                        .setInSampleRate(sampleRate)
                                        .setOutChannels(outChannels)
                                        .setOutBitrate(192)
                                        .setOutSampleRate(sampleRate)
                                        .setQuality(4)
                                        .build()
                                } catch (t: Throwable) {
                                    throw Exception("MP3 encoder initialization failed: ${t.message ?: t.javaClass.simpleName}", t)
                                }
                                Log.d(TAG, "AndroidLame encoder initialized ($sampleRate Hz, ${outChannels}ch, 192kbps)")
                            }

                            val pcmShorts: ShortArray = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                val floatBuf = chunk.asFloatBuffer()
                                val count = floatBuf.remaining()
                                ShortArray(count) {
                                    (floatBuf.get().coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                                }
                            } else {
                                val shortBuf = chunk.asShortBuffer()
                                val arr = ShortArray(shortBuf.remaining())
                                shortBuf.get(arr)
                                arr
                            }

                            val totalSamplesPerChannel = pcmShorts.size / channelCount.coerceAtLeast(1)
                            if (totalSamplesPerChannel > 0) {
                                val requiredMp3Size = (7200 + totalSamplesPerChannel * 2 * 1.25).toInt()
                                if (mp3Buffer.size < requiredMp3Size) {
                                    mp3Buffer = ByteArray(requiredMp3Size)
                                }

                                val encodedBytes = if (outChannels == 1) {
                                    val mono = if (channelCount == 1) pcmShorts else ShortArray(totalSamplesPerChannel) { f ->
                                        pcmShorts[f * channelCount]
                                    }
                                    lame.encode(mono, mono, totalSamplesPerChannel, mp3Buffer)
                                } else {
                                    val left = ShortArray(totalSamplesPerChannel)
                                    val right = ShortArray(totalSamplesPerChannel)
                                    for (f in 0 until totalSamplesPerChannel) {
                                        val base = f * channelCount
                                        left[f] = pcmShorts[base]
                                        right[f] = pcmShorts[base + 1]
                                    }
                                    lame.encode(left, right, totalSamplesPerChannel, mp3Buffer)
                                }

                                if (encodedBytes > 0) {
                                    fos.write(mp3Buffer, 0, encodedBytes)
                                }
                                totalFramesEncoded += totalSamplesPerChannel
                            }
                        }

                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (totalFramesEncoded == 0L || lame == null) {
                throw Exception("Audio decoder ($mime) produced 0 PCM frames.")
            }

            val flushed = lame.flush(mp3Buffer)
            if (flushed > 0) {
                fos.write(mp3Buffer, 0, flushed)
            }
            fos.flush()
            Log.d(TAG, "Encoder finished: $totalFramesEncoded frames encoded -> ${outputFile.length()} raw MP3 bytes")
        } finally {
            runCatching { lame?.close() }
            runCatching { fos?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, defaultValue: Int): Int {
        return if (containsKey(key)) getInteger(key) else defaultValue
    }

    private suspend fun saveMp3ToDownloads(
        context: Context,
        mp3File: File,
        fileNameBase: String,
        metadata: Mp3MetadataWriter.Mp3Metadata
    ): String = withContext(Dispatchers.IO) {
        val fileName = "$fileNameBase.mp3"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.TITLE, metadata.title)
                put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/$SUBFOLDER")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    put(MediaStore.MediaColumns.ARTIST, metadata.artist)
                    put(MediaStore.MediaColumns.ALBUM, metadata.album)
                }
                put(MediaStore.Downloads.IS_PENDING, 1)
            }

            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw Exception("Could not create MediaStore entry in Download/$SUBFOLDER.")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(mp3File).use { input ->
                        input.copyTo(out)
                    }
                    out.flush()
                } ?: throw Exception("Unable to open output stream for $fileName.")

                val clearPending = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, clearPending, null, null)

                // Query actual filesystem path (if exposed) and run MediaScannerConnection so MediaStore.Audio.Media
                // immediately indexes the embedded ID3v2.3 tags and APIC cover art
                val resolvedPath = runCatching {
                    resolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()
                    ?: File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        "$SUBFOLDER/$fileName"
                    ).takeIf { it.exists() }?.absolutePath

                if (!resolvedPath.isNullOrBlank()) {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(resolvedPath),
                        arrayOf("audio/mpeg"),
                        null
                    )
                }

                "$uri (Download/$SUBFOLDER/$fileName)"
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val lunariaDir = File(downloadsDir, SUBFOLDER)
            if (!lunariaDir.exists() && !lunariaDir.mkdirs()) {
                throw Exception("Could not create directory: ${lunariaDir.absolutePath}")
            }

            var targetFile = File(lunariaDir, fileName)
            if (targetFile.exists()) {
                targetFile = File(lunariaDir, "${fileNameBase}_${System.currentTimeMillis() % 10000}.mp3")
            }

            FileInputStream(mp3File).use { input ->
                FileOutputStream(targetFile).use { out ->
                    input.copyTo(out)
                    out.flush()
                }
            }

            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf("audio/mpeg"),
                null
            )
            targetFile.absolutePath
        }
    }

    private fun sanitizeFilename(raw: String): String {
        // Strip only illegal filesystem characters (/ \ : * ? " < > |) while preserving readable letters & spaces
        val cleaned = raw
            .replace(Regex("""[/\\:*?"<>|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(120)
            .trim('.', ' ')
        return cleaned.ifBlank { "Lunaria_Track_${System.currentTimeMillis()}" }
    }
}
