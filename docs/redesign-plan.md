# Redesign plan: one GUI on Android, iPhone and iPad

Status: approved plan; Phase 0 done, Phases 1 to 4 handed over (see
[redesign-handoff.md](redesign-handoff.md)). Supersedes the per-platform parity plan
(Sync-style Android, Apollo-style SwiftUI iOS).

## Goal

One user interface, written once in Compose Multiplatform, shipped on Android, iPhone and iPad,
with a new visual identity built from the new app icon. One presentation layer, one design system,
one navigation graph, and the same behaviour on every platform. Orbin's rules don't change:
encrypted DNS for every request, Strict DNS gating of the system players and of links, the link
rule (links open in the system browser), App lock and the privacy screen over everything,
read-only, and no new runtime libraries.

## Decisions

Reviewed section by section (architecture, code, tests, performance) and approved.

| # | Decision |
|---|---|
| A1 | One shared `:presentation` module: a KMP `ViewModel` per screen (`androidx.lifecycle` 2.11, already a dependency) exposing `StateFlow<ScreenState>` and intents. Replaces the 17 Hilt ViewModels in `feature/*` and 2 more in `:app` (`MainViewModel`, `ThreadCollectionsViewModel`), and the iOS presenters in `app-ios` (`NativeReaderController`, `NativeReaderPresentation`, `NativeSettings`…). |
| A2 | A new `:ui` Compose Multiplatform module with a new design system and every screen. Both apps switch screen by screen behind a build flag; `ui-next`, `ui-sync` and the SwiftUI reader are deleted at the end. |
| A3 | `SharedGraph` is the only composition root on both apps, wired by hand (A5). Hilt goes; Android platform services (WorkManager, notifications) get small factories. Navigation is a small in-house typed navigator in common code (back stack, deep links, iPad and foldable split panes). No navigation library. |
| A4 | A `:platform` module with narrow `expect`/`actual` interfaces for the native islands that have no shared seam yet: `ShareSheet` (a file, text or a link) and `Clipboard` (copied text stays on the device and is marked sensitive), then `SaveToLibrary` (Photos on iOS, MediaStore on Android) with the media viewer that first needs it, and later video, whose interface is taken from the [video playback specification](media/video-playback-spec.md) when the clean-room integration lands. Downloading the file stays in `:media` and `app-ios`. Notifications already have one (`domain.ThreadNotifier`), haptics use Compose's `LocalHapticFeedback`, and the lock and privacy cover stay each platform's own window above the shell. Embedded with `AndroidView`/`UIKitView`. Reuses `NativeUiBridge`, `media` and `SystemMediaPolicy`; the `native-networking` validation keeps covering every Swift and Kotlin entry point. |
| A5 | kotlin-inject stays banned. `SharedGraph` (`core/graph/src/commonMain/kotlin/com/orbin/graph/SharedGraph.kt`) is manual constructor wiring. `createSharedGraph` keeps its signature. The `:core:graph` KSP plugin and the `kotlinInject`, `kotlin-inject-runtime`, and `kotlin-inject-compiler` entries are removed from `gradle/libs.versions.toml`. |
| C1 | One declarative settings schema in `:presentation` (id, label resource, kind, getter/setter on `SettingsRepository`, section, platform availability) rendered by one Settings screen. Replaces `NextSettingsRegistry`, `AndroidReaderSettingsRows`, `PlaybackSettingsRows`, `ReaderSettings` and the Swift settings sections. |
| C2 | Structure rules for `:ui` and `:presentation`, enforced by detekt from the first commit: a screen is a stateless `Content(state, onIntent)` plus small components; state lives only in the ViewModel; files stay at or under about 400 lines (`LargeClass`, `LongMethod`, `LongParameterList`). |
| C3 | One state model: `ScreenState<T>` = `Loading`, `Content(data, refreshing, partialFailures)`, `Empty(reason)` or `Failed(UiError)`. One `UiError` maps `DataError` and `BrowserFailureCause` to user copy in resources, including the encrypted-DNS hint. Shared `LoadingState`, `EmptyState` and `ErrorState(retry)` components. No screen is ever blank without a reason. |
| C4 | Neutral names in new code (`FeedScreen`, `ThreadViewModel`; no `Sync*`, `Apollo*`, `Next*` or `Native*`). Stored setting keys keep their strings. Docs change in the same PR as the code (PR template rule). Old stacks are deleted in Phase 4 against a checklist. |
| T1 | ViewModel tests live in `:presentation` `commonTest` and run on the JVM and the iOS simulator. Every intent and state transition has a test, using fakes from `core:testing`. No coverage plugin; the test-per-intent rule is the gate. |
| T2 | Roborazzi screenshots of every `:ui` screen at phone, tablet and foldable sizes, in light, dark and AMOLED, and at the largest font. Realistic fixtures: wide, tall and missing images; spoiler media; videos; very long titles; empty, failed and partial loads. Compose interaction tests for tap-to-play, swipes, the spoiler reveal, back navigation, and the immersive scroll's vertical and horizontal paging, autoplay rules and spoilers. A small XCUITest renders the same fixtures on iOS. |
| T3 | Determinism: test dispatchers and fake clocks; event-based waits instead of timeouts; UI assertions only on bundled fixtures (the live first-run test smoke-checks and skips on an outage). Flaky tests are fixed, never skipped or retried. |
| T4 | Characterization first: before a screen migrates, its existing behaviour tests (feature ViewModel and iOS host tests) are ported to the new ViewModel and pass. The PR template's migration checklist covers behaviours listed, tests ported, both apps on the new screen behind the flag, and screenshots reviewed. |
| P1 | Performance budgets, measured on an iPhone with ProMotion, an iPad and a flagship Android phone (a Pixel 10 Pro XL), the devices Orbin targets: at least 99% of frames on time while scrolling (at 120 Hz where supported); cold start to the first shell under 1.5 s; memory on a 1,000-reply thread under 300 MB; in the immersive card scroll, the next video starts within 300 ms of a swipe on Wi-Fi and memory stays flat across 100 swipes. Phase 0 proves them before any migration. |
| P2 | One image pipeline: Coil 3 (already multiplatform) in `:ui` on both platforms, through the app's encrypted-DNS client (`coil-network-ktor3` on iOS, OkHttp with DoH on Android). Decode is sized to the view; cache limits are set per device class; sharp previews follow `shouldLoadSharpPreview`; covered media never requests its image. One `MediaImage` component sizes its box first and lays the image over it. |
| P3 | List rules: lazy lists with stable keys and `contentType`; UI state built off the main thread (reusing `core:reader`); immutable state (`kotlinx.immutable`); at most one active video player, from a reuse pool; the Compose compiler stability report in CI. |
| P4 | One static iOS framework with release optimizations; size tracked per release. The first budget, no more than +15% over the pre-redesign app, was raised after Phase 0: Compose and Skia add about 24 MB to the iOS app, a one-time cost accepted for one shared UI (see Phase 0). Android baseline profiles regenerated for the new journeys (`ReaderJourneys`). iOS startup measured in the simulator job. iOS CI time cut by moving logic tests to the JVM and caching the Kotlin/Native compiler. |
| R1 | Post-filter patterns. `?` and `{0,1}` on a group are allowed. `+`, `*`, `{n,}` and `{n,m}` with m greater than 1 on a group that contains a repeat or an alternation are rejected, including through nested groups. Patterns the user already saved are never deleted from storage: matching skips a rejected one, and filtering PR 2's editor flags it with its `PostFilterPatternRejection` reason. |
| R2 | No archive screen shows `exception.message`. Every `DataError` maps to strings in `strings_archives.xml`. |

