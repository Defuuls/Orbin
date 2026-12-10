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
  thread on both platforms; saving joins it with the media viewer. The iOS Compose root exists
  behind `ComposeRootSwitch`, which is off, and hosts the old reader for every tab. It goes on after
  the iPhone and iPad check and the cold-start measurement in the plan's Phase 1 section. Each
  Phase 2 screen PR then moves its tab into the root (`IOS_ROOT_FLAGS`).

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
