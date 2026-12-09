# The iOS app

Orbin's iOS app shares everything below the platform with Android through Kotlin Multiplatform:
the models (`core:model`), the domain, the image-board providers and their Ktor networking, the
design system and every `ui-next` screen. What is iOS-only is small:

| Part | Where | What it does |
| --- | --- | --- |
| `:app-ios` | `app-ios/` | The iOS composition root (Kotlin). Builds the providers over Ktor's Darwin engine, opens the shared database, holds navigation and loading state (`Browser`), and draws the shared screens. Linked into the app as the static `OrbinKit` framework. |
| Xcode project | `iosApp/` | A UIKit application/scene delegate that hosts `MainViewController()` full screen with controller-owned status-bar appearance, plus the app icon, launch mark (`LaunchMark` from AppIcon), launch background color, and `Info.plist`. Generated from `iosApp/project.yml` by [XcodeGen](https://github.com/yonaskolb/XcodeGen); the `.xcodeproj` is not committed. |

## Simulator tests

CI starts booting an available iPhone simulator at the beginning of the job, waits for its
system services just before the suites run, and shares that device between the app and storage
suites. Shared `:app-ios` logic tests run on the Android host in the CI unit-test job; the
simulator job keeps only tests that need UIKit, AVKit, or the real storage driver.

On a Mac, boot a device in Simulator and run the suites with its UDID in
`ORBIN_IOS_TEST_DEVICE` (preferred, and what CI uses) so the value is read when the test
task runs and does not bust Gradle's configuration cache:

```bash
export ORBIN_IOS_TEST_DEVICE=YOUR_BOOTED_SIMULATOR_UDID
./gradlew :app-ios:iosSimulatorArm64Test :storage:iosSimulatorArm64Test
```

The `orbin.iosTestDevice` Gradle property still works for local runs:

```bash
./gradlew :app-ios:iosSimulatorArm64Test :storage:iosSimulatorArm64Test \
  -Porbin.iosTestDevice=YOUR_BOOTED_SIMULATOR_UDID
```

Find the UDID with `xcrun simctl list devices available`. Either form selects that device and
disables standalone mode; Gradle leaves its lifecycle to you. Ordinary tests without an override
run in standalone mode with a placeholder device name. The lookup of an available simulator is
not done at configuration time, because starting `xcrun` then breaks Gradle's configuration cache.

## Reader behavior

The screens that ship today are still the previous reader. New UI follows the
[design system](design-system/README.md). Physical iPhone and iPad verification of that system
is tracked separately in the [reader device checklist](ios-reader-checklist.md); the checklist
records an earlier pass and does not by itself sign off the new system.

- Home, the start screen as on Android, with Following and For You feeds, source selection,
  per-board thread limits and the permanent filter. A board that fails to load leaves the others;
- boards from every site (the same two the Android app ships), one site at a time behind
  Android's site switcher (remembered in the same `activeProviderId` setting), with one site
  being down never hiding the other's boards, and a switch on each to follow it. A site that could not be reached
  is named under the Boards title and tried again when you reopen Boards;
- Search, from the navigation drawer: one query over the catalogs of every board you follow, on every
  site. It matches as Android's does (`matchesSearch` in `:core:model`, after the permanent filter),
  on the same shared `ui-next` screen. A board that fails to load leaves the others, and the query
  and results are still there when you come back from a thread;
- a board's catalog, with thumbnail list and grid modes. **Catalog view** in Appearance and the
  catalog overflow selects List or Grid, remembered per device. Grid columns follow the pane
  width divided by 120dp, rounded down with a minimum of one; there is no column-count setting;
- a thread's posts drawn by the same renderer as Android (`core:ui`'s `PreparedPostCommentText`):
  greentext, spoilers that reveal on tap, quotes that jump to the post they quote, and links
  that open in the browser when they pass the same https check Android uses;
- a full-screen viewer for a thread's files: swipe between them, pinch or double-tap to zoom.
  Video and audio play on their page in the system player (AVKit), with app controls for play, seek and mute,
  pausing when you swipe away. That covers MP4, QuickTime and the common audio
  formats. WebM plays inside the viewer through WebKit on iOS 17.4 and later; older iOS versions
  offer the browser link. Native and WebM viewer videos start muted and remember the last audio
  choice until the app process ends; inline previews always stay muted;
