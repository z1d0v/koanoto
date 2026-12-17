package com.koanoto.app.data

import com.koanoto.app.model.Chapter
import com.koanoto.app.model.DirectoryPodcast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

sealed class FeedFetchResult {
    data object NotModified : FeedFetchResult()
    data class Success(
        val xml: String,
        val etag: String?,
        val lastModified: String?,
        val finalUrl: String?,
    ) : FeedFetchResult()
}

class DirectoryClient(
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {
    companion object {
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 15) Koanoto/0.8"

        // Well-known Apple Podcast collection IDs for live artwork + feed lookup
        private const val CURATED_ITUNES_IDS = "394775318,1167126127,788236947,1441923632,1050462261,1537788786,1548604447,917918570"

        val FALLBACK_STARTERS = listOf(
            DirectoryPodcast(
                title = "99% Invisible",
                author = "Roman Mars",
                feedUrl = "https://feeds.simplecast.com/BqbsxVfO",
                artworkUrl = "",
                genre = "Design",
            ),
            DirectoryPodcast(
                title = "Twenty Thousand Hertz",
                author = "Defacto Sound",
                feedUrl = "https://feeds.megaphone.fm/20k",
                artworkUrl = "",
                genre = "Sound & Audio",
            ),
            DirectoryPodcast(
                title = "Song Exploder",
                author = "Hrishikesh Hirway",
                feedUrl = "https://feeds.megaphone.fm/songexploder",
                artworkUrl = "",
                genre = "Music",
            ),
            DirectoryPodcast(
                title = "Darknet Diaries",
                author = "Jack Rhysider",
                feedUrl = "https://feeds.megaphone.fm/darknetdiaries",
                artworkUrl = "",
                genre = "Technology",
            ),
            DirectoryPodcast(
                title = "Acquired",
                author = "Ben Gilbert & David Rosenthal",
                feedUrl = "https://feeds.transistor.fm/acquired",
                artworkUrl = "",
                genre = "Business",
            ),
            DirectoryPodcast(
                title = "The Rest Is History",
                author = "Goalhanger",
                feedUrl = "https://feeds.megaphone.fm/GLT4787413333",
                artworkUrl = "",
                genre = "History",
            ),
        )
    }

    /**
     * Fetches curated podcasts live from Apple's iTunes Lookup API so every starter has fresh,
     * high-res mzstatic.com artwork and current RSS feed URLs.
     */
    suspend fun fetchCuratedPodcasts(): List<DirectoryPodcast> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://itunes.apple.com/lookup?id=$CURATED_ITUNES_IDS&entity=podcast"
            val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext FALLBACK_STARTERS
                val parsed = parseItunesResults(resp.body?.string().orEmpty())
                if (parsed.isNotEmpty()) parsed else FALLBACK_STARTERS
            }
        }.getOrDefault(FALLBACK_STARTERS)
    }

    suspend fun searchItunes(query: String): List<DirectoryPodcast> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = "https://itunes.apple.com/search?media=podcast&entity=podcast&limit=25&term=$encoded"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Search HTTP ${resp.code}")
            parseItunesResults(resp.body?.string().orEmpty())
        }
    }

    private fun parseItunesResults(body: String): List<DirectoryPodcast> {
        val root = JSONObject(body)
        val arr = root.optJSONArray("results") ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val feed = obj.optString("feedUrl", "").trim()
                if (feed.isBlank()) continue
                add(
                    DirectoryPodcast(
                        title = obj.optString("collectionName", obj.optString("trackName", "")),
                        author = obj.optString("artistName", ""),
                        feedUrl = feed,
                        artworkUrl = obj.optString("artworkUrl600", obj.optString("artworkUrl100", "")),
                        genre = obj.optString("primaryGenreName", ""),
                        episodeCount = obj.optInt("trackCount", 0),
                    )
                )
            }
        }
    }

    suspend fun fetchFeedXml(
        feedUrl: String,
        authUsername: String = "",
        authPassword: String = "",
    ): String {
        return when (val res = fetchFeedConditional(feedUrl, null, null, authUsername, authPassword)) {
            is FeedFetchResult.Success -> res.xml
            FeedFetchResult.NotModified -> error("Unexpected 304")
        }
    }

    suspend fun fetchFeedConditional(
        feedUrl: String,
        etag: String?,
        lastModified: String?,
        authUsername: String = "",
        authPassword: String = "",
    ): FeedFetchResult = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(feedUrl.trim())
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, */*")
        if (authUsername.isNotBlank() || authPassword.isNotBlank()) {
            builder.header("Authorization", Credentials.basic(authUsername, authPassword))
        }
        if (!etag.isNullOrBlank()) builder.header("If-None-Match", etag)
        if (!lastModified.isNullOrBlank()) builder.header("If-Modified-Since", lastModified)
        http.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 304) return@withContext FeedFetchResult.NotModified
            if (resp.code == 401 || resp.code == 403) error("Authentication required (HTTP ${resp.code})")
            if (!resp.isSuccessful) error("Feed HTTP ${resp.code}")
            val xml = resp.body?.string() ?: error("Empty feed body")
            val finalUrl = resp.request.url.toString().takeIf { it != feedUrl.trim() && resp.priorResponse?.code in setOf(301, 308) }
            FeedFetchResult.Success(
                xml = xml,
                etag = resp.header("ETag"),
                lastModified = resp.header("Last-Modified"),
                finalUrl = finalUrl,
            )
        }
    }

    suspend fun fetchTranscript(transcriptUrl: String): List<TranscriptCue> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(transcriptUrl).header("User-Agent", USER_AGENT).build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                TranscriptParser.parse(resp.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchChaptersJson(chaptersUrl: String): List<Chapter> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(chaptersUrl)
                .header("User-Agent", USER_AGENT)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                RssParser.parsePodcastChaptersJson(resp.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())
    }
}
