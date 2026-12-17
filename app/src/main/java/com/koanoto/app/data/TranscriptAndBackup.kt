package com.koanoto.app.data

import com.koanoto.app.model.Episode
import com.koanoto.app.model.EpisodeState
import org.json.JSONArray
import org.json.JSONObject

data class TranscriptCue(
    val startSec: Double,
    val endSec: Double,
    val speaker: String = "",
    val text: String,
)

/**
 * Clean-room parser for Podcasting 2.0 `<podcast:transcript>` formats: SRT, WebVTT, and Podcast Index JSON.
 */
object TranscriptParser {

    private val timeArrowRegex = Regex(
        """(\d{1,2}:)?(\d{1,2}):(\d{2})[.,](\d{1,3})\s*-->\s*(\d{1,2}:)?(\d{1,2}):(\d{2})[.,](\d{1,3})"""
    )
    private val vttTagRegex = Regex("""<[^>]+>""")

    fun parse(raw: String): List<TranscriptCue> {
        val trimmed = raw.trimStart('\uFEFF').trim()
        if (trimmed.isBlank()) return emptyList()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            parseJson(trimmed).takeIf { it.isNotEmpty() }?.let { return it }
        }
        return parseSrtOrVtt(trimmed)
    }

    private fun parseJson(raw: String): List<TranscriptCue> = runCatching {
        val arr = if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw).optJSONArray("segments") ?: return emptyList()
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val start = obj.optDouble("startTime", -1.0)
                val end = obj.optDouble("endTime", start)
                val body = obj.optString("body", obj.optString("text", "")).trim()
                val speaker = obj.optString("speaker", "").trim()
                if (start >= 0.0 && body.isNotBlank()) {
                    add(TranscriptCue(startSec = start, endSec = end.coerceAtLeast(start), speaker = speaker, text = body))
                }
            }
        }
    }.getOrDefault(emptyList())

    private fun parseSrtOrVtt(raw: String): List<TranscriptCue> {
        val cues = mutableListOf<TranscriptCue>()
        val blocks = raw.replace("\r\n", "\n").split(Regex("\n{2,}"))
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            val timeIdx = lines.indexOfFirst { "-->" in it }
            if (timeIdx < 0) continue
            val m = timeArrowRegex.find(lines[timeIdx]) ?: continue
            val start = toSeconds(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
            val end = toSeconds(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
            val rawText = lines.drop(timeIdx + 1).joinToString(" ")
            val speakerMatch = Regex("""<v\s+([^>]+)>""").find(rawText)
            val speaker = speakerMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val cleanText = RssParser.decodeEntities(vttTagRegex.replace(rawText, "")).trim()
            if (cleanText.isNotBlank()) {
                cues.add(TranscriptCue(startSec = start, endSec = end.coerceAtLeast(start), speaker = speaker, text = cleanText))
            }
        }
        return cues
    }

    private fun toSeconds(hRaw: String, mRaw: String, sRaw: String, msRaw: String): Double {
        val h = hRaw.removeSuffix(":").toIntOrNull() ?: 0
        val m = mRaw.toIntOrNull() ?: 0
        val s = sRaw.toIntOrNull() ?: 0
        val ms = msRaw.padEnd(3, '0').take(3).toIntOrNull() ?: 0
        return h * 3600.0 + m * 60.0 + s + ms / 1000.0
    }
}

/**
 * Local-only single-file JSON backup & restore for subscriptions, Saved order, playback progress, and settings.
 */
object BackupCodec {
    private const val FORMAT_VERSION = 1

