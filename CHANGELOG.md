# Changelog

## [0.9.1] - 2026-12-17

### Changed

- Version bump (`versionCode 10`) for clean in-place APK upgrades.

## [0.9.0] - 2026-12-17

### Added

- **Local audio sideloading:** import `.mp3`, `.m4a`, `.m4b`, `.opus`, `.wav`, `.aac`, `.ogg`, and `.flac` files straight into **Saved** via Android **Share** / **Open with Koanoto** or **Settings → Add audio file to Saved**. Automatically reads embedded title, artist, duration, and cover art (`MediaMetadataRetriever`) and stores sideloaded files privately without cluttering **Subs** or **Inbox**.
- **Tap show name in Now Playing:** tapping the champagne-gold show title in **Now Playing** collapses the player and jumps directly to that podcast's page in **Subs** (or its **Discover** preview if unfollowed).

### Changed

- **Eliminated ALL-CAPS typography:** replaced all-caps headers, section kickers, pills, dialog buttons, relative dates, swipe actions, `Undo` toasts, and widget labels across the entire app with calm, natural sentence/title case in **Inter** (reserving **JetBrains Mono** strictly for tabular clocks and numbers).

## [0.8.0] - 2026-12-16

### Added

- **Volume leveling:** optional spoken-word dynamic range compression + limiter (`DynamicsProcessing`, off by default in Settings → Playback) to smooth quiet whispers and loud peaks in cars or noisy rooms.
- **Episode vs Podcast artwork & refined typography:** choose between episode-specific art and podcast cover art in Settings, enlarged list thumbnails (`58–62dp`), full-height bottom sheets, and unified typography (`12sp` minimum, zero fractional sizes).
- **Rich Show Notes:** preserves clickable `<a href>` links and bare URLs, bullet lists, selectable text (`SelectionContainer`), and tappable `MM:SS` / `H:MM:SS` timestamps that jump directly to that moment from both Episode Notes and Now Playing.
- **Share episodes:** native Android share action in Episode Notes and Now Playing (includes episode link and current playback timestamp when shared from the player).
- **In-show search & Unplayed filter:** search an entire show's episode archive and toggle `ALL / UNPLAYED` inside **Subs → Show Detail**.
- **Private RSS feed authentication:** optional HTTP Basic Auth login inside **Discover → Add RSS Feed**.
- **Opt-in per-show notifications:** quiet per-show **Notify on new episode** toggle in Show Settings, dispatched during periodic background sync.
- **Storage manager & download cancel:** tap an in-progress download to cancel cleanly, and inspect/delete downloaded episodes sorted by size in **Settings → Manage Storage**.
- **Android Auto & Recents playback survival:** upgraded `PodcastMediaService` to `MediaBrowserServiceCompat` with **Saved** and **Inbox** browse trees for Android Auto and uninterrupted foreground playback when swiped from Android Recents.
- **Deep links & file intents:** handles `podcast://`, `pcast://`, `itpc://`, `feed://` URLs and `.opml` files directly from the browser or file manager.
- **Long-press multi-select:** bulk **Save**, **Listened**, and **Delete** in **Inbox**, and bulk **Download** / **Remove** in **Saved** (all with single-tap `UNDO`).
- **Saved sort toggle:** switch **Saved** between **Last saved** and **Published** (most recent first), persisted across restarts and JSON backups.

### Changed

- **Deliberate listening UX:** removed **Chapters**, **Transcripts**, and **Up Next** from Now Playing; playback pauses cleanly at the end of each episode instead of auto-advancing; removed skip-button time captions, Inbox new-count badge, Inbox refresh button, and Saved `CLEAR` button.
- **Concentric mini-player & scrolling Now Playing notes:** adopted a frameless concentric mini-player with inline progress rail and remaining time, placed full-width Show Notes directly below the player as a natural vertical scroll (removing the artwork swipe pager), and enabled collapsing Now Playing by pulling down anywhere when at the top.
- **Reversed swipe directions:** swipe **right** removes/deletes (`UNDO`), swipe **left** saves (Inbox/Subs/Discover) or downloads (Saved).
- **Tap episode → Show Notes:** tapping any episode row across Inbox, Saved, Subs, and Discover opens its Show Notes sheet; **Recently Played** moved from Subs to Saved; Saved rows now feature direct Play/Pause controls.
- **Safer unfollow:** unfollowing a show never stops the currently playing episode and asks before deleting any Saved episodes from that show.

### Fixed

- **Canonical feed deduplication:** prevented duplicate followed podcasts caused by HTTP feed redirects and automatically merges any existing duplicates on startup without losing progress, downloads, or Saved items.

## [0.2.0] - 2026-12-16

### Added

- **Cold-start mini-player restore:** persists the last active episode and restores the mini-player at its exact timestamp immediately on app launch.
- **Background feed refresh & optional Wi-Fi auto-download:** added native `JobScheduler` periodic sync (every 4 hours) with independent **Background feed refresh** and **Auto-download Saved on Wi-Fi** toggles in Settings.
- **Conditional HTTP & resumable downloads:** uses `ETag` / `If-Modified-Since` (`304 Not Modified`), follows permanent `301`/`308` feed redirects, sanitizes bare XML ampersands, and resumes partial audio downloads with HTTP `Range`.
- **Home-screen widget:** added a minimal OLED black and champagne-gold playback widget with skip back, play/pause, and skip forward controls.
- **Local JSON backup, debug log & licenses:** added single-file local JSON backup/restore, local diagnostic log export (zero telemetry), in-app Open-Source Licenses sheet, `LICENSES/SIL-OFL-1.1.txt`, R8 release minification, and GitHub Actions CI/Release workflow.

### Changed

- **Renamed `Queue` → `Saved` and `Library` → `Subs`:** streamlined the 4-tab layout to `Inbox · Saved · Subs · Discover`, auto-saving the latest episode when following a new show and adding a persisted sort cycle (`Last added` → `A–Z` → `Recent`) to **Subs**.
- **Fine Receiver brand identity:** adopted the flat champagne-gold **Fine Receiver** vector emblem across the adaptive launcher icon, monochrome notification glyph, in-app header mark, and `assets/koanoto-logo.svg`.
- **Focused player controls:** locked Now Playing to a consistent 4-step type hierarchy, replaced the speed menu with a direct `1× → 1.25× → 1.5×` tap cycle, and removed Trim Silence, Voice Boost, Favorites, and Bookmarks.

## [0.1.0] - 2026-12-16

Initial local-first MVP of **Koanoto (公案音)** for Android.

### Added

- **Core local-first podcast engine:** SQLite storage, streaming RSS/Atom parser, Apple iTunes directory search, direct RSS subscription, OPML import/export, Media3 ExoPlayer background service, smart pause rewind, and fade-out sleep timer.
- **OLED Dark & Washi Light themes:** switchable **System / Dark / Light** appearance with dynamic edge-to-edge system bars and perceptual OKLab cover-art spotlight glow.
- **Tactile swipe triage & Discover show pages:** custom 38%-threshold animated swipe rows with `UNDO` toasts, strict `is_subscribed` Inbox filtering, and full-screen Discover show pages.
