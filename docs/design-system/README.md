# Orbin design system

This is the design system for the shared `:ui` module. Android, iPhone, and iPad draw it with the same Compose code. Spacing, corner radius, type, and control sizes live in one file, [OrbinMetrics.kt](../../ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinMetrics.kt). Color lives in [OrbinPalette.kt](../../ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinPalette.kt). Motion lives in [OrbinMotion.kt](../../ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinMotion.kt).

To see the redesigned screens themselves, open the [design gallery](gallery.md), which collects every `:ui` screenshot-test golden in one place.

The Phase 3 icon rail and labeled sidebar are specified in [sidebar.md](sidebar.md). That page is the design for a later implementation PR. Proposed tokens live there until they exist in `OrbinMetrics`. The tables below stay the tokens that already exist in code.

Dark is the reference theme. The app follows the system setting unless the reader overrides it. Wallpaper color is not used. AMOLED is an explicit choice, not the system dark theme.

Spacing is a 4 dp grid. The type scale is not: each role has the size and line height below, and the line height stays at least 1.2 times the size. Strokes, the pill, the 1.5 dp rings, the 22 dp switch thumb, and the 3 dp thumb inset are not spacing steps.

## Color

Eight-digit values are Android `#AARRGGBB`. `color.scrim` is black at 86% opacity so a caption stays readable on bright media. Switch colours are opaque. They do not carry an alpha.

| Token | Light | Dark | AMOLED | Use |
| --- | --- | --- | --- | --- |
| `color.ground` | `#F7F6FC` | `#0E0B24` | `#000000` | Page ground |
| `color.surface` | `#EEECF8` | `#16123A` | `#0C0A1A` | List and reply ground |
| `color.raised` | `#FFFFFF` | `#1E1850` | `#15122B` | Cards, controls, and skeletons. Depth is a lighter surface, never a shadow |
| `color.text` | `#15122B` | `#F3F1FF` | `#F3F1FF` | Primary text |
| `color.muted` | `#5A5478` | `#B9B3D9` | `#B9B3D9` | Secondary text, counts, timestamps, and the reply rail |
| `color.accentText` | `#6B28D0` | `#A78BFA` | `#A78BFA` | Violet used as text |
| `color.accentFill` | `#7C3AED` | `#7C3AED` | `#7C3AED` | Button fill and the on-switch track |
| `color.accentOnFill` | `#FFFFFF` | `#FFFFFF` | `#FFFFFF` | Text on a filled button, and the on-switch thumb |
| `color.accentMark` | `#8B5CF6` | `#8B5CF6` | `#8B5CF6` | Icons, the focus ring, and the violet end of the gradient |
| `color.live` | `#0E7490` | `#22D3EE` | `#22D3EE` | Live, active, and new |
| `color.danger` | `#9F1239` | `#FECDD3` | `#FECDD3` | Errors |
| `color.caution` | `#854D0E` | `#FDE68A` | `#FDE68A` | Warnings |
| `color.positive` | `#065F46` | `#6EE7B7` | `#6EE7B7` | Success |
| `color.onMedia` | `#FFFFFF` | `#FFFFFF` | `#FFFFFF` | Text and icons on media, the caption band, and badges |
| `color.scrim` | `#DB000000` | `#DB000000` | `#DB000000` | Modal shade. Black at 86% |
| `color.badge` | `#B3000000` | `#B3000000` | `#B3000000` | Count badge and the caption band. Black at 70% |
| `color.placeholder` | `#ECEAF5` | `#1E1850` | `#15122B` | Skeletons, media placeholders, and spoiler covers |
| `color.hairline` | `#D9D4EE` | `#3A3468` | `#2A2448` | Thin dividers |
| `color.immersive` | `#000000` | `#000000` | `#000000` | Immersive scroll and the media viewer, in every theme |
| `color.switchOffThumb` | `#8F89AD` | `#B9B3D9` | `#B9B3D9` | Dimmed thumb of an off switch |
| `color.switchOffTrack` | `#FFFFFF` | `#262432` | `#262432` | Flat track of an off switch |
| `color.switchOffRing` | `#726B90` | `#7A73AE` | `#7A73AE` | 1.5 dp ring on the off track |

Violet is the only accent. `color.live`, `color.danger`, `color.caution`, and `color.positive` do not change with it.

An off switch uses the three `color.switchOff*` colours as they are written: no translucency. The on switch is unchanged: `color.accentFill` track, `color.accentOnFill` thumb, no ring. Only the switch takes the off colours. The row label stays at full strength. A disabled control fades the whole row, label and switch, to 38% opacity, so a reader can tell it from off.

