package com.koanoto.app.data

import com.koanoto.app.model.Chapter
import com.koanoto.app.model.DirectoryPodcast
import com.koanoto.app.model.FeedIdentity
import com.koanoto.app.model.FuzzySearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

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
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 16) Koanoto/0.9"
    }

    private val searchCache = ConcurrentHashMap<String, List<DirectoryPodcast>>()

    suspend fun searchItunes(
        query: String,
        spellSuggestion: String? = null,
    ): List<DirectoryPodcast> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val cacheKey = trimmed.lowercase()
        searchCache[cacheKey]?.let { return@withContext it }

        val primary = queryItunesSingle(trimmed)

        // If exact Apple iTunes query returned plenty of results, return fast!
        if (primary.size >= 4) {
            if (searchCache.size > 40) searchCache.clear()
            searchCache[cacheKey] = primary
            return@withContext primary
        }

        // Typo recovery: run on-device spell suggestion, relaxed prefix/word queries, and free keyless fyyd fallback in parallel
        val fallbackQueries = buildList {
            val sug = spellSuggestion?.trim().orEmpty()
            if (sug.length >= 3 && !sug.equals(trimmed, ignoreCase = true)) add(sug)
            addAll(FuzzySearch.generateRelaxedQueries(trimmed))
        }.distinct().take(3)

        val extraLists = coroutineScope {
            val itunesTasks = fallbackQueries.map { q ->
                async { runCatching { queryItunesSingle(q) }.getOrDefault(emptyList()) }
            }
            val fyydTask = async { runCatching { queryFyyd(trimmed) }.getOrDefault(emptyList()) }
            val fyydSugTask = spellSuggestion?.trim()?.takeIf { it.length >= 3 && !it.equals(trimmed, ignoreCase = true) }?.let { sug ->
                async { runCatching { queryFyyd(sug) }.getOrDefault(emptyList()) }
            }
            (itunesTasks + listOfNotNull(fyydTask, fyydSugTask)).awaitAll()
        }

        val rankQuery = spellSuggestion?.takeIf { it.isNotBlank() } ?: trimmed
        val merged = mergeAndRankResults(
            originalQuery = trimmed,
            spellSuggestion = rankQuery,
            primary = primary,
            extras = extraLists.flatten(),
        )
        if (searchCache.size > 40) searchCache.clear()
        searchCache[cacheKey] = merged
        merged
    }

    private suspend fun queryItunesSingle(term: String): List<DirectoryPodcast> {
        val encoded = URLEncoder.encode(term, "UTF-8")
        val url = "https://itunes.apple.com/search?media=podcast&entity=podcast&limit=25&term=$encoded"
        val body = executeCancellableGet(url)
        return parseItunesResults(body)
    }

    private suspend fun queryFyyd(term: String): List<DirectoryPodcast> {
        val encoded = URLEncoder.encode(term, "UTF-8")
        val url = "https://api.fyyd.de/0.2/search/podcast?title=$encoded&count=15"
        val body = executeCancellableGet(url)
        return parseFyydResults(body)
    }

    private suspend fun executeCancellableGet(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        val call = http.newCall(req)
        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        if (!resp.isSuccessful) {
                            if (cont.isActive) cont.resumeWithException(IllegalStateException("Search HTTP ${resp.code}"))
                            return
                        }
                        val text = resp.body?.string().orEmpty()
                        if (cont.isActive) cont.resume(text)
                    }
                }
            })
        }
    }

    internal fun mergeAndRankResults(
        originalQuery: String,
        spellSuggestion: String,
        primary: List<DirectoryPodcast>,
        extras: List<DirectoryPodcast>,
    ): List<DirectoryPodcast> {
        val seen = HashSet<String>()
        val scored = mutableListOf<Pair<DirectoryPodcast, Double>>()

        fun addCandidate(item: DirectoryPodcast, boost: Double) {
            val key = FeedIdentity.normalizeUrl(item.feedUrl).ifBlank { item.feedUrl.lowercase() }
            if (!seen.add(key)) return
            val sOrig = FuzzySearch.scoreMatch(originalQuery, item.title, item.author, item.genre)
            val sSug = if (!spellSuggestion.equals(originalQuery, ignoreCase = true)) {
                FuzzySearch.scoreMatch(spellSuggestion, item.title, item.author, item.genre) * 0.96
            } else 0.0
            val score = maxOf(sOrig, sSug) + boost
            // Filter out completely unrelated relaxed-query noise unless it came from primary exact iTunes results
            if (boost > 0.0 || score >= 0.42) {
                scored.add(item to score)
            }
        }

        primary.forEach { addCandidate(it, boost = 0.25) }
        extras.forEach { addCandidate(it, boost = 0.0) }
        return scored.sortedByDescending { it.second }.map { it.first }.take(25)
    }

    internal fun parseFyydResults(body: String): List<DirectoryPodcast> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("data") ?: return emptyList()
        val seenFeeds = HashSet<String>(arr.length())
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val feed = obj.optString("xmlURL", "").trim()
                if (feed.isBlank()) continue
                val normKey = FeedIdentity.normalizeUrl(feed).ifBlank { feed.lowercase() }
                if (!seenFeeds.add(normKey)) continue
                add(
                    DirectoryPodcast(
                        title = obj.optString("title", ""),
                        author = obj.optString("author", ""),
                        feedUrl = feed,
                        artworkUrl = obj.optString("imgURL", obj.optString("thumbImageURL", "")),
                        genre = "",
                        episodeCount = obj.optInt("episode_count", 0),
                    )
                )
            }
        }
    }

    internal fun parseItunesResults(body: String): List<DirectoryPodcast> {
        val root = JSONObject(body)
        val arr = root.optJSONArray("results") ?: return emptyList()
        val seenFeeds = HashSet<String>(arr.length())
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val feed = obj.optString("feedUrl", "").trim()
                if (feed.isBlank()) continue
                val normKey = FeedIdentity.normalizeUrl(feed).ifBlank { feed.lowercase() }
                if (!seenFeeds.add(normKey)) continue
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
