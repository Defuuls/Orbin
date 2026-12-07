# Redesign plan: one GUI on Android, iPhone and iPad

Status: approved plan, not started. Supersedes the per-platform parity plan in
[redesign-status.md](redesign-status.md) (Sync-style Android, Apollo-style SwiftUI iOS).

## Goal

One user interface, written once in Compose Multiplatform, shipped on Android, iPhone and iPad,
with a new visual identity built from the new app icon. One presentation layer, one design system,
one navigation graph, and the same behaviour on every platform. Orbin's rules don't change:
encrypted DNS for every request, Strict DNS gating of the system players, the link rule and the
hardened in-app browser, App lock and the privacy screen over everything, read-only, and no new
runtime libraries.

## Decisions

Reviewed section by section (architecture, code, tests, performance) and approved.

| # | Decision |
|---|---|
| A1 | One shared `:presentation` module: a KMP `ViewModel` per screen (`androidx.lifecycle` 2.11, already a dependency) exposing `StateFlow<ScreenState>` and intents. Replaces the 16 Hilt ViewModels in `feature/*` and the iOS presenters in `app-ios` (`NativeReaderController`, `NativeReaderPresentation`, `NativeSettings`…). |
| A2 | A new `:ui` Compose Multiplatform module with a new design system and every screen. Both apps switch screen by screen behind a build flag; `ui-next`, `ui-sync` and the SwiftUI reader are deleted at the end. |
| A3 | `SharedGraph` (manual DI, already exists) is the only composition root on both apps. Hilt goes; Android platform services (WorkManager, notifications) get small factories. Navigation is a small in-house typed navigator in common code (back stack, deep links, iPad and foldable split panes). No navigation library. |
| A4 | A `:platform` module with narrow `expect`/`actual` interfaces for the native islands: video (ExoPlayer; AVPlayer and the WebM page), the in-app browser, share/Photos, App lock and privacy cover, haptics, notifications. Embedded with `AndroidView`/`UIKitView`. Reuses `NativeUiBridge`, `media` and `SystemMediaPolicy`; the `native-networking` validation keeps covering every Swift and Kotlin entry point. |
| C1 | One declarative settings schema in `:presentation` (id, label resource, kind, getter/setter on `SettingsRepository`, section, platform availability) rendered by one Settings screen. Replaces `NextSettingsRegistry`, `AndroidReaderSettingsRows`, `PlaybackSettingsRows`, `ReaderSettings` and the Swift settings sections. |
| C2 | Structure rules for `:ui` and `:presentation`, enforced by detekt from the first commit: a screen is a stateless `Content(state, onIntent)` plus small components; state lives only in the ViewModel; files stay at or under about 400 lines (`LargeClass`, `LongMethod`, `LongParameterList`). |
| C3 | One state model: `ScreenState<T>` = `Loading`, `Content(data, refreshing, partialFailures)`, `Empty(reason)` or `Failed(UiError)`. One `UiError` maps `DataError` and `BrowserFailureCause` to user copy in resources, including the encrypted-DNS hint. Shared `LoadingState`, `EmptyState` and `ErrorState(retry)` components. No screen is ever blank without a reason. |
| C4 | Neutral names in new code (`FeedScreen`, `ThreadViewModel`; no `Sync*`, `Apollo*`, `Next*` or `Native*`). Stored setting keys keep their strings. Docs change in the same PR as the code (PR template rule). Old stacks are deleted in Phase 4 against a checklist. |
| T1 | ViewModel tests live in `:presentation` `commonTest` and run on the JVM and the iOS simulator. Every intent and state transition has a test, using fakes from `core:testing`. No coverage plugin; the test-per-intent rule is the gate. |
| T2 | Roborazzi screenshots of every `:ui` screen at phone, tablet and foldable sizes, in light, dark and AMOLED, and at the largest font. Realistic fixtures: wide, tall and missing images; covered and spoiler media; videos; very long titles; empty, failed and partial loads. Compose interaction tests for tap-to-play, swipes, the cover reveal, back navigation, and the immersive scroll's vertical and horizontal paging, autoplay rules and cover. A small XCUITest renders the same fixtures on iOS. |
| T3 | Determinism: test dispatchers and fake clocks; event-based waits instead of timeouts; UI assertions only on bundled fixtures (the live first-run test smoke-checks and skips on an outage). Flaky tests are fixed, never skipped or retried. |
| T4 | Characterization first: before a screen migrates, its existing behaviour tests (feature ViewModel and iOS host tests) are ported to the new ViewModel and pass. The PR template's migration checklist covers behaviours listed, tests ported, both apps on the new screen behind the flag, and screenshots reviewed. |
| P1 | Performance budgets, measured on an iPhone with ProMotion, an iPad and a mid-range Android phone: at least 99% of frames on time while scrolling (at 120 Hz where supported); cold start to the first shell under 1.5 s; memory on a 1,000-reply thread under 300 MB; in the immersive card scroll, the next video starts within 300 ms of a swipe on Wi-Fi and memory stays flat across 100 swipes. Phase 0 proves them before any migration. |
| P2 | One image pipeline: Coil 3 (already multiplatform) in `:ui` on both platforms, through the app's encrypted-DNS client (`coil-network-ktor3` on iOS, OkHttp with DoH on Android). Decode is sized to the view; cache limits are set per device class; sharp previews follow `shouldLoadSharpPreview`; covered media never requests its image. One `MediaImage` component sizes its box first and lays the image over it. |
| P3 | List rules: lazy lists with stable keys and `contentType`; UI state built off the main thread (reusing `core:reader`); immutable state (`kotlinx.immutable`); at most one active video player, from a reuse pool; the Compose compiler stability report in CI. |
| P4 | One static iOS framework with release optimizations; size tracked per release (budget: no more than +15% over today). Android baseline profiles regenerated for the new journeys (`ReaderJourneys`). iOS startup measured in the simulator job. iOS CI time cut by moving logic tests to the JVM and caching the Kotlin/Native compiler. |

