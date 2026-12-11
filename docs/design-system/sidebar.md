# Sidebar and rail

Design spec for the Phase 3 expanded-window chrome: the phone tab bar, the icon-only rail, and the labeled sidebar. Android, iPhone, and iPad share this chrome from `:ui`. The [redesign plan](../redesign-plan.md#phase-3-ipad-and-foldables) holds the window classes, the goldens accepted in the design review of #1124, and the keyboard and hover rules. Design has ruled on the ten questions that page used to leave open. Those rulings are the [Decisions](#decisions) table. The sections below use them.

This page is the design. The composable, the screenshot goldens, and the code changes named in the decisions belong to the implementation PR. See [Out of scope](#out-of-scope).

Tokens already in the system keep the names in the [design system](README.md) and in [`OrbinMetrics`](../../ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinMetrics.kt). A value with no constant yet is a row in [New tokens](#new-tokens). New constants use UPPER_SNAKE, matching `TAB_INDICATOR`.

## Decisions

| # | Decision |
| --- | --- |
| 1 | The selection bar is `OrbinMetrics.SIDEBAR_INDICATOR` (`size.sidebarIndicator`), 3 dp, the same UPPER_SNAKE spelling as `TAB_INDICATOR`. |
| 2 | `OrbinMetrics.RAIL` is 80 dp and never shows labels. `OrbinMetrics.SIDEBAR` is 240 dp from 840 dp up to, and not including, 1200 dp. `OrbinMetrics.SIDEBAR_WIDE` is 280 dp at 1200 dp and wider. `showsTwoPanes` uses the raw window. The panes share the width left after the rail or sidebar. The list keeps its current width rule on that leftover. The detail gets the rest, with a minimum of `OrbinMetrics.DETAIL_MIN` (360 dp). Under 360 dp the content is one pane. The implementation PR makes `OrbinTwoPane` measure the window, not its own box. |
| 3 | List and detail side by side start at 700 by 600. The catalog goldens stay. The labeled sidebar starts at 840. These are two thresholds. The implementation PR corrects the stale comment in `OrbinApp.kt` that treats 840 dp as the split. |
| 4 | The column and the indicator use the start edge, matching iPadOS and Material in RTL. `OrbinAdaptiveNavigation` keeping the rail on the physical left is a bug the implementation PR fixes. |
| 5 | The column is flat `color.ground` with an end hairline. The rounded, translucent `OrbinSideBar` surface is retired from expanded windows. |
| 6 | Hit targets follow the platform minimum through `Modifier.touchTarget()`: 48 dp on Android (`size.touchAndroid`) and 44 dp on iOS (`size.touchIos`). |
| 7 | The selected icon is `color.accentText`. The selected label is `color.text`, matching the tab bar. Selection is the start-edge bar, the icon tint, and the selected semantics. |
| 8 | The favourite heading is the existing `boards_favorites` string, "Favorites". Choosing a favourite selects that row, and Boards is unselected. |
| 9 | Tooltips go on every icon-only button, including the rail items. Hover ships in the Phase 3 sidebar PR. |
| 10 | Rail goldens are only at 700 dp: `rail_dark_700.png`, `rail_light_700.png`, `rail_rtl_700.png`, `rail_large_700.png`. Sidebar goldens are the phone tab bar at 600 dp, the labeled sidebar at 840 and 1024 dp in dark and light, plus `sidebar_rtl_840.png` and `sidebar_large_1024.png`. There are no rail goldens at 840 or 1024. |

## Window classes

The class is chosen from the window's raw width and height in dp. [`showsTwoPanes`](../../ui/src/commonMain/kotlin/com/orbin/ui/chrome/OrbinTwoPane.kt) is that comparison on the raw window: `width >= TWO_PANE_MIN_WIDTH_DP.dp` (700) and `height >= WIDE_SCREEN_MIN_DP.dp` (600), both from [`FeedLayout.kt`](../../core/model/src/commonMain/kotlin/com/orbin/core/model/FeedLayout.kt). Values are not rounded to an Int first. The existing tests stand: 699.6 dp wide stays one pane, 700 dp by 600 dp is two panes, and 1024 dp by 599.9 dp stays one pane. The labeled-sidebar threshold is a separate 840 dp test (`OrbinMetrics.EXPANDED_WINDOW_MIN`). 839.5 dp is still the rail. 840.0 dp is the labeled sidebar when the height is at least 600 dp.

Today `OrbinTwoPane` runs `showsTwoPanes` on its own `BoxWithConstraints` box. The implementation PR measures the window instead, then gives the panes the width that remains after the rail or sidebar. A sidebar placed inside the window must not feed the leftover width back into `showsTwoPanes`.

| Class | Raw window | Chrome |
| --- | --- | --- |
| Phone | Width below 700 dp, or height below 600 dp. `showsTwoPanes` is false. | [`OrbinBottomNav`](../../ui/src/commonMain/kotlin/com/orbin/ui/chrome/OrbinBottomNav.kt), the four tabs. No rail and no sidebar. |
| Rail | Width from 700 dp up to, and not including, 840 dp, and height at least 600 dp. | Icon-only rail, `OrbinMetrics.RAIL` (80 dp). The bottom tab bar is absent. The rail never shows labels. |
| Sidebar | Width at least 840 dp and below 1200 dp, and height at least 600 dp. | Labeled sidebar, `OrbinMetrics.SIDEBAR` (240 dp). The bottom tab bar is absent. |
| Wide sidebar | Width at least 1200 dp, and height at least 600 dp. | Labeled sidebar, `OrbinMetrics.SIDEBAR_WIDE` (280 dp). The bottom tab bar is absent. |

The bottom tab bar is on screen only in the phone class. The rail and the sidebar replace it. That removes today's iPad state, where [`OrbinRoot`](../../ui/src/commonMain/kotlin/com/orbin/ui/root/OrbinRoot.kt) always composes `OrbinBottomNav` and the plan records the phone bar sitting over the old list and thread split.

### Panes

List and detail sit side by side when both of these hold:

1. `showsTwoPanes` is true on the raw window (at least 700 dp wide and 600 dp tall). The catalog goldens at 700 dp stay on this threshold.
2. After the rail or sidebar is subtracted, the detail pane is at least `OrbinMetrics.DETAIL_MIN` (360 dp).

The panes share the width left after the chrome. The list keeps the current [`readerPaneWidths`](../../core/model/src/commonMain/kotlin/com/orbin/core/model/FeedLayout.kt) rule, applied to that leftover rather than to the full window: five twelfths of the leftover after the 1 dp divider, rounded down, capped at 420 dp. The detail pane is the rest. The divider stays 1 dp of `color.hairline`. Both panes stay on `color.surface`. The list is the start pane.

If the detail would be under 360 dp, the content is one pane: the open detail when something is selected, otherwise the list. The rail or sidebar stays. The implementation PR does not call today's `readerPaneWidths` on a leftover under 700 dp, because that function rejects widths below `TWO_PANE_MIN_WIDTH_DP`. The fraction and the 420 dp cap move onto the leftover; the 700 dp check stays on the window.

Worked widths, before safe insets:

| Window | Chrome | Leftover | List | Detail | Content |
| --- | --- | --- | --- | --- | --- |
| 700 dp | Rail, 80 dp | 620 dp | 257 dp | 362 dp | List and detail |
| 840 dp | Sidebar, 240 dp | 600 dp | 249 dp | 350 dp | One pane. Detail is under 360 dp. |
| 1024 dp | Sidebar, 240 dp | 784 dp | 326 dp | 457 dp | List and detail |
| 1200 dp | Sidebar, 280 dp | 920 dp | 382 dp | 537 dp | List and detail |

The labeled sidebar and the two-pane split are separate thresholds. A window can show the labeled sidebar with one content pane, as the 840 dp row does. [`OrbinApp.kt`](../../app/src/main/kotlin/com/orbin/app/OrbinApp.kt) still comments that 840 dp is where the catalog and a thread sit side by side. That comment is corrected in the implementation PR.

## Contents

The rail and the sidebar list the same four destinations as the tab bar, in [`RootTab`](../../presentation/src/commonMain/kotlin/com/orbin/presentation/nav/RootTabs.kt) order:

1. Home
2. Boards
3. Library
4. Settings

Labels are the tab-bar strings: `ui_nav_home`, `ui_nav_boards`, `ui_nav_library`, `ui_nav_settings`. Icons are `OrbinIcons.Home`, `OrbinIcons.Boards`, `OrbinIcons.Library`, and `OrbinIcons.Settings`, at `size.iconDefault` (24 dp). Selecting a destination calls the same `RootTabs.select` the tab bar calls, including the reselect that returns the open tab to its top.

The labeled sidebar then adds a Favorites section. The rail does not. The heading string is `boards_favorites` ("Favorites"). The section is the reader's favourites, the same boards as `BoardSectionKind.Favorites` in [`boardSections`](../../presentation/src/commonMain/kotlin/com/orbin/presentation/boards/BoardDirectory.kt), in that function's `sortedByCode()` order. An empty favourite list omits the section, which is what `boardSections` already does. The heading uses the directory section-header treatment: uppercase, `type.label`, `color.muted`, tracking `OrbinMetrics.SECTION_TRACKING` (0.6), and heading semantics. Each row reuses the directory row's leading tile (`size.leadingIcon`, 32 dp) and the board title.

Choosing a favourite selects that row and opens that board. Boards draws unselected. The four destinations and the favourite rows are one selectable group, so a favourite and a destination are not selected together.

Search is a top-bar action, an `OrbinTopBar` `BarAction` with `OrbinIcons.Search`. It is not a `RootTab`. A restored tab name of `Search` already falls back to Home. Command or Ctrl+L focuses that field through the existing `SearchFocus`. Search is an icon-only button, so it takes a tooltip.

## Selection

The selected item, destination or favourite, matches the tab bar's colours. The sidebar uses a start-edge bar where the tab bar uses a raised pill.

- A bar on the item's start edge, in `color.accentMark` (`scheme.accent.mark`, `#8B5CF6` in light, dark, and AMOLED). The bar is as tall as the item. Its width is `OrbinMetrics.SIDEBAR_INDICATOR` (3 dp). Drawing it does not change the item's measured size, the same rule as the focus ring.
- The icon in `color.accentText` (`#A78BFA` in dark and AMOLED, `#6B28D0` in light).
- The label in `color.text` (`#F3F1FF` in dark and AMOLED, `#15122B` in light).
- The semantics selected state, the same `selectable` selected flag the tab bar sets.

An unselected icon and an unselected label use `color.muted`, matching an inactive tab. Selection is the bar, the icon tint, and the selected trait together. The old orange ramp stays banned. The ramp's values are listed in the redesign plan's old-design check and are not repeated here.

## Surfaces

The rail and the sidebar sit on `color.ground`. A hairline runs the full height of their end edge: `size.divider` (1 dp) in `color.hairline`. That is the same pair the tab bar uses for `ChromeTags.NAV_HAIRLINE` on its top edge (`OrbinMetrics.DIVIDER` and `scheme.hairline`). The column has no shadow and no rounded translucent fill. The old `OrbinSideBar` surface is retired from expanded windows. Content beside the column keeps the surfaces `OrbinTwoPane` already assigns.

The column respects the system safe area and the status bar. It pads the start safe inset, the top inset (`WindowInsets.statusBars`, as `OrbinTopBar` does), and the bottom inset (`WindowInsets.navigationBars`, as `OrbinBottomNav` does). Widths in the decisions table exclude that start inset. The content beside the column does not pad the start inset a second time. The mockup inset tokens (`size.topInsetIos` 54 dp, `size.bottomInsetIos` 34 dp, `size.topInsetAndroid` 32 dp, `size.bottomInsetAndroid` 24 dp) are gallery frames. The running app uses the real insets.

## Hover and focus

Hover fills the item's own bounds with `color.text` (`scheme.text`) at 6% alpha. The alpha is `OrbinMetrics.HOVER_ALPHA` (0.06), so the fill is not a baked hex. The fill does not extend into the hairline or into the next item. Hover ships in the Phase 3 sidebar implementation PR, together with this chrome.

Tooltips go on every icon-only button. That includes the rail items and the top-bar icon buttons, Search among them. A rail tooltip is that destination's tab-bar string, the same string the item already exposes to the screen reader. The labeled sidebar has visible labels on its rows, so those rows have hover and no tooltip.

The focus ring is the existing keyboard ring: a 1.5 dp stroke in `color.accentMark` (`OrbinMetrics.FOCUS_RING`, `scheme.accent.mark`). Sidebar and rail items are edge-to-edge rows, so the stroke is inset by `OrbinMetrics.FOCUS_RING_INSET` (2 dp) via `Modifier.keyboardFocusRing(inside = true)`. Drawing it does not remeasure the item. The ring appears only after a key press (`KeyboardMode`) and clears on pointer or touch. It is keyboard focus. It is separate from the selection bar. The start-edge bar stays for the selected item whether or not the ring is showing.

## Keyboard

Up and Down move within the sidebar or the rail, through its items in order: the four destinations, then the favourite rows when that section is on screen. Moving onto a favourite selects that row and leaves Boards unselected. Up and Down do not move the Feed, Thread, or catalog selection. `j` and `k` move that selection and scroll the focused row into view. On a two-pane window the catalog passes `openBeside`, so the move opens that row in the other pane. A narrower window only moves the ring.

While a text field is focused, Up and Down stay with the field. The shortcut layer already keeps `j`, `k`, and Esc quiet in that case (`TextEntryState`).

Esc closes an open detail pane and only then goes back. That is the existing `dispatchShortcut` order: `ShortcutStep.CloseDetail` when a detail is open, otherwise `ShortcutStep.Back`. The sidebar does not consume Esc ahead of that.

Command or Ctrl+R refreshes. Command or Ctrl+L focuses search. Holding Command on iPad lists the shortcuts, through the existing `ShortcutSlot` overlay. The list includes the sidebar's Up and Down once those keys are handled. Today's `ShortcutTitles` are next, previous, refresh, search, and back (`shortcut_next`, `shortcut_previous`, `shortcut_refresh`, `shortcut_search`, `shortcut_close`).

`Shortcut` does not yet contain Up or Down. Adding them is part of the implementation PR.

## Reading direction

The sidebar, the rail, the start-edge indicator, and the column's padding follow layout direction. In a right-to-left layout the column and the indicator sit on the start edge, which is the right edge. That matches iPadOS and Material. Icons stay as drawn. `OrbinIcons.Home`, `Boards`, `Library`, `Settings`, and `Search` leave `autoMirror` false. The directional icon that already mirrors is `OrbinIcons.Back` (`autoMirror = true`).

`OrbinAdaptiveNavigation` forces LTR on its row and keeps the rail on the physical left, including in RTL (`rtlKeepsTheRailAtThePhysicalLeft`). That physical-left placement is a bug. The implementation PR puts the column on the start edge and consumes the start safe inset.

## Largest font

Labels stay on one line. `maxLines = 1`, `softWrap = false`, and overflow is ellipsis, the same text rules as the tab-bar label. At the largest font (the gallery's 2× scale) the labeled sidebar still shows those labels and ellipsizes them. It does not turn into the icon rail because a label no longer fits.

The rail draws no labels at any font scale, including the default size. Its items are the icon, the start-edge bar when selected, the hover fill, the focus ring, and the tooltip.

## Multi-window and resize

State is per window. A second window keeps its own selected destination and its own open item.

Resizing a window across 700 dp, across 840 dp, across 1200 dp, or across the 600 dp height line, keeps that window's selected `RootTab` or selected favourite and its open item, and swaps the chrome to the class the new size falls in. Dropping into the phone class shows the bottom tab bar and hides the rail and the sidebar. Growing back shows the rail or the sidebar again with the same selection. A width change does not call `onCloseDetail` and does not clear the selection. Crossing the 360 dp detail floor changes two panes into one, or one into two, and keeps the open item.

The selected tab already survives process death under `orbin.presentation.rootTab` (`SELECTED_TAB_KEY`). The visited set does not. This spec does not add a new process-death store. The open item persists across a resize wherever the screen already keeps it (`rememberSaveable` or the hoisted saveable `OrbinTwoPane` asks for).

## Accessibility

VoiceOver and TalkBack receive each item's label, including on the rail where the label is not drawn. The four destinations and the favourite rows use one selectable group. Destinations use `Role.Tab`, matching `OrbinBottomNav`. The selected item exposes the selected trait. A selected favourite exposes the board name and the selected trait, and Boards is unselected.

Hit targets follow `Modifier.touchTarget()`: at least `size.touchAndroid` (48 dp) on Android and at least `size.touchIos` (44 dp) on iOS. The icon may be smaller. The 80 dp rail is wide enough for either minimum.

## New tokens

These constants are decided and are not in `OrbinMetrics` yet. They stay out of the token tables in the [design system](README.md) until the implementation PR lands them in code. Spacing and layout sizes in those tables stay on a 4 dp grid. `SIDEBAR_INDICATOR` is 3 dp, a stroke, so it joins the named exceptions (the 1.5 dp rings, the 2 dp selection edges, the switch thumb) when that table is updated. The design-spec test pins those exceptions, and the implementation PR updates the pin.

| Token | Kotlin | Value | Use |
| --- | --- | --- | --- |
| `size.sidebarIndicator` | `OrbinMetrics.SIDEBAR_INDICATOR` | 3 dp | Width of the selected item's start-edge bar, in `color.accentMark`. |
| `size.rail` | `OrbinMetrics.RAIL` | 80 dp | Icon-only rail width, excluding the start safe inset. No labels. |
| `size.sidebar` | `OrbinMetrics.SIDEBAR` | 240 dp | Labeled sidebar from 840 dp up to, and not including, 1200 dp. Excludes the start safe inset. |
| `size.sidebarWide` | `OrbinMetrics.SIDEBAR_WIDE` | 280 dp | Labeled sidebar at 1200 dp and wider. Excludes the start safe inset. |
| `size.sidebarWideMin` | `OrbinMetrics.SIDEBAR_WIDE_MIN` | 1200 dp | Raw-dp threshold for `SIDEBAR_WIDE`. |
| `size.expandedWindow` | `OrbinMetrics.EXPANDED_WINDOW_MIN` | 840 dp | Labeled sidebar from this width up, when the height is at least 600 dp. |
| `size.detailMin` | `OrbinMetrics.DETAIL_MIN` | 360 dp | Minimum detail pane. Below this, the content is one pane. |
| `OrbinMetrics.HOVER_ALPHA` | `OrbinMetrics.HOVER_ALPHA` | 0.06 | Alpha of `color.text` inside a hovered item's bounds. |

## Goldens

The implementation PR records the files below under [`ui/src/androidHostTest/screenshots/`](../../ui/src/androidHostTest/screenshots/) and adds each one to the [design gallery](gallery.md) in that same change. `scripts/validate_repo.py` fails when a golden in that folder is missing from the gallery, or when the gallery links an image that is not there. This spec PR does not add the images, so the gallery does not link them yet.

Right-to-left and largest-font captures are dark. Largest font is the 2× scale, matching [`KeyboardFocusScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/keyboard/KeyboardFocusScreenshotTest.kt). Capture height stays at least 640 dp, and at least 900 dp for a 2× capture, so the height is at least 600 dp and the width alone picks the class. AMOLED is not part of this set.

There are no rail goldens at 840 or 1024. The rail is recorded at 700 dp only.

| File | What it shows |
| --- | --- |
| `sidebar_dark_600.png` | Phone layout, dark. Bottom tab bar. |
| `sidebar_light_600.png` | Phone layout, light. Bottom tab bar. |
| `sidebar_dark_840.png` | Labeled sidebar, 240 dp, dark. One content pane, because the detail would be 350 dp. |
| `sidebar_light_840.png` | Labeled sidebar, 240 dp, light. One content pane. |
| `sidebar_dark_1024.png` | Labeled sidebar, 240 dp, dark. List and detail side by side. |
| `sidebar_light_1024.png` | Labeled sidebar, 240 dp, light. List and detail side by side. |
| `sidebar_rtl_840.png` | Labeled sidebar, dark, right to left. Column and indicator on the start edge. |
| `sidebar_large_1024.png` | Labeled sidebar, dark, 2× font, at 1024 dp. Labels on one line with an ellipsis. |
| `rail_dark_700.png` | Icon rail, 80 dp, dark. No labels. No bottom tab bar. List and detail side by side. |
| `rail_light_700.png` | Icon rail, 80 dp, light. No labels. List and detail side by side. |
| `rail_rtl_700.png` | Icon rail, dark, right to left, at 700 dp. Column and indicator on the start edge. No labels. |
| `rail_large_700.png` | Icon rail, dark, 2× font, at 700 dp. No labels. |

No short-window golden (height below 600 dp) is required. The phone class already covers that height at any width. No golden at 1200 dp is required. `SIDEBAR_WIDE` is still the width from that threshold up.

## Out of scope

The implementation PR draws this chrome, declares the tokens, records the goldens, and adds them to the gallery. It also does the code changes the decisions name:

- `OrbinTwoPane` measures the window, and the pane split uses the leftover width and the 360 dp detail floor
- the physical-left rail in `OrbinAdaptiveNavigation` moves to the start edge
- the stale 840 dp split comment in `OrbinApp.kt` is corrected
- the rounded translucent `OrbinSideBar` surface is retired from expanded windows
- hover ships with this chrome

This page does not add a composable, a token declaration, or a screenshot, and it does not flip a screen flag.