The violet-to-live gradient is the active tab and the immersive progress bar. The focus ring is a 1.5 dp stroke in `color.accentMark` on every theme. Keyboard focus draws it without remeasuring the row, and only when the keyboard was the last input. An edge-to-edge row draws the stroke inside its bounds, clear of the trailing divider. A card that already has a gutter draws the stroke outside. A pointer or a touch clears it. There are no shadows.

## Contrast

Body text is at least 4.5:1 on every surface it is drawn on. `color.accentMark` and the off-switch chrome are not body text; icons, the focus ring, and the off switch meet 3:1.

| Foreground | Background | Minimum ratio |
| --- | --- | --- |
| `color.text` | `color.ground` | 4.5 |
| `color.text` | `color.surface` | 4.5 |
| `color.text` | `color.raised` | 4.5 |
| `color.muted` | `color.ground` | 4.5 |
| `color.muted` | `color.surface` | 4.5 |
| `color.muted` | `color.raised` | 4.5 |
| `color.accentText` | `color.ground` | 4.5 |
| `color.accentText` | `color.surface` | 4.5 |
| `color.accentText` | `color.raised` | 4.5 |
| `color.live` | `color.ground` | 4.5 |
| `color.live` | `color.surface` | 4.5 |
| `color.danger` | `color.ground` | 4.5 |
| `color.caution` | `color.ground` | 4.5 |
| `color.positive` | `color.ground` | 4.5 |
| `color.accentOnFill` | `color.accentFill` | 4.5 |

`color.onMedia` is measured on `color.scrim` after that scrim is composited onto white and onto black. That pair is checked in the `:ui` contrast test.

## Type

Latin text uses the bundled Inter variable font, weight axis only, with its SIL Open Font License in the module. CJK and emoji use the platform fonts. Noto is not bundled.

Seven roles. Sizes and line heights follow this table, not a 4 pt grid. Each line height is at least 1.2 times the size. The scale follows the system font size (Dynamic Type on iOS, font scale on Android) and an in-app multiplier on top of it. Counts and timestamps use tabular figures. SPOILER adds 0.4 tracking. Uppercase section headers add 0.6.

| Token | Size | Line height | Weight | Use |
| --- | --- | --- | --- | --- |
| `type.caption` | 11sp | 14sp | 700 | Badges and SPOILER |
| `type.meta` | 12sp | 16sp | 500 | Secondary lines |
| `type.label` | 13sp | 16sp | 600 | Buttons, chips, and rows |
| `type.body` | 14sp | 20sp | 400 | Reply body |
| `type.title` | 15sp | 20sp | 600 | Post titles |
| `type.header` | 17sp | 22sp | 700 | Top bar, state, and dialog titles |
| `type.display` | 22sp | 28sp | 700 | Largest display step |

OP and NEW are the only weights outside 400–700. Both are 11/14 at 800, with 0.4 tracking.

| Token | Size | Line height | Weight | Tracking | Use |
| --- | --- | --- | --- | --- | --- |
| `type.opLabel` | 11sp | 14sp | 800 | 0.4 | OP label |
| `type.newLabel` | 11sp | 14sp | 800 | 0.4 | NEW reply label |

## Shape

`shape.listThumb` is the 4 dp corner on the 64 dp list thumbnail and its spoiler cover. Grid and filmstrip tiles stay at 8 dp.

| Token | Value | Use |
| --- | --- | --- |
| `shape.badge` | 4dp | Media badges, zoom chip, tags |
| `shape.listThumb` | 4dp | List thumbnail and spoiler cover |
| `shape.thumbnail` | 8dp | Grid tile, filmstrip tile, toast, leading icon |
| `shape.sheet` | 12dp | Sheets and dialogs |
| `shape.card` | 12dp | Choice cards. Same radius as `shape.sheet` |
| `shape.control` | pill | Buttons, chips, search fields, the new-count pill, switch track |

## Spacing and density

Compact is the default. A phone list row is at least 80 dp: a 64 dp thumbnail, 8 dp vertical padding, and 16 dp horizontal padding. The thumbnail-to-text gap is 12 dp. Card density is defined so a card layout can be offered later. `LIST_THUMB_SIZE` is the only definition of the 64 dp list thumbnail; compact density reads it.

The 4 dp grid covers the spacing and layout sizes below. It does not cover type. Named exceptions, each pinned to its value: `size.focusRing` and `size.switchOffRing` (1.5 dp), `size.focusRingInset` (2 dp), `size.switchThumb` (22 dp), `size.switchInset` (3 dp), and the system insets (`size.topInsetIos` 54, `size.bottomInsetIos` 34, `size.topInsetAndroid` 32, `size.bottomInsetAndroid` 24). `size.sidebarIndicator` is the 3 dp exception. `size.touchIos` is the platform minimum and `size.divider` is a hairline. Hover uses `OrbinMetrics.HOVER_ALPHA` (0.06), the alpha of `color.text` inside a hovered item.

