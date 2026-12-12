# <img src="docs/assets/orbin-mark-small.svg" width="28" height="28" alt="Orbin" /> Orbin

Privacy-focused, read-only **Android & iOS imageboard browser** built with Kotlin Multiplatform (`4chan` & `BBWChan`).

[Website](https://defuuls.github.io/Orbin/) · [Architecture](docs/architecture/README.md) · [Developer Guide](docs/wiki/Developer-Guide.md) · [Upgrade Summary](docs/upgrade-summary.md) · [iOS Build](docs/ios.md) · [Privacy](PRIVACY.md) · [Security](SECURITY.md) · [License](LICENSE)

**Current release:** [243 — Autunite](https://github.com/Defuuls/Orbin/releases/tag/v243-Autunite)

**What's new in 243:** Unified Violet Compose Multiplatform UI across all 10 screens on Android, iPhone, and iPad — including Home Feed, Boards, Catalog, Thread, Media Viewer, Immersive scroll, Search, Library, Settings, and First Run.

![Orbin on a violet ground, with the app icon and phones showing Home, a thread, and the image viewer](docs/assets/orbin-hero-screenshot.png)

## Interfaces

### Android (Material 3 Expressive)
- **Material 3 Expressive:** `MotionScheme.expressive()`, AMOLED pure-black mode, and timed night mode. Colour is violet only, type is Inter, and there is no custom colour, per-element font, or shareable theme.
- **6 Feed & Catalog View Modes:** `Cards`, `Full-height cards`, `Slides`, `Compact`, `Smaller cards`, and `List` across Home and Board catalogs, with 3-slot sequential post & reply swipes, long-press media peek, muted card autoplay, and *Share as image*.
- **Navigation, Threads & Media:** Sliding board drawer, `BoardAboutSheet`, adaptive bottom bar / rail, customizable FAB & More Actions (`Dim screen`), thread bottom comment-navigation bar (filters, unread jump, inline search, volume-key navigation, live refresh), and a gesture media viewer with details panel, tinted background, and one-finger zoom.

### iOS (Native SwiftUI Reader)
- **Native 5-Tab & iPad Split-View Shell:** `Posts`, `Boards`, `Library` (`Watched`, `Saved`, `History`, `Downloads`), `Search`, and `Settings` on iPhone, plus an adaptive `NavigationSplitView` sidebar, multi-column grid, `@SceneStorage` state restoration, and keyboard shortcuts (`j`/`k`, `Cmd-R`, `Cmd-L`, `Esc`) on iPad.
- **Jump Bar & Edge Swipe Gestures:** Board switcher (`Cmd-L` / title tap) with favorites and launch-board support, plus separate 4-slot short/long post & reply swipes, long-press context menus, and *Swipe Anywhere to Go Back*.
- **Threaded Replies & Gesture Media Viewer:** Colored indent bars, tap/swipe-to-collapse branches, Jump button, quote previews, horizontal drag-to-scrub videos, and one-handed double-tap + drag zoom—all routed through Orbin's shared Kotlin networking and privacy bridge.

## Privacy & Security

- **Strictly read-only:** No posting, replying, voting, or user accounts.
- **Hardened networking & storage:** HTTPS-only, DNS-over-HTTPS, SQLCipher / Android Keystore encryption, iOS Data Protection, biometric app lock, zero telemetry, and no cloud backups.

## Quick Start

Requires **JDK 17+** (see [iOS Build](docs/ios.md) for Xcode):

```bash
./gradlew assembleDebug   # Build Android debug APK
bash scripts/check.sh     # Run all quality gates
```
