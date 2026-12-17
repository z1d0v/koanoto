# Google Play Store Submission Guide — Koanoto

Ready-to-paste metadata, compliance answers, and build steps for publishing **Koanoto (公案音)** on Google Play.

---

## 1. Build the Play Store Bundle (`.aab`)

Google Play requires a signed Android App Bundle (`.aab`) targeting **Android 16 (API 36)**:

```bash
./gradlew testDebugUnitTest :app:bundleRelease
# Output: app/build/outputs/bundle/release/app-release.aab
```

> **Signing note:** During Play App Signing setup, you can either upload your existing persistent keystore (`~/.config/koanoto/koanoto-release.jks`) so Play Store and GitHub Release APKs share the same signature, or let Google generate a Play signing key (in which case Play and GitHub installs will use separate signatures).

---

## 2. Store Listing Copy

- **App name:** `Koanoto — Calm Podcast Player` *(or `Koanoto`)*
- **Short description (78 / 80 chars):**
  > Calm, ad-free, local-first podcast player. No accounts, no tracking, no bloat.
- **Full description:**

```text
Koanoto (公案音) is a calm, free, open-source podcast player designed as a focused listening instrument rather than a noisy feed. Everything stays on your phone — no accounts, no cloud sync, no ads, no paywalls, and no tracking.

DESIGNED FOR DELIBERATE LISTENING
• Every episode is a conscious choice — no auto-playing the next episode like background music, no "Up Next" clutter, and no anxiety-inducing unread counters.
• Inbox → Saved workflow: new releases from the shows you follow land quietly in Inbox. Swipe left to keep an episode in Saved, swipe right to dismiss, or long-press to triage several at once (always with Undo).

KEY FEATURES
• Focused Now Playing: fast-start streaming, pull down anywhere at the top to collapse, tap the show name to jump straight to that podcast, scroll smoothly into full-width Show Notes right below the controls, one-tap speed cycling (1× → 1.25× → 1.5×), smart pause rewind, optional spoken-word volume leveling, fade-out sleep timer, and one-tap Share with timestamp.
• Rich Show Notes: clickable links, clean bullet lists, selectable text, and tappable timestamps that jump straight to that moment.
• Quiet Subscriptions & Typo-Tolerant Search: mute shows in Subs to hide new episodes from Inbox without unfollowing, and search shows or episode archives even when words are misspelled.
• Local Audio Sideloading: add MP3, M4A, M4B, OPUS, WAV, AAC, OGG, or FLAC files directly to Saved via Android Share / Open with Koanoto or Settings, with full speed, resume, and sleep-timer support.
• Offline & Storage Control: resumable downloads, optional Wi-Fi auto-download for Saved episodes, auto-delete after finishing, and an in-app storage manager.
• OLED Dark & Washi Light: pure #000000 OLED dark mode with champagne-gold accents, plus a warm Washi-paper light theme and System auto-switching.
• Private Feeds & Full Portability: add direct RSS/Atom URLs (with optional HTTP Basic Auth), import/export OPML, and create single-file local JSON backups.

Open-source under the MIT License: https://github.com/z1d0v/koanoto
```

---

## 3. Store Assets

Located in [`assets/play-store/`](../assets/play-store/) and [`assets/screenshots/`](../assets/screenshots/):

- **App icon (`512×512` PNG):** `assets/play-store/icon-512.png`
- **Feature graphic (`1024×500` PNG):** `assets/play-store/feature-graphic-1024x500.png`
- **Phone screenshots:** Capture 4–6 clean portrait screenshots directly from a phone (Inbox, Saved, Subs, Now Playing, Show Notes, Washi Light) at native `9:16` / `9:20` resolution — Play Console prefers real device screenshots over composite collages.

---

## 4. Play Console Declarations

- **Privacy Policy URL:** `https://github.com/z1d0v/koanoto/blob/main/PRIVACY.md`
- **Data Safety Form:**
  - *Does your app collect or share any of the required user data types?* → **No**
  - *Is all user data encrypted in transit?* → N/A when no user data is collected.
- **Ads:** **No, my app does not contain ads.**
- **App Access:** All functionality is available without special access (no login required).
- **Target Audience:** **13–15, 16–17, and 18+** (do **not** select under-13 / Designed for Families, as podcasts come from arbitrary third-party RSS feeds).
- **Content Rating (IARC):** General audio/podcast reader that accesses user-selected external feeds (typically rates **Teen / PEGI 12** due to unrestricted external content).
- **Foreground Service (`FOREGROUND_SERVICE_MEDIA_PLAYBACK`):**
  - *Use case:* Continuous background podcast and local audio playback with lock-screen, notification shade, and Bluetooth media controls while the screen is off or another app is in the foreground.
  - *Demo video tip:* If requested, record a 15-second clip starting an episode, returning to the home screen, and pausing/skipping from the media notification.

---

## 5. Android Auto Review Note

`app/src/main/AndroidManifest.xml` includes `<meta-data android:name="com.google.android.gms.car.application" ... />`. On Google Play, this triggers an additional **Android Auto app quality review**.

- Before submitting with Android Auto enabled, verify browse trees, empty states, and playback controls in Google's **Desktop Head Unit (DHU)**.
- If you want the fastest initial phone-only approval, you can temporarily remove that `<meta-data>` tag for v1.0 and re-enable Android Auto in v1.1 after Production is approved.

---

## 6. Closed Testing Reminder (Personal Accounts)

For personal Google Play developer accounts created on or after November 13, 2023:

1. Upload `app-release.aab` to the **Closed testing** track (Internal testing does not count).
2. Opt in at least **12 testers** and keep them opted in continuously for **14 days**.
3. Complete the **Apply for production access** questionnaire once the 14-day timer completes.
