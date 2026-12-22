# Changelog

All notable changes to **Koanoto (公案音)** are documented here.

## [0.9.10] - 2026-12-22

### Added
- **Artwork download badge on Saved:** Downloaded episodes now display a subtle dark-circle green check badge in the bottom-right corner of the cover art (and a live gold progress ring while downloading).
- **Custom Download pull-down indicator:** Replaced the generic refresh arrow on **Saved** with a custom Koanoto **Download** pull indicator.

### Fixed
- **Downloads stalling at 2%:** Updated `DownloadManager` to send a standard browser/player `User-Agent` and `Accept-Encoding: identity`, prefer the server's real `Content-Length` over inflated RSS `<enclosure length>` metadata, automatically wipe stale `.part` files and retry from byte 0 if a CDN rejects `Range` resume, pass private-feed credentials, use a 64 KB buffer, run up to 2 concurrent downloads in Download All, and surface download errors clearly.

## [0.9.9] - 2026-12-22

### Added
- **Download all on Saved:** Added a top-right **Download all** icon button (showing progress while downloading and a green check once all saved episodes are offline) and **pull-down to download all** on the **Saved** screen.

## [0.9.8] - 2026-12-21

### Added
- **Quiet auto-refresh on app open:** Subscribed feeds now refresh automatically when opening or returning to Koanoto (throttled to at most once every 15 minutes using HTTP `ETag`/`If-Modified-Since`, silent when up to date, and retrying on next open if offline).

## [0.9.7] - 2026-12-21

### Changed
- **Clean player close on episode completion:** When an episode finishes while Now Playing is open, the player smoothly closes and focuses the **Saved** tab; when playing in the mini-player, only the mini-player closes without changing your current tab.
- **Automatic cleanup on finish:** Finished episodes are reliably marked listened and removed from both **Saved** and **Inbox** (fixing a progress-persist race at end-of-episode).

## [0.9.6] - 2026-12-21

### Added
- **Smart podcast link resolution:** Paste an RSS/Atom URL, Apple Podcasts link, Spotify show link, or podcast website directly into **Discover → Add RSS / link** or the Discover search bar. Koanoto resolves Apple IDs, auto-discovers `<link rel="alternate">` feeds from websites, matches public RSS feeds for Spotify shows, and clearly reports when a show is Spotify-only with no open RSS feed.

### Fixed
- **Saved episode progress bar:** Added the 2dp gold progress bar to started episodes in **Saved** (matching **Inbox** and updating live for the currently playing episode).

## [0.9.5] - 2026-12-18

### Fixed
- **Smooth playback clocks at 1.25× and 1.5×:** Replaced fixed 500 ms polling with a phase-locked next-second ticker on `PodcastPlayer` so elapsed time and time remaining advance at an even metronomic cadence (1000 ms at 1×, 800 ms at 1.25×, 667 ms at 1.5×) and flip together on the exact same tick in both Now Playing and the mini-player.

## [0.9.4] - 2026-12-18

### Changed
- **Unified Inbox & Saved episode rows:** Aligned Saved rows pixel-for-pixel with Inbox (`62dp` artwork, 2-line `15sp` title, `14sp` show name, and dedicated `13sp` duration · date line) so moving an episode from Inbox to Saved looks completely consistent and duration is never clipped by long show names.
- **Symmetrical Now Playing layout:** Centered the borderless speed control directly beneath a slightly more poised `70dp` Play/Pause button, lifted the control stack higher off the bottom bar, and pushed the Show Notes divider cleanly below the fold so it never peeks into the first page.
- **Calm mini-player marquee:** Long episode titles gently roll in the mini-player while playing (staying still when paused or when the title fits).
- **Clean keyboard view while searching:** Automatically hides both the bottom dock bar and mini-player whenever the soft keyboard is open so search results get full vertical space.
- **Consistent single-line page headers:** Standardized the title row height and alignment across Inbox, Saved, Subs, and Discover (removed the saved count/duration subtitle in Saved and the inline Inbox icon so every page title and top-right action lands on the exact same line).

## [0.9.3] - 2026-12-17

### Added
- **Local recent searches:** Discover stays completely empty by default and quietly remembers your last 5 committed searches on-device (tap to search again, `×` to remove).
- **Mark listened in Episode Notes:** Moved the listened/unplayed toggle directly into the episode page alongside Play, Save, Download, and Share.

### Changed
- **Subs tab icon & muted covers:** Switched the Subs dock icon to a clean 2×2 grid (`GridView`) without a play triangle; muted covers in Subs now render desaturated and dimmed with a subtle corner mute glyph for instant glanceability.
- **Cleaner episode lists:** Removed horizontal divider lines across Inbox, Saved, Subs, and Discover; removed the 3-dots (`⋮`) button from episode rows so Inbox shows only the Save bookmark with wider room for titles; aligned Inbox and list font sizes (`15sp` titles, `14sp` show names, `13sp` metadata) with Saved.
- **Now Playing polish & clearance:** Removed the Save bookmark icon from the player transport row, subtracted exact system bar insets, and added generous bottom breathing room (`44dp`) so Play/Skip/Speed controls sit cleanly above Android's navigation bar.

## [0.9.2] - 2026-12-17