| Token | Value | Use |
| --- | --- | --- |
| `space.zero` | 0dp | Empty step |
| `space.edge` | 4dp | Tight inset |
| `space.tight` | 8dp | Compact vertical padding |
| `space.inset` | 12dp | Thumbnail-to-text gap and reply indent |
| `space.screen` | 16dp | Screen and card padding |
| `space.section` | 24dp | Space around an empty or error state |
| `space.block` | 32dp | Large inset |
| `size.compactThumbnail` | 64dp | List thumbnail. Fixed before the image loads |
| `size.cardThumbnail` | 96dp | Card density thumbnail |
| `size.threadOpThumbnail` | 72dp | Opening-post thumbnail |
| `size.filmstrip` | 40dp | Viewer filmstrip tile |
| `size.leadingIcon` | 32dp | Board and settings leading tile |
| `size.rowListMin` | 80dp | Feed list row |
| `size.rowSettingsMin` | 52dp | Settings row |
| `size.rowGenericMin` | 48dp | Boards, library, and sheet rows |
| `size.sheetContentMax` | 560dp | Full-size sheet column. The raised ground still fills the window |
| `size.topBar` | 48dp | Top bar |
| `size.tabs` | 40dp | Sort tabs |
| `size.bottomNav` | 56dp | Bottom nav, plus the bottom inset |
| `size.sidebarIndicator` | 3dp | Selected sidebar and rail start-edge bar |
| `size.rail` | 80dp | Icon-only rail, excluding the start safe inset |
| `size.sidebar` | 240dp | Labeled sidebar from 840 dp up to, and not including, 1200 dp |
| `size.sidebarWide` | 280dp | Labeled sidebar at 1200 dp and wider |
| `size.sidebarWideMin` | 1200dp | Raw-dp threshold for the wide sidebar |
| `size.expandedWindow` | 840dp | Labeled sidebar from this width up, when the height is at least 600 dp |
| `size.detailMin` | 360dp | Minimum detail pane. Below this, the content is one pane |
| `size.buttonPrimary` | 40dp | Filled button |
| `size.buttonOutlined` | 36dp | Outlined button |
| `size.pillNew` | 36dp | New-count pill. Hit area extends to 48 dp |
| `size.chip` | 32dp | Filter and layout chips |
| `size.field` | 44dp | Search and address fields |
| `size.settingsSearch` | 40dp | Settings search field |
| `size.switchTrackWidth` | 48dp | Switch track width |
| `size.switchTrackHeight` | 28dp | Switch track height |
| `size.switchThumb` | 22dp | Switch thumb |
| `size.switchInset` | 3dp | Thumb inset from the track |
| `size.switchOffRing` | 1.5dp | Off-switch ring |
| `size.toast` | 48dp | Toast |
| `size.videoPlay` | 56dp | Round play and pause |
| `size.stateIcon` | 56dp | Empty and error icon circle |
| `size.focusRing` | 1.5dp | Focused field ring, every theme |
| `size.topInsetIos` | 54dp | Mockup status bar and Dynamic Island area |
| `size.bottomInsetIos` | 34dp | Mockup home indicator area |
| `size.topInsetAndroid` | 32dp | Mockup status bar area |
| `size.bottomInsetAndroid` | 24dp | Mockup gesture bar area |
| `size.touchAndroid` | 48dp | Minimum touch target on Android |
| `size.touchIos` | 44dp | Minimum touch target on iOS |
| `size.divider` | 1dp | Hairline between rows |
| `size.icon` | 16dp | Extra-small icon |
| `size.iconSmall` | 20dp | Small icon |
| `size.iconDefault` | 24dp | Default icon |
| `size.iconButton` | 48dp | Drawn icon button |
| `size.iconStateMin` | 28dp | Smallest empty or error icon |
| `size.iconStateMax` | 32dp | Largest empty or error icon |

Strokes are not spacing. The reply rail and the new-reply edge are both 2 dp, in muted and live.

| Token | Stroke | Use |
| --- | --- | --- |
| `size.replyRail` | 2dp | Reply depth rail, colour `color.muted` |
| `size.newReplyEdge` | 2dp | New-reply left edge, colour `color.live` |
| `size.tabIndicator` | 2dp | Active sort-tab underline |
| `size.chipRing` | 1dp | Selected chip ring |

| Token | Glyph | Use |
| --- | --- | --- |
| `size.iconBadge` | 10dp | Play glyph inside a media badge |

Mockup phone width. The app uses the real system insets; the inset tokens above are the mockup frames.