- watching a thread (the thread screen's watch action bookmarks it) and a reading history that
  marks the threads you have opened as read in the catalog. Both live in the same Room database
  as Android's (`:storage`), opened through the bundled SQLite driver in Application Support;
- unread counts on watched threads in their board's catalog, as on Android. `WatchedThreads`
  refreshes them while the app is open (at launch, on changing destinations and when the app
  comes to the front, at most once every five minutes), and iOS also wakes the app now and then in the
  background (`BackgroundRefresh`, a `BGAppRefreshTask`) to do the same, as Android's watch worker
  does. New replies are posted as a notification per thread; iOS asks to notify the first time you
  watch a thread. Opening a watched thread clears its count, and the thread screen offers a jump to
  the first reply you had not seen;
- saving from the viewer (Save), and **Downloads** listing every save with its progress, a
  retry for failures and Clear. Photos, GIFs and the videos iOS plays go into the Photos library
  (add-only access); everything else, WebM included, goes to Files › On My iPhone › Orbin, by board
  then thread. The list is the shared `downloads` table; the rules are Android's (https only, and
  nothing the permanent filter catches);
- backup and restore (Settings › Export data / Import data) in Android's format, through the share
  sheet and the document picker, so a file from either platform restores on the other. As on
  Android, an import merges and never restores the app lock. A backup containing an old color
  theme is refused before any data is applied, with the message "This backup was made by an
  older version of Orbin and cannot be restored.";
- encrypted DNS for every request, as Android's DNS-over-HTTPS, so a network that blocks a site
  through DNS (some mobile carriers do) does not hide it. The UIKit app delegate registers a
  process-wide applicator (`NWParameters.PrivacyContext.default`, iOS 16+) and applies Android's
  default at launch: Cloudflare, with system-DNS fallback allowed. Once settings load, the saved
  resolver (Cloudflare, Google, OpenDNS or NextDNS) and **Strict encrypted DNS** are applied the
  same way Android applies them. When strict is on, lookups fail instead of falling back; when
  it is off, the system may use ordinary DNS if DoH fails. iOS cannot show Android's fallback
  warning, because it cannot observe that the system resolver was used;
- iPhone and iPad, in every orientation on iPad and in Split View and Stage Manager windows. The
  screens size themselves to the window. Home uses one full-viewport vertical page on every
  device, with natural media aspect ratios and safe captions on a black ground in every theme.
  Its app bar sits above the feed; the Following and For You controls and media actions remain
  over the media. Saved and board directories keep their adaptive cover grids. A thread opened
  from a catalog sits beside it when the window is at least 700 points wide and at least 600
  points tall (`showsTwoPanes`): an iPad mini (744 x 1133pt) and an iPad Pro 11-inch (M4,
  834 x 1210pt) full screen either way up. A narrow Split View does not (half of the 11-inch
  landscape window is 605 points wide), and neither does Slide Over or a Stage Manager window
  under 700 points wide or under 600 points tall. That 700 by 600 rule is the same on Android
  and desktop. A full-size sheet fills the whole window, not the pane it was opened from. A
  smaller window keeps the phone sheet. The shared pane rule
  gives the catalog five twelfths of the width after the 1dp divider, capped at 420dp; the thread
  takes the rest. Both panes have app bars, and opening a thread retains the catalog's scroll
  position. Back in the thread pane closes the thread and shows "Select a thread"; Back again
  leaves the board. The app is native arm64 code on every
  Apple-silicon iPad, and ProMotion iPads run it at up to 120Hz. The share sheet opens as a
  popover in the middle of an iPad's screen;
- the system edge swipe to go back, returning to pages as they were rather than reloading them.

- Settings, below a divider in the navigation drawer, on the shared `ui-next` settings screen:
  cover violent media (on by default: a spoilered file, or one whose post is labelled as violent, waits behind a
  cover in the feed, the catalog, the thread and the viewer until tapped), the theme
  (System, Light or Dark), AMOLED black and Catalog view (List or Grid), the app lock,
  clearing the reading history (two taps, as on Android) and clearing the image cache;
