# Security Policy

## Privacy & Network Footprint

Koanoto is a strictly local-first Android application:

- **No accounts, analytics, crash-reporting SDKs, or advertising trackers.**
- **Network requests** are made only to:
  1. Podcast RSS/Atom feed URLs and episode audio/artwork URLs you explicitly follow or preview.
  2. Apple's public iTunes Search & Lookup API (`itunes.apple.com`) when you open **Discover** or search for shows.
- **Private RSS credentials** (optional HTTP Basic Auth) are stored locally in the app's private SQLite database inside Android's sandboxed app storage and are never included in OPML or JSON exports.

## Reporting a Vulnerability

If you discover a security issue (for example, an XML/RSS parser vulnerability, unsafe intent handling, or credential leak), please report it privately via GitHub Security Advisories on this repository rather than opening a public issue.

Include the Koanoto version, reproduction steps (or a sanitized sample feed/intent), and expected impact. We will acknowledge reports promptly and release a fix before public disclosure.
