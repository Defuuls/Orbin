# Orbin Interface & Feature Parity Upgrade Summary (`v226` – `v229`)

This document summarizes the complete Android and iOS interface redesign, shared Kotlin Multiplatform (KMP) architecture upgrades, and feature parity work completed across releases **`226-Andradite`** through **`229-Ankerite`**.

---

## Architecture & Core Principles

- **Platform-Native Interaction Models:** Android implements a Material 3 Expressive reader (`ui-sync`), and iOS implements a native SwiftUI/UIKit reader (`iosApp/Orbin/NativeReader/`) backed by shared KMP presentation models (`app-ios`).
- **Strictly Read-Only & Privacy-First:** No posting, voting, or user accounts. All network requests, image loading, video/WebM streaming, downloads, and link handling route through Orbin's hardened networking (HTTPS-only, DNS-over-HTTPS / Strict DNS), encrypted storage, biometric app lock, and screen privacy cover.
- **Shared Presentation & Gesture Models:**
  - `core:model` (`SwipeActions.kt`, `AndroidReaderSettings.kt`, `ThreadReading.kt`, `MediaPreload.kt`, `NightSchedule.kt`, `CardAutoplay.kt`)
  - `app-ios` (`NativeReaderController.kt`, `NativeSettingsController.kt`, `NativeGestureController.kt`, `NativeJumpBar.kt`, `NativeFeedFiltering.kt`, `NativeReaderPresentation.kt`, `NativeReaderSwipes.kt`, `NativeReaderText.kt`, `NativeUiBridge.kt`)

---

## Completed Work by Phase & Release

### 1. Foundation, Default Cutover & Privacy Guardrails (`v226` – `v227`, Phase 1)
- **Sole Android UI (`#968`, `#971`, `#973`, `#969`, `#972`):** Replaced legacy navigation (`OrbinAdaptiveNavigation` / `OrbinSideBar`) with `SyncFeedShell`, sliding board drawer, adaptive bottom bar / navigation rail, feed switcher dropdown, and More Actions sheet; updated Roborazzi screenshot baselines and Compose UI/instrumentation tests.
- **Native iOS Reader & Bridge (`#967`, `#970`, `#974`, `#975`, `#976`, `#981`):**
  - Built `NativeUiBridge.kt` in `app-ios` so Swift fetches nothing directly: images use `OrbinRemoteImage`, video uses `SystemMediaPolicy` (with local staging under Strict DNS), WebM uses the in-memory store, saves go through `MediaDownloads` (respecting *Private saved files* and *Ask before saving to Photos*), and links open in Orbin's hardened browser.
  - Added the `native-networking` check to `scripts/validate_repo.py` to prevent direct `URLSession`, `AsyncImage`, `AVPlayer(url:)`, `SFSafariViewController`, `WKWebView`, or `openURL` usage in Swift.
  - Placed the biometric app lock and privacy cover in a dedicated top-level window covering all presented sheets, media viewers, and in-app browsers.
  - Applied content filters, sticky-thread rules, and NSFW hiding to the native iOS feed.
- **Documentation & Hero Assets (`#1093`):** Refreshed `README.md` and the marketing images (`docs/assets/orbin-hero-screenshot.png`, `docs/assets/orbin-thread-screenshot.png`).

### 2. Android Material 3 Expressive Reader Parity (`v227` – `v229`, Phase 2)
- **Feed & Post Cards (`#980`, `#982`, `#986`, `#977`):**
  - 6 view modes (`Cards`, `Full-height cards`, `Slides`, `Compact`, `Smaller cards`, `List`) with per-mode layout customization.
  - Sequential 3-slot right-swipe actions (`Watch`, `Save`, `Hide`, `Share`, `Open media`) with optional haptic vibration, plus standalone swipe-left-to-hide.
  - Long-press action menu ordered by swipe preferences, long-press media peek, muted card autoplay (`Always`, `Wi-Fi only`, `Never`), mark-read-on-scroll, sticky/closed/archived status marks, board icons on slides, and *Share as image*.
- **Navigation, Chrome & Look (`#982`, `#994`):**
  - Hide-bars-on-scroll, tap-`Posts`-to-scroll-top, optional Back-opens-drawer on Home, and a `Dim screen` tile in More Actions.
  - Added `BoardAboutSheet` on Android boards (`#994`) and expanded `SyncNavigation` / `SyncFabAndMoreSheet`.
  - Timed night mode schedule, custom accent color picker (`ColorPickerDialog`), per-element open-licence fonts (`Default`, `Condensed`, `Serif`, `Monospace`), and theme save/share/import (`ThemeSharing`).
