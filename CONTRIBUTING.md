# Contributing to Koanoto

Bug reports, feed-parsing edge cases, and clean pull requests are welcome.

## Design Guardrails

Koanoto is intentionally small, calm, and local-first. Before proposing a feature, check that it fits these principles:

- **Zero accounts, zero cloud sync, zero ads, zero telemetry.** Everything lives in SQLite and local files on the phone.
- **Every episode is a conscious decision.** No algorithmic feeds, no auto-advancing "Up Next" autopilot, and no unread-count anxiety badges.
- **Minimal visual clutter.** Keep the 4-tab layout (`Inbox · Saved · Subs · Discover`), the disciplined typography scale (`12sp` minimum), and both **OLED Dark** and **Washi Light** themes readable and cohesive.
- **Clean-room MIT code.** Do not copy GPL or proprietary code from other podcast players.

## Development Setup

Requires **JDK 17** and **Android SDK 35**:

```bash
# Run JVM unit tests (RSS/Atom, rich show notes, feed deduplication, OPML, backup)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug

# Build R8-minified release APK + release lint
./gradlew :app:assembleRelease
```

## Pull Request Checklist

- Unit tests pass (`./gradlew testDebugUnitTest`) and new parser/model logic includes tests in `app/src/test/java/com/koanoto/app/PodcastCoreTest.kt`.
- Release build and lint pass with zero errors (`./gradlew :app:assembleRelease`).
- UI changes look clean in both **OLED Dark** and **Washi Light** modes.
- Keep commits focused and update `CHANGELOG.md` for user-visible changes.