## Target architecture

```
:core:model  :domain  :data  :storage  :network  :provider:*  :media    unchanged, already shared
:core:graph     SharedGraph: the only composition root
:presentation   NEW  ViewModels, ScreenState, UiError, settings schema, navigator
:ui             NEW  design system (tokens, type, components) and every screen
:platform       NEW  native islands behind narrow interfaces (share, clipboard; saving and video later)
:app            Android host: Activity, splash, WorkManager, notification channels
iosApp          iOS host: one UIViewController hosting :ui, lock and privacy windows, app lifecycle
```

Dependency rule: `:ui` → `:presentation` → `domain`/`core:*`. `:ui` never touches repositories;
`:presentation` never imports Compose UI. `:platform` depends on no other project: `:presentation`
asks for a share or a copy as an effect, and the app shell hands it to `:platform`.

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
- **Orbin's rules apply unchanged:** a poster's spoiler shows the cover until revealed and never
  autoplays; Strict DNS and the system-player policy decide how video plays; the child-abuse
  filter and the reader's filters decide what appears; text-only threads show as a full-screen
  text card.
- **Built from existing parts:** the feed's `ScreenState` and paging from the Feed ViewModel, the
  media viewer's player and `MediaImage` from `:platform` and `:ui`, and one active player from the
  reuse pool. Only the current item and one item each side are loaded or decoded; data saver and
  metered networks load only the current item.
- **iPad and foldables:** the immersive column stays phone-shaped and centred, with the thread's
  replies in a side panel in the expanded layout.
- **Accessibility:** every gesture also has a button (next, previous, pause), VoiceOver and
  TalkBack read the overlay, and Reduce Motion turns off auto-advance and transitions.

## Feature inventory

Every feature below exists in the new GUI, once, on every platform. "Today" means it ships now on at
least one platform; "Backlog" means it was planned in the earlier parity plan and is built once here
instead of twice. The Phase 2 PR for each screen ticks its rows; nothing is deleted in Phase 4 while
a row is open.

### Feed (Home, boards, All)
- Today: card, compact and grid layouts; Home from followed **and starred** boards; All; sort
  (recent, most replies, most media); pull to refresh; sites loading in parallel, shown as each
  answers; per-site failure messages with Try again and the encrypted-DNS hint; Choose Boards on an
  empty Home; hide and unhide threads; hide read threads; watched, saved and unread marks; post
  swipes (sequential and edge sets from `SwipeSettings`, up to 3 ordered actions, vibration) and
  swipe left to hide; long-press menu led by the swipe actions; long-press to peek media; hide
  the bars on scroll; tap the tab to scroll to top; back opens the drawer (option); dim screen;
  tap anywhere on a video thumbnail to play it.
- [ ] New: the immersive card scroll. The rows are under Phase 2 step 4, and every one is open.
- Backlog: muted autoplay in cards (Always, Wi-Fi only, Never); mark read on scroll; sticky, closed
  and archived icons; board icons on rows; share a post as an image.

### Boards, catalog and navigation
- [x] Today: board directory per site with favourites. The shared screen is behind
  `ScreenFlags.BOARDS`, which is on, on Android and iOS. The Boards tab shows this screen.
  Opening a board opens the redesigned catalog on Android and iOS, because `ScreenFlags.CATALOG`
  is on. The previous directory and board screens stay in the app and are not shown.
- [ ] Released after a device check
- [x] Star a board from its catalog toolbar
- [x] Catalog header, two-column grid, sticky/closed badges and sort sheet (section 3 of the
  phase 2 spec). Sizes are existing tokens, gathered in `CatalogMetrics`