- **Threads & Replies (`#991`, `#994`):**
  - Reply swipes (`SwipeSettings.replies`), new-reply highlighting with toggle, OP badges, colorful per-depth thread indent guides, reply filters (OP-only / new-only), inline quote previews, volume-key navigation, live thread refresh, and refined `SwipeToReturn` gesture handling.
- **Media Viewer & Preloading (`#987`):**
  - Swipe-up/tap `Details` handle (filename, format, size, position), color-tinted media background, one-finger double-tap + drag zoom, pinch-zoomable video clips, and separate preload controls for thumbnails, full images, and clips.
- **Reader Settings (`#989`):**
  - Added the full suite of Sync-style reader preferences under `android_reader_settings` (General, Feed layout, Posts, Filters, History, Link handling, and Animations), backed by `SettingsStore` and `SettingsIndexTest`.

### 3. iOS Native Reader & iPad Cutover (`v227` – `v229`, Phases 3 & 4)
- **Shared Kotlin Presentation & Settings (`#978`, `#979`, `#990`):**
  - Moved feed, board list, thread reply nesting, relative timestamps, new-reply marks, and rich post body parsing (quote jumps, greentext, spoilers, links) into shared Kotlin models with host tests.
  - Wired shared Orbin settings directly into the native iOS Settings tab.
- **Gestures, Jump Bar & Media (`#990`, `#994`):**
  - Separate post and reply edge swipes (short/long on both edges with colored backgrounds), long-press context menus with preview, *Swipe Anywhere to Go Back*, status-bar tap to scroll to top and back, and the Jump Bar (`Home`, `All`, favorites, board-code jump, launch board, `Cmd-L`).
  - Enhanced `NativeMediaViewer` and `NativeThreadView` parity (`#994`).
- **iPad Layout & Default Cutover (`#994`, `#995`):**
  - Added iPad `NavigationSplitView` sidebar layout, adaptive multi-column grid, keyboard shortcuts (`j`/`k`, `Cmd-R`, `Cmd-L`, `Esc`), and `@SceneStorage` thread selection restoration (with `Binding<NativeTab?>` fix in `#995`).
  - Enabled the native iOS reader by default (`usePlatformNativeUi = true` in `core:model` and `SettingsStore`).

---

## Releases Shipped
- **`v226-Andradite`** (`versionCode 244`): Platform-native UI defaults and reactive iOS switcher.
- **`v227-Anglesite`** (`versionCode 245`): Android post swipes, look/theme sharing, and Phase 1 iOS privacy bridge.
- **`v228-Anhydrite`** (`versionCode 246`): Android reply swipes, live refresh, volume keys, full reader settings, media details, and iOS Jump Bar/gestures.
- **`v229-Ankerite`** (`versionCode 247`): iPad `NavigationSplitView`, `BoardAboutSheet`, `SwipeToReturn` refinements, iOS media/thread parity, and default native reader cutover.
- **`v230-Anorthite`** (`versionCode 248`, PRs `#999`–`#1007`): Removed legacy iOS Compose fallback & toggle; added Apollo-style grouped iOS Settings hierarchy, Large Cards feed mode, live Theme/AMOLED/Accent/Text Size application, `Choose Boards` empty-Home prompt, local-only iOS pasteboard, Android Sync M3 fullscreen media viewer with working mute/speed feedback pill & Strict DNS reverse-image-search gating, and `REMAINING_PHASE3.md` cleanup.
- **`v231-Anthophyllite`** (`versionCode 249`, PRs `#1009`, `#1011`, `#1012`, `#1013`): Persisted iOS display preferences in `SettingsStore` for backup/iCloud sync (`#1009`), fixed `KotlinBoolean` `.boolValue` interop for TestFlight builds (`#1011`), populated iOS Home from starred boards and updated native first-run smoke tests (`#1013`), and completed full-repo security and privacy hardening across Strict DNS, clipboard, history privacy, storage protection, and CI workflows (`#1012`).
- **`v232-Apatite`** (`versionCode 250`, PRs `#1016`–`#1019`): Exposed iCloud Sync and JSON Backup in iOS **Settings → Data & Storage** (`#1017`), fixed iOS video maximize/ellipses cutoff, added vertical media scrolling and thread thumbnails (`#1018`), added center-snap fling to Android **Full-height cards** (`#1019`), and split `Deploy Pages` into `build`/`deploy` jobs (`#1016`).