- the app lock, as on Android: with it on, the app is locked at launch and whenever it has been
  in the background, and hidden in the app switcher. It unlocks with Face ID or Touch ID, or the
  device passcode, where Android asks for strong biometrics only, and then confirms a this-device-only
  Keychain item whose access control requires the same user presence. The item is created on the
  first successful unlock, so existing users are not locked out. Turning it on asks you to unlock
  once first, so it cannot lock you out. The lock screen is the shared `ui-next` one Android uses.

Home, Watched, Boards, Search and Saved use an app bar with a Menu button opening the navigation
drawer. Selecting an entry closes the drawer and changes screen; the current entry is announced
as selected. Settings is below the drawer's divider. Threads, Settings, Downloads and History
show Back instead of Menu. The drawer is the window width less the 56dp app bar, capped at 320dp.
The iOS leading-edge swipe goes back and does not open the drawer; Back closes an open drawer
before navigating. Content starts below the app bar and ends above the bottom system inset.

The canonical green palette is shared with Android. Appearance defaults to Theme **System**,
**AMOLED black** off and **Catalog view** List. Light, Dark and AMOLED use the normative token
table, with pure-black sheet and dialog grounds in AMOLED; placeholder and selected fills remain
distinct. There is no separate color-theme picker, and stored choices from removed color themes
or catalog column counts are ignored.

Followed boards and settings live in a DataStore file beside the database, read and written by
the same `BoardPreferencesStore` and `SettingsStore` (`:storage`) that Android's settings use,
with the same keys. The file itself is not encrypted at the application layer; it sits in
Application Support under iOS Data Protection (`CompleteUntilFirstUserAuthentication`) and is
excluded from iCloud backup, as the SQLite database is. Crash reports are kept in a
`diagnostics` folder there with complete Data Protection, not in UserDefaults.

iOS decides when the background refresh runs, from how often you use the app; it does not run in
the simulator, and not at all if Background App Refresh is off in the system settings. The thread
overflow retains Posts and Files, saved-thread membership, sharing, browser and jump actions;
Files also offers Download all and Save page when the host supplies those actions. Save page
writes the thread archive to Orbin's folder in Files and offers it through the share sheet.

## Building on a Mac

You need a Mac with Apple silicon (the simulator build is arm64 only), Xcode 26 or newer (App Store Connect
rejects uploads built with an older SDK), a JDK 17
on the `PATH`, and XcodeGen:

```bash
brew install xcodegen
xcodegen --spec iosApp/project.yml
open iosApp/Orbin.xcodeproj
```

Pick an iPhone simulator and run. The first build takes several minutes: Xcode's pre-build phase
runs `./gradlew :app-ios:embedAndSignAppleFrameworkForXcode`, which compiles the Kotlin framework.

To run on your own iPhone from Xcode, set `ORBIN_TEAM_ID` in `iosApp/project.yml` to your team,
regenerate the project, and turn on Developer Mode on the phone. TestFlight (below) needs neither.

The shared tests also run on the iOS simulator:

```bash
./gradlew :app-ios:iosSimulatorArm64Test
```

## CI

- **iOS** (`.github/workflows/ios.yml`) runs on macOS for every PR or push to main that can
  change what the iOS app compiles: the native tests on the ARM64 simulator, then an unsigned
  simulator build of the app. An independent unsigned Release/device archive exercises the
  optimized Kotlin/Native linker and Swift release build. Shared `:app-ios` logic tests run
  in the CI unit-test job.
- **Shared code (iOS targets)** in `ci.yml` cross-compiles every multiplatform module for iOS on
  Linux, which catches JVM-only APIs in shared code quickly.
- **TestFlight** (`.github/workflows/testflight.yml`) archives, signs and uploads a build. It runs
  when you start it from the Actions tab, and after every release. Until the secrets below exist,
  releases skip it with a notice.