- [ ] Jump Bar (Home, All, favourites, type any board code and go, ⌘L, open on launch)
- [x] Board about sheet (intent; the catalog's visible sheet is the sort sheet)
- [x] Links open in the system browser; open a board in the browser
- [x] A board tap on the iOS redesigned list opens that board. Because `ScreenFlags.CATALOG` is
  on, it opens the catalog cover.
- [x] The iOS catalog opens a tapped thread. `NativeRootView` pushes it over the catalog cover.
  A wide window keeps the thread beside the list. `ScreenFlags.CATALOG` is on.
- [ ] Backlog: drawer with sections, reorderable favourites, most visited and A–Z search; long-press a
  board to open it on top; reorderable More Actions tiles; swipe from one thread to the next.

### Thread

The shared screen is behind `ScreenFlags.THREAD`, which is on for Android. iOS reads
`redesignThreadEnabled()`, which stays false until the clean-room iOS inline player lands. Depth uses the
muted reply rail from the design spec (one colour at every level), not the old depth colours.

- [x] Nested replies, the 2 dp muted rail, and collapse
- [x] Jump to the last seen post
- [x] New replies: 2 dp live edge and the NEW label
- [x] Rich bodies: greentext, quote links that jump, spoilers, web links
- [x] Text select mode
- [x] In-thread search
- [x] Watch, save, and share. Saving does not start a watch, and a watch is not deleted by removing a save
- [x] Reply swipes, the same actions as buttons, and the same actions as accessibility actions
- [x] Media taps open the existing viewer. One https video can also play inline when the host supplies the existing player. A covered spoiler does not play and does not request its image. iOS still opens the viewer until that player can be embedded
- [x] Jump button: tap for the next reply, long-press for the previous, and a previous button
- [x] OP label
- [x] New-count pill
- [x] Inline video players. The posts list elects one https video. Android plays it with the existing player and hands the playhead to the viewer. iOS keeps the thumbnail until the same player can be embedded
- [x] Files layout. Posts and Files switch from the overflow menu. Files is a grid in viewer order, with kind filters. A covered file does not request its image
- [x] Save page. Files offers it when the host can write the page. Android copies the zip into Downloads. iOS writes Orbin's folder and offers the share sheet
- [x] Auto-collapse per board. A thread on that board opens with each reply branch collapsed. The opening post stays open. Turning it off and on applies it again
- [x] Anchored branch collapse beyond unfolding a quote's parents. Collapse other replies keeps the path to the selected post open and folds every other branch
- [x] Quote previews and backlinks. A quote or backlink opens that post over the list when quote previews are on, and jumps when they are off. Backlinks are the posts that quote this one
- [x] OP-only and new-only filters. The opening post stays. OP only keeps the original poster's replies. New only keeps replies that arrived since the last visit
- [x] Volume-key navigation. On Android, volume down moves to the next post and volume up to the previous while that setting is on and the activity is resumed. Past either end the keys change the volume. iOS has no volume-key control
- [x] Live refresh interval. Automatic backs off while nothing new arrives. Off, a saved copy, and a closed or archived thread do not poll. A missing thread stops the loop. Android polls only while resumed. iOS pauses when the scene resigns active
- [x] Jump-button position setting. Settings > Reading > Jump button chooses the bottom end or the bottom start. The button sits at the bottom end until that choice is changed
- [x] Deleted-thread archive. After a thread is gone, and only when Settings > Reading > Ask 4plebs for a deleted thread is on, the reader can ask for an archived copy. The screen shows that copy, or a fixed sentence for the failure. Off, nothing is offered and nothing is contacted
- [ ] Released after a device check

`ScreenFlags.THREAD` is on for Android. The owner decided (Dec 11, 2026) that iOS must not ship the shared thread with a still frame in place of inline video, so iOS keeps the previous thread (`redesignThreadEnabled()` in `app-ios/.../ThreadFlags.kt` also requires `IOS_THREAD_INLINE_VIDEO`, which is false) until the clean-room integration (PR5 + PR6) delivers the iOS inline player. Android plays inline video with the existing player. `onOpenMediaFiltered`, `mediaScrollIndex`, `initialPostId`, and `threadTabsBar` are wired on the Android hosts. iOS takes the post and media index on the thread controller and filters the viewer files. The previous thread screen stays as fallback until Phase 4.

### Media viewer

The shared viewer is behind `ScreenFlags.MEDIA_VIEWER`, which is on, on Android and iOS. Video
stays a still frame plus a play badge that opens the existing player until the gated clean-room
integration (PR6) lands. Nobody builds playback fresh from
[docs/media/video-playback-spec.md](media/video-playback-spec.md). The viewer's non-video parts
follow that spec and the immersive section above. The chrome for the first build is specified in
[Media viewer chrome](design-system/media-viewer.md). The previous viewer stays as the fallback
until Phase 4.

- [ ] Pager through every file of a thread
- [ ] Images with zoom
- [ ] Video and WebM: mute and unmute that keeps playing, loop, playback speed and hold for 2x,
  scrubbing. System player or a staged local copy under Strict DNS, and a WebM page or a converted
  MP4, as the clean-room integration provides
- [ ] Save (private saves, ask before Photos, the Downloads list) and share the file
- [ ] Covers with reveal; retry with backoff; close button always visible; swipe to dismiss
- [ ] Backlog: swipe-up details panel; tinted background; one-finger zoom; zoomable video; preload
  choices for thumbnails, images and clips; smart rotation lock; save WebM or GIF as MP4 or GIF

### Library
- [x] Watched, Saved and History from bookmarks and reading history (source-qualified, newest or
  oldest, mark read, remove, clear after confirmation, permanent filter).
- [x] Downloads and the saved media library with covers. A poster's spoiler stays covered and does
  not request the image until the tap. Saved files follow the saved-files setting.
- [x] Shared screen behind `ScreenFlags.LIBRARY`, which is on, on Android and iOS. The Library
  tab shows this screen. On Android, Saved, History, Watched, and Downloads open it on the
  matching tab. On iOS the Library tab shows it inside the existing reader. The previous Library
  stays in the app and is not shown.
- [ ] Released after a device check

### Search and downloads settings
- [x] Board search and web search, with scope and source filters; saved searches; search history.
  The history switch is the Android-only `saveSearchHistory` row. Shared screen behind
  `ScreenFlags.SEARCH`, which is on. Android Search, and on iOS the Search tab and the Home
  search sheet, show this screen. The previous search stays in the app and is not shown.
- [ ] Released after a device check

### Settings, privacy and app
- [x] Every stored `AppSettings` field is reachable from `SettingsCatalog` once, except
  `onboardingCompleted` (first run) and `syncDynamicColor`, `accentTheme`, and `customColorArgb`
  (stored, not edited)
- [x] Theme (`themeMode`: system, light, dark) and AMOLED
- [x] Accent, dynamic colour, and a custom colour are not rows. They do not replace Violet
- [x] Catalog view (`catalogMode`) and sharp previews
- [x] App lock (`biometric`) and the privacy screen (`screenPrivacy`)
- [x] Encrypted-DNS provider (`dohProvider`) and Strict DNS (`strictDns`)
- [x] The history switch (`saveBrowsingHistory`). The search-history switch (`saveSearchHistory`)
  is Android-only; iOS has no recent-search row
- [x] Session-only history (`historySessionOnly`)
- [x] Private saved files, and ask before Photos
- [x] Hide NSFW in recents (`hideNsfwInRecents`), Android-only
- [x] Playback per scope: autoplay, start muted, loop, own-or-inherit (`ownPlayback`), and reset
- [x] Backup export and import
- [x] iOS device sync (`cloudSyncEnable`, sync now, delete). Android does not show those rows
- [x] Clear activity, media cache, and image cache
- [x] Release notes, and the Android update check (`checkUpdates`, `updateOnLaunch`)
- [x] App icon, splash, and launch screen use the new hexagon artwork
- [x] **Your sites** (Phase 2 step 8): one add at a time, engine choice, remove keeps bookmarks and
  history and offers Add again, unreadable sites stay listed. The new screen's sentences are in
  Compose resources. Screens, the old copies, and the behaviour to carry over are in
  [redesign-handoff.md](redesign-handoff.md)
- [ ] Filtering PR 2: the post-filter editor lists each saved pattern and, when the pattern is too
  long, repeats a group that already repeats or contains a choice, or is not a valid regular
  expression, shows that reason in plain words under the field. The pattern stays stored and
  matching skips it.
- [ ] `SiteListMessages` stays hardcoded English for the flag-off screens until Phase 4
- [ ] Saved and shared themes are still rows (`saveTheme`, `shareTheme`, `importTheme`)
- [ ] Backlog: timed night mode and dark mode by schedule or brightness
- [ ] Backlog: in-app text size on top of the system size. `iosTextSize` is the existing iOS size
  list, not that control
- [ ] Backlog: OP and poster-ID colours; an icon picker with Orbin-original icons only
- The custom colour picker and per-element fonts stay dropped. The notification icon and the
  website favicon already use the hexagon ring.

### First run
- [x] A fresh install opens the redesigned first run. Home offers Choose boards. Following a board
  and Start finishes setup.
- [x] Following a board fills Home, and that follow survives a cold start.
- [x] Starring a board is not a follow and does not finish setup. The current iOS reader still
  fills Home from a star; the new screen writes a follow, which both readers already load.
- [x] Theme and privacy are offered once, on a card over the empty Home. Not now dismisses that card and does not finish setup.
- [x] The iOS first run removed by #999 is this screen, wired into both hosts. `ScreenFlags.ONBOARDING`
  is on, so a new install with nothing followed opens this screen. A reader who already follows a
  board stays on the current reader.

## Behaviour that must carry over

Rules settled in recent fixes. Each gets a ViewModel or UI test in the screen that owns it.

- **Uncensored.** No NSFW hiding and no app covers (violent or NSFW): both were removed on
  purpose and the redesign doesn't bring them back. Media shows as the site serves it.
- **Spoilers:** a poster's own spoiler covers the file in every layout, in search results (no
  thumbnail) and in the viewer; covered media never requests its image and never autoplays.
