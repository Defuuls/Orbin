# Sidebar and rail

Design spec for the Phase 3 expanded-window chrome: the phone tab bar, the icon-only rail, and the labeled sidebar. Android, iPhone, and iPad share this chrome from `:ui`. The [redesign plan](../redesign-plan.md#phase-3-ipad-and-foldables) is the source for the window classes, the goldens accepted in the design review of #1124, and the keyboard and hover rules. This page names the tokens and the behaviour those bullets left open, and it lists the contradictions underneath [Open questions](#open-questions).

This page is the design. The composable, the screenshot goldens, and any change to `showsTwoPanes` belong to a later implementation PR. See [Out of scope](#out-of-scope).

Tokens already in the system keep the names in the [design system](README.md) and in [`OrbinMetrics`](../../ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinMetrics.kt). A value with no token yet is a row in [New tokens](#new-tokens). The selection bar's width is `OrbinMetrics.sidebarIndicator` (`size.sidebarIndicator`). That is the `:ui` token the plan's sidebar bullet asks for ("the bar width a `:ui` token"). The plan states no dp for it.

## Window classes

The class is chosen from the window's raw width and height in dp. The comparison is the same one [`showsTwoPanes`](../../ui/src/commonMain/kotlin/com/orbin/ui/chrome/OrbinTwoPane.kt) already uses: `width >= TWO_PANE_MIN_WIDTH_DP.dp` (700) and `height >= WIDE_SCREEN_MIN_DP.dp` (600), both from [`FeedLayout.kt`](../../core/model/src/commonMain/kotlin/com/orbin/core/model/FeedLayout.kt). Values are not rounded to an Int first. The existing tests stand: 699.6 dp wide stays one pane, 700 dp by 600 dp is two panes, and 1024 dp by 599.9 dp stays one pane.

The labeled-sidebar threshold is 840 dp, raw, the same number as the plan. It has no `:ui` constant yet. The proposed name is `OrbinMetrics.expandedWindowMin` (`size.expandedWindow`). 839.5 dp is still the rail. 840.0 dp is the labeled sidebar when the height is at least 600 dp.

| Class | Raw window | Chrome |
| --- | --- | --- |
| Phone | Width below 700 dp, or height below 600 dp. `showsTwoPanes` is false. | [`OrbinBottomNav`](../../ui/src/commonMain/kotlin/com/orbin/ui/chrome/OrbinBottomNav.kt), the four tabs. No rail and no sidebar. |
| Rail | Width from 700 dp up to, and not including, 840 dp, and height at least 600 dp. | Icon-only rail. The bottom tab bar is absent. |
| Sidebar | Width at least 840 dp, and height at least 600 dp. | Labeled sidebar. The bottom tab bar is absent. The list and the open item are side by side. |

The bottom tab bar is on screen only in the phone class. The rail and the sidebar replace it. That removes today's iPad state, where [`OrbinRoot`](../../ui/src/commonMain/kotlin/com/orbin/ui/root/OrbinRoot.kt) always composes `OrbinBottomNav` and the plan records the phone bar sitting over the old list and thread split.

The content split stays [`OrbinTwoPane`](../../ui/src/commonMain/kotlin/com/orbin/ui/chrome/OrbinTwoPane.kt): list and detail side by side when `showsTwoPanes` is true for the width and height that composable is given, with the list as the start pane, a 1 dp `color.hairline` divider, and both panes on `color.surface`. The catalog goldens already show that split at 700 dp. The plan also says "a board pane at 840 dp and above". How that phrase sits next to the 700 dp split is an [open question](#open-questions). The chrome class itself uses the window's raw width and height, including when a sidebar or rail is already in that window.

## Contents

The rail and the sidebar list the same four destinations as the tab bar, in [`RootTab`](../../presentation/src/commonMain/kotlin/com/orbin/presentation/nav/RootTabs.kt) order:

1. Home
2. Boards
3. Library
4. Settings

Labels are the tab-bar strings: `ui_nav_home`, `ui_nav_boards`, `ui_nav_library`, `ui_nav_settings`. Icons are `OrbinIcons.Home`, `OrbinIcons.Boards`, `OrbinIcons.Library`, and `OrbinIcons.Settings`, at `size.iconDefault` (24 dp). Selecting a destination calls the same `RootTabs.select` the tab bar calls, including the reselect that returns the open tab to its top.

The labeled sidebar then adds a **Favourite boards** section. The rail does not. The section is the reader's favourites, the same boards as `BoardSectionKind.Favorites` in [`boardSections`](../../presentation/src/commonMain/kotlin/com/orbin/presentation/boards/BoardDirectory.kt), in that function's `sortedByCode()` order. An empty favourite list omits the section, which is what `boardSections` already does. The heading uses the directory section-header treatment: uppercase, `type.label`, `color.muted`, tracking `OrbinMetrics.SECTION_TRACKING` (0.6), and heading semantics. Each row reuses the directory row's leading tile (`size.leadingIcon`, 32 dp) and the board title. The visible heading string is an [open question](#open-questions): the brief says "Favourite boards", and `boards_favorites` is "Favorites".

Search is a top-bar action, an `OrbinTopBar` `BarAction` with `OrbinIcons.Search`. It is not a `RootTab`. A restored tab name of `Search` already falls back to Home. Command or Ctrl+L focuses that field through the existing `SearchFocus`.

## Selection

The selected item carries three signals together:

- A bar on the item's start edge, in `color.accentMark` (`scheme.accent.mark`, `#8B5CF6` in light, dark, and AMOLED). The bar is as tall as the item. Its width is `OrbinMetrics.sidebarIndicator` (`size.sidebarIndicator`). Drawing it does not change the item's measured size, the same rule as the focus ring.
- The label in `color.accentText`: `#A78BFA` in dark and AMOLED, `#6B28D0` in light. Those are the existing `AccentChoice` text roles, not new colours.
- The semantics selected state, the same `selectable` selected flag the tab bar sets.

An unselected label uses `color.muted`, matching an inactive tab. The tab bar's own selected label stays `color.text`, and its selected mark stays the raised pill. The sidebar does not reuse that pill. The sidebar icon's selected tint is an [open question](#open-questions).

Selection is never colour alone: the bar and the selected trait are present whenever the accent label is. The old orange ramp stays banned. The ramp's values are listed in the redesign plan's old-design check and are not repeated here.

The proposed width of `OrbinMetrics.sidebarIndicator` is 2 dp, the same stroke as `size.tabIndicator` and `size.newReplyEdge`. The plan requires the token and does not give a dp, so 2 dp stays a proposal in [New tokens](#new-tokens) until that question is closed.

## Surfaces

The rail and the sidebar sit on `color.ground`. A hairline runs the full height of their end edge: `size.divider` (1 dp) in `color.hairline`. That is the same pair the tab bar uses for `ChromeTags.NAV_HAIRLINE` on its top edge (`OrbinMetrics.DIVIDER` and `scheme.hairline`). The column has no shadow. Content beside the column keeps the surfaces `OrbinTwoPane` already assigns.

The column respects the system safe area and the status bar. It pads the start safe inset, the top inset (`WindowInsets.statusBars`, as `OrbinTopBar` does), and the bottom inset (`WindowInsets.navigationBars`, as `OrbinBottomNav` does). The content beside it does not pad that start inset a second time. The mockup inset tokens (`size.topInsetIos` 54 dp, `size.bottomInsetIos` 34 dp, `size.topInsetAndroid` 32 dp, `size.bottomInsetAndroid` 24 dp) are gallery frames. The running app uses the real insets.

## Hover and focus

Hover fills the item's own bounds with `color.text` (`scheme.text`) at 6% alpha. The alpha is the proposed token `OrbinMetrics.hoverAlpha` (0.06), so the fill is not a baked hex. The plan states this 6% figure. The fill does not extend into the hairline or into the next item.

Tooltips are for the icon-only rail items. Each tooltip is that destination's tab-bar string, the same string the item already exposes to the screen reader. The labeled sidebar has visible labels and shows no tooltips. Whether icon-only top-bar buttons, including Search, take the same hover and a tooltip is an [open question](#open-questions). The plan's keyboard bullet still sequences pointer-hover implementation after the keyboard work, while the goldens bullet already states the hover treatment. This page records the treatment and leaves that order as written.

The focus ring is the existing keyboard ring: a 1.5 dp stroke in `color.accentMark` (`OrbinMetrics.FOCUS_RING`, `scheme.accent.mark`). Sidebar and rail items are edge-to-edge rows, so the stroke is inset by `OrbinMetrics.FOCUS_RING_INSET` (2 dp) via `Modifier.keyboardFocusRing(inside = true)`. Drawing it does not remeasure the item. The ring appears only after a key press (`KeyboardMode`) and clears on pointer or touch. It is keyboard focus. It is not a second selection bar. The start-edge bar stays for the selected destination whether or not the ring is showing.

## Keyboard

Up and Down move within the sidebar or the rail, through its items in order: the four destinations, then the favourite rows when that section is on screen. They do not move the Feed or Thread selection. `j` and `k` still do that, and still scroll the focused row into view, including `openBeside` staying unused until a two-pane host passes it.

While a text field is focused, Up and Down stay with the field. The shortcut layer already keeps `j`, `k`, and Esc quiet in that case (`TextEntryState`).

Esc closes an open detail pane and only then goes back. That is the existing `dispatchShortcut` order: `ShortcutStep.CloseDetail` when a detail is open, otherwise `ShortcutStep.Back`. The sidebar does not consume Esc ahead of that.

Command or Ctrl+R refreshes. Command or Ctrl+L focuses search. Holding Command on iPad lists the shortcuts, through the existing `ShortcutSlot` overlay. The list includes the sidebar's Up and Down once those keys are handled. Today's `ShortcutTitles` are next, previous, refresh, search, and back (`shortcut_next`, `shortcut_previous`, `shortcut_refresh`, `shortcut_search`, `shortcut_close`).

`Shortcut` does not yet contain Up or Down. Adding them is part of the implementation PR.

## Reading direction

The sidebar, the rail, the start-edge indicator, and the column's padding follow layout direction. In a right-to-left layout the column and the indicator sit on the start edge, which is the right edge. Icons stay as drawn. `OrbinIcons.Home`, `Boards`, `Library`, `Settings`, and `Search` leave `autoMirror` false. The directional icon that already mirrors is `OrbinIcons.Back` (`autoMirror = true`).

The design system's reading-direction rule is the same one: header rows, rails, and chrome follow the layout direction. The existing wide-window rail that stays on the physical left disagrees with this; see [Open questions](#open-questions).

## Largest font

Labels stay on one line. `maxLines` is 1, `softWrap` is false, and overflow is ellipsis, the same text rules as the tab-bar label. At the largest font (the gallery's 2× scale) the labeled sidebar still shows those labels and ellipsizes them. It does not turn into the icon rail because a label no longer fits.

The rail draws no labels at any font scale. Its items are the icon, the start-edge bar when selected, the hover fill, the focus ring, and the tooltip.

## Multi-window and resize

State is per window. A second window keeps its own selected destination and its own open item.

Resizing a window across 700 dp, or across the 600 dp height line, keeps that window's selected `RootTab` and its open item, and swaps the chrome to the class the new size falls in. Dropping into the phone class shows the bottom tab bar and hides the rail and the sidebar. Growing back shows the rail or the sidebar again with the same selection. `OrbinTwoPane` already leaves the selection in the caller's saved state and does not clear it when the measured width changes, and it does not call `onCloseDetail` when the split drops away.

The selected tab already survives process death under `orbin.presentation.rootTab` (`SELECTED_TAB_KEY`). The visited set does not. This spec does not add a new process-death store. The open item persists across a resize wherever the screen already keeps it (`rememberSaveable` or the hoisted saveable `OrbinTwoPane` asks for).

## Accessibility

VoiceOver and TalkBack receive each item's label, including on the rail where the label is not drawn. The four destinations use `Role.Tab` in one selectable group, matching `OrbinBottomNav`. The selected item exposes the selected trait. Favourite rows expose the board name and the selected trait when that row is the selected item; whether a favourite and a root destination can be selected together is an [open question](#open-questions).

Every rail item and every sidebar row has a hit target of at least `size.touchAndroid` (48 dp) on both platforms. The icon may be smaller. The design system's iOS minimum is `size.touchIos` (44 dp), and `Modifier.touchTarget()` follows the platform minimum. The 48 dp floor for this chrome is the brief's rule; reconciling it with the 44 dp iOS token is an [open question](#open-questions).

## New tokens

These names are proposals for `:ui`. They are not in `OrbinMetrics` yet, and they are not added to the token tables in the [design system](README.md) until the implementation PR lands them in code. Spacing and layout sizes in those tables stay on the 4 dp grid; a 2 dp stroke would be a named exception, as `size.tabIndicator` already is.

| Token | Kotlin | Value | Standing | Use |
| --- | --- | --- | --- | --- |
| `size.sidebarIndicator` | `OrbinMetrics.sidebarIndicator` | 2 dp | Proposal. The plan requires a `:ui` token and states no dp. 2 dp matches `size.tabIndicator` and `size.newReplyEdge`. | Width of the selected item's start-edge bar, in `color.accentMark`. |
| `size.expandedWindow` | `OrbinMetrics.expandedWindowMin` | 840 dp | The plan's labeled-sidebar threshold. No `:ui` constant holds it yet. | Full sidebar from this width up, when the height is at least 600 dp. |
| `OrbinMetrics.hoverAlpha` | `OrbinMetrics.hoverAlpha` | 0.06 | Decided. The plan's hover bullet is `scheme.text` at 6% alpha. | Alpha of `color.text` inside a hovered item's bounds. |
| `size.navRail` | `OrbinMetrics.navRail` | unset | The plan and `:ui` state no rail width. | Width of the icon-only rail, excluding the start safe inset. |
| `size.sidebar` | `OrbinMetrics.sidebar` | unset | The plan and `:ui` state no sidebar width. | Width of the labeled sidebar, excluding the start safe inset. |

`OrbinMetrics` writes constants in UPPER_SNAKE (`TAB_INDICATOR`, `FOCUS_RING`, `BOTTOM_NAV`). The indicator name above is the camelCase form this spec was asked to propose. Which spelling is declared on the object is an [open question](#open-questions). The plan and this page agree that the bar width is `size.sidebarIndicator` / `OrbinMetrics.sidebarIndicator`, and they do not yet agree on a dp.

The rail is at least 48 dp wide, the hit target above, whatever `size.navRail` becomes. The labeled sidebar fits `size.iconDefault`, a `space.inset` (12 dp) gap, and a one-line `type.label` that ellipsizes. Those are constraints on the unset widths, not a chosen dp.

## Goldens

The implementation PR records the files below under [`ui/src/androidHostTest/screenshots/`](../../ui/src/androidHostTest/screenshots/) and adds each one to the [design gallery](gallery.md) in that same change. `scripts/validate_repo.py` fails when a golden in that folder is missing from the gallery, or when the gallery links an image that is not there. This spec PR does not add the images, so the gallery does not link them yet.

`rtl_840` is dark, and `large_1024` is dark at the 2× font scale, matching [`KeyboardFocusScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/keyboard/KeyboardFocusScreenshotTest.kt). Capture height stays at least 640 dp (the keyboard goldens' `h640dp`), and at least 900 dp for `large_1024`, so the height is at least 600 dp and the width alone picks the class. AMOLED is not part of this set. The gallery already notes that the Phase 3 widths have no AMOLED goldens.

The `sidebar_` files are the window-class shell:

| File | What it shows |
| --- | --- |
| `sidebar_dark_600.png` | Phone layout, dark. Bottom tab bar. |
| `sidebar_light_600.png` | Phone layout, light. Bottom tab bar. |
| `sidebar_dark_700.png` | Icon rail, dark. No bottom tab bar. |
| `sidebar_light_700.png` | Icon rail, light. No bottom tab bar. |
| `sidebar_dark_840.png` | Labeled sidebar, dark. List and open item side by side. No bottom tab bar. |
| `sidebar_light_840.png` | Labeled sidebar, light. List and open item side by side. No bottom tab bar. |
| `sidebar_dark_1024.png` | Labeled sidebar, dark, at 1024 dp. |
| `sidebar_light_1024.png` | Labeled sidebar, light, at 1024 dp. |
| `sidebar_rtl_840.png` | Labeled sidebar, dark, right to left. Column and indicator on the start edge. |
| `sidebar_large_1024.png` | Labeled sidebar, dark, 2× font. Labels on one line with an ellipsis. |

The `rail_` files are the rail series. At 600 dp the window class is the phone, and both series show that phone layout. At 700 dp both series show the icon rail. At 840 dp and 1024 dp the window class is the labeled sidebar; what the `rail_` files show there is [open question 10](#open-questions).

| File | What it shows |
| --- | --- |
| `rail_dark_600.png` | Phone layout, dark. |
| `rail_light_600.png` | Phone layout, light. |
| `rail_dark_700.png` | Icon rail, dark. |
| `rail_light_700.png` | Icon rail, light. |
| `rail_dark_840.png` | Rail series, dark, at 840 dp. See open question 10. |
| `rail_light_840.png` | Rail series, light, at 840 dp. See open question 10. |
| `rail_dark_1024.png` | Rail series, dark, at 1024 dp. See open question 10. |
| `rail_light_1024.png` | Rail series, light, at 1024 dp. See open question 10. |
| `rail_rtl_840.png` | Rail series, dark, right to left, at 840 dp. See open question 10. |
| `rail_large_1024.png` | Rail series, dark, 2× font, at 1024 dp. See open question 10. |

No short-window golden (height below 600 dp) is required. The phone class already covers that height at any width.

At 840 dp and 1024 dp the window class is the labeled sidebar, so a `rail_` capture at those widths is either a fixture that forces the icon rail or a file the implementation omits. The names are listed either way. Which of those two the implementation PR records is [open question 10](#open-questions).

## Out of scope

The implementation PR draws this chrome, records the goldens, and adds them to the gallery. This page does not:

- add a composable, a token declaration, or a screenshot
- change `showsTwoPanes`, `readerPaneWidths`, or `OrbinRoot`
- flip a screen flag, or remove the old wide-window rail
- decide the [open questions](#open-questions)

## Open questions

These are places where the current code or the plan disagrees with this brief, or where following one of them would mean choosing a value the brief does not give. Nothing in this page picks a winner.

1. **Bar width, and the constant's spelling.** The plan says the start-edge bar width is a `:ui` token and gives no dp. This page proposes `OrbinMetrics.sidebarIndicator` at 2 dp. `OrbinMetrics` spells existing constants UPPER_SNAKE (`TAB_INDICATOR`). The dp and the spelling are both open. The role of the token is the part that already matches the plan.

2. **Rail width, sidebar width, and the 408 dp thread floor.** No plan bullet and no `:ui` token gives `size.navRail` or `size.sidebar`. The old `OrbinSideBar` is a single column of `112.dp` plus the start safe inset, from 840 dp up, and it drops labels when `navigationLabelsFit` fails. This brief wants an icon rail from 700 dp and a labeled sidebar from 840 dp whose labels ellipsize at the largest font instead of disappearing. `readerPaneWidths` treats the width it receives as the whole two-pane window, and at 700 dp the thread pane is about 408 dp, which `FeedLayout.kt` calls the narrowest a post reads comfortably. `OrbinTwoPane` measures `showsTwoPanes` on its own box. A labeled sidebar taken out of an 840 dp window can leave that box under 700 dp, which would drop the side-by-side list and detail the 840 class requires. The widths, and whether the split is measured on the window or on the leftover width, are open.

3. **"A board pane at 840" and `showsTwoPanes` at 700.** The goldens bullet says two panes when raw width is at least 700 dp and height is at least 600 dp. The catalog goldens and `showsTwoPanes` already do that. The same bullet says "a board pane at 840 dp and above, icons only from 700 to 839 dp". [`OrbinApp.kt`](../../app/src/main/kotlin/com/orbin/app/OrbinApp.kt) still comments that 840 dp is the width where the catalog and a thread sit side by side. This page uses 840 for the labeled sidebar and leaves `showsTwoPanes` at 700. If "board pane" means the content split waits until 840, that contradicts `showsTwoPanes` and the 700 dp catalog goldens.

4. **Start edge versus the physical left.** This page and the design system's reading-direction rule put the column and the indicator on the start edge. `OrbinAdaptiveNavigation` forces LTR on the row and keeps the rail on the physical left, including in RTL (`rtlKeepsTheRailAtThePhysicalLeft`). The inset it consumes is the physical left. This page does not adopt that rail.

5. **Flat ground versus the floating rail.** This page puts the column on `color.ground` with an end hairline. `OrbinSideBar` draws a rounded translucent surface inside the 112 dp column. This page follows the ground-and-hairline brief and does not carry the floating surface forward as a decision.

6. **48 dp versus 44 dp.** The brief requires a 48 dp minimum hit target. `size.touchIos` is 44 dp, and `Modifier.touchTarget()` uses the platform minimum. Which floor the iPad items use is open.

7. **Selected icon tint.** The selected sidebar label is `color.accentText`, as the brief requires. `OrbinBottomNav` paints the selected icon `color.accentText` and the selected label `color.text`. The sidebar icon's selected colour is not stated.

8. **Favourite heading and favourite selection.** The brief calls the section "Favourite boards". The string `boards_favorites` is "Favorites". Which heading is shown is open. Also open: when a favourite row is chosen, does the Boards destination stay selected, or is the favourite the selected sidebar item on its own.

9. **Where hover and tooltips apply.** The goldens bullet says hover is `scheme.text` at 6% inside the element's bounds, with tooltips only on icon-only buttons. The brief limits tooltips to icon-only rail items. Whether Search and the other `OrbinIconButton`s in the top bar take the 6% fill, a tooltip, or both, is open. Separately, the plan's keyboard bullet says pointer hover is a later change. This page records the visual treatment and does not pull the hover implementation ahead of the keyboard work.

10. **Forced rail goldens at 840 and 1024.** The plan asks for one matrix (600, 700, 840, 1024, dark and light, plus one RTL and one largest-font). The brief also asks for that matrix for the rail. This page lists `rail_*_840` and `rail_*_1024` as forced icon-rail fixtures, because the window class at those widths is the labeled sidebar. If the implementation should record only the window class, those eight rail files (the 840 and 1024 rows, including `rail_rtl_840.png` and `rail_large_1024.png`) would be dropped. That choice is open; the names are listed so the implementation PR does not invent a different set.
