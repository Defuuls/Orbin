# Design gallery: the redesigned GUI

This page shows the redesigned Orbin look and feel in one place, for people and for AI agents working on the app. Every image below is a Roborazzi screenshot-test golden checked in under [`ui/src/androidHostTest/screenshots/`](../../ui/src/androidHostTest/screenshots/), the shared `:ui` Compose Multiplatform module that draws the redesigned screens on Android, iPhone and iPad. These goldens are the source of truth for how the redesigned GUI looks: each redesign PR that changes a screen records them again, and CI checks every render against them.

For the tokens behind the look (color, type, shape, spacing and motion), see the [design system](README.md). For how screens are built and verified, see the [implementation spec](IMPLEMENTATION.md), and for the plan and its phases, the [redesign plan](../redesign-plan.md).

## How to read the goldens

- **Appearance.** `dark`, `light` and `amoled` in a file name are the three appearances. Dark is the reference theme.
- **Window width.** A number at the end, such as `_600`, `_700`, `_840` or `_1024`, is the window width in dp. These are the phone, small-tablet and large-tablet or foldable window classes used by the Phase 3 goldens.
- **Right to left.** `rtl` means the layout direction is right to left.
- **Largest font.** `large` or `largest` means a 2× text scale.
- **Recording.** Re-record with `./gradlew recordRoborazziAndroidHostTest` and check with `./gradlew verifyRoborazziAndroidHostTest` (see the [Developer Guide](../wiki/Developer-Guide.md)). A golden only changes when a reviewed UI change is recorded.
- **Keeping this page complete.** `python3 scripts/validate_repo.py` fails when a golden in that folder is not shown here or an image here does not resolve, so a PR that records a new golden adds its row in the same change.

The other screenshot folders on `main` (`ui-next/`, `feature/gallery/` and `core/reader/`) hold goldens of the older stacks that the redesign replaces, so they are not shown here.

## Contents

