# Privacy Policy — Koanoto (公案音)

**Effective date:** December 17, 2026  
**Developer:** z1d0v  
**Repository:** https://github.com/z1d0v/koanoto

## Summary

**Koanoto does not collect, store, sell, or share any personal data.**

The app has no user accounts, no cloud sync, no advertising SDKs, no analytics, and no crash-reporting telemetry. The developer operates no backend servers for Koanoto.

## Data Stored on Your Device

All app data stays strictly in your Android device's private storage:

- Subscriptions, episode lists, listening progress, Saved list, and app preferences (SQLite database and `SharedPreferences`).
- Downloaded podcast audio and any local audio files you choose to import.
- Optional HTTP Basic Auth credentials for private RSS feeds you manually add (stored locally on your device only).
- A local diagnostic log ring buffer, which never leaves your device unless you explicitly tap **Settings → Debug log** to export it.

You can export your data anytime via **Settings → Export OPML** or **Settings → Backup JSON**, and delete all local data by uninstalling the app or clearing app storage in Android settings.

## Network Requests Made Directly by Your Device

When you use Koanoto, your device communicates directly with third-party servers you choose:

- **Podcast RSS/Atom feeds & audio hosts:** When you follow a podcast, refresh feeds, stream, or download episodes, your phone connects directly to the podcast publisher's server (and its hosting/CDN provider). Those third-party servers receive standard HTTP request information such as your IP address and User-Agent (`Koanoto/1.0`), governed by each publisher's own privacy policy.
- **Podcast search (Apple iTunes & fyyd):** When you actively type a search in the **Discover** tab, your phone sends your search query directly to Apple's public iTunes Search API (`itunes.apple.com`) — and, only if exact results are sparse, to the public fyyd directory (`api.fyyd.de`) for typo recovery. Nothing is sent on startup or when browsing Discover without searching.

Koanoto never routes these requests through any developer-controlled proxy or server.

## Permissions

- **Internet & Network State:** To fetch RSS feeds, search podcasts, stream, download episodes, and respect your Wi-Fi-only auto-download preference.
- **Foreground Service (`FOREGROUND_SERVICE_MEDIA_PLAYBACK`):** To keep audio playing reliably when the screen is off or you switch apps, with lock-screen and Bluetooth controls.
- **Notifications (optional):** To display media playback controls and, only if you opt in per show, notify you of new episodes.
- **Receive Boot Completed:** Only to re-register the optional periodic background feed refresh job if you have turned it on in Settings (off by default).

## Children's Privacy

Koanoto is a general-audience podcast player that allows users to subscribe to external third-party RSS feeds. It is not directed at children under 13 and does not knowingly collect personal information from anyone.

## Changes to This Policy

If this privacy policy changes in a future release, the updated version will be published in this repository with an updated effective date.

## Contact

Questions or privacy inquiries can be opened via GitHub Issues at https://github.com/z1d0v/koanoto/issues.
