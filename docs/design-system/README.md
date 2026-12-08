# Orbin design system

This is the design system for the shared `:ui` module. Android, iPhone, and iPad draw it with the same Compose code. Spacing, corner radius, and the type scale live in one file, [OrbinMetrics.kt](../../ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinMetrics.kt), so a later 4-pt pass can change the numbers without editing components. Color lives in [OrbinPalette.kt](../../ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinPalette.kt). Motion lives in [OrbinMotion.kt](../../ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinMotion.kt).

Dark is the reference theme. The app follows the system setting unless the reader overrides it. Wallpaper color is not used. AMOLED is an explicit choice, not the system dark theme.

## Color

Eight-digit values are Android `#AARRGGBB`. `color.scrim` is black at 86% opacity so a caption stays readable on bright media.

| Token | Light | Dark | AMOLED | Use |
| --- | --- | --- | --- | --- |
| `color.ground` | `#F7F6FC` | `#0E0B24` | `#000000` | Page ground |
| `color.surface` | `#EEECF8` | `#16123A` | `#0C0A1A` | List and reply ground |
| `color.raised` | `#FFFFFF` | `#1E1850` | `#15122B` | Cards and controls. Depth is a lighter surface, never a shadow |
| `color.text` | `#15122B` | `#F3F1FF` | `#F3F1FF` | Primary text |
| `color.muted` | `#5A5478` | `#B9B3D9` | `#B9B3D9` | Secondary text, counts, timestamps |
| `color.accentText` | `#6B28D0` | `#A78BFA` | `#A78BFA` | Violet used as text |
| `color.accentFill` | `#7C3AED` | `#7C3AED` | `#7C3AED` | Button fill |
| `color.accentOnFill` | `#FFFFFF` | `#FFFFFF` | `#FFFFFF` | Text on a filled button |
| `color.accentMark` | `#8B5CF6` | `#8B5CF6` | `#8B5CF6` | Icons, focus ring, and the violet end of the gradient only |
| `color.live` | `#0E7490` | `#22D3EE` | `#22D3EE` | Live, active, and new |
| `color.danger` | `#9F1239` | `#FECDD3` | `#FECDD3` | Errors |
| `color.caution` | `#854D0E` | `#FDE68A` | `#FDE68A` | Warnings |
| `color.positive` | `#065F46` | `#6EE7B7` | `#6EE7B7` | Success |
| `color.onMedia` | `#F3F1FF` | `#F3F1FF` | `#F3F1FF` | Caption text on the scrim |
| `color.scrim` | `#DB000000` | `#DB000000` | `#DB000000` | Caption band over media |
| `color.hairline` | `#D9D4EE` | `#3A3468` | `#2A2448` | Thin dividers |
| `color.immersive` | `#000000` | `#000000` | `#000000` | Immersive scroll and the media viewer, in every theme |

An accent override replaces only the violet roles (`color.accentText`, `color.accentFill`, `color.accentOnFill`, `color.accentMark`). `color.live`, `color.danger`, `color.caution`, and `color.positive` do not change with the accent. Violet is the only built-in accent. The theme still accepts another accent value when one is added later.

The violet-to-live gradient is used only on the active tab, the focus ring, and the immersive progress bar. Glow is that ring. AMOLED draws it as a thin edge. There are no shadows.

## Contrast

Body text is at least 4.5:1 on every surface it is drawn on, including each depth tint and each built-in accent. `color.accentMark` is not body text; icons and the focus ring meet 3:1.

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

Seven roles share a 4-pt scale from 12 to 28. Sizes and line heights are both on that grid. The scale follows the system font size (Dynamic Type on iOS, font scale on Android) and an in-app multiplier on top of it. Counts and timestamps use tabular figures.

| Token | Size | Line height | Weight | Use |
| --- | --- | --- | --- | --- |
| `type.caption` | 12sp | 16sp | 400 | Badges |
| `type.meta` | 12sp | 16sp | 500 | Secondary lines |
| `type.label` | 16sp | 20sp | 500 | Buttons and names |
| `type.body` | 16sp | 24sp | 400 | Reply body |
| `type.title` | 20sp | 28sp | 600 | Post titles |
| `type.headline` | 24sp | 32sp | 700 | State titles |
| `type.display` | 28sp | 36sp | 700 | Largest display step |

## Shape

| Token | Value | Use |
| --- | --- | --- |
| `shape.thumbnail` | 8dp | Media thumbnails |
| `shape.control` | 16dp | Buttons and badges |
| `shape.card` | 20dp | Cards |
| `shape.sheet` | 28dp | Sheets |

## Spacing and density

Compact is the default. A phone shows about seven threads: a 64dp thumbnail, tight vertical padding, and a hairline between rows. Card density is defined so a card layout can be offered later. Every value below is a multiple of 4 except `size.touchIos` (the platform minimum) and `size.divider` (a hairline stroke).

| Token | Value | Use |
| --- | --- | --- |
| `space.edge` | 4dp | Tight inset and the new-reply edge |
| `space.tight` | 8dp | Compact vertical padding and reply indent |
| `space.inset` | 12dp | Compact horizontal padding |
| `space.screen` | 16dp | Screen and card padding |
| `space.section` | 24dp | Space around an empty or error state |
| `size.compactThumbnail` | 64dp | List thumbnail. Fixed before the image loads |
| `size.cardThumbnail` | 96dp | Card density thumbnail |
| `size.focusRing` | 8dp | Focus ring on light and dark |
| `size.focusEdge` | 4dp | Focus ring on AMOLED |
| `size.touchAndroid` | 48dp | Minimum touch target on Android |
| `size.touchIos` | 44dp | Minimum touch target on iOS |
| `size.divider` | 1dp | Hairline between rows |
| `size.icon` | 16dp | Icon drawing size inside the larger target |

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

Standard easing is cubic-bezier(0.2, 0, 0, 1). Decelerate, also the emphasized curve, is cubic-bezier(0.05, 0.7, 0.1, 1). Accelerate is cubic-bezier(0.3, 0, 0.8, 0.15). The viewer opens on decelerate and closes on accelerate. Swipes use a spring. Reduce Motion turns ordinary transitions, including swipe springs, into a linear crossfade at `motion.standard`. The viewer open and close instead become a linear crossfade at `motion.viewerReducedCrossfade`. Reduce Motion also turns off auto-advance in the immersive scroll.

## Components

`MediaImage` sizes its box from the reported width and height before the bytes arrive, so the layout does not jump. A spoiler draws a cover and does not request the image until the reader taps. Video shows a play mark. GIF shows a GIF mark. A failed load shows Try again.

`PostRow` is the compact list row. Its thumbnail is a fixed `LIST_THUMB_SIZE` square (64dp), centre-cropped, with `LIST_THUMB_RADIUS` (4dp) corners. A spoiler uses that same square and does not request the image until the tap. The title, board, tabular reply count and time sit beside it, with a hairline under the row. `PostCard` is the card form and uses the card density tokens. `ReplyRow` is flat. Depth is an accent-colored edge, not a deep indent. The original poster is marked OP in the live color. A new reply has a thin live-colored edge and a visible NEW label that screen readers announce.

`SkeletonState`, `EmptyState`, and `ErrorState` are the shared state views. ErrorState includes Try again. `CaptionScrim` puts light text on the solid scrim so the caption meets the contrast table on bright and dark media.

Strings the reader sees come from Compose resources.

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