- [App shell and shared chrome](#app-shell-and-shared-chrome)
- [Sidebar and rail](#sidebar-and-rail)
- [Components](#components)
- [Feed (Home and board feeds)](#feed-home-and-board-feeds)
- [Immersive scroll](#immersive-scroll)
- [Keyboard focus: Feed and Thread](#keyboard-focus-feed-and-thread)
- [Thread](#thread)
- [Boards directory](#boards-directory)
- [Catalog (phone)](#catalog-phone)
- [Catalog and thread, two-pane](#catalog-and-thread-two-pane)
- [Search](#search)
- [Library](#library)
- [Settings](#settings)
- [Settings link rows](#settings-link-rows)
- [Post-filter editor](#post-filter-editor)
- [Sheets](#sheets)
- [Archive (deleted-thread archive lookup)](#archive-deleted-thread-archive-lookup)
- [First run](#first-run)
- [Media viewer](#media-viewer)
- [Redesigned screens without goldens yet](#redesigned-screens-without-goldens-yet)
- [Marketing images in `docs/assets`](#marketing-images-in-docsassets)

## App shell and shared chrome

The root tab bar (Home, Boards, Library, Settings) from [`OrbinRootScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/root/OrbinRootScreenshotTest.kt). In this test the tab content is a placeholder ("Existing Library"), so the golden shows only the tab bar, which is the redesigned chrome.

|  | Dark | Light | AMOLED | Dark, right to left | Dark, 2× font |
| --- | --- | --- | --- | --- | --- |
| Root tab bar | ![root dark](../../ui/src/androidHostTest/screenshots/root_dark.png) | ![root light](../../ui/src/androidHostTest/screenshots/root_light.png) | ![root amoled](../../ui/src/androidHostTest/screenshots/root_amoled.png) | ![root dark rtl](../../ui/src/androidHostTest/screenshots/root_dark_rtl.png) | ![root dark largest](../../ui/src/androidHostTest/screenshots/root_dark_largest.png) |

Top bar, navigation, tabs and sheet chrome ([`ChromeScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/chrome/ChromeScreenshotTest.kt)), and the bottom nav at 2× font on a 360 dp screen ([`BottomNavScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/chrome/BottomNavScreenshotTest.kt)).

|  | Dark | Light | AMOLED | Dark, 2× font | Light, 2× font | AMOLED, 2× font | Dark, right to left |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Chrome | ![chrome dark](../../ui/src/androidHostTest/screenshots/chrome_dark.png) | ![chrome light](../../ui/src/androidHostTest/screenshots/chrome_light.png) | ![chrome amoled](../../ui/src/androidHostTest/screenshots/chrome_amoled.png) | ![chrome dark large](../../ui/src/androidHostTest/screenshots/chrome_dark_large.png) | ![chrome light large](../../ui/src/androidHostTest/screenshots/chrome_light_large.png) | ![chrome amoled large](../../ui/src/androidHostTest/screenshots/chrome_amoled_large.png) | ![chrome dark rtl](../../ui/src/androidHostTest/screenshots/chrome_dark_rtl.png) |
| Bottom nav, 360 dp, 2× font (dark) | — | — | — | ![bottom nav 2x 360](../../ui/src/androidHostTest/screenshots/bottom_nav_2x_360.png) | — | — | — |
| Bottom nav, 360 dp, 2× font, long label (dark) | — | — | — | ![bottom nav 2x long label](../../ui/src/androidHostTest/screenshots/bottom_nav_2x_long_label.png) | — | — | — |

## Sidebar and rail

The phone tab bar, the icon-only rail, and the labeled sidebar ([`SidebarScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/chrome/SidebarScreenshotTest.kt)). At 600 dp the bottom tab bar stays. The icon rail is 80 dp at 700 dp, with no labels and with list and detail side by side. The labeled sidebar is 240 dp from 840 dp: one content pane at 840 dp, and list and detail side by side at 1024 dp. Right to left and the 2× font are dark. There is no rail golden at 840 or 1024. The names and behavior are specified in [Sidebar and rail](sidebar.md).

**Phone tab bar and labeled sidebar**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![sidebar dark 600](../../ui/src/androidHostTest/screenshots/sidebar_dark_600.png) | ![sidebar light 600](../../ui/src/androidHostTest/screenshots/sidebar_light_600.png) | — | — |
| 840 dp | ![sidebar dark 840](../../ui/src/androidHostTest/screenshots/sidebar_dark_840.png) | ![sidebar light 840](../../ui/src/androidHostTest/screenshots/sidebar_light_840.png) | ![sidebar rtl 840](../../ui/src/androidHostTest/screenshots/sidebar_rtl_840.png) | — |
| 1024 dp | ![sidebar dark 1024](../../ui/src/androidHostTest/screenshots/sidebar_dark_1024.png) | ![sidebar light 1024](../../ui/src/androidHostTest/screenshots/sidebar_light_1024.png) | — | ![sidebar large 1024](../../ui/src/androidHostTest/screenshots/sidebar_large_1024.png) |

**Icon rail**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 700 dp | ![rail dark 700](../../ui/src/androidHostTest/screenshots/rail_dark_700.png) | ![rail light 700](../../ui/src/androidHostTest/screenshots/rail_light_700.png) | ![rail rtl 700](../../ui/src/androidHostTest/screenshots/rail_rtl_700.png) | ![rail large 700](../../ui/src/androidHostTest/screenshots/rail_large_700.png) |

## Components

One golden per component, in each appearance, font scale and layout direction ([`ComponentScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/ComponentScreenshotTest.kt)). The `feed` set shows media, post rows, post cards and replies; the `states` set shows the skeleton, empty and error views and the caption scrim.

| Appearance | Default, LTR: feed | Default, LTR: states | Default, RTL: feed | Default, RTL: states | 2× font, LTR: feed | 2× font, LTR: states | 2× font, RTL: feed | 2× font, RTL: states |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Dark | ![components dark default ltr feed](../../ui/src/androidHostTest/screenshots/components_dark_default_ltr_feed.png) | ![components dark default ltr states](../../ui/src/androidHostTest/screenshots/components_dark_default_ltr_states.png) | ![components dark default rtl feed](../../ui/src/androidHostTest/screenshots/components_dark_default_rtl_feed.png) | ![components dark default rtl states](../../ui/src/androidHostTest/screenshots/components_dark_default_rtl_states.png) | ![components dark large ltr feed](../../ui/src/androidHostTest/screenshots/components_dark_large_ltr_feed.png) | ![components dark large ltr states](../../ui/src/androidHostTest/screenshots/components_dark_large_ltr_states.png) | ![components dark large rtl feed](../../ui/src/androidHostTest/screenshots/components_dark_large_rtl_feed.png) | ![components dark large rtl states](../../ui/src/androidHostTest/screenshots/components_dark_large_rtl_states.png) |
| Light | ![components light default ltr feed](../../ui/src/androidHostTest/screenshots/components_light_default_ltr_feed.png) | ![components light default ltr states](../../ui/src/androidHostTest/screenshots/components_light_default_ltr_states.png) | ![components light default rtl feed](../../ui/src/androidHostTest/screenshots/components_light_default_rtl_feed.png) | ![components light default rtl states](../../ui/src/androidHostTest/screenshots/components_light_default_rtl_states.png) | ![components light large ltr feed](../../ui/src/androidHostTest/screenshots/components_light_large_ltr_feed.png) | ![components light large ltr states](../../ui/src/androidHostTest/screenshots/components_light_large_ltr_states.png) | ![components light large rtl feed](../../ui/src/androidHostTest/screenshots/components_light_large_rtl_feed.png) | ![components light large rtl states](../../ui/src/androidHostTest/screenshots/components_light_large_rtl_states.png) |
| AMOLED | ![components amoled default ltr feed](../../ui/src/androidHostTest/screenshots/components_amoled_default_ltr_feed.png) | ![components amoled default ltr states](../../ui/src/androidHostTest/screenshots/components_amoled_default_ltr_states.png) | ![components amoled default rtl feed](../../ui/src/androidHostTest/screenshots/components_amoled_default_rtl_feed.png) | ![components amoled default rtl states](../../ui/src/androidHostTest/screenshots/components_amoled_default_rtl_states.png) | ![components amoled large ltr feed](../../ui/src/androidHostTest/screenshots/components_amoled_large_ltr_feed.png) | ![components amoled large ltr states](../../ui/src/androidHostTest/screenshots/components_amoled_large_ltr_states.png) | ![components amoled large rtl feed](../../ui/src/androidHostTest/screenshots/components_amoled_large_rtl_feed.png) | ![components amoled large rtl states](../../ui/src/androidHostTest/screenshots/components_amoled_large_rtl_states.png) |

Small shared pieces: the jump pill and inline "+N new" count ([`NewCountPillScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/chrome/NewCountPillScreenshotTest.kt)), the caption band and fade over media ([`CaptionScrimScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/scrim/CaptionScrimScreenshotTest.kt)), the spoiler cover glyph ([`SpoilerCoverScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/media/SpoilerCoverScreenshotTest.kt)), and post text direction ([`UserTextScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/text/UserTextScreenshotTest.kt)).

|  | Dark | Dark, right to left | Dark, 2× font | Dark, 2× font, right to left | Light | Light, right to left | Light, 2× font | Light, 2× font, right to left | AMOLED | AMOLED, right to left | AMOLED, 2× font | AMOLED, 2× font, right to left |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| New-count pill | ![new count dark](../../ui/src/androidHostTest/screenshots/new_count_dark.png) | ![new count dark rtl](../../ui/src/androidHostTest/screenshots/new_count_dark_rtl.png) | ![new count dark large](../../ui/src/androidHostTest/screenshots/new_count_dark_large.png) | ![new count dark large rtl](../../ui/src/androidHostTest/screenshots/new_count_dark_large_rtl.png) | ![new count light](../../ui/src/androidHostTest/screenshots/new_count_light.png) | ![new count light rtl](../../ui/src/androidHostTest/screenshots/new_count_light_rtl.png) | ![new count light large](../../ui/src/androidHostTest/screenshots/new_count_light_large.png) | ![new count light large rtl](../../ui/src/androidHostTest/screenshots/new_count_light_large_rtl.png) | ![new count amoled](../../ui/src/androidHostTest/screenshots/new_count_amoled.png) | ![new count amoled rtl](../../ui/src/androidHostTest/screenshots/new_count_amoled_rtl.png) | ![new count amoled large](../../ui/src/androidHostTest/screenshots/new_count_amoled_large.png) | ![new count amoled large rtl](../../ui/src/androidHostTest/screenshots/new_count_amoled_large_rtl.png) |

|  | Dark | Light | AMOLED | Dark, 2× font | Light, 2× font | AMOLED, 2× font |
| --- | --- | --- | --- | --- | --- | --- |
| Caption scrim | ![caption scrim dark](../../ui/src/androidHostTest/screenshots/caption_scrim_dark.png) | ![caption scrim light](../../ui/src/androidHostTest/screenshots/caption_scrim_light.png) | ![caption scrim amoled](../../ui/src/androidHostTest/screenshots/caption_scrim_amoled.png) | ![caption scrim dark large](../../ui/src/androidHostTest/screenshots/caption_scrim_dark_large.png) | ![caption scrim light large](../../ui/src/androidHostTest/screenshots/caption_scrim_light_large.png) | ![caption scrim amoled large](../../ui/src/androidHostTest/screenshots/caption_scrim_amoled_large.png) |
| Spoiler cover | ![spoiler cover dark](../../ui/src/androidHostTest/screenshots/spoiler_cover_dark.png) | ![spoiler cover light](../../ui/src/androidHostTest/screenshots/spoiler_cover_light.png) | ![spoiler cover amoled](../../ui/src/androidHostTest/screenshots/spoiler_cover_amoled.png) | — | — | — |
| User text, right to left | ![user text rtl dark](../../ui/src/androidHostTest/screenshots/user_text_rtl_dark.png) | — | — | — | — | — |

## Feed (Home and board feeds)

The Feed in its three layouts: card, compact (the `list` goldens) and grid, plus the layout sheet "Layout for Home" ([`FeedScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/feed/FeedScreenshotTest.kt)). `feed_rtl_content` is a right-to-left layout with mixed Latin and right-to-left post text.

|  | Dark | Light | AMOLED | Dark, 2× font | Dark, right to left |
| --- | --- | --- | --- | --- | --- |
| Card | ![feed card dark](../../ui/src/androidHostTest/screenshots/feed_card_dark.png) | ![feed card light](../../ui/src/androidHostTest/screenshots/feed_card_light.png) | ![feed card amoled](../../ui/src/androidHostTest/screenshots/feed_card_amoled.png) | ![feed card dark large](../../ui/src/androidHostTest/screenshots/feed_card_dark_large.png) | ![feed card rtl](../../ui/src/androidHostTest/screenshots/feed_card_rtl.png) |
| Compact (list) | ![feed list dark](../../ui/src/androidHostTest/screenshots/feed_list_dark.png) | ![feed list light](../../ui/src/androidHostTest/screenshots/feed_list_light.png) | ![feed list amoled](../../ui/src/androidHostTest/screenshots/feed_list_amoled.png) | ![feed list dark large](../../ui/src/androidHostTest/screenshots/feed_list_dark_large.png) | ![feed list rtl](../../ui/src/androidHostTest/screenshots/feed_list_rtl.png) |
| Grid | ![feed grid dark](../../ui/src/androidHostTest/screenshots/feed_grid_dark.png) | ![feed grid light](../../ui/src/androidHostTest/screenshots/feed_grid_light.png) | ![feed grid amoled](../../ui/src/androidHostTest/screenshots/feed_grid_amoled.png) | ![feed grid dark large](../../ui/src/androidHostTest/screenshots/feed_grid_dark_large.png) | ![feed grid rtl](../../ui/src/androidHostTest/screenshots/feed_grid_rtl.png) |
| Layout sheet | ![feed sheet dark](../../ui/src/androidHostTest/screenshots/feed_sheet_dark.png) | ![feed sheet light](../../ui/src/androidHostTest/screenshots/feed_sheet_light.png) | ![feed sheet amoled](../../ui/src/androidHostTest/screenshots/feed_sheet_amoled.png) | ![feed sheet dark large](../../ui/src/androidHostTest/screenshots/feed_sheet_dark_large.png) | — |
| Right-to-left layout, mixed post text | — | — | — | — | ![feed rtl content](../../ui/src/androidHostTest/screenshots/feed_rtl_content.png) |

## Immersive scroll

The full-screen card pager ([`ImmersiveScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/immersive/ImmersiveScreenshotTest.kt)), behind `ScreenFlags.IMMERSIVE`, which stays off. One post fills the screen. The title, board, reply count and actions sit in a bottom overlay. A spoiler stays covered, a text thread is a full-screen card, and a video shows its still with the play control. Hiding the overlay leaves the media and the close control. At 840 dp and 1024 dp the phone column stays centred; the 1024 dp golden opens the reply panel. Right to left is 840 dp. The largest font is 2× at 600 dp. Immersive forces the AMOLED scheme, so the ground is black in every appearance and the light and AMOLED image goldens match the dark one.

|  | Dark | Light | AMOLED | Dark, 2× font | Dark, right to left |
| --- | --- | --- | --- | --- | --- |
| Image, 600 dp | ![immersive image dark 600](../../ui/src/androidHostTest/screenshots/immersive_image_dark_600.png) | ![immersive image light 600](../../ui/src/androidHostTest/screenshots/immersive_image_light_600.png) | ![immersive image amoled 600](../../ui/src/androidHostTest/screenshots/immersive_image_amoled_600.png) | ![immersive large 600](../../ui/src/androidHostTest/screenshots/immersive_large_600.png) | — |
| Spoiler, 600 dp | ![immersive spoiler dark 600](../../ui/src/androidHostTest/screenshots/immersive_spoiler_dark_600.png) | — | — | — | — |
| Text, 600 dp | ![immersive text dark 600](../../ui/src/androidHostTest/screenshots/immersive_text_dark_600.png) | — | — | — | — |
| Video still, 600 dp | ![immersive video still dark 600](../../ui/src/androidHostTest/screenshots/immersive_video_still_dark_600.png) | — | — | — | — |
| Overlay hidden, 600 dp | ![immersive overlay hidden dark 600](../../ui/src/androidHostTest/screenshots/immersive_overlay_hidden_dark_600.png) | — | — | — | — |
| Replies, 1024 dp | ![immersive replies dark 1024](../../ui/src/androidHostTest/screenshots/immersive_replies_dark_1024.png) | — | — | — | — |
| 840 dp | — | — | — | — | ![immersive rtl 840](../../ui/src/androidHostTest/screenshots/immersive_rtl_840.png) |

## Keyboard focus: Feed and Thread

The focus ring drawn on the keyboard-selected row (j/k navigation) in the Feed and the Thread, at the Phase 3 window widths ([`KeyboardFocusScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/keyboard/KeyboardFocusScreenshotTest.kt)). One capture in each set puts the focused row at the end of the viewport.

**Feed with keyboard focus**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![feed keyboard dark 600](../../ui/src/androidHostTest/screenshots/feed_keyboard_dark_600.png) | ![feed keyboard light 600](../../ui/src/androidHostTest/screenshots/feed_keyboard_light_600.png) | — | — |
| 700 dp | ![feed keyboard dark 700](../../ui/src/androidHostTest/screenshots/feed_keyboard_dark_700.png) | ![feed keyboard light 700](../../ui/src/androidHostTest/screenshots/feed_keyboard_light_700.png) | — | — |
| 840 dp | ![feed keyboard dark 840](../../ui/src/androidHostTest/screenshots/feed_keyboard_dark_840.png) | ![feed keyboard light 840](../../ui/src/androidHostTest/screenshots/feed_keyboard_light_840.png) | ![feed keyboard rtl 840](../../ui/src/androidHostTest/screenshots/feed_keyboard_rtl_840.png) | — |
| 1024 dp | ![feed keyboard dark 1024](../../ui/src/androidHostTest/screenshots/feed_keyboard_dark_1024.png) | ![feed keyboard light 1024](../../ui/src/androidHostTest/screenshots/feed_keyboard_light_1024.png) | — | ![feed keyboard large 1024](../../ui/src/androidHostTest/screenshots/feed_keyboard_large_1024.png) |

**Thread with keyboard focus**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![thread keyboard dark 600](../../ui/src/androidHostTest/screenshots/thread_keyboard_dark_600.png) | ![thread keyboard light 600](../../ui/src/androidHostTest/screenshots/thread_keyboard_light_600.png) | — | — |
| 700 dp | ![thread keyboard dark 700](../../ui/src/androidHostTest/screenshots/thread_keyboard_dark_700.png) | ![thread keyboard light 700](../../ui/src/androidHostTest/screenshots/thread_keyboard_light_700.png) | — | — |
| 840 dp | ![thread keyboard dark 840](../../ui/src/androidHostTest/screenshots/thread_keyboard_dark_840.png) | ![thread keyboard light 840](../../ui/src/androidHostTest/screenshots/thread_keyboard_light_840.png) | ![thread keyboard rtl 840](../../ui/src/androidHostTest/screenshots/thread_keyboard_rtl_840.png) | — |
| 1024 dp | ![thread keyboard dark 1024](../../ui/src/androidHostTest/screenshots/thread_keyboard_dark_1024.png) | ![thread keyboard light 1024](../../ui/src/androidHostTest/screenshots/thread_keyboard_light_1024.png) | — | ![thread keyboard large 1024](../../ui/src/androidHostTest/screenshots/thread_keyboard_large_1024.png) |

## Thread

The Thread screen with nested replies and rails, plus the first visit (no new-reply markers), a deep nesting level and right to left ([`ThreadScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/thread/ThreadScreenshotTest.kt)).

|  | Dark | Light | AMOLED | Dark, 2× font | Dark, right to left |
| --- | --- | --- | --- | --- | --- |
| Thread | ![thread dark](../../ui/src/androidHostTest/screenshots/thread_dark.png) | ![thread light](../../ui/src/androidHostTest/screenshots/thread_light.png) | ![thread amoled](../../ui/src/androidHostTest/screenshots/thread_amoled.png) | ![thread dark large](../../ui/src/androidHostTest/screenshots/thread_dark_large.png) | ![thread dark rtl](../../ui/src/androidHostTest/screenshots/thread_dark_rtl.png) |
| First visit | ![thread first visit dark](../../ui/src/androidHostTest/screenshots/thread_first_visit_dark.png) | ![thread first visit light](../../ui/src/androidHostTest/screenshots/thread_first_visit_light.png) | — | — | — |
| Nesting depth 20, 320 dp, 2× font | — | — | — | ![thread depth20](../../ui/src/androidHostTest/screenshots/thread_depth20.png) | — |

## Boards directory

The Boards tab: favourites and the board directory with Follow buttons ([`BoardsScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/boards/BoardsScreenshotTest.kt)). `boards_directory` is the default dark golden at the default font. The 2× font goldens exist for all three appearances, but there are no default-font light or AMOLED goldens.

|  | Dark | Dark, right to left | Dark, 2× font | Light, 2× font | AMOLED, 2× font |
| --- | --- | --- | --- | --- | --- |
| Directory | ![boards directory](../../ui/src/androidHostTest/screenshots/boards_directory.png) | ![boards dark rtl](../../ui/src/androidHostTest/screenshots/boards_dark_rtl.png) | ![boards dark large](../../ui/src/androidHostTest/screenshots/boards_dark_large.png) | ![boards light large](../../ui/src/androidHostTest/screenshots/boards_light_large.png) | ![boards amoled large](../../ui/src/androidHostTest/screenshots/boards_amoled_large.png) |
| Loading (skeleton) | ![boards skeleton](../../ui/src/androidHostTest/screenshots/boards_skeleton.png) | — | — | — | — |
| Empty | ![boards empty](../../ui/src/androidHostTest/screenshots/boards_empty.png) | — | — | — | — |
| Error | ![boards error](../../ui/src/androidHostTest/screenshots/boards_error.png) | — | — | — | — |

## Catalog (phone)

One board's catalog on a phone, with the sort sheet, search and no-match states ([`CatalogScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/catalog/CatalogScreenshotTest.kt)).

|  | Dark | Light | AMOLED | Dark, 2× font | Light, 2× font | AMOLED, 2× font | Dark, right to left |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Catalog | ![catalog dark](../../ui/src/androidHostTest/screenshots/catalog_dark.png) | ![catalog light](../../ui/src/androidHostTest/screenshots/catalog_light.png) | ![catalog amoled](../../ui/src/androidHostTest/screenshots/catalog_amoled.png) | ![catalog dark large](../../ui/src/androidHostTest/screenshots/catalog_dark_large.png) | ![catalog light large](../../ui/src/androidHostTest/screenshots/catalog_light_large.png) | ![catalog amoled large](../../ui/src/androidHostTest/screenshots/catalog_amoled_large.png) | ![catalog dark rtl](../../ui/src/androidHostTest/screenshots/catalog_dark_rtl.png) |
| Sort sheet | ![catalog dark sort](../../ui/src/androidHostTest/screenshots/catalog_dark_sort.png) | — | — | — | — | — | — |
| Search | ![catalog dark search](../../ui/src/androidHostTest/screenshots/catalog_dark_search.png) | — | — | — | — | — | — |
| No matches | ![catalog dark no match](../../ui/src/androidHostTest/screenshots/catalog_dark_no_match.png) | — | — | — | — | — | — |
| Loading (skeleton) | ![catalog skeleton](../../ui/src/androidHostTest/screenshots/catalog_skeleton.png) | — | — | — | — | — | — |
| Empty | ![catalog empty](../../ui/src/androidHostTest/screenshots/catalog_empty.png) | — | — | — | — | — | — |
| Error | ![catalog error](../../ui/src/androidHostTest/screenshots/catalog_error.png) | — | — | — | — | — | — |
| Post leading with a video | ![catalog video leading](../../ui/src/androidHostTest/screenshots/catalog_video_leading_dark.png) | — | — | — | — | — | — |

## Catalog and thread, two-pane

The catalog list beside the open thread on wide windows, and the thread alone below 700 dp ([`CatalogTwoPaneScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/catalog/CatalogTwoPaneScreenshotTest.kt)). The first table is the card catalog, the second the list (compact) catalog. At 600 dp no thread is open. `catalog_single_pane_640` is the thread alone at 640 dp.

**Card catalog and thread**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![catalog two pane dark 600](../../ui/src/androidHostTest/screenshots/catalog_two_pane_dark_600.png) | ![catalog two pane light 600](../../ui/src/androidHostTest/screenshots/catalog_two_pane_light_600.png) | — | — |
| 700 dp | ![catalog two pane dark 700](../../ui/src/androidHostTest/screenshots/catalog_two_pane_dark_700.png) | ![catalog two pane light 700](../../ui/src/androidHostTest/screenshots/catalog_two_pane_light_700.png) | — | — |
| 840 dp | ![catalog two pane dark 840](../../ui/src/androidHostTest/screenshots/catalog_two_pane_dark_840.png) | ![catalog two pane light 840](../../ui/src/androidHostTest/screenshots/catalog_two_pane_light_840.png) | ![catalog two pane dark rtl 840](../../ui/src/androidHostTest/screenshots/catalog_two_pane_dark_rtl_840.png) | ![catalog two pane dark large 840](../../ui/src/androidHostTest/screenshots/catalog_two_pane_dark_large_840.png) |
| 1024 dp | ![catalog two pane dark 1024](../../ui/src/androidHostTest/screenshots/catalog_two_pane_dark_1024.png) | ![catalog two pane light 1024](../../ui/src/androidHostTest/screenshots/catalog_two_pane_light_1024.png) | ![catalog two pane dark rtl 1024](../../ui/src/androidHostTest/screenshots/catalog_two_pane_dark_rtl_1024.png) | ![catalog two pane dark large 1024](../../ui/src/androidHostTest/screenshots/catalog_two_pane_dark_large_1024.png) |

**List catalog and thread**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![catalog list two pane dark 600](../../ui/src/androidHostTest/screenshots/catalog_list_two_pane_dark_600.png) | ![catalog list two pane light 600](../../ui/src/androidHostTest/screenshots/catalog_list_two_pane_light_600.png) | — | — |
| 700 dp | ![catalog list two pane dark 700](../../ui/src/androidHostTest/screenshots/catalog_list_two_pane_dark_700.png) | ![catalog list two pane light 700](../../ui/src/androidHostTest/screenshots/catalog_list_two_pane_light_700.png) | — | — |
| 840 dp | ![catalog list two pane dark 840](../../ui/src/androidHostTest/screenshots/catalog_list_two_pane_dark_840.png) | ![catalog list two pane light 840](../../ui/src/androidHostTest/screenshots/catalog_list_two_pane_light_840.png) | ![catalog list two pane dark rtl 840](../../ui/src/androidHostTest/screenshots/catalog_list_two_pane_dark_rtl_840.png) | ![catalog list two pane dark large 840](../../ui/src/androidHostTest/screenshots/catalog_list_two_pane_dark_large_840.png) |
| 1024 dp | ![catalog list two pane dark 1024](../../ui/src/androidHostTest/screenshots/catalog_list_two_pane_dark_1024.png) | ![catalog list two pane light 1024](../../ui/src/androidHostTest/screenshots/catalog_list_two_pane_light_1024.png) | — | — |

**Thread alone (single pane, 640 dp)**

![catalog single pane 640](../../ui/src/androidHostTest/screenshots/catalog_single_pane_640.png)

## Search

Search results, results with provider and snippet rows (`meta`), an empty search field and no matches ([`SearchScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/search/SearchScreenshotTest.kt)). The goldens are captured on a tall 390 × 2400 canvas, so the lower part is empty ground.

|  | Dark | Light | AMOLED | Dark, 2× font | Light, 2× font | AMOLED, 2× font | Dark, right to left |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Results | ![search results dark](../../ui/src/androidHostTest/screenshots/search_results_dark.png) | ![search results light](../../ui/src/androidHostTest/screenshots/search_results_light.png) | ![search results amoled](../../ui/src/androidHostTest/screenshots/search_results_amoled.png) | ![search results dark large](../../ui/src/androidHostTest/screenshots/search_results_dark_large.png) | ![search results light large](../../ui/src/androidHostTest/screenshots/search_results_light_large.png) | ![search results amoled large](../../ui/src/androidHostTest/screenshots/search_results_amoled_large.png) | ![search results dark rtl](../../ui/src/androidHostTest/screenshots/search_results_dark_rtl.png) |
| Provider and snippet rows | ![search meta dark](../../ui/src/androidHostTest/screenshots/search_meta_dark.png) | — | — | ![search meta dark large](../../ui/src/androidHostTest/screenshots/search_meta_dark_large.png) | — | — | ![search meta dark rtl](../../ui/src/androidHostTest/screenshots/search_meta_dark_rtl.png) |
| Empty field | ![search field empty dark](../../ui/src/androidHostTest/screenshots/search_field_empty_dark.png) | — | — | — | — | — | — |
| No matches | ![search nomatch dark](../../ui/src/androidHostTest/screenshots/search_nomatch_dark.png) | ![search nomatch light](../../ui/src/androidHostTest/screenshots/search_nomatch_light.png) | ![search nomatch amoled](../../ui/src/androidHostTest/screenshots/search_nomatch_amoled.png) | ![search nomatch dark large](../../ui/src/androidHostTest/screenshots/search_nomatch_dark_large.png) | ![search nomatch light large](../../ui/src/androidHostTest/screenshots/search_nomatch_light_large.png) | ![search nomatch amoled large](../../ui/src/androidHostTest/screenshots/search_nomatch_amoled_large.png) | — |

## Library

Library tabs (watched, saved, history, downloads), empty and error states, the clear confirmation sheet, the overflow menu and sort ([`LibraryScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/library/LibraryScreenshotTest.kt)).

|  | Dark | Light | AMOLED | Dark, 2× font | Light, 2× font | AMOLED, 2× font | Dark, right to left | Light, right to left | AMOLED, right to left |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Watched (default tab) | ![library dark](../../ui/src/androidHostTest/screenshots/library_dark.png) | ![library light](../../ui/src/androidHostTest/screenshots/library_light.png) | ![library amoled](../../ui/src/androidHostTest/screenshots/library_amoled.png) | ![library dark large](../../ui/src/androidHostTest/screenshots/library_dark_large.png) | ![library light large](../../ui/src/androidHostTest/screenshots/library_light_large.png) | ![library amoled large](../../ui/src/androidHostTest/screenshots/library_amoled_large.png) | ![library rtl dark](../../ui/src/androidHostTest/screenshots/library_rtl_dark.png) | ![library rtl light](../../ui/src/androidHostTest/screenshots/library_rtl_light.png) | ![library rtl amoled](../../ui/src/androidHostTest/screenshots/library_rtl_amoled.png) |
| Saved | ![library saved dark](../../ui/src/androidHostTest/screenshots/library_saved_dark.png) | ![library saved light](../../ui/src/androidHostTest/screenshots/library_saved_light.png) | ![library saved amoled](../../ui/src/androidHostTest/screenshots/library_saved_amoled.png) | — | — | — | — | — | — |
| History | ![library history dark](../../ui/src/androidHostTest/screenshots/library_history_dark.png) | ![library history light](../../ui/src/androidHostTest/screenshots/library_history_light.png) | ![library history amoled](../../ui/src/androidHostTest/screenshots/library_history_amoled.png) | — | — | — | — | — | — |
| Downloads | ![library downloads dark](../../ui/src/androidHostTest/screenshots/library_downloads_dark.png) | ![library downloads light](../../ui/src/androidHostTest/screenshots/library_downloads_light.png) | ![library downloads amoled](../../ui/src/androidHostTest/screenshots/library_downloads_amoled.png) | ![library downloads dark large](../../ui/src/androidHostTest/screenshots/library_downloads_dark_large.png) | — | — | ![library downloads rtl dark](../../ui/src/androidHostTest/screenshots/library_downloads_rtl_dark.png) | — | — |
| Empty: saved | ![library empty saved dark](../../ui/src/androidHostTest/screenshots/library_empty_saved_dark.png) | ![library empty saved light](../../ui/src/androidHostTest/screenshots/library_empty_saved_light.png) | ![library empty saved amoled](../../ui/src/androidHostTest/screenshots/library_empty_saved_amoled.png) | — | — | — | — | — | — |
| Empty: history | ![library empty history dark](../../ui/src/androidHostTest/screenshots/library_empty_history_dark.png) | ![library empty history light](../../ui/src/androidHostTest/screenshots/library_empty_history_light.png) | ![library empty history amoled](../../ui/src/androidHostTest/screenshots/library_empty_history_amoled.png) | — | — | — | — | — | — |
| Empty: downloads | ![library empty downloads dark](../../ui/src/androidHostTest/screenshots/library_empty_downloads_dark.png) | ![library empty downloads light](../../ui/src/androidHostTest/screenshots/library_empty_downloads_light.png) | ![library empty downloads amoled](../../ui/src/androidHostTest/screenshots/library_empty_downloads_amoled.png) | — | — | — | — | — | — |
| Empty: watched | ![library empty watched dark](../../ui/src/androidHostTest/screenshots/library_empty_watched_dark.png) | ![library empty watched light](../../ui/src/androidHostTest/screenshots/library_empty_watched_light.png) | ![library empty watched amoled](../../ui/src/androidHostTest/screenshots/library_empty_watched_amoled.png) | — | — | — | — | — | — |
| Empty: watched, right to left | — | — | — | — | — | — | ![library empty rtl dark](../../ui/src/androidHostTest/screenshots/library_empty_rtl_dark.png) | — | — |
| Error | ![library error dark](../../ui/src/androidHostTest/screenshots/library_error_dark.png) | ![library error light](../../ui/src/androidHostTest/screenshots/library_error_light.png) | ![library error amoled](../../ui/src/androidHostTest/screenshots/library_error_amoled.png) | — | — | — | — | — | — |
| Clear confirmation sheet | ![library sheet dark](../../ui/src/androidHostTest/screenshots/library_sheet_dark.png) | ![library sheet light](../../ui/src/androidHostTest/screenshots/library_sheet_light.png) | ![library sheet amoled](../../ui/src/androidHostTest/screenshots/library_sheet_amoled.png) | — | — | — | — | — | — |
| Overflow menu | ![library overflow dark](../../ui/src/androidHostTest/screenshots/library_overflow_dark.png) | ![library overflow light](../../ui/src/androidHostTest/screenshots/library_overflow_light.png) | ![library overflow amoled](../../ui/src/androidHostTest/screenshots/library_overflow_amoled.png) | — | — | — | — | — | — |
| Sort | ![library sort dark](../../ui/src/androidHostTest/screenshots/library_sort_dark.png) | — | — | — | — | — | — | — | — |

## Settings

The Settings screen, its switch rows, loading, empty, error and disabled states, the "Your sites" rows and the post-filters row ([`SettingsScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/settings/SettingsScreenshotTest.kt)). The full-screen goldens are captured on a very tall canvas so every section shows.

|  | Dark | Light | AMOLED | Dark, 2× font | Light, 2× font | AMOLED, 2× font | Dark, right to left |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Settings | ![settings dark](../../ui/src/androidHostTest/screenshots/settings_dark.png) | ![settings light](../../ui/src/androidHostTest/screenshots/settings_light.png) | ![settings amoled](../../ui/src/androidHostTest/screenshots/settings_amoled.png) | ![settings dark large](../../ui/src/androidHostTest/screenshots/settings_dark_large.png) | ![settings light large](../../ui/src/androidHostTest/screenshots/settings_light_large.png) | ![settings amoled large](../../ui/src/androidHostTest/screenshots/settings_amoled_large.png) | ![settings dark rtl](../../ui/src/androidHostTest/screenshots/settings_dark_rtl.png) |
| Your sites, right to left with Hebrew draft | — | — | — | — | — | — | ![settings dark rtl hebrew](../../ui/src/androidHostTest/screenshots/settings_dark_rtl_hebrew.png) |
| Address typed in Your sites | ![settings typed dark](../../ui/src/androidHostTest/screenshots/settings_typed_dark.png) | — | — | — | — | — | — |
| Switch rows | ![settings switch dark](../../ui/src/androidHostTest/screenshots/settings_switch_dark.png) | ![settings switch light](../../ui/src/androidHostTest/screenshots/settings_switch_light.png) | ![settings switch amoled](../../ui/src/androidHostTest/screenshots/settings_switch_amoled.png) | — | — | — | — |
| Disabled row | ![settings disabled dark](../../ui/src/androidHostTest/screenshots/settings_disabled_dark.png) | — | — | — | — | — | — |
| Loading | ![settings loading dark](../../ui/src/androidHostTest/screenshots/settings_loading_dark.png) | — | — | — | — | — | — |
| Empty | ![settings empty dark](../../ui/src/androidHostTest/screenshots/settings_empty_dark.png) | — | — | — | — | — | ![settings empty dark rtl](../../ui/src/androidHostTest/screenshots/settings_empty_dark_rtl.png) |
| Error | ![settings error dark](../../ui/src/androidHostTest/screenshots/settings_error_dark.png) | — | — | — | — | — | — |
| Post-filters row, 600 dp | ![settings post filters dark 600](../../ui/src/androidHostTest/screenshots/settings_post_filters_dark_600.png) | — | — | — | — | — | — |

## Settings link rows

History (a chevron) beside Help and GitHub (the external-link mark), at the Phase 3 window widths ([`SettingsLinkScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/settings/SettingsLinkScreenshotTest.kt)).

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![settings links dark 600](../../ui/src/androidHostTest/screenshots/settings_links_dark_600.png) | ![settings links light 600](../../ui/src/androidHostTest/screenshots/settings_links_light_600.png) | — | — |
| 700 dp | ![settings links dark 700](../../ui/src/androidHostTest/screenshots/settings_links_dark_700.png) | ![settings links light 700](../../ui/src/androidHostTest/screenshots/settings_links_light_700.png) | — | — |
| 840 dp | ![settings links dark 840](../../ui/src/androidHostTest/screenshots/settings_links_dark_840.png) | ![settings links light 840](../../ui/src/androidHostTest/screenshots/settings_links_light_840.png) | ![settings links rtl 840](../../ui/src/androidHostTest/screenshots/settings_links_rtl_840.png) | — |
| 1024 dp | ![settings links dark 1024](../../ui/src/androidHostTest/screenshots/settings_links_dark_1024.png) | ![settings links light 1024](../../ui/src/androidHostTest/screenshots/settings_links_light_1024.png) | — | ![settings links large 1024](../../ui/src/androidHostTest/screenshots/settings_links_large_1024.png) |

## Post-filter editor

The post-filter editor at the Phase 3 window widths. Every capture includes a stored rejected pattern and a rejected draft, shown inline ([`PostFilterEditorScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/settings/PostFilterEditorScreenshotTest.kt)).

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![post filter editor dark 600](../../ui/src/androidHostTest/screenshots/post_filter_editor_dark_600.png) | ![post filter editor light 600](../../ui/src/androidHostTest/screenshots/post_filter_editor_light_600.png) | — | — |
| 700 dp | ![post filter editor dark 700](../../ui/src/androidHostTest/screenshots/post_filter_editor_dark_700.png) | ![post filter editor light 700](../../ui/src/androidHostTest/screenshots/post_filter_editor_light_700.png) | — | — |
| 840 dp | ![post filter editor dark 840](../../ui/src/androidHostTest/screenshots/post_filter_editor_dark_840.png) | ![post filter editor light 840](../../ui/src/androidHostTest/screenshots/post_filter_editor_light_840.png) | ![post filter editor rtl 840](../../ui/src/androidHostTest/screenshots/post_filter_editor_rtl_840.png) | — |
| 1024 dp | ![post filter editor dark 1024](../../ui/src/androidHostTest/screenshots/post_filter_editor_dark_1024.png) | ![post filter editor light 1024](../../ui/src/androidHostTest/screenshots/post_filter_editor_light_1024.png) | — | ![post filter editor large 1024](../../ui/src/androidHostTest/screenshots/post_filter_editor_large_1024.png) |

## Sheets

How sheets are presented at the Phase 3 window widths: 600 dp is the phone bottom sheet, and 700 dp and wider (when the window is at least 600 dp tall) fill the window ([`SheetPresentationScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/chrome/SheetPresentationScreenshotTest.kt)).

**Sheet presentation (appearance rows: Dark, Light, AMOLED)**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![sheet window dark 600](../../ui/src/androidHostTest/screenshots/sheet_window_dark_600.png) | ![sheet window light 600](../../ui/src/androidHostTest/screenshots/sheet_window_light_600.png) | — | — |
| 700 dp | ![sheet window dark 700](../../ui/src/androidHostTest/screenshots/sheet_window_dark_700.png) | ![sheet window light 700](../../ui/src/androidHostTest/screenshots/sheet_window_light_700.png) | — | — |
| 840 dp | ![sheet window dark 840](../../ui/src/androidHostTest/screenshots/sheet_window_dark_840.png) | ![sheet window light 840](../../ui/src/androidHostTest/screenshots/sheet_window_light_840.png) | ![sheet window rtl 840](../../ui/src/androidHostTest/screenshots/sheet_window_rtl_840.png) | — |
| 1024 dp | ![sheet window dark 1024](../../ui/src/androidHostTest/screenshots/sheet_window_dark_1024.png) | ![sheet window light 1024](../../ui/src/androidHostTest/screenshots/sheet_window_light_1024.png) | — | ![sheet window large 1024](../../ui/src/androidHostTest/screenshots/sheet_window_large_1024.png) |

**Settings choice sheet (theme)**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![sheet settings dark 600](../../ui/src/androidHostTest/screenshots/sheet_settings_dark_600.png) | ![sheet settings light 600](../../ui/src/androidHostTest/screenshots/sheet_settings_light_600.png) | — | — |
| 700 dp | ![sheet settings dark 700](../../ui/src/androidHostTest/screenshots/sheet_settings_dark_700.png) | ![sheet settings light 700](../../ui/src/androidHostTest/screenshots/sheet_settings_light_700.png) | — | — |
| 840 dp | ![sheet settings dark 840](../../ui/src/androidHostTest/screenshots/sheet_settings_dark_840.png) | ![sheet settings light 840](../../ui/src/androidHostTest/screenshots/sheet_settings_light_840.png) | ![sheet settings rtl 840](../../ui/src/androidHostTest/screenshots/sheet_settings_rtl_840.png) | — |
| 1024 dp | ![sheet settings dark 1024](../../ui/src/androidHostTest/screenshots/sheet_settings_dark_1024.png) | ![sheet settings light 1024](../../ui/src/androidHostTest/screenshots/sheet_settings_light_1024.png) | — | ![sheet settings large 1024](../../ui/src/androidHostTest/screenshots/sheet_settings_large_1024.png) |

**Feed layout sheet**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![sheet feed dark 600](../../ui/src/androidHostTest/screenshots/sheet_feed_dark_600.png) | ![sheet feed light 600](../../ui/src/androidHostTest/screenshots/sheet_feed_light_600.png) | — | — |
| 700 dp | ![sheet feed dark 700](../../ui/src/androidHostTest/screenshots/sheet_feed_dark_700.png) | ![sheet feed light 700](../../ui/src/androidHostTest/screenshots/sheet_feed_light_700.png) | — | — |

**Catalog sort sheet**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![sheet catalog dark 600](../../ui/src/androidHostTest/screenshots/sheet_catalog_dark_600.png) | ![sheet catalog light 600](../../ui/src/androidHostTest/screenshots/sheet_catalog_light_600.png) | — | — |
| 700 dp | ![sheet catalog dark 700](../../ui/src/androidHostTest/screenshots/sheet_catalog_dark_700.png) | ![sheet catalog light 700](../../ui/src/androidHostTest/screenshots/sheet_catalog_light_700.png) | — | — |

**Library clear confirmation sheet**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![sheet library dark 600](../../ui/src/androidHostTest/screenshots/sheet_library_dark_600.png) | ![sheet library light 600](../../ui/src/androidHostTest/screenshots/sheet_library_light_600.png) | — | — |
| 700 dp | ![sheet library dark 700](../../ui/src/androidHostTest/screenshots/sheet_library_dark_700.png) | ![sheet library light 700](../../ui/src/androidHostTest/screenshots/sheet_library_light_700.png) | — | — |

**First-run theme sheet**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![sheet first run dark 600](../../ui/src/androidHostTest/screenshots/sheet_first_run_dark_600.png) | ![sheet first run light 600](../../ui/src/androidHostTest/screenshots/sheet_first_run_light_600.png) | — | — |
| 700 dp | ![sheet first run dark 700](../../ui/src/androidHostTest/screenshots/sheet_first_run_dark_700.png) | ![sheet first run light 700](../../ui/src/androidHostTest/screenshots/sheet_first_run_light_700.png) | — | — |

## Archive (deleted-thread archive lookup)

The archive offer, loading and error states shown with the thread-not-found screen, and the archived copy screen, at the Phase 3 window widths ([`ArchiveScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/archive/ArchiveScreenshotTest.kt)).

**Archive offer (thread not found)**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![archive offer dark 600](../../ui/src/androidHostTest/screenshots/archive_offer_dark_600.png) | ![archive offer light 600](../../ui/src/androidHostTest/screenshots/archive_offer_light_600.png) | — | — |
| 700 dp | ![archive offer dark 700](../../ui/src/androidHostTest/screenshots/archive_offer_dark_700.png) | ![archive offer light 700](../../ui/src/androidHostTest/screenshots/archive_offer_light_700.png) | — | — |
| 840 dp | ![archive offer dark 840](../../ui/src/androidHostTest/screenshots/archive_offer_dark_840.png) | ![archive offer light 840](../../ui/src/androidHostTest/screenshots/archive_offer_light_840.png) | ![archive offer rtl 840](../../ui/src/androidHostTest/screenshots/archive_offer_rtl_840.png) | — |
| 1024 dp | ![archive offer dark 1024](../../ui/src/androidHostTest/screenshots/archive_offer_dark_1024.png) | ![archive offer light 1024](../../ui/src/androidHostTest/screenshots/archive_offer_light_1024.png) | — | ![archive offer large 1024](../../ui/src/androidHostTest/screenshots/archive_offer_large_1024.png) |

**Archive loading**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![archive loading dark 600](../../ui/src/androidHostTest/screenshots/archive_loading_dark_600.png) | ![archive loading light 600](../../ui/src/androidHostTest/screenshots/archive_loading_light_600.png) | — | — |
| 700 dp | ![archive loading dark 700](../../ui/src/androidHostTest/screenshots/archive_loading_dark_700.png) | ![archive loading light 700](../../ui/src/androidHostTest/screenshots/archive_loading_light_700.png) | — | — |
| 840 dp | ![archive loading dark 840](../../ui/src/androidHostTest/screenshots/archive_loading_dark_840.png) | ![archive loading light 840](../../ui/src/androidHostTest/screenshots/archive_loading_light_840.png) | ![archive loading rtl 840](../../ui/src/androidHostTest/screenshots/archive_loading_rtl_840.png) | — |
| 1024 dp | ![archive loading dark 1024](../../ui/src/androidHostTest/screenshots/archive_loading_dark_1024.png) | ![archive loading light 1024](../../ui/src/androidHostTest/screenshots/archive_loading_light_1024.png) | — | ![archive loading large 1024](../../ui/src/androidHostTest/screenshots/archive_loading_large_1024.png) |

**Archived copy**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![archive copy dark 600](../../ui/src/androidHostTest/screenshots/archive_copy_dark_600.png) | ![archive copy light 600](../../ui/src/androidHostTest/screenshots/archive_copy_light_600.png) | — | — |
| 700 dp | ![archive copy dark 700](../../ui/src/androidHostTest/screenshots/archive_copy_dark_700.png) | ![archive copy light 700](../../ui/src/androidHostTest/screenshots/archive_copy_light_700.png) | — | — |
| 840 dp | ![archive copy dark 840](../../ui/src/androidHostTest/screenshots/archive_copy_dark_840.png) | ![archive copy light 840](../../ui/src/androidHostTest/screenshots/archive_copy_light_840.png) | ![archive copy rtl 840](../../ui/src/androidHostTest/screenshots/archive_copy_rtl_840.png) | — |
| 1024 dp | ![archive copy dark 1024](../../ui/src/androidHostTest/screenshots/archive_copy_dark_1024.png) | ![archive copy light 1024](../../ui/src/androidHostTest/screenshots/archive_copy_light_1024.png) | — | ![archive copy large 1024](../../ui/src/androidHostTest/screenshots/archive_copy_large_1024.png) |

**Archive error (offline)**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![archive error dark 600](../../ui/src/androidHostTest/screenshots/archive_error_dark_600.png) | ![archive error light 600](../../ui/src/androidHostTest/screenshots/archive_error_light_600.png) | — | — |
| 700 dp | ![archive error dark 700](../../ui/src/androidHostTest/screenshots/archive_error_dark_700.png) | ![archive error light 700](../../ui/src/androidHostTest/screenshots/archive_error_light_700.png) | — | — |
| 840 dp | ![archive error dark 840](../../ui/src/androidHostTest/screenshots/archive_error_dark_840.png) | ![archive error light 840](../../ui/src/androidHostTest/screenshots/archive_error_light_840.png) | ![archive error rtl 840](../../ui/src/androidHostTest/screenshots/archive_error_rtl_840.png) | — |
| 1024 dp | ![archive error dark 1024](../../ui/src/androidHostTest/screenshots/archive_error_dark_1024.png) | ![archive error light 1024](../../ui/src/androidHostTest/screenshots/archive_error_light_1024.png) | — | ![archive error large 1024](../../ui/src/androidHostTest/screenshots/archive_error_large_1024.png) |

## First run

The first-run steps: home, theme sheet, boards and privacy sheet, with failed and empty states ([`FirstRunScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/onboarding/FirstRunScreenshotTest.kt)).

|  | Dark | Light | AMOLED | Dark, 2× font | Light, 2× font | AMOLED, 2× font | Dark, right to left |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Home step | ![first run home dark](../../ui/src/androidHostTest/screenshots/first_run_home_dark.png) | ![first run home light](../../ui/src/androidHostTest/screenshots/first_run_home_light.png) | ![first run home amoled](../../ui/src/androidHostTest/screenshots/first_run_home_amoled.png) | ![first run home dark large](../../ui/src/androidHostTest/screenshots/first_run_home_dark_large.png) | ![first run home light large](../../ui/src/androidHostTest/screenshots/first_run_home_light_large.png) | ![first run home amoled large](../../ui/src/androidHostTest/screenshots/first_run_home_amoled_large.png) | ![first run home dark rtl](../../ui/src/androidHostTest/screenshots/first_run_home_dark_rtl.png) |
| Home step failed | ![first run home failed dark](../../ui/src/androidHostTest/screenshots/first_run_home_failed_dark.png) | — | — | — | — | — | — |
| Theme sheet | ![first run theme dark](../../ui/src/androidHostTest/screenshots/first_run_theme_dark.png) | ![first run theme light](../../ui/src/androidHostTest/screenshots/first_run_theme_light.png) | ![first run theme amoled](../../ui/src/androidHostTest/screenshots/first_run_theme_amoled.png) | ![first run theme dark large](../../ui/src/androidHostTest/screenshots/first_run_theme_dark_large.png) | — | — | — |
| Theme sheet failed | ![first run theme failed dark](../../ui/src/androidHostTest/screenshots/first_run_theme_failed_dark.png) | — | — | — | — | — | — |
| Boards step | ![first run boards dark](../../ui/src/androidHostTest/screenshots/first_run_boards_dark.png) | ![first run boards light](../../ui/src/androidHostTest/screenshots/first_run_boards_light.png) | ![first run boards amoled](../../ui/src/androidHostTest/screenshots/first_run_boards_amoled.png) | ![first run boards dark large](../../ui/src/androidHostTest/screenshots/first_run_boards_dark_large.png) | ![first run boards light large](../../ui/src/androidHostTest/screenshots/first_run_boards_light_large.png) | ![first run boards amoled large](../../ui/src/androidHostTest/screenshots/first_run_boards_amoled_large.png) | ![first run boards dark rtl](../../ui/src/androidHostTest/screenshots/first_run_boards_dark_rtl.png) |
| Boards step, empty | ![first run boards empty dark](../../ui/src/androidHostTest/screenshots/first_run_boards_empty_dark.png) | — | — | — | — | — | ![first run boards empty dark rtl](../../ui/src/androidHostTest/screenshots/first_run_boards_empty_dark_rtl.png) |
| Boards step, failed | ![first run boards failed dark](../../ui/src/androidHostTest/screenshots/first_run_boards_failed_dark.png) | — | — | — | — | — | — |
| No sites | ![first run no sites dark](../../ui/src/androidHostTest/screenshots/first_run_no_sites_dark.png) | — | — | — | — | — | ![first run no sites dark rtl](../../ui/src/androidHostTest/screenshots/first_run_no_sites_dark_rtl.png) |
| Privacy sheet | ![first run privacy dark](../../ui/src/androidHostTest/screenshots/first_run_privacy_dark.png) | — | — | ![first run privacy dark large](../../ui/src/androidHostTest/screenshots/first_run_privacy_dark_large.png) | — | — | ![first run privacy dark rtl](../../ui/src/androidHostTest/screenshots/first_run_privacy_dark_rtl.png) |

## Media viewer

The full-window media viewer behind `ScreenFlags.MEDIA_VIEWER`, which stays off: image with chrome, chrome hidden, spoiler cover, video still, loading and failed, at the Phase 3 window widths ([`MediaViewerScreenshotTest`](../../ui/src/androidHostTest/kotlin/com/orbin/ui/media/MediaViewerScreenshotTest.kt)). Image, spoiler and video still also have AMOLED at 840 dp. Image and failed also have a 2× font capture at 600 dp. The names and behavior are specified in [Media viewer chrome](media-viewer.md).

**Image (chrome visible)**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) | AMOLED |
| --- | --- | --- | --- | --- | --- |
| 600 dp | ![media viewer image dark 600](../../ui/src/androidHostTest/screenshots/media_viewer_image_dark_600.png) | ![media viewer image light 600](../../ui/src/androidHostTest/screenshots/media_viewer_image_light_600.png) | — | ![media viewer image large 600](../../ui/src/androidHostTest/screenshots/media_viewer_image_large_600.png) | — |
| 700 dp | ![media viewer image dark 700](../../ui/src/androidHostTest/screenshots/media_viewer_image_dark_700.png) | ![media viewer image light 700](../../ui/src/androidHostTest/screenshots/media_viewer_image_light_700.png) | — | — | — |
| 840 dp | ![media viewer image dark 840](../../ui/src/androidHostTest/screenshots/media_viewer_image_dark_840.png) | ![media viewer image light 840](../../ui/src/androidHostTest/screenshots/media_viewer_image_light_840.png) | ![media viewer image rtl 840](../../ui/src/androidHostTest/screenshots/media_viewer_image_rtl_840.png) | — | ![media viewer image amoled 840](../../ui/src/androidHostTest/screenshots/media_viewer_image_amoled_840.png) |
| 1024 dp | ![media viewer image dark 1024](../../ui/src/androidHostTest/screenshots/media_viewer_image_dark_1024.png) | ![media viewer image light 1024](../../ui/src/androidHostTest/screenshots/media_viewer_image_light_1024.png) | — | ![media viewer image large 1024](../../ui/src/androidHostTest/screenshots/media_viewer_image_large_1024.png) | — |

**Chrome hidden**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![media viewer chrome hidden dark 600](../../ui/src/androidHostTest/screenshots/media_viewer_chrome_hidden_dark_600.png) | ![media viewer chrome hidden light 600](../../ui/src/androidHostTest/screenshots/media_viewer_chrome_hidden_light_600.png) | — | — |
| 700 dp | ![media viewer chrome hidden dark 700](../../ui/src/androidHostTest/screenshots/media_viewer_chrome_hidden_dark_700.png) | ![media viewer chrome hidden light 700](../../ui/src/androidHostTest/screenshots/media_viewer_chrome_hidden_light_700.png) | — | — |
| 840 dp | ![media viewer chrome hidden dark 840](../../ui/src/androidHostTest/screenshots/media_viewer_chrome_hidden_dark_840.png) | ![media viewer chrome hidden light 840](../../ui/src/androidHostTest/screenshots/media_viewer_chrome_hidden_light_840.png) | ![media viewer chrome hidden rtl 840](../../ui/src/androidHostTest/screenshots/media_viewer_chrome_hidden_rtl_840.png) | — |
| 1024 dp | ![media viewer chrome hidden dark 1024](../../ui/src/androidHostTest/screenshots/media_viewer_chrome_hidden_dark_1024.png) | ![media viewer chrome hidden light 1024](../../ui/src/androidHostTest/screenshots/media_viewer_chrome_hidden_light_1024.png) | — | ![media viewer chrome hidden large 1024](../../ui/src/androidHostTest/screenshots/media_viewer_chrome_hidden_large_1024.png) |

**Spoiler cover**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) | AMOLED |
| --- | --- | --- | --- | --- | --- |
| 600 dp | ![media viewer spoiler dark 600](../../ui/src/androidHostTest/screenshots/media_viewer_spoiler_dark_600.png) | ![media viewer spoiler light 600](../../ui/src/androidHostTest/screenshots/media_viewer_spoiler_light_600.png) | — | — | — |
| 700 dp | ![media viewer spoiler dark 700](../../ui/src/androidHostTest/screenshots/media_viewer_spoiler_dark_700.png) | ![media viewer spoiler light 700](../../ui/src/androidHostTest/screenshots/media_viewer_spoiler_light_700.png) | — | — | — |
| 840 dp | ![media viewer spoiler dark 840](../../ui/src/androidHostTest/screenshots/media_viewer_spoiler_dark_840.png) | ![media viewer spoiler light 840](../../ui/src/androidHostTest/screenshots/media_viewer_spoiler_light_840.png) | ![media viewer spoiler rtl 840](../../ui/src/androidHostTest/screenshots/media_viewer_spoiler_rtl_840.png) | — | ![media viewer spoiler amoled 840](../../ui/src/androidHostTest/screenshots/media_viewer_spoiler_amoled_840.png) |
| 1024 dp | ![media viewer spoiler dark 1024](../../ui/src/androidHostTest/screenshots/media_viewer_spoiler_dark_1024.png) | ![media viewer spoiler light 1024](../../ui/src/androidHostTest/screenshots/media_viewer_spoiler_light_1024.png) | — | ![media viewer spoiler large 1024](../../ui/src/androidHostTest/screenshots/media_viewer_spoiler_large_1024.png) | — |

**Video still**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) | AMOLED |
| --- | --- | --- | --- | --- | --- |
| 600 dp | ![media viewer video still dark 600](../../ui/src/androidHostTest/screenshots/media_viewer_video_still_dark_600.png) | ![media viewer video still light 600](../../ui/src/androidHostTest/screenshots/media_viewer_video_still_light_600.png) | — | — | — |
| 700 dp | ![media viewer video still dark 700](../../ui/src/androidHostTest/screenshots/media_viewer_video_still_dark_700.png) | ![media viewer video still light 700](../../ui/src/androidHostTest/screenshots/media_viewer_video_still_light_700.png) | — | — | — |
| 840 dp | ![media viewer video still dark 840](../../ui/src/androidHostTest/screenshots/media_viewer_video_still_dark_840.png) | ![media viewer video still light 840](../../ui/src/androidHostTest/screenshots/media_viewer_video_still_light_840.png) | ![media viewer video still rtl 840](../../ui/src/androidHostTest/screenshots/media_viewer_video_still_rtl_840.png) | — | ![media viewer video still amoled 840](../../ui/src/androidHostTest/screenshots/media_viewer_video_still_amoled_840.png) |
| 1024 dp | ![media viewer video still dark 1024](../../ui/src/androidHostTest/screenshots/media_viewer_video_still_dark_1024.png) | ![media viewer video still light 1024](../../ui/src/androidHostTest/screenshots/media_viewer_video_still_light_1024.png) | — | ![media viewer video still large 1024](../../ui/src/androidHostTest/screenshots/media_viewer_video_still_large_1024.png) | — |

**Loading**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![media viewer loading dark 600](../../ui/src/androidHostTest/screenshots/media_viewer_loading_dark_600.png) | ![media viewer loading light 600](../../ui/src/androidHostTest/screenshots/media_viewer_loading_light_600.png) | — | — |
| 700 dp | ![media viewer loading dark 700](../../ui/src/androidHostTest/screenshots/media_viewer_loading_dark_700.png) | ![media viewer loading light 700](../../ui/src/androidHostTest/screenshots/media_viewer_loading_light_700.png) | — | — |
| 840 dp | ![media viewer loading dark 840](../../ui/src/androidHostTest/screenshots/media_viewer_loading_dark_840.png) | ![media viewer loading light 840](../../ui/src/androidHostTest/screenshots/media_viewer_loading_light_840.png) | ![media viewer loading rtl 840](../../ui/src/androidHostTest/screenshots/media_viewer_loading_rtl_840.png) | — |
| 1024 dp | ![media viewer loading dark 1024](../../ui/src/androidHostTest/screenshots/media_viewer_loading_dark_1024.png) | ![media viewer loading light 1024](../../ui/src/androidHostTest/screenshots/media_viewer_loading_light_1024.png) | — | ![media viewer loading large 1024](../../ui/src/androidHostTest/screenshots/media_viewer_loading_large_1024.png) |

**Failed**

| Width | Dark | Light | Right to left (dark) | Largest font, 2× (dark) |
| --- | --- | --- | --- | --- |
| 600 dp | ![media viewer failed dark 600](../../ui/src/androidHostTest/screenshots/media_viewer_failed_dark_600.png) | ![media viewer failed light 600](../../ui/src/androidHostTest/screenshots/media_viewer_failed_light_600.png) | — | ![media viewer failed large 600](../../ui/src/androidHostTest/screenshots/media_viewer_failed_large_600.png) |
| 700 dp | ![media viewer failed dark 700](../../ui/src/androidHostTest/screenshots/media_viewer_failed_dark_700.png) | ![media viewer failed light 700](../../ui/src/androidHostTest/screenshots/media_viewer_failed_light_700.png) | — | — |
| 840 dp | ![media viewer failed dark 840](../../ui/src/androidHostTest/screenshots/media_viewer_failed_dark_840.png) | ![media viewer failed light 840](../../ui/src/androidHostTest/screenshots/media_viewer_failed_light_840.png) | ![media viewer failed rtl 840](../../ui/src/androidHostTest/screenshots/media_viewer_failed_rtl_840.png) | — |
| 1024 dp | ![media viewer failed dark 1024](../../ui/src/androidHostTest/screenshots/media_viewer_failed_dark_1024.png) | ![media viewer failed light 1024](../../ui/src/androidHostTest/screenshots/media_viewer_failed_light_1024.png) | — | ![media viewer failed large 1024](../../ui/src/androidHostTest/screenshots/media_viewer_failed_large_1024.png) |

## Redesigned screens without goldens yet

- AMOLED at the Phase 3 window widths exists for the media viewer image, spoiler and video still, each at 840 dp. The immersive image row includes an AMOLED golden at 600 dp. The other Phase 3 sets cover dark, light, right to left and 2× font.

## Marketing images in `docs/assets`

[`orbin-hero-screenshot.png`](../assets/orbin-hero-screenshot.png) and [`orbin-thread-screenshot.png`](../assets/orbin-thread-screenshot.png) are marketing illustrations for the README and website. They are drawn in HTML and rendered with Chromium by [`scripts/marketing/`](../../scripts/marketing/), not captured from the app, and the phone screens in them differ from the `:ui` goldens (for example the thread keeps a bottom tab bar and uses a different post layout). Use the goldens above for the actual GUI.
