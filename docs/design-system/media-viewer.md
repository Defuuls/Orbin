# Media viewer chrome

Design spec for the shared media viewer's chrome in `:ui`. The screen is Phase 2 step 3 in the [redesign plan](../redesign-plan.md). `ScreenFlags.MEDIA_VIEWER` stays off until the flag-flip step. Tokens, type, and motion are the [design system](README.md). Color values below are the violet `AccentChoice` already in `OrbinPalette.kt`.

This spec is the chrome. It does not specify playback. Video controls wait for the gated clean-room integration. Until that integration is gated, a video or audio file in this viewer is a still frame with a play badge. Tapping the badge opens the existing player. Tapping anywhere else on that page toggles the chrome.

## Decisions

A row marked **Behaviour change** is shipping behaviour this viewer does not keep. QA adds that row to the inventory.

| # | Decision | Reason |
| --- | --- | --- |
| 1 | **Behaviour change.** The pager is horizontal, matching the immersive section, and the order is mirrored in RTL. A vertical drag dismisses, from any file. `readerMediaSwipeToClose` does not carry over. | QA must not keep the old horizontal swipe-to-close. |
| 2 | **Behaviour change.** `size.viewerDismiss` is 96 dp, or a fling faster than 900 dp/s, on any file. | The gallery's close distance is 96 dp; the native close also commits on a fast fling, and only on the first file. |
| 3 | While zoomed there is no dismiss. One finger pans, and the reader zooms out first. | A zoomed drag already pans, and a dismiss would fight that pan. |
| 4 | **Behaviour change.** Double-tap zooms to `scale.viewerDoubleTap` (2.0). Double-tap again returns to fit. Save is a bar action. Save-on-double-tap removed; approved by CEO; on the TestFlight checklist. | The shipping image and video views save on double-tap. |
| 5 | **Behaviour change.** The spoiler cover is a `color.placeholder` field with no blur, so a covered file never loads its bytes. The reveal control uses `ui_spoiler_reveal`. The reveal is stored by `ThreadFile.key`. There is no `size.viewerSpoilerBlur`. | The gallery cover is black, says "Spoiler — tap to reveal", and is keyed by source URL. |
| 6 | **Behaviour change.** On a video page, tapping the centered play badge opens the existing player. Tapping anywhere else toggles the chrome. | The shipping viewer plays the video in place. |
| 7 | **Behaviour change.** The viewer's video badge is a centered `size.videoPlay` (56 dp) play glyph on a `color.scrim` circle, named "Play video". The 10 dp thumbnail chip stays at the top end of thumbnails. | The thumbnail chip is a different surface and does not change. |
| 8 | If the file cannot be staged, share its link. Nothing opens only when there is no file and no link. | This keeps `MediaFileShare`. |
| 9 | **Behaviour change.** The implementation PR adds an optional source-anchor rect to `ShareSheet`. On iPad the popover anchors to the share button. With no anchor it uses `anchorToMiddleOf`. | The popover currently anchors to the middle of the presenter. |
| 10 | Save uses `:platform` `SaveToLibrary`. The default is a private copy in the app's Downloads storage, which is registered on the Downloads list. A photo or video is copied to the system Photos library only after the reader confirms. The flag stays off. | A silent export to Photos is not allowed. |
| 11 | **Behaviour change.** More lists File info (name, size, dimensions), Copy link, and Open in browser. Playback rows arrive with video. | The shipping overflow is a playback and info menu. |
| 12 | **Behaviour change.** Close is `OrbinIcons.Clear` on a `color.scrim` circle. It stays visible, its target is the platform minimum, and the overlay does not use `OrbinTopBar`. | The shipping bar hides Close with the chrome and draws a back chevron. |
| 13 | **Behaviour change.** Close is pinned to the window's start edge, inside the safe area. Only the caption and the action row are capped at `size.viewerChromeMax` (560 dp), centered. | 560 dp is the sheet column, and the media stays full-window. |
| 14 | **Behaviour change.** The page count is "n of N", centered in the top bar, with both numbers in `isolateLtr`. Dots are not used. | The shipping count is `2/7` and does not isolate the digits. |
| 15 | **Behaviour change.** Retry after 800 ms and again after 2,400 ms, then show Retry. The message is `ui_error_body`, plus the encrypted-DNS hint on a network failure. It never shows exception text. | Those delays are the native viewer's automatic retries, and network failures already carry the hint. |
| 16 | **Behaviour change.** Space toggles the chrome only when no button has focus. Left and Right follow the visual order, so they are swapped in RTL. j is next and k is previous. Esc closes. | j and k are already Next and Previous, and Space must not steal a focused button. |
| 17 | **Behaviour change.** Accessibility custom actions: Next, Previous, Zoom in, and Zoom out. On windows 700 dp and wider, previous and next arrow buttons sit at the edges. | Every gesture needs another way to do it, including on a phone where the arrows are hidden. |
| 18 | `OrbinUserText` and `UserText.kt` are not changed. The viewer shortens the file name and caption itself, inside its own screen code. Measure the line, truncate with an ellipsis at the end, then call `isolateEmbeds()` so the closing isolate survives the ellipsis and the direction stays correct in RTL. The caption is still capped at `viewerChromeMax` 560 dp. | The rule against editing shared `:ui` stands. |
| 19 | Targets use `Modifier.touchTarget()`: 48 dp on Android and 44 pt on iOS. | That helper is already the platform floor. |
| 20 | Remove `size.viewerActionWidth` and `size.viewerActionHeight`. Actions use the touch target. | Both constants have no caller. |
| 21 | Goldens are the 60 names from the first list, plus `amoled_840` for image, spoiler, and video still, and `large_600` for image and failed. 65 files, listed below. | T2 asks for AMOLED and for the largest font, covered here by these five extra captures. |
| 22 | **Behaviour change.** The ground is `color.immersive` in every theme. The first build does not tint it. | `tintedMediaBackground` can tint the shipping viewer, and that tint is backlog. |
| 23 | **Behaviour change.** A GIF is an image page and keeps the existing GIF chip. An audio page is a still and a badge that opens the existing player. Audio's own design is out of this build. | The GIF chip already exists, and the shipping viewer plays audio in place. |

