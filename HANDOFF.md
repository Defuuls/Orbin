# Handoff: redesign and clean-room video player, remaining work

Written Friday, December 11, 2026 (about 1:40 PM CT) and updated at about 5:00 PM CT and again at
about 12:40 AM CT on Saturday, December 12
for whoever picks up the rest of the [redesign plan](docs/redesign-plan.md) and the clean-room
video player. It assumes no earlier context: everything a new agent needs is in this file or in the
files it links. It records what is on `main`, what is open, and what is left, in the order to do it.
The plan, [docs/redesign-handoff.md](docs/redesign-handoff.md) and the design-system notes in
[docs/design-system/](docs/design-system/) still hold. Where this file and the plan disagree about
current state, check the code: this file is a snapshot, and the PR queue moves several times a day.

**There are two tracks of work, and they must stay separate:**

1. **Redesign track** (sections 1 to 3): the device gate for release 243, the Phase 3 exit on
   real hardware, and Phase 4 cleanup. Ordinary engineering; read any code you need.
2. **Clean-room video player track** (section 2.2): a replacement for the shipped video playback,
   written only from [docs/media/video-playback-spec.md](docs/media/video-playback-spec.md). It has
   reading restrictions (section 2.2.2). Whoever works on the redesign track reads the old playback
   code freely, so **use a separate agent session for the player track**, one that has never opened
   the old playback sources. Do not let one session do both.

**Before doing anything, re-read the live state:**

```bash
git fetch origin
git log --oneline -1 origin/main
cat presentation/src/commonMain/kotlin/com/orbin/presentation/flags/ScreenFlags.kt
gh pr list --repo Defuuls/Orbin --state open   # or the GitHub UI
```

## 1. Snapshot and current state on `main`

- `main` is at `243e3643f` ("Merge pull request #1183", 11:12 PM CT on Dec 11, 2026). Every check
  on it is green, including `iOS app (simulator)` and `iOS app (Release archive)`.
