# Interface redesign: status and handoff

> **Superseded** by [redesign-plan.md](redesign-plan.md): one Compose Multiplatform GUI on Android, iPhone and iPad. Kept for history.

The plan: Android keeps the same interaction model as Sync for Reddit, and iOS keeps the same
interaction model as Apollo for Reddit. Both apps are discontinued. Gestures, navigation and
settings layout match them; names, icons, artwork and themes are Orbin's own. Orbin's policies
never change for this: every app request uses encrypted DNS, Strict DNS gates the system players,
links follow the one link rule and open in the system browser, App lock and the privacy screen cover
everything, Orbin stays read-only, and no new libraries or servers are added.

Phases 3 and 4 continue in another session. Gap details per item are in the original parity plan
(appendices A to C: Android vs Sync, iOS vs Apollo, settings on both).

## Done

### Phase 1: the native iOS reader keeps Orbin's rules (#981, with #975 and #976)
- The native iOS reader is off by default; readers who turned it on keep it.
- The App lock and privacy cover sits in its own window above everything the native reader
  presents (media viewer and sheets). The in-app browser this window used to cover is gone.
- Swift fetches nothing itself. `app-ios/src/iosMain/kotlin/com/orbin/ios/NativeUiBridge.kt` serves:
  - video through `SystemMediaPolicy`, with staged local copies under Strict DNS;
  - WebM in the in-memory media store, behind its navigation rule;
  - images through the app's client (`OrbinRemoteImage` in Swift);
  - saves through `MediaDownloads` (private saves, ask before Photos, the Downloads list);
  - links through `ReaderUriHandler` (then into the in-app browser, since removed; links now
    open in the system browser).
- `scripts/validate_repo.py` has a `native-networking` check. It fails the build on `URLSession`,
  `AsyncImage`, `AVPlayer(url:)`, `SFSafariViewController`, `WKWebView`, `openURL` and
  `contentsOf:` in the shipped Swift sources, outside an exact allowlist.
- Content filters, the sticky setting and the NSFW hide apply to the native feed (#976).
- Neutral names in the README, hero image, CHANGELOG and settings labels on both platforms.

### Phase 2 part 1: Android (#982, with #980)
- Shared swipe model in `core:model` (`SwipeActions.kt`): sequential sets (Sync) and edge sets
  (Apollo), separate for posts and replies, with a long-press menu order.
- Post swipes on Home and in board catalogs: a right swipe steps through up to 3 ordered actions
  (Watch, Save, Hide, Share, Open media), with optional vibration. Swipe left to hide is its own
  switch.
- Hide the toolbar and bottom bar while scrolling (an option).
- Tapping Posts on Home scrolls to the top.
- Back on Home opens the drawer (an option).
- Long-press any post for a menu of its actions, led by the swipe actions.
- A Dim screen tile in More Actions lays a dark layer over the app.
- Settings rows for all of the above, under Appearance.

## To do

### Phase 2, rest (Android, interaction model of Sync)
- **Posts:**
  - Long-press to peek media.
  - Muted autoplay in cards (Always, Wi-Fi only, Never).
  - Mark read on scroll.
  - Icons for sticky, closed and archived threads.
  - Board icons on slides.
  - Share a post as an image.
- **Replies and threads:**
  - Reply swipes (`SwipeSettings.replies`).
  - A new-reply highlight with a toggle.
  - An OP badge.
  - Per-depth indent colors.
  - Long-press the nav bar to filter to OP-only or new-only.
  - Quote previews and backlinks.
  - Volume-key navigation.
  - A live refresh interval.
- **Navigation:**
  - Drawer v2: sections, reorderable favorites, most visited, A-Z search, long-press a board to
    open it on top.
  - Reorderable More Actions tiles.
  - Swipe from one thread to the next.
  - A board about panel.
- **Look:** a timed night mode, a custom color picker, saving and sharing themes
  (`SyncThemeConfig` JSON already exists), and per-element fonts (open-licence fonts only).
- **Media viewer:** a swipe-up details panel, a tinted background, one-finger zoom, zoomable
  video, and separate preload choices for thumbnails, images and clips.
- **Settings:** about 60 more Sync settings (Appendix A, "APK check").
- **Tests:** `ui-sync` has no UI tests. Add Roborazzi or Compose UI tests for the swipe row and
  the bars.
- **Code identifiers:** rename `Sync*` to neutral names when each file is next touched. Stored
  setting keys keep their strings.

### Phase 3: iOS, interaction model of Apollo, as a thin SwiftUI layer over Kotlin
- Move the logic in `ApolloLiveController` into shared Kotlin presentation models. Fold in #979
  (reply nesting, jump button, share, feed rows, rich bodies) and #978 (shared settings in the
  native Settings tab).
- Rename `Apollo*` types to neutral names.
- **Gestures:**
  - Separate post and reply swipe sets, with short and long swipes and colored backgrounds, read
    from `SwipeSettings` edge sets.
  - Context menus with preview.
  - Swipe from anywhere to go back.
  - Tap the status bar to go to the top, and tap again to return.
- **Jump Bar:**
  - Favorites, including from inside a board.
  - Type any board code and go.
  - Home and All entries, a default board on launch, and ⌘L.
- **Threads:**
  - The jump button: tap for the next reply, long-press for the previous one, with a position
    setting.
  - Auto-collapse per board.
  - A "N new" banner with highlighted new replies.
  - Anchored branch collapse.
  - Quote previews, and find in thread.
- **Media:**
  - A pager through every file in a thread, inline thumbnails, and muted autoplay.
  - Playback speed and hold for 2x.
  - Smart rotation lock.
  - Long-press to share, and save WebM or GIF as MP4 or GIF.
  - Spoiler and NSFW covers, and retry when a load fails. All of it goes through
    `NativeUiBridge`.
- **Look:**
  - Orbin-made themes, AMOLED, and dark mode by schedule or screen brightness.
  - In-app text size, and OP and poster-ID colors.
  - An app icon picker with Orbin-original icons only.
- **Library and settings:**
  - Library split into Watched, Saved, History and Downloads.
  - Every shared setting reachable from the native Settings tab.
- **Tests:**
  - XCUITest flows (swipe, jump, viewer).
  - A startup settings override for UI tests, and the deferred UI test that the lock window covers
    presented screens.

### Phase 4: iPad, sign-off and cutover
- **iPad:**
  - Sidebar (`NavigationSplitView`) with feed and thread side by side, and adaptive multi-column grid (`LazyVGrid`).
  - Keyboard shortcuts (`j`/`k` for next/previous thread, `⌘R` refresh, `⌘L` Jump Bar, `Esc` close thread).
  - Scroll and thread selection position that survives multitasking via `@SceneStorage`.
- **Sign-off:** verified on iPhone and iPad.
- **Cutover:**
  - Turn the native iOS reader on by default (`usePlatformNativeUi = true` in `core:model` and `storage:SettingsStore`).
  - Updated model and storage settings tests to reflect default native reader enablement.

### Out of scope
- Push notifications and read-state sync, because they need a server.
- Copying text out of images, because it needs a new library.
- Posting, voting, accounts, inbox and moderation, because Orbin is read-only.
- All Sync and Apollo branding.