## Scope of the first build

The first build pages images. A GIF is an image page: fit, zoom, and a tap toggles the chrome. It keeps the existing GIF chip from `MediaKindBadge` (`ui_gif`, "GIF", on `color.badge`, `shape.badge`, at the top end with `space.edge` of inset). The chip stays when the chrome fades.

A video page and an audio page show a still and the play badge below. Neither starts a player and neither follows the playback specification. Audio uses that same badge and the same tap split. A separate audio glyph, label, and layout are out of this build.

The media area is full-bleed on `color.immersive`, black in light, dark, and AMOLED. The picture is fit inside that area, so a wide or tall file letterboxes on black. The frame is the window from the first composition. Reported pixel size does not resize the viewer, and the chrome does not move when the bytes arrive. The first build does not sample a tint from the picture.

A single tap on an image toggles the chrome. The file name, the actions, the page count, the top scrim, and the wide-window arrows fade together. The close control stays. The fade is `motion.standard` (200 ms) on the standard curve, cubic-bezier(0.2, 0, 0, 1). Reduce Motion uses the same 200 ms as a linear crossfade. The viewer opening and closing use the viewer tokens in [Motion](#motion).

The viewer opens with the chrome visible.

The bar is an overlay. It does not use `OrbinTopBar`. That bar paints `color.ground`, draws its title with `BasicText`, and hides its back control with the title.

## Top bar

The bar sits in the safe area, under the status-bar inset. The media continues under the system bars. The bar is `size.topBar` (48 dp) tall.

Close is pinned to the window's start edge, inside the safe area. Right-to-left layout keeps it on the start edge. The caption and the action row sit in a centered column no wider than `size.viewerChromeMax` (560 dp, the same value as `size.sheetContentMax`). On a window where that column would run under Close, the column narrows to the space beside Close. The page count is centered on the window, in this bar.

Order inside the column, from the start edge: file name, then save, share, and more. The count sits at the window's center. The name ellipsizes before it reaches the count. RTL mirrors the column.

### Close

Close is always visible, including while the rest of the chrome is hidden, while a drag-to-dismiss is in progress, and in the loading and failed states.

The glyph is `OrbinIcons.Clear`, `size.iconDefault` (24 dp), in `color.onMedia`. Behind it is a circle filled with `color.scrim` (black at 86%, `#DB000000`). The circle fills the control. The hit target is `Modifier.touchTarget()`: 48 dp on Android, 44 pt on iOS. `color.onMedia` on `color.scrim` is the pair the contrast test composites onto white and onto black. `color.scrimClear` is the clear end of the bar gradient. No new scrim color is introduced.

The accessible name is `ui_close` ("Close").

### File name

The name is the file's own text. `OrbinUserText` and `UserText.kt` are not changed. The viewer shortens the file name and the caption itself, inside its own screen code. It measures the line, truncates with an ellipsis at the end, and then calls `String.isolateEmbeds()` on that shortened string. The closing isolate is applied after the ellipsis, so it survives in RTL. The caption is still capped at `viewerChromeMax` 560 dp. Role `type.header` (17 sp / 22 sp, weight 700). Color `color.onMedia`. The shortened string is what the screen draws.

### Actions

Save, share, and more are icon buttons at the end of the capped row. Each glyph is `size.iconDefault` in `color.onMedia`. Each hit target is `Modifier.touchTarget()`. `size.viewerActionWidth` (72 dp) and `size.viewerActionHeight` (52 dp) are withdrawn. The implementation deletes both constants from `OrbinMetrics` and the two rows from the design-system token table. They have no caller.

Save calls `:platform` `SaveToLibrary`. Double-tap does not save. The accessible name is Download, the shipping gallery label. The default copy is private, in the app's Downloads storage, and it is registered on the Downloads list. A photo or video is copied to the system Photos library only after the reader confirms the prompt. `ScreenFlags.MEDIA_VIEWER` stays off.

Share uses `OrbinIcons.Share`. The accessible name is Share. More uses `OrbinIcons.Overflow`. The accessible name is `ui_more` ("More").

More opens a menu of three rows, in this order: File info (name, size, and dimensions), Copy link, and Open in browser. Copy link goes through `:platform` `Clipboard`. Open in browser follows the link rule: the system browser, and not at all under Strict DNS. Playback rows are not in this menu. They arrive with video.

### Top scrim

While the chrome is visible, a vertical gradient runs under the name, the count, and the actions, from `color.scrim` at the top of the bar to `color.scrimClear` at the bottom of the bar. It hides with the chrome. The close circle stays.

## Page indicator

The indicator is a count, app copy, in the form "n of N". Both numbers are LTR isolates (`String.isolateLtr()` or `appendLtrIsolated`). The words around them follow the layout direction. A thread with one file shows "1 of 1". The count is centered in the top bar, in `type.caption` and `color.onMedia`, and it hides with the chrome.

Dots are not used, at any file count. The immersive card scroll's segmented progress bar is that screen's indicator and is not drawn here.

## Pager and zoom

Paging is a horizontal swipe through the thread's files, the same axis as the immersive section's file swipe. Right-to-left layout mirrors the order: the first file sits on the start edge, and a swipe toward the end edge moves to the next file. The pager does not wrap. `readerMediaSwipeToClose` does not carry over. QA records that the horizontal swipe-to-close is gone.

Zoom is double-tap and pinch. From fit, double-tap sets the scale to `scale.viewerDoubleTap` (2.0). Double-tap again, from any zoomed scale, returns to fit. Pinch zooms continuously. While the scale is above fit, horizontal paging is off and a one-finger drag pans. A vertical drag does not dismiss until the reader is back at fit. One-finger zoom stays backlog.

On a video or audio page, the centered badge is the play control. A tap on that badge opens the existing player. A tap on the still, outside the badge, toggles the chrome.

## Spoiler cover

A poster's spoiler shows a cover until the reader reveals it. The cover is a `color.placeholder` field. It does not blur, and it does not request the file. `MediaImage` already draws that field with `OrbinIcons.EyeOff` in `color.muted`, and it does not call the renderer until the file is revealed. This cover does the same. There is no blur token.

The reveal control is a button whose label is `ui_spoiler_reveal` ("reveal"). Its hit target is `Modifier.touchTarget()`. It is centered on the cover. The reveal is stored by `ThreadFile.key`, the key `revealedMedia` already uses, so it follows the file rather than the page index or the source URL. Hiding the viewer does not clear that key. The cover does not autoplay.

## Video badge

A video page shows a still frame and a badge. It does not start a player. The badge stays when the chrome fades.

The badge is centered on the still:

| Part | Token |
| --- | --- |
| Ground | `color.scrim` circle |
| Diameter | `size.videoPlay` (56 dp) |
| Glyph | Play triangle, `color.onMedia` |
| Name | "Play video" |

Contrast is `color.onMedia` on `color.scrim`, the pair the contrast test already checks. The 10 dp thumbnail chip (`size.iconBadge` at the top end, named `ui_play`) is unchanged and is not this badge.

An audio page uses this same circle, glyph, and tap split. Tapping it opens the existing player. This build does not add an audio-only glyph or label.

## Swipe to dismiss

A vertical drag dismisses from any file, including the first. The drag commits when it passes `size.viewerDismiss` (96 dp), or when the fling is faster than 900 dp/s. While the finger is down, the media follows the finger and the black ground fades with the distance. Opacity of `color.immersive` goes from fully opaque to clear at 96 dp. A fast fling released short of 96 dp still commits, and the close transition finishes the fade.

Releasing short of the distance, and slower than the fling, cancels. The cancel uses the swipe spring (`MotionKind.Swipe`). Reduce Motion replaces that spring with a linear crossfade at `motion.standard`. Committing uses `motion.viewerClose` (180 ms, accelerate), or `motion.viewerReducedCrossfade` (120 ms, linear) when Reduce Motion is on. The finger still tracks while Reduce Motion is on.

Paging stays on the horizontal axis. While zoomed, the vertical drag pans and does not dismiss.

Close stays on screen for the whole gesture.

## Page arrows and custom actions

Every gesture has another way to do it.

VoiceOver and TalkBack custom actions, on every window: Next, Previous, Zoom in, and Zoom out. Next and Previous move one file and do not wrap. Zoom in sets the scale to 2.0. Zoom out returns to fit. Dismiss is the Close button, which stays visible.

When the window is 700 dp wide or wider, previous and next arrow buttons sit at the start and end edges, vertically centered in the safe area. Their hit target is `Modifier.touchTarget()`. They hide with the chrome. The custom actions stay available when the arrows are hidden. Below 700 dp the arrows are not shown.

## Loading, failure, and retry

Loading shows a progress indicator centered on the full-bleed frame. The indicator is `color.onMedia`. Its accessible name is `ui_loading` ("Loading"). The frame and the chrome do not shift when the image arrives. The indicator is not `SkeletonState`. The indicator stays up through the automatic retries below.

A failed load retries on its own after 800 ms, and again after 2,400 ms. After the second failure, the page shows the failure. The message is `ui_error_body` ("This did not load."), in `type.body` and `color.onMedia`, so it stays white on `color.immersive` in the light theme. A network failure adds the existing encrypted-DNS hint, `MessageKey.ERROR_NETWORK_DNS_HINT`. The message never includes exception text.

The retry action is `ui_try_again` ("Try again"), shown only after the two automatic attempts. It is a filled button: `color.accentFill` ground, `color.accentOnFill` label, `type.label`, height `size.buttonPrimary` (40 dp), hit target `Modifier.touchTarget()`, pill `shape.control`. The focus ring draws on it when the keyboard is the input. Try again starts the load again, and the same two delays apply to that attempt.

## Save and share

Save and share are the top-bar actions above. Save calls `:platform` `SaveToLibrary`: a private Downloads copy by default, registered on the Downloads list, and a system Photos copy only after the reader confirms.

Share calls `:platform` `ShareSheet` after the file is staged. When the file cannot be staged, the sheet receives the link, which is what `MediaFileShare` does now. The sheet opens only when there is a file or a link. When there is neither, nothing opens.

The implementation PR adds an optional source-anchor rect to `ShareSheet`. On iPad the popover's anchor is the share button's bounds. A call with no anchor uses `anchorToMiddleOf`, the middle of the presenter with no arrow.

## Accent

Violet is the accent on this chrome. The roles are the built-in `Accents.Violet` values:

| Role | Light | Dark | AMOLED | Token |
| --- | --- | --- | --- | --- |
| Text | `#6B28D0` | `#A78BFA` | `#A78BFA` | `color.accentText` |
| Fill | `#7C3AED` | `#7C3AED` | `#7C3AED` | `color.accentFill` |
| Mark | `#8B5CF6` | `#8B5CF6` | `#8B5CF6` | `color.accentMark` |

Text on a filled button is `color.accentOnFill` (`#FFFFFF`). An orange accent is not used. `color.caution` is not a viewer accent. Icons in the bar are `color.onMedia`. Violet is the focus ring and the filled retry button.

## Focus, keyboard, and screen readers

The focus ring is `keyboardFocusRing`: a 1.5 dp stroke (`size.focusRing`) in `color.accentMark`, drawn only while the keyboard is the last input. A pointer or a touch clears it. Drawing the ring does not change measurement. The ring sits on the focused control: close, download, share, more, the reveal control, Try again, and the wide-window arrows.

Keys, handled by the viewer:

| Key | Result |
| --- | --- |
| Left | The page toward the left edge |
| Right | The page toward the right edge |
| j | Next file |
| k | Previous file |
| Esc | Close the viewer |
| Space | Toggle the chrome when no button has focus. Close stays |

Left and Right follow the visual page. In a mirrored RTL pager, Left moves toward the higher index and Right toward the lower index. j and k follow file order: j is next, k is previous, the same `Shortcut.Next` and `Shortcut.Previous` the keyboard map already uses. When a button has focus, Space activates that button and does not toggle the chrome.

An open More menu or sheet consumes Esc before the viewer does. `OrbinSheet` already dismisses on Esc.

VoiceOver and TalkBack use the names in this spec: "Close", "Download", "Share", "More", "reveal", "Play video", "Loading", the "n of N" sentence, "This did not load.", the DNS hint when it is shown, and "Try again". The largest font must not clip the name, the count, or the failure sentence. The name ellipsizes, and the sentence wraps.

## Expanded windows

The viewer stays full-window on a phone, a foldable, and an iPad. It does not become a pane inside `OrbinTwoPane`, and it does not become a sheet. The media stays edge to edge on `color.immersive`.

Close stays on the window's start edge. The caption and the action row are the only chrome limited to `size.viewerChromeMax`. The page count is centered on the window, so on a wide window it sits in the middle of that 560 dp column. The loading and failed copy, and the spoiler button, use the same centered column.

## Motion

| What moves | Token | Reduce Motion |
| --- | --- | --- |
| Chrome show and hide | `motion.standard` (200 ms, standard curve) | Linear crossfade, still `motion.standard` |
| Viewer open | `motion.viewerOpen` (220 ms, decelerate) | `motion.viewerReducedCrossfade` (120 ms, linear) |
| Viewer close, including a committed dismiss | `motion.viewerClose` (180 ms, accelerate) | `motion.viewerReducedCrossfade` (120 ms, linear) |
| Dismiss cancelled | Swipe spring (`MotionKind.Swipe`) | Linear crossfade at `motion.standard` |
| Ground during the drag | Follows the finger. Clear at 96 dp | The finger still tracks. The settle uses the row above |

A fling faster than 900 dp/s commits the dismiss even when the finger has not reached 96 dp. Decelerate is cubic-bezier(0.05, 0.7, 0.1, 1). Accelerate is cubic-bezier(0.3, 0, 0.8, 0.15). The playback spec reads `OrbinMotion.viewerOpen` and `OrbinMotion.viewerClose` by those names. This chrome keeps the values. When video controls arrive, they sit in the chrome that fades, and they use these same open, close, and reduced-motion tokens.

## New tokens

These three values stay private to the viewer. They are not added to `OrbinMetrics`. `motion.viewerOpen`, `motion.viewerClose`, and `motion.viewerReducedCrossfade` are already on `OrbinMotion` for the playback spec. This chrome reads those values and does not add them again.

| Token | Where it lives | Value | Use |
| --- | --- | --- | --- |
| `size.viewerDismiss` | `ViewerMetrics.DISMISS_DP` | 96 dp | Vertical distance that commits dismiss. The ground is clear at this distance. A fling faster than 900 dp/s also commits |
| `size.viewerChromeMax` | `OrbinMetrics.SHEET_CONTENT_MAX` | 560 dp | Max width of the centered caption and action row. Same value as `size.sheetContentMax`. Close stays on the window edge |
| `scale.viewerDoubleTap` | `ViewerMetrics.DOUBLE_TAP_SCALE` | 2.0 | Scale a double-tap applies from fit. The next double-tap returns to fit |

`motion.standard`, `motion.viewerOpen`, `motion.viewerClose`, and `motion.viewerReducedCrossfade` cover the fades. The chrome fade does not need a new duration. There is no spoiler-blur token.

## Goldens

`MediaViewerScreenshotTest` captures the 65 names below under `ui/src/androidHostTest/screenshots/`. The PNGs are left for recording, so this change adds none, and [the design gallery](gallery.md) does not link them yet. `python3 scripts/validate_repo.py` fails when a golden in that folder is missing from the gallery, or when the gallery links an image that is not there.

65 files. Dark and light at 600, 700, 840, and 1024 dp, plus `rtl_840` (dark, right to left, 840 dp) and `large_1024` (dark, 2× font, 1024 dp), for all six states. In `ArchiveScreenshotTest` the 600, 700, and 840 captures are 640 dp tall, and `large_1024` is 900 dp tall. Added on top of that set: `amoled_840` for image, spoiler, and video still, and `large_600` (dark, 2× font, 600 dp wide, 640 dp tall) for image and failed.

Six states: image (chrome visible), chrome hidden, spoiler covered, video still with badge, loading, failed.

`media_viewer_image_dark_600.png`
`media_viewer_image_dark_700.png`
`media_viewer_image_dark_840.png`
`media_viewer_image_dark_1024.png`
`media_viewer_image_light_600.png`
`media_viewer_image_light_700.png`
`media_viewer_image_light_840.png`
`media_viewer_image_light_1024.png`
`media_viewer_image_amoled_840.png`
`media_viewer_image_rtl_840.png`
`media_viewer_image_large_600.png`
`media_viewer_image_large_1024.png`

`media_viewer_chrome_hidden_dark_600.png`
`media_viewer_chrome_hidden_dark_700.png`
`media_viewer_chrome_hidden_dark_840.png`
`media_viewer_chrome_hidden_dark_1024.png`
`media_viewer_chrome_hidden_light_600.png`
`media_viewer_chrome_hidden_light_700.png`
`media_viewer_chrome_hidden_light_840.png`
`media_viewer_chrome_hidden_light_1024.png`
`media_viewer_chrome_hidden_rtl_840.png`
`media_viewer_chrome_hidden_large_1024.png`

`media_viewer_spoiler_dark_600.png`
`media_viewer_spoiler_dark_700.png`
`media_viewer_spoiler_dark_840.png`
`media_viewer_spoiler_dark_1024.png`
`media_viewer_spoiler_light_600.png`
`media_viewer_spoiler_light_700.png`
`media_viewer_spoiler_light_840.png`
`media_viewer_spoiler_light_1024.png`
`media_viewer_spoiler_amoled_840.png`
`media_viewer_spoiler_rtl_840.png`
`media_viewer_spoiler_large_1024.png`

`media_viewer_video_still_dark_600.png`
`media_viewer_video_still_dark_700.png`
`media_viewer_video_still_dark_840.png`
`media_viewer_video_still_dark_1024.png`
`media_viewer_video_still_light_600.png`
`media_viewer_video_still_light_700.png`
`media_viewer_video_still_light_840.png`
`media_viewer_video_still_light_1024.png`
`media_viewer_video_still_amoled_840.png`
`media_viewer_video_still_rtl_840.png`
`media_viewer_video_still_large_1024.png`

`media_viewer_loading_dark_600.png`
`media_viewer_loading_dark_700.png`
`media_viewer_loading_dark_840.png`
`media_viewer_loading_dark_1024.png`
`media_viewer_loading_light_600.png`
`media_viewer_loading_light_700.png`
`media_viewer_loading_light_840.png`
`media_viewer_loading_light_1024.png`
`media_viewer_loading_rtl_840.png`
`media_viewer_loading_large_1024.png`

`media_viewer_failed_dark_600.png`
`media_viewer_failed_dark_700.png`
`media_viewer_failed_dark_840.png`
`media_viewer_failed_dark_1024.png`
`media_viewer_failed_light_600.png`
`media_viewer_failed_light_700.png`
`media_viewer_failed_light_840.png`
`media_viewer_failed_light_1024.png`
`media_viewer_failed_rtl_840.png`
`media_viewer_failed_large_600.png`
`media_viewer_failed_large_1024.png`
