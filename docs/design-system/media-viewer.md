# Media viewer chrome

Design spec for the shared media viewer's chrome in `:ui`. The screen is Phase 2 step 3 in the [redesign plan](../redesign-plan.md). `ScreenFlags.MEDIA_VIEWER` stays off until the flag-flip step. Tokens, type, and motion are the [design system](README.md). Color values below are the violet `AccentChoice` already in `OrbinPalette.kt`.

This spec is the chrome. It does not specify playback. Video controls wait for the gated clean-room integration. Until that integration is gated, a video file in this viewer is a still frame with a video badge, and a tap opens the existing player. How that tap shares the media with the chrome-toggle tap is an [open question](#open-questions).

## Scope of the first build

The first build pages images. GIF and audio files exist on the shipping viewer. Whether a GIF counts as one of these images, and whether an audio file is a page, is open.

The media area is full-bleed on `color.immersive`, which is black in light, dark, and AMOLED. The image is fit inside that area, so a wide or tall file letterboxes on black. The frame is the window from the first composition. Reported pixel size does not resize the viewer, and the chrome does not move when the bytes arrive.

A single tap on an image toggles the chrome. The file name, the actions, the page count, and the top scrim fade together. The close control stays. The fade is `motion.standard` (200 ms) on the standard curve, cubic-bezier(0.2, 0, 0, 1). Reduce Motion uses the same 200 ms as a linear crossfade, which is the rule for an ordinary transition. The viewer opening and closing are separate transitions and use the viewer tokens in [Motion](#motion).

The viewer opens with the chrome visible.

The bar is an overlay. It does not use `OrbinTopBar`. That bar paints `color.ground`, draws its title with `BasicText`, and hides its back control with the title.

## Top bar

The bar sits in the safe area, under the status-bar inset. The media continues under the system bars. The row is `size.topBar` (48 dp) tall.

Order from the start edge: close, file name, save, share, more. Right-to-left layout mirrors the row, and close stays on the start edge.

### Close

Close is always visible, including while the rest of the chrome is hidden, while a drag-to-dismiss is in progress, and in the loading and failed states.

The control is 48 dp square (`size.iconButton`). The glyph is `size.iconDefault` (24 dp) in `color.onMedia`. Behind the glyph is a circle of the same 48 dp filled with `color.scrim` (black at 86%, `#DB000000`). That is the contrast scrim: `color.onMedia` on `color.scrim` is the pair the contrast test already composites onto white and onto black. `color.scrimClear` is the clear end of the bar gradient below. No new scrim colour is introduced.

The accessible name is `ui_close` ("Close"). The shipping viewer draws a back chevron for this action, and the sheet draws `OrbinIcons.Clear`. Which glyph this button uses is open.

### File name

The name is the file's own text. Pass it through `String.isolateEmbeds()`, then draw it with `OrbinUserText`, so direction follows the text (`TextDirection.Content`, start-aligned) and each URL or quote link inside the name is an LTR isolate. One line, ellipsized. Role `type.header` (17 sp / 22 sp, weight 700). Colour `color.onMedia`.

`OrbinUserText` does not take a line limit or an overflow today. Adding that is open.

### Actions

Save, share, and more are icon buttons on the end side of the name. Save uses `OrbinIcons.Save`. Share uses `OrbinIcons.Share`. More uses `OrbinIcons.Overflow`. Each icon is `size.iconDefault` in `color.onMedia`. Each hit target is at least 48 dp (`size.touchAndroid`). `touchTarget()` is 44 dp on iOS (`size.touchIos`); these controls are 48 dp on both platforms. Whether the drawn size is `size.iconButton` (48 dp) or the unused viewer-action pair `size.viewerActionWidth` (72 dp) by `size.viewerActionHeight` (52 dp) is open.

Accessible names are app copy: "Save", "Share", and `ui_more` ("More"). `:ui` has `ui_saved` ("Saved"), which is a state word, and it has no share string. The shipping gallery labels the save action "Download". The words "Save" and "Share" are new copy; confirming them against "Download" is open.

More opens a menu. The rows of that menu are open. The shipping overflow includes playback speed, auto-advance, a media filter, file info, image search, and open in browser, and this spec does not adopt those rows.

### Top scrim

While the chrome is visible, a vertical gradient runs under the name and the actions, from `color.scrim` at the top of the bar to `color.scrimClear` at the bottom of the bar. The gradient uses those two scrim tokens. It hides with the chrome. The close circle stays.

## Page indicator

The indicator is a count, app copy, in the form "n of N". Both numbers are LTR isolates (`String.isolateLtr()` or `appendLtrIsolated`) so they stay left to right inside a Hebrew or Arabic sentence. The words around them follow the layout direction. A thread with one file still shows "1 of 1". The count hides with the chrome.

Draw it as a badge: `type.caption` in `color.onMedia` on `color.badge` (black at 70%), corners `shape.badge` (4 dp). The shipping viewer places a slash count (`2/7`) in the top bar, under the file name. Whether this sentence stays in that slot or sits centered on the bottom safe-area edge is open.

Dots are not used, at any file count. The immersive card scroll's segmented progress bar is that screen's indicator and is not drawn here.

The shipping viewer draws `2/7` under the file name, in the top bar. This spec uses the "n of N" sentence. Whether the count sits in the top bar instead of on the bottom edge is open.

## Pager and zoom

Paging is a horizontal swipe through the thread's files. Right-to-left layout mirrors the order: the first file sits on the start edge, and a swipe toward the end edge moves to the next file. The pager does not wrap.

Zoom is double-tap and pinch. Double-tap toggles between fit and zoomed. The zoom factor has no token; `scale.viewerDoubleTap` is proposed below and its value is open. Pinch zooms continuously. While the image is zoomed, horizontal paging is off, and a one-finger drag pans the image. One-finger zoom is backlog in the redesign plan and is not part of this build.

The shipping viewer pages vertically, and its image double-tap saves. See [Open questions](#open-questions).

## Spoiler cover

A poster's spoiler shows a cover until the reader reveals it. The cover does not autoplay. The reveal is stored by file key: `ThreadFile.key`, the same key `revealedMedia` already adds in the thread presentation, so the reveal follows the file rather than the page index. Hiding the viewer does not clear that key.

The reveal control is a button labeled "Show spoiler". The label is app copy. The button's hit target is at least 48 dp. It is centered on the cover. The cover is the only surface; the button is the control a screen reader finds.

The cover's paint is open. The brief allows a blur or a tint. A blur needs the file's bytes. The redesign plan, `MediaImage`, and the video playback spec all keep a covered file from requesting its image. `MediaImage` today fills `color.placeholder` and draws `OrbinIcons.EyeOff` in `color.muted`, and it does not call the renderer until `revealed` is true. The shipping gallery cover is a black field and the sentence "Spoiler — tap to reveal", remembered by source URL.

The button can be drawn on `color.placeholder` without a request. A blur radius, if a blur is chosen, would be the proposed `size.viewerSpoilerBlur`.

Existing copy differs from "Show spoiler": `ui_spoiler_action` is "Spoiler, double-tap to reveal", `ui_spoiler_reveal` is "reveal", and the gallery string is "Spoiler — tap to reveal".

## Video badge

A video page shows a still frame and a badge. It does not start a player, and it does not follow the playback specification. Tapping through to the existing player is the interim behaviour until the clean-room integration is gated.

The badge is the thumbnail chip, centered on the still so the top bar does not cover it:

| Part | Token |
| --- | --- |
| Ground | `color.badge` |
| Corners | `shape.badge` (4 dp) |
| Padding | `space.tight` (8 dp) horizontal, `space.edge` (4 dp) vertical |
| Glyph | Play triangle, `size.iconBadge` (10 dp), `color.onMedia` |
| Place | Center of the media area |

The glyph is the same triangle `MediaKindBadge` draws. The accessible name is the word "Video". The glyph is not named "Play". `ui_play` ("Play") is the thumbnail badge's name today; this viewer's name is "Video".

Contrast is `color.onMedia` on `color.badge`. That is the pair captions and badges already use. The tested body-text pair remains `color.onMedia` on `color.scrim`.

`size.videoPlay` (56 dp) is the round play control. This badge does not use it. Confirming the 10 dp chip against that 56 dp control is open. The thumbnail places its chip at the top end with `space.edge` of inset; this viewer centers the chip.

The badge is part of the page, so it stays when the chrome fades. The golden for a video still shows the badge. The golden for hidden chrome is an image page.

Which tap on a video still opens the existing player, and which tap toggles the chrome, is open.

## Swipe to dismiss

A vertical drag past `size.viewerDismiss` dismisses the viewer. The token is proposed in [New tokens](#new-tokens). Its distance is open: the shipping gallery's pull-to-close and the horizontal close gesture both use 96 dp, and the native viewer commits a downward drag at 120 points or at a velocity above 900 points per second, and only on the first file.

While the finger is down, the media follows the finger vertically and the black ground fades with the drag. Opacity of `color.immersive` goes from fully opaque at the start of the drag to clear at `size.viewerDismiss`. Releasing before the threshold cancels. The cancel uses the swipe spring (`MotionKind.Swipe`). Reduce Motion replaces that spring with a linear crossfade at `motion.standard`. Committing the dismiss uses the viewer close transition: `motion.viewerClose` (180 ms, accelerate), or `motion.viewerReducedCrossfade` (120 ms, linear) when Reduce Motion is on. The finger tracking itself stays while Reduce Motion is on; the settle is what changes.

Paging stays on the horizontal axis. A zoomed image pans, and whether that same vertical drag can also dismiss is open.

Close remains available for the whole gesture. The accessibility rule that every gesture has a button is met for dismiss by Close. Next, previous, and zoom buttons are not in this chrome; that gap is open.

## Loading, failure, and retry

Loading shows a progress indicator centered on the full-bleed frame. The indicator is `color.onMedia`. Its accessible name is `ui_loading` ("Loading"). The frame and the chrome do not shift when the image arrives. The indicator is not `SkeletonState`.

Failure replaces the image with a plain sentence and a retry action. The sentence is app copy. It is never an exception message. Role `type.body`, colour `color.onMedia`, so the sentence stays white on `color.immersive` in the light theme as well. `color.text` is the near-black ink in light and would fail on this ground. The retry action is `ui_try_again` ("Try again"), a filled button: `color.accentFill` ground, `color.accentOnFill` label, `type.label`, height `size.buttonPrimary` (40 dp), hit target at least 48 dp, pill `shape.control`. The focus ring draws on that button when the keyboard is the input.

`ui_error_body` ("This did not load.") is the existing generic sentence. The redesign plan also asks for an encrypted-DNS hint on a network failure. Which sentence this viewer shows is open.

Retry with backoff is required by the inventory and by this brief. The schedule is open. The native viewer retries on its own twice, after 800 ms and then 2,400 ms, and then shows Retry. The playback spec's reader-visible failures wait for a tap on Retry. Neither duration is an existing motion token. This spec does not adopt the playback rate-limit countdown.

## Save and share

Save and share are the top-bar actions above.

Save calls `:platform` `SaveToLibrary` (Photos on iOS, MediaStore on Android). Decision A4 adds that interface with this viewer. It is not in the module yet. The inventory also names private saves, the ask-before-Photos confirmation, and the Downloads list. The shipping gallery routes save through download and raises that confirmation when the save would be public. How much of that sits behind the Save button is open.

Share calls `:platform` `ShareSheet`. The file is staged before the call, which is that interface's rule. On iPad the share popover's anchor is the share button's bounds. `ShareSheet` currently has no anchor argument, and `IosShareSheet` anchors to the middle of the presenter with no arrow (`anchorToMiddleOf`). An empty share opens nothing: the call returns without presenting a sheet.

The shipping share path, and the playback spec, hand the sheet the link when no file can be staged, so the sheet still opens. This spec's empty share opens nothing. Those disagree, and this spec does not pick the fallback.

## Accent

Violet is the accent on this chrome. The roles are the built-in `Accents.Violet` values:

| Role | Light | Dark | AMOLED | Token |
| --- | --- | --- | --- | --- |
| Text | `#6B28D0` | `#A78BFA` | `#A78BFA` | `color.accentText` |
| Fill | `#7C3AED` | `#7C3AED` | `#7C3AED` | `color.accentFill` |
| Mark | `#8B5CF6` | `#8B5CF6` | `#8B5CF6` | `color.accentMark` |

Text on a filled button is `color.accentOnFill` (`#FFFFFF`). An orange accent is not used. `color.caution` is not a viewer accent. Icons in the bar are `color.onMedia`; violet is the focus ring and the filled retry button.

## Focus, keyboard, and screen readers

The focus ring is `keyboardFocusRing`: a 1.5 dp stroke (`size.focusRing`) in `color.accentMark`, drawn only while the keyboard is the last input. A pointer or a touch clears it. Drawing the ring does not change measurement. The ring sits on the focused control: close, save, share, more, Show spoiler, and Try again.

Keys, handled by the viewer:

| Key | Result |
| --- | --- |
| Left | Move to the page toward the left edge |
| Right | Move to the page toward the right edge |
| Esc | Close the viewer |
| Space | Toggle the chrome. Close stays |

Left and Right follow the visual page, so in a mirrored RTL pager the Left key moves toward the higher index. Feed and thread move with j and k; those keys are not this viewer's page keys. Confirming the visual reading, and what Space does when a button is focused, are open.

An open sheet or menu consumes Esc before the viewer does. `OrbinSheet` already dismisses on Esc.

VoiceOver and TalkBack use the names in this spec: "Close", "Save", "Share", "More", "Show spoiler", "Video", "Loading", the "n of N" sentence, the failure sentence, and "Try again". Hit targets are at least 48 dp. The largest font must not clip the name, the count, or the failure sentence; the name ellipsizes, and the sentence wraps.

## Expanded windows

The viewer stays full-window on a phone, a foldable, and an iPad. It does not become a pane inside `OrbinTwoPane`, and it does not become a sheet. The media stays edge to edge on `color.immersive`.

The chrome column — file name, actions, page count, spoiler button, and the loading and failed copy — is centered and no wider than `size.viewerChromeMax`. That token is proposed below and has no value yet. `size.sheetContentMax` (560 dp) is the sheet column. It is a candidate value, and it is not adopted here.

Close is at the start edge of the chrome. On a window wider than the cap, the window's start edge and the column's start edge differ. Which edge Close uses is open.

## Motion

| What moves | Token | Reduce Motion |
| --- | --- | --- |
| Chrome show and hide | `motion.standard` (200 ms, standard curve) | Linear crossfade, still `motion.standard` |
| Viewer open | `motion.viewerOpen` (220 ms, decelerate) | `motion.viewerReducedCrossfade` (120 ms, linear) |
| Viewer close, including a committed dismiss | `motion.viewerClose` (180 ms, accelerate) | `motion.viewerReducedCrossfade` (120 ms, linear) |
| Dismiss cancelled | Swipe spring (`MotionKind.Swipe`) | Linear crossfade at `motion.standard` |
| Ground during the drag | Follows the finger. Clear at `size.viewerDismiss` | The finger still tracks. The settle uses the row above |

Decelerate is cubic-bezier(0.05, 0.7, 0.1, 1). Accelerate is cubic-bezier(0.3, 0, 0.8, 0.15). The playback spec reads `OrbinMotion.viewerOpen` and `OrbinMotion.viewerClose` by those names. This chrome keeps the values. When video controls arrive, they sit in the chrome that fades, and they use these same open, close, and reduced-motion tokens.

## New tokens

These names are not in `:ui` yet. Values that the code and the plan already disagree on are left unset.

| Token | Proposed constant | Value | Use |
| --- | --- | --- | --- |
| `size.viewerDismiss` | `VIEWER_DISMISS` | unset | Vertical distance that commits swipe-to-dismiss. Ground is clear at this distance |
| `size.viewerChromeMax` | `VIEWER_CHROME_MAX` | unset | Max width of the centered chrome column. The media stays full-window |
| `scale.viewerDoubleTap` | `VIEWER_DOUBLE_TAP_SCALE` | unset | Scale a double-tap applies, if the zoom is a fixed factor |
| `size.viewerSpoilerBlur` | `VIEWER_SPOILER_BLUR` | unset | Blur radius, and only if the spoiler cover is a blur |

`motion.standard`, `motion.viewerOpen`, `motion.viewerClose`, and `motion.viewerReducedCrossfade` cover the fades. The chrome fade does not need a new duration.

## Goldens

The implementation PR records Roborazzi goldens under `ui/src/androidHostTest/screenshots/` and adds every file to [the design gallery](gallery.md). `python3 scripts/validate_repo.py` fails when a golden in that folder is missing from the gallery, or when the gallery links an image that is not there. This docs change does not add the PNGs.

The set matches the Phase 3 window names used by `ArchiveScreenshotTest`: dark and light at 600, 700, 840, and 1024 dp, plus `rtl_840` (dark, right to left, 840 dp) and `large_1024` (dark, 2× font, 1024 dp). In that test the 600, 700, and 840 captures are 640 dp tall, and `large_1024` is 900 dp tall. There is no AMOLED capture in this set. Decision T2 also asks for AMOLED and for the largest font on every screen; that gap is open.

Six states: image (chrome visible), chrome hidden, spoiler covered, video still with badge, loading, failed.

`media_viewer_image_dark_600.png`
`media_viewer_image_dark_700.png`
`media_viewer_image_dark_840.png`
`media_viewer_image_dark_1024.png`
`media_viewer_image_light_600.png`
`media_viewer_image_light_700.png`
`media_viewer_image_light_840.png`
`media_viewer_image_light_1024.png`
`media_viewer_image_rtl_840.png`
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
`media_viewer_failed_large_1024.png`

## Open questions

The spec states the brief where the brief is definite. Where the code or the plan contradicts it, the choice is left open.

1. **Pager axis.** This spec pages horizontally, mirrored in RTL. `GalleryPager` is a `VerticalPager`. The native viewer pages vertically and closes on a downward drag of the first file only. `readerMediaSwipeToClose` closes on a horizontal drag. The immersive section swipes left and right between a thread's files. Phase 2 step 3 says the non-video parts follow the video playback spec and the immersive section; the playback spec does not name a pager axis.

2. **Dismiss distance and velocity.** `size.viewerDismiss` has no value. Shipping distances are 96 dp (gallery pull-to-close, and the horizontal close gesture) and 120 points (native close), plus a native velocity commit at 900 points per second. This spec's dismiss is vertical, on any file, and distance-only until a value is chosen.

3. **Dismiss while zoomed.** Paging is off while zoomed, and a one-finger drag pans. The native viewer classifies a zoomed drag as pan. Whether a long vertical drag on a zoomed image also dismisses is open.

4. **Double-tap.** This spec zooms on double-tap. The shipping image and video views save on double-tap (`onDoubleTapSave`). The plan's backlog lists one-finger zoom, which this build leaves out.

5. **Spoiler paint and label.** Blur or tint is undecided, and a blur conflicts with "covered media never requests its image." `MediaImage` uses `color.placeholder` and an eye-off icon. The gallery uses a black field and "Spoiler — tap to reveal", keyed by source URL rather than `ThreadFile.key`. The button label "Show spoiler" does not match `ui_spoiler_action`, `ui_spoiler_reveal`, or the gallery string. `size.viewerSpoilerBlur` stays unset until the paint is chosen.

6. **Tap on a video still.** A tap opens the existing player, and a tap on an image toggles the chrome. The spec does not say which region of a video page does which.

7. **Video badge size.** The centered chip uses the 10 dp thumbnail glyph. `size.videoPlay` is 56 dp. The thumbnail chip sits at the top end and is named "Play". This badge is centered and named "Video".

8. **Empty share.** This spec opens nothing when there is nothing to share. `MediaFileShare` shares the link when the file cannot be staged, and the playback spec says the same, so the sheet still opens.

9. **iPad popover anchor.** The popover anchors to the share button. `ShareSheet` takes no source rect, and `anchorToMiddleOf` anchors to the middle of the presenter with no arrow.

10. **Save's scope.** The entry point is `SaveToLibrary`, which A4 places in this viewer and which is not in `:platform` yet. The inventory also lists private saves, ask before Photos, and the Downloads list. The shipping save action downloads and confirms a public save.

11. **More.** The button is in the bar. Its menu contents are unspecified. The shipping overflow is a playback and info menu.

12. **Close glyph.** The action is Close (`ui_close`). The sheet uses `OrbinIcons.Clear`. The shipping viewer uses a back chevron labeled Close. `OrbinTopBar` uses `OrbinIcons.Back` labeled Back.

13. **Close on a wide window.** Close is at the start edge, and the chrome column is capped at `size.viewerChromeMax`. On a wide window those are different edges. The 560 dp sheet column is not taken as the value.

14. **Page count.** "n of N", with isolated numbers, fading with the chrome. The shipping count is `2/7` in the top bar. Dots are not a viewer indicator in either place.

15. **Retry.** Backoff is required and the schedule is unset. Native auto-retry waits 800 ms, then 2,400 ms, then shows Retry. Playback failures that the reader sees wait for a tap. The failure sentence is a plain sentence; `ui_error_body` exists, and the plan also requires an encrypted-DNS hint for a network failure.

16. **Space and Left/Right.** Space toggles the chrome, including while a button that uses Space to activate is focused. Left and Right are specified as visual directions, which swap logical index in RTL. Neither mapping exists on the shipping viewer. Feed and thread use j and k.

17. **Buttons for gestures.** Close covers dismiss. The accessibility section says every gesture has a button. Next, previous, and zoom are gestures on this screen without buttons. The immersive section names next, previous, and pause.

18. **Ellipsis on user text.** The file name goes through `OrbinUserText` after `isolateEmbeds()` and must ellipsize to one line. `OrbinUserText` does not expose `maxLines` or overflow.

19. **48 dp on iOS.** This chrome's targets are 48 dp. `touchTarget()` follows `size.touchIos` (44 dp) on iOS. The plan's floor is 44 pt on iOS and 48 dp on Android.

20. **Action size tokens.** `size.viewerActionWidth` (72 dp) and `size.viewerActionHeight` (52 dp) are named for viewer actions and have no caller. The brief's target is 48 dp.

21. **Goldens and T2.** The 60 names above are the required set. T2 also asks for AMOLED, and for the largest font beyond the single `large_1024` capture.

22. **Ground tint.** The ground is `color.immersive` in every theme. The plan's backlog lists a tinted background. The shipping viewer can replace black with `rememberMediaTint` when tinted backgrounds are on, for a revealed picture.

23. **GIF and audio.** Images are in scope. A GIF already has a "GIF" badge on `MediaKindBadge`. Audio exists on the native viewer and on `ThreadMediaKind`. This spec does not say whether a GIF animates or whether audio is a page.
