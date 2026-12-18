package com.koanoto.app.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppTab(val label: String) {
    INBOX("Inbox"),
    QUEUE("Saved"),
    SUBS("Subs"),
    DISCOVER("Discover"),
}

enum class EpisodeState(val code: Int) {
    NEW(0),
    IN_PROGRESS(1),
    PLAYED(2),
    ARCHIVED(3);

    companion object {
        fun fromCode(code: Int): EpisodeState = entries.firstOrNull { it.code == code } ?: NEW
    }
}

enum class AutoQueueMode(val code: Int, val label: String) {
    INBOX_ONLY(0, "Inbox only"),
    ADD_TO_FRONT(1, "Save next"),
    ADD_TO_END(2, "Auto-save");

    companion object {
        fun fromCode(code: Int): AutoQueueMode = entries.firstOrNull { it.code == code } ?: INBOX_ONLY
    }
}

data class Chapter(
    val startSec: Double,
    val title: String,
    val imageUrl: String? = null,
    val url: String? = null,
)

data class PodcastShow(
    val id: Long = 0,
    val feedUrl: String,
    val title: String,
    val author: String = "",
    val description: String = "",
    val artworkUrl: String = "",
    val websiteUrl: String = "",
    val lastRefreshedAt: Long = 0L,
    val speedOverride: Float? = null,
    val skipIntroSec: Int = 0,
    val skipOutroSec: Int = 0,
    val autoQueueMode: AutoQueueMode = AutoQueueMode.INBOX_ONLY,
    val notifyNew: Boolean = false,
    val isMuted: Boolean = false,
    val authUsername: String = "",
    val authPassword: String = "",
    val unplayedCount: Int = 0,
    val latestEpisodeAt: Long = 0L,
)

data class Episode(
    val id: Long = 0,
    val showId: Long,
    val showTitle: String = "",
    val showArtworkUrl: String = "",
    val guid: String,
    val title: String,
    val summary: String = "",
    val audioUrl: String,
    val episodeUrl: String = "",
    val artworkUrl: String = "",
    val publishedAt: Long = 0L,
    val durationSec: Double = 0.0,
    val positionSec: Double = 0.0,
    val state: EpisodeState = EpisodeState.NEW,
    val localFilePath: String? = null,
    val fileSizeBytes: Long = 0L,
    val chapters: List<Chapter> = emptyList(),
    val chaptersUrl: String? = null,
    val transcriptUrl: String? = null,
    val lastPlayedAt: Long = 0L,
) {
    val effectiveArtwork: String get() = artworkUrl.ifBlank { showArtworkUrl }
    fun artworkFor(pref: ArtworkPreference): String = when (pref) {
        ArtworkPreference.EPISODE -> artworkUrl.ifBlank { showArtworkUrl }
        ArtworkPreference.SHOW -> showArtworkUrl.ifBlank { artworkUrl }
    }
    val isDownloaded: Boolean get() = !localFilePath.isNullOrBlank()
    val progressFrac: Float
        get() = if (durationSec > 1.0) (positionSec / durationSec).toFloat().coerceIn(0f, 1f) else 0f
    val remainingSec: Double
        get() = (durationSec - positionSec).coerceAtLeast(0.0)

    fun formatMetaLine(includeRemaining: Boolean = true): String {
        val dur = if (includeRemaining && positionSec > 10.0 && durationSec > 0.0 && state != EpisodeState.PLAYED) {
            "${formatDurationShort(remainingSec)} left"
        } else {
            formatDurationShort(durationSec)
        }
        return listOf(dur, formatRelativeDate(publishedAt)).filter { it.isNotBlank() }.joinToString(" · ")
    }
}

data class QueueEntry(
    val queueId: Long,
    val sortOrder: Int,
    val episode: Episode,
)

data class DirectoryPodcast(
    val title: String,
    val author: String,
    val feedUrl: String,
    val artworkUrl: String,
    val genre: String = "",
    val episodeCount: Int = 0,
)

