# Koanoto Architecture

Koanoto is a single-module Android app written in **Kotlin + Jetpack Compose** (targeting **Android 16 / API 36**), backed by native Android **SQLite**, **Media3 ExoPlayer**, and **OkHttp**, with zero dependency-injection frameworks or cloud services.

## Package Map

- `com.koanoto.app.model` — Pure JVM domain models (`PodcastShow`, `Episode`, `QueueEntry`, `AppSettings`), canonical show identity (`FeedIdentity`), Damerau-Levenshtein fuzzy matcher (`FuzzySearch`), rich show-note tokenizer (`RichNoteParser`), and formatting helpers.
- `com.koanoto.app.data` — Persistence, local audio, and networking:
  - `PodcastDatabase` — Native `SQLiteOpenHelper` (schema v5, non-destructive `onUpgrade`) storing shows (including `is_muted`, `etag`, `last_modified`, and optional private feed credentials), episodes, Saved items, and startup deduplication (`deduplicateShows`).
  - `RssParser` — Streaming `SAXParserFactory` RSS 2.0 / Atom / iTunes parser that sanitizes bare XML ampersands, preserves links and lists in Show Notes, and captures episode links.
  - `DirectoryClient` & `LocalSpellChecker` — OkHttp client for live debounced Apple iTunes Search with in-memory query caching, on-device spellcheck suggestions, relaxed typo-recovery queries, keyless **fyyd** fallback, and conditional RSS fetching (`ETag` / `If-Modified-Since` `304`, permanent `301`/`308` redirect tracking, and optional HTTP Basic Auth).
  - `LocalAudioImporter` — Sideloads local `.mp3` / `.m4a` / `.m4b` / `.opus` / `.wav` / `.aac` / `.ogg` / `.flac` files into app-private storage, extracting title, artist, duration, and cover art via `MediaMetadataRetriever`.
  - `DownloadManager` — Resumable HTTP `Range` downloader with live progress flow and active OkHttp `Call` cancellation.
  - `OpmlCodec`, `BackupCodec`, `SettingsStore`, `AppLog` — OPML import/export, local JSON backup/restore (including mute state), `SharedPreferences` settings, and an in-memory diagnostic ring buffer.
- `com.koanoto.app.playback` — Audio & system services:
  - `PodcastPlayer` — Media3 `ExoPlayer` wrapper tuned for fast spoken-word start (`600 ms` `DefaultLoadControl` + cross-protocol redirects), pitch-preserved variable speed, smart pause rewind, intro/outro skip, fade-out sleep timer, and API 28+ `DynamicsProcessing` **Volume leveling** (soft-knee multiband compressor + `-1.5 dB` brick-wall limiter).
  - `PodcastMediaService` — Foreground `MediaBrowserServiceCompat` providing lock-screen & Bluetooth controls, uninterrupted playback if swiped from Android Recents, and an **Android Auto** browse tree (`Saved` & `Inbox`).
  - `FeedSyncJobService` — Native `JobScheduler` periodic background sync (every 4 hours, off by default) with opt-in per-show new-episode notifications (paused for muted shows) and optional unmetered Wi-Fi auto-download.
- `com.koanoto.app.theme` — **OLED Dark** (`#000000` + `#C5A164`) and **Washi Light** (`#F4EFE6` + `#24211E` + `#9C7638`) palettes, opt-in flat OKLCH cover-matched Now Playing backgrounds (`CoverSpotlight`, contrast-checked ≥ 7:1, monochrome fallback), and natural-case **Inter** UI typography paired with tabular **JetBrains Mono** for clocks and numbers.
- `com.koanoto.app.ui` — `PodcastViewModel` + Compose screens (`InboxScreen`, `QueueScreen`, `LibraryScreen`, `DiscoverScreen`, `NowPlayingSheet`, `SettingsSheet`) and shared components (`FloatingMiniPlayer`, `TactileSwipeRow`, `RichShowNotes`, `EpisodeNotesSheet`).
- `com.koanoto.app.widget` — Minimal OLED home-screen playback widget (`KoanotoWidgetProvider`).

## Key Interactions

- **Direct-manipulation Now Playing sheet:** `MainActivity` drives the full-screen player via a 1:1 `Animatable` progress value connected to the concentric mini-player's pull-up `VelocityTracker` and Now Playing's `NestedScrollConnection` (pulling down at `scroll == 0` collapses 1:1; scrolling up reveals full-width Show Notes directly below the transport).
- **Active-tab homepage reset:** Re-tapping the currently selected tab pops back to that tab's root (closing Show Detail or Discover preview, clearing search or multi-select, or scrolling smoothly to the top).
- **Canonical feed deduplication:** `FeedIdentity` normalizes URLs across `http`/`https`, `www.`, and trailing slashes and matches redirected feeds by show title/author so HTTP redirects never create duplicate subscriptions.
- **Non-destructive Unfollow & Mute:** Muting a show (`is_muted = 1`) hides new episodes from Inbox while keeping it in Subs. Unfollowing sets `is_subscribed = 0` when keeping Saved episodes or preserving an actively playing episode, immediately clearing it from Subs and Inbox without interrupting playback.
