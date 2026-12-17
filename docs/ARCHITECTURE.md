# Koanoto Architecture

Koanoto is a single-module Android app written in **Kotlin + Jetpack Compose**, backed by native Android **SQLite**, **Media3 ExoPlayer**, and **OkHttp**, with zero dependency-injection frameworks or cloud services.

## Package Map

- `com.koanoto.app.model` — Pure JVM domain models (`PodcastShow`, `Episode`, `QueueEntry`, `AppSettings`), canonical show identity (`FeedIdentity`), rich show-note tokenizer (`RichNoteParser`), and formatting helpers.
- `com.koanoto.app.data` — Persistence and networking:
  - `PodcastDatabase` — Native `SQLiteOpenHelper` (schema v4, non-destructive `onUpgrade`) storing shows, episodes, Saved items, HTTP cache headers (`etag`, `last_modified`), private feed credentials, and startup deduplication (`deduplicateShows`).
  - `RssParser` — Streaming `SAXParserFactory` RSS 2.0 / Atom / iTunes parser that sanitizes bare XML ampersands, preserves links and lists in Show Notes, and captures episode links.
  - `DirectoryClient` — OkHttp client for Apple iTunes Search/Lookup and conditional RSS fetching (`ETag` / `If-Modified-Since` `304`, permanent `301`/`308` redirect tracking, and optional HTTP Basic Auth).
  - `DownloadManager` — Resumable HTTP `Range` downloader with live progress flow and active OkHttp `Call` cancellation.
  - `OpmlCodec`, `BackupCodec`, `SettingsStore`, `AppLog` — OPML import/export, local JSON backup/restore, `SharedPreferences` settings, and an in-memory diagnostic ring buffer.
- `com.koanoto.app.playback` — Audio & system services:
  - `PodcastPlayer` — Media3 `ExoPlayer` wrapper with pitch-preserved variable speed, smart pause rewind, intro/outro skip, fade-out sleep timer, and API 28+ `DynamicsProcessing` spoken-word **Volume leveling** (soft-knee multiband compressor + `-1.5 dB` brick-wall limiter).
  - `PodcastMediaService` — Foreground `MediaBrowserServiceCompat` providing lock-screen & Bluetooth controls, uninterrupted playback if swiped from Android Recents, and an **Android Auto** browse tree (`Saved` & `Inbox`).
  - `FeedSyncJobService` — Native `JobScheduler` periodic background sync (every 4 hours, off by default) with opt-in per-show new-episode notifications and optional unmetered Wi-Fi auto-download.
- `com.koanoto.app.theme` — **OLED Dark** (`#000000` + `#C5A164`) and **Washi Light** (`#F4EFE6` + `#24211E` + `#9C7638`) palettes, perceptual OKLab cover-art spotlight extraction (`CoverSpotlight`), and a disciplined typography scale (`12sp` minimum).
- `com.koanoto.app.ui` — `PodcastViewModel` + Compose screens (`InboxScreen`, `QueueScreen`, `LibraryScreen`, `DiscoverScreen`, `NowPlayingSheet`, `SettingsSheet`) and shared components (`FloatingMiniPlayer`, `TactileSwipeRow`, `RichShowNotes`, `EpisodeNotesSheet`).
- `com.koanoto.app.widget` — Minimal OLED home-screen playback widget (`KoanotoWidgetProvider`).

## Key Interactions

- **Direct-manipulation Now Playing sheet:** `MainActivity` drives the full-screen player via a 1:1 `Animatable` progress value connected to the concentric mini-player's pull-up `VelocityTracker` and Now Playing's `NestedScrollConnection` (pulling down at `scroll == 0` collapses 1:1; scrolling up reveals full-width Show Notes below the transport).
- **Canonical feed deduplication:** `FeedIdentity` normalizes URLs across `http`/`https`, `www.`, and trailing slashes and matches redirected feeds by show title/author so HTTP redirects never create duplicate subscriptions.
- **Non-destructive Unfollow:** Unfollowing a show sets `is_subscribed = 0` when keeping Saved episodes or preserving an actively playing episode, immediately clearing it from Subs and Inbox without interrupting playback.
