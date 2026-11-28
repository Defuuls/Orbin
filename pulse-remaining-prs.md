# Pulse: remaining PRs

Status as of 2026-11-28.

| PR | Scope | Status |
|----|-------|--------|
| #932 | Prototype docs | Merged |
| #933 | `core:model` stream logic | Merged |
| #934 | `:ui-pulse` module | Merged |
| #935 | Opt-in Interface setting, Pulse Home and thread (Android) | Merged |
| #936 | Post text, references, unread, needs-you | Merged |
| #937 | In-stream lenses (Watched, Saved, History, Clips), link clipping | Open, CI running, auto-merge on |
| **3** | **Media: inline and fullscreen** | **Not started** |
| **4** | **iOS wiring** | **Not started** |

Both remaining PRs follow the same rules as the earlier ones: plan and tradeoffs first, approval before code, then tests, then CI. No PR is merged by hand.

---

## PR 3: Media (inline and fullscreen)

**Goal.** Posts with attachments show their media inside the stream, and tapping opens a fullscreen viewer. Reuses the existing `media` module (Coil for images, Media3 for video); no new media stack.

**Proposed scope**
- Inline: a post line shows its images as a small, plain row under the text. No cards, no heavy chrome, consistent with the operations-log look.
- Fullscreen viewer: swipe between a thread's attachments, pinch to zoom, close with Back or the controls pop-up.
- Video: tap to play in the viewer. Inline video shows a still plus a play mark, never autoplay.
- Honor existing settings: content filter, blur or violent-media cover, data saver and preload options, NSFW rules.

**Decisions to settle before building**
1. **Inline media default.** Off, thumbnails only, or full inline? Recommendation: thumbnails only, with a setting to show none.
2. **Viewer.** Reuse the existing gallery screen (fast, low risk) or build a Pulse-native viewer (cleaner design, more code). Recommendation: reuse the gallery first and only wrap it.
3. **Video.** Ship images first and video in a follow-up, or both together? Recommendation: images and viewer first, video behind the same viewer in the same PR only if CI is green; otherwise split.

**Risks**
- Video is the riskiest part: lifecycle, audio focus, memory, and Media3 setup in a stateless `:ui-pulse` module.
- `:ui-pulse` must stay stateless, so image loading and playback must be injected from the app layer, not imported.
- Long threads with many images: needs lazy loading and bounded memory.
- Content filters must apply before anything is fetched.

**Tests (planned)**
- Pure: attachment-to-line mapping, ordering, bounds, filter and cover rules.
- UI: inline row renders thumbnails only when allowed; tap opens the viewer with the right index.
- Robolectric: viewer paging and close behavior.
- Failure cases: missing thumbnail, unsupported type, blocked content, offline.

**Out of scope for PR 3.** iOS, downloads, saving media to the library.

---

## PR 4: iOS

**Goal.** `app-ios` hosts `:ui-pulse` so Pulse works on iPhone and iPad.

**Proposed scope**
- Wire the Pulse Home, thread, and lens screens into the iOS app through the shared graph.
- The `clips` table and the 9 to 10 migration are already shared, so iOS needs no new storage work. This is why Clips was built in the shared `storage` module.
- Add the Interface setting on iOS, with Coral as the default.
- Reuse the shared mapping and line logic from `core:model`; only the thin app glue is platform code.

**Decisions to settle before building**
1. **Where the glue lives.** The Android glue is in `app/pulse`. iOS needs an equivalent; some of it (line mapping from domain models) may belong in a shared module so it is written once. Recommendation: move the platform-neutral mapping to shared code in this PR to avoid duplicating it.
2. **Navigation.** Match the Android behavior (lenses in-stream, Home and Settings open existing screens).
3. **Clipboard and export.** iOS pasteboard instead of the Android clipboard.

**Risks**
- No iOS build is possible locally; CI (iOS simulator and release archive) is the only check.
- Any Android-only API that slipped into shared code surfaces here.
- Duplicated mapping if the shared move is skipped.

**Tests (planned)**
- Shared mapping tests moved or added in common code so both platforms run them.
- iOS host tests for the Pulse screens and clipboard helper.
- Migration chain test already covers 9 to 10 on iOS.

---

## Known limits carried forward
- Refresh on the new lenses is a no-op because the lists are live.
- Pulse tablet two-pane layout is Coral-only.
- The Pulse feed is empty when no boards are followed.
- `storage/schemas/.../10.json` was written by hand; Room regenerates it on the first build, so expect a one-line `identityHash` diff.
- Compose, Room and Hilt code is only compiled by CI; the local environment has no Android SDK.
- `scripts/validate_repo.py` reports changelog tag errors on the shallow clone; these are not from this work.
