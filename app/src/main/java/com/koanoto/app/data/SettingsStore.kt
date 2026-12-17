package com.koanoto.app.data

import android.content.Context
import com.koanoto.app.model.AppSettings
import com.koanoto.app.model.ArtworkPreference
import com.koanoto.app.model.SavedSortOrder
import com.koanoto.app.model.SubsSortOrder
import com.koanoto.app.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("koanoto_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _recentSearches = MutableStateFlow(loadRecentSearches())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    private fun loadRecentSearches(): List<String> = prefs
        .getString("recent_searches", "")
        .orEmpty()
        .split('\n')
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .take(5)

    fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        val next = (listOf(clean) + _recentSearches.value.filterNot { it.equals(clean, ignoreCase = true) }).take(5)
        _recentSearches.value = next
        prefs.edit().putString("recent_searches", next.joinToString("\n")).apply()
    }

    fun removeRecentSearch(query: String) {
        val next = _recentSearches.value.filterNot { it.equals(query, ignoreCase = true) }
        _recentSearches.value = next
        prefs.edit().putString("recent_searches", next.joinToString("\n")).apply()
    }

    private fun load(): AppSettings = AppSettings(
        themeMode = ThemeMode.fromId(prefs.getString("theme_mode", ThemeMode.SYSTEM.id)),
        artworkPreference = ArtworkPreference.fromId(prefs.getString("artwork_preference", ArtworkPreference.EPISODE.id)),
        matchCoverBackground = prefs.getBoolean("match_cover_background", false),
        subsSortOrder = SubsSortOrder.fromId(prefs.getString("subs_sort_order", SubsSortOrder.LAST_ADDED.id)),
        savedSortOrder = SavedSortOrder.fromId(prefs.getString("saved_sort_order", SavedSortOrder.LAST_SAVED.id)),
        defaultSpeed = prefs.getFloat("default_speed", 1.0f).coerceIn(0.5f, 3.0f),
        trimSilence = prefs.getBoolean("trim_silence", false),
        voiceBoost = prefs.getBoolean("voice_boost", false),
        skipBackSec = prefs.getInt("skip_back_sec", 15).coerceIn(5, 60),
        skipForwardSec = prefs.getInt("skip_forward_sec", 30).coerceIn(5, 90),
        smartRewind = prefs.getBoolean("smart_rewind", true),
        volumeLeveling = prefs.getBoolean("volume_leveling", false),
        autoDeletePlayed = prefs.getBoolean("auto_delete_played", true),
        autoDownloadSaved = prefs.getBoolean("auto_download_saved", false),
        backgroundRefresh = prefs.getBoolean("background_refresh", false),
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString("theme_mode", next.themeMode.id)
            .putString("artwork_preference", next.artworkPreference.id)
            .putBoolean("match_cover_background", next.matchCoverBackground)
            .putString("subs_sort_order", next.subsSortOrder.id)
            .putString("saved_sort_order", next.savedSortOrder.id)
            .putFloat("default_speed", next.defaultSpeed)
            .putBoolean("trim_silence", next.trimSilence)
            .putBoolean("voice_boost", next.voiceBoost)
            .putInt("skip_back_sec", next.skipBackSec)
            .putInt("skip_forward_sec", next.skipForwardSec)
            .putBoolean("smart_rewind", next.smartRewind)
            .putBoolean("volume_leveling", next.volumeLeveling)
            .putBoolean("auto_delete_played", next.autoDeletePlayed)
            .putBoolean("auto_download_saved", next.autoDownloadSaved)
            .putBoolean("background_refresh", next.backgroundRefresh)
            .apply()
    }

    var lastEpisodeId: Long
        get() = prefs.getLong("last_episode_id", -1L)
        set(value) {
            prefs.edit().putLong("last_episode_id", value).apply()
        }
}