## Target architecture

```
:core:model  :domain  :data  :storage  :network  :provider:*  :media    unchanged, already shared
:core:graph     SharedGraph: the only composition root
:presentation   NEW  ViewModels, ScreenState, UiError, settings schema, navigator
:ui             NEW  design system (tokens, type, components) and every screen
:platform       NEW  expect/actual native islands (video, browser, share, lock, haptics, notifications)
:app            Android host: Activity, splash, WorkManager, notification channels
iosApp          iOS host: one UIViewController hosting :ui, lock and privacy windows, app lifecycle
```

Dependency rule: `:ui` → `:presentation` → `domain`/`core:*`. `:ui` never touches repositories;
`:presentation` never imports Compose UI. `:platform` is reached only through interfaces that
`:presentation` declares.

## Design system

Built from the new app icon: deep violet-to-navy grounds, violet-to-cyan accents, and glow used
only to show focus and the active item.

- **Themes:** light, dark and AMOLED, plus the user's accent choice. Dark is the reference.
- **Tokens:** colour, type scale, spacing (4 pt grid), radii, elevation and glow, motion durations.
  Defined once in `:ui` and documented in `docs/design-system/`.
- **Type:** an open-licence variable font shipped as a resource, with in-app text size on top of the system size.
- **Components:** `MediaImage` (fixed box, covered state, play badge), `PostCard` (card, compact,
  grid variants), `ReplyRow` (nesting, swipe actions, new-reply mark), `ScreenState` views, top bar,
  bottom and side navigation, sheets, the Jump Bar, the settings rows, and the media viewer chrome.
- **One interaction model on every platform:** swipe actions on posts and replies (from
  `SwipeSettings`), long-press menus, the Jump Bar, tap anywhere on a video thumbnail to play, the
  edge swipe back, and the status-bar/top-bar tap to scroll to top. Platform conventions that users
  expect (iOS edge-swipe back, Android predictive back, system share sheets) stay native.
- **Adaptive layouts:** compact (phone), medium (foldable, small tablet) and expanded (iPad,
  tablet) window classes. Expanded uses a sidebar with list and detail side by side.

## Immersive card scroll

A full-screen feed mode, like reels and stories, offered next to the card, compact and grid
layouts of every feed (Home, a board, All, search results, Library).

- **One post per screen, media edge to edge.** The title, board, reply count and actions sit in
  an overlay along the bottom, and fade on tap.
- **Swipe up and down between threads** (reels); **swipe left and right between the files of the
  thread on screen** (stories), with a segmented progress bar at the top for threads with
  several files.
- **Video** plays muted on arrival when the autoplay setting allows it (Always, Wi-Fi only,
  Never), loops, and pauses when it leaves the screen; tap to pause, hold for 2x, tap the speaker
  to unmute. Images show sized to fit, with pinch to zoom. Stories advance on their own only for
  images and GIFs, and only when the reader turns that on.
- **Actions** from the overlay and the same swipe and long-press menus as other layouts: open the
  thread, watch, save, share, hide, save the file.
- **Orbin's rules apply unchanged:** covered media (spoiler, violent, NSFW cover) shows the cover
  until revealed and never autoplays; Strict DNS and the system-player policy decide how video
  plays; the permanent filter and the reader's filters decide what appears; text-only threads
  show as a full-screen text card.
- **Built from existing parts:** the feed's `ScreenState` and paging from the Feed ViewModel, the
  media viewer's player and `MediaImage` from `:platform` and `:ui`, and one active player from the
  reuse pool. Only the current item and one item each side are loaded or decoded; data saver and
  metered networks load only the current item.
