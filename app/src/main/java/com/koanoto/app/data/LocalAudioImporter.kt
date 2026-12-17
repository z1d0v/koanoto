package com.koanoto.app.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.Locale

data class ImportedLocalAudio(
    val guid: String,
    val title: String,
    val author: String,
    val durationSec: Double,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val artworkUrl: String,
)

/**
 * Sideloads local audio files (MP3, M4A, M4B, OPUS, WAV, AAC, OGG, FLAC) into app-private storage
 * so they appear directly in Saved with full playback controls, speed, and position persistence.
 */
object LocalAudioImporter {
    const val LOCAL_FEED_URL = "local://sideload"
    const val LOCAL_SHOW_TITLE = "Local audio"

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "m4a", "m4b", "opus", "ogg", "wav", "aac", "flac", "webm", "amr", "3gp",
    )

    fun isAudioFilename(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in AUDIO_EXTENSIONS
    }

    fun cleanFileTitle(displayName: String): String {
        val trimmed = displayName.trim().substringAfterLast('/')
        if (trimmed.isBlank()) return LOCAL_SHOW_TITLE
        val dotIdx = trimmed.lastIndexOf('.')
        val stem = if (dotIdx > 0) {
            val ext = trimmed.substring(dotIdx + 1).lowercase(Locale.US)
            if (ext in AUDIO_EXTENSIONS) trimmed.substring(0, dotIdx) else trimmed
        } else {
            trimmed
        }
        val cleaned = stem
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.ifBlank { LOCAL_SHOW_TITLE }
    }

    fun importFromUri(context: Context, uri: Uri): ImportedLocalAudio {
        val displayName = resolveDisplayName(context, uri)
        val ext = displayName.substringAfterLast('.', "")
            .lowercase(Locale.US)
            .takeIf { it in AUDIO_EXTENSIONS }
            ?: inferExtensionFromMime(context.contentResolver.getType(uri))
            ?: "mp3"

        val dir = File(context.filesDir, "local_audio").apply { mkdirs() }
        val ts = System.currentTimeMillis()
        val safeBase = cleanFileTitle(displayName)
            .replace(Regex("[^A-Za-z0-9\\-_ ]"), "")
            .trim()
            .replace(' ', '_')
            .take(40)
            .ifBlank { "audio" }
        val destFile = File(dir, "local_${ts}_${safeBase}.$ext")

        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open audio file")
        stream.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = 32 * 1024)
            }
        }

        val size = destFile.length()
        if (size <= 0L) {
            runCatching { destFile.delete() }
            throw IllegalStateException("Audio file is empty")
        }

        var metaTitle = ""
        var metaAuthor = ""
        var durationSec = 0.0
        var artworkUrl = ""

        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(destFile.absolutePath)
            metaTitle = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim().orEmpty()
            metaAuthor = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.trim()
                    ?.takeIf { it.isNotBlank() }
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()
                    ?.takeIf { it.isNotBlank() }
                ?: ""
            val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (durMs > 0L) durationSec = durMs / 1000.0
            val artBytes = mmr.embeddedPicture
            if (artBytes != null && artBytes.isNotEmpty()) {
                val artFile = File(dir, "local_${ts}_art.jpg")
                runCatching {
                    artFile.writeBytes(artBytes)
                    artworkUrl = "file://${artFile.absolutePath}"
                }
            }
        } catch (t: Throwable) {
            AppLog.w("LocalAudio", "Metadata read skipped: ${t.message}")
        } finally {
            runCatching { mmr.release() }
        }

        val title = metaTitle.ifBlank { cleanFileTitle(displayName) }
        AppLog.i("LocalAudio", "Imported \"$title\" ($size bytes, ${durationSec.toInt()}s)")
        return ImportedLocalAudio(
            guid = "local:$ts:${destFile.name}",
            title = title,
            author = metaAuthor,
            durationSec = durationSec,
            localFilePath = destFile.absolutePath,
            fileSizeBytes = size,
            artworkUrl = artworkUrl,
        )
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "audio.mp3"
    }

    private fun inferExtensionFromMime(mime: String?): String? = when (mime?.lowercase(Locale.US)) {
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
        "audio/x-m4b", "audio/m4b" -> "m4b"
        "audio/opus" -> "opus"
        "audio/ogg", "application/ogg" -> "ogg"
        "audio/wav", "audio/x-wav" -> "wav"
        "audio/aac" -> "aac"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/webm" -> "webm"
        else -> null
    }
}