- **Child-abuse filter:** the one filter that cannot be turned off. It reads text only (subject,
  comment, poster name, file name, board metadata) with whole-word terms, and applies to every
  surface, saves and downloads included.
- **Layout:** thumbnails size their box before the image (no card wider than its column), on every
  layout and window class.
- **Tap targets:** the whole visible thumbnail is the tap target; on Android the inline and
  full-screen video take taps under the system bars.
- **Playback:** unmuting keeps the video playing; play always resumes a video the system paused; one
  active player.
- **Loading:** no blank screens: a reason and Try again whenever a load fails, with the
  encrypted-DNS hint for network failures.
- **Privacy and security:** every request over encrypted DNS; Strict DNS gates the system players;
  links follow the link rule and open in the system browser (not at all under Strict DNS); App
  lock and the privacy screen sit above everything, including sheets and the viewer; no new
  runtime libraries or servers; read-only.

## Accessibility and localization

- Dynamic Type and Android font scale up to the largest sizes without clipping (screenshot tests
  at the largest size); minimum 44 pt / 48 dp touch targets.
- VoiceOver and TalkBack labels and actions for every control, including swipe actions exposed as
  accessibility actions and every gesture also available as a button.
- Contrast at WCAG AA in all three themes, checked in screenshot review; Reduce Motion respected.
- All copy in Compose resources, ready for translation; right-to-left layout supported by the
  components.

## Delivery process

- One PR per step, on the session branch, with the PR template's migration checklist. Merge
  commits; no force pushes.
- Every PR keeps CI green on both platforms, including both iOS app jobs. A flaky test is fixed, not
  retried.
- The per-destination build flag keeps the old screen one switch away until Phase 4.
- Releases use the existing flow unchanged: queue `release/next.toml` → Cut Release opens
  `release/prep-v<tag>` → merge → signed APK and TestFlight. One release per completed phase, or
  per screen in Phase 2.
