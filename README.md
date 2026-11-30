# <img src="docs/assets/orbin-icon-mark-small.svg" width="28" height="28" alt="Orbin" /> Orbin

Privacy-focused, read-only **Android & iOS imageboard browser** built with Kotlin Multiplatform (`4chan` & `BBWChan`).

[Website](https://defuuls.github.io/Orbin/) · [Architecture](docs/architecture/README.md) · [Developer Guide](docs/wiki/Developer-Guide.md) · [iOS Build](docs/ios.md) · [Privacy](PRIVACY.md) · [Security](SECURITY.md) · [License](LICENSE)

**Current release:** [226 — Andradite](https://github.com/Defuuls/Orbin/releases/tag/v226-Andradite)

**What's new in 226:** Sync for Reddit (Android 16 Material 3 Expressive) and Apollo for Reddit (iOS SwiftUI/UIKit) are now enabled by default.

![Orbin side-by-side: Sync for Reddit Material 3 Expressive on Android and Apollo for Reddit on iOS](docs/assets/orbin-hero-screenshot.svg)

## Platform-Native Experiences

### Android — Sync for Reddit (Android 16+ Material 3 Expressive)
- **Material 3 Expressive & Dynamic Color:** Wallpaper-extracted dynamic color (`dynamicDarkColorScheme` / `dynamicLightColorScheme`), `MotionScheme.expressive()`, system contrast awareness, full `surfaceContainer*` tonal hierarchy, and AMOLED pure-black mode.
- **6 Feed & Catalog View Modes:** `Cards`, `Full-height cards`, `Slides`, `Compact`, `Smaller cards`, and `List` across Home and Board catalogs.
- **Sync Navigation Chrome:** Discord-style sliding board drawer, adaptive bottom navigation bar / wide-screen navigation rail, rounded-square primary FAB with customizable long-press / More Actions sheet, and thread bottom comment-navigation bar (previous/next post, unread jump, collapse all, inline search).

### iOS — Apollo for Reddit (SwiftUI + UIKit)
- **Native 5-Tab Shell:** `Posts`, `Boards` (grouped Favorites & All Boards), `Library`, `Search`, and `Settings` with SF Symbol icon badges and `SFSafariViewController` Reader mode links.
- **Title-Tap Jump Bar & 4-Slot Swipe Gestures:** Fuzzy-search board switcher on title tap, plus customizable Short/Long Left & Right swipes (`Watch`, `Save`, `Hide`, `Collapse`, `Share`, `Open board`) with Taptic Engine haptics.
- **Threaded Comments & Gesture Media Viewer:** `Rainbow`, `Ocean`, `Forest`, and `Monochrome` indent bars, tap/swipe-to-collapse branches, draggable Jump button, Select Mode text copy, horizontal drag-to-scrub videos, and one-handed double-tap + drag zoom.

## Privacy & Security

- **Strictly read-only:** No posting, replying, voting, or user accounts.
- **Hardened networking & storage:** HTTPS-only, DNS-over-HTTPS, SQLCipher / Android Keystore encryption, iOS Data Protection, biometric app lock, zero telemetry, and no cloud backups.

## Quick Start

Requires **JDK 17+** (see [iOS Build](docs/ios.md) for Xcode):

```bash
./gradlew assembleDebug   # Build Android debug APK
bash scripts/check.sh     # Run all quality gates
```
