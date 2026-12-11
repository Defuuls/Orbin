# Redesign handoff

Written December 2026. It hands Phases 1 to 4 of the [redesign plan](redesign-plan.md) to a new
owner. The plan, its decisions (A1–A4, C1–C4, T1–T4, P1–P4) and its delivery process still hold;
this note only adds what changed since the plan was written and where other work runs alongside.

## Where things stand

- **Phase 0 is done.** The spike was PR #1076 on `claude/jolly-lamport-910r0u`. It is closed and was
  not merged. Its code and measurements are kept in the tag
  `archive/claude/jolly-lamport-910r0u` (commit `8dd5fd49`). Its results and the decision to use one
  Compose UI on iOS too are in the plan under Phase 0.
- **Phase 1 is in progress.** `:presentation` (#1083) and `:ui` (#1084) are on `main`. The
  Android shell now gives the redesigned screens one `AppServices` with no Hilt in them.
  `:platform` has the share sheet and the clipboard, used by the old screens and the redesigned
  thread on both platforms; saving joins it with the media viewer. The iOS Compose root is the
  app's only interface and hosts the old reader for every tab; the Labs trial is gone. Each
  Phase 2 screen PR moves its tab into the root (`IOS_ROOT_FLAGS`).

## Settings flag flip: approved plan, what's done, what's left

The Settings flip (`ScreenFlags.SETTINGS`, Phase 2 step 8) went through the full review (architecture,
code, tests, performance). These decisions are approved; build on them rather than reopening them.

| # | Decision |
|---|---|
| 1A | The flip also turns the whole app Violet, as designed. The stored accent, custom colour and dynamic colour stay stored, so a rollback brings them back. Say so in the release notes. |
| 2A | `ScreenFlags` stay compile-time constants. Roll out with a Play staged rollout (10% → 50% → 100%) and a TestFlight round before the App Store. No remote kill switch. |
| 3A | An iOS UI smoke test opens the new Settings before the flip. |
| 4A | The two unticked Settings inventory rows ("Filtering PR 2" and the saved/shared theme rows) are ticked in the flip PR only after a device check, with what was checked. |
| 5A | Android History is reachable only through Settings once the flag flips (the old Library has no History). Add a link-row kind to `SettingsCatalog`, delivered through `HandleRequests`, with an Android-only History row until Library flips. |
| 6A | Help (the wiki) and the GitHub project link go in About on both platforms, through the same link rows, the link policy and Strict DNS. |
| 7 | No change: the flag is read in ten places, which is fine. |
| 8A | One flag check, in `ScreenFlagsTest`: SETTINGS on, every other flag off. Delete `SettingsViewModelTest.theFlagStaysOff`. |
| 9A | Tests whose result depends on the flag pass `redesign` explicitly, and the important ones run both ways. Before the flip PR, run the whole suite with the flag on and off and list every test whose result changes. |
| 10A | Shared tests for which link rows each platform shows; an Android instrumentation test that opens Settings → History; the iOS smoke test checks iOS-only rows are present, Android-only rows absent, and Help goes to the in-app browser. |
| 11A | One shared test: with an accent, custom colour and dynamic colour saved, run every action on the new Settings plus a theme import, then check those three values are unchanged. |
| 12A | iOS clear-activity parity. **Done in #1143.** |
| 13A | One signpost around the first draw of Settings on iOS, read in TestFlight. Only if the first open takes more than about 300 ms, come back with options (no pre-warming without numbers). |
| 14A | Add `SettingsIntent.Appeared`, sent by both platforms, which re-measures cache sizes. The iOS model stays a process-lifetime singleton (`settingsModel` in `SettingsHost.kt`). |
| 15 | No change: rebuilding the catalog per keystroke costs microseconds. |
| 16 | **Decided** by the CEO in the owner's absence: drop the iOS App Icon page; add an iOS-only row only when alternate icons ship. |
| 17A | iOS has one interface: the Compose root, with no opt-in. **Done in #1145.** |

### Done

- **#1143** iOS "Clear local activity" in the new Settings clears what the old screen cleared (image caches, video and web data, hidden and selected threads). `IosSettingsServices` is now in `app-ios` commonMain behind a `ReaderCleanup`. The three cache rows are Android-only. `SettingsPlatformServicesTest.iosRowsReachOnlyTheServicesIosProvides` pins which services iOS rows reach, split into implemented and deliberately idle: a new iOS row that lands on a do-nothing `SettingsServices` default fails it.
- **#1145** The Compose root is iOS's only interface. The Labs trial and `ComposeRootSwitch` are gone; `RootChoice` lets debug and device-perf builds open the existing root with `-OrbinExistingRoot YES`, only for cold-start comparisons. `StartupSmokeTests.testRootColdStartIsNoSlowerThanTheExistingRoot` compares the two on the iPhone simulator in CI.
- **#1149** iOS Settings smoke test (3A, 10A). Debug and test builds honour `-OrbinSettingsRedesign YES`; release builds ignore it. iPhone and iPad open Settings and check the screen draws, iCloud rows are present, and updates, cache rows and History are absent. Help opens in the app.
- **#1151** Link rows (5A, 6A, 10A). History on Android, Help and GitHub on both platforms, through `HandleRequests`.
- **#1150** Pre-flip Design. 1 dp `accent.mark` border on the light-mode active tab pill, tab labels ellipsize at the largest font, re-recorded `root_*` goldens.
- **#1152** If the Compose root's previous launch never drew its first frame, or the first frame misses 15 seconds, that launch opens the existing root; a second miss in a row keeps every later launch on the existing root until the app build changes, and a draw inside the limit resets the count.
- **#1152** The selected root tab is stored in the user defaults and restored on the next launch, unless the stored name is not a tab the root can draw under `IOS_ROOT_FLAGS`, in which case the root opens on Home.
- **#1154** Settings flag flip. `ScreenFlags.SETTINGS` is on. The other screen flags stay off. One flag check lives in `ScreenFlagsTest`. `SettingsIntent.Appeared` re-measures cache sizes on both platforms; the iOS model stays the process-lifetime `settingsModel`. `SettingsFirstDraw` is the iOS signpost around the first draw, for TestFlight, with no pre-warming. The release-note copy (1A) is in `CHANGELOG.md`. The two inventory rows stay unticked until a device check (4A). A stored Settings tab is restored: `IOS_ROOT_FLAGS` still hosts Settings as an existing tab, so #1152 keeps it, and the existing reader draws the redesigned screen. `RootTabs` restores that stored tab as the redesigned screen when the flag is on.

### Left

No further code PR in this sequence. Still to do on a device, not in a PR:

- Tick "Filtering PR 2" and the saved/shared theme rows only after a device check, and write down what was checked (4A).
- Read `SettingsFirstDraw` in TestFlight (13A). Only if the first open takes more than about 300 ms, come back with options. No pre-warming without numbers.
- Roll out with Play at 10%, then 50%, then 100%, and a TestFlight round before the App Store (2A). No remote kill switch.

### Open risks to check first

- **#1145 was merged before its iOS jobs finished.** Check "iOS app (Release archive)" and "iOS app (simulator)" on main at `1eca342f` before anything else. That PR's Swift was never compiled before the merge. Don't cut a TestFlight or App Store build from main until both pass.
- **The cold-start allowance is a guess.** The comparison allows the root's median to exceed the existing root's by 25% plus 0.4 s (`coldStartRatioAllowed`, `coldStartSlackSeconds` in `StartupSmokeTests.swift`). Change it only with a run's numbers (the `ios-cold-start-comparison` attachment), and say why in the PR.
- **The iPad step can fail to find its simulator.** On #1143, "Compose root on iPad" failed before any test ran: `xcodebuild` reported "Unable to find a device matching the provided destination specifier" right after `simctl bootstatus` showed the iPad booted. If it happens twice, fix the workflow (for example, wait for `xcodebuild -showdestinations` to list the UDID) rather than re-running.
- **Theme files after the flip.** With the flag on, shared theme files leave out the accent lines. Older builds reject those shorter files rather than misreading them (`ThemeText` needs eight lines). That's safe, but say so in the release notes.
- **The guard's iOS list isn't checked against the class.** `IOS_PROVIDED` in `SettingsPlatformServicesTest` is written out by hand; a change to `IosSettingsServices` must update it.
- **The 15 second first-frame limit is unmeasured on a device,** and the in-process swap back to the existing root, lock cover included, is compiled only by the macOS jobs.
- The 15 second timeout swaps the child inside `ComposePresentationHost` during the same launch only when no Compose frame has drawn, so the screen is blank and nothing visible is replaced; a late frame after that swap is ignored, the lock cover still follows the reader and the host, and two consecutive missed launches keep every later launch on the existing root until the app build changes.
- **A stored tab whose screen flag is on is ignored** when that flag is on in the flags the root is given, because `IosRoot` still has no redesigned screen of its own. Settings is not in that position: `IOS_ROOT_FLAGS` leaves it as an existing tab, so a stored Settings tab is restored and the existing reader draws the redesigned screen. A later PR that sets `IOS_ROOT_FLAGS.settings` must draw that screen in the root and keep restoring the stored tab.

### How this work was run

- Review in four sections (architecture, code, tests, performance), with options, effort, risk and a recommendation for each issue, and a pause for approval after each. A design problem found mid-implementation goes back to the owner with options. It's never quietly picked.
- Draft PRs, merge commits only, no force-push or rebase. Merge only on the owner's ask, and only when every check is green. At most one re-run per failed job. Never skip or quarantine a test.
- There's no Mac. Swift is compiled and tested only by the macOS CI jobs, and device checks happen in TestFlight.

## Owed from Phase 0

Two immersive-scroll budgets from P1 were not captured in the spike's final round:

- the next video starting within 300 ms of a swipe on Wi-Fi;
- memory staying flat across 100 swipes.

Earlier rounds missed both because of the spike's own setup: videos were prepared only one page
ahead, WebM was converted on the device with no limit, and the image cache was sized at a quarter
of RAM. Both have to be measured again on the real screens, on the same devices: an iPhone with
ProMotion, an iPad, and a Pixel 10 Pro XL. The real immersive screen is Phase 2 step 4, so the
measurement is that step's exit, not Phase 1's. Both now live in the
[video playback specification](media/video-playback-spec.md) under **Budgets**, with what Phase 0
got wrong written in as forbidden outcomes, and are measured by its acceptance test CH-17.

## New since the plan: Your sites

Engines PR 4a (#1080, merged) added a page for adding an image board by its address, on both
platforms. It sits in Settings, so it belongs to **Phase 2 step 8 (Settings)**.

| Piece | Where |
|---|---|
| Shared logic and messages (`SiteListModel`, `SiteListMessages`) | `domain/src/commonMain/kotlin/com/orbin/domain/sites/SiteListModel.kt` |
| Adding a site (address rules, detection, saving) | `domain/src/commonMain/kotlin/com/orbin/domain/sites/AddSiteUseCase.kt` |
| Android screen and Hilt ViewModel | `feature/settings/src/main/kotlin/com/orbin/feature/settings/sites/` |
| Android route and Settings row | `Route.Sites` in `app`; the `sites` destination in `ui-next`'s Settings directory |
| iOS bridge | `app-ios/src/iosMain/kotlin/com/orbin/ios/NativeSitesController.kt`, `app-ios/src/commonMain/kotlin/com/orbin/ios/NativeSites.kt` |
| iOS screen | `iosApp/Orbin/NativeReader/NativeSitesSettingsPage.swift`, linked from `NativeSettingsView` in `NativeRootView.swift` |

What this means for the redesign:

- **Phase 2, Settings:** `SiteListModel` already holds the page's state and actions. It can back
  the new ViewModel directly, or the ViewModel can wrap it. Its tests (`SiteListModelTest`) are the
  characterization tests to port (T4). The new screen's copy is in `:ui` Compose resources.
  `SiteListMessages` stays for the flag-off Android and iOS pages until Phase 4 deletes them.
- **Phase 4, deletion:** add these to the checklist: the Android `sites/` screen and its Hilt
  ViewModel, `Route.Sites`, the `NativeSites*` bridge and its host test, and the Swift page.
  Remove the bridge's `AppGraph` exposures only if nothing else uses them.
- **Behaviour that must carry over:**
  - only one add runs at a time;
  - the reader picks an engine only when detection offers more than one;
  - removing a site keeps its bookmarks and history, and the page offers **Add again**;
  - a site the reader can't read (an engine this build lacks) is listed as unreadable, not hidden.

## Work running alongside: engines

The engines work adds an engine per PR: 4b jschan (draft #1081), then 4c FoolFuuka, 4d Makaba and
Futaba, and 4e the HTML-only engines. Most of it stays in `provider/*` and detection, which the
redesign doesn't touch. The overlaps:

- **`core/graph/.../SharedGraph.kt`.** Each engine adds one branch to the `when (engine)` that
  builds a user site's provider. Phase 1 makes `SharedGraph` the only composition root and changes
  much more of it. To keep conflicts small, engine PRs change only that one branch, and both sides
  merge `main` in rather than rebasing.
- **`EngineKind` and the engine names in `SiteListMessages`.** Engine PRs add entries, and the
  engine-choice list on the site page grows with them. A new Settings screen should read the
  choices from `SiteListState`, not list engines itself.
- **Live site list.** Every screen that shows sites now follows `ProviderRegistry.providers`, a
  `StateFlow`, and loads several sites at once through `FanOut` (`core/common`): at most four at a
  time, each with its own time limit, retrying only the failed ones. New ViewModels should keep
  both rather than read a fixed list of sites.

## Rules that carry over unchanged

The plan's rules stand. Two have changed since it was written, and both apply to every new screen:

- The content filter now runs where site data enters the app (`ContentPolicyProvider` at the
  registry). The permanent child sexual abuse filter can't be turned off and must stay on every
  path.
- `validate_repo.py` checks that every host the app contacts is listed in `PRIVACY.md`, and that
  engine test fixtures carry nothing that points at a person.