| Token | Frame | Use |
| --- | --- | --- |
| `frame.screenWidthPhone` | 390dp | Mockup phone width |

## Motion

| Token | Value | Use |
| --- | --- | --- |
| `motion.swift` | 100ms | Small feedback |
| `motion.standard` | 200ms | Ordinary transitions, and the usual Reduce Motion crossfade |
| `motion.emphasized` | 300ms | Emphasized transitions |
| `motion.settle` | 450ms | Long transitions |
| `motion.viewerOpen` | 220ms | Media viewer open, decelerate |
| `motion.viewerClose` | 180ms | Media viewer close, accelerate |
| `motion.viewerReducedCrossfade` | 120ms | Viewer open and close when Reduce Motion is on |

Standard easing is cubic-bezier(0.2, 0, 0, 1). Decelerate, also the emphasized curve, is cubic-bezier(0.05, 0.7, 0.1, 1). Accelerate is cubic-bezier(0.3, 0, 0.8, 0.15). The viewer opens on decelerate and closes on accelerate. Swipes use a spring. Reduce Motion turns ordinary transitions, including swipe springs, into a linear crossfade at `motion.standard`. The viewer open and close instead become a linear crossfade at `motion.viewerReducedCrossfade`. That shorter crossfade does not shorten the handoff. The handoff grace stays at least `motion.viewerOpen` (220 ms). Reduce Motion also turns off auto-advance in the immersive scroll.

## Components

`MediaImage` sizes its box from the reported width and height before the bytes arrive, so the layout does not jump. A spoiler draws a cover and does not request the image until the reader taps. Video shows a play mark. GIF shows a GIF mark. A failed load shows Try again. The full-screen viewer's chrome is specified in [Media viewer chrome](media-viewer.md).

`PostRow` is the compact list row. Its thumbnail is the one `LIST_THUMB_SIZE` square (64 dp), centre-cropped, with `LIST_THUMB_RADIUS` (4 dp) corners. A spoiler uses that same square and does not request the image until the tap. The title, board, tabular reply count and time sit beside it, with a hairline under the row. `PostCard` is the card form and uses the card density tokens. `ReplyRow` is flat. Depth is a 2 dp muted rail, the same colour at every level, not a tinted edge. The original poster is marked OP in the live color, at `type.opLabel` (11/14, weight 800, 0.4 tracking). A new reply has a 2 dp live-colored edge and a visible NEW label at `type.newLabel` (the same size, weight, and tracking) that screen readers announce.

`SettingsSwitchRow` is the settings switch. Off paints `color.switchOffTrack`, `color.switchOffRing`, and `color.switchOffThumb`, and leaves the label at full strength. On paints `color.accentFill` and a white thumb. Disabled fades the whole row to 38%.

`SkeletonState`, `EmptyState`, and `ErrorState` are the shared state views. ErrorState includes Try again. `CaptionScrim` puts white `type.caption` on a solid band of black at 70%, with a 24 dp fade from clear to that black directly above the band.

The phone tab bar, the icon rail, and the labeled sidebar are specified in [sidebar.md](sidebar.md). The phone layout shows the bottom bar. From 700 dp wide and 600 dp tall the rail or the sidebar replaces it.

Strings the reader sees come from Compose resources.

## Reading direction

Header rows, rails, and chrome follow the layout direction. Post text does not. `TextStyle.userText()` sets `textDirection` to `TextDirection.Content` and `textAlign` to `TextAlign.Start`, so a Latin post sits on the left in a right-to-left layout and an Arabic or Hebrew post sits on the right. `OrbinUserText` draws with that style.

`String.isolateLtr()` wraps a run in U+2066 and U+2069. `AnnotatedString.Builder.appendLtrIsolated` does the same inside a paragraph. URLs, quote-number links, dates, times, and counts use it, so each of those runs reads left to right inside a Hebrew or Arabic sentence. `String.isolateEmbeds()` finds each URL, each quote-number link, and each cross-board quote link in a paragraph and wraps that run with `isolateLtr()`. Screen-local direction logic is not a substitute.

## Gestures

The same gestures apply on every platform.

- Swipe actions on posts and replies, and a long-press menu with the same actions.
- Tap a video thumbnail anywhere on it to play.
- Edge swipe back. Android predictive back and the iOS edge swipe stay native, as do system share sheets.
- Tap the status bar or the top bar to scroll to the top.
- The jump bar opens the same destinations on every platform.
- Every gesture also has a button.

Touch targets stay at least 44pt on iOS and 48dp on Android even when the icon inside them is smaller. Layout mirrors for right-to-left. The largest system font size must not clip.

## Read-only

Orbin does not post, vote, or reply. No reply box and no send action belong in this system.