    fun exportJson(db: PodcastDatabase, settingsStore: SettingsStore): String {
        val s = settingsStore.settings.value
        val shows = db.getAllShows()
        val saved = db.getQueue()

        val root = JSONObject().apply {
            put("app", "Koanoto")
            put("formatVersion", FORMAT_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put(
                "settings",
                JSONObject().apply {
                    put("themeMode", s.themeMode.id)
                    put("artworkPreference", s.artworkPreference.id)
                    put("matchCoverBackground", s.matchCoverBackground)
                    put("subsSortOrder", s.subsSortOrder.id)
                    put("savedSortOrder", s.savedSortOrder.id)
                    put("defaultSpeed", s.defaultSpeed.toDouble())
                    put("skipBackSec", s.skipBackSec)
                    put("skipForwardSec", s.skipForwardSec)
                    put("smartRewind", s.smartRewind)
                    put("volumeLeveling", s.volumeLeveling)
                    put("autoDeletePlayed", s.autoDeletePlayed)
                    put("autoDownloadSaved", s.autoDownloadSaved)
                    put("backgroundRefresh", s.backgroundRefresh)
                }
            )
            put(
                "shows",
                JSONArray().apply {
                    shows.forEach { show ->
                        val eps = db.getEpisodesForShow(show.id)
                            .filter { it.positionSec > 1.0 || it.state == EpisodeState.PLAYED || it.state == EpisodeState.IN_PROGRESS }
                        put(
                            JSONObject().apply {
                                put("feedUrl", show.feedUrl)
                                put("title", show.title)
                                put("artworkUrl", show.artworkUrl)
                                if (show.speedOverride != null) put("speedOverride", show.speedOverride.toDouble())
                                put("skipIntroSec", show.skipIntroSec)
                                put("skipOutroSec", show.skipOutroSec)
                                put("autoQueueMode", show.autoQueueMode.code)
                                put("isMuted", show.isMuted)
                                put(
                                    "progress",
                                    JSONArray().apply {
                                        eps.forEach { ep ->
                                            put(
                                                JSONObject().apply {
                                                    put("guid", ep.guid)
                                                    put("pos", ep.positionSec)
                                                    put("dur", ep.durationSec)
                                                    put("state", ep.state.code)
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
            )
            put(
                "saved",
                JSONArray().apply {
                    saved.forEach { entry ->
                        val ep = entry.episode
                        val showFeed = db.getShowById(ep.showId)?.feedUrl.orEmpty()
                        put(
                            JSONObject().apply {
                                put("feedUrl", showFeed)
                                put("guid", ep.guid)
                                put("title", ep.title)
                            }
                        )
                    }
                }
            )
        }
        return root.toString(2)
    }

    data class BackupShowEntry(
        val feedUrl: String,
        val artworkUrl: String,
        val speedOverride: Float?,
        val skipIntroSec: Int,
        val skipOutroSec: Int,
        val autoQueueMode: Int,
        val isMuted: Boolean = false,
        val progress: List<BackupProgress>,
    )

    data class BackupProgress(
        val guid: String,
        val pos: Double,
        val dur: Double,
        val stateCode: Int,
    )

    data class BackupSavedEntry(
        val feedUrl: String,
        val guid: String,
    )

    data class ParsedBackup(
        val shows: List<BackupShowEntry>,
        val saved: List<BackupSavedEntry>,
        val settingsJson: JSONObject?,
    )

    fun parseJson(json: String): ParsedBackup {
        val root = JSONObject(json)
        val showsArr = root.optJSONArray("shows") ?: JSONArray()
        val shows = buildList(showsArr.length()) {
            for (i in 0 until showsArr.length()) {
                val o = showsArr.optJSONObject(i) ?: continue
                val url = o.optString("feedUrl", "").trim()
                if (url.isBlank()) continue
                val progArr = o.optJSONArray("progress") ?: JSONArray()
                val progs = buildList(progArr.length()) {
                    for (j in 0 until progArr.length()) {
                        val p = progArr.optJSONObject(j) ?: continue
                        val guid = p.optString("guid", "").trim()
                        if (guid.isNotBlank()) {
                            add(
                                BackupProgress(
                                    guid = guid,
                                    pos = p.optDouble("pos", 0.0),
                                    dur = p.optDouble("dur", 0.0),
                                    stateCode = p.optInt("state", 0),
                                )
                            )
                        }
                    }
                }
                add(
                    BackupShowEntry(
                        feedUrl = url,
                        artworkUrl = o.optString("artworkUrl", ""),
                        speedOverride = if (o.has("speedOverride") && !o.isNull("speedOverride")) o.optDouble("speedOverride").toFloat() else null,
                        skipIntroSec = o.optInt("skipIntroSec", 0),
                        skipOutroSec = o.optInt("skipOutroSec", 0),
                        autoQueueMode = o.optInt("autoQueueMode", 0),
                        isMuted = o.optBoolean("isMuted", false),
                        progress = progs,
                    )
                )
            }
        }
        val savedArr = root.optJSONArray("saved") ?: JSONArray()
        val saved = buildList(savedArr.length()) {
            for (i in 0 until savedArr.length()) {
                val o = savedArr.optJSONObject(i) ?: continue
                val url = o.optString("feedUrl", "").trim()
                val guid = o.optString("guid", "").trim()
                if (url.isNotBlank() && guid.isNotBlank()) add(BackupSavedEntry(url, guid))
            }
        }
        return ParsedBackup(shows = shows, saved = saved, settingsJson = root.optJSONObject("settings"))
    }
}