enum class SubsSortOrder(val id: String, val label: String) {
    LAST_ADDED("last_added", "Last added"),
    ALPHABETICAL("alphabetical", "A–Z"),
    RECENT_ACTIVITY("recent_activity", "Recent");

    fun next(): SubsSortOrder {
        val all = entries
        return all[(all.indexOf(this) + 1) % all.size]
    }

    companion object {
        fun fromId(id: String?): SubsSortOrder = entries.firstOrNull { it.id == id } ?: LAST_ADDED
    }
}

enum class SavedSortOrder(val id: String, val label: String) {
    LAST_SAVED("last_saved", "Last saved"),
    PUBLISHED("published", "Published");

    fun next(): SavedSortOrder = when (this) {
        LAST_SAVED -> PUBLISHED
        PUBLISHED -> LAST_SAVED
    }

    fun sort(entries: List<QueueEntry>): List<QueueEntry> = when (this) {
        LAST_SAVED -> entries.sortedByDescending { it.queueId }
        PUBLISHED -> entries.sortedWith(
            compareByDescending<QueueEntry> { it.episode.publishedAt }.thenByDescending { it.queueId }
        )
    }

    companion object {
        fun fromId(id: String?): SavedSortOrder = entries.firstOrNull { it.id == id } ?: LAST_SAVED
    }
}

enum class ArtworkPreference(val id: String, val label: String) {
    EPISODE("episode", "Episode"),
    SHOW("show", "Podcast");

    companion object {
        fun fromId(id: String?): ArtworkPreference = entries.firstOrNull { it.id == id } ?: EPISODE
    }
}

enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("system", "System"),
    DARK("dark", "Dark"),
    LIGHT("light", "Light");

    companion object {
        fun fromId(id: String?): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val artworkPreference: ArtworkPreference = ArtworkPreference.EPISODE,
    val matchCoverBackground: Boolean = false,
    val subsSortOrder: SubsSortOrder = SubsSortOrder.LAST_ADDED,
    val savedSortOrder: SavedSortOrder = SavedSortOrder.LAST_SAVED,
    val defaultSpeed: Float = 1.0f,
    val skipBackSec: Int = 15,
    val skipForwardSec: Int = 30,
    val smartRewind: Boolean = true,
    val volumeLeveling: Boolean = false,
    val autoDeletePlayed: Boolean = true,
    val autoDownloadSaved: Boolean = false,
    val backgroundRefresh: Boolean = false,
)

fun formatClock(seconds: Double): String {
    val total = seconds.toLong().coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}

fun formatDurationShort(seconds: Double): String {
    val totalMin = ((seconds + 30.0) / 60.0).toLong().coerceAtLeast(0L)
    if (totalMin <= 0L) return ""
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

fun formatRelativeDate(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    val now = System.currentTimeMillis()
    val diffDays = ((now - epochMs) / 86_400_000L)
    return when {
        diffDays <= 0L -> "Today"
        diffDays == 1L -> "Yesterday"
        diffDays < 7L -> "${diffDays}d ago"
        else -> SimpleDateFormat("MMM d", Locale.US).format(Date(epochMs))
    }
}

fun formatSpeed(speed: Float): String {
    val rounded = (Math.round(speed * 100f) / 100f)
    return when {
        rounded % 1f == 0f -> "${rounded.toInt()}×"
        (rounded * 10f) % 1f == 0f -> String.format(Locale.US, "%.1f×", rounded)
        else -> String.format(Locale.US, "%.2f×", rounded)
    }
}

fun nextSpeedStep(current: Float): Float = when {
    current < 1.15f -> 1.25f
    current < 1.40f -> 1.5f
    else -> 1.0f
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) String.format(Locale.US, "%.1f GB", mb / 1024.0)
    else String.format(Locale.US, "%.0f MB", mb.coerceAtLeast(1.0))
}

/**
 * Canonical show identity matching across HTTP redirects, scheme/www/trailing-slash differences,
 * and directory vs RSS feed metadata so the same podcast can never be followed twice.
 */
