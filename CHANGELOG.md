# Changelog

All notable changes to Orbin are documented here. The format is based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project adheres to
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [244-Aventurine] - 2026-12-12

### Changed
- Thread: iOS goes back to the previous thread screen until the clean-room iOS inline player lands, instead of showing the redesigned thread with a still frame in place of inline video. Android keeps the redesigned Thread screen with inline video.
- Catalog: on iPad, while iOS keeps the previous thread screen, a thread opens full screen from a wide catalog instead of beside it. Before, the side pane showed the redesigned thread.

### Fixed
- Media viewer: on iOS, a video opened from a thread no longer fails with "This did not load." It shows the file's thumbnail, or a plain page when there is none, with Play. On both apps, a video whose thumbnail fails to load still offers Play.
- Pictures: Feed, Immersive, Thread, Search and Library showed empty placeholders instead of pictures on Android and iOS. They now load through the app's own connection (encrypted DNS) on both.


## [243-Autunite] - 2026-12-12

### Added
- Redesign: all 10 Compose Multiplatform screens are now enabled on Android, iPhone, and iPad — Feed (Card, Compact, Grid, and Immersive card scroll), Boards, Catalog, Thread (nested replies, muted rail, Files grid, page save, quote previews, backlinks, OP/new filters, live refresh, 4plebs deleted-thread archive), Media Viewer, Search, Library (Watched, Saved, History, Downloads), Settings (declarative catalog with Your sites), and First Run.
- iPad and foldables: adaptive icon rail (700-839 dp) and labeled sidebar (840+ dp), full-window sheets, per-window multi-window state across resizes, two-pane catalog/thread layouts, pointer hover, and hardware keyboard shortcuts (j/k, openBeside, Esc, Command/Ctrl+R, Command/Ctrl+L).
- Sites: Settings > Your sites adds custom image boards by HTTPS address with engine detection (vichan/LynxChan), live multi-site fan-out loading, and safe removal that keeps bookmarks and history.
- Playback: added clean-room shared playback core (:playback, PR1) on virtual time; redesigned Media Viewer, Immersive, and iOS Thread use still-frame + play-badge video handoff until Clean-Room PR6.

### Changed
- Appearance: Orbin now uses the Violet theme throughout. Any accent, custom color, or dynamic color you previously chose stays saved on your device so returning to an older version restores it. Exported and shared theme files no longer include accent lines; older builds reject those shorter files rather than misreading them.
- Saved files: 'Keep new saved files in Orbin' is on by default on Android and iOS behind private storage and ask-before-Photos.
- iOS: Compose root is now the single interface with first-frame fallback protection, tab persistence, and one-time migration of legacy orbin.native.* defaults and hidden_threads.txt into the shared store.
- Architecture: replaced generated DI in SharedGraph with manual wiring and decoupled SearchRoute, AndroidSettingsServices, app-ios, and OrbinAsyncImage from legacy feature/reader modules.

### Fixed
- Android: wrapped redesigned Home Feed in PrimaryBottomBar on compact windows so bottom navigation remains available.
- Media viewer & immersive chrome: fixed caption/page-count clearance at 600 dp, synced spoiler reveals between Thread and Viewer, and improved iOS share sheet popover anchoring.
- Links & privacy: removed the in-app browser in favor of the system browser (honoring Strict DNS), cleared legacy cookies on upgrade, and kept the permanent child-abuse filter active on every path.


### Added
- Thread: the redesigned thread screen, still off, can save a thread page, auto-collapse reply branches per board, collapse every branch except the one you are reading, preview quotes and show backlinks, filter to the original poster or to new replies, move with the volume keys on Android, and place the jump button at the bottom start or end. A deleted thread offers 4plebs only after that setting is turned on. File filters stay above the thumbnails. iOS pauses live refresh when the app leaves the foreground. Opening a filtered file, returning to a viewer page, opening on a post, and the thread tab strip are wired for the flip.
- Thread: the redesigned thread screen can show a Files grid, play one https video inline on Android with the existing player, and refresh on the saved live-refresh interval. The screen stays off, so the current thread is unchanged.
- iOS: Settings > Labs > Try the New Navigation opens Orbin in an early version of the new tab bar (Home, Boards, Library, Settings) from the next launch, with the current screens inside it. It is off by default. If that launch never draws, Orbin turns it off, opens the current navigation, and says so in Settings.
- Deleted threads: the new thread screen can offer an archived copy from 4plebs after the live thread is gone. The lookup runs when the reader asks, under the thread's own not-found sentence. A copy, once found, is shown as a read-only page. The archive stays off, so nothing is offered or contacted until an archive is turned on.
- Post filters: the editor keeps a pattern that is too long, that repeats a group which already repeats or contains a choice, or that is not a valid regular expression. Matching skips that pattern, and the editor shows the reason under the field.
- Sheets on the new screens fill the window on iPad, Android, and desktop when the window is at least 700 points wide and 600 points tall, including every iPad orientation and Split View, Slide Over, and Stage Manager. A smaller window keeps the phone sheet. Two panes use the same rule.
- Keyboard: on Feed and Thread, j and k move the selection and scroll that row into view. Escape closes an open detail before going back, and Command or Ctrl+R refreshes. Command or Ctrl+L focuses the search field. The violet focus ring shows only after a key and does not move the row; a pointer or a touch clears it. Holding Command on iPad lists the shortcuts. Opening the selected row in a second pane has not shipped.
- Deleted threads: a reader can later ask 4plebs for a thread the live site no longer has. The archive ships off, its board list is built into the app, a lookup waits until it is asked, and nothing it returns is backed up or sent with the shared cookie jar.
- Catalog: a wide window shows the open thread beside the list. A selected grid card is outlined in `color.accentMark` just outside the card, and a selected list row carries that mark as a bar on the start edge.
- Design system: a shared `:ui` module (tokens, light/dark/AMOLED theme, MediaImage, compact post row, card, reply row, state views, caption scrim) for the Compose Multiplatform redesign. The shipping apps still use the previous screens.
- Sites: Settings > Your sites on Android and iOS adds an image board by its address. Orbin looks at the site to tell vichan from LynxChan, asks you to pick when it can't tell, and refuses addresses it won't contact (anything but HTTPS, IP addresses, local and private names, `.onion`) and sites already built in. The list stays on the device and is not backed up.
- Sites: removing a site keeps its bookmarks and history, and the page offers to add it again.
- Sites: the feed, home, search, board picker and Settings follow the site list as it changes, and load several sites at once, at most four at a time, each with its own time limit, retrying only the ones that failed.

### Fixed
- Media viewer and immersive scroll: a long file name no longer runs into the page count or the Close button, a text card clears Close, the dark spoiler mark stays visible, and "Auto-advance" stays on one line. iOS hosts both screens behind their flags, which stay off.
- Catalog: a post that has a video, including one that leads with a video, shows the video badge on the card. The thumbnail is the picture when the post has one, and tapping that thumbnail opens that picture.
- Errors: in a right-to-left layout, the period at the end of an English error sentence stays after the sentence.
- Deleted threads: a rate-limit wait of an hour or more is read in hours. Back on the archive screen closes the thread.
- Tab bar: the selected tab's pill has a violet outline, so the selection is visible on the light background. A long label at the largest text size ends in an ellipsis instead of running into the next tab.
- iOS: the Jump Bar, and the other sheets the reader presents from inside the Compose root, are in the accessibility tree. Each Jump Bar row is one button, titled with its subtitle, and named `jump-bar-entry-<id>` (Home is `jump-bar-entry-home`). Escape dismisses the sheet (Done is the cancel shortcut); the reader's other hardware shortcuts are left alone.
- Deleted threads: a `Retry-After` of 0 seconds, or any value that parses as 0, waits 60 seconds. A negative, empty, or non-numeric value also waits 60 seconds, and a longer wait stays capped at 24 hours.
- Deleted threads: a response that stops while the body is still being read is reported as offline. No partial thread is kept.

### Removed
- iOS: the "Save search history" setting, which did nothing because iOS keeps no recent searches.
- Links: the in-app browser is removed on Android and iOS, with its "Open links in the app" setting. Links open in the system browser (Custom Tabs on Android, honouring incognito custom tabs; the default browser on iOS), and still not at all under Strict DNS. The cookies, logins and cache the old browser kept are deleted the first time the updated app starts.

### Changed
- Thread: Android opens the redesigned Thread screen with nested replies, the muted reply rail, collapse and auto-collapse, jump button and jump-to-last-seen, in-thread search, Files grid, page save, quote previews and backlinks, OP/new filters, live refresh, and 4plebs archive lookup. Android plays one https video inline with the existing player. iOS keeps the previous thread screen until the clean-room iOS inline player lands, instead of showing the redesigned thread with a still frame in place of inline video. The previous thread screen stays in the app as fallback.
- Feed: Android and iOS open the redesigned Home feed with Card, Compact, and Grid layouts, per-surface layout memory, sort tabs, pull to refresh, and Choose boards on an empty Home. The previous feed stays in the app and is not shown.
- Immersive scroll: Android and iOS offer the full-screen immersive card scroll from the redesigned Feed layout sheet, with vertical thread paging, horizontal file paging, spoiler covers, saving, and an expanded-window reply side panel. Video files show a still frame with a play badge that opens the existing player until the clean-room player lands.
- Media viewer: Android and iOS open the redesigned media viewer for images, spoiler covers, saving, and sharing. Video files show a still frame with a play badge that opens the existing player until the clean-room player lands. The previous viewer stays in the app as fallback.
- Catalog: Android and iOS open the redesigned catalog. Back returns to Boards. On a phone, tapping a thread opens that thread, and Back returns to the catalog. A wide window keeps the thread beside the list. On Android the previous board screen stays in the app and is not shown. On iOS a board in the Boards list opens this catalog.
- Boards: Android and iOS open the redesigned board directory. Favorites and followed boards are listed first, then each site. Search finds a board by its code or title. Favorite and Follow are on each row. Opening a board opens the redesigned catalog on Android and iOS. The previous directory stays in the app and is not shown.
- Library: Android and iOS open the redesigned Library. The tabs are Watched, Saved, History, and Downloads. Watched and Saved come from bookmarks. History comes from threads you open. Downloads lists transfers and saved files, and a poster's spoiler stays covered. On Android, Saved, History, Watched, and Downloads open that screen on the matching tab. On iOS this replaces the Watched, Saved, and History picker. The previous Library stays in the app and is not shown.
- First run: a new install on Android and iOS opens the redesigned setup. Choose the boards to follow. Theme and privacy are offered once and do not block reading. A reader who already follows a board stays on the current reader.
- Search: Android and iOS open the redesigned search. One query searches the boards you follow. Results, saved searches, and history are on that screen. With no board followed, search asks you to follow a few. On iOS this replaces filtering threads already loaded. The previous search stays in the app and is not shown.
- Appearance: Orbin now uses the Violet theme throughout. Any accent, custom color, or dynamic color you previously chose stays saved on your device, so returning to an older version restores it. Exported and shared theme files no longer include accent settings. Older versions of Orbin won't import those files instead of misreading them.
- Sharing: copied text is labeled "Orbin" and marked sensitive, so the system does not preview it. On iOS it stays on this device only and is cleared after 60 seconds. On iPad, the share sheet is an anchored popover.
- Sharing: only http and https links are shared, and surrounding whitespace is removed first.
- Sharing: an empty share, with no text and no link, does nothing.
- Deleted threads: a rate-limit wait is a full sentence. The not-found screen keeps the thread title and back above the offer, and the archive retry button says "Try the archive again".
- CI: the Xcode 27 simulator check runs nightly on main (07:23 UTC) and on demand from the Actions tab. A release calls that check, and publish waits for it. The check does not also start on the release tag, so the Xcode 27 runner builds each release once.
- Saved files: "Keep new saved files in Orbin" is now on by default on Android and iOS, so new saves stay in private app storage (encrypted on Android, behind App lock on iOS) unless you turn it off. Existing saves stay where they are, and a choice you already made is kept.
- iOS: with App lock on, the system's web cache is emptied each time you leave the app, as Android empties its video cache.
- iOS: cookies sites set are kept in memory only, as on Android, and any an earlier version stored on disk are deleted at launch.
- Privacy policy: says exactly what Clear local activity deletes, and describes the screen privacy shield on both platforms.
- Content: Orbin now shows media as each site serves it. The violent-media and NSFW media covers and their settings are removed on Android and iOS; only a poster's own spoiler covers a file. Offline copies saved with an app cover show the poster's original choice.
- Content: the permanent filter now covers only child sexual abuse material. The gore, shock, violence, self-harm and harsh word lists are removed; the child-abuse terms stay and cannot be turned off.
- iOS: choices saved by the previous reader (`orbin.native.*`) and hidden threads (`hidden_threads.txt`) are copied into the shared settings store on launch. A choice already stored there is kept. The old copies stay so the current reader is unchanged, and clearing local activity clears the copied hidden threads too.

## [242-Aurichalcite] - 2026-12-07