### Added
- **Typo-tolerant search:** Debounced search-as-you-type in **Discover** with query caching, on-device spellcheck suggestions, relaxed fallback queries, free **fyyd** fallback, and Damerau-Levenshtein fuzzy ranking — plus offline fuzzy matching inside **Subs → Show Detail**.
- **Mute podcasts in Subs:** Long-press any show cover in **Subs** to mute it (stays in Subs with a muted badge while hiding new episodes from Inbox and pausing notifications; preserved in JSON backups).
- **Discover episode long-press & Unfollow:** Long-press any episode in a Discover preview for **Play**, **Save**, and **Follow / Unfollow**; tapping **Following** anywhere in Discover opens the safe Unfollow dialog.
- **Tap active tab to go back:** Re-tapping the active bottom tab returns to that tab's homepage (closes Show Detail / Discover preview, clears search or multi-select, or scrolls back to top).

### Changed
- **Ergonomic sizing, full-width mini-player & decluttered chrome:** Switched the mini-player to a clean full-width edge-to-edge bar flush above the dock; scaled up Now Playing controls (`78dp` Play/Pause, `56dp` skips), mini-player Play/Pause (`48dp`), dock icons (`28dp`), and row actions (`44dp`); replaced excess outlined pills (Sort, Audio, Unfollow, Speed `1×`, Settings values, Discover RSS/OPML) with borderless controls.
- **Faster stream start & stricter privacy:** Tuned ExoPlayer start buffer from `2.5 s` to `600 ms` with cross-protocol redirects; removed unsolicited iTunes starter lookups on launch so zero network calls occur until you search.
- **Cleaner UI details:** Removed the blurry Now Playing spotlight glow in favor of pure `#000000` / `#F4EFE6` by default, with an opt-in **Settings → Match background to cover** toggle (flat, contrast-checked OKLCH ground, inspired by Capstan); removed redundant `"Show notes"` labels in Now Playing; unified speed styling across `1× / 1.25× / 1.5×`; tightened Recently Played auto-expiry to **3 days** (last 5); streamlined Settings → About.
- **Play Store readiness:** Upgraded to **Android 16 (API 36)** / AGP `8.9.1`, added signed `.aab` bundle builds, `PRIVACY.md`, `docs/PLAY_STORE.md`, and Play Store graphic assets.

### Fixed
- **Search crash on duplicate feeds:** Deduplicated iTunes results by canonical `feedUrl` and hardened Compose list keys.
- **Blinking search cursor:** Clears focus automatically whenever the soft keyboard closes.
- **Unexpected Saved items:** Playing an episode from Inbox, Subs, or Discover no longer auto-adds it to **Saved**.
- **Non-1× playback speed:** Fixed a race where episodes started at `1×` despite showing `1.25×`/`1.5×`; changing Default Speed in Settings now applies immediately.

## [0.9.1] - 2026-12-17

- Version bump (`versionCode 10`) for clean in-place APK upgrades.

## [0.9.0] - 2026-12-17

### Added
- **Local audio sideloading:** Import `.mp3`, `.m4a`, `.m4b`, `.opus`, `.wav`, `.aac`, `.ogg`, and `.flac` files straight into **Saved** via Android **Share** / **Open with Koanoto** or **Settings → Add audio file to Saved**, with automatic title, duration, and cover-art extraction.
- **Tap show name in Now Playing:** Jumps straight to that podcast's page in **Subs** (or **Discover** preview if unfollowed).

### Changed
- **Natural-case typography:** Eliminated ALL-CAPS across headers, kickers, dates, buttons, swipe labels, `Undo` toasts, and the widget (reserving JetBrains Mono strictly for tabular numbers).

## [0.8.0] - 2026-12-16

### Added
- **Volume leveling:** Optional spoken-word `DynamicsProcessing` multiband compressor + limiter (off by default).
- **Rich Show Notes & Share:** Clickable links, bullet lists, selectable text, tappable `MM:SS` / `H:MM:SS` timestamps, and native episode sharing (with current timestamp from Now Playing).
- **In-show search, private RSS & notifications:** Archive search + `All / Unplayed` filter in Subs, HTTP Basic Auth for private feeds, opt-in per-show new-episode notifications, download cancellation, and **Settings → Manage** storage breakdown.
- **Android Auto, deep links & multi-select:** `MediaBrowserServiceCompat` with Android Auto browse trees (`Saved` & `Inbox`), Recents playback survival, `podcast://` / `.opml` intents, Saved sort toggle, and long-press multi-select with **Undo**.
- **Artwork preference & layout polish:** Choose **Episode** or **Podcast** artwork in Settings, enlarged list covers, full-height sheets, icon-only bottom dock, and canonical feed redirect deduplication.

### Changed
- **Focused listening flow:** Removed Chapters, Transcripts, and Up Next (pauses cleanly at episode end); moved Show Notes vertically below Now Playing with pull-down-anywhere collapse; reversed swipes (right = remove, left = save/download); moved Recently Played to Saved; non-destructive Unfollow.

## [0.2.0] - 2026-12-16

- Cold-start mini-player restore, optional 4-hour background sync & Wi-Fi auto-download, conditional HTTP (`ETag` / `304`) & resumable `Range` downloads, OLED home-screen widget, local JSON backup/restore, debug log export, and **Fine Receiver** brand identity.
- Renamed `Queue` → **Saved** and `Library` → **Subs**; replaced speed menu with `1× → 1.25× → 1.5×` tap cycle; removed Trim Silence, Voice Boost, Favorites, and Bookmarks.

## [0.1.0] - 2026-12-16

- Initial local-first MVP: SQLite storage, streaming RSS/Atom parser, iTunes search, OPML import/export, Media3 ExoPlayer playback, smart pause rewind, fade-out sleep timer, OLED Dark & Washi Light themes, and tactile swipe triage.
