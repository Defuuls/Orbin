# Handoff: redesign and clean-room video player, remaining work

Written Friday, December 11, 2026 (about 1:40 PM CT) and updated the same day at about 5:00 PM CT
for whoever picks up the rest of the [redesign plan](docs/redesign-plan.md) and the clean-room
video player. It assumes no earlier context: everything a new agent needs is in this file or in the
files it links. It records what is on `main`, what is open, and what is left, in the order to do it.
The plan, [docs/redesign-handoff.md](docs/redesign-handoff.md) and the design-system notes in
[docs/design-system/](docs/design-system/) still hold. Where this file and the plan disagree about
current state, check the code: this file is a snapshot, and the PR queue moves several times a day.

**There are two tracks of work, and they must stay separate:**

1. **Redesign track** (sections 1 to 3): the open PR queue, the remaining `ScreenFlags` flips,
   Phase 3 iPad and desktop work, and Phase 4 cleanup. Ordinary engineering; read any code you need.
2. **Clean-room video player track** (section 2.4): a replacement for the shipped video playback,
   written only from [docs/media/video-playback-spec.md](docs/media/video-playback-spec.md). It has
   reading restrictions (section 2.4.2). Whoever works on the redesign track reads the old playback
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

- `main` is at `65a9e6c0` ("Merge pull request #1168", the Boards flag flip, merged 2:19 PM CT on
  Dec 11, 2026). The commit before it merged the Search flag flip (#1165, 1:59 PM CT).
- The flags live in `presentation/src/commonMain/kotlin/com/orbin/presentation/flags/ScreenFlags.kt`.
  They are compile-time `const val`s. There is no remote switch. Each screen ships by Android
  sideloading and an iOS TestFlight build.
- **5 of the 10 redesigned screens are on:** `SETTINGS` (#1154), `LIBRARY` (#1166),
  `ONBOARDING` (#1164), `SEARCH` (#1165) and `BOARDS` (#1168).
- The single flag check is `ScreenFlagsTest` in
  `presentation/src/commonTest/kotlin/com/orbin/presentation/flags/ScreenFlagsTest.kt`. On `main`
  it is named `settingsLibraryOnboardingSearchAndBoardsAreOnAndEveryOtherScreenIsOff`. Every flip PR
  renames it and changes the assertions for the flags that are on after that flip.

| Flag | Value on `main` | Open PR that turns it on | Notes |
|---|---|---|---|
| `SETTINGS` | `true` | — (merged in #1154) | Device checks still owed (see redesign-handoff.md) |
| `LIBRARY` | `true` | — (merged in #1166) | |
| `ONBOARDING` | `true` | — (merged in #1164) | A new install with nothing followed opens the redesigned first run |
| `SEARCH` | `true` | — (merged in #1165) | |
| `BOARDS` | `true` | — (merged in #1168) | |
| `CATALOG` | `false` | #1169 | Branch is behind `main` and conflicts |
| `FEED` | `false` | none yet | Flip after `CATALOG` lands |
| `MEDIA_VIEWER` | `false` | none yet | Flip after #1161 lands; video is a still plus play badge until the clean-room player (2.4) |
| `IMMERSIVE` | `false` | none yet | Flip after #1161 lands; its video budgets wait on the clean-room player (2.4) |
| `THREAD` | `false` | none yet | Phase 2 thread inventory merged in #1162; iOS inline video waits on the clean-room player, see 3.2 |

## 2. Open PR queue and recommended merge order

At the first snapshot (1:40 PM CT) five PRs were open. Since then #1165 and #1168 merged, in the
recommended order. Three remain open: #1169, #1161 and #1170.

| PR | Title | Head branch | Head SHA | State at 5:00 PM CT | Relation to `main` |
|---|---|---|---|---|---|
| [#1165](https://github.com/Defuuls/Orbin/pull/1165) | Turn on the redesigned Search screen | `cursor/search-flag-flip` | — | **Merged** 1:59 PM CT | — |
| [#1168](https://github.com/Defuuls/Orbin/pull/1168) | Turn on the redesigned Boards screen | `cursor/boards-flag-flip` | — | **Merged** 2:19 PM CT | — |
| [#1169](https://github.com/Defuuls/Orbin/pull/1169) | Turn on the redesigned catalog | `cursor/catalog-flag-flip` | `265850200` | Open, draft | Behind `main`; **conflicts** in `ScreenFlags.kt`, `ScreenFlagsTest.kt`, `CHANGELOG.md`, `docs/redesign-plan.md`, `iosApp/OrbinUITests/StartupSmokeTests.swift` |
| [#1161](https://github.com/Defuuls/Orbin/pull/1161) | Fix media viewer and immersive chrome before the flag flip | `cursor/viewer-immersive-preflip-45a1` | `aeea3b805` | Open, ready for review; design review passed on this head | Behind `main`; **conflicts** in `app-ios/.../RedesignThread.kt`, `presentation/.../thread/ThreadViewModel.kt`, `ThreadViewModelTest.kt` (all from #1162) |
| [#1170](https://github.com/Defuuls/Orbin/pull/1170) | Replace kotlin-inject SharedGraph with manual wiring | `cursor/phase4-shared-graph-manual-di` | `a551be22b` | Open, draft | Behind `main`, but **merges cleanly** |

Conflict lists were checked with `git merge-tree` against `65a9e6c0`. Check states change constantly. Re-read them on the PR before acting.

### 2.1 Flag-flip cascade

Recommended order: **#1165 (Search) → #1168 (Boards) → #1169 (Catalog)**. The first two are done,
in that order, so **#1169 is next**.

- **#1165 Search.** Merged 1:59 PM CT. `SEARCH = true` on `main`.
- **#1168 Boards.** Merged 2:19 PM CT. `BOARDS = true` on `main`.
- **#1169 Catalog.** Merge `origin/main` into the branch. Resolve the conflicts so the result keeps
  every flag already on in `main` (`SETTINGS`, `LIBRARY`, `ONBOARDING`, `SEARCH`, `BOARDS`), adds
  `CATALOG = true`, and leaves the rest off. The branch was cut before most of those flips, so its
  `ScreenFlags` has them off: do not let a conflict resolution turn any of them back off. Update
  `ScreenFlagsTest` to assert exactly that set, and keep both sides' entries in `CHANGELOG.md` and
  `docs/redesign-plan.md`. Also resolve the `StartupSmokeTests.swift` conflict carefully. The catalog branch rewrote
  `testFirstLaunchFillsHomeOnceABoardIsStarred` to star `/3/` in the catalog cover
  (`catalog-star`), and its version predates the onboarding flip. On `main`, that test first goes
  through the redesigned first run when `ONBOARDING` is on. Keep the onboarding path, and make the
  fallback path (flag off) use the catalog cover's star, as the catalog branch intends. The PR
  description also says the iOS board-tap path from Boards into the catalog depends on the Boards
  flip, which is now on `main`.

Each flag flip is one PR per screen, on both apps. The old screen stays in the app as the
fallback until Phase 4.

### 2.2 Other open PRs

- **#1161 Media viewer and immersive pre-flip fixes.** Ready for review, not a flag flip:
  `MEDIA_VIEWER` and `IMMERSIVE` stay `false`. It fixes viewer and immersive chrome (file name and
  page-count clearance, caption gap at 600 dp, text-only and audio-only card clearance under Close,
  spoiler eye colour, layout-sheet glyph), syncs spoiler reveals between the thread and the viewer,
  and wires the iOS hosts (`HostedMediaViewer`, shared immersive pager in the posts tab). Video
  stays a still plus a play badge that opens the existing player. It updates the media viewer and
  immersive Roborazzi goldens. Merge `origin/main` in and resolve the three thread-file conflicts
  from #1162 without dropping either side's behaviour, then wait for all checks, including both
  iOS app jobs. It can land in parallel with the flag cascade. **It must land before the
  `MEDIA_VIEWER` and `IMMERSIVE` flips**, and at 5:00 PM CT it still conflicts with `main` in those
  three thread files (checked with `git merge-tree`). It does not add real playback; that comes
  from the clean-room track (2.4).
- **#1170 Phase 4 prep: `SharedGraph` manual DI.** Replaces the kotlin-inject component in
  `core/graph/.../SharedGraph.kt` with explicit constructor wiring, keeps `createSharedGraph`'s
  signature, removes the KSP plugin from `:core:graph` and the kotlin-inject entries from
  `gradle/libs.versions.toml`. It merges cleanly with `main`, so it can land whenever its checks,
  including both iOS app jobs, are green. It does not remove Hilt.

### 2.3 In flight, not yet a PR: Phase 3 iPad and desktop

Remaining Phase 3 work, not opened as a PR at snapshot time:

- **Catalog keyboard shortcuts.** `j`/`k`, `⌘R`/`Ctrl+R`, `⌘L`/`Ctrl+L` and `Esc` are wired for
  Feed and Thread (`presentation/.../nav/Shortcuts.kt`, #1125). The plan says "The catalog screen
  is not wired to these keys yet", and `CatalogContent.kt` has no key handling on `main`.
- **Two-pane `openBeside` and multi-window state.** `ShortcutStep.Move.openBeside` exists but no
  screen passes `split = true`, so a `j`/`k` move never opens the detail pane beside the list.
  A two-pane host should pass it when `showsTwoPanes` is true (width at least 700 dp and height at
  least 600 dp). Multi-window state must be per window, survive a resize across 700 dp, and fall
  back to the phone layout under 700 × 600. The catalog already draws two panes
  (`OrbinTwoPane`, #1121) and keeps its selection in `rememberSaveable`.

The Phase 3 exit is "verified on an iPad and a foldable; screenshots at every window class".
Gate B in the plan requires that exit before Phase 4 deletes boards, the catalog or the shell.
The iPad sidebar and icon rail (#1163) and the keyboard shortcut groundwork (#1125) are merged.

### 2.4 Clean-room video player track

**Why it exists.** The shipped Android playback (`media/src/main/kotlin/com/orbin/media/video/`)
misses the swipe (300 ms) and memory (flat over 100 swipes) budgets, and two earlier rewrites
(#1090, #1094) were withdrawn because they were not provably independent of the old code. The
replacement is written from [docs/media/video-playback-spec.md](docs/media/video-playback-spec.md)
alone. That spec is the only design source. Real video in the redesigned viewer, immersive and
thread screens comes from this track and nowhere else.

#### 2.4.1 Status at 5:00 PM CT

| Step | What | State |
|---|---|---|
| PR0a | Server characterization (CH) scenarios and the old server's recording | **Merged**, [#1139](https://github.com/Defuuls/Orbin/pull/1139) |
| PR0b | Player CH scenarios; CH-01, CH-02, CH-03 and CH-09 recordings of the old player | **Merged**, [#1142](https://github.com/Defuuls/Orbin/pull/1142) |
| PR0c | Bench scripts write the CH-17 recording; device runbook for the hand-recorded CH items | **Merged**, [#1144](https://github.com/Defuuls/Orbin/pull/1144) |
| Device baselines | CH-04, 05, 11 to 14, 17 and 18 on the shipped app, on a Pixel 10 Pro XL, an iPhone with ProMotion and an iPad | **Owed by the owner** (needs their devices). Follow [qa/video-characterization/device-runbook.md](qa/video-characterization/device-runbook.md) |
| PR1 | Shared playback core: new `:playback` module with the state model, fail clocks, pool arbitration, 429 countdown and preload set, all on virtual time | **Open as draft [#1173](https://github.com/Defuuls/Orbin/pull/1173)** (branch `claude/project-thread-yy7ykt`). 69 tests, about 99% line coverage, ktlint, detekt and architecture checks clean locally. Closes spec items T1, T2, T4, T5, T7, T8, T10, T38, T41, T42, T53, T55. The iOS compile runs only in CI, so wait for both iOS app jobs |
| PR2 to PR8 | See 2.4.3 | Not started |

Nothing from this track is left unpushed: everything is on `main` or in #1173. Items T3, T6, T27,
T28 and T43 were deliberately left open by PR1 because they depend on the server or app wiring in
later PRs. `claude/*` branches are not yours to push to (section 4): to change #1173, ask the
owner, or open a follow-up branch from it.

The CH recordings of the old code are in [qa/video-characterization/](qa/video-characterization/)
(see its README for the format). `qa/video-characterization/trace-pending.txt` lists spec items
with no test yet; `scripts/video_spec_trace.py` checks it. That list may only shrink, and it must be
empty before PR8.

#### 2.4.2 Clean-room rules (do not break these)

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

#### 2.4.3 Approved plan (PR0 to PR8)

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
2. **PR1** Shared core and pool. Draft [#1173](https://github.com/Defuuls/Orbin/pull/1173).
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

#### 2.4.4 How this track meets the redesign track

- **#1161 must land before the `MEDIA_VIEWER` and `IMMERSIVE` flips.** It currently conflicts with
  `main` in three thread files (2.2). It keeps video as a still plus a play badge.
- `MEDIA_VIEWER` and `IMMERSIVE` can flip before the player is ready, with the still-plus-badge
  interim. Their video controls and the immersive exit budgets wait for PR6 and PR7.
- The `THREAD` flip's iOS inline video waits for PR5 and PR6, unless the owner accepts the interim
  (see 3.2).
- PR1 to PR5 touch no redesign screen, so they can proceed in parallel with sections 3.1 and 3.2.

## 3. Remaining work, in execution order

### 3.1 Finish the open PR queue

1. ~~#1165 Search~~: merged.
2. ~~#1168 Boards~~: merged.
3. #1169 Catalog: merge `origin/main` in, resolve conflicts keeping all on-flags, checks green →
   ready → merge (merge commit). **Next.**
4. #1161 Media viewer and immersive pre-flip: merge `origin/main` in, resolve the three thread
   conflicts, checks green → merge. Any time relative to step 3, but before the `MEDIA_VIEWER` and
   `IMMERSIVE` flips.
5. #1170 `SharedGraph` manual DI: checks green → ready → merge. Any time.
6. Phase 3 catalog shortcuts, `openBeside` and multi-window state: finish, open a PR, merge.

To bring a branch up to date, always merge `origin/main` into it and push normally:

```bash
git checkout <branch>
git fetch origin
git merge origin/main
# resolve conflicts, keeping every flag that is already true on main
git push origin <branch>
```

### 3.2 Flip the remaining four `ScreenFlags` (one PR per screen)

For each flip PR:

- Change only that screen's constant to `true`. Keep every flag already on.
- Update `ScreenFlagsTest` (name and assertions) to the exact set of flags on after the flip.
- Update `docs/redesign-plan.md` and add a release note under `[Unreleased]` in `CHANGELOG.md`.
- Before opening, run the unit and host suites with the flag on and list every test whose result
  changes, as the earlier flip PRs did.
- Check the iOS UI tests. `StartupSmokeTests` and `SettingsSmokeTests` in `iosApp/OrbinUITests/`
  tap and look for labels that can change with a flag. The onboarding flip (#1164) and the catalog
  flip (#1169) both changed `testFirstLaunchFillsHomeOnceABoardIsStarred`. Swift compiles and runs
  only in the macOS CI jobs, so a smoke-test break shows up there.
- Put the Android sideload and iOS TestFlight device checklist in the PR body, unchecked.

Order and per-screen notes:

1. **`FEED`.** Ready once `CATALOG` is on `main`. No video blocker. Android reads it in
   `OrbinNavHost.kt`; iOS in `app-ios/.../FeedHost.kt` (`feedScreenEnabled()`). Feed owns the Home
   root tab, so check whether this flip should also move Home in `IOS_ROOT_FLAGS` onto
   `ScreenFlags.FEED`, as the plan's Phase 2 note describes for root-tab screens.
2. **`MEDIA_VIEWER`.** Unblocked once #1161 is merged. Video stays a still frame plus a play badge
   that opens the existing player until the clean-room player (2.4) reaches PR6. Do not add
   playback inside a flip PR: real playback comes only from the clean-room track, under its rules.
3. **`IMMERSIVE`.** Unblocked once #1161 is merged. Same video note: still frame plus play badge.
   The immersive exit budgets (next video within 300 ms of a swipe, flat memory over 100 swipes)
   depend on real video playback and stay open until the clean-room player's PR7 measures them.
4. **`THREAD`.** The Phase 2 thread inventory landed in #1162. The plan currently says turning
   `ScreenFlags.THREAD` on "still needs an iOS inline player" and that "the flag stays off until
   the iOS player exists". Android already plays inline video with the existing player; on iOS the
   thread keeps the thumbnail. Decide with the owner whether the flip may ship with iOS video as a
   still plus a play badge, the same interim behaviour as the viewer and immersive screens, or
   must wait for the iOS inline player, which comes from the clean-room track (PR5 and PR6 in
   2.4.3). Record the decision in the flip PR.

### 3.3 Hardware smoke verification gate (before any Phase 4 deletion)

- Distribution is **Android sideloading and iOS TestFlight only**. There is no Play Store or App
  Store review gate.
- After all 10 flags are `true` on `main`, build a sideload APK and a TestFlight build and check
  every redesigned screen on a phone, an iPad and a foldable where available. Each flip PR lists
  its own device checklist; the Settings checks still owed are listed in
  [docs/redesign-handoff.md](docs/redesign-handoff.md).
- Gate A: a screen's old code is deleted only after its flag has shipped. Gate B: deleting boards,
  the catalog or the shell also waits for the Phase 3 exit on a real iPad and a foldable.

### 3.4 Phase 4 final cleanup

Only after all 10 flags are `true` on `main` and the smoke gate above has passed:

1. **Decouple remaining legacy imports.** From the plan's deletion checklist: `SearchRoute` stops
   importing `feature.search` (`RetainedSearchBrowser`); `AndroidSettingsServices` stops importing
   `feature.settings` (`BackupService`, `BackupSummary`); `app-ios` stops depending on
   `:core:reader`, and `:core:reader` stops exporting `:ui-next`; `:media` stops depending on
   `:ui-next`; `RedesignThreadHost.swift` stops presenting `NativeMediaViewer`;
   `SharedSearchHost.swift` stops opening `NativeThreadView`.
2. **Remove Hilt and finish manual DI on Android**, building on #1170's `SharedGraph`. Hilt is
   applied in `:app`, `:data`, `:network`, `:media` and `:core:common-android`
   (`orbin.android.hilt`). The redesigned screens already take `AppServices` as a parameter.
3. **Delete legacy modules and code:** `ui-sync`, `ui-next` (moving anything still needed into
   `:ui` first), the old `feature/*` screens, ViewModels and Hilt modules, the SwiftUI reader
   (`iosApp/Orbin/NativeReader`) and the `app-ios` presenters, the iOS hosted mode
   (`IOS_ROOT_FLAGS`, `HostedReaderTabs`, `ExistingReaderTabs`, `ExistingTabsHost`), the old
   `Route.Sites` path, and finally `ScreenFlags` itself. Update the repo checks that name deleted
   modules (`scripts/validate_architecture.py`, `scripts/token_literals.py`,
   `scripts/violet_role_parity.py`, `scripts/material_control_colors.py`,
   `scripts/old_design_references.py`), regenerate baseline profiles, and update docs. The full
   list is "Deletion checklist (Phase 4)" in [docs/redesign-plan.md](docs/redesign-plan.md).

## 4. Repo and workflow rules

- **Merge with merge commits only** (`merge_method: "merge"`). Never squash or rebase a PR.
  `CONTRIBUTING.md` says squash-merge is preferred, but the redesign delivery process in
  `docs/redesign-plan.md` requires merge commits, and every redesign PR on `main` is a merge commit.
- **Never force-push. Never rebase** a shared branch. Bring branches up to date by merging
  `origin/main` into them.
- **Never delete remote branches** without the owner's approval.
- **Never push to `claude/*` branches.**
- Work on draft PRs. Merge only when the owner asks, and only when every check is green,
  including `iOS app (simulator)` and `iOS app (Release archive)`.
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
  budgets, and the only design source for the clean-room player (2.4). Video playback is not built
  as part of the flag flips.
- [qa/video-characterization/](qa/video-characterization/): CH recordings of the old playback, the
  recording format, and the device runbook.
- [CONTRIBUTING.md](CONTRIBUTING.md), [docs/development-setup.md](docs/development-setup.md),
  [docs/ios.md](docs/ios.md).
