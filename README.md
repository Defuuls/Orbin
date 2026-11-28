# <img src="docs/assets/orbin-icon-mark-small.svg" width="28" height="28" alt="Orbin" /> Orbin

Privacy-focused, read-only **Android & iOS imageboard browser** built with Kotlin Multiplatform and Compose Multiplatform.

[Website](https://defuuls.github.io/Orbin/) · [Architecture](docs/architecture/README.md) · [Developer Guide](docs/wiki/Developer-Guide.md) · [iOS Build](docs/ios.md) · [Privacy](PRIVACY.md) · [Security](SECURITY.md) · [License](LICENSE)

**Current release:** [223 — Anatase](https://github.com/Defuuls/Orbin/releases/tag/v223-Anatase)

**What's new in 223:** Orbin-Pulse arrives as an opt-in single-stream interface on Android, iPhone, and iPad.

## Orbin-Pulse (New UI)

**Orbin-Pulse** is the new opt-in single-stream interface for Android, iPhone, and iPad (enable via **Settings → Interface → Pulse**):

- **Single-stream reading:** A calm, plain-line feed and thread view with no cards or persistent bars — long-press anywhere (or tap **Menu**) for centered controls and a command palette.
- **In-stream lenses & link clipping:** Switch between Home, Watched, Feeds, Saved, History, and Clips, clip links directly from post text or threads, and export clips as plain text or Markdown.
- **Inline & fullscreen media:** Posts show inline previews (honouring spoiler/NSFW/violent-media covers and data saver) and open a swipeable fullscreen viewer.

## Features

- **Read-only browsing:** Combined multi-site feed, board directories, List/Grid/Card catalogs, and adaptive two-pane layout (`4chan` & `BBWChan`).
- **Thread & media reader:** Posts, Files, and Card views, inline quote expansion, backlinks, Coil 3 images, Media3 / AVPlayer video, and swipe gallery.
- **Privacy & security:** HTTPS-only, DNS-over-HTTPS, SQLCipher/Keystore encryption on Android, Data Protection on iOS, biometric lock, zero telemetry, no cloud backups.
- **Design:** Coral (default) and Orbin-Pulse (experimental) interfaces, Light/Dark/AMOLED themes, system text sizing, and adaptive tablet navigation.

## Quick Start

Requires **JDK 17+** (see [iOS Build](docs/ios.md) for Xcode):

```bash
./gradlew assembleDebug   # Build Android debug APK
bash scripts/check.sh     # Run all quality gates
```
