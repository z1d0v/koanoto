package com.koanoto.app.data

import com.koanoto.app.model.DirectoryPodcast
import com.koanoto.app.model.FuzzySearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URI
import java.text.Normalizer

data class ResolvedFeed(
    val feedUrl: String,
    val fallbackArtworkUrl: String = "",
    val titleHint: String = "",
    val authorHint: String = "",
    val prefetched: FeedFetchResult.Success? = null,
)

/**
 * Resolves RSS/Atom URLs, Apple Podcasts links, Spotify show links, and podcast websites
 * into a public RSS feed URL using only free, keyless, public endpoints.
 */
object FeedLinkResolver {

    private val appleIdRegex = Regex(
        """https?://(?:podcasts|itunes)\.apple\.com/[^\s]*?/id(\d+)""",
        RegexOption.IGNORE_CASE,
    )
    private val spotifyShowRegex = Regex(
        """(?:https?://(?:open\.)?spotify\.com/(?:intl-[a-z-]+/)?show/|spotify:show:)([A-Za-z0-9]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val spotifyEpisodeRegex = Regex(
        """(?:https?://(?:open\.)?spotify\.com/(?:intl-[a-z-]+/)?episode/|spotify:episode:)([A-Za-z0-9]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val linkTagRegex = Regex("""<link\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val attrRegex = Regex(
        """([a-zA-Z0-9:_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
    )
    private val ogTitleRegex = Regex(
        """<meta\b[^>]*?(?:property|name)\s*=\s*["']og:title["'][^>]*?content\s*=\s*["']([^"']+)["']|<meta\b[^>]*?content\s*=\s*["']([^"']+)["'][^>]*?(?:property|name)\s*=\s*["']og:title["']""",
        RegexOption.IGNORE_CASE,
    )
    private val htmlTitleRegex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val spotifyTitleSuffixRegex = Regex(
        """\s*(?:\||-|–|—)\s*(?:Podcast on Spotify|Spotify)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    fun looksLikePodcastLink(raw: String): Boolean {
        val s = raw.trim()
        if (s.isBlank() || s.any { it.isWhitespace() }) return false
        val lower = s.lowercase()
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("feed://") ||
            lower.startsWith("spotify:show:") ||
            lower.startsWith("spotify:episode:") ||
            lower.startsWith("open.spotify.com/") ||
            lower.startsWith("spotify.com/") ||
            lower.startsWith("podcasts.apple.com/") ||
            lower.startsWith("itunes.apple.com/")
    }

    fun normalizeInputUrl(raw: String): String {
        val s = raw.trim()
        if (s.isBlank()) return ""
        val lower = s.lowercase()
        return when {
            lower.startsWith("spotify:show:") -> {
                val id = s.substringAfter("spotify:show:").substringBefore('?').trim()
                "https://open.spotify.com/show/$id"
            }
            lower.startsWith("spotify:episode:") -> {
                val id = s.substringAfter("spotify:episode:").substringBefore('?').trim()
                "https://open.spotify.com/episode/$id"
            }
            lower.startsWith("feed://") -> "https://" + s.removePrefix("feed://").removePrefix("FEED://")
            lower.startsWith("http://") || lower.startsWith("https://") -> s
            else -> "https://$s"
        }
    }

    fun extractApplePodcastId(input: String): String? =
        appleIdRegex.find(normalizeInputUrl(input))?.groupValues?.getOrNull(1)

    fun extractSpotifyShowId(input: String): String? =
        spotifyShowRegex.find(input.trim())?.groupValues?.getOrNull(1)

    fun isSpotifyEpisodeLink(input: String): Boolean =
        spotifyEpisodeRegex.containsMatchIn(input.trim())

    fun cleanSpotifyTitle(raw: String): String {
        val unescaped = RssParser.cleanHtml(raw).trim()
        return unescaped.replace(spotifyTitleSuffixRegex, "").trim()
    }

    fun looksLikeXmlFeed(body: String): Boolean {
        val head = body.take(2048).trimStart().lowercase()
        if (head.startsWith("<!doctype html") || head.startsWith("<html")) return false
        return head.startsWith("<?xml") ||
            head.startsWith("<rss") ||
            head.startsWith("<feed") ||
            head.contains("<rss") ||
            head.contains("<channel>") ||
            head.contains("xmlns=\"http://www.w3.org/2005/atom\"")
    }

    fun discoverFeedLinksFromHtml(html: String, baseUrl: String): List<String> {
        val found = LinkedHashSet<String>()
        for (match in linkTagRegex.findAll(html)) {
            val tag = match.value
            val attrs = HashMap<String, String>()
            for (attr in attrRegex.findAll(tag)) {
                val name = attr.groupValues[1].lowercase()
                val value = attr.groupValues[2].ifEmpty { attr.groupValues[3] }.ifEmpty { attr.groupValues[4] }
                attrs[name] = value.trim()
            }
            val rel = attrs["rel"].orEmpty().lowercase()
            val type = attrs["type"].orEmpty().lowercase()
            val href = attrs["href"].orEmpty()
            val isAlternate = rel.split(Regex("\\s+")).any { it == "alternate" }
            val isFeedType = type.contains("rss+xml") || type.contains("atom+xml") || type == "application/xml" || type == "text/xml"
            if (isAlternate && isFeedType && href.isNotBlank()) {
                resolveUrl(baseUrl, href)?.let { found.add(it) }
            }
        }
        return found.toList()
    }

    fun extractHtmlTitle(html: String): String {
        val og = ogTitleRegex.find(html)?.let { m ->
            m.groupValues[1].ifBlank { m.groupValues[2] }
        }
        if (!og.isNullOrBlank()) return RssParser.cleanHtml(og).trim()
        val rawTitle = htmlTitleRegex.find(html)?.groupValues?.getOrNull(1).orEmpty()
        return RssParser.cleanHtml(rawTitle).trim()
    }

    fun findBestDirectoryMatch(showTitle: String, candidates: List<DirectoryPodcast>): DirectoryPodcast? {
        val targetNorm = normalizeTitle(showTitle)
        if (targetNorm.isBlank() || candidates.isEmpty()) return null
        val targetHead = normalizeTitle(showTitle.substringBefore(':').substringBefore(" - ").substringBefore(" | ").substringBefore(" — "))

        var best: DirectoryPodcast? = null
        var bestScore = 0.0

        for (item in candidates) {
            val candNorm = normalizeTitle(item.title)
            if (candNorm.isBlank()) continue
            val candHead = normalizeTitle(item.title.substringBefore(':').substringBefore(" - ").substringBefore(" | ").substringBefore(" — "))

            val score = when {
                candNorm == targetNorm -> 1.0
                targetHead.length >= 4 && (candHead == targetHead || candNorm == targetHead || targetNorm == candHead) -> 0.94
                else -> {
                    val fuzzy = FuzzySearch.scoreMatch(showTitle, item.title, item.author, "")
                    val targetTokens = targetNorm.split(' ').filter { it.length >= 3 }.toSet()
                    val candTokens = candNorm.split(' ').filter { it.length >= 3 }.toSet()
                    val shared = targetTokens.intersect(candTokens).size
                    if (shared == 0 && targetTokens.isNotEmpty()) 0.0 else fuzzy
                }
            }

            if (score > bestScore) {
                bestScore = score
                best = item
            }
        }
        return if (bestScore >= 0.78) best else null
    }

    suspend fun resolve(
        rawInput: String,
        directory: DirectoryClient,
        authUsername: String = "",
        authPassword: String = "",
    ): ResolvedFeed = withContext(Dispatchers.IO) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) error("Enter a podcast link or RSS URL")

        if (isSpotifyEpisodeLink(trimmed)) {
            error("Paste the Spotify show link (not an episode) to look up its RSS feed")
        }

        // 1. Apple Podcasts URL -> official iTunes lookup API
        extractApplePodcastId(trimmed)?.let { appleId ->
            return@withContext resolveApplePodcastId(appleId, directory)
        }

        // 2. Spotify Show URL -> public oEmbed/page title -> match open RSS feed
        extractSpotifyShowId(trimmed)?.let { spotifyId ->
            return@withContext resolveSpotifyShow(spotifyId, directory)
        }

        // 3. Direct RSS feed OR podcast website HTML auto-discovery
        val normalized = normalizeInputUrl(trimmed)
        val fetched = directory.fetchFeedConditional(
            feedUrl = normalized,
            etag = null,
            lastModified = null,
            authUsername = authUsername,
            authPassword = authPassword,
        ) as FeedFetchResult.Success

        if (looksLikeXmlFeed(fetched.xml)) {
            return@withContext ResolvedFeed(
                feedUrl = fetched.finalUrl ?: normalized,
                prefetched = fetched,
            )
        }

        val pageBaseUrl = fetched.finalUrl ?: normalized
        val discovered = discoverFeedLinksFromHtml(fetched.xml, pageBaseUrl)
        if (discovered.isNotEmpty()) {
            return@withContext ResolvedFeed(feedUrl = discovered.first())
        }

        // Secondary website fallback: embedded Apple Podcasts link on the page
        appleIdRegex.find(fetched.xml)?.groupValues?.getOrNull(1)?.let { embeddedAppleId ->
            return@withContext resolveApplePodcastId(embeddedAppleId, directory)
        }

        error("No public RSS feed found at that link")
    }

    private suspend fun resolveApplePodcastId(
        appleId: String,
        directory: DirectoryClient,
    ): ResolvedFeed {
        val body = directory.executeCancellableGet("https://itunes.apple.com/lookup?id=$appleId&entity=podcast")
        val parsed = directory.parseItunesResults(body).firstOrNull()
            ?: error("This Apple Podcasts show has no public RSS feed")
        return ResolvedFeed(
            feedUrl = parsed.feedUrl,
            fallbackArtworkUrl = parsed.artworkUrl,
            titleHint = parsed.title,
            authorHint = parsed.author,
        )
    }

    private suspend fun resolveSpotifyShow(
        spotifyId: String,
        directory: DirectoryClient,
    ): ResolvedFeed {
        val canonicalUrl = "https://open.spotify.com/show/$spotifyId"
        var title = ""
        var thumb = ""

        runCatching {
            val oembedBody = directory.executeCancellableGet("https://open.spotify.com/oembed?url=$canonicalUrl")
            val json = JSONObject(oembedBody)
            title = cleanSpotifyTitle(json.optString("title", ""))
            thumb = json.optString("thumbnail_url", "").trim()
        }

        if (title.isBlank()) {
            runCatching {
                val html = directory.executeCancellableGet(canonicalUrl)
                title = cleanSpotifyTitle(extractHtmlTitle(html))
            }
        }

        if (title.isBlank()) {
            error("Could not read that Spotify show page")
        }

        val candidates = directory.searchItunes(title)
        val match = findBestDirectoryMatch(title, candidates)
            ?: error("\"$title\" appears to be Spotify-only and has no public RSS feed")

        return ResolvedFeed(
            feedUrl = match.feedUrl,
            fallbackArtworkUrl = match.artworkUrl.ifBlank { thumb },
            titleHint = match.title,
            authorHint = match.author,
        )
    }

    private fun resolveUrl(baseUrl: String, href: String): String? = runCatching {
        val resolved = URI(baseUrl).resolve(href.trim()).toString()
        if (resolved.startsWith("http://", ignoreCase = true) || resolved.startsWith("https://", ignoreCase = true)) {
            resolved
        } else null
    }.getOrNull()

    private fun normalizeTitle(raw: String): String {
        val nfd = Normalizer.normalize(raw.lowercase().trim(), Normalizer.Form.NFD)
        return nfd
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
    }
}
