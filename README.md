# <img src="assets/koanoto-logo.svg" width="32" height="32" align="absmiddle" alt="Koanoto logo" /> Koanoto (公案音)

[![CI](https://github.com/z1d0v/koanoto/actions/workflows/android-ci.yml/badge.svg)](https://github.com/z1d0v/koanoto/actions/workflows/android-ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-C5A164.svg)](LICENSE)
[![Version](https://img.shields.io/badge/version-0.9.4-C5A164.svg)](CHANGELOG.md)
[![Android API 26+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84.svg)](app/build.gradle.kts)
[![Kotlin 2.0](https://img.shields.io/badge/Kotlin-2.0-7F52FF.svg)](build.gradle.kts)

A beautiful, free, open-source Android podcast player built with zero bloat. Everything stays on your phone — **no accounts, no cloud sync, no ads, no paywalls, and no tracking**.

<p align="center">
  <img src="assets/screenshots/koanoto-screens-dark.jpg" alt="Koanoto — Inbox, Saved, Subs, and Now Playing in OLED Dark" width="100%" />
</p>

---

## Philosophy

Koanoto is designed to feel like a calm, purposeful listening instrument rather than a noisy media feed:

- **Every episode is a conscious decision.** No auto-playing the next episode like background music, no "Up Next" autopilot, and no `99 NEW` inbox anxiety counters.
- **Triage first, listen second.** New releases land quietly in **Inbox**. Swipe left to keep an episode in **Saved**, swipe right to dismiss it, or long-press to triage several at once.
- **Free, local-first, and yours forever.** Pure SQLite on your phone, standard **OPML** import/export, and single-file local **JSON backups** in a `~3 MB` release APK.

---

## Core Flow

Koanoto is organized around four focused tabs:

- **Inbox** — New episodes strictly from the shows you follow. Tap any episode to read its Show Notes, swipe left to **Save**, swipe right to remove, pull down to refresh, or long-press for multi-select (**Save**, **Listened**, **Delete** — all with **Undo**).
- **Saved** — Only the episodes you intentionally kept to listen to (plus any local audio files you sideload), with **Recently Played** below (last 5 within 3 days). Toggle sort order (**Last saved** ↔ **Published**), play directly, swipe left to download for offline listening, swipe right to remove, or long-press for bulk download/removal.
- **Subs** — Clean 3-column covers-only grid with champagne-gold unread dots and a single-tap sort cycle (**Last added** → **A–Z** → **Recent**). Long-press any cover to **Mute in Inbox** (keeps the show in Subs while hiding new episodes from Inbox) or **Unfollow**. Inside each show: typo-tolerant episode search, **All / Unplayed** filter, per-show speed/skip/notification overrides, and non-destructive unfollow.
- **Discover** — Private by default (zero unsolicited network requests on startup) with live typo-tolerant search (on-device spellcheck + fuzzy fallback across Apple iTunes and fyyd), full show & episode notes preview, long-press episode actions (**Play**, **Save**, **Follow / Unfollow**), direct RSS URLs (including private feeds with HTTP Basic Auth), and OPML import.

---

## OLED Dark & Washi Light

Switch seamlessly between **System**, **Dark** (pure `#000000` OLED black + flat champagne gold `#C5A164`), and **Light** (warm Washi paper `#F4EFE6` + sumi ink `#24211E` + burnished gold `#9C7638`), set in **Inter** and tabular **JetBrains Mono**. You can also choose whether lists show **Episode** or **Podcast** artwork.

<p align="center">
  <img src="assets/screenshots/koanoto-themes.jpg" alt="Koanoto — OLED Dark and Washi Light themes" width="100%" />
</p>

---

## Features

- **Focused Now Playing:** Fast-start spoken-word streaming, pull down anywhere at the top to collapse, tap the show name to jump straight to that podcast's page, pure OLED/Washi background with optional flat **Match background to cover** (OKLCH, contrast-checked), scroll down seamlessly into full-width Show Notes below the controls, full-width edge-to-edge mini-player with inline progress rail and remaining time, one-tap speed cycling (`1×` → `1.25×` → `1.5×`), configurable skip intervals, smart pause rewind, optional spoken-word **Volume leveling** (native Android compressor + limiter), fade-out sleep timer, and one-tap **Share** (including current timestamp).
- **Rich Local Show Notes:** Parsed directly from each podcast's RSS/Atom XML (`<content:encoded>` / `<description>` / `<itunes:summary>`) with clickable links, selectable text, clean bullet lists, and tappable `MM:SS` / `H:MM:SS` timestamps that jump straight to that moment.
- **Local Audio Sideloading:** Add `.mp3`, `.m4a`, `.m4b`, `.opus`, `.wav`, `.aac`, `.ogg`, or `.flac` files directly to **Saved** via Android **Share** / **Open with Koanoto** or **Settings → Add audio file to Saved** — reads embedded title, duration, and cover art with full speed, resume, and sleep-timer support, without cluttering Subs or Inbox.
- **Offline, Background Sync & Storage Control:** Conditional HTTP (`ETag` / `If-Modified-Since` `304`), canonical redirect deduplication, resumable HTTP `Range` downloads with mid-flight cancel, optional **Background feed refresh** (off by default), opt-in per-show **New episode notifications**, optional **Auto-download Saved on Wi-Fi**, auto-delete after finishing, and an in-app **Manage Storage** breakdown.
- **System & Car Integration:** Foreground `MediaBrowserServiceCompat` survives swiping the app from Android Recents while playing, lock-screen & Bluetooth controls, **Android Auto** browse tree (**Saved** & **Inbox**), a minimal OLED home-screen widget, and native intent handling for `podcast://`, `pcast://`, `itpc://`, `feed://`, `.opml`, and local `audio/*` files.
- **Full Portability:** Standard **OPML** import/export, single-file local **JSON backup & restore**, and a local diagnostic log export.

---

## What the Name Means

**Koanoto** combines two Japanese words:

- **公案 (*kōan*):** a Zen dialogue or question meant to spark contemplation and insight.
- **音 (*oto*):** sound, tone, voice.

The **Fine Receiver** mark pairs an open lower-left receiver arc with two incoming signal waves converging on a quiet focal dot — external voices distilled into focus.

---

## Install

### Download APK from GitHub Releases

Download `koanoto-v<version>.apk` and `SHA256SUMS.txt` from [Releases](../../releases):

```bash
# Optional: verify checksum
sha256sum -c SHA256SUMS.txt --ignore-missing

# Install over USB (ADB) — or tap the APK directly on your Android phone
adb install -r koanoto-v*.apk
```

### Build From Source

Requires **JDK 17** and **Android SDK 36**:

```bash
# Run unit tests (RSS/Atom, rich show notes, deduplication, OPML, backup)
./gradlew testDebugUnitTest

# Build R8-minified release APK -> app/build/outputs/apk/release/koanoto-v0.9.4.apk
./gradlew :app:assembleRelease

# Build Play Store App Bundle -> app/build/outputs/bundle/release/app-release.aab
./gradlew :app:bundleRelease
```

Optional release signing via environment variables (`KOANOTO_KEYSTORE_PATH`, `KOANOTO_KEYSTORE_PASSWORD`, `KOANOTO_KEY_ALIAS`, `KOANOTO_KEY_PASSWORD`).

---

## Documentation & License

- [Architecture](docs/ARCHITECTURE.md) · [Privacy Policy](PRIVACY.md) · [Play Store Guide](docs/PLAY_STORE.md) · [Changelog](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · [Third-Party Notices](NOTICE)

Copyright (c) 2026 **z1d0v**. Licensed under the [MIT License](LICENSE). Bundled `Inter` and `JetBrains Mono` typefaces are licensed under the SIL Open Font License 1.1 ([LICENSES/SIL-OFL-1.1.txt](LICENSES/SIL-OFL-1.1.txt)).