Device Release archives use the standard `macos-26-intel` runner (14 GB RAM), an archive-only
8 GB Gradle heap, one worker and disabled parallel execution. Kotlin/Native 2.4.21 links in
the Gradle JVM by default; `kotlin.native.jvmArgs` alone does not enlarge that in-process heap.
The user-home Gradle settings also apply when TestFlight checks out an older release tag.
Simulator tests remain on Apple silicon because the app's simulator frameworks are ARM64.
The archive step is bounded to 90 minutes and keeps release optimizations enabled.

**Xcode 27.** From April 2027 App Store Connect rejects uploads not built with the iOS 27 SDK
(warning ITMS-90725 until then). The `macos-26` images only carry Xcode 26, and GitHub's
Xcode 27 image (`runs-on: xcode-27`) is Apple silicon with 7 GB, too small for the 8 GB archive
heap above. Until a larger Xcode 27 image exists, `.github/workflows/ios-xcode-27.yml` runs the
simulator build and tests with Xcode 27 as an early warning. It runs nightly at 07:23 UTC
on `main`, and on demand from the Actions tab (`workflow_dispatch`). `release.yml` calls
that workflow and its publish job waits for the check, so a failing Xcode 27 run blocks
the release. The workflow has no `v*` tag trigger of its own, so the one `xcode-27` runner
builds each release once. Pull requests and other branch pushes leave it idle. The
simulator job and the Release archive in `ios.yml` still run on those pull requests, on
the current Xcode.

Move the Release archive and TestFlight to an Xcode 27 runner by February 2027 at the latest.

Before distribution export, the archive tooling fills missing FFmpeg framework deployment
metadata from the device binary's Mach-O load commands, then validates it. It preserves the
executable and existing compatible metadata, and rejects unsupported binaries or conflicts.
It then scans the app executable and embedded frameworks for protected-API references that App
Store Connect requires a purpose string for (ITMS-90683), and fails before upload when the app's
`Info.plist` lacks one. Orbin has no camera feature; `NSCameraUsageDescription` exists only because
the bundled FFmpeg links AVFoundation's capture classes. TestFlight alone may fill a missing string
from the workflow commit's `iosApp/project.yml`, for a pinned release whose spec predates it.
Release CI performs the same preparation. TestFlight loads this tooling from the workflow's
commit separately from the pinned app source. Its unsigned archive is retained as a compressed
tar with source/build metadata, so a later export failure has a recoverable build artifact.

Release 211's initial TestFlight attempt exhausted its previous 4 GB heap during native release
linking before upload. A successful Debug simulator build does not establish that the optimized
device archive fits its compiler memory budget; the separate Release archive check must actually
pass.

## Setting up TestFlight

TestFlight's internal testing needs no App Review, and installing through the TestFlight app needs
no Developer Mode. You do this once:

