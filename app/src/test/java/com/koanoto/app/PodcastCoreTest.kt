package com.koanoto.app

import com.koanoto.app.data.OpmlCodec
import com.koanoto.app.data.RssParser
import com.koanoto.app.model.PodcastShow
import com.koanoto.app.model.formatClock
import com.koanoto.app.model.formatDurationShort
import com.koanoto.app.model.formatSpeed
import com.koanoto.app.playback.PodcastPlayer
import com.koanoto.app.theme.fitWordsNoEllipsis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastCoreTest {

    @Test
    fun parseRssAndShowNoteChapters() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" xmlns:podcast="https://podcastindex.org/namespace/1.0">
              <channel>
                <title>Acoustic Studies</title>
                <itunes:author>Studio Lab</itunes:author>
                <description>&lt;p&gt;Exploring sound &amp;amp; silence.&lt;/p&gt;</description>
                <itunes:image href="https://example.com/show.jpg" />
                <item>
                  <guid>ep-048</guid>
                  <title>048: The Architecture of Silence</title>
                  <pubDate>Tue, 15 Dec 2026 10:00:00 +0000</pubDate>
                  <itunes:duration>1:02:15</itunes:duration>
                  <enclosure url="https://example.com/ep048.mp3" length="52428800" type="audio/mpeg" />
                  <description><![CDATA[
                    <p>In this episode we inspect concrete rooms.</p>
                    <p>00:00 Introduction<br/>08:30 Brutalist Halls<br/>24:15 Designing for Sound</p>
                  ]]></description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val parsed = RssParser.parse("https://example.com/feed.xml", xml)
        assertEquals("Acoustic Studies", parsed.show.title)
        assertEquals("Studio Lab", parsed.show.author)
        assertEquals("https://example.com/show.jpg", parsed.show.artworkUrl)
        assertEquals(1, parsed.episodes.size)

        val ep = parsed.episodes.first()
        assertEquals("ep-048", ep.guid)
        assertEquals(3735.0, ep.durationSec, 0.01)
        assertEquals(3, ep.chapters.size)
        assertEquals("Introduction", ep.chapters[0].title)
        assertEquals(510.0, ep.chapters[1].startSec, 0.01)
        assertEquals("Designing for Sound", ep.chapters[2].title)
    }

    @Test
    fun parseRssArtworkFallbackWithoutItunesPrefix() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/">
              <channel>
                <title>Plain Feed</title>
                <image>
                  <url>https://example.com/fallback-cover.png</url>
                  <title>Plain Feed</title>
                </image>
                <item>
                  <guid>ep-1</guid>
                  <title>Episode One</title>
                  <media:thumbnail url="https://example.com/ep1.png" />
                  <enclosure url="https://example.com/ep1.mp3" type="audio/mpeg" />
                </item>
              </channel>
            </rss>
        """.trimIndent()
        val parsed = RssParser.parse("https://example.com/plain.xml", xml)
        assertEquals("https://example.com/fallback-cover.png", parsed.show.artworkUrl)
        assertEquals("https://example.com/ep1.png", parsed.episodes.first().artworkUrl)
    }

    @Test
    fun opmlRoundTrip() {
        val shows = listOf(
            PodcastShow(feedUrl = "https://feeds.example.com/a.xml", title = "Show A & Friends", websiteUrl = "https://a.example.com"),
            PodcastShow(feedUrl = "https://feeds.example.com/b.xml", title = "Show B"),
        )
        val xml = OpmlCodec.export(shows)
        val imported = OpmlCodec.parse(xml)
        assertEquals(2, imported.size)
        assertEquals("Show A & Friends", imported[0].title)
        assertEquals("https://feeds.example.com/b.xml", imported[1].feedUrl)
    }

    @Test
    fun smartRewindAndFormatters() {
        assertEquals(0L, PodcastPlayer.computeSmartRewindMs(15_000L))
        assertEquals(2_000L, PodcastPlayer.computeSmartRewindMs(120_000L))
        assertEquals(5_000L, PodcastPlayer.computeSmartRewindMs(900_000L))
        assertEquals(10_000L, PodcastPlayer.computeSmartRewindMs(4_000_000L))

        assertEquals("05:09", formatClock(309.0))
        assertEquals("1:02:15", formatClock(3735.0))
        assertEquals("1h 2m", formatDurationShort(3735.0))
        assertEquals("1×", formatSpeed(1.0f))
        assertEquals("1.25×", formatSpeed(1.25f))
        assertEquals("1.5×", formatSpeed(1.5f))
        assertEquals(1.25f, com.koanoto.app.model.nextSpeedStep(1.0f), 0.001f)
        assertEquals(1.5f, com.koanoto.app.model.nextSpeedStep(1.25f), 0.001f)
        assertEquals(1.0f, com.koanoto.app.model.nextSpeedStep(1.5f), 0.001f)
        assertEquals("The Acoustics of", fitWordsNoEllipsis("The Acoustics of Brutalism", 18))
        assertTrue(RssParser.parseDuration("42:10") == 2530.0)
        assertEquals(com.koanoto.app.model.ThemeMode.LIGHT, com.koanoto.app.model.ThemeMode.fromId("light"))
        assertEquals(com.koanoto.app.model.ThemeMode.DARK, com.koanoto.app.model.ThemeMode.fromId("dark"))
        assertEquals(com.koanoto.app.model.ThemeMode.SYSTEM, com.koanoto.app.model.ThemeMode.fromId("unknown"))
        assertEquals(com.koanoto.app.model.SubsSortOrder.ALPHABETICAL, com.koanoto.app.model.SubsSortOrder.LAST_ADDED.next())
        assertEquals(com.koanoto.app.model.SubsSortOrder.RECENT_ACTIVITY, com.koanoto.app.model.SubsSortOrder.ALPHABETICAL.next())
        assertEquals(com.koanoto.app.model.SubsSortOrder.LAST_ADDED, com.koanoto.app.model.SubsSortOrder.RECENT_ACTIVITY.next())
    }

    @Test
    fun parseTranscriptFormatsAndSanitizeBareAmpersands() {
        val vtt = """
            WEBVTT

            00:00:01.500 --> 00:00:04.250
            <v Host>Welcome to Koanoto &amp; sound.

            00:00:05.000 --> 00:00:09.000
            Today we talk about craft.
        """.trimIndent()
        val cues = com.koanoto.app.data.TranscriptParser.parse(vtt)
        assertEquals(2, cues.size)
        assertEquals(1.5, cues[0].startSec, 0.01)
        assertEquals("Host", cues[0].speaker)
        assertEquals("Welcome to Koanoto & sound.", cues[0].text)

        val jsonTranscript = """{"segments":[{"startTime":12.5,"endTime":18.0,"speaker":"Guest","body":"Distilling noise into signal."}]}"""
        val jsonCues = com.koanoto.app.data.TranscriptParser.parse(jsonTranscript)
        assertEquals(1, jsonCues.size)
        assertEquals("Guest", jsonCues[0].speaker)

        val messyRss = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel><title>Markets & Macro</title>
            <item><guid>m1</guid><title>Rates & Yields</title>
            <enclosure url="https://example.com/a.mp3" type="audio/mpeg" /></item>
            </channel></rss>
        """.trimIndent()
        val parsed = RssParser.parse("https://example.com/m.xml", messyRss)
        assertEquals("Markets & Macro", parsed.show.title)
        assertEquals("Rates & Yields", parsed.episodes.first().title)
    }

    @Test
    fun parseBackupJsonStructure() {
        val sample = """
            {
              "app": "Koanoto",
              "formatVersion": 1,
              "shows": [
                {
                  "feedUrl": "https://example.com/feed.xml",
                  "artworkUrl": "https://example.com/art.jpg",
                  "speedOverride": 1.25,
                  "skipIntroSec": 15,
                  "skipOutroSec": 30,
                  "autoQueueMode": 0,
                  "progress": [{"guid": "ep1", "pos": 120.0, "dur": 600.0, "state": 1}]
                }
              ],
              "saved": [{"feedUrl": "https://example.com/feed.xml", "guid": "ep1"}]
            }
        """.trimIndent()
        val parsed = com.koanoto.app.data.BackupCodec.parseJson(sample)
        assertEquals(1, parsed.shows.size)
        assertEquals(1.25f, parsed.shows[0].speedOverride)
        assertEquals(1, parsed.shows[0].progress.size)
        assertEquals(1, parsed.saved.size)
    }

    @Test
    fun feedIdentityMatchesRedirectsAndVariants() {
        assertEquals(
            com.koanoto.app.model.FeedIdentity.normalizeUrl("http://www.Example.com/feed/"),
            com.koanoto.app.model.FeedIdentity.normalizeUrl("https://example.com/feed"),
        )
        assertTrue(
            com.koanoto.app.model.FeedIdentity.sameShow(
                "https://feeds.transistor.fm/acquired", "Acquired", "Ben Gilbert & David Rosenthal",
                "https://feeds.megaphone.fm/acquired-redirected", "Acquired", "Ben Gilbert & David Rosenthal",
            )
        )
        assertTrue(
            com.koanoto.app.model.FeedIdentity.sameShow(
                "https://old.example/rss", "The Rest Is History", "Goalhanger",
                "https://feeds.megaphone.fm/GLT4787413333", "The Rest Is History", "Goalhanger Podcasts",
            )
        )
        assertFalse(
            com.koanoto.app.model.FeedIdentity.sameShow(
                "https://a.example/rss", "The Daily", "The New York Times",
                "https://b.example/rss", "The Daily", "Someone Completely Different",
            )
        )
    }

    @Test
    fun richShowNotesPreservesLinksAndTimestamps() {
        val html = """
            <p>Check out <a href="https://example.com/book">The Book</a> and https://koanoto.app/guide.</p>
            <ul><li>01:15 Intro</li><li>1:02:30 Deep dive &#8212; notes</li></ul>
        """.trimIndent()
        val cleaned = RssParser.cleanHtml(html)
        assertTrue(cleaned.contains("[The Book](https://example.com/book)"))
        assertTrue(cleaned.contains("• 01:15 Intro"))
        assertTrue(cleaned.contains("— notes"))

        val spans = com.koanoto.app.model.RichNoteParser.tokenize(cleaned)
        val links = spans.filterIsInstance<com.koanoto.app.model.RichNoteSpan.Link>()
        val timestamps = spans.filterIsInstance<com.koanoto.app.model.RichNoteSpan.Timestamp>()
        assertEquals(2, links.size)
        assertEquals("The Book", links[0].label)
        assertEquals("https://example.com/book", links[0].url)
        assertEquals("https://koanoto.app/guide", links[1].url)
        assertEquals(2, timestamps.size)
        assertEquals(75.0, timestamps[0].seconds, 0.01)
        assertEquals(3750.0, timestamps[1].seconds, 0.01)
        assertEquals("Read The Book now", com.koanoto.app.model.RichNoteParser.stripMarkdownLinks("Read [The Book](https://example.com/book) now"))
    }

    @Test
    fun savedSortOrderCyclesBetweenLastSavedAndPublished() {
        assertEquals(com.koanoto.app.model.SavedSortOrder.PUBLISHED, com.koanoto.app.model.SavedSortOrder.LAST_SAVED.next())
        assertEquals(com.koanoto.app.model.SavedSortOrder.LAST_SAVED, com.koanoto.app.model.SavedSortOrder.PUBLISHED.next())
    }

    @Test
    fun localAudioTitleCleaningAndExtensions() {
        assertEquals(
            "Chapter 01 The Beginning",
            com.koanoto.app.data.LocalAudioImporter.cleanFileTitle("Chapter_01_The_Beginning.m4b"),
        )
        assertEquals(
            "Lecture 4",
            com.koanoto.app.data.LocalAudioImporter.cleanFileTitle("content://downloads/Lecture_4.mp3"),
        )
        assertEquals(
            "Local audio",
            com.koanoto.app.data.LocalAudioImporter.cleanFileTitle("   "),
        )
        assertTrue(com.koanoto.app.data.LocalAudioImporter.isAudioFilename("talk.opus"))
        assertTrue(com.koanoto.app.data.LocalAudioImporter.isAudioFilename("book.M4B"))
        assertFalse(com.koanoto.app.data.LocalAudioImporter.isAudioFilename("subs.opml"))
        assertEquals("Today", com.koanoto.app.model.formatRelativeDate(System.currentTimeMillis()))
    }

    @Test
    fun itunesResultsDeduplicateIdenticalFeedUrls() {
        val json = """
            {
              "resultCount": 3,
              "results": [
                {"collectionName": "Suzuki Talk", "artistName": "Rider A", "feedUrl": "https://example.com/suzuki.xml"},
                {"collectionName": "Suzuki Talk (Mirror)", "artistName": "Rider A", "feedUrl": "http://www.example.com/suzuki.xml/"},
                {"collectionName": "Kawasaki Pod", "artistName": "Rider B", "feedUrl": "https://example.com/kawasaki.xml"}
              ]
            }
        """.trimIndent()
        val parsed = com.koanoto.app.data.DirectoryClient().parseItunesResults(json)
        assertEquals(2, parsed.size)
        assertEquals("Suzuki Talk", parsed[0].title)
        assertEquals("Kawasaki Pod", parsed[1].title)
    }

    @Test
    fun fuzzySearchHandlesTyposAndRelaxedQueries() {
        assertEquals(1, com.koanoto.app.model.FuzzySearch.editDistance("kawaski", "kawasaki"))
        assertEquals(1, com.koanoto.app.model.FuzzySearch.editDistance("acqired", "acquired"))
        assertTrue(com.koanoto.app.model.FuzzySearch.matchesEpisode("silnce", "048: The Architecture of Silence", ""))
        assertTrue(com.koanoto.app.model.FuzzySearch.matchesEpisode("darnet diaries", "Darknet Diaries", "Cybersecurity stories"))
        assertFalse(com.koanoto.app.model.FuzzySearch.matchesEpisode("gardening", "Darknet Diaries", "Cybersecurity stories"))

        val relaxed = com.koanoto.app.model.FuzzySearch.generateRelaxedQueries("kawaski")
        assertTrue(relaxed.contains("kawa"))

        val client = com.koanoto.app.data.DirectoryClient()
        val fyydJson = """{"data":[{"title":"Kawasaki Garage","author":"Moto","xmlURL":"https://example.com/kw.xml","imgURL":"https://example.com/kw.jpg","episode_count":42}]}"""
        val fyyd = client.parseFyydResults(fyydJson)
        assertEquals(1, fyyd.size)
        assertEquals("Kawasaki Garage", fyyd[0].title)

        val ranked = client.mergeAndRankResults(
            originalQuery = "kawaski",
            spellSuggestion = "kawasaki",
            primary = emptyList(),
            extras = listOf(
                com.koanoto.app.model.DirectoryPodcast("Unrelated Cooking", "Chef", "https://example.com/cook.xml", ""),
                fyyd[0],
            ),
        )
        assertEquals(1, ranked.size)
        assertEquals("Kawasaki Garage", ranked[0].title)
    }

    @Test
    fun coverMatchedBackgroundMeetsContrastAndSkipsGrey() {
        assertEquals(null, com.koanoto.app.theme.CoverSpotlight.computeCoverBackground(0.5, 0.5, 0.5))
        val samples = listOf(
            Triple(0.95, 0.85, 0.15), // vivid yellow
            Triple(0.10, 0.25, 0.80), // deep blue
            Triple(0.85, 0.20, 0.15), // crimson
            Triple(0.05, 0.65, 0.55), // teal
        )
        for ((r, g, b) in samples) {
            val pair = com.koanoto.app.theme.CoverSpotlight.computeCoverBackground(r, g, b)!!
            assertTrue(
                com.koanoto.app.theme.CoverSpotlight.contrastRatio(com.koanoto.app.theme.DarkPodPalette.ivory, pair.dark) >= 7.0,
            )
            assertTrue(
                com.koanoto.app.theme.CoverSpotlight.contrastRatio(com.koanoto.app.theme.LightPodPalette.ivory, pair.light) >= 7.0,
            )
        }
    }

    @Test
    fun phaseLockedClockTicksSteadilyAtAllSpeeds() {
        for ((speed, expectedWallMs) in listOf(1.0f to 1000L, 1.25f to 800L, 1.5f to 667L)) {
            var posMs = 0L
            // First tick locks onto the boundary + cushion; subsequent ticks must be metronomic and advance exactly +1 media sec.
            val firstDelay = PodcastPlayer.computeNextTickDelayMs(posMs, speed)
            posMs += (firstDelay * speed).toLong()
            var prevSec = posMs / 1000L
            assertEquals("Initial lock at ${speed}x", 1L, prevSec)

            repeat(20) { step ->
                val delayMs = PodcastPlayer.computeNextTickDelayMs(posMs, speed)
                assertTrue(
                    "Tick $step at ${speed}x expected ~$expectedWallMs ms but got $delayMs ms",
                    kotlin.math.abs(delayMs - expectedWallMs) <= 2L,
                )
                posMs += (delayMs * speed).toLong()
                val curSec = posMs / 1000L
                assertEquals("Must advance exactly 1 media second per tick at ${speed}x", prevSec + 1L, curSec)
                prevSec = curSec
            }
        }
    }

    @Test
    fun feedLinkResolverHandlesAppleSpotifyAndHtmlFeeds() {
        val resolver = com.koanoto.app.data.FeedLinkResolver

        // Link detection & normalization
        assertTrue(resolver.looksLikePodcastLink("https://open.spotify.com/show/097Kgxs4B1DyhUj9e2yoWZ"))
        assertTrue(resolver.looksLikePodcastLink("podcasts.apple.com/pt/podcast/darknet-diaries/id1296350485"))
        assertTrue(resolver.looksLikePodcastLink("spotify:show:097Kgxs4B1DyhUj9e2yoWZ"))
        assertFalse(resolver.looksLikePodcastLink("darknet diaries"))

        // Apple Podcasts ID extraction
        assertEquals(
            "1296350485",
            resolver.extractApplePodcastId("https://podcasts.apple.com/us/podcast/darknet-diaries/id1296350485?i=100060000"),
        )
        assertEquals(
            "1296350485",
            resolver.extractApplePodcastId("podcasts.apple.com/pt/podcast/id1296350485"),
        )

        // Spotify show & episode detection + title cleaning
        assertEquals(
            "097Kgxs4B1DyhUj9e2yoWZ",
            resolver.extractSpotifyShowId("https://open.spotify.com/show/097Kgxs4B1DyhUj9e2yoWZ?si=abc123"),
        )
        assertEquals(
            "097Kgxs4B1DyhUj9e2yoWZ",
            resolver.extractSpotifyShowId("https://open.spotify.com/intl-pt/show/097Kgxs4B1DyhUj9e2yoWZ"),
        )
        assertEquals(
            "097Kgxs4B1DyhUj9e2yoWZ",
            resolver.extractSpotifyShowId("spotify:show:097Kgxs4B1DyhUj9e2yoWZ"),
        )
        assertTrue(resolver.isSpotifyEpisodeLink("https://open.spotify.com/episode/5abc123"))
        assertEquals("Darknet Diaries", resolver.cleanSpotifyTitle("Darknet Diaries | Podcast on Spotify"))
        assertEquals("Assim Se Faz a Sovena", resolver.cleanSpotifyTitle("Assim Se Faz a Sovena - Podcast on Spotify"))

        // HTML feed auto-discovery (relative URLs + reversed attributes)
        val html = """
            <!doctype html>
            <html>
              <head>
                <meta property="og:title" content="Acoustic Studies" />
                <link type="application/rss+xml" rel="alternate" href="/podcast/feed.xml" />
              </head>
            </html>
        """.trimIndent()
        assertFalse(resolver.looksLikeXmlFeed(html))
        assertEquals(
            listOf("https://example.com/podcast/feed.xml"),
            resolver.discoverFeedLinksFromHtml(html, "https://example.com/episodes/latest"),
        )
        assertEquals("Acoustic Studies", resolver.extractHtmlTitle(html))
        assertTrue(resolver.looksLikeXmlFeed("<?xml version=\"1.0\"?><rss version=\"2.0\"><channel></channel></rss>"))

        // High-confidence Spotify -> directory matching (accepts exact/subtitle match, rejects unrelated)
        val candidates = listOf(
            com.koanoto.app.model.DirectoryPodcast("Darknet Diaries", "Jack Rhysider", "https://feeds.megaphone.fm/darknetdiaries", ""),
            com.koanoto.app.model.DirectoryPodcast("Cooking Daily", "Chef", "https://example.com/cook.xml", ""),
        )
        assertEquals(
            "https://feeds.megaphone.fm/darknetdiaries",
            resolver.findBestDirectoryMatch("Darknet Diaries", candidates)?.feedUrl,
        )
        assertEquals(
            null,
            resolver.findBestDirectoryMatch("Assim Se Faz a Sovena", candidates),
        )
    }
}