- **iPad and foldables:** the immersive column stays phone-shaped and centred, with the thread's
  replies in a side panel in the expanded layout.
- **Accessibility:** every gesture also has a button (next, previous, pause), VoiceOver and
  TalkBack read the overlay, and Reduce Motion turns off auto-advance and transitions.

## Phases

Each phase ends with its exit criteria met, a green CI including both iOS jobs, and a release.

### Phase 0: spike and budgets (gate)
- Prototype Feed, Thread, the media viewer and the immersive card scroll in `:ui` with real
  fixtures, hosted in both apps. The immersive scroll is the heaviest case: full-screen video
  pages swiped quickly, with preloading.
- The iOS video viewer as a `UIKitView` inside a Compose pager: gestures, hold-for-2x, mute and
  unmute, the lock window above it.
- Coil 3 on iOS through the encrypted-DNS client; the `native-networking` check extended to it.
- **Exit:** every P1 budget met on the reference devices, measured and written down. If iOS misses
  a budget, stop and re-decide (for example a native list island) before Phase 1.

### Phase 1: foundations
- `:ui` design system (tokens, themes, type, components) with screenshot tests.
- `:presentation`: `ScreenState`, `UiError`, the navigator, the settings schema.
- `:platform` interfaces and both implementations.
- App shells: `SharedGraph` as the root on Android (Hilt removed) and iOS; one `UIViewController` host
  with the lock and privacy windows; the build flag that picks the old or new screen per destination.
- **Exit:** both apps launch into the new shell with old screens still behind the flag; nothing
  user-visible changes yet.

### Phase 2: screens, one PR each, in this order
1. **Feed** (Home and board feeds; card, compact and grid layouts)
2. **Thread** (nesting, swipes, jump button, new replies, quotes)
3. **Media viewer** (pager, video, covers, save and share)
4. **Immersive card scroll** (built on the Feed ViewModel and the media viewer's player)
5. **Boards and catalog**
6. **Search**
7. **Library** (watched, saved, history, downloads)
8. **Settings** (the declarative schema)
9. **Onboarding and first run** (fixes the iOS first run left by #999)

For every screen: characterization tests ported (T4), a ViewModel with a test per intent (T1),
screenshots and interaction tests (T2), budgets re-measured, then the flag flipped on both apps and
released.

### Phase 3: iPad and foldables
- Expanded layouts: sidebar, list and detail side by side, keyboard shortcuts (`j`/`k`, `⌘R`,
  `⌘L`, `Esc`), pointer hover, multi-window and state restoration.
- **Exit:** verified on an iPad and a foldable; screenshots at every window class.

### Phase 4: delete the old stacks and release
- Remove `ui-sync`, `ui-next`, the `feature/*` screens and Hilt ViewModels, the SwiftUI reader
  (`iosApp/Orbin/NativeReader`), the iOS presenters in `app-ios`, and the build flag.
- Remove dead resources and update docs (`ios.md`, `brand.md`, `launcher-icons.md`, this plan).
- Move the notification icon and site favicon to the new mark.
- **Exit:** no `Sync*`, `Apollo*`, `Next*` or `Native*` screen code left; app size and startup
  within P4 budgets; release.

## Deletion checklist (Phase 4)

- [ ] `ui-sync` module
- [ ] `ui-next` module (anything still needed moved into `:ui` first)
- [ ] `feature/*` screens, ViewModels and their Hilt modules; Hilt itself
- [ ] `iosApp/Orbin/NativeReader/*` Swift screens
- [ ] `app-ios` iOS presenters (`NativeReaderController`, `NativeReaderPresentation`, `NativeSettings`, `NativeJumpBar`, `NativeLoads`…)
- [ ] Settings registries (`NextSettingsRegistry`, `AndroidReaderSettingsRows`, `PlaybackSettingsRows`, `ReaderSettings`)
- [ ] The per-screen build flag
- [ ] Unused resources, strings and fixtures
- [ ] Docs describing the old stacks

## Risks

| Risk | Mitigation |
|---|---|
| Compose on iOS misses the 120 Hz budget | Phase 0 gate; native list islands as the fallback, decided before any migration |
| Video and gesture interop inside Compose on iOS | Spiked in Phase 0; the viewer stays a native island behind `:platform` |
| Behaviour lost during migration | Characterization tests before each screen; the flag allows rollback per screen |
| iOS image loading bypasses encrypted DNS | Coil goes through the app's client only; the `native-networking` check fails the build otherwise |
| Long-lived branches colliding with other sessions | One screen per PR, merged quickly behind the flag |
| App size and startup grow | P4 budgets tracked per release |

## Out of scope

Unchanged from the previous plan: push notifications and read-state sync (need a server), text
from images (needs a new library), posting, voting, accounts, inbox and moderation (Orbin is
read-only), and any third-party branding.