### Changed
- iOS/iPadOS: routed all WebM and remote video playback through AppGraph.client (with Referer, User-Agent, cookies, and encrypted DNS) into OrbinMediaConverter and native AVPlayer instead of WKWebView or raw AVPlayer network requests.
- Cleanup: removed 83 files and over 6,800 lines of dead code, unused Android XML resources, and stale Gradle dependencies across Android, iOS, core, and ui-next (#1070).
- Performance: enabled SQLite WAL mode and incremental vacuum for the media cache, bounded image prefetching, added Compose pager keys/contentTypes, and moved SwiftUI/KMP startup, mapping, and image decoding work off the main thread (#1071).

### Security
- iOS: made AppLockGate fail closed on Invalidated/Failed, synchronized the background privacy overlay to eliminate the app-switcher snapshot race, excluded media exports from iCloud backups with pre-configured file protection, enforced LinkPolicy sanitization and Ktor redirect policy validation, and gated media prefetching behind spoiler covers (#1072).
- Android: replaced CipherInputStream/CipherOutputStream with explicit AES-GCM tag verification and header AAD binding, added mid-stream byte caps in DownloadFetcher and VideoServer, enabled FLAG_SECURE from the first frame, sanitized backup/update snackbar errors, extended diagnostics redaction, and validated provider mapper IDs and filenames (#1072).

### Fixed
- iOS: fixed media viewer transport controls, WebM pause/seek, Slider scrubbing, gesture latching, inline text spoilers, collapsed branch labels, Home-Screen Quick Actions, and library refresh callbacks (#1068, #1069).
- Android: synced VideoPlayer controls with GalleryScreen chrome, populated durationMs when autoPlay is disabled, propagated upstream HTTP 429 through VideoServer, scoped SavedMediaLibrary dialog fullscreen flags, preserved extensions on long filenames, persisted violent-media cover state, and disambiguated AllMediaItem grid keys (#1072).


## [241-Augite] - 2026-12-06

### Changed
- iOS: removed unused Compose Multiplatform, Skiko/Skia, ui-next, and Coil3 dependencies from the iOS binary, replacing the in-app browser with a native UIKit WKWebView controller.
- iOS: moved CloudSync off the main actor, cached entitlement checks, deferred background refresh registration, isolated playback progress updates to the transport bar, and offloaded reader/download I/O from the main thread.

### Fixed
- iOS: restored reliable AVPlayer and WebM playback, buffering UI, audio-only WebM conversion, auto-advance/end handling, spoiler cover preservation on cache misses, and viewer gesture/dismissal behavior.
- Shared/Cache: made violent media covers reversible, clamped media progress/sweep bars, preserved revealed library items across list updates, and hardened SQLite media cache clear/startup and single-flight request locking.


## [240-Atacamite] - 2026-12-06

### Changed
- New app icon on Android, iOS and iPadOS: a glowing hexagon with concentric rings. It also appears on the splash and launch screens and, on Android 13+, as a themed icon.

### Fixed
- iOS: unmuting a video in the viewer no longer stops it for good. The audio switch keeps the video playing, and the play button always resumes a video the system paused.


## [239-Astrophyllite] - 2026-12-05

### Fixed
- The violent media cover catches more labels: killing, death, injury, assault, riots, police brutality, CCTV and graphic or violent footage. Bare words like shot, war, crash and gun are left out, because on most boards they mean photos, games or software.
- Search results labelled as violent no longer show their thumbnail; the post still opens behind the cover.
- iOS: covered files (spoilered, violent or NSFW) show a Covered placeholder in feeds and threads instead of their thumbnail, until opened.
- iOS: a wide thumbnail no longer widens a feed card or thread post past the screen, which cut off text and mis-sized video tiles.


## [238-Arsenopyrite] - 2026-12-05

### Fixed
- Videos play from a tap anywhere on their thumbnail. Android: taps near the edges of an inline or full-screen video no longer fall outside it under the system bars. iOS: a video's thumbnail in Home and board feeds plays it, and the rest of the row still opens the thread; in threads, the visible thumbnail is exactly the tap area.


## [237-Argentite] - 2026-12-04

### Changed
- iOS: upgraded NativeMediaViewer with playback controls, MP4/WebM conversion fallback, always-visible Close button, and left-edge/single-item swipe-to-dismiss (#1045, #1047, #1048).
- Android: added viewer Loop option and file-backed media sharing (#1044).

### Fixed
- iOS: fixed Swift/Kotlin bridging types in NativeMediaViewer and prevented video/WebM players from trapping users without a back/close action (#1047, #1048).
- Android: show Retry on every media load failure in full-screen viewer (#1044).
- Stability & security: hardened iOS/Android against stress-test crashes, races, and OOMs, and hardened media, network, provider, iOS privacy, and CI workflow env vars (#1040, #1042, #1043).


## [236-Arfvedsonite] - 2026-12-03

### Changed
- Android: grouped ~72 settings out of More settings into Navigation & bars, Feed layout, Gestures & swipes, and existing sections (#1034).
- iOS/iPad: streamlined NativeMediaViewer overlay controls, added native swipe actions and sheet Done buttons, and switched Settings to NavigationStack on iPad (#1034).

### Fixed
- iOS/iPad: moved image fetching and board/library/feed mapping off the main thread, added 128 MB maxPixelSize image caching with synchronous hits, throttled scroll-offset bridge updates, and cached visible posts across thread views and keyboard navigation (#1034, #1036).
- Android: deferred legacy cache deletion off DI startup, moved backup I/O and collection mapping to background dispatchers, bounded image preloading, throttled VideoServer/MediaVideo polling, memoized Compose screens, and replaced ElevatedCard with flat Card in BoardGalleryScreen (#1035).


## [235-Aragonite] - 2026-12-02

### Fixed
- iOS: added ImageIO downsampling and in-flight URL coalescing in `OrbinRemoteImage`, offloaded rich-body parsing and feed/post record mapping off the main thread, parallelized board fetches, guarded `AVAudioSession` activation, and fixed iPad share popover, multi-window app lock, and `NSLock` synchronization (#1031).
- Android: deferred `WhatsNewRepository` initialization and legacy WebView cleanup off startup/main thread, dispatched `VideoPlayers.evict()` releases to the main looper, synchronized `VideoServer` and `MediaVideo` release scopes, enabled concurrent batch image prefetching, and fixed gesture/scroll-key bugs (#1031).
- Shared KMP & CI: synchronized download and cloud-store mutations, preserved explicit URL schemes in comment markup, and hardened CI system-image installs and token masking (#1031).


## [234-Aquamarine] - 2026-12-02

### Fixed
- iOS: eliminated per-row SwiftUI `List` re-renders during thread scrolling, matched thumbnail placeholder heights, and moved `UIImage` decoding off the main thread (#1026).
- iOS: prevented `UIPageViewController` from interrupting vertical swipes, removed competing drag gestures on media pages, disabled WebM internal scroll, stopped downloading full video URLs as image thumbnails, and released `AVPlayer` decoders/buffers immediately when leaving a video page (#1026).
- iOS: broke a `ComposeUIViewController` retain cycle in `NativeUiLinks.presentBrowser` using `WeakReference` (#1026).
- Android: constructed `ExoPlayer` with `applicationContext` instead of an `Activity` context so `OffFrameRelease` never retains a closed activity (#1027).


## [233-Apophyllite] - 2026-12-02

### Fixed
- Android: initialized Compose Multiplatform's Android resource context in the isolated `:browser` process via `EnsureComposeResourcesContext` so opening links in the in-app browser no longer crashes with `IllegalStateException: Android context is not initialized` (#1022).


## [232-Apatite] - 2026-12-02

### Added
- iOS: exposed **iCloud sync**, **Sync now**, **Delete iCloud data**, **Export backup**, and **Import backup** directly in **Settings -> Data & Storage** (#1017).
- iOS: added vertical up/down paging (`NativeVerticalMediaPager`) across all photos and videos in a thread (#1018).
- Android: enabled center-snap fling behavior (`SnapPosition.Center`) in **Full-height cards** mode so swiping up or down automatically centers each card (#1019).

### Fixed
- iOS: moved the media viewer top bar above the player and compacted its controls into a `...` menu so `AVPlayerViewController`'s maximize and ellipses controls are never cut off on iPhone or iPad (#1018).
- iOS: added `thumbnailUrl` to `NativePostRecord` and `NativePostNode` so thread photos and videos load proper thumbnails via `OrbinRemoteImage` (#1018).
- CI: split `Deploy Pages` (`pages.yml`) into separate `build` and `deploy` jobs to eliminate the artifact metadata lookup race (#1016).


## [231-Anthophyllite] - 2026-12-01

### Added
- iOS: persisted native display preferences (`iosCompactPosts`, `iosLargeCards`, `iosCommentTheme`, `iosTextSize`) in `AppSettings` and `SettingsStore` for JSON backup and iCloud sync continuity, and updated `docs/upgrade-summary.md` (#1009).

### Fixed
- iOS: unwrapped `KotlinBoolean` callbacks (`amoled`, `compact`, `large`) with `.boolValue` in `NativeRootView.swift` so the Release/TestFlight archive compiles cleanly (#1011, superseding #1010).
- iOS: included starred boards alongside followed boards in `nativeFeedBoards` so Home populates on fresh installs, updated Jump Bar copy, and updated `StartupSmokeTests` for the native first run (#1013).

### Security
- iOS & Android Strict DNS: gated `ReaderUriHandler`, `NativeUiLinks.open`, and `OrbinUriHandler.openUri` on `allowsSystemNetworkFeatures` so links do not bypass Strict Encrypted DNS; hardened `FourchanWebSearch` WebView settings (`MIXED_CONTENT_NEVER_ALLOW`, `safeBrowsingEnabled`, third-party cookies disabled, `LinkPolicy.sanitize`) (#1012).
- Privacy & History: enforced `saveBrowsingHistory = false` in `SessionThreadMemoryRepository` so disabling browsing history clears and skips persistent/session thread memory writes (#1012).
- Clipboard & Media: enabled `UIPasteboardOptionLocalOnly` with 60s expiration in iOS `copyToClipboard` and `nativeCopyLocalOnly`; marked Android clipboard writes `EXTRA_IS_SENSITIVE` and auto-cleared fallback URL copies; stripped container metadata (`-map_metadata -1`) during iOS WebM-to-MP4 conversion (#1012).
- Storage, Clearing & CI: used `WKWebsiteDataStore.nonPersistentDataStore()` for iOS in-app browsing, excluded `Documents/Orbin/Threads` from iCloud backups with file protection, completed iOS/Android activity and locked-exit cache clearing, hardened TLS bootstrap/redirect checks and `//` href filtering, silenced release logs in `:browser`, and removed persisted git credentials from CI workflows (#1012).


### Fixed
- iOS: Home includes starred boards as well as followed ones. A fresh install follows nothing and the native reader has no follow action, so Home stayed empty. Starring a board now fills it.

## [230-Anorthite] - 2026-12-01

### Fixed
- Android: the fullscreen media viewer's mute toggle works again, and the viewer uses the Material 3 layout.
- iOS native reader: Posts and Boards load every site at once and show each as it arrives, with a spinner while loading. When a site fails, the reason shows with a Try again button instead of a blank screen. A network failure also explains Orbin's encrypted DNS requirement. Boards has pull to refresh.
- iOS native reader: Library shows Watched, Saved and History from your bookmarks and reading history.

### Removed
- iOS: the legacy Compose interface and the Native iOS reader setting. The native reader is the only iOS interface.
- NSFW hiding on both platforms: the Hide NSFW boards and Reveal NSFW each session settings, and the onboarding switch. A fresh install no longer hides NSFW boards. Boards whose details fail to load are no longer hidden as possibly NSFW, which could leave every feed empty. Cover NSFW media and Cover violent media stay, as do the permanent content filter and Hide NSFW in recents.


## [229-Ankerite] - 2026-12-01

### Added
- Android: board about sheet (`BoardAboutSheet`), plus expanded Sync navigation and floating action sheet controls.
- iOS native reader: iPad `NavigationSplitView` sidebar layout and scene-restored thread selection.

### Changed
- Android: refined `SwipeToReturn` gesture handling and thread/board navigation ergonomics.
- iOS native reader: enhanced `NativeMediaViewer` and `NativeThreadView` parity across media and thread interactions.

### Fixed
- iOS: fixed `List` sidebar selection binding in `NativeRootView` for Release archive builds.


## [228-Anhydrite] - 2026-11-30

### Added
- Android: reply swipes, new-reply highlighting, OP badges, colorful thread indent guides, reply filters, inline quote previews, volume-key navigation and live thread refresh.
- Android: remaining Sync-style reader settings (General, Feed layout, Posts, Filters, History, Link handling and Animations), saved under `android_reader_settings`.
- Android: media viewer Details handle (name, format, size and position), tinted media background, one-finger double-tap zoom, pinch-zoomable clips and separate thumbnail/image/clip preload settings.
- Android: post card peek-on-long-press, muted card autoplay, mark-read-on-scroll, sticky/closed/archived status marks and Share as image.
- iOS native reader: separate post and reply swipes, long-press context menus, Swipe Anywhere to Go Back, status-bar tap to scroll to top/back and the Jump Bar (Cmd-L).

### Changed
- Shared swipe and long-press action model in `:core:model` (`SwipeActions.kt`) supporting both iOS edge swipes and Android sequential swipes.
- Android reader theme and font configuration unified under `ReaderTheme` with timer-based night mode, custom accent color picker and shareable themes.

### Fixed
- Android: post swipe animation state, lint checks and settings registry tests across all reader preference groups.


## [227-Anglesite] - 2026-11-30

### Added
- Android: the remaining Sync-style reader settings are in Settings, grouped as General, Feed layout, Posts, Filters, History, Link handling and Animations. They are saved under `android_reader_settings` and each one changes something in the app: text size, confirm before exit, swipe a thread to go back, incognito keyboard and custom tabs, data saving (which keeps Sharp previews from loading full-size stills in the feed), download folders, the current feed layout (image above title, full width, single-line titles, thumbnail side, type badges, action buttons, thick dividers, text-preview border and columns), foldable and tablet column counts, default catalog sort, author and scrollbar, new-reply counts and page dividers, long-press to select text, show or hide image, GIF, album, video and text posts, hide the app switcher preview when NSFW boards can appear, fade opened thumbnails, a transparent status bar, bottom-bar labels, an expanded toolbar and quick-return, plus short image fades and a hide-row animation.

- Android: the media viewer has a Details handle at the bottom: drag it up or tap it for the file's name, format, size and position. Pictures sit on a dark tint of their own colors (Settings → Appearance → Tinted media background), double-tap and drag up or down zooms with one finger, clips can be pinch-zoomed, and Settings → Data and storage chooses separately when thumbnails, full images and clips load ahead.
- iOS native reader: separate post and reply swipes, each with a short and a long swipe on both edges and a coloured background, set in Settings and shared with the other reader's swipe settings. Long-press a post or reply for a preview and its actions (watch, save, hide, share, open media, copy link and more; all read-only).
- iOS native reader: "Swipe Anywhere to Go Back" in a thread (off by default), and tapping the status bar goes to the top, then back to where you were on a second tap.
- iOS native reader: the Jump Bar lists Home, All, your favorites and every board, opens any board by typing its code, adds or removes favorites (also from the star inside a board), sets the board to open on launch, and opens with Cmd-L.
- Android: hold a post's picture on Home or in a board to see it large, and let go to close it (Settings → Appearance → Peek media, on by default).
- Android: cards can play their video or GIF muted while they're the card in view: Always, Wi-Fi only or Never (Settings → Appearance → Autoplay in cards, Never by default). Playback goes through the app's own media pipeline.
- Android: an option to mark threads read as you scroll past them on Home or in a board, while browsing history is saved (Settings → Appearance → Mark read on scroll).
- Android: sticky, closed and archived threads show a pin, lock or archive mark on their cards, and Slides show the board's icon.
- Android: "Share as image" in a post's long-press menu shares the card as a picture through the system share sheet.
- Android: More Actions has a Dim screen tile that puts a dark layer over the app for reading in the dark; tap it again to turn it off.
- Android: long-press any post on Home or in a board for a menu of actions (Watch, Save, Hide, Share, Open media), led by your swipe actions. Before, long-press only toggled Watch on large cards.
- Android: tapping Posts while on Home scrolls back to the top, and an option makes Back on Home open your boards instead of leaving the app (Settings → Appearance → Back opens the drawer).
- Android: an option to hide the toolbar and bottom bar while you scroll down Home or a board, bringing them back as you scroll up (Settings → Appearance → Hide bars while scrolling).
- Android: swipe a post right to step through up to three actions of your choice (Watch, Save, Hide, Share, Open media), with an optional vibration at each step, on Home and in board catalogs. Swipe left to hide is now its own switch. Set them in Settings → Appearance.
- Shared swipe and long-press model in `:core:model` (`SwipeActions.kt`): one `SwipeAction` enum (read-only imageboard actions with platform-neutral icon and colour tokens) with two layouts per surface (posts and replies): `EdgeSwipeSet` (leading/trailing short and long slots, used on iOS) and `SequentialSwipeSet` (on/off, first/second/third action, vibrate, used on Android), plus a separate `swipeToHidePosts` switch. Pure resolvers `resolveSwipe`, `resolveSwipeOffset`, `resolveSequentialSwipe`, `resolveSequentialOffset` and `longPressMenuActions` work for both layouts.
- `AppSettings.swipeSettings` and `SettingsRepository.setSwipeSettings`, persisted under `swipe_settings`. Saved four-slot post swipe settings migrate into the edge layout automatically, and both formats are kept in step while the current iOS settings screen still writes the old one.
- Android: more control over the look, in Settings → Appearance. Night mode can run on a timer (pick when night starts and ends), any color can replace the accent with a color picker, and post titles, body text and replies can each have their own font (Default, Condensed, Serif or Monospace, all open-licence). Themes can be saved, shared as text through the share sheet, and imported by pasting that text back.

### Changed
- iOS: the native reader is off by default again while it is completed, so everyone gets the reader that honors every privacy setting. If you turned it on yourself, it stays on. Its setting is now called "Native iOS reader".
- The Android settings for the feed are named for what they do: Feed layout, Navigation style and Floating button long-press.
- iOS: the native reader's feed, board list and thread rows (reply nesting, times, new-reply marks, rich bodies) are now built by shared Kotlin presentation models with host tests, and SwiftUI only draws them. Its code uses neutral Native names; stored settings are unchanged.
- iOS: in the native reader, feed thumbnails, web links in posts and the Settings tab's links now go through Orbin's own connection and link rule.

### Fixed
- iOS: in the native reader, the lock and privacy screen now also cover the media viewer, sheets and the in-app browser, not just the screen underneath.
- iOS: with Strict encrypted DNS on, the native reader no longer lets the system's video players look up sites themselves: it plays a copy Orbin fetched over encrypted DNS, as the default reader does.
- iOS: the native reader's images and saves now go through Orbin's own connection. Saves respect "Private saved files" and "Ask before saving to Photos", and appear in Downloads.
- iOS: links in the native reader follow "Open links in the app" and open in Orbin's hardened browser, and its WebM player no longer shares site data with that browser.
- iOS: the native reader now honors the app lock and screen privacy. With Face ID lock on, it opens locked, locks again after the app goes to the background, and is hidden in the app switcher, as the default reader already was.
- iOS: the native reader now applies content filters, the sticky thread setting and the NSFW hide to its feed and board list, as the default reader already did.
- iOS native UI: thread replies nest under the posts they quote, and tapping a post header folds its whole branch.
- iOS native UI: the jump button moves to the next top-level reply below the current place, and stays where it is dragged.
- iOS native UI: Share opens the share sheet with the thread's title and web address.
- iOS native UI: feed and thread rows show how long ago they were posted, new-reply marks and the opening post's thumbnail.
- iOS native UI: post bodies show quote links that jump within the thread, greentext, spoilers and tappable web links.
- iOS native UI: comment theme, compact posts and hidden threads are kept across launches.
- iOS: the native interface's Settings tab now shows the shared Orbin settings (theme, AMOLED black, accent, catalog view, sharp previews, hide NSFW, cover violent and NSFW media, app lock, screen privacy, encrypted DNS, history, playback defaults, saved files, thread reading, clear activity and About), written through the same settings store, so they no longer require turning the native interface off. Backup, iCloud sync, filters, feed columns, per-site playback and cache clearing stay in the full settings behind a "More settings" row.


## [226-Andradite] - 2026-11-29

### Changed
- Platform-native UIs (`usePlatformNativeUi`) are now enabled by default on Android (Material 3 Expressive) and iOS (native SwiftUI/UIKit reader), with a toggle in Settings to switch back to Orbin Plus at any time.

### Added
- Reactive iOS root view controller switching, with a toggle for the native reader in its Settings tab.


## [225-Andesine] - 2026-11-29

### Added
- Android Material 3 Expressive UI mode (`:ui-sync`): opt-in theme with dynamic color, all 6 view modes (`Cards`, `Full-height cards`, `Slides`, `Compact`, `Smaller cards`, `List`), sliding drawer, navigation rail, FAB actions, and thread comment-nav bar.
- iOS native SwiftUI/UIKit reader: opt-in 5-tab experience with 4-slot customizable swipe gestures, haptics, rainbow/ocean thread indent bars, and gesture media scrubber.
- Settings → Appearance preference (`usePlatformNativeUi`, Android layout/FAB/dynamic-color options, and the iOS 4-slot swipe configuration) persisted in DataStore while keeping Orbin Plus as the default.

### Fixed
- Updated `ConnectionMigrationsIosTest` to assert `OrbinDatabase.VERSION` (`10`) after running `OrbinSchemaMigrations.all` on iOS.


## [224-Andalusite] - 2026-11-28

### Added
- Orbin Plus multi-tab thread switcher: switch between open threads in one tap from the thread tab bar on Android, iPhone, and iPad.
- Fast thread and reply navigation: long-press the thread title to jump to the bottom, and step through expanded reply chains with Prev and Next controls.
- Hold-for-2x video playback speed: press and hold on videos in the fullscreen viewer for temporary 2x speed with an on-screen 2x indicator.
- RegEx post highlighting: configure filter rules with a Highlight action to accent-tint and mark matching posts without hiding them.

### Changed
- Orbin Plus is now the single unified default GUI across Android and iOS, retiring the separate Coral/Pulse interface switcher.
- Updated Android compileSdk to 37.1, Compose BOM to 2026.11.01, and migrated Compose text fields to state-based APIs.


## [223-Anatase] - 2026-11-28

### Added
- Orbin-Pulse (experimental): enable the new single-stream interface in Settings -> Interface -> Pulse on Android, iPhone, and iPad.
- In-stream lenses and command palette: long-press, press `/`, or tap Menu for centered controls, stream filtering, and switching between Home, Watched, Feeds, Saved, History, Clips, and Settings.
- Link clipping and export: clip links from post text or threads (capped at 500 newest on device), copy or remove clips in place, and export clips as plain text or Markdown.
- Pulse thread reading and media: post references, greentext, unread/needs-you indicators, Watch/Save/Clip/Mark-all-read commands, inline media previews, fullscreen viewer, and latest-100 windowing for long threads.

### Changed
- Stream lines animate reordering and in-place action expansion, with hairline dividers, auto-focused command input, and active filter indicators.


### Added
- Android, Pulse interface: a thread now shows each post's text line by line, with greentext and tappable `>>` references that scroll to the post they name. Unread replies carry a NEW label and clear as you read them, and watched threads with new replies come first in Home, marked with their count.
- Android, Pulse interface: Watched, Saved, History and Clips are now lines of the stream itself instead of other screens. Tap [clip] beside a link in a thread to keep it; Clips lists them newest first, and the controls copy them as plain text or as a Markdown list. A link is only ever shown as text, and only well-formed `https` links can be clipped.

### Added
- Android: an experimental Interface setting (Settings, Appearance) switches Home and thread reading to Pulse, a single stream of text lines with a centered controls pop-up opened by holding the screen. Coral stays the default, Watched, Saved and Settings still open their existing screens, and the choice is kept in backups.

## [222-Analcime] - 2026-11-28

### Added
- iPhone and iPad: links open in Orbin's own browser too, as a screen of the app, so App lock and the screen privacy shield cover it. It keeps sites' logins until you clear local activity and blocks pages from your camera, microphone, location and other apps. Turn off "Open links in the app" in Settings to keep using your default browser.
- Android: links open in Orbin's own browser, so you stay in the app. It runs separately from the reader, keeps sites' logins until you clear local activity, and blocks pages from reaching your camera, location, files or other apps. Turn off "Open links in the app" in Settings to keep opening links in your default browser.

### Changed
- On iPad and Android tablets, a thread opened from Home opens beside the feed, which stays on the left, as threads from a board, Saved, Watched, History and search already did.
- The side-by-side view now starts at 700 points wide instead of 800, so it covers every iPad in portrait, including iPad mini. Split View halves still show one pane at a time.

### Security
- Android and iOS now check links with the same rule, and Android rejects malformed links (spaces, backslashes) it previously let through.


## [221-Ammolite] - 2026-11-27

### Performance
- On Android, each video tile in a thread gets its own player again instead of sharing one, which fixes the scroll stutter in threads with videos that came with 220.
- On Android, players for videos that scroll away are stopped right away and released about half a second later when the app is idle, never in the middle of a frame.
- iPhone and iPad keep reusing video players across a thread, unchanged from 220.


## [220-Ametrine] - 2026-11-26

### Performance
- A thread now uses one text-selection container for the whole post list instead of one per post. Selection can span several posts, and copying still works after the selected post scrolls off screen.
- Inline video players are reused across a thread instead of creating a new one for each video.
- Video tiles in a thread no longer redraw on every scroll frame, and a video starts about 0.15 seconds after you stop on it.
- List-row pills, badges and placeholders on iPhone and iPad no longer use clip layers, which cuts the offscreen layers per screen substantially (the catalog grid goes from 108 to 38). Android drawing is unchanged.
- Recorded a fresh Android startup profile.

### Testing
- The thread scroll benchmark now uses long, selectable posts and inline videos, so thread-scrolling changes can be measured against the content they affect.
- Added a test that selecting text in a thread, scrolling, and copying does not crash and puts the expected text on the clipboard.


### Performance
- On iPhone and iPad, catalog grids, cards and lists and thread posts draw with fewer offscreen layers while scrolling: label pills, media badges and placeholder tiles paint their rounded fill directly instead of clipping. Android draws them as before. Placeholder gradients are now built once on both. Nothing looks different.

## [219-Amethyst] - 2026-11-23

### Dependencies
- Updated the Android Gradle plugin to 9.5.2, KSP to 2.3.14, kotlinx-serialization to 1.13.0 and Gradle to 9.9.1.
- Updated the test tooling: Robolectric 4.18 and Roborazzi 1.79.0.

### Reliability
- Builds download dependencies from Google's mirror of Maven Central first, so Maven Central rate limits no longer fail them.

### Testing
- The iOS video-replay test now reports the step it stalled on, the video's state and the player view's window and size when it times out, to diagnose an intermittent failure on iOS 27.


## [218-Amblygonite] - 2026-11-21

### Added
- Scroll-to-top and scroll-to-bottom buttons in threads, board catalogs and the home feed. They appear while you scroll a screen or more from the top and fade two seconds after you stop.


## [217-Amber] - 2026-11-18

### Testing
- Added a weekly Xcode 27 check that builds the iOS app and runs its tests on an iOS 27 simulator, ahead of App Store Connect requiring the iOS 27 SDK from April 2027.


## [216-Amazonite] - 2026-11-18

### Fixed
- Videos playing in Android grid and catalog tiles now fill the whole tile instead of playing smaller with part of the still thumbnail frozen around them.


## [215-Almandine] - 2026-11-18

### Security
- iOS now always requires encrypted DNS for the app's own requests; previously a default install used the device's resolver.
- Strict encrypted DNS turns off 4chan web search on both platforms; on iOS it also turns off video previews, keeps saves in the app, and plays video from a copy the app downloads over encrypted DNS.
- Android's 4chan search web view no longer leaves cookies or site data on disk: they are removed when the search closes, when local activity is cleared, and at the next launch.
- The local video streaming server now requires a per-session token and rejects oversized requests, so other apps on the device cannot see which video is playing.
- With App lock on, Android empties its streaming video cache when you leave the app, except the video that is open.
- iCloud sync stores what you follow and save in CloudKit encrypted fields.
- Saved thread pages no longer contact the site when opened and carry a content security policy.
- Update downloads are capped at 200 MB; iOS WebM conversion accepts only WebM's own formats; releases carry a build provenance attestation.

### Fixed
- Fixed Android video playback through the local streaming server, including short clips that finish before the player connects.

### Changed
- Rewrote the privacy policy and security policy to list every host the app contacts, iCloud sync, web search, reverse image search and the limits of encrypted DNS and App lock.


## [214-Allanite] - 2026-11-16

### Changed
- Aligned Coil cache precision between preloaders and UI image requests and set synchronous thumbnail placeholder cache keys to prevent blank flashes while scrolling.
- Defaulted image rendering to medium filter quality for cleaner scaling.
- Wired network-aware sharp preview selection into inline thread media and thread file albums.


## [213-Alexandrite] - 2026-11-16

### Added
- Added Sharp previews (Always, Wi-Fi only, Never), defaulting to unmetered connections with Data Saver or Low Data Mode off. Card and grid previews keep thumbnails for videos, GIFs, unknown file sizes and images larger than 4 MiB.

### Changed
- Unified primary navigation around Boards, Feed, Library and Settings, with Watched, Saved and Downloads together in Library.
- Improved board labels, grid title contrast, orange accents, magenta error indicators and underlined quote links.
- Added navigation tooltips for large text and refreshed startup profiles for Home, Feed and Card view.

### Fixed
- Fixed iOS thread media opening as Not found after a refresh that returned unchanged content.

### Testing
- Expanded shared navigation, preview-policy and accessibility regression coverage, and made bundled iOS UI tests deterministic.

## [212-Albite] - 2026-11-15

### Fixed
- Resolved iOS delivery validation for bundled media tools without enabling camera access.
- Show a clear connection error when first-run board loading fails instead of long platform networking details.
- Keep Retry and setup navigation reachable when an error or large text would otherwise push them off screen.

### Testing
- Added regression coverage for failed first-run board loading and successful retry with long native error details and large text.

## [211-Alabaster] - 2026-11-15

### Fixed
- Prevented disposal of a previous iOS player from clearing the display controller after its replacement video had attached.

### Testing
- Exercised WebM replacement and reopening with real protected app-owned files while retaining local-file privacy restrictions.
- Bounded nested native-player polling and frame-cache cleanup, and made foreground polling tests use one deterministic test clock.
- Enabled independent Swift build, conversion and startup diagnostics after a native-test failure while preserving failed validation gates.
- Added native crash-report collection to support diagnosis of platform failures.


## [210-Agate] - 2026-11-15

### Added
- Added nested and flat conversations, recursive branch folding, poster-ID pages, post hiding, keyword and regex filters, durable reading positions and visibility-based unread tracking.
- Added independent board favourites and a favourites feed, five catalog sorts, and validated pasted thread links for registered sites.
- Added full-site 4chan search with visible verification, real result pagination and native Orbin content filtering; followed-board search remains available across sites.
- Added a saved-media library with offline viewing, selection, bulk sharing, export and deletion, while retaining saved threads and transfer history.
- Added gallery media filters, reverse image search, file details, optional video-end advance and native player handoffs between inline and fullscreen viewing.
- Added native WebM-to-MP4 conversion for iOS Photos exports, retaining the original file and using protected temporary output.
- Added automatic last-loaded thread copies for bookmarks and persistent visits, with an explicit offline notice and retry action.
- Added ZIP backups containing portable preferences, collections, reading data and owned media, with integrity validation and compatible JSON imports.
- Added Orbin and fifteen accent themes, session-only NSFW reveal and history, private saved-file destinations, and a combined cache-size and clearing action.

### Changed
- Restored image and text threads to Home and kept favourites, follows, saved threads and watched threads independent.
- Extended tablet source-and-reader layouts to search, saved threads, history and watched threads, preserving selection and scroll state across window changes.
- Added hardware keyboard commands, secondary-click menus and page swipe-back while preserving text editing, media gestures and system text sizing.

### Fixed
- Preserved quote-return positions, gallery-to-post navigation, temporary content covers, and private reading state across navigation and lifecycle changes.
- Distinguished live, archived and deleted bookmarks and added confirmed collection cleanup and reading acknowledgements.

### Testing
- Added source-qualified persistence, filtering, navigation, media-library, offline-copy, archive-integrity, privacy and native media regression coverage.
- Added native CloudKit transport and merge tests for optionally entitled iOS builds; production iCloud activation remains separately provisioned.


## [209-Aegirine] - 2026-11-14

### Changed
- Applied NekoSurf-inspired surfaces, rounded controls, image-led catalogs and navigation across Android and iOS while retaining Orbin branding and existing browsing, saved-thread and media actions.
- Replaced the settings directory with one grouped page containing an Orbin identity card, inline choices and all existing settings, search and platform actions.
- Placed default thread media below comments with bounded full-width previews, and updated the media viewer with gradient overlays and rounded playback controls.
- Used the native iOS system font while retaining Android Roboto and uncapped system text sizing on both platforms.

### Added
- Added a left navigation rail on primary pages at window widths of 840dp and above, preserving phone bottom navigation and screen state across resizing.

### Testing
- Added grouped-settings, playback-action, text-sizing, RTL, adaptive-navigation and layout regressions; refreshed shared visual references for the new design.


## [208-Adamite] - 2026-11-14

### Added
- Added local HTTP loopback video streaming and an encrypted video cache with configurable cache size in Settings.

### Changed
- Updated the Home feed to use full-width cards with refreshed catalog, thread, and navigation styling.
- Raised Android minSdk to 35 (Android 15) and removed obsolete pre-API 35 compatibility checks.

### Fixed
- Improved inline video playback and scrolling smoothness across feeds and threads.
- Restored standard splash screen startup behavior and updated Android and iOS smoke tests.


## [207-Actinolite] - 2026-11-14

### Added
- Added a full-screen welcome splash on first run that expands into Appearance, Privacy & content, and Board selection steps on Android and iOS.
- Added a full-screen update setup and migration screen with theme selection when updating to a new release.

### Changed
- Refreshed board icon badges for 4chan and BBWChan boards and updated visual test goldens.

### Testing
- Added unit tests for the multi-step setup wizard and updated Android and iOS startup smoke tests for the new setup flow.


## [206-Sea-Beet] - 2026-11-13

### Added
- Added Card view to Feed and board catalogs: one full-width card per row with a larger image preview, alongside the existing Grid and List layouts.
- Added Card to Appearance settings and layout menus; the Home layout button cycles Grid, List and Card.
- Added Card view to Thread view alongside Posts and Files; the Thread layout button cycles Posts, Files and Card view.

### Changed
- Saved Card view as a shared layout preference on Android and iOS, including backup restoration, while retaining existing Grid and List selections.

### Fixed
- Opened known selected attachments immediately while the rest of their thread loads in the background, retaining the selected player when the playlist expands.
- Corrected iOS WebM buffering and playback readiness reporting, and held next-video preloading until the current video is ready.
- Batched Android encrypted video-cache writes in 64 KiB chunks while continuing to deliver network packets immediately to the player.

### Testing
- Added full-width Card geometry, mode selection, navigation and accessibility regressions, with shared screenshots for phone and tablet layouts.
- Expanded preference, backup and destination tests to cover Card persistence and installed Android layout switching.
- Added delayed-thread, selected-player continuity and video-readiness regressions, plus cache streaming, cancellation, truncation and failure tests.

## [205-Nopales] - 2026-11-13

### Added
- Shipped the Coral card-stack app icon, matching splash artwork, and in-app branding.
- Completed Coral layouts across Feed, Search, Downloads, Settings, saved and watched collections, history, media walls, and two-pane browsing on Android and iOS.
- Added inline Feed layout controls, live download badges, persistent primary navigation, and a scroll thumb for long threads.
- Added persistent media download controls, double-tap saving, swipe dismissal, playback-speed options, and downloading the rest of a thread.

### Changed
- Consolidated shared typography, corner radii, and reader-facing strings while keeping the app read-only.
- Kept first-run board setup, followed-board Feed scope, saved layout preferences, and system Dynamic Type behavior across the redesigned screens.

### Fixed
- Matched Android and iOS status-bar icons to the white Coral header while retaining light icons over full-screen media.
- Preserved the surrounding text scale in dialogs and kept long actions visible when space is limited.
- Separated media titles and counters from touch controls in narrow large-text layouts, including right-to-left text.
- Opened the selected Feed or catalog attachment using source-qualified identifiers and exact thumbnail anchors, including Lynx sources.
- Kept media navigation separate from the thread-comments preference and avoided inserting a comments page beneath the media viewer.
- Removed duplicate accessibility announcements from the wordmark and primary navigation, and kept large-text source labels readable.
- Retried Android media downloads after a network error, a timeout, or an HTTP 408, 429 or 5xx, instead of marking them permanently failed, and resumed a partial file with a Range request when the server supports it. Downloads wait for a network connection, back off between attempts, and at most three run at once to the same host, through the same rate-limit handling as video playback.
- Removed the 30-second overall request timeout on the shared iOS HTTP client so a large download or media transfer is no longer cut off mid-transfer; stalled connections still time out after 30 seconds.
- Stopped a second save of the same file from queueing another download when one is already queued, running, or completed and still on the device. A failed save, or a completed one whose file has been deleted, is retried on the existing record.

### Testing
- Added normal and 200% text-scale regressions for dialog windows and narrow right-to-left media toolbars.
- Expanded shared UI, download-queue, media-selection, playback, gesture, navigation, and accessibility regressions for the completed redesign.
- Added unit tests for download retry versus permanent-failure classification, for HTTP Range resume (206 append, 200 restart, 416 complete or restart), and for the per-host download cap and WorkManager network constraint.
- Added unit tests that enqueueing the same URL and path twice keeps a single record, re-queues a failed or missing file, and leaves a different folder as a separate download.
- Added a host stress test that queues 100 downloads through 429, 503, and mid-body disconnects, and requires every file to finish once, with no duplicate enqueues and no partial body in the published folder.

## [204-Moringa] - 2026-11-13

### Fixed
- Applied the iOS system text size once, preventing extra shrinking or enlargement from duplicate Dynamic Type scaling.
- Kept live iOS text-size changes synchronized with the system without requiring an app relaunch.

### Testing
- Added native composable regressions for live text-size changes and host scaling.
- Added installed-app checks for Small and Large text sizes and a cold relaunch.


## [203-Chaya] - 2026-11-13

### Security
- Applied the saved DNS-over-HTTPS provider and Strict encrypted DNS setting on iOS, matching Android, instead of always requiring Cloudflare.
- Stored iOS crash reports in Application Support files with complete Data Protection, migrating and clearing the previous UserDefaults records, and dropped the device model from those reports.
- Strengthened the iOS app lock with a this-device-only Keychain item that requires Face ID, Touch ID or the passcode (`userPresence`), created on the first successful unlock so existing users are not locked out.
- Restricted the WebM WKWebView to the local player document: navigation away is cancelled, window.open and link previews are disabled, and file-URL access is not granted.
- Removed private vulnerability-reporting instructions from SECURITY.md, the bug-report template, and related docs.

### Changed
- Documented storage, DNS, and third-party disclosure accurately per platform in the privacy policy, README, user guides, website, and F-Droid metadata stub.
- Sized grid thumbnails from the window: on a phone each catalog and Home card spans the full width with an image half the height of the area below the app bar, and landscape or wide windows split into columns that keep each image at least as wide as it is tall.
- Drew still images in grid cards from the original file, decoded to the card's size, so large thumbnails stay sharp; GIFs and videos keep the provider thumbnail.

### Fixed
- Lifted the full-screen Android video transport, seek bar, and feed progress above the gesture and navigation bars on edge-to-edge displays, including tall 20:9 phones such as the Pixel 10 Pro XL, while letting the video itself draw behind the bars.
- Stopped iOS from bursting video CDN requests when scrolling quickly: first-frame decodes and next-clip preloads wait until the page has settled, and at most two frame decodes run at once with spacing between starts, so a card that has scrolled away is cancelled before it opens the file. Fast scrolling through videos had been tripping the server's rate limit. Player observers are now removed before the item is released, and WebM JavaScript callbacks no longer resume a disposed player.
- Kept cached Home board results visible while staggered refreshes complete.
- Preserved Settings scroll position after saved screen state is restored.
- Kept the Android offline banner from covering setup headings and navigation controls.
- Kept finished, non-looping iOS WebM videos ended after returning to the foreground.
- Cancelled iOS video thumbnail extraction promptly when its card leaves the screen.
- Stopped cancelled iOS video loads from blocking later videos.

### Testing
- Added unit tests for DNS-provider mapping, file-based crash reports and UserDefaults migration, and the WebM navigation policy.
- Added regressions for the iOS video load gate: a third caller waits for a free slot, starts are spaced, and cancelling during the wait or the settle delay never starts a request; upcoming preload is released immediately when turned off.
- Added window-inset regressions that dispatch a tall-phone navigation bar and a landscape display cutout and require the gallery time bar, transport buttons, and feed progress to stay in the safe drawing area.
- Added regressions for the grid sizing rule across portrait, landscape, tablet, short and unmeasured windows, for catalog, Home and loading-grid layouts, and for sharp grid image requests on iOS.
- Added regressions for staggered Home refreshes, restored Settings, offline navigation, cancelled media loads, and finished-video foregrounding.


## [202-Arracacha] - 2026-11-12

### Changed
- Removed Home's per-thread three-dot button and its box in List and Grid views; long-press a thread or its preview to open the same options.

### Testing
- Covered long-press menus, direct taps, spoiler previews, source-qualified callbacks and accessible actions in List and Grid views.


## [201-Huauzontle] - 2026-11-12

### Changed
- Matched the supplied Clover 3.0.2 layout, compact post typography, catalog proportions, toolbar icons, drawer and album cells while retaining Orbin branding and features.
- Rebuilt Settings with Clover preference groups, summaries below labels, compact switches and anchored choice popups.
- Used verified Roboto font resources consistently across Android and iOS reader controls and text.
- Aligned standalone media toolbars and playback controls with the source-verified Clover layout.
- Removed Following and For You selectors from reader Home and scoped its video threads to explicitly subscribed boards.

### Fixed
- Kept matching media identifiers from different sites distinct in All media and preserved spoiler covers and real file details.
- Stopped favorite-only boards from appearing subscribed, entering Home, or satisfying mandatory board setup.
- Kept subscription markers associated with the correct site while switching board directories.
- Stopped playable video pages from flashing the browser fallback while preparing or paging into view.
- Avoided repeatedly reading native video duration on the UI thread during playback preparation.

### Testing
- Added regressions for independent favorites, subscription scope, cross-site board membership, reader Home controls and video-page preparation.
- Updated installed-app startup coverage to reject the obsolete social feed selectors after setup and cold relaunch.

## [200-Shungiku] - 2026-11-12

### Changed
- Replaced Home's full-screen TikTok-style pager, overlaid tabs, and action rail with reader rows and grid cards on the normal Light, Dark, or AMOLED background.
- Applied the remembered Catalog view to Home and kept For You, Following, and source selection in ordinary reader controls below the fixed app bar.
- Used native platform fonts throughout the app instead of the previous TikTok font family.
- Replaced the old custom settings switches and section headings with reader controls based on Clover.
- Presented Saved as a compact library of real thread records with source-qualified navigation inspired by dedicated readers.
- Added an explicit Home reload action and clarified that global search covers followed-board catalogs across all sites.
- Kept Home thumbnails bounded and opened videos explicitly in the existing media viewer, preserving playback settings and thread actions.

### Fixed
- Made the default Home screen follow the new reader style after first-run setup, app updates, and cold relaunches.
- Removed Home's immersive system-bar treatment while retaining full-screen media viewing.
- Kept the selected iOS media attachment stable when live thread files are inserted, reordered, or removed.

### Testing
- Replaced old Home pager expectations with reader layout, feed/source continuity, explicit media opening, accessibility, and theme regressions.
- Added deterministic Home visual coverage and an installed iOS startup assertion for the actual reader layout.

## [199-Komatsuna] - 2026-11-12

### Added
- Remembered List and Grid catalogs with a site-grouped board picker, search within the loaded catalog, sorting, and source-aware actions.
- Nested and collapsible thread replies, unread markers, and shared Files grids on Android and iOS.
- Reader loading skeletons, centered empty states, cause-specific errors, and refresh progress with Retry feedback.
- A shared reader design guide with layout and theme rules, diagrams, and an implementation and verification record.

### Changed
- Applied the green reader palette in Light, Dark, and AMOLED, with shared catalog and post cells that adapt to larger text and right-to-left layouts.
- Replaced bottom navigation tabs with fixed app bars and a drawer for Home, Watched, Boards, Search, Saved, and Settings. Child screens use Back, and Home keeps its black media feed below the app bar.
- Kept catalogs and threads side by side on wide screens while preserving catalog selection and separate reading positions.
- Simplified Appearance to System, Light, or Dark with optional AMOLED and an app-wide Catalog view. Retired color-theme and tablet-column preferences; backups containing the removed color-theme format are refused before any data is restored.

### Fixed
- Kept boards chosen during setup marked as followed in Boards; unfollowing now removes them from Following on both platforms and survives relaunches.
- Applied restored board-visibility choices during setup and let iOS show an available site's boards while another site loads or fails.
- New board follows now produce consistent backup restore counts on Android and iOS.
- Stopped obsolete catalog and thread loads when leaving a screen or hiding its pane; returning reuses loaded content, and refreshes retain loaded rows and the correct reading position.
- Kept permanently filtered content out of reused thread data and prevented stale board or thread results from replacing the current selection.
- Back closes an open drawer before leaving the reader, hidden drawers no longer expose controls to accessibility, and refresh-failure actions stay clear of system insets.
- Reserved attachment preview space, requested thumbnails at their drawn size, and kept revealing spoilers separate from opening media.

### Testing
- Verified setup and followed boards through site switching, relaunches, queued changes, and unavailable providers on Android and iOS.
- Added reader navigation, layout, refresh retention, shared presentation, thumbnail, and accessibility regressions, plus populated catalog, thread, Files, and two-pane performance and profile journeys.
- Added specification, token, and diagram checks and an iPhone/iPad reader checklist; shared logic tests run on the host while native UIKit and media tests remain on the iOS simulator.



## [198-Celtuce] - 2026-11-11

### Changed
- Reduced first-use work in board lists by building only the icons being requested, with the same artwork, colors, aliases, and fallback icons on both sites.
- Reused Home caption and activity text while updating read, watched, and saved status, preserving feed ordering, privacy filters, and playback ownership.

### Testing
- Verified board identity and alias cases, light and dark visual baselines, and feed state regressions across Android and iOS.


## [197-Okahijiki] - 2026-11-10

### Fixed
- Made Following show followed boards instead of filtering watched threads, and gave For You its own discovery feed across eligible boards on both sites.
- Kept feed tabs and source selection available during loading, empty results, and errors, and scoped catalog caches, playback, and preloading to the selected feed and source.
- Paused iOS feed playback and preloading while release notes or the privacy cover obscure the reader.
- Moved catalog filtering and media-cover processing off the UI thread so navigation stays responsive while discovery loads.

### Added
- Bounded, incremental For You catalog loading so discovery can show videos before every board has loaded.
- A thread-video destination for the Home chat button, including video attachments in replies, with explicit loading, retry, and empty states on Android and iOS.
- A global Playback setting, Open comments from chat button, which defaults off and preserves the choice across relaunches and backups.

### Testing
- Added feed-mode, source, discovery-loading, persistence, reply-video filtering, thread routing, chat-action, and settings compatibility regressions across Android and iOS.

## [196-Kai-Lan] - 2026-11-10

### Fixed
- Required at least one saved board before Start browsing can finish setup on Android and iOS; board selection stays open until the reader explicitly starts their initialized feed.
- Waited for local settings and follows before choosing the startup screen, and reopened setup for older installations that completed it with no boards.
- Serialized board writes, kept setup open on save failures, and counted subscriptions and favorites across both sites so changing the selected site cannot strand setup.
- Prevented restored navigation, shortcuts, and release notes from bypassing first-run setup, and opened the initialized Home feed across all sites.

### Testing
- Added persistence, empty-install recovery, cross-site following, save-failure, navigation, and cold-relaunch regressions, including the installed iOS application's mandatory setup flow.


## [195-Bitter-Melon] - 2026-11-10

### Added
- Full-screen vertical Home paging with Following and For You views, source selection, board navigation, captions, and independent watch, replies, save, and share controls over real 4chan and BBWChan threads.
- Active-page MP4 and WebM playback on Android and iOS, with immediate tap pause, mute, progress, double-tap watching, and bounded next-clip preloading that honors app, site, and board preferences.

### Changed
- Replaced the Instagram-style cards and floating capsule with TikTok-style media overlays and a fixed five-position navigation bar; the central cyan/pink add button opens Boards to add boards to the feed.
- Bundled official OFL-licensed TikTok Sans regular, medium, semibold, bold, and matching italic fonts for consistent shared typography on both platforms.
- Redesigned Discover boards, Saved library, Watched activity, thread comments, source-aware Search, and Settings and privacy while retaining real callbacks and all privacy, security, backup, and playback options.

### Fixed
- Kept playback ownership tied to the settled source-qualified page through cancelled swipes, filtering, and row reordering; off-screen and background feed clips cannot continue playing.
- Preserved manual pause and mute through decoder recreation while applying changed playback settings when saved pages return; made double-tap watching idempotent so rapid gestures cannot turn watching off.
- Cancelled obsolete thumbnail batches during rapid swipes and scoped video preload cleanup to its owning feed or gallery; global privacy clearing still cancels all resources.
- Matched native system-bar icon contrast to the black Home feed and restored the selected appearance on other destinations.

### Testing
- Added paging, source-identity, independent-action, search, navigation geometry, large-text, prefetch ownership, and real MP4/WebM feed playback and lifecycle regressions; refreshed shared visual baselines.

## [194-Malanga] - 2026-11-10

### Added
- Combined 4chan and BBWChan Home feed and cross-site Search over favorite and followed boards, with source filters, board shortcuts, and source-qualified saved, history, and watched-thread collections, plus direct watch, save, and share actions.
- Original topic icons for all 91 current boards across both supported sites, with provider-qualified identities, colors for light and dark themes, and deterministic fallback artwork for new boards.
- Persistent app, site, and board playback preferences with live inheritance, reset to parent settings, backup support, and autoplay, mute, loop, and preload controls in the Android and iOS viewers.

### Changed
- Replaced industrial chrome with a compact shared Android/iOS reader: monochrome default surfaces, flat anonymous posts, floating Home, Boards, Watched, Search, and Saved tabs, consistent outline icons, circular shortcuts, natural media aspect ratios, edge-to-edge media, source labels, and green quote links.
- Settings and activity now opens from the header menu as a searchable directory with task subpages, trailing values, and dedicated selection lists, retaining privacy, security, backup, update, and platform controls.
- Refined thread replies into compact avatar, author, and comment columns while preserving original-post media sizing, quote navigation, attachments, and reading position.

### Fixed
- Qualified feed, cache, search, collection, and media-wall identities by site so matching board codes and thread numbers cannot open or replace another source's content.
- Kept primary navigation available during loading and failure states and preserved each tab's navigation and reading state, including independent thread Posts/Files reading positions.
- Stopping thread watching now retains saved bookmarks, and watched references remain saved until watching is turned off.
- Honored persisted autoplay and mute preferences before starting media and retained manual play/pause intent through buffering, paging, and app visibility changes.
- Bounded upcoming-video preloading and released unused native resources when paging, closing the viewer, or disabling preload.
- Downloaded videos now use the local file data source while online videos retain the configured HTTP transport.
- Paused Android clips disable automatic Picture in Picture immediately before backgrounding.
- Reserved valid attachment preview space before decoding, including providers that publish thumbnail dimensions without full media dimensions.

### Testing
- Added real MP4 and WebM playback smoke coverage, including Android local-file sources, manual pause through backgrounding, and completed-clip replay, plus source-identity, scoped-preference, selection, navigation, and native-resource lifecycle regressions.
- Updated shared light, dark, large-text, board-icon, and iOS-mode screenshot coverage for the redesigned reader.


## [193-Purslane] - 2026-11-08

### Added
- Configurable privacy and security controls across Android and iOS: screen privacy shield to obscure app switcher previews and block screen capture (FLAG_SECURE on Android and active cover on iOS), runtime DNS-over-HTTPS provider choice (Cloudflare, OpenDNS, NextDNS, Google), strict DoH mode to prevent unencrypted system DNS fallback, and incognito toggles for search and browsing history.


## [192-Sea-Kale] - 2026-11-08

### Added
- Full structural industrial redesign overhaul across Android and iOS: instrument chassis header with live telemetry and optical aperture emblem, modular machined spec-sheet feed cassettes with viewfinder reticles, flush tactile switchboard dock with mechanical detents and active LED bars, and multi-lane mechanical thread reply trace bus.


## [191-Agretti] - 2026-11-08

### Added
- Industrial design system across Android and iOS: machined physical corner radii, custom tabular numerals, critically damped zero-bounce motion, high-contrast dark/AMOLED surfaces, and optical aperture crosshair reticle.

### Fixed
- Audio: muted video playback across Android and iOS no longer requests system audio focus or interrupts background audio; ended clips seek back to zero on replay.
- Diagnostics & Recovery: deferred SharedGraph instantiation until crash-loop checks run, and ensured complete local database/datastore reset during data clearing.
- UI Unification: eliminated double card borders on DownloadRow, brought multi-attachment horizontal pager parity to iOS threads, and fixed dynamic greentext/quotelink contrast.
- Networking & Storage: removed duplicate network interceptors, preserved explicit media Accept headers, and prevented filename index drift on multi-file attachment imports.

### Dependencies
- Bumped KSP from 2.3.12 to 2.3.13 and serialized KSP tasks to eliminate concurrency races.


## [190-Puntarelle] - 2026-11-08

### Fixed
- iOS: stopped thread thumbnails from decoding full videos, created native video players only for the visible media viewer page, and left WKWebView removal to Compose, to stop the crash when jumping to the bottom of a thread and then playing a video.

### Dependencies
- Bumped Ktor to 3.6.1, sqlcipher-android to 4.20.0, the dependency-analysis plugin to 3.20.1, and the android-build group.


### Fixed
- iOS: stopped thread thumbnails from decoding full videos, created native video players only for the visible media viewer page, and left WKWebView removal to Compose, to stop the crash when jumping to the bottom of a thread and then playing a video.

## [189-Tatsoi] - 2026-11-03

### Security
- Network: enforced bounded 16 MiB JSON reads across Vichan and LynxChan APIs, installed HTML response limits on Android Ktor clients, restricted ToS gate redirects to same-origin HTTPS, and rewrote cross-origin Referer headers.
- App Lock: cancelled in-flight biometric unlock attempts when backgrounding on iOS, gated Home Screen quick actions while locked or obscured, and applied FLAG_SECURE during Android Safe Mode.
- Storage: excluded iOS media downloads from iCloud backups with CompleteUntilFirstUserAuthentication protection, verified parent paths on saved thread deletion, and wiped SQLite media cache and clipboard temp directories on local data reset.

### Fixed
- Cache: synchronized SqliteMediaResponseCache database initialization, deferred deletion of retired chunks until active readers close, and prevented concurrent writers from clobbering in-progress entries.
- iOS: cached StartedApp as a process-level singleton in MainViewController, paused AVPlayer and WebM video playback when inactive or backgrounded, cleaned up temporary backup picker files, and observed violent media cover toggles in Browser.
- Android & UI: prevented duplicate Thread destination recreation on return from Gallery in two-pane mode, coerced pager indices in GalleryScreen and MediaViewer, persisted thread scroll positions under NonCancellable, added tap-to-reveal for spoiler post bodies, and exposed Switch accessibility roles on toggle rows.
- Providers & Media: rethrew CancellationException in ProviderDiagnostics and DownloadWorker without recording false failures, capped HTML parser nesting depth and Retry-After cooldowns, and added atomic Room transactions for REPLACE backup restores.


## [188-Mizuna] - 2026-11-03

### Refactor
- Thread: consolidated redundant thread key properties in ThreadViewModel.
- Storage: modernized test suite to use OkioStorage for cross-platform DataStore file operations.


## [187-Daikon] - 2026-11-03

### Security
- Build: OpenTelemetry API pinned to 1.67.0 for a tracestate parsing denial-of-service advisory (build tooling only; not in the app).

### Fixed
- iOS: videos (WebM and MP4) no longer stop playing after about ten in a row. Leaving a video now releases its player and decoder straight away, only the video on screen can start Picture in Picture, and video thumbnails free their memory as they are made. Still needs confirmation on a device.


## [186-Burdock] - 2026-10-31

### Security
- Release workflow: the APK is built without any signing secrets and with no write token, then signed with `apksigner` in a separate job that runs no project code and checks the result against the pinned release certificate. Checkouts no longer keep the GitHub token in `.git/config`.
- TestFlight: the App Store Connect key is only given to the steps that upload and set What to Test, is written just before the upload and removed afterwards, and XcodeGen is a pinned release verified by checksum instead of a Homebrew install.
- Post links whose text names a different site than they open now show the real host after the link.
- Settings has a **Strict encrypted DNS** option (off by default) that stops lookups instead of falling back to the network's DNS, and warns while that fallback is happening.

### Fixed
- Android: if the Keystore can't save the database key, Orbin no longer opens and then deletes your data; that session runs in memory and you are told. If the key is lost and the data has to be cleared, Orbin says so and points you to backup import.

### Reliability
- Added tests for look-alike link detection, strict encrypted DNS, the strict DNS settings row and database key loss.
- The Settings row, the database key dialogs and the iOS link change are compiled and tested on the JVM but still need confirmation on a device.


## [185-Lotus-Root] - 2026-10-31

### Security
- Release workflow: every third-party action is pinned to a commit SHA, the signing keystore only exists for the Gradle step that uses it and is shredded afterwards, the dispatch tag is validated and never expanded into a script, workflow permissions default to read-only, and TestFlight receives only the App Store Connect secrets.
- Android: another app can no longer open a thread, switch the active provider or write history through MainActivity's notification extras; only notification taps carrying a per-install token are routed.
- Saved thread archives store attachments with active-content types (SVG, HTML and similar) as inert `.bin` downloads instead of linking them as pages.
- Backup import keeps a bookmark thumbnail only if it is an https URL on that provider's own site or media hosts (Android and iOS).
- iOS: the WebM player's web views use a non-persistent data store, so WebKit keeps no media cache or cookies on disk.
- vichan/4chan media file names that would add path segments, a query or a fragment to media URLs are dropped.
- The database passphrase is resolved once per process and shared by the main database and the media cache.
- Removed the unused "Continue without app lock" path.

### Reliability
- Added tests for notification intent routing, provider media-host checks, inert archive attachments, backup thumbnail filtering and hostile vichan media names.
- The iOS player and backup changes are compiled but still need confirmation on a device.


## [184-Taro] - 2026-10-30

### Fixed
- Android: playing a single video no longer trips the CDN rate limit. A video's startup requests are now spaced out instead of fired together, the preloader no longer sends a useless request per video and leaves a blocked CDN alone, and a video refused with a 429 retries itself at most three times (with a short random delay) before offering a Retry button.
- Android: a non-429 playback or image error whose text happened to contain "429" (for example a file name) is no longer shown as "rate limited".
- A `Retry-After` given as an HTTP date is now honoured for videos.

### Reliability
- Added tests for Retry-After parsing, per-URL request pacing under a parallel burst, the bounded retry policy, preload throttling, and HTTP status detection for ExoPlayer and Coil errors.
- Real CDN behaviour still needs confirmation on an affected device.


## [183-Chayote] - 2026-10-29

### Fixed
- Reduced repeated Android GIF, image and video downloads by keeping eligible responses and exact video ranges in a bounded encrypted cache.
- Allow cached videos to play during CDN cooldown; uncached requests continue respecting server rate limits.
- Normalize video cooldown lookups so the player uses the tracked retry time.

### Changed
- The Android media cache uses SQLCipher with the existing protected database key, retains at most 128 MiB of encoded media, and excludes individual responses over 32 MiB from caching while allowing playback to stream.
- Clear-cache and local-activity cleanup include the encrypted media cache. Plaintext HTTP, Coil and video disk caches remain disabled.

### Reliability
- Added tests for repeated GIF/video playback, concurrent loads, byte ranges, cache expiry, interrupted writes, quotas and a paused player holding a response.
- Added an Android device test for encrypted media persistence and clearing. Real CDN behavior still needs confirmation on affected devices.


## [182-Crosne] - 2026-10-29

### Fixed
- Prevented restored Android activities from reusing a previously unlocked app-lock session and revoke authorization on backgrounding.
- Keep Android scheduled download metadata in the encrypted database, migrate legacy jobs, and cancel pending jobs when clearing download history.
- Removed persistent browsing response, image and video caches and clean up legacy files and video URL indexes at startup; explicit saved threads and exported downloads remain.
- Bound actual backup document and HTML challenge response bytes before allocating complete contents, including missing or misleading length headers.
- Bound iOS completed-media and fallback reads, remove oversized durable files, and clean up incomplete thread archives.
- Replaced quadratic entity decoding and percent-escape validation with bounded scans and direct character checks.

### Changed
- Browsing caches are memory-only, which may increase network use and reduce cache-based offline playback.
- Buffered iOS media saves and individual archive media entries are limited to 32 MiB; archives retain at most 256 MiB of media and preserve original links for omitted entries. Ordinary Android downloads continue streaming.
- Backup imports reject inputs over 20 MiB before decoding and retain the existing five-megacharacter parsing limit.

### Reliability
- Added regression coverage for early streaming limits, malformed and large parser inputs, Unicode backups and startup cache cleanup; 666 local tests pass.
- Validated Android checks and native iOS Kotlin compilation. Please test app-lock restoration, background downloads and upgrade cleanup on devices.


## [181-Skirret] - 2026-10-27

### Added
- Virtualized grouped feed and thread cards with LazyListScope.groupedItems to improve scroll smoothness.
- Unified design system tokens, typography scales, and surface elevation across phone and tablet themes.

### Fixed
- Eliminated 52dp jumpy scroll position offsets caused by non-virtualized feed headers.
- Redacted full URLs and sensitive paths from crash reports and provider diagnostics.
- Hardened LocalDataCipher and DatabasePassphrase against concurrent initialization races.
- Isolated OkHttp video caches to prevent video playback from evicting API response caches.
- Fixed biometric lock state retention across configuration changes and Android picture-in-picture transitions.
- Set NSFileProtectionCompleteUntilFirstUserAuthentication on iOS storage to prevent background download I/O errors while locked.
- Fixed video player lifecycle cleanup and AVKit display bounds timing in iOS simulator playback.

### Reliability
- Added test coverage for design token palettes, video output color decoding, and list virtualization.
- Updated golden screenshot baselines for verified Roborazzi UI tests across light and dark themes.


## [180-Samphire] - 2026-10-27

### Fixed
- Kept the iOS startup privacy cover visible until persisted app-lock settings are loaded, including foreground callbacks during loading or a failed settings read.
- Preserved the cover when settings arrive while inactive or backgrounded, and deferred startup authentication until return.

### Reliability
- Added regression coverage for delayed and failed settings reads, repeated lifecycle callbacks, and legitimate unlocked startup. The previous state logic fails five of the twelve focused lock tests.
- Please test cold launches with app lock enabled and disabled, authentication cancellation, and background/foreground transitions. An incorrect lock state was reproduced; actual sensitive-content exposure on a device has not been observed.


## [179-Cardoon] - 2026-10-27

### Fixed
- Fixed iOS video hosts staying attached to an earlier player or WebM view after a video URL changes.
- Kept iOS play and seek gestures connected to the current video's controls.

### Reliability
- Verified native video replacement and reopening with generated clips, decoded-frame colors, AVKit display readiness and view bounds; the old host code fails the same regression tests.
- Preserved session mute choices and media-to-thread synchronization. Please test opening, switching and reopening videos, including returning from the background. The reported black picture on every video has not yet been confirmed resolved.


## [178-Ulluco] - 2026-10-26

### Reliability
- Added regression coverage for all palettes, System/Light/Dark modes, live True black toggles and persisted preferences.
- Added iOS media-to-thread synchronization tests covering attachment mapping and navigation state.


### Fixed
- Android and iOS: White and Black color themes now respect Theme mode and True black, preserving monochrome accents.
- Explicit shared palettes honor True black consistently in page backgrounds and Material components.
- iOS: Dismissing the media viewer after swiping now returns to the post owning the selected attachment, while preserving the original scroll offset when no page was changed.

## [177-Yacon] - 2026-10-26

### Fixed
- Android and iOS launcher icons now use the cream aperture artwork from the README hero.
- Android adaptive, round and themed icons share the same mark; iOS uses an opaque icon for system-generated sizes.


## [176-Mashua] - 2026-10-26

### Added
- Android and iOS: general-color themes alongside the existing palettes.
- iOS: session mute controls in the video viewer.

### Fixed
- The selected theme is announced to accessibility services, and destructive actions have higher contrast.

### Security
- Build: FreeMarker pinned to 2.3.35 for a template-loading path traversal advisory.


### Fixed
- iOS: full-screen native and WebM videos now have an accessible mute/unmute button, defaulting to muted and remembering the last audio choice for the app session.

## [175-Oca] - 2026-10-24

### Fixed
- Android: importing a backup cannot suppress an enabled app lock through onboarding settings.
- iOS: relocking cancels pending backup operations and dismisses their system sheets; stale callbacks cannot restore data.
- iOS: oversized media downloads are rejected before copying native data into a Kotlin byte array.


## [174-Jicama] - 2026-10-23

### Added
- iOS: a first-run board picker, the same one Android shows.
- iOS: each board's media wall, opened from its catalog.
- iOS: home-screen quick actions for Your Feed, Saved Media and Browse Boards.
- iOS: picture in picture when you leave the app while a video plays.
- iOS: safe mode after two startup crashes in a row, with crash details you can share.

### Changed
- iOS indents thread replies and counts them the way Android does, saved threads included.
- iOS applies the built-in content filter to boards, catalogs and threads, as Android does.
- Feed, search, thread layout, downloads and onboarding now share one implementation on Android and iOS.
- Sites behind a proof-of-work gate are solved once per site instead of once per image on a fresh session.
- Android targets SDK 37.

### Fixed
- A board that fails during search no longer hides the other boards' results.
- iOS shows progress for queued downloads.
- Leftover sync logins from earlier versions are removed from the device.


## [173-Sunchoke] - 2026-10-23

### Removed
- Nearby device sync over Wi-Fi, Bluetooth and the relay, with its pairing screen and QR codes. It didn't connect reliably between Android and iOS.
- WebDAV sync and its setup QR code. Reading history and bookmarks now stay on each device; any saved WebDAV login is no longer used.
- Camera, Bluetooth and local network permissions, which only sync used.


## [172-Fiddlehead] - 2026-10-22

### Added
- Nearby devices has its own screen, opened from Settings: live status, this device's Wi-Fi address to compare with the other device's, a step-by-step pairing guide, your paired devices, troubleshooting tips and a copyable activity log.

### Fixed
- Nearby pairing codes now carry every local network address of the device that made them, so the other device no longer gets stuck trying an address it can't reach.
- Leaving Orbin while a pairing code is showing now says the code was cancelled instead of it silently stopping working.


## [171-Celeriac] - 2026-10-21

### Added
- Nearby devices: a Status row with a progress bar shows each step of pairing and syncing (connecting over Wi-Fi, Bluetooth or the relay, checking the pairing, sending, merging), then the result.

### Fixed
- Nearby sync failures now say which connection failed and what to check, in red, instead of one generic message, and Sync now stays busy until every device has finished.
- iOS: Orbin asks for Local Network access as soon as nearby sync starts, so an iPhone no longer silently refuses an Android device's connection.


## [170-Salsify] - 2026-10-21

### Added
- QR code pairing: pair nearby devices by scanning a QR code instead of typing the one-use pairing code.
- Bluetooth LE sync (opt-in): sync with nearby devices over Bluetooth when they are not on the same Wi-Fi, including between Android and iOS, still end-to-end encrypted with the pair key.
- Sync setup by QR code: copy WebDAV sync settings to another device by scanning a QR code.
- Internet sync through a self-hostable relay (relay/, docs/relay.md): paired devices sync over the Internet through a relay you run yourself; frames stay end-to-end encrypted, so the relay never sees plaintext or keys. There is no public relay.
- iOS: show and scan pairing QR codes, Bluetooth sync, relay server and sync setup QR settings.

### Changed
- Joining and Sync now try local Wi-Fi first, then Bluetooth, then a configured relay, falling back to another route if the first fails.
- Phone hotspot interfaces now count as the local network, so two phones on mobile data can sync through one phone's hotspot.
- Bluetooth pairing between Android and iOS needs this version on both devices.


### Changed
- Nearby Bluetooth advertisements now carry the beacon in a service UUID so iOS can advertise and read them; Bluetooth pairing needs this version on both devices.

### Added
- Nearby devices (Android): **Add a device** now shows the pairing code as a QR code, and **Join another device → Scan QR code** reads it with the camera. Copying and pasting the code still works.
- Nearby devices: optional **Also use Bluetooth** pairs and syncs over Bluetooth LE when the devices aren't on the same Wi-Fi, with the same end-to-end encryption. A phone's own hotspot now also counts as a local network.
- Nearby devices: optional **Relay server** setting for pairing and syncing over the Internet through a self-hosted Orbin relay (new `relay/` server, Docker image, see `docs/relay.md`). The relay only forwards end-to-end encrypted frames, needs no accounts and stores nothing; the pairing QR code carries its URL. Empty by default.
- iOS: pairing and sync setup QR codes are shown and scanned with the camera, and **Also use Bluetooth** syncs over Bluetooth LE, including with Android devices.
- WebDAV sync: **Set up another device** shows the folder and login as a QR code, and **Copy setup from another device** scans it, for syncing over the Internet or mobile data without retyping the password.

## [169-Kohlrabi] - 2026-10-20

### Added
- Nearby devices: pair Android and iOS devices with a one-use ten-minute code and sync reading history, positions, bookmarks and watched threads directly over local Wi-Fi, end-to-end encrypted, with no account, server or Internet connection.
- Trust a paired device for automatic sync: when both devices trust each other and share the same local network, they sync on their own while Orbin is open. New pairings stay manual-only.

### Changed
- iOS: WebDAV sync passwords move into device-only Keychain storage, migrated automatically from the old location.

### Fixed
- Android: corrupted or deleted settings no longer switch off a saved app lock; Orbin recovers them locked.
- Sync now no longer silently does nothing when it collides with the other device's automatic sync.


## [168-Romanesco] - 2026-10-19

### Fixed
- Android and iOS now draw with the same forest-green palette. Android had kept Material's default purple for its accents and bars while its containers were green, so screens mixed the two; every Material control now takes its colour from Orbin's palette.
- One type scale everywhere: Material controls and Orbin's own text use the same fonts, sizes and weights (the platform's system font on each), and the last hand-sized labels use it too.


## [167-Guava] - 2026-10-19

### Added
- iOS: Settings links to Orbin's privacy policy and to the project's issues page for contact and feedback.

### Changed
- Updated Kotlin to 2.4.21, Okio to 3.18.2, the Gradle wrapper to 9.8.1 and the AndroidX libraries.

### Fixed
- iOS: lists scroll smoothly again. Video thumbnails are read natively instead of through a web view each, only one catalog preview loops at a time, and pictures no longer redraw on every frame while scrolling.
- iOS: pulling to refresh fetches the page from the site instead of a copy up to a minute old.


## [166-Dragon-Fruit] - 2026-10-13

### Added
- Save a whole thread as a page: "Save page" in a thread's Files view writes a .zip with an index.html that opens in any browser, its stylesheet, and every image, video and thumbnail in the thread (Downloads/Orbin on Android, the share sheet and Orbin's folder in Files on iOS).


## [165-Currant] - 2026-10-10

### Added
- Sync thread progress between devices: set a WebDAV folder, username and password under Settings > Sync, and read threads, where you stopped reading, and bookmarks (with watch state) follow you across Android and iOS.


## [164-Cranberry] - 2026-10-05

### Changed
- Dark mode now sits on a deep aubergine background with matching tinted surfaces instead of plain black; the AMOLED option still uses true black.


## [163-Jabuticaba] - 2026-10-05

### Added
- Gallery top bar auto-hide after 3 seconds of inactivity, for fully uninterrupted media viewing.

### Changed
- New cinematic night theater brand showcase SVG for the app redesign.


## [162-Cantaloupe] - 2026-10-01

### Changed
- Android: the entire UI is migrated to Material Design 3 — screens, scaffolds, buttons, controls and color, type and spacing tokens now follow M3 components and guidelines.


## [161-Blueberry] - 2026-09-30

### Changed
- Android: media downloads run through WorkManager instead of the system DownloadManager. They keep going when Orbin is backgrounded or restarted, write into Downloads/Orbin as before, and no longer need a broadcast receiver for completion.
- Android: feed, boards and thread text use denser type and spacing tokens (tighter gutters, denser body and footnote sizes), so list rows and cards pack a little closer without changing the layout structure.
- Android: feed and boards empty states, search, and thread counts use localized strings in the ui-next design system instead of hard-coded English.
- Android: sliders announce their value and percent to TalkBack, and support the accessibility set-progress action.

### Fixed
- Android: copying an image to the clipboard clears it after one minute, so the temporary URI grant does not linger. Background clipboard reads are already blocked by the OS on newer Android; this clears the grant on every supported version (minSdk 31).
- Android: notification and shortcut deep links are parsed through a typed IntentRoute with length limits on provider, board and title extras, instead of reading those strings unbound.


## [160-Blackberry] - 2026-09-29

### Fixed
- Android: one video refused by the media CDN (HTTP 429) no longer blocks every video. Only that video waits, and only for 15 seconds unless the server asks for longer (at most a minute); the whole server is held back only when several videos are refused within 30 seconds. When the wait ends the video loads again on its own. Before, returning to the app after a while could leave every video showing "rate limited" for five minutes.
- Android: reopening a thread now loads its latest replies. It showed the copy kept from the last visit, up to half an hour old, until pulled to refresh; that copy now only fills the screen while the thread loads. Watched-thread checks always ask the site too, so a copy held while the app was open can no longer hide new replies from them.


## [159-Apricot] - 2026-09-28

### Added
- Android: Galaxy Z Fold8 and Fold8 Ultra layouts. Unfolded, the Fold8's 4:3 screen held landscape and the Ultra's near-square screen either way up show a board's catalog beside the open thread (two panes from 800dp wide, down from 840dp).
- iOS: Settings shows a **Version** row with the whole release name, as Android names it ("159-Apricot"), and the TestFlight build number under it. TestFlight's own version field only takes numbers ("159").
- TestFlight builds come with **What to Test** filled in from the changelog: the release's own notes, or what is not yet released for a build made between releases.

### Changed
- Feed and catalog column choices apply only to a window at least 600dp both ways. A foldable's cover screen turned sideways (a Fold8's is about 751 x 475dp, a Fold8 Ultra's about 960 x 411dp) now stays one column instead of taking the unfolded column count.
- iOS: videos in the feed no longer play by themselves; they show their picture and a play badge until the thread is opened, as on Android. Board catalogs keep their looping previews.
- iOS: on iPad, a thread sits beside its catalog only in a window with room for both (at least 800 x 600 points), such as an iPad Pro 11-inch (M4) full screen either way up; a narrow Split View, Slide Over or Stage Manager window shows the thread alone.

### Fixed
- Android: folding or unfolding no longer restarts the screen when the cover and inner displays use different densities; the app lays itself out again in place.
- iOS: the feed, catalogs and threads keep their scroll position when you go into a thread or the media viewer and come back, and a recently read thread reopens where you left it.


## [158-Yuzu] - 2026-09-27

### Added
- iOS: on iPad, a thread opens beside its board's catalog.
- iOS: videos in board catalogs play as muted, looping previews.
- iOS: the video player can loop and continue in picture-in-picture, with a loop toggle.
- iOS: saving media keeps downloading in the background, and finished downloads are picked up when Orbin is relaunched.

### Fixed
- iOS: the app no longer crashes on launch after updating to 157. 157 moved the shared database to schema 8 (new indexes), and the iOS app had no step to upgrade the copy it already had, so it refused to open it. Both platforms now share the migration steps, so iOS upgrades its copy in place, keeping history, watched threads and downloads; a test fails if the schema changes again without a step.


## [157-Xigua] - 2026-09-27

### Added
- Android: launcher shortcuts. Long-press the Orbin icon to jump straight to Feed, Boards or Downloads.
- Android: videos can keep playing in picture-in-picture when you leave the app, and otherwise pause when it goes to the background.
- Android: watched-thread alerts have their own **Watched threads** notification channel, and tapping one opens the thread.
- Android: a download that finishes while Orbin is in the background still updates its entry in Downloads.

### Changed
- Android: refined haptic feedback on controls, and database indexes (a migration to schema 8) for quicker lookups.

### Fixed
- TestFlight build numbers always increase: they are the version code and the upload's date and time in Chicago time. A manual build used the workflow's own run count, which is far below a release's, so TestFlight listed an older release build as the latest (174.189 above 174.11).
- TestFlight uploads no longer create an Apple Development certificate on every run; after a dozen builds Apple's certificate limit stopped them. The archive is built unsigned and signed once at upload with the cloud-managed distribution certificate.
- iOS: images in a thread are sharp too. They showed the site's small thumbnail stretched to the post's width, as the feed's cards did before 156.


## [156-Watermelon] - 2026-09-27

### Added
- Tablets (iPad and Android): Settings → **Catalog columns** picks how many columns a board's catalog shows, 2–8, starting at 4. Elsewhere, and in a narrow split-screen window, the catalog still fits its tiles to the width. Carried in backups.
- iOS: board catalogs have Android's sort control (Bump, Created, Replies, Images, Latest, A-Z), starting in bump order on each board.
- iOS: the feed and the Boards list show one site at a time with Android's site switcher (4chan | BBW Chan) at the top, instead of every site's boards and threads mixed together. The choice is shared by both screens and remembered, in the same setting Android uses.
- iOS: the app runs natively on iPad (it was an iPhone app shown at iPhone size) in every orientation, Split View and Stage Manager. The feed shows 1–4 columns on an iPad's full width, chosen in Settings → **Feed columns** as on Android tablets, and one column in a narrow window.
- BBW Chan's boards show a symbol for their topic in the Boards list (a camera for BBW Real, a brush for BBW Drawn, a paw for BB Furries and so on), with the board's path moved to the line under its name. Other boards keep their path on the tile.

### Fixed
- iOS: feed and catalog cards show still images at full resolution instead of stretching the site's small thumbnail, which looked blurry on big cards (one or two feed columns on iPad).
- iOS: a site that answers with no boards at all now counts as unreachable instead of silently vanishing, and the Boards title gives the reason each site couldn't be reached (an HTTP status or network error).
- iOS: 4chan no longer disappears on networks that block it through DNS, such as some mobile carriers. The app now uses encrypted DNS (Cloudflare) for every request, as the Android app does.
- iOS: a site that can't be reached is named under the Boards title instead of silently missing from the list, and is tried again when you reopen Boards.


## [155-Ugli] - 2026-09-26

### Changed
- Releases attach only the APK and its checksum. The R8 mapping file, used to decode crash reports, is kept as a private build artifact for 90 days instead of a release download.


## [154-Tangerine] - 2026-09-26

### Changed
- The middle tab is now **Downloads**, listing everything you saved with its progress and a retry for failed files. It replaces the Media tab and its All media wall; each board's own media wall stays, reached from its catalog, and its **Saved ›** opens Downloads.


## [153-Strawberry] - 2026-09-26

### Added
- **Cover violent media**, on by default in Settings. Images and videos in posts whose subject, text or filename mentions violence, accidents or graphic footage (fight, car crash, bodycam, nsfl and similar) show a spoiler cover until you open them, and never autoplay. When a thread's opening post is labelled, every file in the thread is covered. It reads text only; clearly labelled gore is still hidden outright.


## [152-Raspberry] - 2026-09-26

### Added
- Foldables and tablets are detected automatically. A foldable's front screen shows the feed in one column; unfolded, Settings → **Feed columns when unfolded** picks 1–3 columns. Tablets get **Feed columns**, 1–4. Both start at 2, and the setting only appears on those devices (#583).


## [151-Quince] - 2026-09-26

### Changed
- The feed is one column of full-width cards on a phone: each thread's image at full width, whole down to a 9:16 portrait, with up to eight lines of the opening post under it. It was a two-column grid with a two-line excerpt. Tablets fit more columns; board catalogs keep their grid (#581).
- The feed shows the opening post as readable text, with line breaks kept and characters such as apostrophes shown instead of HTML codes like `&#039;` (#581).


## [150-Papaya] - 2026-09-26

### Changed
- Nothing plays in the feed any more. GIFs and videos show their thumbnail until you open the thread; the feed used to play the card it was centred on (#579).


## [149-Orange] - 2026-09-26

### Added
- Orbin checks for a new release when it opens, at most once a day, and offers it in a popup. Update downloads the release, checks it against its published SHA-256 checksum and Orbin's signing key, and opens Android's installer to confirm. Settings → Check for updates offers the same, and "Tell me about new releases" turns the launch check off.

### Fixed
- The Boards list is sorted A–Z by board. It showed boards in the order the site lists them, which isn't alphabetical (#576).


## [148-Nectarine] - 2026-09-25

### Changed
- The feed is sorted by board, A–Z, under a heading for each board, with the most recently active threads first within each board. It was one list ordered by activity across every board (#560).


## [147-Mango] - 2026-09-25

### Added
- Double tap the left or right half of a video to skip back or forward 5 seconds. Repeated double taps add up ("+15s"), and screen readers get matching skip actions (#547).
- Media gestures, with no settings behind them: double tap an image to zoom on that spot; long-press any image or video, in the viewer or on the All media wall, to Save, Share or Copy link; pull past the first or last item to close the viewer; a scrub bubble shows the time while dragging a video's progress bar (#553).
- The feed card in view plays its media in place: a video loops silently and a GIF animates. Only one plays at a time, never a spoilered one, and tapping still opens the thread (#555).
- Longer videos resume where you left off when reopened, until Orbin closes (#555).
- Every board catalog has a Media wall action that opens that board's files as a wall (#556).
- Saved › under the All media title opens your downloads, and Search threads › under the Boards title opens search (#557).

### Changed
- The bottom bar is Feed · Media · Boards, and Settings opens from a gear in the Feed header. Boards, catalogs and All media are reachable again once you follow a board, and switching tabs no longer stacks screens (#548).
- Settings is one short list in two untitled cards: Hide NSFW boards, Theme, True black and App lock; then Clear local activity, Clear image cache, Check for updates, Export data and Import data (#551, #557).
- First run is one step: pick the boards to follow, then start browsing (#551).
- Video is simpler: play/pause, progress and mute. Clips up to 30 seconds loop, turning the phone sideways goes fullscreen, and a tap toggles the controls immediately. Video starts muted and an unmute carries over until Orbin closes (#551, #555).
- Search is one field over the boards you follow, and the feed is one list with the newest activity first (#552).
- The feed uses the same adaptive grid as board catalogs, so a phone shows two columns; very tall media is letterboxed at 4:5; every title starts on the same 16dp line; loading shows skeleton cards (#554).
- The thread header is a Posts / Files switch and a watch bell, with Download all and Save links as text above the file grid (#556).
- Board catalogs refresh by pulling down, and a catalog that fails to load says why: offline, too slow, rate-limited or gone (#556).
- Clear local activity confirms with a second tap in place instead of a dialog (#557).
- Removed the floating name bars and the thread reader's title bar and scroll arrow; jump buttons sit on a solid pill and grid cards inset their text evenly (#546).

### Accessibility
- Screen titles and section headers are marked as headings, spoilered media is labelled "Spoiler", and board labels on media use white text on a dark scrim (#554, #557).
- The offline banner floats over the screen instead of pushing the layout down (#557).

### Removed
- The command palette, the settings search index and the feed filter it drove (#549).
- About thirty stored preferences that nothing read or nothing could edit any more, now fixed at their defaults. Older backups that contain them still import (#549, #550, #551).
- The Color scheme, Text size, Mute by default, Downloads folder and In-app updates rows; the feed's sort menu; Search's filters and saved searches; onboarding's extra steps and favorite-board stars (#551, #552).


## [146-Lemon] - 2026-09-25

### Changed
- The subscribed feed only refreshes when you pull down. Returning to it keeps the feed as you left it instead of reloading every board, and the header's Refresh button is gone (#541).
- Removed the Library section from Settings, including its Boards, All media and Commands entries. Search and Downloads now sit in Privacy & Data, next to the image cache (#542).
- Removed the unused "personalized home feed" preference. It had no setting and no effect; older backups that include it still import (#542).


## [145-Kiwi] - 2026-09-24

### Changed
- Removed the List and Images layouts and the layout switcher; the subscribed feed and board catalogs now use the grid only (#538).
- Grid cards show the OP media uncropped at its own aspect ratio, loading the full-resolution image instead of a centre-cropped thumbnail (#538).


## [144-Jackfruit] - 2026-09-24

### Fixed
- Loaded the full catalog from each board: board paging now requests the whole catalog up front, and the subscribed feed defaults to all threads per board instead of twelve (#535).

### Changed
- Migrated the previous twelve-thread feed default to All threads per board; other explicit limits are kept (#535).


## [143-Honeydew] - 2026-09-23

### Fixed
- Stopped thread posts from requesting intrinsic height of HorizontalPager media, which crashed Compose with IllegalStateException on multi-attachment posts.

### Changed
- Restricted media playback to the thread reader and streamlined related settings.


## [142-Grape] - 2026-09-21

### Added
- Two new pale matte color themes: Banana (warm cream and harvest gold) and Apple (pale celadon and forest green).
- Exposed Color scheme selection in Display & Media settings with search index integration.

### Changed
- Streamlined feed interface by removing the floating top feed bar during scroll.
- Floating bottom navigation bar now automatically disappears when scrolling down and returns on scroll up by default.
- Defaulted Feed Grid and Images layouts to single-column full-size media presentation.


## [141-Fig] - 2026-09-21

### Added
- Cosmic eggplant planetary app icon featuring stylized orbital rings and deep space hues (#524).

### Changed
- Redesigned the UI shell with flat, matte Material 3 Expressive styling seeded from a soft eggplant palette (#526).
- Upgraded core toolchain and dependencies: Android Gradle Plugin 9.4.1, Media3 1.11.1, Robolectric 4.17, and Dependency Analysis 3.19.2 (#519, #520, #521, #522).

### Security
- Pinned patched runtime versions for Bouncy Castle and Wire to resolve upstream advisory alerts (#525).


## [140-Elderberry] - 2026-09-18

### Changed
- Removed the Go button from the bottom chrome. Search, Downloads and the command sheet now live in Settings › Library, alongside Boards and All media, leaving Feed and Settings the only things competing for the strip (#515).
- Removed settings rows that could no longer be reached, so the list and its search index describe only what the app actually offers (#514).

### Fixed
- Corrected the README, which advertised what was new in an old release beside a current one. The release manifest now owns that line, so it moves with each release or disappears rather than going stale (#512, #513).


## [139-Date] - 2026-09-18

### Changed
- Reduced the settings list to three categories — General, Display & Media, Privacy & Data — and to the rows most people actually reach for. Preferences behind rows that are no longer listed keep their stored values (#508, #509).
- Reduced the permanent bottom chrome to Feed and Settings. Boards and Media are reached from Command and now carry the context rail, like Search and Downloads (#508, #509).

### Fixed
- Restored the bottom chrome on Boards and Media, which the two-tab change had left with no rail at all on their list, loading, error and empty states (#509).
- Restored the Thread scroll arrow and Image cache usage rows, which were grafted onto settings headings that no longer existed and had stopped appearing (#509).
- Dropped settings search entries for rows the list no longer offers, so a search can no longer land on a setting that is not there (#509).



## [138-Cherry] - 2026-09-17

### Changed
- Made ui-next the authoritative iOS visual layer so legacy imageboard themes no longer override app chrome (#505).
- Kept legacy theme light/dark intent while preserving the explicit Android platform-theme option (#505).
- Stabilized hosted CI macrobenchmarks by gating deterministic cold and warm startup measurements (#505).


## [137-Banana] - 2026-09-17

### Added
- Added list, grid, and photo feed layouts with search, refresh, grouped boards, and sorting (#502).
- Added searchable board discovery and following controls (#502).

### Changed
- Aligned cards, typography, spacing, navigation motion, settings, threads, and controls with the new design (#502).
- Added a persisted iOS/Android platform theme setting with distinct visual controls (#502).


## [136-Apple] - 2026-09-17

### Fixed
- Cleared Boards compact-title overlap and restored Feed DestinationPill on loading / error / empty states (#493).

### Changed
- Softened Feed/Boards motion and presentation toward Apple-like transitions and chrome (#494).
- Extended Apple Next consistency across remaining destinations beyond Feed/Boards (#495).
- Switched forward release codenames to the fruit pool from v136 (#496).
- Replaced deferred Material leftovers (Snackbar/Scaffold, Slider, PullToRefresh, spinner, Modern* shells) with Next controls (#497).
- Migrated VideoPlayer chrome from Material3 to Next (#498).


## [135-Rhinovirus] - 2026-09-17

### Added
- Introduced an Apple-inspired Orbin Next visual language: calm neutrals with one blue accent, OLED-black dark surfaces, large titles, generous spacing, and continuous large radii (#488).
- Added a floating DestinationPill for Feed / Boards / Media / Settings, with Command via a refined Go sheet, and a new Boards destination screen (#488).
- Added Next dialog, empty/loading/error, and form primitives (NextConfirmDialog, NextLoading / NextEmpty / NextError, NextTextField / NextToggle / NextSelect) for consistent chrome (#490).

### Changed
- Restyled primary Next screens (Feed, Boards, All Media, Thread, Settings) and Command onto the new design tokens and surfaces (#488).
- Adopted compact collapsing title bars on primary Next screens so chrome stays clear of scrolling content (#489).
- Fixed Settings text-row Done / IME commit on short API 31 AVDs so edits save reliably (#489).
- Migrated Search, Downloads confirm, Onboarding, Safe Mode, Downgrade gate, App lock, and remaining Material shells onto Next controls and status panes (#490).


## [134-Rotavirus] - 2026-09-16

### Removed
- Removed the History screen and destination (visited-state data and Settings clear remain).
- Removed the Command-only Gallery browser ("Browse by board") and its bookmarks tab.
- Removed the unused Board picker screen and its screenshot coverage.
- Removed dead Material Home, Subscriptions, and classic Board screens, plus the never-shown Material bottom bar and duplicate Command Subscriptions entry.

### Changed
- Trimmed History from the All Media launchpad, and Search and Downloads chips from the Feed and Media launchpads; Search and Downloads stay reachable via Command.
- Focused launchpads on core loops: Feed shows Boards / Media / Settings; Media shows Feed / Boards.


### Changed
- Finished the UI cull of parked surfaces: removed the History destination/screen, the Command-only
  Gallery browser ("Browse by board") including its bookmarks tab, and the unwired ui-next
  `BoardPickerScreen` (plus its screenshot/semantics coverage).
- Trimmed Search and Downloads chips from the Feed and Media launchpads; both destinations remain
  reachable via Command.

## [133-Norovirus] - 2026-09-16

### Fixed
- Sorted the feed's A-Z option by board code instead of thread subject, so /b/ precedes /gif/ in Grid and Images.

### Reliability
- Added regression coverage for board ordering when thread subjects would sort in the opposite order.


## [132-Influenza] - 2026-09-15

### Fixed
- Sent the required User-Agent, Accept, and same-origin Referer headers through DownloadManager for new and retried media downloads.

### Changed
- Moved Settings from the floating bottom action into the feed header destination row beside Search.

### Reliability
- Validated the download-header fix and feed navigation update through CI, instrumentation tests, screenshot tests, performance checks, and CodeQL.


## [131-Varicella] - 2026-09-14

### Added
- Added a media loop playback control so readers can choose whether video repeats.

### Fixed
- Restored Download all in thread view when a thread is rendered from its saved copy after a network failure.

### Changed
- Updated the AndroidX stack, including Compose BOM 2026.09.00, Navigation 2.10.1, Room 2.8.5, and stable Benchmark/Baseline Profile 1.5.0.
- Updated KSP to 2.3.12, SQLCipher for Android to 4.19.0, and Roborazzi to 1.74.0.

### Reliability
- Added regression coverage for bulk media downloads from offline saved-thread state and validated dependency updates through CI, instrumentation tests, and CodeQL.


## [130-Pertussis] - 2026-09-13

### Security
- Upgraded Kotlin to 2.4.20 to remediate CVE-2026-53914 and removed the stale Dependabot hold that blocked the patched toolchain.
- Restricted LynxChan absolute media URLs to the provider host or explicitly allowlisted CDN hosts, removing an avoidable cross-origin media-fetch primitive.
- Kept biometric app-lock policy local to the current installation so plaintext backup imports cannot enable or disable the lock setting.
- Pinned the Gradle 9.7.1 binary distribution SHA-256 so wrapper downloads are integrity-verified.

### Fixed
- Made Android Keystore StrongBox fallback retry correctly with the normal Keystore path when StrongBox key generation is unavailable.

### Reliability
- Added regression coverage for LynxChan media-host policy and backup app-lock restore behavior, and bridged CodeQL analysis to the security-fixed Kotlin toolchain with an isolated cache-disabled compatibility build.


## [129-Measles] - 2026-09-08

### Changed
- Gave the board catalog LazyVerticalGrid stable keys and contentTypes (was index-only) and remembered thread Files layout rows keyed by media ids, cutting unnecessary recomposition and recycling churn.
- Wired catalog paging itemKey/itemContentType end-to-end on classic and Next board screens, and memoized Next FeedRow leading content so feed scroll recycles more cleanly.

### Reliability
- Shared CI JDK/Gradle setup via a composite action across workflows, pinned Kotlin Dependabot away from CodeQL-unsupported versions, and added advice-only dependency-analysis buildHealth on static analysis.


## [128-Rei] - 2026-09-07

### Added
- Expanded Color theme with Yotsuba, Yotsuba B, Warosu, Miku, Penumbra, Royal, and Lain — each maps onto the Next shell so Feed and friends recolor with the setting, not only Material destinations.


## [127-Noa] - 2026-09-07

### Fixed
- Widened the feed and All Media image-size slider from a narrow 150–240dp band to 96–400dp (Mild → Wild) so tiles actually grow toward full-bleed on wide devices.
- Fixed Images-layout video playback: MediaThumbnail no longer swallows taps with an empty clickable, videos tap-to-play muted inline, and PlayerView no longer steals Compose control taps.

### Changed
- Removed the History chip from the feed header launchpad; History remains available from All Media and Command.


## [126-Hinata] - 2026-09-07

### Added
- Promoted All Media to the primary gallery top-level destination; demoted the board→thread gallery browser to a secondary path.
- Added Feed and Media launchpads for Boards, Search, History, and Downloads so secondary destinations are not Command-only.
- Added a muted autoplay badge on feed video tiles when inline autoplay is enabled.
- Added a clear-query control on the Command sheet.

### Changed
- Renamed the ContextRail primary action from Search to Go so it matches Command instead of catalog Search.
- Wrapped Search, History, Downloads, Boards, and the gallery browser in NextChromeHost so leaving Feed no longer flips into a separate Material shell.
- Redirected Home and Subscriptions destinations into the consolidated Boards surface.
- Strengthened filled accent actions (solid accent with onAccent) for clearer contrast.
- Improved large-text layouts: multi-line settings hints, non-brittle feed meta, and ellipsis-based rail titles instead of hard truncation.
- Styled the offline banner and two-pane empty pane in Next vocabulary; restyled the site switcher to match ui-next.

### Fixed
- Hardened media URL acceptance to HTTPS-only in ProviderContract and LynxChan absolute URL handling.
- Moved PoW mining off OkHttp interceptor threads; redacted media URLs from release warning logs; honest platform-default certificate checks copy.
- Removed root SelectionContainer, capped feed autoplay, and tuned Coil/feed scroll paths for high-refresh Pixel-class devices.

### Reliability
- Documented Compose Lazy beyond-bounds API limits and kept soft-cap + contentType + prefetch windowing.
- Expanded Roborazzi coverage for the UI chrome changes.


### Changed
- Root composition installs `NextTheme` once; Material-only destinations wrap `OrbinTheme` locally
  so Next screens no longer pay a double `MaterialTheme` at the shell.
- Provider contract media URLs are HTTPS-only (`http` rejected at the SPI boundary).

### Reliability
- Documented why public `LazyColumn`/`LazyVerticalGrid` APIs in Compose BOM 2026.08.00 lack
  `beyondBoundsItemCount`, keeping soft-cap + `contentType` + prefetch.
- Noted residual verification that still needs a physical Pixel 10 Pro XL.

## [125-Nami] - 2026-09-05

### Changed
- Added a compact provider switcher to the Feed so users can move between 4chan and BBW Chan without opening Settings.
- Provider selection is driven by the registered provider list and persists through the existing active-provider setting.

### Fixed
- Preserved the active BBW Chan browsing context when returning from a BBW Chan thread instead of reverting to 4chan.

### Reliability
- Added regression coverage for cross-provider thread navigation and narrowed screenshot CI to modules that actually own Roborazzi goldens.


## [124-Airi] - 2026-09-03

### Changed
- Added a polished brand showcase for the redesigned orbital O, including logo anatomy, core palette, usage guidance, and small-size behavior.
- Featured the brand board in the README and added a dedicated brand guide for the new identity.


## [123-Emiri] - 2026-09-03

### Changed
- Introduced a distinctive broken-orbit O launcher mark for Orbin while preserving the existing adaptive icon, monochrome icon, and splash-screen pipeline.

### Reliability
- Kept the launcher artwork white-on-dark so Android themed icons remain compatible and the mark stays legible at small launcher sizes.


## [122-Haruka] - 2026-09-03

### Changed
- Removed List as a selectable feed and board-catalog layout, keeping Grid as the primary thread presentation and Images as the media-first alternate.
- Improved compact-phone grid readability with wider minimum cards, stronger thread-title hierarchy, more title lines, clearer metadata spacing, and consistent preview proportions.
- Reworked the README and GitHub Wiki around the current interface, architecture, provider model, privacy behavior, troubleshooting guidance, and release process.

### Fixed
- Hardened LynxChan/BBW Chan parsing for inactive boards, absolute and relative media URLs, missing media paths, and catalog creation-time fallbacks.
- Normalized legacy saved List layout state to Grid so upgrades do not leave users on a removed presentation mode.

### Reliability
- Extended UI semantics and screenshot coverage for the grid-only layout and compact-screen readability changes.
- Made release preparation update README release metadata, Wiki Home, and the README hero SVG version/codename together, with repository validation failing if those values drift from gradle.properties.
- Added stable machine-readable release markers to the README hero SVG so future releases can update its visible badge and accessible description automatically.


## [121-Yuki] - 2026-09-03

### Added
- Added an image size control to the media wall, switching tiles between Small and Large.
- Added a feed size slider that scales list rows across the feed layouts.
- Added an optional Reddit-style thread scroll arrow that jumps to the next post, toggled from Settings and off by default.

### Changed
- Replaced the per-release cutter workflows and the New Version dispatch form with a single manifest-driven Cut Release workflow, so a release is described once in release/next.toml.

### Reliability
- Made the media wall scrolling test deterministic and kept the screenshot fixtures stable across the new size controls.


## [120-Sora] - 2026-09-02

### Fixed
- Restored BBW-Chan image, animated-media, and video loading by sending same-origin media referrers instead of missing or hard-coded 4chan referrers.
- Synchronized thread scroll with the gallery's active media page so returning from full-screen media lands on the post that owns the viewed attachment.

### Reliability
- Added regression coverage for media request headers and gallery-to-thread media index mapping.


## [119-Aiko] - 2026-09-02

### Performance
- Bounded complete-thread caching to stabilize memory during long browsing sessions.
- Removed whole-feed minute-tick rebuilds and limited feed autoplay to one visible video player.
- Scoped visited-history queries, reduced encrypted scroll-position writes, and consolidated thread presentation indexes.
- Added low-RAM image-cache tuning, foreground-aware media preloading, and expanded startup/feed Macrobenchmark coverage with CI performance gates.

### Fixed
- Preserved exact thread scroll position around media viewing while reducing persistence overhead.


## [118-Hotaru] - 2026-09-01

### Added
- Added a dedicated Settings shortcut beside Search on the subscribed-feed rail, providing direct access to Settings even when search or command-sheet behavior is unavailable.


## [117-Nao] - 2026-09-01

### Changed
- Removed Orbin Minimal from this repository's build and release surface now that it is maintained as a separate repository. Future Orbin releases build and publish only the main client.
- Cleaned current release documentation so removed Minimal modules and release automation are no longer advertised as part of this codebase.


## [116-Miku] - 2026-09-01

### Changed
- Advanced the signed release train after the completed Orbin and Orbin Minimal audit rollout. Application behavior is unchanged from 115-Misaki / Minimal 10-Ayaka; this release advances version metadata and signed artifacts only.


## [115-Misaki] - 2026-09-01

### Added
- Subscribed-feed sorting with board A–Z as the default, plus subject-aware catalog sorting.
- Live per-file download progress, image-cache usage and clear-cache controls, thread jump controls, and recent-thread command shortcuts.

### Changed
- Settings, command, feed and thread layouts adapt more cleanly to large text and narrow screens, with expanded accessibility and screenshot coverage.
- Orbin Minimal now has an explicit minimal experience profile, first-run board selection, clearer refresh/subscription feedback, and its own baseline-profile benchmark target.

### Performance
- Board bookmark lookups moved to scoped database queries, feed limits can be loaded in bulk, presentation work is moved off the main thread, and media helpers use injected IO dispatchers without production `runBlocking`.
- Minimal board state now serializes refreshes, cancels stale provider work, avoids unnecessary re-sorts, and trims unused dependency surface.


## [114-Yui] - 2026-08-31

### Added
- **A setting for the everyday shock words the built-in filter leaves alone.** The permanent filter
  is always on and stays that way; "Filter everyday shock words" is a separate opt-in for the
  broader terms — death, violence and the like — that catch ordinary discussion as readily as the
  things the permanent filter exists for. It applies to the subscribed feed, the board catalog and
  the thread reader, so turning it on filters what you browse and what you open from it.
- Catalog sort, wired to the chip that was already drawn: bump order, created, replies, images or
  latest.
- Watched threads carry their unread count on the catalog row.
- Obtainium and F-Droid metadata, so the APK can be tracked for updates without the Play Store.

## [113-Nagisa] - 2026-08-31

### Fixed
- **Hiding the rail as you scroll had stopped working entirely.** The audit's tidy-up of the
  scroll-direction tracker moved the previous-position bookkeeping out of the derived-state
  computation and into an effect keyed on the position — which reads better and is wrong: the
  effect sets the previous position equal to the current one, the derivation concludes the list has
  not moved, and the rail never goes away. It is a collector holding the previous position in its
  own locals now, which is neither a side effect in a read nor self-defeating.

  Nothing caught this because nothing tested it. `RailHidesOnScrollTest` does: it scrolls each
  screen and asserts the rail leaves, and it is what found the regression.

### Changed
- **Full-screen browsing covers the catalog and the media wall, not just the feed.** The setting
  reached only the subscribed feed, so a reader who turned it on watched the rail slide away there
  and stay pinned on a board catalog drawn from the identical row in the identical layouts. All
  three screens now hide the rail together and take the system bars with them. The setting is
  renamed from "Full-screen feed" to say so; its stored key is untouched, so nobody's preference
  resets.

### Fixed
- **Secondary text was below the accessibility contrast floor in every theme.** The palette's
  `muted` and `faint` were set by eye, and measured 3.85:1 and 2.18:1 on the light ground against
  WCAG AA's 4.5:1 requirement — with `faint` also failing in dark (2.83:1) and AMOLED (2.66:1).
  Those two tokens carry every timestamp, every reply and file count, every subtitle and every read
  thread, so most of the text on most screens was under the floor. The alphas are now derived from
  the measurement, keeping a visible step between the three tiers, and one board hue that measured
  3.61:1 was darkened. `PaletteContrastTest` recomputes every ratio from the palette constants and
  fails if one drops, so the floor is enforced rather than remembered.

- **The layout switcher never said which layout was active.** List / Grid / Images is a
  single-choice control, but each option was a plain button whose selected state existed only as a
  colour, so a screen reader announced three identical buttons. They are a selectable group now.

- **The image layouts could not be used without sight.** An image cell draws a picture and a board
  badge and nothing else, so a reader heard an attachment's filename and a board name and could not
  tell one thread from another. The cells carry the subject as a description now, without drawing
  it. The media wall's tiles had the same gap.

- **Feed and grid rows were not buttons.** They had a tap action with no role and no label, so the
  row announced as an unlabelled target. Rows on the board picker declared a switch but had nowhere
  to put its position; they are proper toggles now.

- **The rail clipped its label at large text sizes, and long subjects lost words.** The one
  large-text screenshot was captured at 1.2× while Android goes to 2.0×, so the fixed 52dp rail had
  never been drawn holding text that size. The rail takes that as a floor rather than a fixed
  height, a subject gets more lines as the type grows instead of the same two, and there is a 2.0×
  golden.

- **Board colours only existed for five boards.** `boardHue` matched five 4chan board names and
  returned the accent for everything else, so across two providers and dozens of boards almost
  every row came out the same terracotta — the "colour per board" idea worked in the screenshots
  and nowhere else. Boards hash into a table of ten hues, all of which clear the contrast floor on
  both grounds. The five that shipped with a fixed colour keep it.

- **A layout switch scrolled the feed back to the top.** The scroll-to-top effect was keyed on the
  layout as well as the request, so anyone who had used scroll-to-top once was sent back to the top
  every time they changed layout thereafter.

- **The rail documented a dismissal gesture that was never built.** Its comment said layers "are
  dismissed by dragging them down"; nothing in the module has ever implemented a drag. The comment
  now says what actually dismisses a layer — the system back gesture — and records what building
  the drag would take.

### Changed
- **The interface can be translated.** `:ui-next` had no resources directory, so every word in the
  redesigned interface was an English literal in a composable — a regression against the rest of
  the project, where `:media` and the feature modules keep their strings in `strings.xml` precisely
  so they can be translated. All of them have moved, and the counts that were built by appending an
  "s" to a noun (which read "1 replies") are plural resources.

- **Grids gain columns on wider screens instead of stretching.** All five grids were fixed at two
  or three columns, while the screens they replaced size themselves adaptively — so the redesign
  had quietly dropped tablet and landscape layout. The minimums are the widths the fixed counts
  produced on a phone, so phones are laid out exactly as before.

- **Every screen shares one scaffold.** The ground, the rail and the bottom-padding arithmetic were
  written out separately in four screens, with the same unexplained constant copied into each.
  `NextScaffold` owns them, which also makes hide-on-scroll available to the board catalog and the
  media wall rather than to the feed alone.

- Rows animate into place when the feed reorders, instead of jumping.

### Performance
- The feed rebuilt its row list on every recomposition, so the screen could never skip and its
  whole lazy content re-ran; the image layout re-filtered the feed inside the grid's content lambda
  for the same reason. Both are remembered now.
- Filtering the feed built a lowercased copy of every post's full markup, for every thread, on
  every keystroke. It checks the fields in turn and stops at the first match.
- The two identical scroll-direction trackers are one function, and it no longer writes state from
  inside a derived-state computation.

## [112-Kaede] - 2026-08-30

### Changed
- **The list-view thumbnail is landscape now, not square.** 111-Riko stopped list rows cropping
  their attachment, which meant a wide file was drawn whole but small: a 16:9 image came out 68x38
  inside a 68dp square, with empty bands above and below it. The tile is 88x68, so that same image
  is drawn 88x50 — about a third larger in each direction — and a 4:3 file nearly fills the tile.

  A tall or square file is drawn no smaller than it was; it sits between side gutters instead of
  bands. The extra 20dp comes out of the text column, and 88 is where that stops being worth it:
  at 96 a typical subject wraps onto a third line, which makes every row taller and fits fewer
  threads on screen. The tile is still 68dp tall, so row height and scroll position are
  unchanged.

  The feed and the board catalog share one row, so both move together. Grid and image-wall layouts
  are untouched. The eight screenshot goldens that show list rows were re-recorded; the grid and
  image-wall goldens did not change, which is the check that this stayed in the list layout.

## [111-Riko] - 2026-08-30

### Fixed
- **List view cut the sides off every attachment.** A list row puts its thumbnail in a fixed 68dp
  square, and the thumbnail filled that square whatever shape the file was. Imageboard attachments
  are almost never square, so a wide image lost its left and right edges and a tall one lost its top
  and bottom — a panel, a screenshot's text, a face — leaving whatever happened to be in the middle.
  In list view the thumbnail now fits inside the tile instead of filling it, so the whole image is
  there. Wide files therefore render shorter than the tile is tall, with the row's own background
  above and below them; the tile stays 68dp, so row heights and scroll position are unchanged.

  Grid and image-wall layouts still fill their tiles. There the tile *is* the content rather than a
  marker beside text, and fitting would put gaps through the wall. Video previews were never
  affected — the player has always letterboxed.

  `MediaThumbnailScaleTest` renders the tile and reads the pixels back, since the scale is not
  visible anywhere else: same layout, same semantics, different raster. It fails if a fitted tile
  crops, and equally if the default stops cropping, which the grid and the wall depend on.

## [110-Nanami] - 2026-08-30

### Fixed
- **Orbin would not open for anyone who had ever chosen a non-default app icon.** 109-Koharu
  removed the icon picker by deleting four of its five launcher aliases and keeping the fifth. That
  looked safe and was not: the manager it removed had spent every launch writing *explicit*
  component enabled states — the chosen alias enabled, the rest disabled — and those survive an app
  update. Such an install carried an explicit "disabled" on the alias that survived, with the alias
  it was actually using deleted, so the app had no enabled launcher component: no icon, no way in.

  The launcher entry now lives on the activity itself, which is the one component whose enabled
  state nothing has ever written, so the manifest decides on every install regardless of what
  happened before. **Updating fixes an affected install** — no reinstall, and nothing local is
  lost. A home-screen icon placed before this update needs adding again from the app drawer, since
  the component behind it is gone.

  `LauncherEntryManifestTest` now asserts the invariant that prevents this: exactly one launcher
  entry, on a plain activity, with no aliases at all. It fails against 109-Koharu's manifest, which
  is how it was checked. Orbin Minimal was never affected — its launcher entry has always been on
  its activity, and it never had aliases.


### Fixed
- **The app's only launch smoke test runs again.** It had been disabled through two releases for
  two different reasons. The first was the app-icon picker's alias writes, removed in 109-Koharu.
  The second, which that removal exposed, is that `MainActivity` asks for the notification
  permission as soon as it is ready: the system dialog opens over it and pauses the activity about
  50ms after its first frame, leaving nothing for the test to query. The API 31 run passing while
  API 35 failed on the same commit is what named it — `POST_NOTIFICATIONS` did not exist before
  API 33. The test now grants the permission before the activity starts, which changes nothing
  about what a real first launch does.


## [109-Koharu] - 2026-08-30

### Removed
- **The app-icon picker is gone, and with it the alternate icons.** Orbin has one mark now, so a
  setting offering five was offering four ways to make the app look like something it is not. The
  choice cost more than it looked: five activity aliases in the manifest, a manager that toggled
  their enabled state on every launch, and a package-change broadcast each time — which is what had
  been tearing the app's only launch smoke test down mid-run and left it disabled. One alias stays,
  permanently enabled and drawing no icon of its own, because it is the component a launcher pins.
- **Ten launcher resources that nothing referenced** went with it — alternate icons for variants
  that had no manifest entry at all, sitting beside the ones that did and looking equally live.

  Existing installs keep their launcher entry. One alias survives, permanently enabled, because it
  is the component a launcher pins — deleting it would break every pinned shortcut belonging to
  someone on the default icon, which is nearly everyone. Anyone who had picked a non-default icon
  gets the new mark. Backups that still carry an icon choice import fine; the field is ignored.

### Changed
- **A new launcher icon: an orbit, and the one body on it.** Two shapes in one terracotta, on the
  dark palette's own ground. What it replaced was seven paths of hairline strokes and four alpha
  levels drawn in a 256 viewport — around half a pixel wide by the time a launcher scaled it, so
  most of the drawing was not there at the size anyone actually saw. It is drawn in the accent the
  rest of the app uses; the old mark was still in the blue and purple of a palette nothing else
  has used since the interface was rebuilt.
- **The default icon is an adaptive icon**, so the launcher masks it to its own shape and Android
  13 can draw it as a themed icon. It was a bare vector, which gets neither. The "Orbital Orb"
  choice in Settings is now called "Orbit", since it is no longer an orb.
- **Both apps draw the mark from one file** in `:core:designsystem`, rather than from a copy each
  that described itself in a comment as being the same as the other.

### Fixed
- **The theme settings govern the interface again.** Theme, AMOLED black and font size reached the
  gallery and the onboarding wizard but stopped at the edge of every redesigned screen, because
  each screen wraps itself in its own theme and that theme read none of them. Dark mode was the
  visible half of it — 108-Ichika made the screens follow the *system*, which is not the same as
  following the setting, and a reader who had chosen Dark on a light phone still got a light app.
  The shell now states all three once and the screens inherit them: Light and Dark are obeyed,
  AMOLED black draws a true-black ground behind the same ink and accent, and the font size scales
  every screen rather than only the Material ones.
- **Font size multiplies the system's own setting rather than replacing it**, so enlarging text
  system-wide is no longer undone by opening the app — and it is applied once, not once per screen,
  which is what an interface where every screen carries a theme would otherwise do.

### Changed
- **Dynamic color and the ported imageboard skins deliberately stop at the same edge.** The
  redesigned screens keep their own palette — warm ink on warm paper, one terracotta accent, a
  colour per board — because recolouring that from the wallpaper would be the interface they
  replaced wearing their layout. Both settings still govern the gallery, the onboarding wizard,
  dialogs and snackbars.

## [108-Ichika] - 2026-08-29

### Changed
- **Orbin Minimal draws the same interface as the full client.** It had a Material feed and a
  Material board picker of its own — a top bar, a list icon, an overflow, checkboxes — which is the
  interface the full client was rebuilt to get rid of, kept alive in a second app that could only
  drift further from the first. Its feed *is* the full client's feed now, from `ui-next`: the same
  rows, the same three layouts, the same pull-to-refresh, the same floating rail. The rail's one
  affordance is Boards rather than Search, because the board picker is the only other place this
  app has, and it is the whole of its navigation — which also means the empty and failed states
  carry the rail, so a fresh install with nothing subscribed is not a screen you cannot leave.
- **The board picker is a list of boards that are on or off**, drawn the way the settings list is
  drawn — a board's name, its title under that, and where it stands on the right in the accent
  colour. It was a checkbox per row, which read as a form to submit rather than switches that take
  effect as you press them. Its title scrolls away with the list, and Refresh is a word under the
  title rather than an icon pinned in a bar.
- **Orbin Minimal's blocked-downgrade screen** is drawn in the same vocabulary as everything else
  rather than as a Material dialog, which was the last screen in that app still looking like what
  it replaced.
- **Feed autoplay in Orbin Minimal is off**, as it is in the full client until you turn it on. It
  used to be forced on there, on the grounds that an app with no settings screen cannot offer the
  choice — but on a feed spanning every board you follow that spent mobile data without asking.
  Videos still play when you open the thread.

### Fixed
- **Dark mode works.** `NextTheme` defaulted to light, and every screen wraps itself in it, so a
  theme chosen around a screen was overwritten by the screen inside it — the whole redesigned
  interface was light whatever the system said. It now inherits an enclosing choice, and follows
  the system when there is nothing to inherit. The goldens could not catch it: a capture that asked
  for dark got a light screen back and looked like a light capture.
- **Orbin Minimal's board list no longer reports an empty provider when a refresh fails** with an
  exception carrying no message. The failure became a null message, which the screen could not tell
  from "this provider has no boards".

## [107-Tsumugi] - 2026-08-29

### Fixed
- **The feed, board catalogue and media wall now scroll their headers away**, which is what the
  thread reader and the settings list already did and what the documentation has claimed all along.
  All three pinned the title and the layout switch in a band above the list instead, spending a
  strip of every screen on furniture — the exact thing the interface was rebuilt to stop doing. The
  screenshot goldens could not see it, because at rest a pinned header and a first-item header are
  the same picture; there is now a test that scrolls, checked against the pinned layout to confirm
  it fails on it.
- **The feed header no longer stacks on top of itself** when it is not the direct child of a
  column. It emitted its title, its layout switch and its separator as siblings with no parent
  layout of its own, so moving it into the grid made all three overlap.

## [106-Yuna] - 2026-08-28

### Changed
- **Settings are editable where they stand — all of them.** Eleven rows still handed you back to the
  category screens the list replaced, so pressing a setting could drop you into the interface this
  one was built to get rid of. Every row is now edited in place: font size, the two timeouts and the
  cache limit open their options under the row (they were always fixed lists, never free-form), and
  tags, the user agent and quiet hours open a text field under the row, written on Save rather than
  on every keystroke. The built-in content filter and HTTPS-only state their guarantee and cannot be
  pressed at all.
- **Actions that need the system open the system, not another screen.** The saved-media folder, the
  backup export and import, the crash-details file and the update check run from their own row, with
  the platform's own picker over this screen. Each says what it will do before you press it, because
  "merges rather than replaces" is not something to find out afterwards.
- **A settings result from Search lands on the setting.** It used to open the category screen the
  setting lived on. The list is lazy now and search results carry a row's id, so it scrolls to the
  row itself.

### Removed
- **The seven settings category screens.** Content & Feed, Notifications, Appearance, Media &
  Playback, Privacy & Network, Storage & Backup and Advanced, along with their routes and the row
  components they shared. Everything they held is in the one list.

### Fixed
- Quiet hours were shown even with thread-watch notifications off, and the DNS-privacy notice —
  the only way you learn your lookups have stopped being encrypted — existed only on the deleted
  privacy screen. Both are back where they belong, in the list.

## [105-Himari] - 2026-08-28

### Fixed
- **Every screen was cut off at the top and the bottom.** The interface draws edge to edge, and the
  top bar and bottom navigation bar it replaced were what had been keeping content out of the status
  bar and the gesture handle — nothing took that job over, so the first row of each screen sat under
  the clock and the rail sat behind the navigation bar. Content is now held clear of both, while the
  background still runs to the edges and lists still scroll underneath. The command sheet also moves
  with the keyboard rather than leaving its results behind it, and the offline banner clears the
  status bar.
- **A screenshot golden could not have caught it:** Robolectric renders with no system bars unless a
  test puts them there. There is now a test that dispatches real insets and asserts content clears
  them, checked against the broken layout to confirm it fails on it.

## [104-Akari] - 2026-08-28

### Changed
- **The interface is rebuilt.** Every screen now comes from `:ui-next`: a feed, thread reader,
  board catalog, settings list and media wall drawn from one small vocabulary — one bar, one
  separator, actions set as words. The old interface spent a top bar and a bottom navigation bar on
  every screen before drawing a single post, reached twenty-one destinations through those bars and
  their overflow menus, and boxed every row in an elevated card. What replaced each part is listed
  below; nothing here is a reskin of the old screen.

- **One floating bar replaces both the top bar and the bottom navigation bar.** It says where you
  are and offers one affordance — Search. There is no back button, because layers are dismissed by
  dragging them down, and no tabs, because there are no longer tabs. It slides away as you scroll
  down and returns on any scroll up, which is what the "full-screen feed" setting now drives.

- **A command surface replaces navigation.** One list holding every board, the threads you were
  last reading, all fifty-nine settings, the other destinations and three actions, filtered by what
  you type. To someone typing `auto` there is no meaningful difference between a screen called
  Media & Playback and the toggle inside it they actually wanted, so both are in the same list. An
  empty query offers places and actions rather than the whole catalogue, and a label that starts
  with the query outranks one that merely mentions it.

- **The subscribed feed is one list, ordered by activity.** It was a list of boards each containing
  threads, so a quiet board's stale thread outranked a busy board's live one purely on alphabetical
  board order. Every subscribed board is merged and sorted by when each thread last moved. Board
  headers and per-board collapsing go with that grouping; a colour per board replaces them, so a
  mixed feed is still sortable by eye.

- **Settings are one scrolling list.** Fifty-nine of them under the seven headings the category
  screens used, which are waypoints now rather than destinations: you can flick past a heading, and
  you cannot flick past a screen. Toggles flip where they stand and choices open under their own
  row. Twelve settings that need a keyboard, a time picker or a file picker still open the screen
  that has the right editor, so the trip is the exception rather than the rule.

- **A read thread loses its weight rather than being dimmed.** Dimming made a thread you had
  already opened harder to read; losing the bold makes it easy to skip without making it hard to
  read.

- **Actions are words placed beside what they act on**, rather than icons in a bar. Each carries a
  button role and a 48dp touch target, which a clickable label does not get for free.

### Added
- **A reply's depth is visible in the thread reader.** The reader has always been one flat
  chronological list, leaving the reader to follow quote links by hand to see what answers what. A
  reply now steps in once per link in the chain it hangs off, marked with a hairline in the board's
  colour. Depth is derived from quote links: quoting only the opening post is not nesting, because
  that is how people address the thread itself; a post quoting several takes the shallowest, because
  a reply rejoining a top-level conversation belongs to the one it rejoins; and a quote pointing
  forward or out of the thread is ignored, so depth stays well-defined. Order is never changed.

- **A thread's reply counts survive on a saved copy**, because they are counted from quote links
  rather than read from the backlinks the data layer fills in, which a saved copy may not carry. A
  saved copy also says so in the reader's subtitle — otherwise a thread that has moved on since
  simply looks quiet.

### Fixed
- **A post with more than one attachment showed only the first.** Most engines allow one file per
  post, so this stayed invisible; not all of them do. Every attachment now renders, swiped through
  in place when "media scroll in thread" is on and stacked when it is off.
- **A long board id ran its badge off the edge of its tile** on the media wall and the feed's
  image-only cells.
- **An action's ripple was not clipped to the shape it belonged to**, because the click arrived as
  a modifier from the caller and landed before the component's own clip.

### Removed
- **The settings hub and the settings search screen.** The hub was seven doors; the search screen
  existed to find your way back through them, and its index feeds the command surface now. Both
  were what one list plus a command surface is for, so keeping them would have been keeping the
  problem.
- **The previous feed, thread reader and media wall**, once everything they carried had a home.
  The tablet feed dock goes with the feed — its refresh, scroll-to-top and settings buttons are
  commands now.
- **Two session-only overrides**: the feed's and the thread reader's thumbnail-size controls. The
  Appearance setting still governs thumbnail size, including how dense the thread's file wall is.

### Not carried over
- The gallery's return-scroll round-trip in the thread reader, which used to carry the viewer's
  page back so the thread scrolled to the attachment you had been looking at.
- The board catalog draws no sort control, because its stream is fixed to bump order and the view
  model offers no alternative — a chip that does nothing is worse than no chip.

## [103-Hina] - 2026-08-27

### Security
- **Netty moves to 4.1.137.Final.** CVE-2026-59903: `CorsHandler` overwrote a `Vary` header the
  application had already set, so a cache in front of it could serve one user's response to
  another. The pin sat at 4.1.136.Final, the last affected release. Netty reaches this project on
  the Gradle plugin and test classpath rather than either APK, and nothing in an Android client
  runs a `CorsHandler`, so this closes an alert rather than an exposure.


### Fixed
- **The Orbin Minimal asset version lost its `v`.** Hoisting it into the step that derives the
  release title reused that step's version string, which strips `minimal-v` to get the bare number
  for the title — where asset names need only `minimal-` stripped. It republished
  `minimal-v6-Rin`'s notes pointing at `orbin-minimal-6-Rin.apk`, a file that does not exist, and
  the next release would have dropped the `v` from the APK itself.


### Added
- **Orbin Minimal's release workflow can regenerate the notes of a release it already published.**
  `notes_only` skips the build and the upload entirely and rewrites just the notes, which is how
  `minimal-v6-Rin` gets the changes list it should have had. The notes come from the same step a
  real release uses, so a repaired release and the next one cannot disagree about what counts as
  a change — and the asset version moved to a step that runs either way, so the checksum command
  still names the right file when nothing is being built.


### Fixed
- **Orbin Minimal's release notes listed changes to its front end only.** The notes filtered the
  log to `app-minimal`, which describes the screen rather than the app: `minimal-v6-Rin` shipped a
  real fix to the image copy, in `:media`, and published an empty changes list — which reads as
  "nothing changed", and is worse than no list at all. The notes now cover every module the app
  actually ships, read out of `app-minimal`'s own build file so that adding a module widens them
  automatically rather than waiting for someone to notice two lists disagree.


## [102-Mei] - 2026-08-27

### Added
- **`retitle-release.yml` gained a backfill mode and a title override.** `from_number`/`to_number`
  retitles a range of full-client releases in one dispatch; `title` sets an exact string for one
  release. It also carries four codenames a tag cannot express — `TRAPPIST-1` and `Luyten 726-8`,
  whose hyphens belong to the star designation rather than separating words, and Barnard's and Van
  Maanen's Star, whose apostrophes no tag ever carried.
- **A workflow that applies the release-title convention to an already-published release.**
  Titles are derived from the tag from now on, but releases published before that kept whatever
  was typed into the dispatch form — v101-Hana is titled "Hana". `retitle-release.yml` re-derives
  the title with the same rule and sets it, changing the title and nothing else: not the body, not
  the tag, not one asset. Re-running the release workflow would also fix a title, but it would
  rebuild and re-upload the APK under the same URL and change the checksum of a file people may
  already have downloaded.

### Changed
- **The clipboard copy moved from the gallery feature into `:media`.** That is the layer which
  already holds a network client; a feature module reaching for OkHttp directly is how the
  `feature → domain → model` boundary erodes. The screen asks its ViewModel, which asks an injected
  `ImageClipboard`.
- **`retitle-release.yml` can rewrite a release body's leading heading.** Opt-in, single-release
  only, and never during a backfill: the body is prose someone published, and the only part of it
  this workflow has any business touching is the heading that repeats the title.
- **The full client's back catalogue is titled to the convention.** Releases v27 through v100 read
  "Orbin 57 - Arcturus" rather than a bare "Arcturus", matching the current releases and the Orbin
  Minimal line. Where an older title carried a summary after a colon, the summary is kept — it is
  worth more to a reader scanning the list than uniformity is.
- **The dotted-version era (v23.8 to v25.2.1) is deliberately left alone.** Those tags carry no
  codename, so the name lives only in the release title: retitling `v25.2.1` from "Cleopatra" would
  not reformat that codename, it would delete it.
- **Both apps' releases are titled the same way.** The full client published as "Hana" while
  Orbin Minimal published as "Orbin Minimal 5 - Aoi" — on a releases page carrying both apps, one
  of those says what it is and the other does not. Titles are now derived from the tag rather than
  typed into the dispatch form: `v101-Hana` becomes "Orbin 101 - Hana" and `minimal-v5-Aoi`
  becomes "Orbin Minimal 5 - Aoi". A tag with no codename (`minimal-v3`) reads "Orbin Minimal 3",
  and a codename hyphenated in the tag (`v48-Sirius-B`) is spaced back out.
- **Dispatching a release takes one input.** The free-text `tag_message` is gone from both release
  workflows; the derived title annotates the tag too, so the tag message and the release title
  cannot say different things. That free-text field is how the two lines drifted apart.

### Fixed
- **The release-heading rewrite could not reach a release whose title was already correct.**
  `retitle_one` returned as soon as the title matched, and the heading rewrite sat below that
  return — so the one release it was built for, whose title had been fixed an hour earlier, was
  skipped and the run still reported success. Skipping the title no longer skips the body.

### Security
- **Copying an image no longer goes around the app's own network stack.** The clipboard copy
  opened a raw `HttpURLConnection`. That still spoke HTTPS — the platform enforces it — but it
  bypassed everything the shared client exists to provide: the request resolved through the system
  resolver rather than DNS-over-HTTPS, announcing to the network which host was being read from at
  the moment of the copy, and it carried the JVM's default user-agent instead of the configured
  one, making that single request identifiably different from every other request the app sends.
  One copy was enough to undo settings deliberately switched on. It goes through the injected
  client now, and inherits the configured timeouts along with the rest.

## [101-Hana] - 2026-08-26

### Fixed
- **A spoilered video no longer plays itself in the subscribed feed.** Autoplay checked that the
  attachment was a video but not that the poster had marked it, so the one file in a thread that
  was meant to stay hidden until tapped started playing on its own as the row scrolled into view —
  and kept playing. Orbin Minimal already had this guard; the full client, which is where autoplay
  originated, did not.
- **The feed drew no spoiler blackout at all.** Even paused, a spoilered attachment's thumbnail was
  shown in the clear in the subscribed feed: the preview reached for the raw image rather than the
  thumbnail component that knows what a spoiler is.
- **Spoilers are hidden in a thread's media grid.** The grid that shows every attachment in a
  thread at a glance drew the play badge for video and nothing for a spoiler, so the whole point of
  opening that view — seeing everything at once — included the files marked not to be seen.

### Changed
- **One spoiler blackout, drawn identically everywhere.** Three screens each drew their own, at two
  different opacities, and a fourth drew none — which is how a missing one stayed invisible. There
  is a single `SpoilerOverlay` now, and the board catalog's lighter 72% scrim moves up to the 85%
  the rest of the app uses.
- **Both apps ask one function whether an attachment may autoplay.** The rule was written out in
  each feed, and the two answers had already diverged. `canAutoplayInFeed` is covered by unit
  tests, and the thread media grid has a screenshot golden showing a spoilered tile blacked out.


### Changed
- **Orbin Minimal's release assets no longer say "minimal" twice.** The workflow named each file
  after the tag, and the tag already begins with `minimal-`, so `minimal-v4-Yui` shipped as
  `orbin-minimal-minimal-v4-Yui.apk`. Assets now read `orbin-minimal-v4-Yui.apk`, alongside the
  full client's `orbin-v100-Sakura.apk`. The checksum command quoted in the release notes is
  generated from the same string, so it names the file that is actually attached.
- **Orbin Minimal's release notes describe the app rather than the app it used to be.** The blurb
  was written before the feed had media in it, so it defined the app entirely by what it lacks —
  and never mentioned the previews and scroll-triggered video that are now the reason to install
  it. It leads with what the app does, and still says plainly that always-on autoplay will use
  mobile data without asking.

### Security
- **The ten security version pins are written once, not twice.** They have to be installed on both
  the Gradle plugin classpath and every project configuration, and a Kotlin build script runs its
  `buildscript` block before any top-level declaration exists — so the rules had been spelled out
  longhand in both places. The table now lives in `gradle/security-pins.txt` as data, and the rule
  that applies it is built once, in the scope that runs first, and reused by the other. Under the
  old arrangement the Commons IO pin had already drifted to two different versions, fixed by hand
  in 100-Sakura — this removes the place the next one would have come from.
- **A pin that was never reaching project configurations now does.** The project-side rule for
  Commons IO matched group `org.apache.commons`, which has published no release of it since 1.3.2
  — the real coordinate is `commons-io:commons-io`. It matched nothing, so project configurations
  were not pinned at all; the typo was invisible because the plugin classpath had it right.
- **A pin is a floor now, not an exact version.** `useVersion` forces in both directions, so the
  httpclient entry — pinned at the advisory's fixed 4.5.13 while the dependency tree asked for
  4.5.14 — was downgrading a build every time it ran, in the name of security. A pin below what
  already resolved is left alone.

## [100-Sakura] - 2026-08-26

### Changed
- **Release codenames are now popular Japanese female names**, for both apps, from this release
  and `minimal-v4` onward. They replace the pasta names used for v91-v99, which replaced star
  names before that. Both lines draw from one pool and a name is never reused, so a codename
  identifies exactly one release across the two.
- **Orbin Minimal's tags carry a codename for the first time.** `minimal-v1` through `minimal-v3`
  were bare numbers; from `minimal-v4-Yui` the shape matches the full client's. Its `versionName`
  follows suit — `4-Yui` rather than `4`.

### Security
- **A security version pin had drifted between the two scopes that apply it.** Commons IO was
  forced to 2.20.0 on the plugin classpath but 2.18.0 on project configurations — the same CVE,
  two answers. Netty and protobuf are read from `gradle.properties` precisely so the two scopes
  cannot disagree; the other eight pins are still written twice, and this is the first to drift.
- **Removed the unused `jsoup` version-catalog entry.** Nothing references it — the providers parse
  markup themselves — so it produced dependency alerts and update PRs for a library that has never
  shipped in either APK.

- **Debug logging is stripped from release builds.** Preloading logs the media URL it is fetching
  at debug level, and nothing removed it when minifying — so an app that encrypts everything it
  stores was writing what a reader is looking at into the system log. Warnings and errors stay:
  they carry no browsing content and are what makes a crash report legible.

### Fixed
- **Orbin Minimal: copying an image from the viewer works.** It never could. The gallery hands the
  file over through a `FileProvider`, which that build did not declare, so every copy fell back to
  copying the URL and reported "Image unavailable" — blaming the image for a missing manifest
  entry.
- **A watched-thread notification opens the app when tapped.** It carried no content intent, so a
  tap only dismissed it: a notification about a thread could not take you to the thread, or
  anywhere.
- **"1 new reply", not "1 new replies".** The notification body was English assembled in code,
  which also meant it could not be translated. It is a plural resource now.

## [99-Rotini] - 2026-08-26

### Added
- **Orbin Minimal: previews in the feed, and video that plays as you scroll.** Each row now carries
  the opening post's first attachment, and a row whose attachment is a video plays it — muted —
  while the row is on screen, stopping and releasing the player as it scrolls away. This is the
  behaviour the full client offers as an opt-in setting; because this build has no settings screen
  it is always on, which on a feed spanning every board you follow will use mobile data without
  asking. A spoilered video never autoplays: it stays blacked out until tapped, since starting
  playback would hand over exactly what the spoiler is hiding.

### Changed
- **The board list no longer recomputes on every recomposition.** Filtering, sorting and splitting
  the boards into sections ran again on every scroll, keystroke and favourite toggle — and the
  filter builds and lowercases a string per board. It is computed once per change of input now.
- **The watched-thread notifier no longer blocks a worker thread.** It read settings with
  `runBlocking` from inside a coroutine, once per notification posted.

## [98-Ziti] - 2026-08-25

### Fixed
- **The all-media wall no longer reports a partial sweep as a complete one.** Boards whose catalog
  could not be fetched were counted internally but never shown, so "9 files from 70 boards" read
  exactly the same whether every board answered or a third of them failed. The count of boards that
  could not be loaded now appears beneath the summary.
- **A thumbnail that fails to load is readable again.** The tile draws "Image unavailable" across
  its bottom edge and the board badge sat on top of it — two runs of white text over each other,
  neither legible. The badge has moved to the top of the tile. This is a common sight rather than a
  rare one: the wall asks every board for thumbnails at once and can be rate limited.
- **Orbin Minimal:** a thread with one reply reads "1 reply" rather than "1 replies".
- **Orbin Minimal:** the board picker is no longer a dead end. An empty list was drawn as a
  spinner, so a provider that returned no boards — or a fetch that failed — left it turning
  forever with no explanation and no way out. Loading, empty and failed are now three different
  screens, and the last offers a retry.
- **Orbin Minimal:** opening the board picker fetches the board list. Nothing ever asked for it, so
  on a fresh install there was nothing to pick from and no way to make it appear. There is a
  refresh action in the bar as well.
- **Orbin Minimal:** "Back" and "No subject" are translatable, rather than English baked into the
  code.
- **Release notes name the right previous version.** Both APKs are tagged on the same branch, so
  the full client's notes diffed against whichever tag was nearest — v97-Penne's read "Changes
  since minimal-v1" because Orbin Minimal happened to release in between.

### Added
- **Screenshot coverage for Orbin Minimal and the all-media wall.** Neither screen had ever been
  drawn in a test; both were covered only by logic tests over their view models. Every state a
  reader can land on is now captured and compared on each pull request, which is how the defects
  above were found.

### Changed
- **The repository checks its own consistency on every pull request.** The shipped version is
  written in `gradle.properties` and quoted in four other files, and nothing held them together —
  v85 through v89 all shipped versionCode 107, and the README has been left a release behind more
  than once. `scripts/validate_repo.py` also verifies the changelog's links resolve to tags that
  exist; 38 of 102 entries had no link at all.

## [97-Penne] - 2026-08-25

### Changed
- **Orbin Minimal versions and releases on its own line**, starting at **1** rather than inheriting
  the full client's number. It is a separate app with its own cadence, and a first release labelled
  114 would say something untrue about it. Tags are `minimal-v*`, built and published by their own
  `release-minimal.yml`; the full client's release no longer carries the minimal APK, since
  publishing one APK under two version schemes is how a download gets mistaken for the other app.

### Added
- **Orbin Minimal — a second, separate APK.** A pared-back reader whose entire interface is your
  subscribed boards as one flat feed: every thread across every board you follow, merged and sorted
  by latest activity, with a board tag, a title and a reply count per row. Tap to read, tap an
  image to view it full screen. That is all of it — no bottom navigation, no settings hub, no
  search, gallery, downloads, bookmarks, history, notifications, app-lock or themes. It installs
  alongside the full client rather than replacing it, and is published on each release as
  `orbin-minimal-<tag>.apk` with its own checksum.

  It is a different front end over the same layers, not a second implementation: identical
  providers, caching, encrypted storage, board filters and the always-on content filter. Because
  Android sandboxes the two applicationIds separately, its subscriptions are its own — pick boards
  from the list icon in its top bar.

### Changed
- **The shipped version lives in `gradle.properties`** (`orbin.versionCode` / `orbin.versionName`)
  instead of `app/build.gradle.kts`, so one edit moves both APKs. Two build files each holding a
  literal version is how a bump gets half-applied — which has already happened here once, with
  v85 through v89 all shipping versionCode 107.
- **Release signing is configured once** in the build-logic convention plugin rather than inline in
  `app/build.gradle.kts`. Two copies of that logic would drift, and the way they would drift is one
  APK silently shipping debug-signed.

## [96-Linguine] - 2026-08-22

### Added
- **Deep scan for reply media (opt-in).** The all-media wall reads board catalogs, which reach each
  thread's opening post but not the files attached to its replies. Switching this on follows the
  catalog sweep with a second pass that walks every thread it found and adds what it finds inside.
  Off by default, and worth understanding before switching on: it is one request per *thread*
  rather than per board — thousands of them — so it is trickled out at about one a second to stay
  inside what providers ask of a client. It fills over hours rather than minutes, runs only while
  the all-media screen is open, and stops the moment you switch it off or leave. New files append
  at the end, so nothing already on screen moves. Toggle it from Settings → Content & Feed or the
  compass button on the wall itself; the wall reports "Deep scan: 120/3,412 threads" while it runs.
  A thread the wall's filters dropped is not walked, so the deep scan cannot reintroduce it.

## [95-Farfalle] - 2026-08-21

### Added
- **"All media" — every file on every board in one grid.** A new screen that sweeps every board's
  catalog and pours every image and video it finds into a single continuous grid, with no board to
  pick and no thread to open first. It fills board by board as the sweep runs, so there is
  something to look at within a second or two rather than a spinner until every board is in, and
  what is already on screen never reshuffles underneath you. Reachable from Settings →
  Content & Feed, and from the grid button in the Gallery tab's top bar. Pull down to re-sweep.
  Your board filters, hidden tags and the always-on content filter all apply, and a file posted in
  two places appears once.
- **The fast scrollbar now works on grids, not just lists.** The all-media wall runs to thousands
  of tiles, where flinging never gets anywhere; press or drag the bar to cross it in one gesture.

### Changed
- **Tapping a file opens the gallery at that exact file.** The gallery could previously only be
  opened at a position in a thread's media, which the all-media wall has no way to know — it holds
  a catalog's files, a different list from the thread's. It now accepts the file itself and finds
  it, falling back to the position if the file has since been deleted from the thread.

### Known limitations
- The all-media sweep reads board catalogs, so it reaches every thread's opening post plus whatever
  teaser replies a catalog carries — not every reply in every thread. Reaching those would mean one
  request per thread, thousands per sweep, which is the traffic pattern that gets a reader
  rate-limited by the provider.

## [94-Fusilli] - 2026-08-21

### Added
- **"All boards" in Settings → Content & Feed.** Opens a full-screen gallery of every board the
  provider offers. The gallery itself is not new, but it was only reachable from the empty
  subscribed feed, so it disappeared the moment you subscribed to anything and there was no way
  back to it. Now there is.

### Fixed
- **The board gallery no longer bypasses the built-in content filter.** Board lists were filtered
  when read from the cache but not when returned straight from a refresh, and the gallery uses the
  latter — so it listed boards the always-on filter exists to remove. A hole that was invisible
  only because the screen was so hard to reach.
- **The board gallery honours your own board filters.** "Hide NSFW boards" and hidden tags applied
  to the home board list but not here, which would have made a gallery of every board the one place
  those settings did nothing. The random-board button also drew from the unfiltered list, so it
  could drop you into a board you had hidden; it now picks only from what is shown. A gallery left
  empty by filters says so, rather than claiming the provider returned no boards.

## [93-Orecchiette] - 2026-08-20

### Added
- **A fast scrollbar down the right edge of a thread.** Press the track to jump straight to that
  point, or drag the thumb to sweep the whole thread under your finger. Flinging moves by whatever
  momentum it happens to carry, which makes reaching the middle of a long thread a matter of
  flinging repeatedly and overshooting. The bar positions by post rather than by pixel — a lazy
  list only knows the height of what it has already measured — so a thread of very uneven posts
  tracks slightly unevenly. It is absent rather than greyed out on a thread that already fits on
  screen, so it never eats a tap meant for a post.

### Fixed
- **A thread stops rewinding to where you opened it.** 92-Rigatoni made the scroll restore run
  whenever the list was rebuilt, which fixed reopening the app but introduced a worse problem: the
  position it restored *to* was a snapshot taken when the thread was opened and never updated
  afterwards. Rotating, or a refresh that passed through the loading state, therefore threw the
  reader back to the start of the thread — and the save that followed wrote that stale position
  over the real one, so the place you had actually read to was lost. The restore target now moves
  with you.

## [92-Rigatoni] - 2026-08-17

### Added
- **A scroll-to-bottom button in the thread top bar.** The bar could already be tapped to jump to
  the top, but that gesture is invisible and had no opposite, so reaching the newest replies in a
  long thread meant flinging. Works in both the post list and the thumbnail grid, and lands on the
  true end of the thread rather than the top of the final post.

### Fixed
- **A thread reopens where you left off after leaving the app.** Two faults had to be fixed for the
  position to survive. It was only written 600ms after scrolling stopped, so leaving inside that
  window and having the process killed later — reclaimed in the background, or a device restart —
  lost the write entirely; it is now also flushed when the app is stopped. And the guard that stops
  a pull-to-refresh from yanking you back was itself saved across process death, so on a cold start
  it suppressed the very restore it should have allowed: the position was read from the database
  and then ignored.
- **Rotating a thread no longer jumps to the top.** The scroll-to-top request was saved across
  configuration changes and never reset, so it re-fired on every rotation and overrode the
  scroll-position restore.

## [91-Bucatini] - 2026-08-15

### Changed
- **Release naming:** pasta codenames replace star codenames for release milestones. The star era
  ran from v30 and closed with v90 — Vega; from v91 the codenames are types of pasta, returning to
  the food themes used for v4–v22. Only forward-looking documentation changed — the historical
  record of past eras is left as it was — and the tag format `v<number>-<Codename>` is unaffected.
- **No functional changes.** This release carries documentation, two code comments and the version
  bump only. The app behaves exactly as 90-Vega does; there is no reason to update for it beyond
  keeping the version number current.

## [90-Vega] - 2026-08-15

### Added
- **A built-in content filter that cannot be turned off.** Gore, shock, abuse and violent content
  is removed from every surface that shows post text, board metadata or a filename: board
  catalogs, threads and their replies, the subscribed feed, search, the gallery, reading history,
  bookmarks and downloads. A thread whose opening post matches is not rendered at all, and is kept
  out of history. There is no setting behind it — it survives a settings reset, a restored backup
  and a fresh install — and Settings lists it read-only so a reader who notices something missing
  can find out why.

  The term list is deliberately blunt. Alongside unambiguous terms it filters the bare words
  `death`, `gun`, `murder`, `violence`, `hanging`, `suicide` and `rent`, so ordinary threads about
  death metal, gun control, murder mysteries, hanging out, suicide prevention or the cost of rent
  are removed too. Matching is whole-word, which is what keeps `shotgun`, `parent`, `current`,
  `torrent`, `deathmatch` and `necromancer` readable. Being a keyword filter over text the engine
  provides, it cannot inspect images: it reduces exposure rather than eliminating it.

- **Older builds refuse to run once a newer one has.** After a version launches successfully on a
  device, no earlier version will start there; it shows which build it is and which is expected,
  then exits. The high-water mark is raised only by a launch that has actually got somewhere, so a
  build that crash-loops on startup cannot lock you out of the working build you came from.

  Scope worth knowing: Android already refuses to install a lower `versionCode` over an existing
  app, so this covers what gets past that — `adb install -d`, and installs that keep app data while
  replacing the APK. It does not survive uninstall-then-reinstall, which wipes the stored mark
  along with the rest of the app's data.

### Fixed
- **`versionCode` and `versionName` are correct again.** Every release from 86-Alula through
  89-Albireo shipped the metadata of 85-Tania — `versionCode` 107 and the name `85-Tania` — because
  `app/build.gradle.kts` was never bumped after v85. Builds were indistinguishable to Android and
  to Orbin's own version display and update check. This release moves to `versionCode` 108 and the
  matching name.

## [86-Alula] - 2026-08-13

### Changed
- **Every reading surface's text now lives in string resources, ready for translation.** The feed,
  board catalogs, the thread viewer, gallery, search, history, downloads, the app lock and safe
  mode had every label compiled into code; they now draw from per-module `strings.xml`, so
  translating Orbin becomes contributing a `values-xx` folder rather than editing Kotlin. The
  settings and onboarding screens, and messages composed in view models, still carry literals —
  each is coupled to code in a way that deserves its own change.
- **Java-Kotlin static security scanning is restored.** Kotlin was temporarily upgraded to 2.4.20-Beta1
  to fix a build-cache deserialization vulnerability, but this exceeded CodeQL's Kotlin extractor
  version ceiling, silently disabling code analysis on every PR. CodeQL support is required before
  moving to 2.4.20; Kotlin is reverted to 2.4.10 and the build-machine vulnerability is deferred
  until 2.4.20 stable releases (Q4 2026).

### Fixed
- **Thread and catalog state that was only visible is now spoken.** TalkBack now announces whether
  a post is collapsed or expanded (and what tapping its header will do), whether a feed thread is
  muted, and whether a thread in the feed or a board catalog has already been read — all states
  that previously existed only as dimming or a chevron. One limitation is recorded rather than
  hidden: a blacked-out spoiler is still spoken immediately by screen readers, because the
  tap-to-reveal masking is purely visual; fixing that requires restructuring how comments render.
- **Hidden tags now apply where you actually read.** They filtered the subscribed feed and the
  board list, but board catalogs and thread replies ignored them entirely — so a keyword you had
  hidden vanished from the feed and reappeared the moment you opened the board it was posted on.
  Catalogs now drop matching threads and threads now drop matching replies. An opening post is
  never hidden inside a thread you opened deliberately.
- **Some hidden tags matched every thread in the feed.** The filter compared your tags against a
  debug rendering of the post rather than its text, so tags like `raw`, `nodes` or `quotelink`
  matched everything and emptied the feed. Matching now uses the comment's own text.

### Added
- **Save a thread's text, so a pruned thread survives.** Downloads have always covered a thread's
  media; its words were never kept. **Save thread** in the thread's overflow menu stores every post
  — subject, comment, poster and attachment links — and when that thread later can't be fetched,
  because it was pruned or deleted, Orbin shows your saved copy with a banner saying so instead of
  an error you can do nothing about. Saving again captures replies posted since; nothing refreshes
  a saved copy on its own. A saved thread reads as plain text: the formatting and quote links come
  from a provider's parser, which isn't re-run on stored posts.
- **Hide by who posted, not just what was posted.** A hidden or muted tag prefixed with `name:`,
  `cap:`, `trip:` or `id:` matches the poster instead of the post. Names and capcodes match as
  substrings; tripcodes and per-thread poster ids must match in full, since a partial match on an
  opaque identifier would quietly catch unrelated posters.

## [85-Tania] - 2026-08-13

### Added
- **Browse images only or videos only.** A new **Show media** setting under Settings → Media &
  Playback restricts every view that shows post media — the subscribed feed, board catalogs, thread
  view, the thread gallery and the gallery browser — to one kind of attachment. Threads left with
  nothing to show drop out of the feed and catalogs rather than appearing as blank tiles, since a
  catalog cell is its OP's thumbnail. GIFs and APNGs count as images; audio and unrecognised files
  are hidden by either filter. The choice also governs what "download all media" pulls from a
  thread and what the gallery browser preloads, so neither spends data on files that are not being
  shown. Defaults to all media, and is included in backups.

## [84-Talitha] - 2026-08-13

### Changed
- **Orbin now runs on Android 12 and newer, instead of Android 15 and newer.** Nothing in the app
  required Android 15: the entire codebase contained a single SDK-level check, and it guarded for
  Android 13 and below — a branch that could never run at the old floor. Lowering `minSdk` to 31
  keeps every feature intact, since Material You dynamic color and the app's other Android 12-era
  foundations start there. Two behaviours degrade gracefully below Android 13, as the platform
  intends: predictive back gestures don't engage, and the notification-permission prompt doesn't
  apply because those versions grant it at install time. Instrumentation tests now run against both
  ends of the supported range rather than only the top.

## [83-Megrez] - 2026-08-13

### Fixed
- **The board list survives closing the app and is readable offline.** It was cached in memory for
  the lifetime of the process only, so the offline banner would appear over an empty board list
  after a restart with no connection. Each provider's boards are now stored in the encrypted
  database, in the order the provider returned them, and refreshed in the background when the cache
  is empty or more than a day old. A failed refresh keeps showing the stored list rather than
  emptying it.

### Changed
- **Android Lint now runs in CI.** ktlint and detekt both read Kotlin as a language; neither knows
  what an API level, a manifest or a resource is, so that entire category of check had never run.
  Existing findings are recorded in per-module baselines and new ones fail the build.
- Updated kotlinx.serialization, Compose, Media3, Paging, Roborazzi and Benchmark to current
  releases.

### Added
- **An on-device test for the encrypted database open path**, covering the failure that shipped in
  82-Alioth: reopening with the same passphrase, opening a second pooled connection, recovering a
  database written under the old zeroed key, and recreating a file that cannot be decrypted at all.
  SQLCipher's native library cannot load under Robolectric, so this path was previously untestable
  and untested.

## [82-Alioth-p2] - 2026-08-13

### Fixed
- **The app crashed on launch with "file is not a database" for everyone upgrading to 82-Alioth.**
  The heap-hygiene step added in 82-Alioth zeroed the SQLCipher passphrase immediately after handing
  it to Room's open-helper factory — but Room opens the database lazily, on whichever background
  thread first touches a DAO, and SQLCipher keeps the passphrase by reference rather than copying
  it. Every open therefore used 32 zero bytes instead of the real key, which SQLCipher reports as
  "file is not a database" against an existing encrypted `orbin.db`. The passphrase now lives as
  long as the database does. Databases *created* by 82-Alioth are keyed with those zero bytes: they
  are detected on the failing open and rekeyed to the real passphrase, so bookmarks, history and
  downloads survive. Any database that still cannot be opened is recreated empty rather than
  crashing the app on every launch.

## [82-Alioth-p1] - 2026-08-12

### Fixed
- **Hardened passphrase recovery against a stored key that can no longer be read.** A SQLCipher
  passphrase whose stored form is malformed, or whose Android Keystore key is gone, no longer
  throws out of app startup: it is treated as "no usable passphrase", and a fresh one is generated
  with the old database dropped so it can be recreated. A failure to write the new passphrase back
  is likewise tolerated rather than fatal.

### Known issues
- **This release does not fix the 82-Alioth launch crash it was cut for.** The passphrase was never
  the unreadable part — it was being zeroed before SQLCipher read it — so affected users kept
  crashing on launch until 82-Alioth-p2.

## [82-Alioth] - 2026-08-12

### Fixed
- **A thread whose response contained no posts crashed the app** instead of reporting that the
  thread was gone. Threads that have been pruned or deleted now surface as a normal "not found"
  error the UI can show and retry from.
- **Reading history could lose an update when two entries were recorded at once.** Recording an
  entry read the existing row, merged it, and wrote it back as three separate steps, so concurrent
  recordings could overwrite each other's scroll positions; the read-modify-write now happens in a
  single database transaction.
- **Pull-to-refresh on a board catalog could skip posts.** Paging's initial load defaulted to three
  pages' worth of items while subsequent pages fetched one, so refreshing left a gap where the
  offsets did not line up. The initial load now matches the page size.
- **Watching a thread you had already bookmarked discarded the bookmark's other details.** Watching
  now flips the watched flag on the existing bookmark instead of replacing it wholesale, and only
  creates a new bookmark when there wasn't one.
- **Switching providers carried the previous provider's subscribed-feed state across.** Scroll
  position and which boards were collapsed are now tracked per provider, so each provider's feed
  keeps its own state instead of inheriting whatever the last one was showing.

### Security
- **The app lock no longer offers an unauthenticated way past itself.** When biometric
  authentication is unavailable — no enrollment, or enrollment deleted — the lock screen used to
  offer "Continue without lock", which let anyone holding the device walk straight in. It now falls
  back to the device credential (PIN, pattern or password), and if the device has neither biometric
  nor device lock configured it refuses to unlock and asks the user to set a device lock up.
- **The Keystore key protecting local data is now StrongBox-backed where the device supports it**,
  falling back to the TEE otherwise. Both keep key material off the heap and out of a copied data
  directory; StrongBox additionally isolates it in dedicated secure hardware.

### Known issues
- **This release crashes on launch for anyone upgrading with an existing database.** A heap-hygiene
  change zeroed the SQLCipher passphrase before the database was ever opened, so every open failed
  with "file is not a database". 82-Alioth-p1 did not fix it; 82-Alioth-p2 does, and recovers the
  databases this release created.

## [81-Phecda] - 2026-08-09

### Changed
- **Removed dead certificate-pinning scaffolding from the network layer.** An empty
  `CertificatePinner` was wired into the shared OkHttp client with no pins ever configured — a
  no-op that changed nothing about how connections are validated, but whose comment misleadingly
  implied pinning was active. The app's actual TLS behavior (system trust-store validation over
  modern TLS, HTTPS-only) is unchanged.

## [80-Merak] - 2026-08-09

### Fixed
- **The subscribed feed's failsafe lock button could sit right at the edge of a center-mounted
  punch-hole camera's touch dead zone**, making it hard to tap on some devices. It's now nudged
  down by however much the display cutout exceeds the status bar on that specific device — a
  no-op on the common case where the status bar already clears the cutout.

### Changed
- **Video autoplay in the subscribed feed now always starts muted**, regardless of the "Mute by
  default" setting — ambient background motion the user didn't choose to watch no longer starts
  playing with sound. Tapping the video still reveals the usual controls to unmute it.

## [79-Mizar] - 2026-08-09

### Fixed
- **The board catalog showed a blank screen when its catalog failed to load.** A failed refresh
  now shows a retry view with the failure message instead of leaving the screen empty with no way
  to recover short of leaving and coming back.
- **Backup import silently accepted entries from a provider the build doesn't ship**, writing
  subscription and bookmark rows keyed to a provider id nothing could resolve. Those entries are
  now skipped, and the import summary reports how many were skipped.

### Added
- **Confirmation before destructive actions.** Clearing reading history, clearing download
  history, deleting a saved search, and removing a bookmark now ask for confirmation before
  applying, instead of taking effect on the first tap.
- **Offline banner.** A banner now appears across the app whenever the device loses its network
  connection, and clears automatically once connectivity is back.
- **Settings search.** A search icon on the Settings hub finds any individual setting by name (or
  by its section) across all seven sub-screens and jumps straight to it.
- The onboarding privacy step now mentions that local data (history, bookmarks, downloads,
  settings) is encrypted at rest, alongside the existing HTTPS-only and DNS-over-HTTPS signals.

## [78-Alioth] - 2026-08-09

### Fixed
- **A single dead or pruned subscribed board could wipe out the entire subscribed feed.** Any
  settings change forces a fresh network fetch of every subscribed board's catalog, and those
  fetches ran concurrently: one board 404ing cancelled every other board's load and replaced the
  whole feed with a blanket "Resource not found" error. Each board's catalog now loads and fails
  independently — a dead board just comes back empty, and the rest of the feed loads normally.

### Added
- **New setting: download folder structure** (Settings → Storage & Backup). Downloaded media can
  now be organized Flat (unchanged default), By board, By board then thread, or By thread, for
  both the default downloads folder and a custom saved-media folder. A retry always reuses the
  folder a download was originally saved to, even if the setting changes afterward.

## [77-Dubhe] - 2026-08-09

### Added
- **Thread scroll position is now saved.** Reopening a thread — even after fully closing the app —
  resumes at the post you were last reading instead of jumping back to the top. The reading
  position (last-read post plus its exact scroll offset) is stored per thread as part of reading
  history and updates automatically as you scroll.
- **Already-read threads are now visually distinct.** Thread titles in the board catalog and the
  subscribed feed dim once a thread has been opened, in both the List and Grid layouts — a
  visited-link-style cue for spotting new threads at a glance.

## [76-Mirfak] - 2026-08-09

### Fixed
- **The v75 failsafe lock button was centered on the wrong element.** It was centered within the
  title slot's own allocated width instead of the top bar as a whole, so on narrower title slots
  it landed on top of the "Orbin" branding text rather than the true middle of the bar. It's now
  centered on the bar's actual full width regardless of how much space the branding or action
  icons end up taking.

## [75-Alkaid] - 2026-08-08

### Added
- **Failsafe lock button in the subscribed feed's top bar.** Tapping the lock icon, centered at
  the top of the feed, instantly covers the app and demands re-authentication — no need to
  background and re-open it to trigger a re-lock. Only shown when biometric app-lock is enabled,
  since there is nothing to lock otherwise.

## [74-Avior] - 2026-08-08

### Added
- **New setting: autoplay videos in the subscribed feed** (Settings → Media & Playback). When on,
  each thread's *first* attachment plays inline, muted per "Mute by default", as its row scrolls
  into view in List or Grid feed layout — no need to open the thread. Playback starts and stops
  automatically as rows enter and leave the screen, and only ever the first attachment; a video
  behind a swipe (with "Media scroll in board" also on) still needs a tap to open. Off by default.

## [73-Peacock] - 2026-08-08

### Added
- **The subscribed feed (the app's home screen) gets the same List/Grid/image-only layout
  toggle** already shipped for the single-board catalog in v72. Board grouping, per-board
  collapse/expand, and per-board thread-count overrides all keep working in every mode; grid
  modes just lose the sticky pin on board headers, since Compose's grid doesn't support that.
  The v72 board-catalog change didn't touch this screen, which is what most people mean by
  "board view" day to day — this was the actual gap.

## [72-Alnair] - 2026-08-08

### Added
- **Board catalog gets a third layout: image-only, no text.** It joins the existing List and Grid
  views, mirroring the thread viewer's own text/image split — cycle through all three from the
  same top-bar icon. Like the thread grid, it has an adjustable thumbnail size (Medium/Large/Fill)
  with its own size-cycle icon, and only pulls full-resolution images at Large/Fill to avoid the
  same bandwidth-contention regression fixed in the thread grid.

## [71-Elnath] - 2026-08-08

### Fixed
- **Thread grid-view thumbnails were reverted back to blurry — actually worse.** v70-Bellatrix
  made every grid tile fetch the full-resolution source, but the grid can hold hundreds of
  attachments at once; fetching originals for all of them contends for bandwidth and decode time
  while scrolling, so more tiles ended up stuck on the low-res placeholder than before the change
  even shipped. Medium is back to the small provider thumbnail; only Large and Fill pull full
  resolution, as before v70.

### Changed
- **The feed top bar's icon box now shows your selected app icon**, not a plain colored square.
  All five launcher-icon variants moved from `:app` into `core:designsystem` so feature modules
  can render them directly.

## [70-Bellatrix] - 2026-08-08

### Fixed
- **Blurry thumbnails in the thread's grid view.** Grid mode only fetched the full-resolution
  source image at the Large and Fill sizes; the default Medium size (96dp) used the provider's
  ~250px thumbnail, which upscales visibly on most modern phones. It now always requests full
  resolution, matching the reply-list view, which already did this — Coil still downsamples the
  decode to the cell, so this costs bandwidth, not memory.

## [69-Regulus] - 2026-08-08

### Changed
- **Board catalog and thread viewer are less cluttered.** The thread bar's five unlabeled icons
  are now three: Download all media and Export links move into a "More" (⋮) menu, since both take
  a moment to run and neither is reached for on every visit. Catalog cards no longer render reply
  count, media count, poster count, and closed/archived status as bordered `AssistChip`s that each
  duplicated the card's own tap-to-open action — they're now plain tonal labels, since a fact about
  a thread isn't a fifth or sixth button that does the exact same thing as tapping anywhere else on
  the card. Preview-reply rows lost the same redundant per-row click target. A collapsed post's
  header shows a real expand/collapse icon instead of a "[+]" text suffix, and long usernames
  ellipsize instead of crowding the post number and timestamp off the row.

## [68-Deneb] - 2026-08-07

### Changed
- **Settings is a hub, not one long scroll.** The single Settings screen held eight sections and
  35+ options in one column. It now lists six categories — Content & Feed, Notifications,
  Appearance, Media & Playback, Privacy & Network, Storage & Backup — each opening its own screen,
  with Advanced nested one level under Privacy & Network since it's the one page most people never
  open. Every option kept its exact label, default, and behavior; only where it lives changed.

## [67-Pollux] - 2026-08-07

### Removed
- **8kun support.** The 8kun.top LynxChan instance (added in v46–v48) is no longer bundled. It
  drops out of the Site provider picker in Settings automatically, since the provider seam has no
  other place that names it — see `LynxChanProviderModule`. BBW Chan (LynxChan) and 4chan
  (Vichan) are unaffected.

## [66-Spica] - 2026-08-07

### Fixed
- **Typed text in the muted/hidden tags field appeared reversed.** The field was bound directly to
  settings state that updates asynchronously, so the cursor reset to the start after every
  keystroke and each new character landed before the last. Typing is now backed by local field
  state that syncs to storage in the background instead of driving the field directly.
- **14 lint errors in the media module.** Unstable Media3 cache/playback APIs were used without the
  required opt-in, and a thumbnail composable's default `Modifier` value didn't follow Compose's
  modifier-parameter convention.
- A disabled row (e.g. Settings' always-on "HTTPS only" display) was announced to screen readers as
  a disabled button. Rows built from `ModernListItem`/`ModernCompactListItem` with no `onClick` no
  longer attach a clickable modifier at all.
- `ModernCardListItem` attached its own `clickable` on top of the click handling `ModernCard`
  already provides, doubling the touch target and gesture handling for every card list item.

### Added
- A contrast regression test for the 20 ported imageboard skins, checking body text against WCAG AA
  (4.5:1). Existing low-contrast skins are authentic to their source CSS and kept for that reason;
  the test catches any new skin falling short by accident.

## [65-Antares] - 2026-08-07

### Added
- **The catalog and a thread side by side on wide screens.** Above 840dp, opening a thread no
  longer replaces the catalog — a tablet reader keeps the list they are working through. Rotating
  across the threshold promotes the open thread to a full screen rather than losing it.
- **Pull to refresh** on the subscribed feed, the board catalog and a thread. The catalog had no
  refresh affordance at all — Paging only reloads on its own invalidation, so a stale catalog
  stayed stale until the screen was left and re-entered.
- **Spoilers reveal on tap.** They were blacked out permanently, so spoilered post text was simply
  unreadable. Each span reveals on its own; while hidden, a quote link inside a spoiler is inert,
  because it would otherwise take the tap meant to reveal it and navigate the reader to a post they
  could not yet see they were offered.
- **Haptic feedback** on the pull-to-refresh threshold, spoiler reveals and post collapsing. There
  was none anywhere in the app before.

### Fixed
- **A thread could not actually be refreshed.** `ThreadRepositoryImpl` caches for 30 minutes with
  no way to bust it, so asking for new replies returned the snapshot already on screen for the rest
  of that window. `observeThread`/`refreshThread` take a `forceRefresh` flag.
- **Backlink chips were below the minimum touch target.** A bare `clickable` on `labelSmall` text
  is roughly a 16dp target against a 48dp minimum; the touch bounds now expand without inflating
  the glyphs, so the dense catalog look is unchanged.
- **The thread media grid did not reflow.** It was pinned to three columns, right on a phone in
  portrait and stretched absurdly on a tablet or in landscape. It now sizes adaptively like every
  other grid in the app.
- The settings chip row was the one lazy list of eighteen without a stable item key.

## [64-Aldebaran] - 2026-08-06

### Added
- **Baseline profiles.** A `:benchmark` module records the classes used on the startup and feed
  path so ART compiles them ahead of time instead of interpreting them on first launch. Generating
  a profile needs real hardware, so it is a deliberate manual step
  (`./gradlew :app:generateReleaseBaselineProfile`) with the result committed.
- **Instrumentation tests actually run in CI, and actually test something.** The `androidTest`
  sources were compiled but never executed — and had never worked: every test called Compose
  assertion APIs *inside* the composition lambda, asserting against an empty tree because the
  screen under test was never composed. The two feature-screen files are rewritten to compose the
  real screen over in-memory repositories and assert real behaviour — that toggles write through,
  that quiet hours are gated on watch notifications, that retry appears only on failed downloads,
  and that the DNS-fallback notice follows the privacy monitor. A new workflow boots an emulator
  and runs them on every push and PR. The app-launch smoke test is rewritten but `@Ignore`d:
  `MainActivity` renders no Compose hierarchy under instrumentation for a reason not yet found.

### Fixed
- **The protobuf security pin broke instrumentation tests.** `com.google.protobuf:protobuf-*` was
  forced to `3.25.5`, which carries the CVE-2024-7254 fix but predates the `RuntimeVersion` class
  AGP's Unified Test Platform requires — so every instrumentation test died with
  `NoClassDefFoundError` the moment one actually ran. Nothing had run them, so nothing noticed.
  Raised to 4.35.1, which carries the same CVE fix and the class.
- **The Netty security pin referenced a version that does not exist.** Both the plugin classpath
  and project configurations forced `io.netty:netty-*` to `4.1.139.Final`; the newest release on
  that line is `4.1.136.Final`. Nothing had failed only because no resolved dependency pulled in
  Netty — the first one that did broke the build outright. The v57 note claiming Netty was
  "upgraded to 4.1.139.Final, resolving 9 CVEs" was therefore never accurate.
- **Screenshot tests recorded nothing and passed.** A filter meant to keep them out of the
  aggregate `test` task matched by task name, and the Roborazzi record and verify tasks *are* that
  task with extra properties — so the tasks that exist to run screenshot tests excluded them.
  They were the only tests in the module, so both reported success having captured and compared
  nothing.
- **Release-signing fallback now exists.** The developer guide promised local release builds fall
  back to debug signing without secrets; nothing implemented it, and the signing guard fired on any
  task whose name contained "Release" — including baseline profile generation, which never leaves
  the machine.
- **CI never enforced warnings-as-errors.** The developer guide said `orbin.warningsAsErrors=true`
  is what CI uses; no workflow set it. Six warnings had accumulated behind that gap despite an
  earlier release claiming they were all cleared. They are fixed and the flag is now actually
  passed, so the next one fails the build instead of joining them.

### Changed
- **Internal:** migrated off the deprecated `rememberTransformableState`, `TabRow`,
  `Modifier.menuAnchor()` and `MenuAnchorType` APIs, and removed two conditions the compiler could
  already prove.

## [63-Acrux] - 2026-08-05

Two settings stop being on/off switches, for different reasons. "Refresh feed on return" gains
range: both ends of the old switch are still reachable, with intervals between them. Encrypted DNS
loses its off position outright — that one is the point.

### Changed
- **Encrypted DNS is no longer a toggle.** DNS over HTTPS could be switched off, and shipped off
  by default, so the protection was absent for anyone who never went looking for it. It is now
  always on and the setting is *which* resolver answers your lookups — Cloudflare, OpenDNS or
  NextDNS. `DohConfig` has no "disabled" case at all, so plaintext resolution is not a state the
  app can be in rather than a state it merely avoids. The DoH switch is gone from first-run setup
  too.
- **"Refresh feed on return" is a timeframe, not a switch.** Choose how stale the feed may be
  before coming back to it reloads it: Always, 1, 5, 15 or 30 minutes, or Never. *Always* and
  *Never* are exactly what the old on and off positions did, and an existing preference carries
  over to the matching end rather than resetting.
- **Settings slides in over the screen behind it** instead of pushing it aside. The screen you came
  from stays where it was and is revealed again on the way back.

### Added
- **A visible notice when a network blocks your resolver.** Removing the off switch removed an
  escape hatch: some networks block the well-known DoH endpoints, and refusing to resolve would
  have left the app unable to load anything with no in-app remedy. Lookups now fall back to the
  system resolver in that case, and Settings says so — being quietly downgraded is worse than the
  toggle that was removed. The notice clears itself once an encrypted lookup succeeds again.
- **Open threads as** (Settings → Appearance): threads can open as a **Page**, the ordinary push
  that takes the feed with it, or **Slide over**, laying the thread on top with the feed left in
  place underneath. Page remains the default.

## [62-Hadar] - 2026-08-05

### Added
- **Check for updates,** in Settings → Network & privacy. It asks GitHub for the newest published
  release, compares it with the running build, and links to the release page when there is one.
  Only release metadata is fetched — Orbin does not download or install an APK, so the signed
  build and its checksum stay a deliberate manual step.

### Fixed
- **The "Internal updater" toggle now does something.** It shipped in v34 and has been inert ever
  since: no part of the app read it, and there was no update-checking code to read it. It now
  gates the new **Check for updates** row.

## [61-Achernar] - 2026-08-05

### Added
- **Saved searches are included in backups,** alongside settings, boards and bookmarks.

### Fixed
- **The database would have destroyed your data on the next schema change.** It was configured to
  recreate itself rather than migrate — a leftover from before the first release that survived
  sixty of them. Any future schema change would have silently dropped bookmarks, history,
  downloads, recent searches and saved searches, with no Android backup to recover from. Schema
  changes now migrate properly, and a missing migration fails loudly instead of deleting anything.

### Changed
- **Internal:** first unit tests for the settings module, covering the backup round trip; all
  compiler deprecation warnings cleared.

## [60-Procyon] - 2026-08-05

### Added
- **Backup and restore:** Settings → Storage can export your settings, subscribed and favourite
  boards, and bookmarks to a file you choose, and restore them afterwards. Orbin keeps everything
  encrypted on device and opts out of Android's cloud backup, so a reinstall used to lose all of
  it; this is the deliberate alternative. Importing **adds** boards and bookmarks rather than
  replacing them, so restoring cannot wipe an existing setup. The exported file is plain,
  unencrypted JSON — keep it somewhere you trust.
- **Image cache limit:** choose how much disk the image cache may use — 128, 256, 512 or 1024 MB,
  under Settings → Storage. Applies on the next app start.
- **Advanced network settings:** a custom user agent, connect and read timeouts, and a
  certificate-revocation toggle, under Settings → Advanced. Revocation checking stays off by
  default: it is slow and widely blocked, and when it fails it looks like sites being broken
  rather than a warning.

### Changed
- **Thumbnails appear sooner:** the small preview is painted immediately while the
  full-resolution image loads over it, instead of the cell staying blank for the whole fetch.
- **Settings are filed by what they affect:** *Threads per board* moved to Content, and *Image
  cache limit* to Storage.
- **App icon switching moved off the main thread** and now skips work when the icon has not
  changed, so it no longer costs frames on every launch.

### Fixed
- **Backups silently dropped some settings on import.** The image cache limit and the three
  network settings were written to the backup file but discarded when restoring it.

## [59-Betelgeuse] - 2026-08-04

A maintenance release. No user-facing behaviour changes; the launcher fix from 58-Capella is
included, so this is equally safe as a fresh install.

### Changed
- **Build toolchain:** Android Gradle Plugin 9.3.0 → 9.3.1 and Kotlin 2.4.0 → 2.4.10. Kotlin had
  been held at 2.4.0 because CodeQL's Kotlin extractor did not support the newer release; CodeQL
  now analyses 2.4.10 successfully.
- **CI:** `actions/setup-java` 5 → 5.6.0.

### Documentation
- **Wiki brought current with v58,** after drifting 24 releases: release history extended through
  v58, the settings guide gained the Notifications section and the media settings added since
  v34, and two errors in the developer guide were corrected (`compileSdk` is 37, and release tags
  must be annotated).
- **Release codename scheme documented as practised** — prominent naked-eye stars since v49.

## [58-Capella] - 2026-08-01

### Fixed
- **App would not open from the launcher:** tapping the icon opened App Info instead of the app.
  Switching icons could disable the alias the launcher had pinned, and could leave the package with
  no enabled launcher entry at all. There is now exactly one alias per icon variant, the selected
  one is enabled before the others are disabled, and no variant can go unmanaged.

  Installs already left without a launcher entry cannot be repaired by an update, because Android
  persists per-component enable-state across updates — those need an uninstall and reinstall.
- **Duplicate launcher icon:** the app could appear twice in the launcher after selecting an icon.

## [57-Arcturus] - 2026-08-01

### Added
- **Selectable app icons:** five launcher icon options — Orbital Orb, Nested Rings, Abstract Flow,
  Minimalist Essence and Dual Gradient — chosen from Settings and applied without a restart.

### Fixed
- **Blurry media thumbnails:** thumbnails rendered the provider's ~250px preview even in layouts that
  display it far larger, so the image was stretched well past its native resolution. Still images now
  load their full-resolution source in the FILL and LARGE grid sizes and in the full-width post
  layouts, while the compact and medium sizes keep the smaller preview, which is already sharp at
  those dimensions. Video, audio and animated attachments are unaffected.
- **Silent app icon failures:** icon switching logs when a launcher rejects the change instead of
  discarding the error.

### Changed
- **Netty upgraded to 4.1.139.Final,** resolving 9 CVEs covering ByteBuf leaks, infinite loops, SPDY
  vulnerabilities, CORS bypasses and injection attacks.
- **Single icon-switching path:** removed the duplicate `IconSwitcher`, leaving `AppIconManager` as
  the one implementation, which reapplies the icon from the persisted setting on every launch.

## [56-Vega] - 2026-07-31

### Added
- **Material Design 3 component library:** a shared set of modernized components, with the settings,
  board gallery and subscriptions screens and the app navigation rebuilt on top of it.

### Changed
- **Startup and scrolling performance:** WorkManager initialization moved off the main thread,
  thread caching and image preloading added, and ThreadScreen recomposition reduced by correcting
  `remember` dependencies and memoizing expensive work.
- **Network efficiency:** HTTP disk caching added to the shared OkHttp client.

## [55-Polaris] - 2026-07-29

### Added
- **Media scroll settings:** added optional settings to enable/disable media carousel independently
  for thread view and board view. Thread view is enabled by default; board view is disabled by default.
  Toggle "Media scroll in thread" and "Media scroll in board" in Settings > Media to control behavior.
- **Board view media carousel:** subscribed feed thread preview cards now support horizontal scrolling
  through multiple attachments when media scroll is enabled, with swipe gestures and page counter badge.

### Changed
- **Media carousel UX:** enhanced carousel implementation with consistent page counter styling and
  improved attachment navigation across all views (thread and board feeds).

## [54-Canopus] - 2026-07-29

### Added
- **Video indicators:** replaced "VID" text labels with Material3 PlayArrow icons in the subscribed
  feed and gallery views, making video and audio attachments more visually distinctive.
- **Media carousel:** posts with multiple attachments in thread view now support horizontal scrolling
  with swipe gestures. A page counter badge displays the current position (e.g., "2/5").

## [53-Sirius] - 2026-07-28

## [52-Wolf 359] - 2026-07-25

### Added
- **Relative post times:** the thread viewer now shows each post's age as a compact relative time
  ("just now", "5m", "3h", "2d"), falling back to the absolute date for posts older than a week.

### Changed
- **Post text rendering:** migrated the shared post renderer off the deprecated Compose
  `ClickableText` to the modern `LinkAnnotation` API, so quote links and URLs are exposed to
  accessibility services (announced as links by TalkBack). Catalog and feed cards now use a dedicated
  non-interactive preview renderer, so tapping anywhere on a preview reliably opens the thread.
- **Loading / empty / error states:** the shared placeholders share a single scaffold with clearer
  iconography and an accessible loading label for a more consistent look across screens.
- **Build:** updated the Android Gradle Plugin to 9.3.0.
- **Internal:** migrated all `hiltViewModel` call sites to `androidx.hilt.lifecycle.viewmodel.compose`,
  clearing the framework deprecation warning.

### Fixed
- **Thread collapse persistence:** collapsed posts now stay collapsed across configuration changes
  (e.g. screen rotation) instead of expanding again.

### Security
- **Dependency hardening:** corrected the Commons IO dependency override (it matched the wrong Maven
  group and never applied) so the patched `commons-io` 2.20.0 is enforced across all build
  configurations.

## [50-Fomalhaut] - 2026-07-14

### Added
- **Collapse all / Expand all:** added convenient toolbar buttons to collapse or expand all
  subscribed boards at once, for quickly toggling between full feed and collapsed board headers.
- **Enhanced top bar:** the subscribed feed title bar now displays the app name "Orbin" with a
  colored indicator square showing the currently selected theme's primary color.

## [49-Altair] - 2026-07-14

### Fixed
- **Board collapse:** fixed an issue where collapsed boards had no clickable headers in full-screen mode,
  making it impossible to expand them. Headers now always show when a board is collapsed, regardless of
  full-screen setting.

## [48-Sirius B] - 2026-07-13

### Added
- **Board collapse:** users can now collapse/expand boards in the subscribed feed by clicking the
  board name. A clickable collapse/expand icon (ExpandMore when collapsed, ExpandLess when expanded)
  provides visual feedback. Collapse state is persisted across app navigation using rememberSaveable.

## [47-Proxima Centauri] - 2026-07-13

### Added
- **8kun.top provider:** added support for 8kun.top as a new LynxChan instance, available in provider
  selection during onboarding and board browsing. Marked as NSFW by default.

### Changed
- **Settings UI:** reverted all dropdown menus back to horizontally scrolling filter chips for a more
  tactile selection experience. Includes provider selection, color themes, and all choice-based settings.
- **Color themes:** simplified the palette from 24 entries to 3 core themes (Default, Tomorrow,
  Tomorrow Dark) for a more focused and maintainable design system.
- **Release naming:** continue smallest-known-star codenames for release milestones.

## [46-Epsilon Eridani] - 2026-07-13

### Removed
- **Tranchan provider:** removed the WakabaProvider implementation and all Tranchan-specific code,
  references, and infrastructure. The app now exclusively supports 4chan (Vichan) and BBW Chan
  (LynxChan).

### Changed
- **Documentation:** updated README to reflect current providers and recent feature additions
  (fullscreen video, auto-rotate, post dates, 20+ imageboard color palettes, updated tech stack).
- **Release naming:** continue smallest-known-star codenames for release milestones.

## [38-Ross 128] - 2026-07-12

### Added
- **Post & thread dates:** the catalog shows each thread's creation date, and every post header in
  the thread view shows the date and time it was posted.

### Changed
- **Release:** prepare the v38 release for the Ross 128 milestone.
- **Release naming:** continue smallest-known-star codenames for release milestones.

### Removed
- **Verify file host links:** removed the dormant setting and all remaining code behind the
  file-host link verification feature.

## [37-Wolf 359] - 2026-07-12

### Added
- **Fullscreen video:** a setting to play videos edge-to-edge in an immersive presentation
  (hiding the status bar and app chrome), plus a fullscreen toggle button in the video controls.
- **Auto-rotate video:** a setting to turn the screen to landscape automatically when a wide video
  starts playing, for fullscreen viewing.

### Changed
- **Dependencies:** updated the toolchain and libraries in one coordinated bump — Kotlin 2.4.0,
  Compose BOM 2026.06, compileSdk 37, OkHttp 5, Coil 3.5, Coroutines 1.11, and the AndroidX,
  testing, and GitHub Actions groups.
- **Release:** prepare the v37 release for the Wolf 359 milestone.
- **Release naming:** continue smallest-known-star codenames for release milestones.

### Removed
- **File-host link checker:** removed the gofile.io/fast-file.ru/mega.nz link alive/dead
  verification and its setting.

## [36-TRAPPIST-1] - 2026-07-11

### Added
- **8chan.moe:** added 8chan.moe as a selectable LynxChan provider. The network layer now clears
  its POWBlock proof-of-work gate and terms-of-service redirect transparently, so browsing works
  the same as any other site.
- **8chan themes:** ported 8chan's palette skins (Yotsuba, Tomorrow, Miku, Lain, Penumbra,
  Windows 95, and more) as selectable app color themes.

### Changed
- **Settings pickers:** appearance and content options (color theme, app icon, theme mode,
  thumbnail size, feed limits, and the active site) are now compact drop-downs instead of
  horizontally scrolling chip tiles, keeping the long theme list usable.
- **Release:** prepare the v36 release for the TRAPPIST-1 milestone.
- **Release naming:** continue smallest-known-star codenames for release milestones.

### Known limitations
- **7chan.org:** not added. 7chan runs KusabaX, which exposes no JSON API, and the site sits
  behind a Cloudflare JS challenge that the app's HTTP client cannot pass, so it cannot currently
  be supported as a functional provider.

## [35-Proxima Centauri] - 2026-07-10

### Added
- **Board labels:** the subscribed feed and search results now show the board name (e.g. `/g/`)
  next to the title of each post, so posts keep their board context even in full-screen mode
  where board headers are hidden.

### Changed
- **Release:** prepare the v35 release for the Proxima Centauri milestone.
- **Release naming:** continue smallest-known-star codenames for release milestones.

## [34-Dippin] - 2026-07-09

### Added
- **Settings:** add an Internal updater toggle so update checks can be managed from app settings.

### Changed
- **Feed search:** move subscribed-thread search into the top of the subscribed feed and scope it
  to subscribed boards only.
- **Navigation:** remove Search as a standalone bottom-navigation tab now that subscribed search
  lives in the feed.
- **Release:** prepare the v34 release for the Dippin milestone.

## [33-CM Draconis A] - 2026-07-09

### Changed
- **Gallery:** the board picker now offers only subscribed boards (honouring the NSFW-board
  visibility setting), matching the feed instead of listing every board on the provider.
- **Bookmarks:** the Bookmarks bottom-navigation tab is removed; bookmarks now live in a
  Bookmarks tab inside the Gallery view, keeping the watch toggle, unread badges, and remove
  actions.
- **Release:** prepare the v33 release for the CM Draconis A milestone.
- **Release naming:** continue smallest-known-star codenames for release milestones.

## [32-EQ Pegasi A] - 2026-07-09

### Fixed
- **Full-screen feed:** drop the pinned board headers from the feed while the full-screen
  option is on — nothing stays fixed at the top and boards are no longer listed between
  threads, so the feed is a total full-screen view.

### Changed
- **Release:** prepare the v32 release for the EQ Pegasi A milestone.
- **Release naming:** continue smallest-known-star codenames for release milestones.

## [31-Fomalhaut C] - 2026-07-09

### Fixed
- **Full-screen feed:** the option now actually goes full screen — the status and navigation
  bars hide together with the feed chrome while scrolling, and the duplicated window-inset
  padding that left white strips at the top and bottom of the feed view is removed.

### Changed
- **Release:** prepare the v31 release for the Fomalhaut C milestone.
- **Release naming:** continue smallest-known-star codenames for release milestones.

## [30-Janus] - 2026-07-09

### Added
- **Feed chrome:** add iOS-style tap-to-top behavior from the top feed, board, and thread bars.
- **Settings:** add a Full-screen feed option that lets the subscribed feed hide top and bottom
  bars while scrolling for more reading space.
- **Tablet feed:** add an initial tablet mock-up with a floating dock, combined subscribed-feed
  controls, auto-hiding chrome, and old-Reddit-style thumbnail/text rows.

### Fixed
- **Media CDN usage:** cache video media through Media3 and avoid no-cache request headers for
  static media so repeated viewing does not churn CDN requests.

### Changed
- **Release:** prepare the v30 release for the Janus milestone.
- **Release naming:** smallest-known-star names replace bear-family codenames for release
  milestones.

## [25.2.1] - 2026-07-05

### Fixed
- **Thread links:** exporting thread links now saves to the configured saved media folder,
  falling back to `Downloads/Orbin` when the default save location is active.

### Changed
- **Release:** prepare the v25.2.1 release for the Cleopatra milestone.
- **Release naming:** continue famous-seductress codenames for release milestones.

## [25.2] - 2026-07-05

### Changed
- **Release:** prepare the v25.2 release for the Casey Jones milestone.
- **Release naming:** continue Grateful Dead codenames for release milestones.

## [25.1] - 2026-07-05

### Changed
- **Release:** prepare the v25.1 release for the Box of Rain milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [25.0] - 2026-07-05

### Changed
- **Release:** prepare the v25.0 release for the Franklin's Tower milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [24.4] - 2026-07-05

### Changed
- **Release:** prepare the v24.4 release for the Sugar Magnolia milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [24.3] - 2026-07-05

### Changed
- **Release:** prepare the v24.3 release for the Truckin' milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [24.2] - 2026-07-05

### Changed
- **Release:** prepare the v24.2 release for the Ripple milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [24.1.1] - 2026-07-04

### Changed
- **Release:** prepare the v24.1.1 release for the Arcadia milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [24.1] - 2026-07-04

### Changed
- **Release:** prepare the v24.1 release for the Arcadia milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [24.0.4] - 2026-07-04

### Changed
- **Release:** prepare the v24.0.4 release for the Elysium milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [24.0.3] - 2026-07-04

### Changed
- **Release:** prepare the v24.0.3 release for the Elysium milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [24.0.2] - 2026-07-04

### Changed
- **Release:** prepare the v24.0.2 release for the Elysium milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [24.0.1] - 2026-07-04

### Changed
- **Release:** prepare the v24.0.1 release for the Elysium milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [24.0] - 2026-07-04

### Changed
- **Release:** prepare the v24.0 release for the Elysium milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

### Security
- **Encryption at rest:** the local database (history, bookmarks, downloads, recent searches) is
  now encrypted with SQLCipher, and app settings are stored in an encrypted DataStore. Both are
  protected by a hardware-backed Android Keystore key that never leaves the TEE/StrongBox, so a
  copy of the app's data directory yields only ciphertext.

### Changed
- **One-time data reset:** because encryption changes the on-disk format, existing history,
  bookmarks, downloads, and settings — **including favorites and subscriptions** — are reset once
  when updating to this version.

## [23.9] - 2026-07-04

### Changed
- **Release:** prepare the v23.9 release for the Thule milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [23.8] - 2026-07-04

### Fixed
- **App lock:** prevent biometric unlock from hanging by cancelling stale prompts on app
  background/destruction, ignoring stale callbacks, and timing out stuck unlock attempts.
- **Permissions:** wait until Orbin is ready and unlocked before requesting notification
  permission so the Android permission dialog does not race the biometric prompt.
- **Release:** prepare the v23.8 release for the Delilah milestone.
- **Release naming:** famous-seductress codenames replace mythical-city codenames for
  release milestones.

## [23.7] - 2026-07-04

### Changed
- **Release:** prepare the v23.7 release for the Hyperborea milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [23.6] - 2026-07-04

### Changed
- **Release:** prepare the v23.6 release for the Lyonesse milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [23.5] - 2026-07-04

### Changed
- **Release:** prepare the v23.5 release for the Camelot milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [23.4] - 2026-07-03

### Changed
- **Release:** prepare the v23.4 release for the Avalon milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [23.3] - 2026-07-03

### Changed
- **Release:** prepare the v23.3 release for the Shangri-La milestone.
- **Release naming:** continue mythical-city codenames for release milestones.

## [23.1] - 2026-07-02

### Fixed
- **4chan loading:** accept numeric media IDs from live catalog/thread responses so
  boards, feeds, and threads load when the API sends `tim` as a number.
- **Release:** prepare the v23.1 release for the El Dorado milestone.

## [23.0] - 2026-07-01

### Security
- **App lock:** re-arm biometric/device-credential lock after backgrounding, keep locked
  content gated until persisted settings load, and provide recovery when Android auth is unavailable.
- **Comment parser:** reject unsafe numeric HTML entity code points and decode astral Unicode
  characters without truncation.
- **HTTPS policy:** remove the unused mutable HTTPS-only setter so the always-on transport
  boundary is reflected in the settings API.

### Changed
- **Release:** prepare the v23.0 release for the Atlantis milestone.
- **Release naming:** mythical-city codenames replace rare-fish codenames for release milestones.

## [22.0] - 2026-06-30

### Changed
- **Release:** prepare the v22.0 release for the Largetooth Sawfish milestone.
- **Security:** resolve Dependabot transitive dependency alerts by applying patched
  Gradle plugin-classpath and project dependency versions.

## [21.0] - 2026-06-30

### Changed
- **Release:** prepare the v21.0 release for the Sakhalin Sturgeon milestone.
- **CodeQL:** use a checked-in manual CodeQL workflow that runs a clean Android debug build
  for Java/Kotlin analysis instead of relying on GitHub's autobuild.

## [20.0] - 2026-06-30

### Changed
- **Release:** prepare the v20.0 release for the Alabama Sturgeon milestone.
- **Release naming:** continue rare fish codenames for release milestones.

## [19.0] - 2026-06-30

### Changed
- **Release:** prepare the v19.0 release for the Mandarinfish milestone.
- **Release naming:** continue rare fish codenames for release milestones.

## [18.0] - 2026-06-30

### Changed
- **Release:** prepare the v18.0 release for the Leafy Seadragon milestone.
- **Release naming:** continue rare fish codenames for release milestones.

## [17.0] - 2026-06-30

### Changed
- **Release:** prepare the v17.0 release for the Gulper Eel milestone.
- **Release naming:** continue rare fish codenames for release milestones.

## [16.0] - 2026-06-30

### Changed
- **Release:** prepare the v16.0 release for the Barreleye milestone.
- **Release naming:** continue rare fish codenames for release milestones.

## [15.0] - 2026-06-30

### Changed
- **Release:** prepare the v15.0 release for the Devil's Hole Pupfish milestone.
- **Release naming:** continue rare fish codenames for release milestones.

## [14.0] - 2026-06-30

### Changed
- **Release:** prepare the v14.0 release for the Red Handfish milestone.
- **Release naming:** continue rare fish codenames for release milestones.

## [13.0] - 2026-06-29

### Changed
- **Release:** prepare the v13.0 release for the Oarfish milestone.
- **Release naming:** continue rare fish codenames for release milestones.

## [12.0] - 2026-06-29

### Changed
- **Release:** prepare the v12.0 release for the Coelacanth milestone.
- **Release naming:** rare fish names replace dessert and gelato-flavor codenames for new
  release milestones.

## [11.0] - 2026-06-28

### Added
- **Release:** prepare the v11.0 release for the Coconut milestone.
- **Media:** improve video playback reliability and add visible preload/download progress feedback.

## [10.0] - 2026-06-28

### Added
- **Release:** prepare the v10.0 release for the Tiramisu milestone.

## [9.0] - 2026-06-28

### Added
- **Release:** prepare the v9.0 release for the Choco milestone.

## [8.0] - 2026-06-28

### Added
- **Settings:** add a configurable subscribed-feed thread limit with 6, 12, 18, and all-thread
  options.
- **Storage:** add a saved-media folder picker and route custom-folder downloads through the
  selected Android folder.
- **Networking:** add DNS-over-HTTPS provider selection for Cloudflare, OpenDNS, and NextDNS.
- **Docs:** add an app screenshot to the README.

## [7.0] - 2026-06-28

### Security
- **Downloads:** require HTTPS media downloads, keep sanitized file names inside
  `Downloads/Orbin`, and remove cleartext OkHttp connection support.
- **Privacy:** make recent search history opt-in, keep HTTPS-only enforced in setup and
  settings, and move local release signing material outside the repository tree.
- **App lock:** fail closed when biometric/device authentication is unavailable and enable
  secure-window protection while the app is locked.

### Added
- **Subscribed feed:** add a continuous subscribed-board feed that loads followed boards with
  bounded request concurrency.
- **Search:** add subscribed-board selection and content-type filters for posts, images, videos,
  audio, and URLs.
- **Maintenance:** add Dependabot coverage for Gradle dependencies and GitHub Actions.

### Changed
- **Setup:** expose the search-history privacy preference during onboarding and keep HTTPS-only
  presented as an always-on privacy boundary.

## [6.0] - 2026-06-28

### Security
- **Downloads:** sanitise the remote-supplied file name (basename only, no separators,
  traversal or control characters) and only enqueue `http(s)` URLs, closing a path-traversal
  vector in the public Downloads folder.
- **Backups:** disabled `allowBackup` and added data-extraction rules so local history,
  bookmarks, subscriptions and downloads are excluded from cloud backup and device transfer.
- **Comment parser:** cap tag-nesting depth so a maliciously nested post can no longer
  overflow the stack and crash the app.
- **Networking:** enforce the "HTTPS only" preference per-request (live) via an interceptor,
  so toggling it takes effect without an app restart.

### Added
- **Onboarding:** a first-run setup wizard (`:feature:onboarding`) that walks through
  subscribing to boards and the appearance / media / privacy preferences, then records a
  persisted flag so it only shows once.
- **Build system:** multi-module Gradle setup with a version catalog and `build-logic`
  convention plugins (application/library/feature/compose/hilt/room/jvm-library).
- **`:core:model`:** immutable domain entities (Board, Thread, Post, CatalogThread,
  MediaAttachment, Bookmark, History, Search) and a structured `PostComment` tree for rendering
  greentext, spoilers, quote links, and backlinks without exposing HTML to the UI.
- **`:provider:api`:** the `ImageBoardProvider` SPI, capabilities/metadata, a typed
  `ProviderException` hierarchy, and a `ProviderRegistry`.
- **`:core:common`:** `OrbinResult` with typed `DataError`, injectable coroutine dispatchers, and
  the `NetworkMonitor` contract.
- **`:domain`:** repository contracts and use cases, including `BuildReplyGraphUseCase`
  (quote links -> backlinks).
- **`:network`:** secure-by-default OkHttp client (HTTPS-only, optional DNS-over-HTTPS,
  configurable user-agent), and a connectivity-based `NetworkMonitor` implementation.
- **`:provider:vichan`:** reference provider for vichan/4chan-compatible JSON APIs with a
  data-driven site configuration, an HTML comment parser, a DTO->domain mapper, and Hilt
  multibinding registration.
- **Persistence:** Room database (bookmarks, history, recent searches, downloads)
  with exported schemas; offline-friendly repositories.
- **Features:** bookmarks (unread badges, watch toggle), reading history, board
  search with recent queries, all reachable from a Material 3 bottom navigation bar.
- **Media:** Media3/ExoPlayer video playback and a pinch-zoom swipe gallery opened
  from thread media.
- **Downloads:** native download manager over the platform DownloadManager
  (notifications, resume, retry) with an in-app history screen.
- **Notifications:** watched-thread background updates via a WorkManager worker and
  a swappable `ThreadNotifier` abstraction.
- **Testing:** ViewModel unit tests with fakes/Turbine and Roborazzi screenshot tests
  for the design system; a screenshots CI workflow.
- **Docs:** README, contributing guide, architecture overview, and the "add a provider" guide.
- **CI:** GitHub Actions workflows for build/test/lint and tag-driven signed releases.

## [5.0] - 2026-06-27

### Changed
- **Boards:** replaced the board-setup slide-in panel with a full-screen board gallery of
  large, tappable tiles (the Tune action is now a grid icon). Favorites stay on the home
  list and subscriptions are managed under Settings, so the old setup panel was redundant.

## [4.0] - 2026-06-27

### Changed
- **Settings:** board subscriptions are now managed from a dedicated **Subscriptions**
  screen under Settings, rather than the board-setup overlay.

### Fixed
- **Gallery:** media can be swiped between items again — a zoomable image no longer
  consumes single-finger swipes unless it is zoomed in, so the pager scrolls as intended.

[Unreleased]: https://github.com/Defuuls/Orbin/compare/v244-Aventurine...HEAD
[244-Aventurine]: https://github.com/Defuuls/Orbin/compare/v243-Autunite...v244-Aventurine
[243-Autunite]: https://github.com/Defuuls/Orbin/compare/v242-Aurichalcite...v243-Autunite
[242-Aurichalcite]: https://github.com/Defuuls/Orbin/compare/v241-Augite...v242-Aurichalcite
[241-Augite]: https://github.com/Defuuls/Orbin/compare/v240-Atacamite...v241-Augite
[240-Atacamite]: https://github.com/Defuuls/Orbin/compare/v239-Astrophyllite...v240-Atacamite
[239-Astrophyllite]: https://github.com/Defuuls/Orbin/compare/v238-Arsenopyrite...v239-Astrophyllite
[238-Arsenopyrite]: https://github.com/Defuuls/Orbin/compare/v237-Argentite...v238-Arsenopyrite
[237-Argentite]: https://github.com/Defuuls/Orbin/compare/v236-Arfvedsonite...v237-Argentite
[236-Arfvedsonite]: https://github.com/Defuuls/Orbin/compare/v235-Aragonite...v236-Arfvedsonite
[235-Aragonite]: https://github.com/Defuuls/Orbin/compare/v234-Aquamarine...v235-Aragonite
[234-Aquamarine]: https://github.com/Defuuls/Orbin/compare/v233-Apophyllite...v234-Aquamarine
[233-Apophyllite]: https://github.com/Defuuls/Orbin/compare/v232-Apatite...v233-Apophyllite
[232-Apatite]: https://github.com/Defuuls/Orbin/compare/v231-Anthophyllite...v232-Apatite
[231-Anthophyllite]: https://github.com/Defuuls/Orbin/compare/v230-Anorthite...v231-Anthophyllite
[230-Anorthite]: https://github.com/Defuuls/Orbin/compare/v229-Ankerite...v230-Anorthite
[229-Ankerite]: https://github.com/Defuuls/Orbin/compare/v228-Anhydrite...v229-Ankerite
[228-Anhydrite]: https://github.com/Defuuls/Orbin/compare/v227-Anglesite...v228-Anhydrite
[227-Anglesite]: https://github.com/Defuuls/Orbin/compare/v226-Andradite...v227-Anglesite
[226-Andradite]: https://github.com/Defuuls/Orbin/compare/v225-Andesine...v226-Andradite
[225-Andesine]: https://github.com/Defuuls/Orbin/compare/v224-Andalusite...v225-Andesine
[224-Andalusite]: https://github.com/Defuuls/Orbin/compare/v223-Anatase...v224-Andalusite
[223-Anatase]: https://github.com/Defuuls/Orbin/compare/v222-Analcime...v223-Anatase
[222-Analcime]: https://github.com/Defuuls/Orbin/compare/v221-Ammolite...v222-Analcime
[221-Ammolite]: https://github.com/Defuuls/Orbin/compare/v220-Ametrine...v221-Ammolite
[220-Ametrine]: https://github.com/Defuuls/Orbin/compare/v219-Amethyst...v220-Ametrine
[219-Amethyst]: https://github.com/Defuuls/Orbin/compare/v218-Amblygonite...v219-Amethyst
[218-Amblygonite]: https://github.com/Defuuls/Orbin/compare/v217-Amber...v218-Amblygonite
[217-Amber]: https://github.com/Defuuls/Orbin/compare/v216-Amazonite...v217-Amber
[216-Amazonite]: https://github.com/Defuuls/Orbin/compare/v215-Almandine...v216-Amazonite
[215-Almandine]: https://github.com/Defuuls/Orbin/compare/v214-Allanite...v215-Almandine
[214-Allanite]: https://github.com/Defuuls/Orbin/compare/v213-Alexandrite...v214-Allanite
[213-Alexandrite]: https://github.com/Defuuls/Orbin/compare/v212-Albite...v213-Alexandrite
[212-Albite]: https://github.com/Defuuls/Orbin/compare/v211-Alabaster...v212-Albite
[211-Alabaster]: https://github.com/Defuuls/Orbin/compare/v210-Agate...v211-Alabaster
[210-Agate]: https://github.com/Defuuls/Orbin/compare/v209-Aegirine...v210-Agate
[209-Aegirine]: https://github.com/Defuuls/Orbin/compare/v208-Adamite...v209-Aegirine
[208-Adamite]: https://github.com/Defuuls/Orbin/compare/v207-Actinolite...v208-Adamite
[207-Actinolite]: https://github.com/Defuuls/Orbin/compare/v206-Sea-Beet...v207-Actinolite
[206-Sea-Beet]: https://github.com/Defuuls/Orbin/compare/v205-Nopales...v206-Sea-Beet
[205-Nopales]: https://github.com/Defuuls/Orbin/compare/v204-Moringa...v205-Nopales
[204-Moringa]: https://github.com/Defuuls/Orbin/compare/v203-Chaya...v204-Moringa
[203-Chaya]: https://github.com/Defuuls/Orbin/compare/v202-Arracacha...v203-Chaya
[202-Arracacha]: https://github.com/Defuuls/Orbin/compare/v201-Huauzontle...v202-Arracacha
[201-Huauzontle]: https://github.com/Defuuls/Orbin/compare/v200-Shungiku...v201-Huauzontle
[200-Shungiku]: https://github.com/Defuuls/Orbin/compare/v199-Komatsuna...v200-Shungiku
[199-Komatsuna]: https://github.com/Defuuls/Orbin/compare/v198-Celtuce...v199-Komatsuna
[198-Celtuce]: https://github.com/Defuuls/Orbin/compare/v197-Okahijiki...v198-Celtuce
[197-Okahijiki]: https://github.com/Defuuls/Orbin/compare/v196-Kai-Lan...v197-Okahijiki
[196-Kai-Lan]: https://github.com/Defuuls/Orbin/compare/v195-Bitter-Melon...v196-Kai-Lan
[195-Bitter-Melon]: https://github.com/Defuuls/Orbin/compare/v194-Malanga...v195-Bitter-Melon
[194-Malanga]: https://github.com/Defuuls/Orbin/compare/v193-Purslane...v194-Malanga
[193-Purslane]: https://github.com/Defuuls/Orbin/compare/v192-Sea-Kale...v193-Purslane
[192-Sea-Kale]: https://github.com/Defuuls/Orbin/compare/v191-Agretti...v192-Sea-Kale
[191-Agretti]: https://github.com/Defuuls/Orbin/compare/v190-Puntarelle...v191-Agretti
[190-Puntarelle]: https://github.com/Defuuls/Orbin/compare/v189-Tatsoi...v190-Puntarelle
[189-Tatsoi]: https://github.com/Defuuls/Orbin/compare/v188-Mizuna...v189-Tatsoi
[188-Mizuna]: https://github.com/Defuuls/Orbin/compare/v187-Daikon...v188-Mizuna
[187-Daikon]: https://github.com/Defuuls/Orbin/compare/v186-Burdock...v187-Daikon
[186-Burdock]: https://github.com/Defuuls/Orbin/compare/v185-Lotus-Root...v186-Burdock
[185-Lotus-Root]: https://github.com/Defuuls/Orbin/compare/v184-Taro...v185-Lotus-Root
[184-Taro]: https://github.com/Defuuls/Orbin/compare/v183-Chayote...v184-Taro
[183-Chayote]: https://github.com/Defuuls/Orbin/compare/v182-Crosne...v183-Chayote
[182-Crosne]: https://github.com/Defuuls/Orbin/compare/v181-Skirret...v182-Crosne
[181-Skirret]: https://github.com/Defuuls/Orbin/compare/v180-Samphire...v181-Skirret
[180-Samphire]: https://github.com/Defuuls/Orbin/compare/v179-Cardoon...v180-Samphire
[179-Cardoon]: https://github.com/Defuuls/Orbin/compare/v178-Ulluco...v179-Cardoon
[178-Ulluco]: https://github.com/Defuuls/Orbin/compare/v177-Yacon...v178-Ulluco
[177-Yacon]: https://github.com/Defuuls/Orbin/compare/v176-Mashua...v177-Yacon
[176-Mashua]: https://github.com/Defuuls/Orbin/compare/v175-Oca...v176-Mashua
[175-Oca]: https://github.com/Defuuls/Orbin/compare/v174-Jicama...v175-Oca
[174-Jicama]: https://github.com/Defuuls/Orbin/compare/v173-Sunchoke...v174-Jicama
[173-Sunchoke]: https://github.com/Defuuls/Orbin/compare/v172-Fiddlehead...v173-Sunchoke
[172-Fiddlehead]: https://github.com/Defuuls/Orbin/compare/v171-Celeriac...v172-Fiddlehead
[171-Celeriac]: https://github.com/Defuuls/Orbin/compare/v170-Salsify...v171-Celeriac
[170-Salsify]: https://github.com/Defuuls/Orbin/compare/v169-Kohlrabi...v170-Salsify
[169-Kohlrabi]: https://github.com/Defuuls/Orbin/compare/v168-Romanesco...v169-Kohlrabi
[168-Romanesco]: https://github.com/Defuuls/Orbin/compare/v167-Guava...v168-Romanesco
[167-Guava]: https://github.com/Defuuls/Orbin/compare/v166-Dragon-Fruit...v167-Guava
[166-Dragon-Fruit]: https://github.com/Defuuls/Orbin/compare/v165-Currant...v166-Dragon-Fruit
[165-Currant]: https://github.com/Defuuls/Orbin/compare/v164-Cranberry...v165-Currant
[164-Cranberry]: https://github.com/Defuuls/Orbin/compare/v163-Jabuticaba...v164-Cranberry
[163-Jabuticaba]: https://github.com/Defuuls/Orbin/compare/v162-Cantaloupe...v163-Jabuticaba
[162-Cantaloupe]: https://github.com/Defuuls/Orbin/compare/v161-Blueberry...v162-Cantaloupe
[161-Blueberry]: https://github.com/Defuuls/Orbin/compare/v160-Blackberry...v161-Blueberry
[160-Blackberry]: https://github.com/Defuuls/Orbin/compare/v159-Apricot...v160-Blackberry
[159-Apricot]: https://github.com/Defuuls/Orbin/compare/v158-Yuzu...v159-Apricot
[158-Yuzu]: https://github.com/Defuuls/Orbin/compare/v157-Xigua...v158-Yuzu
[157-Xigua]: https://github.com/Defuuls/Orbin/compare/v156-Watermelon...v157-Xigua
[156-Watermelon]: https://github.com/Defuuls/Orbin/compare/v155-Ugli...v156-Watermelon
[155-Ugli]: https://github.com/Defuuls/Orbin/compare/v154-Tangerine...v155-Ugli
[154-Tangerine]: https://github.com/Defuuls/Orbin/compare/v153-Strawberry...v154-Tangerine
[153-Strawberry]: https://github.com/Defuuls/Orbin/compare/v152-Raspberry...v153-Strawberry
[152-Raspberry]: https://github.com/Defuuls/Orbin/compare/v151-Quince...v152-Raspberry
[151-Quince]: https://github.com/Defuuls/Orbin/compare/v150-Papaya...v151-Quince
[150-Papaya]: https://github.com/Defuuls/Orbin/compare/v149-Orange...v150-Papaya
[149-Orange]: https://github.com/Defuuls/Orbin/compare/v148-Nectarine...v149-Orange
[148-Nectarine]: https://github.com/Defuuls/Orbin/compare/v147-Mango...v148-Nectarine
[147-Mango]: https://github.com/Defuuls/Orbin/compare/v146-Lemon...v147-Mango
[146-Lemon]: https://github.com/Defuuls/Orbin/compare/v145-Kiwi...v146-Lemon
[145-Kiwi]: https://github.com/Defuuls/Orbin/compare/v144-Jackfruit...v145-Kiwi
[144-Jackfruit]: https://github.com/Defuuls/Orbin/compare/v143-Honeydew...v144-Jackfruit
[143-Honeydew]: https://github.com/Defuuls/Orbin/compare/v142-Grape...v143-Honeydew
[142-Grape]: https://github.com/Defuuls/Orbin/compare/v141-Fig...v142-Grape
[141-Fig]: https://github.com/Defuuls/Orbin/compare/v140-Elderberry...v141-Fig
[140-Elderberry]: https://github.com/Defuuls/Orbin/compare/v139-Date...v140-Elderberry
[139-Date]: https://github.com/Defuuls/Orbin/compare/v138-Cherry...v139-Date
[138-Cherry]: https://github.com/Defuuls/Orbin/compare/v137-Banana...v138-Cherry
[137-Banana]: https://github.com/Defuuls/Orbin/compare/v136-Apple...v137-Banana
[136-Apple]: https://github.com/Defuuls/Orbin/compare/v135-Rhinovirus...v136-Apple
[135-Rhinovirus]: https://github.com/Defuuls/Orbin/compare/v134-Rotavirus...v135-Rhinovirus
[134-Rotavirus]: https://github.com/Defuuls/Orbin/compare/v133-Norovirus...v134-Rotavirus
[133-Norovirus]: https://github.com/Defuuls/Orbin/compare/v132-Influenza...v133-Norovirus
[132-Influenza]: https://github.com/Defuuls/Orbin/compare/v131-Varicella...v132-Influenza
[131-Varicella]: https://github.com/Defuuls/Orbin/compare/v130-Pertussis...v131-Varicella
[130-Pertussis]: https://github.com/Defuuls/Orbin/compare/v129-Measles...v130-Pertussis
[129-Measles]: https://github.com/Defuuls/Orbin/compare/v128-Rei...v129-Measles
[128-Rei]: https://github.com/Defuuls/Orbin/compare/v127-Noa...v128-Rei
[127-Noa]: https://github.com/Defuuls/Orbin/compare/v126-Hinata...v127-Noa
[126-Hinata]: https://github.com/Defuuls/Orbin/compare/v125-Nami...v126-Hinata
[125-Nami]: https://github.com/Defuuls/Orbin/compare/v124-Airi...v125-Nami
[124-Airi]: https://github.com/Defuuls/Orbin/compare/v123-Emiri...v124-Airi
[123-Emiri]: https://github.com/Defuuls/Orbin/compare/v122-Haruka...v123-Emiri
[122-Haruka]: https://github.com/Defuuls/Orbin/compare/v121-Yuki...v122-Haruka
[121-Yuki]: https://github.com/Defuuls/Orbin/compare/v120-Sora...v121-Yuki
[120-Sora]: https://github.com/Defuuls/Orbin/compare/v119-Aiko...v120-Sora
[119-Aiko]: https://github.com/Defuuls/Orbin/compare/v118-Hotaru...v119-Aiko
[118-Hotaru]: https://github.com/Defuuls/Orbin/compare/v117-Nao...v118-Hotaru
[117-Nao]: https://github.com/Defuuls/Orbin/compare/v116-Miku...v117-Nao
[116-Miku]: https://github.com/Defuuls/Orbin/compare/v115-Misaki...v116-Miku
[115-Misaki]: https://github.com/Defuuls/Orbin/compare/v114-Yui...v115-Misaki
[114-Yui]: https://github.com/Defuuls/Orbin/compare/v113-Nagisa...v114-Yui
[113-Nagisa]: https://github.com/Defuuls/Orbin/compare/v112-Kaede...v113-Nagisa
[112-Kaede]: https://github.com/Defuuls/Orbin/compare/v111-Riko...v112-Kaede
[111-Riko]: https://github.com/Defuuls/Orbin/compare/v110-Nanami...v111-Riko
[110-Nanami]: https://github.com/Defuuls/Orbin/compare/v109-Koharu...v110-Nanami
[109-Koharu]: https://github.com/Defuuls/Orbin/compare/v108-Ichika...v109-Koharu
[108-Ichika]: https://github.com/Defuuls/Orbin/compare/v107-Tsumugi...v108-Ichika
[107-Tsumugi]: https://github.com/Defuuls/Orbin/compare/v106-Yuna...v107-Tsumugi
[106-Yuna]: https://github.com/Defuuls/Orbin/compare/v105-Himari...v106-Yuna
[105-Himari]: https://github.com/Defuuls/Orbin/compare/v104-Akari...v105-Himari
[104-Akari]: https://github.com/Defuuls/Orbin/compare/v103-Hina...v104-Akari
[103-Hina]: https://github.com/Defuuls/Orbin/compare/v102-Mei...v103-Hina
[102-Mei]: https://github.com/Defuuls/Orbin/compare/v101-Hana...v102-Mei
[101-Hana]: https://github.com/Defuuls/Orbin/compare/v100-Sakura...v101-Hana
[100-Sakura]: https://github.com/Defuuls/Orbin/compare/v99-Rotini...v100-Sakura
[99-Rotini]: https://github.com/Defuuls/Orbin/compare/v98-Ziti...v99-Rotini
[98-Ziti]: https://github.com/Defuuls/Orbin/compare/v97-Penne...v98-Ziti
[97-Penne]: https://github.com/Defuuls/Orbin/compare/v96-Linguine...v97-Penne
[96-Linguine]: https://github.com/Defuuls/Orbin/compare/v95-Farfalle...v96-Linguine
[95-Farfalle]: https://github.com/Defuuls/Orbin/compare/v94-Fusilli...v95-Farfalle
[94-Fusilli]: https://github.com/Defuuls/Orbin/compare/v93-Orecchiette...v94-Fusilli
[93-Orecchiette]: https://github.com/Defuuls/Orbin/compare/v92-Rigatoni...v93-Orecchiette
[92-Rigatoni]: https://github.com/Defuuls/Orbin/compare/v91-Bucatini...v92-Rigatoni
[91-Bucatini]: https://github.com/Defuuls/Orbin/compare/v90-Vega...v91-Bucatini
[90-Vega]: https://github.com/Defuuls/Orbin/compare/v89-Albireo...v90-Vega
[86-Alula]: https://github.com/Defuuls/Orbin/compare/v85-Tania...v86-Alula
[85-Tania]: https://github.com/Defuuls/Orbin/compare/v84-Talitha...v85-Tania
[84-Talitha]: https://github.com/Defuuls/Orbin/compare/v83-Megrez...v84-Talitha
[83-Megrez]: https://github.com/Defuuls/Orbin/compare/v82-Alioth-p2...v83-Megrez
[82-Alioth-p2]: https://github.com/Defuuls/Orbin/compare/v82-Alioth-p1...v82-Alioth-p2
[82-Alioth-p1]: https://github.com/Defuuls/Orbin/compare/v82-Alioth...v82-Alioth-p1
[82-Alioth]: https://github.com/Defuuls/Orbin/compare/v81-Phecda...v82-Alioth
[81-Phecda]: https://github.com/Defuuls/Orbin/compare/v80-Merak...v81-Phecda
[80-Merak]: https://github.com/Defuuls/Orbin/compare/v79-Mizar...v80-Merak
[79-Mizar]: https://github.com/Defuuls/Orbin/compare/v78-Alioth...v79-Mizar
[78-Alioth]: https://github.com/Defuuls/Orbin/compare/v77-Dubhe...v78-Alioth
[77-Dubhe]: https://github.com/Defuuls/Orbin/compare/v76-Mirfak...v77-Dubhe
[76-Mirfak]: https://github.com/Defuuls/Orbin/compare/v75-Alkaid...v76-Mirfak
[75-Alkaid]: https://github.com/Defuuls/Orbin/compare/v74-Avior...v75-Alkaid
[74-Avior]: https://github.com/Defuuls/Orbin/compare/v73-Peacock...v74-Avior
[73-Peacock]: https://github.com/Defuuls/Orbin/compare/v72-Alnair...v73-Peacock
[72-Alnair]: https://github.com/Defuuls/Orbin/compare/v71-Elnath...v72-Alnair
[71-Elnath]: https://github.com/Defuuls/Orbin/compare/v70-Bellatrix...v71-Elnath
[70-Bellatrix]: https://github.com/Defuuls/Orbin/compare/v69-Regulus...v70-Bellatrix
[69-Regulus]: https://github.com/Defuuls/Orbin/compare/v68-Deneb...v69-Regulus
[68-Deneb]: https://github.com/Defuuls/Orbin/compare/v67-Pollux...v68-Deneb
[67-Pollux]: https://github.com/Defuuls/Orbin/compare/v66-Spica...v67-Pollux
[66-Spica]: https://github.com/Defuuls/Orbin/compare/v65-Antares...v66-Spica
[65-Antares]: https://github.com/Defuuls/Orbin/compare/v64-Aldebaran...v65-Antares
[64-Aldebaran]: https://github.com/Defuuls/Orbin/compare/v63-Acrux...v64-Aldebaran
[63-Acrux]: https://github.com/Defuuls/Orbin/compare/v62-Hadar...v63-Acrux
[62-Hadar]: https://github.com/Defuuls/Orbin/compare/v61-Achernar...v62-Hadar
[61-Achernar]: https://github.com/Defuuls/Orbin/compare/v60-Procyon...v61-Achernar
[60-Procyon]: https://github.com/Defuuls/Orbin/compare/v59-Betelgeuse...v60-Procyon
[59-Betelgeuse]: https://github.com/Defuuls/Orbin/compare/v58-Capella...v59-Betelgeuse
[58-Capella]: https://github.com/Defuuls/Orbin/compare/v57-Arcturus...v58-Capella
[57-Arcturus]: https://github.com/Defuuls/Orbin/compare/v56-Vega...v57-Arcturus
[56-Vega]: https://github.com/Defuuls/Orbin/compare/v55-Polaris...v56-Vega
[55-Polaris]: https://github.com/Defuuls/Orbin/compare/v54-Canopus...v55-Polaris
[54-Canopus]: https://github.com/Defuuls/Orbin/compare/v53-Sirius...v54-Canopus
[53-Sirius]: https://github.com/Defuuls/Orbin/compare/v52-Wolf-359...v53-Sirius
[52-Wolf 359]: https://github.com/Defuuls/Orbin/compare/v51-Rigel...v52-Wolf-359
[50-Fomalhaut]: https://github.com/Defuuls/Orbin/compare/v49-Altair...v50-Fomalhaut
[49-Altair]: https://github.com/Defuuls/Orbin/compare/v48-Sirius-B...v49-Altair
[48-Sirius B]: https://github.com/Defuuls/Orbin/compare/v47-Proxima-Centauri...v48-Sirius-B
[47-Proxima Centauri]: https://github.com/Defuuls/Orbin/compare/v46-Epsilon-Eridani...v47-Proxima-Centauri
[46-Epsilon Eridani]: https://github.com/Defuuls/Orbin/compare/v38-Ross-128...v46-Epsilon-Eridani
[38-Ross 128]: https://github.com/Defuuls/Orbin/compare/v37-Wolf-359...v38-Ross-128
[37-Wolf 359]: https://github.com/Defuuls/Orbin/compare/v36-TRAPPIST-1...v37-Wolf-359
[36-TRAPPIST-1]: https://github.com/Defuuls/Orbin/compare/v35-Proxima-Centauri...v36-TRAPPIST-1
[35-Proxima Centauri]: https://github.com/Defuuls/Orbin/compare/v34-Dippin...v35-Proxima-Centauri
[34-Dippin]: https://github.com/Defuuls/Orbin/compare/v33-CM-Draconis-A...v34-Dippin
[33-CM Draconis A]: https://github.com/Defuuls/Orbin/compare/v32-EQ-Pegasi-A...v33-CM-Draconis-A
[32-EQ Pegasi A]: https://github.com/Defuuls/Orbin/compare/v31-Fomalhaut-C...v32-EQ-Pegasi-A
[31-Fomalhaut C]: https://github.com/Defuuls/Orbin/compare/v30-Janus...v31-Fomalhaut-C
[30-Janus]: https://github.com/Defuuls/Orbin/compare/v29-Brown-Bears...v30-Janus
[25.2.1]: https://github.com/Defuuls/Orbin/compare/v25.2...v25.2.1
[25.2]: https://github.com/Defuuls/Orbin/compare/v25.1...v25.2
[25.1]: https://github.com/Defuuls/Orbin/compare/v25.0...v25.1
[25.0]: https://github.com/Defuuls/Orbin/compare/v24.4...v25.0
[24.4]: https://github.com/Defuuls/Orbin/compare/v24.3...v24.4
[24.3]: https://github.com/Defuuls/Orbin/compare/v24.2...v24.3
[24.2]: https://github.com/Defuuls/Orbin/compare/v24.1.1...v24.2
[24.1.1]: https://github.com/Defuuls/Orbin/compare/v24.1...v24.1.1
[24.1]: https://github.com/Defuuls/Orbin/compare/v24.0.4...v24.1
[24.0.4]: https://github.com/Defuuls/Orbin/compare/v24.0.3...v24.0.4
[24.0.3]: https://github.com/Defuuls/Orbin/compare/v24.0.2...v24.0.3
[24.0.2]: https://github.com/Defuuls/Orbin/compare/v24.0.1...v24.0.2
[24.0.1]: https://github.com/Defuuls/Orbin/compare/v24.0...v24.0.1
[24.0]: https://github.com/Defuuls/Orbin/compare/v23.9...v24.0
[23.9]: https://github.com/Defuuls/Orbin/compare/v23.8...v23.9
[23.8]: https://github.com/Defuuls/Orbin/compare/v23.7...v23.8
[23.7]: https://github.com/Defuuls/Orbin/compare/v23.6...v23.7
[23.6]: https://github.com/Defuuls/Orbin/compare/v23.5...v23.6
[23.5]: https://github.com/Defuuls/Orbin/compare/v23.4...v23.5
[23.4]: https://github.com/Defuuls/Orbin/compare/v23.3...v23.4
[23.3]: https://github.com/Defuuls/Orbin/compare/v23.1...v23.3
[23.1]: https://github.com/Defuuls/Orbin/compare/v23.0...v23.1
[23.0]: https://github.com/Defuuls/Orbin/compare/v22.0...v23.0
[22.0]: https://github.com/Defuuls/Orbin/compare/v21.0...v22.0
[21.0]: https://github.com/Defuuls/Orbin/compare/v20.0...v21.0
[20.0]: https://github.com/Defuuls/Orbin/compare/v19.0...v20.0
[19.0]: https://github.com/Defuuls/Orbin/compare/v18.0...v19.0
[18.0]: https://github.com/Defuuls/Orbin/compare/v17.0...v18.0
[17.0]: https://github.com/Defuuls/Orbin/compare/v16.0...v17.0
[16.0]: https://github.com/Defuuls/Orbin/compare/v15.0...v16.0
[15.0]: https://github.com/Defuuls/Orbin/compare/v14.0...v15.0
[14.0]: https://github.com/Defuuls/Orbin/compare/v13.0...v14.0
[13.0]: https://github.com/Defuuls/Orbin/compare/v12.0...v13.0
[12.0]: https://github.com/Defuuls/Orbin/compare/v11.0-coconut...v12.0
[11.0]: https://github.com/Defuuls/Orbin/compare/v10.0-tiramisu...v11.0-coconut
[10.0]: https://github.com/Defuuls/Orbin/releases/tag/v10.0-tiramisu
[9.0]: https://github.com/Defuuls/Orbin/blob/main/CHANGELOG.md#90---2026-06-28
[8.0]: https://github.com/Defuuls/Orbin/blob/main/CHANGELOG.md#80---2026-06-28
[7.0]: https://github.com/Defuuls/Orbin/releases/tag/v7.0
[6.0]: https://github.com/Defuuls/Orbin/releases/tag/v6.0
[5.0]: https://github.com/Defuuls/Orbin/releases/tag/v5.0
[4.0]: https://github.com/Defuuls/Orbin/releases/tag/v4.0
