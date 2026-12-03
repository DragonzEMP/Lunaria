package com.lunaria.musicplayer.online

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Pure-Kotlin ID3v2.3 tag and APIC front cover art writer with zero native/library bloat.
 * Writes TIT2, TPE1, TALB, TYER, TCON, COMM, and APIC (image/jpeg, Cover Front 0x03).
 */
object Mp3MetadataWriter {

    private const val TAG = "LunariaDownload"

    private val imageClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    data class Mp3Metadata(
        val title: String,
        val artist: String,
        val album: String,
        val year: Int,
        val genre: String = "Music",
        val comment: String = "Downloaded via Lunaria"
    )

    fun buildCleanMetadata(
        rawTitle: String,
        rawArtist: String,
        rawAlbum: String? = null,
        releaseYear: Int? = null
    ): Mp3Metadata {
        val cleanTitle = rawTitle.replace(Regex("""\s+"""), " ").trim().ifBlank { "Untitled Track" }
        val cleanArtist = rawArtist
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { "Unknown Artist" }
        val cleanAlbum = rawAlbum
            ?.takeIf { it.isNotBlank() && !it.equals("YouTube Music", ignoreCase = true) }
            ?.trim()
            ?: "Lunaria Downloads"
        val validYear = releaseYear?.takeIf { it in 1900..2100 }
            ?: Calendar.getInstance().get(Calendar.YEAR)

        return Mp3Metadata(
            title = cleanTitle,
            artist = cleanArtist,
            album = cleanAlbum,
            year = validYear
        )
    }

    /**
     * Downloads the highest-resolution artwork available, crops/compresses to square JPEG,
     * and prepends a complete ID3v2.3 tag block to [mp3File] atomically.
     */
    suspend fun embedId3v23Tags(
        mp3File: File,
        videoId: String,
        primaryThumbnailUrl: String?,
        highResThumbnailUrl: String?,
        metadata: Mp3Metadata
    ): File = withContext(Dispatchers.IO) {
        val coverJpegBytes = fetchSquareCoverJpeg(
            videoId = videoId,
            candidates = listOfNotNull(
                "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg",
                "https://i.ytimg.com/vi/$videoId/sddefault.jpg",
                highResThumbnailUrl,
                primaryThumbnailUrl,
                "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            ).distinct()
        )

        val framesBuffer = ByteArrayOutputStream()
        writeTextFrame(framesBuffer, "TIT2", metadata.title)
        writeTextFrame(framesBuffer, "TPE1", metadata.artist)
        writeTextFrame(framesBuffer, "TALB", metadata.album)
        writeTextFrame(framesBuffer, "TYER", metadata.year.toString())
        writeTextFrame(framesBuffer, "TCON", metadata.genre)
        writeCommentFrame(framesBuffer, metadata.comment)

        if (coverJpegBytes != null && coverJpegBytes.isNotEmpty()) {
            writeApicFrame(framesBuffer, coverJpegBytes)
            Log.d(TAG, "Embedded APIC cover art (${coverJpegBytes.size} bytes) into ID3v2.3 tag")
        } else {
            Log.w(TAG, "No cover art downloaded for $videoId; embedding text frames only")
        }

        val frameBytes = framesBuffer.toByteArray()
        val headerBytes = buildId3v23Header(frameBytes.size)

        val taggedFile = File(mp3File.parentFile, "tagged_${mp3File.name}")
        FileOutputStream(taggedFile).use { out ->
            out.write(headerBytes)
            out.write(frameBytes)
            FileInputStream(mp3File).use { input ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    out.write(buf, 0, read)
                }
            }
            out.flush()
        }

        if (!mp3File.delete()) {
            Log.w(TAG, "Could not delete untagged temp file: ${mp3File.absolutePath}")
        }
        Log.d(
            TAG,
            "ID3v2.3 tags written: TIT2='${metadata.title}', TPE1='${metadata.artist}', TALB='${metadata.album}', TYER=${metadata.year}"
        )
        taggedFile
    }

    private fun buildId3v23Header(tagBodySize: Int): ByteArray {
        return byteArrayOf(
            'I'.code.toByte(),
            'D'.code.toByte(),
            '3'.code.toByte(),
            0x03, // ID3v2.3
            0x00, // revision 0
            0x00, // flags
            ((tagBodySize shr 21) and 0x7F).toByte(),
            ((tagBodySize shr 14) and 0x7F).toByte(),
            ((tagBodySize shr 7) and 0x7F).toByte(),
            (tagBodySize and 0x7F).toByte()
        )
    }

