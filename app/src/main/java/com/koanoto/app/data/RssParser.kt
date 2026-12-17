package com.koanoto.app.data

import com.koanoto.app.model.Chapter
import com.koanoto.app.model.Episode
import com.koanoto.app.model.PodcastShow
import org.json.JSONArray
import org.json.JSONObject
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.SAXParserFactory

data class ParsedFeed(
    val show: PodcastShow,
    val episodes: List<Episode>,
)

/**
 * Clean-room RSS 2.0 / Atom / iTunes / Podcasting 2.0 streaming XML parser using standard SAXParserFactory.
 * Checks both XML namespace URI and prefix so it works identically on Android's Expat SAX and JVM Xerces.
 */
object RssParser {

    private val datePatterns = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "EEE, d MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "dd MMM yyyy HH:mm:ss Z",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd",
    )

    private val timestampLineRegex = Regex("""(?m)^\s*(?:\[|\()?(?:(\d{1,2}):)?(\d{1,2}):(\d{2})(?:\]|\))?\s*[-–—:•|]?\s+(.+?)\s*$""")
    private val htmlAnchorRegex = Regex("""(?is)<a\s+[^>]*href\s*=\s*["'](https?://[^"']+)["'][^>]*>(.*?)</a>""")
    private val htmlListItemRegex = Regex("""(?i)<li\b[^>]*>""")
    private val htmlBreakRegex = Regex("""(?i)<(?:br\s*/?|/p|/div|/li|/h[1-6])>""")
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val multiBlankRegex = Regex("""\n{3,}""")
    private val numericEntityRegex = Regex("""&#(x?[0-9a-fA-F]+);""")

    private val bareAmpRegex = Regex("""&(?!(?:amp|lt|gt|quot|apos|#\d+|#x[0-9a-fA-F]+);)""")

    fun sanitizeXml(xml: String): String =
        bareAmpRegex.replace(xml.trimStart('\uFEFF'), "&amp;")

    fun parse(feedUrl: String, xml: String): ParsedFeed {
        var showTitle = ""
        var showAuthor = ""
        var showDescription = ""
        var showArtwork = ""
        var showLink = ""

        val episodes = mutableListOf<Episode>()

        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = true
        }
        val saxParser = factory.newSAXParser()

        val handler = object : DefaultHandler() {
            var inItem = false
            var inChannelImage = false
            val textBuf = StringBuilder()

            var epGuid = ""
            var epTitle = ""
            var epSummary = ""
            var epContentEncoded = ""
            var epAudioUrl = ""
            var epLink = ""
            var epArtwork = ""
            var epPubDate = 0L
            var epDuration = 0.0
            var epFileSize = 0L
            var epChaptersUrl: String? = null
            var epTranscriptUrl: String? = null
            var epChapters = mutableListOf<Chapter>()

            private fun attr(attrs: Attributes, name: String): String? {
                for (i in 0 until attrs.length) {
                    if (attrs.getLocalName(i).equals(name, ignoreCase = true) ||
                        attrs.getQName(i).equals(name, ignoreCase = true)
                    ) {
                        return attrs.getValue(i)
                    }
                }
                return null
            }

            private fun resolveNs(uri: String?, localName: String?, qName: String?): Triple<String, String, String> {
                val ns = uri.orEmpty().lowercase(Locale.US)
                val q = (qName ?: localName ?: "").lowercase(Locale.US)
                val local = (localName?.takeIf { it.isNotBlank() } ?: q.substringAfter(':')).lowercase(Locale.US)
                val prefix = if (':' in q) q.substringBefore(':') else ""
                return Triple(ns, prefix, local)
            }

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                textBuf.setLength(0)
                val (ns, prefix, local) = resolveNs(uri, localName, qName)
                val isItunes = prefix == "itunes" || ns.contains("itunes")
                val isPodcast = prefix == "podcast" || ns.contains("podcastindex")
                val isMedia = prefix == "media" || ns.contains("search.yahoo.com/mrss")

                when {
                    local == "item" || local == "entry" -> {
                        inItem = true
                        epGuid = ""
                        epTitle = ""
                        epSummary = ""
                        epContentEncoded = ""
                        epAudioUrl = ""
                        epLink = ""
                        epArtwork = ""
                        epPubDate = 0L
                        epDuration = 0.0
                        epFileSize = 0L
                        epChaptersUrl = null
                        epTranscriptUrl = null
                        epChapters = mutableListOf()
                    }
                    !inItem && local == "image" -> {
                        val href = attr(attributes, "href")?.trim()
                        if (!href.isNullOrBlank()) {
                            // <itunes:image href="..."> or <googleplay:image href="...">
                            if (showArtwork.isBlank() || isItunes) showArtwork = href
                        } else if (!isItunes) {
                            inChannelImage = true
                        }
                    }
                    !inItem && (local == "thumbnail" && isMedia) -> {
                        val url = attr(attributes, "url")?.trim()
                        if (!url.isNullOrBlank() && showArtwork.isBlank()) showArtwork = url
                    }
                    !inItem && local == "link" && showLink.isBlank() -> {
                        val href = attr(attributes, "href")?.trim()
                        if (!href.isNullOrBlank()) showLink = href
                    }
                    inItem && local == "enclosure" -> {
                        val url = attr(attributes, "url")?.trim().orEmpty()
                        val type = attr(attributes, "type")?.lowercase(Locale.US).orEmpty()
                        val len = attr(attributes, "length")?.toLongOrNull() ?: 0L
                        if (url.isNotBlank() && (epAudioUrl.isBlank() || type.startsWith("audio"))) {
                            epAudioUrl = url
                            if (len > 0L) epFileSize = len
                        }
                    }
                    inItem && local == "link" -> {
                        val rel = attr(attributes, "rel")?.lowercase(Locale.US).orEmpty()
                        val href = attr(attributes, "href")?.trim().orEmpty()
                        if (rel == "enclosure" && href.isNotBlank() && epAudioUrl.isBlank()) {
                            epAudioUrl = href
                            epFileSize = attr(attributes, "length")?.toLongOrNull() ?: 0L
                        } else if ((rel.isBlank() || rel == "alternate") && href.isNotBlank() && epLink.isBlank()) {
                            epLink = href
                        }
                    }
                    inItem && local == "image" -> {
                        val href = attr(attributes, "href")?.trim()
                        if (!href.isNullOrBlank() && (epArtwork.isBlank() || isItunes)) epArtwork = href
                    }
                    inItem && local == "thumbnail" && isMedia -> {
                        val url = attr(attributes, "url")?.trim()
                        if (!url.isNullOrBlank() && epArtwork.isBlank()) epArtwork = url
                    }
                    inItem && local == "chapters" && isPodcast -> {
                        val url = attr(attributes, "url")?.trim()
                        if (!url.isNullOrBlank()) epChaptersUrl = url
                    }
                    inItem && local == "transcript" && isPodcast -> {
                        val url = attr(attributes, "url")?.trim()
                        if (!url.isNullOrBlank() && epTranscriptUrl == null) epTranscriptUrl = url
                    }
                    inItem && local == "chapter" -> {
                        val start = attr(attributes, "start")
                        val title = attr(attributes, "title")?.trim().orEmpty()
                        val img = attr(attributes, "image")?.trim()
                        val href = attr(attributes, "href")?.trim()
                        if (!start.isNullOrBlank() && title.isNotBlank()) {
                            epChapters.add(
                                Chapter(
                                    startSec = parseDuration(start),
                                    title = title,
                                    imageUrl = img?.takeIf { it.isNotBlank() },
                                    url = href?.takeIf { it.isNotBlank() },
                                )
                            )
                        }
                    }
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                textBuf.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val (ns, prefix, local) = resolveNs(uri, localName, qName)
                val isItunes = prefix == "itunes" || ns.contains("itunes")
                val isContent = prefix == "content" || ns.contains("purl.org/rss/1.0/modules/content")
                val text = textBuf.toString().trim()
                textBuf.setLength(0)

                if (!inItem) {
                    when {
                        local == "image" && !isItunes -> inChannelImage = false
                        local == "title" && !inChannelImage && showTitle.isBlank() -> showTitle = text
                        (local == "author" || local == "creator") && showAuthor.isBlank() -> showAuthor = text
                        (local == "description" || local == "summary" || local == "subtitle") && showDescription.isBlank() ->
                            showDescription = cleanHtml(text)
                        local == "link" && showLink.isBlank() && text.isNotBlank() -> showLink = text
                        local == "url" && inChannelImage && showArtwork.isBlank() -> showArtwork = text
                    }
                    return
                }

                when {
                    local == "item" || local == "entry" -> {
                        inItem = false
                        if (epAudioUrl.isNotBlank() && epTitle.isNotBlank()) {
                            val rawNotes = if (epContentEncoded.length > epSummary.length) epContentEncoded else epSummary
                            val cleanNotes = cleanHtml(rawNotes)
                            val finalChapters = if (epChapters.isNotEmpty()) {
                                epChapters.sortedBy { it.startSec }
                            } else {
                                extractChaptersFromNotes(cleanNotes)
                            }
                            episodes.add(
                                Episode(
                                    showId = 0L,
                                    showTitle = showTitle,
                                    showArtworkUrl = showArtwork,
                                    guid = epGuid.ifBlank { epAudioUrl },
                                    title = decodeEntities(epTitle),
                                    summary = cleanNotes,
                                    audioUrl = epAudioUrl,
                                    episodeUrl = epLink,
                                    artworkUrl = epArtwork,
                                    publishedAt = epPubDate,
                                    durationSec = epDuration,
                                    fileSizeBytes = epFileSize,
                                    chapters = finalChapters,
                                    chaptersUrl = epChaptersUrl,
                                    transcriptUrl = epTranscriptUrl,
                                )
                            )
                        }
                    }
                    local == "title" && epTitle.isBlank() -> epTitle = text
                    (local == "guid" || local == "id") && text.isNotBlank() -> epGuid = text
                    local == "link" && epLink.isBlank() && text.startsWith("http", ignoreCase = true) -> epLink = text
                    local == "encoded" && isContent -> epContentEncoded = text
                    local == "description" || local == "summary" -> {
                        if (text.length > epSummary.length) epSummary = text
                    }
                    (local == "pubdate" || local == "published" || local == "updated") && epPubDate == 0L ->
                        epPubDate = parseDate(text)
                    local == "duration" -> epDuration = parseDuration(text)
                }
            }
        }

        saxParser.parse(InputSource(StringReader(sanitizeXml(xml))), handler)

        val show = PodcastShow(
            feedUrl = feedUrl.trim(),
            title = decodeEntities(showTitle).ifBlank { feedUrl },
            author = decodeEntities(showAuthor),
            description = showDescription,
            artworkUrl = showArtwork,
            websiteUrl = showLink,
            lastRefreshedAt = System.currentTimeMillis(),
        )
        return ParsedFeed(show = show, episodes = episodes)
    }

    fun parseDuration(raw: String): Double {
        val clean = raw.trim().substringBefore('.')
        if (clean.isBlank()) return 0.0
        clean.toDoubleOrNull()?.let { return it.coerceAtLeast(0.0) }
        val parts = clean.split(":").mapNotNull { it.trim().toDoubleOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600.0 + parts[1] * 60.0 + parts[2]
            2 -> parts[0] * 60.0 + parts[1]
            1 -> parts[0]
            else -> 0.0
        }.coerceAtLeast(0.0)
    }

    fun parseDate(raw: String): Long {
        val clean = raw.trim()
        if (clean.isBlank()) return 0L
        for (pattern in datePatterns) {
            val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = true
            }
            val parsed = runCatching { fmt.parse(clean)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }

    fun cleanHtml(raw: String): String {
        if (raw.isBlank()) return ""
        val withLinks = htmlAnchorRegex.replace(raw) { m ->
            val url = m.groupValues[1].trim()
            val inner = htmlTagRegex.replace(m.groupValues[2], "").trim()
            when {
                inner.isBlank() || inner.equals(url, ignoreCase = true) -> url
                else -> "[$inner]($url)"
            }
        }
        val withBullets = htmlListItemRegex.replace(withLinks, "\n• ")
        val withBreaks = htmlBreakRegex.replace(withBullets, "\n")
        val stripped = htmlTagRegex.replace(withBreaks, "")
        val decoded = decodeEntities(stripped)
        return multiBlankRegex.replace(
            decoded.lines().joinToString("\n") { it.trim() },
            "\n\n",
        ).trim()
    }

    fun decodeEntities(input: String): String {
        val named = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&#8217;", "’")
            .replace("&#8216;", "‘")
            .replace("&#8220;", "“")
            .replace("&#8221;", "”")
            .replace("&#8211;", "–")
            .replace("&#8212;", "—")
        return numericEntityRegex.replace(named) { m ->
            val raw = m.groupValues[1]
            val code = if (raw.startsWith("x", ignoreCase = true)) {
                raw.substring(1).toIntOrNull(16)
            } else {
                raw.toIntOrNull(10)
            }
            if (code != null && code in 32..0x10FFFF) {
                runCatching { String(Character.toChars(code)) }.getOrDefault(m.value)
            } else {
                m.value
            }
        }
    }

    fun extractChaptersFromNotes(notes: String): List<Chapter> {
        if (notes.isBlank()) return emptyList()
        val found = mutableListOf<Chapter>()
        timestampLineRegex.findAll(notes).forEach { m ->
            val h = m.groupValues[1].toIntOrNull() ?: 0
            val min = m.groupValues[2].toIntOrNull() ?: return@forEach
            val sec = m.groupValues[3].toIntOrNull() ?: return@forEach
            val title = m.groupValues[4].trim()
            if (title.length in 2..140 && min < 60 && sec < 60) {
                val startSec = h * 3600.0 + min * 60.0 + sec
                found.add(Chapter(startSec = startSec, title = title))
            }
        }
        return if (found.size >= 2) found.distinctBy { it.startSec }.sortedBy { it.startSec } else emptyList()
    }

    fun parsePodcastChaptersJson(jsonStr: String): List<Chapter> {
        return runCatching {
            val root = JSONObject(jsonStr)
            val arr = root.optJSONArray("chapters") ?: return emptyList()
            val out = mutableListOf<Chapter>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val start = obj.optDouble("startTime", -1.0)
                val title = obj.optString("title", "").trim()
                if (start >= 0.0 && title.isNotBlank()) {
                    out.add(
                        Chapter(
                            startSec = start,
                            title = title,
                            imageUrl = obj.optString("img", "").takeIf { it.isNotBlank() },
                            url = obj.optString("url", "").takeIf { it.isNotBlank() },
                        )
                    )
                }
            }
            out.sortedBy { it.startSec }
        }.getOrDefault(emptyList())
    }

    fun serializeChapters(chapters: List<Chapter>): String {
        if (chapters.isEmpty()) return ""
        val arr = JSONArray()
        chapters.forEach { ch ->
            arr.put(
                JSONObject().apply {
                    put("s", ch.startSec)
                    put("t", ch.title)
                    if (!ch.imageUrl.isNullOrBlank()) put("i", ch.imageUrl)
                    if (!ch.url.isNullOrBlank()) put("u", ch.url)
                }
            )
        }
        return arr.toString()
    }

    fun deserializeChapters(jsonStr: String?): List<Chapter> {
        if (jsonStr.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(jsonStr)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        Chapter(
                            startSec = o.optDouble("s", 0.0),
                            title = o.optString("t", ""),
                            imageUrl = o.optString("i", "").takeIf { it.isNotBlank() },
                            url = o.optString("u", "").takeIf { it.isNotBlank() },
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