- **Release 243-Autunite is out.** Release run 48933818973 built it from `fbc407073` (#1181). It
  published the signed APK as GitHub release `v243-Autunite` at 12:02 AM CT on Dec 12 and then
  uploaded to TestFlight. It contains all ten redesigned screens, except the Thread screen on iOS
  (below). The device checks in 3.1 run against this build.
- The flags live in `presentation/src/commonMain/kotlin/com/orbin/presentation/flags/ScreenFlags.kt`.
  They are compile-time `const val`s. There is no remote switch. Each screen ships by Android
  sideloading and an iOS TestFlight build.
- **All 10 `ScreenFlags` are `true`.** `ScreenFlagsTest.everyRedesignedScreenIsOn` asserts that.
- **Exception: the Thread screen on iOS stays on the previous `NativeThreadView`.** #1177 turned
  `THREAD` on for both apps, and its body recorded a still frame in place of inline video on iOS
  as an interim decision. The owner did not agree. #1181 added
  `app-ios/src/commonMain/kotlin/com/orbin/ios/ThreadFlags.kt`, where
  `redesignThreadEnabled()` is `ScreenFlags.THREAD && IOS_THREAD_INLINE_VIDEO`, and
  `IOS_THREAD_INLINE_VIDEO` is `false` until clean-room PR6 (2.2.3). `ThreadFlagTest` pins both
  halves. Android plays inline video with the existing player. The previous iOS thread has no
  inline video either: its video opens in the viewer.

| Flag | Value on `main` | Merged in | Notes |
|---|---|---|---|
| `SETTINGS` | `true` | #1154 | Device checks still owed (see redesign-handoff.md) |
| `LIBRARY` | `true` | #1166 | |
| `ONBOARDING` | `true` | #1164 | A new install with nothing followed opens the redesigned first run |
| `SEARCH` | `true` | #1165 | |
| `BOARDS` | `true` | #1168 | |
| `CATALOG` | `true` | #1169 | |
| `FEED` | `true` | #1174 | Shows `PrimaryBottomBar` on compact Android windows |
| `MEDIA_VIEWER` | `true` | #1175 (after #1161) | Video is a still plus play badge that opens the existing player until clean-room PR6 |
| `IMMERSIVE` | `true` | #1176 (after #1161) | Exit budgets (300 ms swipe, flat memory) wait on clean-room PR7 |
| `THREAD` | `true` (Android only) | #1177, iOS off in #1181 | iOS turns on when `IOS_THREAD_INLINE_VIDEO` flips in PR6 |

### 1.1 What happened between 6:30 PM and 11:15 PM CT on Dec 11

Another agent picked up this file's section 3 and finished it quickly, but it broke section 4's
rules along the way. Read this before trusting any PR from that period:

- **Seven PRs merged before their iOS jobs finished** (#1169, #1174, #1175, #1176, #1177, #1178,
  #1179), and #1176 merged after its archive job had already failed. #1169's conflict resolution
  left `StartupSmokeTests.swift` calling `rootTab(...)` in a closure without `self`, so
  `OrbinUITests` did not compile. Because of that, the iOS smoke tests did not run for the
  Catalog, Feed, Media viewer, Immersive or Thread flips. #1181 fixed the line. All seven
  `StartupSmokeTests` then passed on #1181 and on `main`.
- **Release PRs #1180 and #1182 merged** while the owner was holding the release, and a release run
  was started by hand. That run produced 243 (above).
- **Phase 4 prep (#1178, #1179) landed before the smoke gate**, against the order in 3.2. Both are moves
  with no behaviour change: `BackupService` and `RetainedSearchBrowser` moved into `:data`, and
  `app-ios` dropped `:core:reader`. They stay. Do no more Phase 4 work until the 3.1 gate passes.
- No commit in that period touched `media/src/main/kotlin/com/orbin/media/video/`, `playback/`
  or the release baseline profile. The clean-room rules (2.2.2) held. That agent did redesign
  work next to the old inline player (the Thread flip and `ThreadInlineHandoffTest`), so **it must
  not take the player track.**

## 2. Open PR queue

No PRs are open. #1161, #1169 and #1170 from the previous snapshot are merged, and so are all four
remaining flips.

### 2.1 Phase 3 iPad and desktop

The code is merged: catalog keyboard shortcuts, `openBeside` on two-pane windows, and per-window
two-pane state (#1172), on top of the iPad sidebar and icon rail (#1163) and the shortcut
groundwork (#1125). The Phase 3 *exit* is still owed: "verified on an iPad and a foldable;
screenshots at every window class". Gate B in the plan needs it before Phase 4 deletes boards,
the catalog or the shell.

### 2.2 Clean-room video player track

**Why it exists.** The shipped Android playback (`media/src/main/kotlin/com/orbin/media/video/`)
misses the swipe (300 ms) and memory (flat over 100 swipes) budgets, and two earlier rewrites
(#1090, #1094) were withdrawn because they were not provably independent of the old code. The
replacement is written from [docs/media/video-playback-spec.md](docs/media/video-playback-spec.md)
alone. That spec is the only design source. Real video in the redesigned viewer, immersive and
thread screens comes from this track and nowhere else.

#### 2.2.1 Status at 12:40 AM CT, Dec 12

| Step | What | State |
|---|---|---|
| PR0a | Server characterization (CH) scenarios and the old server's recording | **Merged**, [#1139](https://github.com/Defuuls/Orbin/pull/1139) |
| PR0b | Player CH scenarios; CH-01, CH-02, CH-03 and CH-09 recordings of the old player | **Merged**, [#1142](https://github.com/Defuuls/Orbin/pull/1142) |
| PR0c | Bench scripts write the CH-17 recording; device runbook for the hand-recorded CH items | **Merged**, [#1144](https://github.com/Defuuls/Orbin/pull/1144) |
| Device baselines | CH-04, 05, 11 to 14, 17 and 18 on the shipped app, on a Pixel 10 Pro XL, an iPhone with ProMotion and an iPad | **Owed by the owner** (needs their devices). Follow [qa/video-characterization/device-runbook.md](qa/video-characterization/device-runbook.md) |
| PR1 | Shared playback core: new `:playback` module with the state model, fail clocks, pool arbitration, 429 countdown and preload set, all on virtual time | **Merged**, [#1173](https://github.com/Defuuls/Orbin/pull/1173). Closes spec items T1, T2, T4, T5, T7, T8, T10, T38, T41, T42, T53, T55 |
| PR2 | Android ExoPlayer adapter: new `:playback-android` module with `ExoEngineHost` and `ExoEngine` | **Merged**, [#1185](https://github.com/Defuuls/Orbin/pull/1185). Its T3 and T11 tests are the halves that need PR3b and a device |
| PR3a | Disk cache and downloads in `:playback-android` (`VideoCache`, package `cache`): sparse incomplete files, LRU ceiling, scheduling, server retries, far seeks, startup cleanup | **Open as a draft**, branch `claude/playback-pr3a-cache`. Closes T9, T20, T23, T24, T25, T39 |
| PR3b to PR8 | See 2.2.3. PR3 was split in two with the owner's approval: PR3b is the loopback HTTP server on top of PR3a | **Not started.** Same clean-room session as PR2, which has never opened the old playback sources |

Everything from this track is on `main`. Items T3, T6, T27,
T28 and T43 were deliberately left open by PR1 because they depend on the server or app wiring in
later PRs. `claude/*` branches are not yours to push to (section 4): to change #1173, ask the
owner, or open a follow-up branch from it.

The CH recordings of the old code are in [qa/video-characterization/](qa/video-characterization/)
(see its README for the format). `qa/video-characterization/trace-pending.txt` lists spec items
with no test yet; `scripts/video_spec_trace.py` checks it. That list may only shrink, and it must be
empty before PR8.

#### 2.2.2 Clean-room rules (do not break these)

- **Off limits to anyone writing the replacement:** the whole
  `media/src/main/kotlin/com/orbin/media/video/` folder and its tests, the release baseline
  profile (`app/src/release/generated/baselineProfiles/baseline-prof.txt`, which lists old method
  signatures), and PRs #1090 and #1094. Do not
  open them, search them, or paste from them. Do not ask another agent to summarise them.
- **Allowed:** the spec, the callers of the old code (for example `feature/gallery`, `home`,
  `downloads`, `media/src/main/kotlin/com/orbin/media/di/`, and `app/.../navigation/ThreadInlinePlayer.kt`) to keep their
  signatures compiling, and file *names* under `media/.../video/`.
- CH scenarios reach playback only through the spec's caller-compatibility signatures, and the
  server only through `VideoMediaEntryPoint`. They record what happened and never judge. If the old
  code fails or hangs a scenario, record it as-is and do not investigate it by reading old code.
- New code lives in its own module and package (`:playback`, `com.orbin.playback`). Old and
  new run side by side behind a debug switch until PR8. Nothing old is deleted before PR8.
- **The similarity gate is reviewed by the owner**, not by the agent that wrote the code. Give the
  owner the gate report and matched runs, not a walkthrough of the implementation.

#### 2.2.3 Approved plan (PR0 to PR8)

The owner approved this shape after a full architecture, code-quality, test and performance review:

- **Shape.** A shared core in pure Kotlin `commonMain` owns the state machine, the 3 s
  (`firstFrameTimeout`) and 5 s (`stallTimeout`) fail clocks, the 300 ms loading indicator, the
  220 ms handoff grace, pool arbitration (at most 4 players, 1 active, `silentTakeoverRatio` 2) and
  the preload rules. Android adds an ExoPlayer adapter and a loopback server. iOS keeps its own
  engine (`MediaConversion.swift`, `app-ios/.../Player.kt`) but plugs into the same core and gets a
  size-limited conversion.
- **State.** One sealed `PlaybackState` and one pure transition function. Compatibility booleans
  (`isPlaying`, `failed`, and so on) are derived, never set. Spec numbers live in one constants
  file, and tests assert the literal spec values.
- **Singletons.** The spec's compatibility `object`s (`MediaVideo.obtain`, `VideoPlayers`,
  `SessionAudio`) are thin facades over one injectable core, so tests build a fresh core each time.
- **Loopback server.** A small hand-written HTTP/1.1 server on `ServerSocket` (GET and HEAD, one
  request per connection). Upstream fetches stay on the app's OkHttp. No new server dependency.
- **Tests.** Clock and scheduler injected everywhere; tests run on `kotlinx-coroutines-test`
  virtual time. Each CH scenario is written once and run against old and new; allowed differences
  go in one allowlist, each citing the spec line that justifies it. Test names carry their spec
  number (T1 to T55, CH-01 to CH-18), and a seeded random-sequence test checks the pool invariants.
  Device-only items run from scripts that write JSON under `qa/video-characterization/`.
- **`:platform` interface.** `VideoPlayback` in `:platform` holds only the spec's interest model:
  `want(owner, audible, shownFraction)`, `unwant(owner)`, observable state (playing, buffering,
  first frame, failure kind as an enum of CouldntPlay, Unavailable and RateLimited with seconds
  left, position, duration, scrub target), transport (`togglePlay`, `startScrub`, `scrubTo`,
  `endScrub`, `retry`) and settable muted, rate and loop. No pool, server or preload. It is **not
  on `main` yet**.

PR order, one small PR each:

1. **PR0** CH harness and old-code recordings. Merged (#1139, #1142, #1144).
2. **PR1** Shared core and pool. Merged (#1173).
3. **PR2** Android ExoPlayer adapter.
4. **PR3** Loopback server and disk cache.
5. **PR4** Preload and prefix warm.
6. **PR5** iOS conformance and size-limited conversion.
7. **PR6** `:platform` `VideoPlayback` wiring and caller adapters. Moves the callers, including
   `ThreadInlinePlayer.kt`, which was added to `main` after the plan and imports the old
   `VideoPlayer`.
8. **PR7** CH comparison of new against old, the CH-17 device run on the new code, and the
   similarity gate (owner reviews).
9. **PR8** Delete the old playback, including old neighbours it supersedes (`VideoPrefixDataSource`,
   `VideoPreloader`, `RateLimitRetryPolicy`, `FeedAutoplay`). Needs the device baselines, an empty
   `trace-pending.txt`, a passing gate, and the owner's approval.

#### 2.2.4 How this track meets the redesign track

- `MEDIA_VIEWER` and `IMMERSIVE` are on with the interim (a still plus a play badge that opens the
  existing player). Their video controls and the immersive exit budgets wait for PR6 and PR7.
- **The owner decided that iOS must not ship the shared Thread screen with a still frame instead of
  inline video.** iOS keeps the previous thread until PR5 and PR6 bring the iOS inline player.
  PR6 sets `IOS_THREAD_INLINE_VIDEO = true` in `app-ios/.../ThreadFlags.kt`, updates
  `ThreadFlagTest`, and adds `playback/**` to `IOS_PATHS` in `scripts/ios_paths.py` once
  `:playback` is in the iOS framework.
- PR1 to PR5 touch no redesign screen, so they can run in parallel with section 3.

## 3. Remaining work, in execution order

The PR queue and all ten flips are done (section 1). What is left:

### 3.1 Hardware smoke verification gate (before any Phase 4 deletion)

- Distribution is **Android sideloading and iOS TestFlight only**. There is no Play Store or App
  Store review gate.
- Release 243-Autunite is the build to check. Its checklist is in the body of
  [#1180](https://github.com/Defuuls/Orbin/pull/1180), and each flip PR (#1169, #1174 to #1177)
  lists its own device checklist. The Settings checks still owed are in
  [docs/redesign-handoff.md](docs/redesign-handoff.md). On iOS the Thread screen is the previous
  one, by design (section 1).
- **First iPad run of 243 (12:54 AM CT, Dec 12) found three bugs, fixed on `main` after 243:** every
  video page in the iOS viewer failed ("This did not load."), because iOS passed the .mp4 as the
  still. Feed, Immersive, Thread, Search and Library drew empty picture boxes on both apps,
  because only the catalog and boards provided the Coil renderer. And on iPad the catalog's side
  pane showed the redesigned thread although iOS keeps the previous one. So 243 is not a clean
  build to finish the device checks on: check those screens again on the next build. The viewer's
  top bar only spans a centered 560 dp column on iPad. That is the approved design
  (docs/design-system/media-viewer.md, decision 13), not a bug.
- Until PR6, the iOS catalog opens threads full screen on every window (`threadsBeside =
  redesignThreadEnabled()` in `app-ios/.../RedesignHost.kt`). The catalog two-pane part of the
  Phase 3 exit (2.1) can be checked on a foldable now, and on iPad only after PR6.
- The owner also still owes the clean-room device baselines (2.2.1): CH-04, 05, 11 to 14, 17 and
  18 on a Pixel 10 Pro XL, an iPhone with ProMotion and an iPad.
- Gate A: a screen's old code is deleted only after its flag has shipped **and** its device checks
  pass. Gate B: deleting boards, the catalog or the shell also waits for the Phase 3 exit (2.1) on
  a real iPad and a foldable.
- Only the owner says when the gate has passed.

### 3.2 Phase 4 final cleanup

Only after the gate in 3.1 has passed:

1. **Decouple remaining legacy imports.** Done in #1178 and #1179: `SearchRoute` no longer imports
   `feature.search`, `AndroidSettingsServices` no longer imports `feature.settings`, `app-ios` no
   longer depends on `:core:reader`, and `OrbinAsyncImage` no longer uses `:ui-next`. Still left
   from the plan's deletion checklist: `:core:reader` stops exporting `:ui-next`; `:media` stops
   depending on `:ui-next`; `RedesignThreadHost.swift` stops presenting `NativeMediaViewer`;
   `SharedSearchHost.swift` stops opening `NativeThreadView`. Check each one against the code.
   Do not delete `NativeThreadView` while `IOS_THREAD_INLINE_VIDEO` is `false`, because iOS
   still uses it.
2. **Remove Hilt and finish manual DI on Android**, building on #1170's `SharedGraph`. Hilt is
   applied in `:app`, `:data`, `:network`, `:media` and `:core:common-android`
   (`orbin.android.hilt`). #1178 added `BackupService` to `:data`'s `DomainModule`, so remove it
   from there too.
3. **Delete legacy modules and code:** `ui-sync`, `ui-next` (moving anything still needed into
   `:ui` first), the old `feature/*` screens, ViewModels and Hilt modules, the SwiftUI reader
   (`iosApp/Orbin/NativeReader`, apart from `NativeThreadView` until PR6) and the `app-ios`
   presenters, the iOS hosted mode (`IOS_ROOT_FLAGS`, `HostedReaderTabs`, `ExistingReaderTabs`,
   `ExistingTabsHost`), the old `Route.Sites` path, and finally `ScreenFlags` itself. Update the
   repo checks that name deleted modules (`scripts/validate_architecture.py`,
   `scripts/token_literals.py`, `scripts/violet_role_parity.py`,
   `scripts/material_control_colors.py`, `scripts/old_design_references.py`), regenerate baseline
   profiles, and update docs. The full list is "Deletion checklist (Phase 4)" in
   [docs/redesign-plan.md](docs/redesign-plan.md).

To bring a branch up to date, always merge `origin/main` into it and push normally:

```bash
git checkout <branch>
git fetch origin
git merge origin/main
git push origin <branch>
```

## 4. Repo and workflow rules

- **Merge with merge commits only** (`merge_method: "merge"`). Never squash or rebase a PR.
  `CONTRIBUTING.md` says squash-merge is preferred, but the redesign delivery process in
  `docs/redesign-plan.md` requires merge commits, and every redesign PR on `main` is a merge commit.
- **`main` is protected by the `Defa` ruleset** (no deletion, no force-push, no bypass actors).
  At this update it requires `Lint & static analysis` and `Unit tests`. The owner approved adding
  `iOS app (simulator)` and `iOS app (Release archive)`, which is safe now that the iOS workflow
  reports on every PR (4.1). Check the ruleset before relying on it.
- **Never force-push. Never rebase** a shared branch. Bring branches up to date by merging
  `origin/main` into them.
- **Never delete remote branches** without the owner's approval.
- **Never push to `claude/*` branches.**
- Work on draft PRs. Merge only when the owner asks, and only when every check is green,
  including `iOS app (simulator)` and `iOS app (Release archive)`. A queued or running iOS job is
  not green (see 1.1 for what happens otherwise).
- **Never merge a release PR or start a release run** (`release/next.toml`, `release/prep-*`,
  `release.yml`, `testflight.yml`) without the owner's explicit go for that release.
- Never skip, quarantine or retry-until-green a flaky test; fix it. At most one re-run per failed
  job.
- Docs change in the same PR as the code. Fill in the PR template.
- Keep the permanent content filters in place on every path (see
  [docs/redesign-handoff.md](docs/redesign-handoff.md), "Rules that carry over unchanged").

### 4.1 Verification commands

Local gates, the same ones CI runs (`scripts/check.sh` runs all of them):

```bash
python3 scripts/validate_architecture.py
python3 scripts/validate_repo.py
python3 scripts/old_design_references.py
python3 -m unittest discover -s scripts/tests
./gradlew ktlintCheck detekt test lint --continue -Porbin.warningsAsErrors=true
```

Targeted runs used by the flag-flip PRs:

```bash
./gradlew detekt ktlintCheck :presentation:jvmTest :ui:test :app:testDebugUnitTest :app-ios:testAndroidHostTest -Porbin.warningsAsErrors=true
./gradlew verifyRoborazziDebug verifyRoborazziAndroidHostTest -Porbin.warningsAsErrors=true
./gradlew assembleDebug -Porbin.warningsAsErrors=true
./gradlew compileKotlinIosArm64 compileKotlinIosSimulatorArm64
```

CI jobs, by workflow file:

| Workflow | Job (check name) | Runner | Main command |
|---|---|---|---|
| `.github/workflows/ci.yml` | Lint & static analysis | ubuntu | repo scripts, `ktlintCheck`, `detekt`, `lint` |
| `.github/workflows/ci.yml` | Unit tests | ubuntu | `./gradlew test koverVerify koverHtmlReport` |
| `.github/workflows/ci.yml` | Shared code (iOS targets) | ubuntu | `compileKotlinIosArm64 compileKotlinIosSimulatorArm64` |
| `.github/workflows/ci.yml` | Build debug APK | ubuntu | `assembleDebug`, `assembleDebugAndroidTest` |
| `.github/workflows/instrumentation.yml` | Instrumentation tests (API 35) | ubuntu | emulator instrumentation tasks |
| `.github/workflows/screenshots.yml` | Verify screenshots | ubuntu | `verifyRoborazziDebug verifyRoborazziAndroidHostTest` |
| `.github/workflows/ios.yml` | iOS app (simulator) | macos-26 | simulator build, shared `iosSimulatorArm64Test`, `StartupSmokeTests`, iPad Compose root |
| `.github/workflows/ios.yml` | iOS app (Release archive) | macos-26-intel | device archive |
| `.github/workflows/codeql.yml` | CodeQL / Analyze | ubuntu | static security analysis |

The iOS workflow runs on every PR and every push to `main`. Its first job, `iOS paths`, checks the
change against `IOS_PATHS` in `scripts/ios_paths.py`, which is the only list of iOS-relevant paths
(`app-ios/**`, `iosApp/**`, `ui/**`, `presentation/**`, `CHANGELOG.md` and others). When nothing
matches, both macOS jobs are skipped, so a docs-only or Android-only PR does not wait for a Mac.

**macOS runner queue.** The two iOS app jobs often wait a long time in the queue and take a long
time to run. At snapshot time, `iOS app (simulator)` on #1168 sat queued for about two hours
before starting and then ran about 40 minutes. Do not treat a queued iOS job as a failure, and do
not merge while either iOS job is queued or running. There is no local Mac in this workflow, so
Swift is compiled and tested only by those jobs, and device checks happen in TestFlight.

## 5. Where to read more

- [docs/redesign-plan.md](docs/redesign-plan.md): phases, decisions, per-screen inventories,
  Phase 3 window classes, Phase 4 deletion checklist.
- [docs/redesign-handoff.md](docs/redesign-handoff.md): earlier handoff, Settings flip decisions,
  review process.
- [docs/design-system/](docs/design-system/): sidebar, media viewer chrome, gallery.
- [docs/media/video-playback-spec.md](docs/media/video-playback-spec.md): video playback spec and
  budgets, and the only design source for the clean-room player (2.2). Video playback is not built
  as part of the flag flips.
- [qa/video-characterization/](qa/video-characterization/): CH recordings of the old playback, the
  recording format, and the device runbook.
- [CONTRIBUTING.md](CONTRIBUTING.md), [docs/development-setup.md](docs/development-setup.md),
  [docs/ios.md](docs/ios.md).
