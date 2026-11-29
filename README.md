# <img src="docs/assets/orbin-icon-mark-small.svg" width="28" height="28" alt="Orbin" /> Orbin

Privacy-focused, read-only **Android & iOS imageboard browser** built with Kotlin Multiplatform and Compose Multiplatform.

[Website](https://defuuls.github.io/Orbin/) · [Architecture](docs/architecture/README.md) · [Developer Guide](docs/wiki/Developer-Guide.md) · [iOS Build](docs/ios.md) · [Privacy](PRIVACY.md) · [Security](SECURITY.md) · [License](LICENSE)

**Current release:** [225 — Andesine](https://github.com/Defuuls/Orbin/releases/tag/v225-Andesine)

**What's new in 225:** Opt-in platform-native Sync for Reddit (Android 16 Material 3 Expressive) and Apollo for Reddit (iOS SwiftUI/UIKit) UI modes.

## Orbin Plus

**Orbin Plus** is the unified interface across Android, iPhone, and iPad:

- **Multi-tab threads & adaptive layout:** Switch between open threads in one tap via the thread tab bar, with adaptive two-pane browsing on tablets and foldables.
- **Fast thread & reply navigation:** Tap the thread title to jump to the top, long-press to jump to the bottom, and step through reply chains with `Prev` / `Next` controls.
- **RegEx post filtering & highlighting:** Hide or highlight posts by text, name, tripcode, or country using plain keywords or regular expressions.
- **Fullscreen media & 2× hold-to-speed:** Swipeable media gallery with Coil 3 images, Media3 / AVPlayer / WebM playback, and press-and-hold for 2× video speed.

## Features

- **Read-only browsing:** Combined multi-site feed, board directories, List/Grid/Card catalogs, and adaptive two-pane layout (`4chan` & `BBWChan`).
- **Thread & media reader:** Posts, Files, and Card views, multi-tab thread switcher, inline quote expansion, reply-chain stepping, and swipe gallery.
- **Privacy & security:** HTTPS-only, DNS-over-HTTPS, SQLCipher/Keystore encryption on Android, Data Protection on iOS, biometric lock, zero telemetry, no cloud backups.
- **Design:** Orbin Plus unified interface, Light/Dark/AMOLED themes, system text sizing, and adaptive tablet navigation.

## Quick Start

Requires **JDK 17+** (see [iOS Build](docs/ios.md) for Xcode):

```bash
./gradlew assembleDebug   # Build Android debug APK
bash scripts/check.sh     # Run all quality gates
```