    private fun writeFrameHeader(out: ByteArrayOutputStream, frameId: String, payloadSize: Int) {
        val idBytes = frameId.toByteArray(Charsets.ISO_8859_1)
        out.write(idBytes, 0, 4)
        // ID3v2.3 uses standard 32-bit big-endian frame sizes (not synchsafe)
        out.write((payloadSize ushr 24) and 0xFF)
        out.write((payloadSize ushr 16) and 0xFF)
        out.write((payloadSize ushr 8) and 0xFF)
        out.write(payloadSize and 0xFF)
        out.write(0x00) // status flags
        out.write(0x00) // format flags
    }

    private fun writeTextFrame(out: ByteArrayOutputStream, frameId: String, value: String) {
        if (value.isBlank()) return
        val textBytes = value.toByteArray(Charsets.UTF_16LE)
        // Payload: 0x01 (UTF-16 with BOM) + 0xFF 0xFE (LE BOM) + UTF-16LE bytes
        val payloadSize = 3 + textBytes.size
        writeFrameHeader(out, frameId, payloadSize)
        out.write(0x01)
        out.write(0xFF)
        out.write(0xFE)
        out.write(textBytes)
    }

    private fun writeCommentFrame(out: ByteArrayOutputStream, comment: String) {
        if (comment.isBlank()) return
        val commentBytes = comment.toByteArray(Charsets.UTF_16LE)
        // Payload: encoding(1) + "eng"(3) + empty short desc UTF-16LE BOM+null(4) + LE BOM(2) + text
        val payloadSize = 1 + 3 + 4 + 2 + commentBytes.size
        writeFrameHeader(out, "COMM", payloadSize)
        out.write(0x01) // UTF-16 with BOM
        out.write('e'.code)
        out.write('n'.code)
        out.write('g'.code)
        // Short content description: "" (LE BOM + 0x0000 terminator)
        out.write(0xFF)
        out.write(0xFE)
        out.write(0x00)
        out.write(0x00)
        // Actual comment text
        out.write(0xFF)
        out.write(0xFE)
        out.write(commentBytes)
    }

    private fun writeApicFrame(out: ByteArrayOutputStream, jpegBytes: ByteArray) {
        val mimeBytes = "image/jpeg".toByteArray(Charsets.ISO_8859_1)
        // Payload: encoding(0x00) + mime + 0x00 + picType(0x03 Cover Front) + empty desc(0x00) + jpegBytes
        val payloadSize = 1 + mimeBytes.size + 1 + 1 + 1 + jpegBytes.size
        writeFrameHeader(out, "APIC", payloadSize)
        out.write(0x00) // ISO-8859-1 for MIME & description
        out.write(mimeBytes)
        out.write(0x00)
        out.write(0x03) // Picture Type: Cover (front)
        out.write(0x00) // Empty description terminator
        out.write(jpegBytes)
    }

    private fun fetchSquareCoverJpeg(videoId: String, candidates: List<String>): ByteArray? {
        for (url in candidates) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", OkHttpDownloader.DEFAULT_USER_AGENT)
                    .get()
                    .build()

                val rawBytes = imageClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) null
                    else response.body?.bytes()
                } ?: continue

                if (rawBytes.size < 2048) continue

                val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: continue
                var cropped: Bitmap? = null
                var scaled: Bitmap? = null
                try {
                    // Center-crop to 1:1 square so 16:9 YouTube thumbnails become clean square album art without black bars
                    val side = min(decoded.width, decoded.height)
                    val offsetX = (decoded.width - side) / 2
                    val offsetY = (decoded.height - side) / 2
                    cropped = if (decoded.width != decoded.height) {
                        Bitmap.createBitmap(decoded, offsetX, offsetY, side, side)
                    } else {
                        decoded
                    }

                    val targetSide = side.coerceAtMost(640)
                    scaled = if (cropped.width != targetSide) {
                        Bitmap.createScaledBitmap(cropped, targetSide, targetSide, true)
                    } else {
                        cropped
                    }

                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 90, baos)
                    val result = baos.toByteArray()
                    Log.d(TAG, "Fetched cover art for $videoId from $url (${scaled.width}x${scaled.height}, ${result.size} bytes)")
                    return result
                } finally {
                    if (scaled != null && scaled !== cropped && scaled !== decoded) scaled.recycle()
                    if (cropped != null && cropped !== decoded) cropped.recycle()
                    decoded.recycle()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Artwork fetch failed for $url: ${e.message}")
            }
        }
        return null
    }
}
