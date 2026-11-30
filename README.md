# <img src="docs/assets/orbin-icon-mark-small.svg" width="28" height="28" alt="Orbin" /> Orbin

Privacy-focused, read-only **Android & iOS imageboard browser** built with Kotlin Multiplatform (`4chan` & `BBWChan`).

[Website](https://defuuls.github.io/Orbin/) · [Architecture](docs/architecture/README.md) · [Developer Guide](docs/wiki/Developer-Guide.md) · [iOS Build](docs/ios.md) · [Privacy](PRIVACY.md) · [Security](SECURITY.md) · [License](LICENSE)

**Current release:** [228 — Anhydrite](https://github.com/Defuuls/Orbin/releases/tag/v228-Anhydrite)

**What's new in 228:** Android reply swipes, live refresh, volume-key navigation, Sync-style reader settings, media viewer details and iOS Jump Bar.

![Orbin on Android and iOS, side by side](docs/assets/orbin-hero-screenshot.svg)

## Interfaces

### Android (Material 3 Expressive)
- **Material 3 Expressive & Dynamic Color:** Wallpaper-extracted dynamic color (`dynamicDarkColorScheme` / `dynamicLightColorScheme`), `MotionScheme.expressive()`, system contrast awareness, full `surfaceContainer*` tonal hierarchy, and AMOLED pure-black mode.
- **6 Feed & Catalog View Modes:** `Cards`, `Full-height cards`, `Slides`, `Compact`, `Smaller cards`, and `List` across Home and Board catalogs.
- **Navigation Chrome:** Sliding board drawer, adaptive bottom navigation bar / wide-screen navigation rail, rounded-square primary FAB with customizable long-press / More Actions sheet, and thread bottom comment-navigation bar (previous/next post, unread jump, collapse all, inline search).

### iOS (native reader, in progress)
The native SwiftUI reader is off by default while it is completed; turn it on in Settings → Appearance → Native iOS reader. It draws in Swift and leaves fetching to Orbin's shared code, so it keeps the same encrypted DNS, media policy, link rule and app lock as the default reader.
- **Native 5-Tab Shell:** `Posts`, `Boards` (grouped Favorites & All Boards), `Library`, `Search`, and `Settings`.
- **Title-Tap Jump Bar & 4-Slot Swipe Gestures:** Board switcher on title tap, plus customizable Short/Long Left & Right swipes (`Watch`, `Save`, `Hide`, `Collapse`, `Share`, `Open board`) with haptics.
- **Threaded Replies & Gesture Media Viewer:** colored indent bars, tap/swipe-to-collapse branches, a Jump button, text selection, horizontal drag-to-scrub videos, and one-handed double-tap + drag zoom.

## Privacy & Security

- **Strictly read-only:** No posting, replying, voting, or user accounts.
- **Hardened networking & storage:** HTTPS-only, DNS-over-HTTPS, SQLCipher / Android Keystore encryption, iOS Data Protection, biometric app lock, zero telemetry, and no cloud backups.

## Quick Start

Requires **JDK 17+** (see [iOS Build](docs/ios.md) for Xcode):

```bash
./gradlew assembleDebug   # Build Android debug APK
bash scripts/check.sh     # Run all quality gates
```