- Docs change in the same PR as the code; this plan is updated as phases complete.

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
- **Result (December 2026, spike PR #1076, not merged):**
  - iPhone (ProMotion, 120 Hz): feed, thread and media viewer scrolling 99.9 to 100% of frames on
    time; immersive scroll 98.9%; peak memory in a long thread 200 MB.
  - The swipe-to-video and memory-growth misses traced to the spike's own setup: videos prepared
    only one page ahead, WebM converted on the device with no limit (which also crashed the
    second round), and an image cache sized at a quarter of RAM. The third round fixed those;
    its numbers were not captured.
  - Pixel 10 Pro XL: judged good by hand after the third round; earlier rounds missed the viewer and
    immersive frame budgets in the spike's media paging, which Phase 1 must meet with the real
    screens.
  - iOS app size: +24 MB (+72% of the bundle), almost all of it the Compose runtime and Skia.
  - **Decision:** one shared Compose UI on iOS too, with the size budget raised. Every P1 budget is
    measured again with the real screens in Phase 1, on the same devices.

### Phase 1: foundations
- `:ui` design system (tokens, themes, type, components) with screenshot tests.
- `:presentation`: `ScreenState`, `UiError` and the navigator are in place, including phone
  back-stack restoration and a ViewModel scope on each back-stack entry (not Phase 3). The
  settings schema is `SettingsCatalog`, built with the Settings screen in Phase 2 step 8.
  New ViewModels follow `ProviderRegistry.providers` and load
  sites through `FanOut`; see [redesign-handoff.md](redesign-handoff.md).
- The two immersive-scroll budgets Phase 0 never captured (next-video start after a swipe, and
  memory over 100 swipes) can only be measured on the real immersive screen, so they are part of
  Phase 2 step 4's exit, measured by CH-17 in the
  [video playback specification](media/video-playback-spec.md).
- `:platform` interfaces and both implementations, as A4 describes: `ShareSheet` and `Clipboard`
  now, which the old screens and the redesigned thread on both platforms already use.
  `SaveToLibrary` is in `:platform` and is what the media viewer and immersive save-file actions call.
  Phase 4 does not delete the old native islands until video has its shared replacement too.
- App shells:
  - Android: the redesigned screens read one `AppServices` (the `SharedGraph` and the few
    Android-only services), provided once by `MainActivity`. They hold no Hilt lookups, and
    `scripts/validate_architecture.py` rejects Hilt in `:ui`, `:presentation` and
    `app/.../redesign`. Hilt still assembles the graph while the old screens need it; Phase 4
    removes it.
  - iOS: UIKit owns the window, with the lock and privacy cover in their own window above it
    (`OrbinWindowLevels.lockCover`, pinned by `ComposeRootBridgeTests`). One Compose root
    (`IosRoot` in `app-ios`) draws the `:ui` four-tab bar (`OrbinRoot`) over the `:presentation`
    `RootTabs`, and hosts every destination. While a tab's screen is off, the root shows it in one
    shared copy of the old SwiftUI reader (`NativeRootView(hosted:)`), which draws only that tab,
    with no tab bar or iPad sidebar of its own. Search becomes a toolbar button on Posts that opens
    search as a sheet. While `ScreenFlags.SEARCH` is on, that sheet is the shared screen. While it
    is off, the sheet is the old search of loaded threads. iPad keeps the old list and thread split.
    On a phone, tabs load when first opened, stay loaded (at most four), and a memory warning
    releases the hidden ones.
    On iPad only the selected tab is built, as in the existing iPad layout, because every view in
    the list column adds its toolbar to the column's one bar; switching tabs there starts the tab
    at its top until the Phase 3 sidebar.
  - iOS has one interface: every launch opens the Compose root. The Labs trial and the root's
    switch are gone; the trial's user-defaults keys are removed at launch. On iPad the root shows
    the phone's bottom tab bar over the old list and thread split; that is expected, not a bug.
    The sidebar and two panes for expanded windows come in Phase 3, and each tab's top bar
    becomes `OrbinTopBar` when its Phase 2 screen flag goes on.
  - Until Phase 4 deletes the existing root, debug and device-perf builds can open it for one
    launch with `-OrbinExistingRoot YES` (`RootChoice`), only to compare cold starts. CI runs
    `StartupSmokeTests.testRootColdStartIsNoSlowerThanTheExistingRoot` on the iPhone simulator:
    five cold launches of each, in turn, and the root's median may exceed the existing root's by
    at most 25% plus 0.4 s. On a device, `DevicePerfTests.testColdStart` (the root) must meet M1
    and be no slower than `testColdStartExistingRoot` (M1r). CI runs
    `testRootHostsTheExistingReader` on an iPhone and an iPad simulator; the hand check of the
    lock cover, sheets, the media viewer and rotation happens in the TestFlight round.
  - Every tab of the iOS root reads `IOS_ROOT_FLAGS` (all off), not `ScreenFlags`. Until a Phase 2
    screen moves its tab onto its real flag, the old reader keeps embedding that redesigned screen
    itself when its flag is on, as it does today.
  - The build flag picks the old or new screen per destination (`ScreenFlags`).
- **Exit:** both apps launch into the new shell with old screens still behind the flag; nothing
  user-visible changes yet.

### Phase 2: screens, one PR each, in this order

Each screen PR that owns a root tab (Feed for Home, Boards, Library, Settings) also moves that tab in
`IOS_ROOT_FLAGS` onto its `ScreenFlags` entry, draws the screen in `IosRoot`'s `redesigned` slot, and
stops the old reader embedding it in hosted mode.

1. **Feed** (Home and board feeds; card, compact and grid layouts)
   - [x] Compact list, 64 dp thumb, 4 dp radius, row at least 80. Behind `ScreenFlags.FEED`, which is on
   - [x] Grid, 8 dp tile radius
   - [x] Card layout: 12 dp inset and gap, 16:9 media, layout sheet
   - [x] Layout sheet rows are Card, Compact, and Grid. Immersive stays hidden until the pager
   - [x] Layout is stored per surface and falls back to the catalog mode
   - [x] iOS hosts the feed in the posts tab and collects Open, Play, and Choose boards
   - [x] Sort tabs, pull to refresh, per-card new count, failure and empty states
   - [x] `ScreenFlags.FEED` is on on Android and iOS; the previous feed stays as the fallback until Phase 4
   - [ ] Released after a device check
2. **Thread** (nesting, swipes, jump button, new replies, quotes)
3. **Media viewer** (pager, video, covers, save and share) — behind its flag. Every inventory row above is open.
   - [ ] Video playback comes only from the gated clean-room integration. Nobody builds it fresh from
     [docs/media/video-playback-spec.md](media/video-playback-spec.md)
   - [ ] Non-video parts follow that spec and the immersive section
   - [ ] Characterization tests, a ViewModel with a test per intent, screenshots, and both hosts
   - [x] iOS presents the shared viewer when the flag is on and the current viewer otherwise
   - [x] `ScreenFlags.MEDIA_VIEWER` is on on Android and iOS (video stays a still frame plus play badge until clean-room PR6); the previous viewer stays as fallback until Phase 4
   - [ ] Released after a device check
4. **Immersive card scroll** (built on the Feed ViewModel and the media viewer's player).
   The screen and its ViewModel are behind `ScreenFlags.IMMERSIVE`, which is on. In-place video
   decode waits for the gated clean-room player (PR6). Device budgets stay open until PR7.
   - [x] One post per screen, media edge to edge, with the title, board, reply count and actions in
     an overlay along the bottom that fades on tap
   - [x] Swipe up and down between threads. Swipe left and right between that thread's files, with a
     segmented progress bar
   - [ ] Video plays muted on arrival when the autoplay setting allows, loops, and pauses off screen.
     The ViewModel already decides mute, loop, pause, and 2×. A decoder is not started here: video
     is a still and a play badge until the clean-room player is gated. Tap the badge to open the
     existing player. Images fit, with pinch to zoom. Stories advance on their own only for images
     and GIFs, and only when the reader turns that on
   - [x] The same actions as the other layouts: open the thread, watch, save, share, hide, save the file.
     Save file calls `:platform` `SaveToLibrary` (private Downloads by default, a prompt before Photos)
   - [x] A poster's spoiler stays covered and never autoplays. Strict DNS, the child-abuse filter, and
     the reader's filters still decide what appears, because the pager shows posts the feed already
     kept. A text-only thread is a full-screen text card
   - [x] Only the current item and one item each side are loaded or decoded. Data saver and metered
     networks load only the current item
   - [x] On iPad and foldables the column stays phone-shaped and centred, with replies in a side panel
     in the expanded layout
   - [x] Next, previous, and pause are also buttons. VoiceOver and TalkBack read the overlay through
     custom actions. Reduce Motion turns off auto-advance, and pager snaps use a linear
     `motion.standard` tween instead of a spring
   - [x] iOS posts tab opens this pager when the flag is on
   - [x] `ScreenFlags.IMMERSIVE` is on on Android and iOS
   - [ ] Released after a device check
   - [ ] Exit: the two budgets Phase 0 never captured, measured by CH-17 on an iPhone with
     ProMotion, an iPad and a Pixel 10 Pro XL, and written down here: the next video playing within
     300 ms of a swipe on Wi-Fi, and memory flat across 100 swipes
5. **Boards and catalog** — the shared board directory is behind `ScreenFlags.BOARDS`, and the
   catalog is behind `ScreenFlags.CATALOG`; both are on. Android's Boards tab and the iOS boards
   list show the redesigned directory, and opening a board opens the redesigned catalog on Android
   and iOS. The previous directory and board screens stay as fallbacks until Phase 4. Catalog
   header, grid, badges and sort sheet follow the phase 2 spec. The layout sheet (Card / Compact /
   Grid / Immersive) belongs to the feed screen, not this one.
   - [ ] Released after a device check
6. **Search** — shared screen behind `ScreenFlags.SEARCH`, which is on
   - [x] Field 44 dp, tab strip 40 dp with a 48 dp hit area, copy in Compose resources
   - [x] Results rows (list thumb, spoiler cover, saved searches) and the "No matches" state from the final search sheet
   - [x] ViewModel in `:presentation`, one test per intent, characterization tests ported
   - [x] Roborazzi in dark, AMOLED, and light, including the largest font scale; interaction tests
   - [x] Android and iOS hosts wired. `ScreenFlags.SEARCH` is on, so those hosts show this screen. The previous search stays the fallback until Phase 4
   - [ ] Released after a device check
7. **Library** (watched, saved, history, downloads) — shared screen behind `ScreenFlags.LIBRARY`,
   which is on. The screen, ViewModel, characterization, screenshots and both hosts are in.
   Those hosts show this screen. The previous Library stays the fallback until Phase 4
   - [ ] Released after a device check
8. **Settings** (the declarative schema), including Your sites
   ([redesign-handoff.md](redesign-handoff.md)). The new screen's copy is in resources.
   `SiteListMessages` stays for the flag-off screens until Phase 4
   Settings screen (this step; the flag is on):

   - [x] Declarative schema in `:presentation` (`SettingsCatalog`): id, label resource, kind, getter/setter, section, platform
   - [x] Every stored `AppSettings` field is reachable from that schema, except `onboardingCompleted` (first run, step 9) and `syncDynamicColor`, `accentTheme`, and `customColorArgb` (stored, not edited; the redesigned theme stays Violet)
   - [x] Rows are at least 52 dp. The switch is 48×28 and uses `switchOffThumb` / `switchOffTrack` / `switchOffRing`. Off dims only the switch. Disabled fades the whole row to 38%
   - [x] Updates (`checkUpdates`, `updateOnLaunch`) stay Android-only. Search history and hide-NSFW-in-recents stay Android-only. iCloud sync stays iOS-only
   - [x] Your sites: one add at a time, engine choice, remove keeps bookmarks and history and offers Add again, unreadable sites stay listed. The sentences live in Compose resources. `SiteListMessages` remains for the flag-off screens until Phase 4
   - [x] ViewModel intents covered in `:presentation` `commonTest`, including clear-cache, backup, DNS warning, and playback reset
   - [x] Roborazzi screenshots in dark, AMOLED, and light, and again at 2× text
   - [x] Both hosts wire the screen behind `ScreenFlags.SETTINGS`, which is on
   - [x] Clear download history is Android-only until downloads use a shared store
   - [x] Dynamic color, Accent, and Custom color are not rows. Wallpaper colour, the saved accent, and a custom colour do not replace Violet. The hosts apply the violet token while the flag is on
   - [x] Settings is a root tab: the 4-tab bottom bar stays, and the root top bar has no Back button. The 48 back icon is for a page inside Settings

9. **Onboarding and first run** (fixes the iOS first run left by #999). The screen, ViewModel and
   both hosts are in. `ScreenFlags.ONBOARDING` is on, so a new install with nothing followed opens
   this screen. A reader who already follows a board stays on the current reader.

Still open in Phase 2: the media viewer (step 3), the immersive card scroll (step 4), and a new
iOS shell (shared screens are still hosted inside the SwiftUI reader). The `:platform` module is
in the build with `ShareSheet`, `Clipboard`, and `SaveToLibrary`. The media viewer and the immersive
save-file action call it. `ScreenFlags.MEDIA_VIEWER` and `ScreenFlags.IMMERSIVE` stay off.

For every screen: characterization tests ported (T4), a ViewModel with a test per intent (T1),
screenshots and interaction tests (T2), and budgets re-measured. The flag stays off. Flipping it
is a later PR, one screen at a time, after the Phase 3 iOS sheet and presentation PR.

### Phase 3: iPad and foldables

The expanded-window chrome (the phone tab bar, the icon rail, and the labeled sidebar) is specified in [design-system/sidebar.md](design-system/sidebar.md). The implementation is a later PR.

- Expanded layouts: sidebar, list and detail side by side, keyboard shortcuts (`j`/`k`, `⌘R`,
  `⌘L`, `Esc`), pointer hover and multi-window. Phone back-stack restoration and per-entry
  ViewModel scopes are a Phase 1 requirement; this phase adds expanded and multi-window state
  on that navigator.
- Keyboard shortcuts: `j` and `k` move the selection on Feed, Thread, and the catalog
  and scroll that row into view. The catalog is the two-pane host that passes `split`, so
  `openBeside` opens the focused row in the other pane when the window is at least 700 by 600 dp.
  A move on a narrower window only moves the focus ring. Feed and Thread still leave `split`
  false. `Esc` closes an open detail, then goes back. Command or Ctrl+R refreshes. Command or
  Ctrl+L focuses the search field. The focus ring is the existing 1.5 dp violet stroke. On an
  edge-to-edge row it sits inside the row and does not move it; a card that already has a gutter
  draws it outside. It shows only after a key. A pointer or a touch clears it. Holding Command
  on iPad lists the shortcuts, including the catalog's. Pointer hover ships in the Phase 3
  sidebar PR: `scheme.text` at 6% alpha inside the item, with tooltips on icon-only buttons, as
  [design-system/sidebar.md](design-system/sidebar.md) specifies.
- Multi-window state is per window. A second window keeps its own selected destination,
  favourite, and open item. Resizing across 700 dp, 840 dp, 1200 dp, or the 600 dp height line
  keeps that state and changes only the chrome class. Under 700 by 600 the window shows the phone
  layout. Crossing the 360 dp detail floor changes two panes into one, or one into two, and keeps
  the open item. A width change does not close the detail. The selected tab still survives
  process death under `orbin.presentation.rootTab` for the primary window only. A second window
  does not write that key.
- iOS sheet PR (#1126): window-size full-size sheets. The screen-flag step comes
  immediately after it.
- **Goldens at every window class,** accepted in the design review of #1124:
  - Goldens: 600, 700, 840 and 1024 dp, dark and light, plus one RTL and one at the largest font.
    The 600 golden shows the phone layout. Two panes appear when `showsTwoPanes` on raw dp sees a
    width of at least 700 and a height of at least 600.
  - Sidebar: a board pane at 840 dp and above, icons only from 700 to 839 dp, with the selected
    item marked by the start-edge bar. The bar width is the `:ui` token
    `OrbinMetrics.SIDEBAR_INDICATOR` (`size.sidebarIndicator`), 3 dp, in
    [design-system/sidebar.md](design-system/sidebar.md).
  - Keyboard: the focus ring shows only for keyboard focus, Esc closes the pane before it backs
    out, and holding Cmd on iPad lists the shortcuts.
  - Hover: `scheme.text` at 6% alpha inside the element's bounds, with tooltips only on icon-only
    buttons.
  - Multi-window: state is per window and survives a resize across 700 dp, 840 dp, 1200 dp, and
    the 600 dp height line. Under 700 by 600 the window shows the phone layout. The open item
    stays when the detail floor flips two panes into one.
- **Exit:** verified on an iPad and a foldable; screenshots at every window class, as defined above.

### Flip and release each screen flag

This step comes right after the Phase 3 iOS sheet and presentation PR, and before any Phase 4
deletion. One PR per screen, on both apps. QA checks that screen's inventory rows first. Then
that screen's `ScreenFlags` entry is flipped, and Design gates the screen against the approved
goldens at every window class, as defined in Phase 3. The old screen stays the fallback until Phase 4.

`ScreenFlags` has ten entries. All ten are now on: `SETTINGS`, `LIBRARY`, `ONBOARDING`,
`SEARCH`, `BOARDS`, `CATALOG`, `MEDIA_VIEWER`, `IMMERSIVE`, `FEED`, and `THREAD`.

A screen's old code can be deleted only after its flag has shipped (Gate A). The Phase 3 exit on
a real iPad and a foldable (Gate B) is required before deleting boards, the catalog, or the shell.

### Phase 4: delete the old stacks and release
- Remove `ui-sync`, `ui-next`, the `feature/*` screens and Hilt ViewModels, the SwiftUI reader
  (`iosApp/Orbin/NativeReader`), the iOS presenters in `app-ios`, and the build flag.
- On iOS, remove the per-screen controller factories the old reader embeds (`sharedFeed`,
  `SettingsComposeView` and the other `*Host` controllers), the hosted mode (`HostedReaderTabs`,
  `ExistingReaderTabs`, `ExistingTabsHost`, `IOS_ROOT_FLAGS`), the existing root and
  `RootChoice` with `testColdStartExistingRoot`, once the root draws every tab itself.
- Remove dead resources and update docs (`ios.md`, `brand.md`, `launcher-icons.md`, this plan).
- The notification icon (`data/src/main/res/drawable/ic_stat_notify_thread.xml`) and the website
  favicon (`site/index.html`) are the hexagon ring. `docs/assets/orbin-mark.svg` and
  `orbin-mark-small.svg` are that same ring. `docs/brand.md` does not link them. They stay while
  `README.md` and `docs/launcher-icons.md` still link the silhouette separately from the
  full-colour icon.
- **Exit:** no `Sync*`, `Apollo*`, `Next*` or `Native*` screen code left; app size and startup
  within P4 budgets; release.

## Deletion checklist (Phase 4)

Phase 4 prep PRs follow the QA audit's 14 steps. The iOS persisted-data migration is the first of
those prep PRs. Gate A: a screen's old code is deleted only after its flag has shipped. Gate B:
deleting boards, the catalog, or the shell also waits for the Phase 3 exit on a real iPad and a
foldable.

- [x] iOS persisted-data migration, the first Phase 4 prep PR: `orbin.native.*` defaults
  (`commentTheme`, `compactMode`, `largeCards`, `textSize`, `feedDisplayMode`, `appIcon`,
  `hiddenThreads`) and `hidden_threads.txt`.
  The copy runs once at iOS launch, before the shared settings store is read. A shared key that
  already has a value is left alone, and `ios_native_persistence_migrated` is set only after the
  write reads back, so a later launch does not run again or replace a newer choice.
  `commentTheme`, `compactMode`, `largeCards`, and `textSize` use the existing
  `ios_comment_theme`, `ios_compact_posts`, `ios_large_cards`, and `ios_text_size` keys. A known
  `feedDisplayMode` also fills `catalog_mode` when that key is still absent (`Card` and
  `Full Card` are Card, `Grid` is Grid, `Detail` is List) and sets compact rows and large cards
  from that mode. The mode string is kept in `ios_feed_display_mode`, the icon name in
  `ios_app_icon`, and the hidden-thread ids in `ios_hidden_threads` (newest 500; blank,
  duplicate, and malformed lines dropped). A non-empty `orbin.native.hiddenThreads` value wins
  over `hidden_threads.txt`, matching the reader. The UserDefaults keys and the file stay,
  because the SwiftUI reader still reads them. An unreadable file still copies the other keys,
  and the marker waits until the file can be read or the defaults string already holds the list.
  Clearing local activity removes the copied hidden-thread list as well as the reader's own copy.
- [ ] The new stack stops importing the old one. `SearchRoute` stops importing `feature.search`
  (`RetainedSearchBrowser`). `AndroidSettingsServices` stops importing `feature.settings`
  (`BackupService`, `BackupSummary`). `app-ios` stops depending on `:core:reader`, and
  `:core:reader` stops exporting `:ui-next`. `:media` stops depending on `:ui-next`.
  `RedesignThreadHost.swift` stops presenting `NativeMediaViewer`. `SharedSearchHost.swift` stops
  opening `NativeThreadView`
- [ ] The old `Route.Sites` path: `data object Sites` in `app/src/main/kotlin/com/orbin/app/navigation/Routes.kt`,
  `composable<Route.Sites>` in `OrbinNavHost`, and the settings-tab mapping in `LibraryNavigation`
- [ ] Remove Hilt from `:app`, `:data`, `:network`, `:media`, and `:core:common-android`. Each applies
  the `orbin.android.hilt` plugin. This includes the 2 `:app` ViewModels in A1. The redesigned
  screens already take `AppServices` as a parameter, so only the module that builds it changes
- [x] Move `SharedGraph` to manual DI (A5). `createSharedGraph` keeps its signature. Remove the
  `:core:graph` KSP plugin and the kotlin-inject entries in `gradle/libs.versions.toml`.
  kotlin-inject stays banned
- [ ] The `:platform` module exists, and the native islands go through it, before those islands are deleted
- [ ] Repo checks tolerate deleted modules. `scripts/validate_architecture.py` names `:ui-next`,
  `:ui-sync`, `:feature:*`, `:media`, and `:data`. `scripts/token_literals.py`,
  `scripts/violet_role_parity.py`, and `scripts/material_control_colors.py` read `ui-next/`.
  `scripts/old_design_references.py` treats `ui-next/` and `ui-sync/` as the old modules
- [ ] App-size budget check on the Phase 4 release (P4). The accepted one-time Compose and Skia cost
  is about 24 MB on iOS. The release is measured and written down
- [ ] `ui-sync` module, including `theme/ReaderTheme.kt`
- [ ] `ui-next` module (anything still needed moved into `:ui` first), including `tokens/AccentPalettes.kt`, `tokens/Tokens.kt`, `tokens/ReaderTokens.kt`, `components/OrbinStyle.kt`, `components/OrbinLogoMark.kt`, `components/OrbinAdaptiveNavigation.kt`, `components/ReaderMediaControls.kt`, `components/ReaderMediaToolbar.kt`, `screens/SettingsList.kt`, `screens/SetupWizard.kt`, `screens/WhatsNew.kt`
- [ ] `feature/*` screens, ViewModels and their Hilt modules; Hilt itself
- [ ] `feature/settings/.../ColorPickerDialog.kt` (opened from `NextSettingsScreen`)
- [ ] `iosApp/Orbin/NativeReader/*` Swift screens, including `NativeSitesSettingsPage.swift`
- [ ] `app-ios` iOS presenters (`NativeReaderController`, `NativeReaderPresentation`, `NativeSettings`, `NativeJumpBar`, `NativeLoads`, `NativeSites`…) and the `NativeSites*` host test
- [ ] Settings registries (`NextSettingsRegistry`, `AndroidReaderSettingsRows`, `PlaybackSettingsRows`, `ReaderSettings`)
- [ ] Your sites on Android (`feature/settings/.../sites/`, its Hilt ViewModel, and `Route.Sites`)
  and on iOS (`NativeSitesSettingsPage.swift` and the `NativeSites` bridge). The file list is in
  [redesign-handoff.md](redesign-handoff.md).
- [ ] The per-screen build flag
- [ ] `app/src/release/generated/baselineProfiles/` (regenerate after the old screens go)
- [x] Reader window chrome in `app/src/main/res/values-night/colors.xml` uses `#0E0B24`, the same ground as the splash and the icon tile
- [ ] `docs/assets/orbin-mark.svg` and `orbin-mark-small.svg` once nothing links the silhouette separately from the full-colour icon
- [ ] Unused resources, strings and fixtures
- [ ] Docs describing the old stacks (`docs/brand.md`, `docs/design-system/`, `docs/launcher-icons.md`, `docs/audit-2026-11.md`, `ios.md`, this plan)

### Old-design check

`scripts/old_design_references.py` reads `scripts/old_design_allowlist.txt`, one file per line:
the files that still contain a banned reference. It also reads `scripts/old_ui_import_allowlist.txt`,
the files outside `ui-next/` and `ui-sync/` that still import those modules (Kotlin, Swift, or a
Gradle project dependency). A folder does not cover the files inside it. The check fails when a
file that is not listed contains a reference or an import, and when a listed file no longer
contains one, so each list can only shrink.

Banned references: the old orange ramp (`#FFF7ED`, `#FFEDD5`, `#FED7AA`, `#FDBA74`, `#FB923C`,
`#F97316`, `#EA580C`, `#C2410C`, `#9A3412`, `#7C2D12`, `#431407`), including Android
`0xAARRGGBB` literals and `#RRGGBBAA` (`#FB923CFF`);
`AccentPalettes`; `Midnight Electric`; `NekoSurf`; `OPTIC-26`; the old mark file names and the
`>>` chevron path; Hilt; kotlin-inject. kotlin-inject stays banned (A5).

Some listed files stay for attribution rather than because Phase 4 deletes them: `CHANGELOG.md`,
`Settings.kt` (the cache-size note), the FFmpeg package notes, and `MediaVideo.kt`,
`VideoServer.kt` and `VideoPlayers.kt`. The upgrade migrations and `PostComment.QUOTE_TEXT` do
not contain a banned token, so they are not listed. Remove a line once its file no longer
contains a banned reference.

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
