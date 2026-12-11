# Handoff: redesign remaining work

Written Friday, December 11, 2026 (about 1:40 PM CT) for whoever picks up the rest of the
[redesign plan](docs/redesign-plan.md). It records what is on `main`, what is open, and what is
left, in the order to do it. The plan, [docs/redesign-handoff.md](docs/redesign-handoff.md) and the
design-system notes in [docs/design-system/](docs/design-system/) still hold. Where this file and
the plan disagree about current state, check the code: this file is a snapshot, and the PR queue
moves several times a day.

**Before doing anything, re-read the live state:**

```bash
git fetch origin
git log --oneline -1 origin/main
cat presentation/src/commonMain/kotlin/com/orbin/presentation/flags/ScreenFlags.kt
gh pr list --repo Defuuls/Orbin --state open   # or the GitHub UI
```

## 1. Snapshot and current state on `main`

- `main` is at `e7d718e0d` (`e7d718e0dfc5fa51adae345bda56fa94a63bfe8a`, "Merge pull request #1162",
  merged 1:35 PM CT on Dec 11, 2026). The commit before it merged the onboarding flag flip (#1164).
- The flags live in `presentation/src/commonMain/kotlin/com/orbin/presentation/flags/ScreenFlags.kt`.
  They are compile-time `const val`s. There is no remote switch. Each screen ships by Android
  sideloading and an iOS TestFlight build.
- **3 of the 10 redesigned screens are on:** `SETTINGS` (#1154), `LIBRARY` (#1166) and
  `ONBOARDING` (#1164).
- The single flag check is `ScreenFlagsTest` in
  `presentation/src/commonTest/kotlin/com/orbin/presentation/flags/ScreenFlagsTest.kt`. On `main`
  it is named `settingsLibraryAndOnboardingAreOnAndEveryOtherScreenIsOff`. Every flip PR renames it
  and changes the assertions for the flags that are on after that flip.

| Flag | Value on `main` | Open PR that turns it on | Notes |
|---|---|---|---|
| `SETTINGS` | `true` | — (merged in #1154) | Device checks still owed (see redesign-handoff.md) |
| `LIBRARY` | `true` | — (merged in #1166) | |
| `ONBOARDING` | `true` | — (merged in #1164) | A new install with nothing followed opens the redesigned first run |
| `SEARCH` | `false` | #1165 | Branch contains current `main` |
| `BOARDS` | `false` | #1168 | Branch is behind `main` and conflicts |
| `CATALOG` | `false` | #1169 | Branch is behind `main` and conflicts |
| `FEED` | `false` | none yet | Flip after `CATALOG` lands |
| `MEDIA_VIEWER` | `false` | none yet | Flip after #1161 lands |
| `IMMERSIVE` | `false` | none yet | Flip after #1161 lands |
| `THREAD` | `false` | none yet | Phase 2 thread inventory merged in #1162; see the video note in 3.2 |

## 2. Open PR queue and recommended merge order

Five PRs are open. None of them is merged yet.

| PR | Title | Head branch | Head SHA | Draft? | Relation to `main` | Checks at snapshot time |
|---|---|---|---|---|---|---|
| [#1165](https://github.com/Defuuls/Orbin/pull/1165) | Turn on the redesigned Search screen | `cursor/search-flag-flip` | `4d8b7a4c9` | draft | Up to date with `main` (contains `e7d718e0d`), merges cleanly | Re-running after `origin/main` was merged in at 1:38 PM CT; all queued or in progress |
| [#1168](https://github.com/Defuuls/Orbin/pull/1168) | Turn on the redesigned Boards screen | `cursor/boards-flag-flip` | `58c8a9ff8` | draft | 19 commits behind; **conflicts** with `main` in `ScreenFlags.kt`, `ScreenFlagsTest.kt`, `CHANGELOG.md`, `docs/redesign-plan.md` | All 11 green on this old head, including both iOS app jobs. Those results do not carry over after `main` is merged in |
| [#1169](https://github.com/Defuuls/Orbin/pull/1169) | Turn on the redesigned catalog | `cursor/catalog-flag-flip` | `265850200` | draft | 17 commits behind; **conflicts** with `main` in `ScreenFlags.kt`, `ScreenFlagsTest.kt`, `docs/redesign-plan.md`, `iosApp/OrbinUITests/StartupSmokeTests.swift` | Running: `Shared code (iOS targets)`, `submit-gradle`, `Analyze (actions)` green; others in progress or queued; both iOS app jobs queued |
| [#1161](https://github.com/Defuuls/Orbin/pull/1161) | Fix media viewer and immersive chrome before the flag flip | `cursor/viewer-immersive-preflip-45a1` | `aeea3b805` | ready | 15 commits behind; **conflicts** with `main` in `app-ios/.../RedesignThread.kt`, `presentation/.../thread/ThreadViewModel.kt`, `ThreadViewModelTest.kt` (from #1162) | 10 of 10 non-iOS-app checks green, including `Verify screenshots`; `iOS app (Release archive)` in progress; `iOS app (simulator)` queued. Design review passed on this head |
| [#1170](https://github.com/Defuuls/Orbin/pull/1170) | Replace kotlin-inject SharedGraph with manual wiring | `cursor/phase4-shared-graph-manual-di` | `a551be22b` | draft | 19 commits behind, but **merges cleanly** with `main` | 10 of 10 non-iOS-app checks green, including `Verify screenshots`; `iOS app (Release archive)` in progress; `iOS app (simulator)` queued |

Check states change constantly. Re-read them on the PR before acting.

### 2.1 Flag-flip cascade

Recommended order: **#1165 (Search) → #1168 (Boards) → #1169 (Catalog)**.

- **#1165 Search.** Already contains current `main`. Wait for its checks, including both iOS app
  jobs, to go green, then mark it ready and merge. It sets `SEARCH = true` and keeps `SETTINGS`,
  `LIBRARY` and `ONBOARDING` on. It also changes one comment in `StartupSmokeTests.swift`.
- **#1168 Boards.** Merge `origin/main` into the branch (after #1165 lands, so Search stays on).
  Resolve the conflicts so the result keeps every flag already on in `main`, adds `BOARDS = true`,
  and leaves the rest off. Update `ScreenFlagsTest` to assert exactly that set. The branch's
  current `ScreenFlags` still has `LIBRARY`, `SEARCH` and `ONBOARDING` off, because it was cut
  before those flips. Do not let a conflict resolution turn any of them back off.
- **#1169 Catalog.** Same procedure after #1168 lands. Also resolve the
  `StartupSmokeTests.swift` conflict carefully. The catalog branch rewrote
  `testFirstLaunchFillsHomeOnceABoardIsStarred` to star `/3/` in the catalog cover
  (`catalog-star`), and its version predates the onboarding flip. On `main`, that test first goes
  through the redesigned first run when `ONBOARDING` is on. Keep the onboarding path, and make the
  fallback path (flag off) use the catalog cover's star, as the catalog branch intends. The PR
  description also says the iOS board-tap path from Boards into the catalog depends on the Boards
  flip, which is one more reason to land #1168 first.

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
  iOS app jobs. It can land in parallel with the flag cascade; it must land before the
  `MEDIA_VIEWER` and `IMMERSIVE` flips.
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

## 3. Remaining work, in execution order

### 3.1 Finish the open PR queue

1. #1165 Search: checks green → ready → merge (merge commit).
2. #1168 Boards: merge `origin/main` in, resolve conflicts keeping all on-flags, checks green →
   ready → merge.
3. #1169 Catalog: same, after #1168.
4. #1161 Media viewer and immersive pre-flip: merge `origin/main` in, resolve the thread
   conflicts, checks green → merge. Any time relative to steps 1–3.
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
   that opens the existing player until the separate video playback integration is ready. Do not
   build video playback from `docs/media/video-playback-spec.md`.
3. **`IMMERSIVE`.** Unblocked once #1161 is merged. Same video note: still frame plus play badge.
   The immersive exit budgets (next video within 300 ms of a swipe, flat memory over 100 swipes)
   depend on real video playback and stay open until then.
4. **`THREAD`.** The Phase 2 thread inventory landed in #1162. The plan currently says turning
   `ScreenFlags.THREAD` on "still needs an iOS inline player" and that "the flag stays off until
   the iOS player exists". Android already plays inline video with the existing player; on iOS the
   thread keeps the thumbnail. Decide with the owner whether the flip may ship with iOS video as a
   still plus a play badge, the same interim behaviour as the viewer and immersive screens, or
   must wait for the iOS inline player. Record the decision in the flip PR.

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

The iOS workflow runs only when a push touches iOS-relevant paths (`app-ios/**`, `iosApp/**`,
`ui/**`, `presentation/**`, `CHANGELOG.md` and others listed in `ios.yml`). A docs-only PR does not
run it.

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
  budgets. Video playback is not built as part of the flag flips.
- [CONTRIBUTING.md](CONTRIBUTING.md), [docs/development-setup.md](docs/development-setup.md),
  [docs/ios.md](docs/ios.md).