1. **Join the Apple Developer Program** at [developer.apple.com](https://developer.apple.com/programs/)
   if you have not.
2. **Register the bundle id.** In Certificates, Identifiers & Profiles → Identifiers → +, register
   an App ID. The workflow uses `io.github.defuuls.orbin` unless you set the `IOS_BUNDLE_ID`
   repository variable to something else.
3. **Create the app** in [App Store Connect](https://appstoreconnect.apple.com) → Apps → + → New
   App, with that bundle id. Any name and SKU will do; the app never has to go to review.
4. **Create an API key.** App Store Connect → Users and Access → Integrations → App Store Connect
   API → Team Keys → +, with the **Admin** role (cloud-managed signing needs it). Download the
   `.p8` file (it can only be downloaded once) and note the **Key ID** and the **Issuer ID**.
5. **Find your Team ID** on developer.apple.com → Account → Membership details.
6. **Add the repository secrets** in GitHub → Settings → Secrets and variables → Actions:

   | Secret | Value |
   | --- | --- |
   | `APPLE_TEAM_ID` | the Team ID |
   | `APP_STORE_CONNECT_KEY_ID` | the Key ID |
   | `APP_STORE_CONNECT_ISSUER_ID` | the Issuer ID |
   | `APP_STORE_CONNECT_KEY` | the whole contents of the `.p8` file, including the `BEGIN`/`END` lines |

7. **Run the workflow:** Actions → TestFlight → Run workflow. Signing is Xcode's cloud-managed
   signing through the API key, so there are no certificates or profiles to create or store. The
   archive is built unsigned and signed only at export, with the team's cloud-managed distribution
   certificate: signing the archive took a new Apple Development certificate on every run (each
   runner starts empty) until Apple's per-account limit refused the build. Any "Created via API"
   development certificates left from before can be revoked in Certificates, Identifiers &
   Profiles; nothing uses them.
8. **Add testers.** Once App Store Connect has processed the build (usually 5–15 minutes), open
   the app → TestFlight → Internal Testing, create a group and add yourself (anyone on your App
   Store Connect team can be an internal tester). Install the TestFlight app on the iPhone and
   accept the invitation.

After that, every release uploads a build automatically. The version shown in TestFlight is the
Android release number (`148` for `148-Nectarine`), and the build number is
`<versionCode>.<Chicago date and time>` (`175.202609262145`), so a later upload is always a higher
build. Apple takes only numbers there, so the whole release name (`158-Yuzu`) goes into the app as
`OrbinVersionName` and shows in Settings › **Version**, with the build number under it. Each upload
also fills the build's **What to Test** from `CHANGELOG.md` (`scripts/testflight_notes.py`): the
release's own section, or what is unreleased for a manual build between releases. Preview it with
`python3 scripts/testflight_notes.py --version-name 158-Yuzu --print`. TestFlight builds expire
after 90 days, so a new release (or a manual run) keeps the app installable.

If an upload succeeds and Apple takes too long to register its build, wait until the build
appears in App Store Connect and run `scripts/testflight_notes.py` with the existing release
name, numeric marketing version, and full uploaded build number. That is the same script the
TestFlight workflow uses, and it attaches the release's notes without another archive or
upload. For example, release `202-Arracacha` uses marketing version `202` and the exact build
number from its successful upload, such as `220.202611121516`.

## Optional iCloud sync provisioning

Sync is off by default and uses the Apple account's private CloudKit database. It has no Orbin
account, analytics, or Android cloud-backup dependency. Local app-lock settings, security keys,
installation paths and session-only activity must never be exported. The native bridge checks
the executable's signed entitlements and the embedded profile before constructing a container;
unsigned, simulator and sideloaded builds therefore continue to work locally.

Before enabling distribution signing for sync, the Apple Developer team must:

1. Register `iCloud.<bundle id>` (normally `iCloud.io.github.defuuls.orbin`) and associate it with
   Orbin's App ID using the CloudKit service.
2. Create the `OrbinItem` record type in the container's Development schema, with **Encrypted
   String** fields `secureItemID`, `secureOrigin`, `securePayload`; Int64 fields `revision`,
   `deleted`, `hasFile`, `hasThumbnail`; and Asset fields `file`, `thumbnail`. The three encrypted
   fields hold everything that says what the reader follows and saves, so they must not be
   created as plain Strings: CloudKit fixes a field's type on first save and a plain field is
   readable by Apple. Plain `itemID`, `origin` and `payload` are read only to migrate records an
   earlier development build wrote; do not add them to a new schema. Allow queries for this record type, then deploy the schema to Production. Records live
   in the user's private `OrbinPortableData` zone, not a public database.
3. Set repository variable `IOS_ICLOUD_ENABLED=true`. The archive then requests
   `Orbin/CloudSync.entitlements`; distribution export must produce a matching signed profile.
   The empty default keeps existing TestFlight signing working until the container is ready.
4. Validate with two entitled devices: opt in, merge independent items, change and delete the
   same item, go offline and retry, reinstall and restore, then delete cloud data while keeping
   local data. Check signed-out and quota errors. Session history and device security preferences
   must remain absent from records and file backups.

Each portable entity has a source-qualified key, revision and deletion marker; concurrent updates
resolve deterministically. Saves use CloudKit's record change tags, so another device's write
causes a fresh merge instead of silently overwriting it. Media is stored as Assets, and unchanged
media is not downloaded again during Sync now. Disabling sync keeps existing cloud data; the
separate confirmed Delete iCloud data action removes the private Orbin zone and leaves local files.

Source code and tests alone do not establish that the Apple capability or Production schema has
been activated. Record that distribution check separately in the feature-parity checklist.