object FeedIdentity {
    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        return runCatching {
            val uri = java.net.URI(trimmed)
            val host = uri.host?.lowercase(Locale.US)?.removePrefix("www.")
                ?: return trimmed.lowercase(Locale.US).trimEnd('/')
            val path = (uri.rawPath ?: "").trimEnd('/')
            val query = uri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?$it" } ?: ""
            "$host$path$query"
        }.getOrElse {
            trimmed.lowercase(Locale.US)
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
                .trimEnd('/')
        }
    }

    fun normalizeText(raw: String): String =
        raw.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")

    fun sameShow(
        feedUrlA: String,
        titleA: String,
        authorA: String,
        feedUrlB: String,
        titleB: String,
        authorB: String,
    ): Boolean {
        val uA = normalizeUrl(feedUrlA)
        val uB = normalizeUrl(feedUrlB)
        if (uA.isNotBlank() && uA == uB) return true
        val tA = normalizeText(titleA)
        val tB = normalizeText(titleB)
        if (tA.isBlank() || tA != tB) return false
        val aA = normalizeText(authorA)
        val aB = normalizeText(authorB)
        return aA.isBlank() || aB.isBlank() || aA == aB || aA.contains(aB) || aB.contains(aA)
    }
}

sealed interface RichNoteSpan {
    data class Plain(val text: String) : RichNoteSpan
    data class Link(val label: String, val url: String) : RichNoteSpan
    data class Timestamp(val label: String, val seconds: Double) : RichNoteSpan
}

/**
 * Tokenizes cleaned RSS show notes into plain text, clickable `[label](https://...)` or bare URLs,
 * and clickable `MM:SS` / `H:MM:SS` timestamps. Pure JVM Kotlin so it's unit-tested directly.
 */
object RichNoteParser {
    private val tokenRegex = Regex(
        """\[([^\]]+)\]\((https?://[^\s)]+)\)|(https?://[^\s<>()]+(?<![.,;:!?)\]]))|(?<!\d)(\d{1,2}:\d{2}(?::\d{2})?)(?!\d)"""
    )
    private val mdLinkRegex = Regex("""\[([^\]]+)\]\((https?://[^\s)]+)\)""")

    fun stripMarkdownLinks(text: String): String =
        mdLinkRegex.replace(text) { it.groupValues[1] }

    fun parseTimestampSec(token: String): Double? {
        val parts = token.split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> if (parts[1] < 60) parts[0] * 60.0 + parts[1] else null
            3 -> if (parts[1] < 60 && parts[2] < 60) parts[0] * 3600.0 + parts[1] * 60.0 + parts[2] else null
            else -> null
        }
    }

    fun tokenize(text: String): List<RichNoteSpan> {
        if (text.isBlank()) return emptyList()
        val out = mutableListOf<RichNoteSpan>()
        var cursor = 0
        for (m in tokenRegex.findAll(text)) {
            if (m.range.first > cursor) {
                out.add(RichNoteSpan.Plain(text.substring(cursor, m.range.first)))
            }
            val mdLabel = m.groupValues[1]
            val mdUrl = m.groupValues[2]
            val bareUrl = m.groupValues[3]
            val ts = m.groupValues[4]
            when {
                mdUrl.isNotBlank() -> out.add(RichNoteSpan.Link(mdLabel.ifBlank { mdUrl }, mdUrl))
                bareUrl.isNotBlank() -> out.add(RichNoteSpan.Link(bareUrl, bareUrl))
                ts.isNotBlank() -> {
                    val sec = parseTimestampSec(ts)
                    if (sec != null) out.add(RichNoteSpan.Timestamp(ts, sec))
                    else out.add(RichNoteSpan.Plain(ts))
                }
            }
            cursor = m.range.last + 1
        }
        if (cursor < text.length) {
            out.add(RichNoteSpan.Plain(text.substring(cursor)))
        }
        return out
    }
}
