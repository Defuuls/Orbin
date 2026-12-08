# Video playback specification

This document is the behaviour contract for Orbin's video playback. It states what a reader and a caller can observe: playback states, preload limits, WebM results, the local byte stream, audio across a swipe, failures, threading, and the memory and timing budgets in `docs/redesign-plan.md`.

A replacement is written from this document alone. Internal design is free: data layout, scheduling order, and private names are not part of the contract. Existing callers must keep compiling. The signatures they already call are listed only in [Caller compatibility](#caller-compatibility). The replacement may implement those signatures directly or adapt to them.

Out of scope: visual design, catalog layout, and still-image decoding except the memory cap in [Budgets](#budgets). FFmpeg's own licence notices stay where they are. They are not part of this playback surface.

## Budgets

Measured on a Wi-Fi link, on an iPhone with ProMotion, an iPad, and a Pixel 10 Pro XL:

| Budget | Required result |
| --- | --- |
| Swipe to the next video | The next video is playing within 300 ms of the swipe settling, when that video was the prepared one and the origin is reachable. "Playing" means the first frame has been shown. |
| Memory across swipes | Process memory attributable to playback stays flat across 100 swipes. Decoded frames, prepared clips, and converted outputs do not grow with the number of swipes. |
| Frames | At least 99% of frames on time while scrolling, at 120 Hz where the device supports it. |
| Long thread | A thread of 1,000 replies that includes video stays under 300 MB of process memory. |
| iOS decoded image cache | At most 128 MB of decoded image data, and at most 250 images. Playback must not raise that cap, store video frames in it, or size it as a fraction of device RAM. |
| Players | One active player. A small fixed pool holds spare players, at most four in total. The 100-swipe memory test is what decides that the chosen ceiling is small enough. Feed autoplay uses the one active player, and that player is silent. |
| Disk cache | Default 300 MB (300 × 1024 × 1024 bytes) of finished video files. The limit is configurable, including zero. Choices are 100, 300, 500, and 1024 MB. Incomplete downloads do not count. |
| Prepare set | Only the video on screen and the next video are prepared. Nothing further ahead is fetched, decoded, or converted. On a metered network or with data saver on, only the video on screen is loaded. |

Phase 0 missed the swipe and memory budgets when too many videos were prepared, when WebM was converted on device with no size ceiling, and when the image cache tracked a quarter of RAM. Those outcomes are forbidden.

Guidance, not a pass/fail number: a player may start once a short stretch of media is buffered, should not hold a long stretch ahead, and should resume after a rebuffer without waiting for the whole file. Playhead position is published at least four times a second while playing and not scrubbing.

`loadingIndicatorDelay` is 300 ms. After that long without a first frame, or without new bytes once playback has started, a loading indicator may appear. It is display only. It is never a failure, and it does not start or change either fail clock.

`firstFrameTimeout` is 3 s. The clock starts when the surface enters Opening, which is when it has been granted a player, and keeps running through Buffering until the first frame. It does not run while Waiting, when the pool has refused a player. If it expires in Opening or in Buffering, the reader sees **Couldn't play** and Retry, as in [Failures the reader sees](#failures-the-reader-sees).

`stallTimeout` is 5 s. It applies only after the first frame. When bytes stop during playback, the clock starts at the last byte. On expiry the reader sees **Couldn't play** and Retry. Nothing reloads itself. Before the first frame, only `firstFrameTimeout` applies.

## Motion tokens

Design owns the viewer transitions. Their names and values:

| Token | Duration | Curve |
| --- | --- | --- |
| `OrbinMotion.viewerOpen` | 220 ms | Decelerate `cubic-bezier(0.05, 0.7, 0.1, 1.0)` |
| `OrbinMotion.viewerClose` | 180 ms | Accelerate `cubic-bezier(0.3, 0.0, 0.8, 0.15)` |

Playback does not define a grace duration of its own. Where this document says the handoff grace, it means a window at least as long as `OrbinMotion.viewerOpen`.

With reduced motion on, both the viewer open and the viewer close become a 120 ms linear crossfade. That shorter animation does not shorten the handoff. The grace still lasts at least the full `OrbinMotion.viewerOpen` (220 ms).

## One playback per source

Each source has one shared playback. Every surface showing that source observes the same playhead, the same failure, and the same player. A different source is a different playback.

Asking for a playback holds one reference. The last release destroys it. The next request starts over: muted as initially requested, normal speed, looping, not playing, no first frame, not failed, playhead at zero. Destroy does not wait for the handoff grace.

The first request sets the initial mute. A later request for the same source does not change mute, speed, or loop.

Surfaces declare interest. They do not own the decoder.

- Interest carries whether the surface may be heard, and how much of the video is on screen (a fraction from 0 to 1).
- The first interest from a surface that was not already interested clears a user pause, cancels a pending release, and starts or resumes playback.
- While any surface remains interested, loudness and importance update immediately and the player stays.
- When the last surface loses interest, the player is kept for the handoff grace. Interest that returns within the handoff grace (at least `OrbinMotion.viewerOpen`) keeps the same player, the same playhead, and the same local stream. No new origin fetch starts for a stream that was already open.
- The grace is not a permanent hold. After it ends with nobody interested, the decoder is released and the source is no longer treated as on screen. The playhead is remembered on that playback so a later interest seeks back to it.
- Importance is the strongest interest. A surface that may be heard outranks any silent surface. A silent surface is ranked by its on-screen fraction. Fullscreen may be heard. Inline may not.

Opening the same source from inline into fullscreen, and closing it again, within the handoff grace (at least `OrbinMotion.viewerOpen`) is this handoff. The same player survives. Playback does not restart. Reduced motion does not change that: the grace is still the full open token (220 ms), not the 120 ms linear crossfade.

### What a caller can observe

For the life of a playback: the source, mute, speed, loop, whether the playhead is advancing, whether it is waiting on data, whether a first frame has been shown, whether it has failed, the playhead, the duration, the scrub target, and the player object (empty when none is held).

Mute, speed, and loop apply to the live player immediately and are kept for the next player. Looping repeats the clip. Not looping plays it once and then ends.

The first frame stays "shown" until a new playback is created. A later first frame clears only the silent internal Failed state and returns that playback to Playing. **Couldn't play**, once shown, is not cleared by a late first frame. Only Retry clears it. Releasing the decoder does not by itself clear either flag.

A background fetch may be asked for an `http` or `https` source without showing it. Any other scheme does nothing. That fetch is not interest and does not start playback.

### Transport

- Pausing while the playhead advances remembers a user pause. Resuming clears it. Resuming from the end starts at zero. If no player exists, one is started.
- Scrubbing pauses and remembers whether it was playing. The scrub target is published and clamped inside the clip when the duration is known, otherwise clamped at zero. The polled playhead does not move until the scrub ends. Playback resumes only if it was playing when the scrub began and the user has not paused.

### States

```text
Idle  --interest, not user-paused, player granted-->  Opening
Idle  --interest, pool refuses-->  Waiting
Waiting  --a slot frees while still interested-->  Opening
Opening  --playback is waiting on data-->  Buffering
Opening  --firstFrameTimeout expires with no first frame-->  Couldn't play
Buffering  --first frame-->  Playing
Buffering  --firstFrameTimeout expires (same clock, started in Opening)-->  Couldn't play
Buffering  --other error-->  Failed
Playing  --bytes stop-->  Buffering
Buffering  --bytes resume, and a first frame was already shown-->  Playing
Buffering  --stallTimeout after the first frame, with no new bytes-->  Couldn't play
Failed  --later first frame-->  Playing
Playing  --user pause or scrub start-->  Paused
Playing  --media ends and loop is off-->  Ended
Paused  --resume, or end of a scrub that should resume-->  Playing
Ended  --resume-->  Playing at the start
Playing or Paused  --last interest gone through the handoff grace, or eviction-->  Suspended
Suspended  --interest-->  Opening at the remembered playhead
Couldn't play or Failed  --reader taps Retry-->  Opening, fresh request
Any  --last release-->  destroyed
```

Waiting is not a failure. The still image stays. Nobody has to ask again: when a slot frees, a surface that is still interested gets a player.

Couldn't play and Failed remember that playback stopped. Retry cancels any local-server retry still in flight and starts one fresh request. It does not continue a stalled download or reuse a player that has already failed. A later first frame recovers only the silent internal Failed state, returning that playback to Playing. It does not clear **Couldn't play**. Once **Couldn't play** is shown, only Retry clears it.

Eviction and the end of the grace remember the playhead, clear the published player, and report not playing and not waiting on data.

While a source is being resolved, losing the player abandons that resolution. An `http` source marked on screen only for that attempt is unmarked if playback will not use it.

An `http` or `https` source is opened through the local server in [Local serving](#local-serving). Any other source is opened as given. A `file` URI plays without the server.

## Player pool

One player is active (its playhead may advance). The process may also retain a small fixed set of pooled players so the next video can start quickly. The total, active plus pooled, is at most four. The memory test across 100 swipes must pass with the ceiling that ships. Screens do not acquire players themselves.

- When a slot is free, a request gets a player.
- When the ceiling is full, the least important player is the one that can be taken. If several are tied, any one of them may be taken.
- A player that a surface still wants is taken only by a request that is clearly more important. Between two silent surfaces, "clearly" means the request's on-screen fraction is at least `silentTakeoverRatio` times the holder's. `silentTakeoverRatio = 2`, and the comparison is multiplicative. A holder at fraction 0 is taken by any visible request (fraction greater than 0). A request that may be heard always takes a silent holder. A silent request never takes a holder that may be heard. Anything short of that gets nothing, and no player changes.
- A player that nobody wants may be taken by any new request.
- The surface that loses its player is told on the main thread. The notice must not deadlock if it asks for another player. After the call, the pool is still within its ceiling.
- Mute at the moment of creation decides whether this player asks for audio focus. Loudness can change later.

Stopping a player returns at once. Releasing its decoder must not block the frame that removed the surface. Destructions waiting to run are bounded.

A surface that was refused is not starved. When a player is released or no longer wanted, a surface that is still interested and still has no player receives one, without the reader repeating the gesture.

## Local serving

One process-wide cache and loopback stream stores files in a dedicated folder in the app cache. Upstream bytes are fetched with the app's video HTTP stack (encrypted DNS and the app's request policy). The player's reads of the loopback address do not use that stack: they are not proxied, and a redirect off the loopback host is not followed.

### Address

The listener binds only `127.0.0.1`, on an ephemeral port.

Resolving a remote URL marks it on screen and returns what the player should open:

- If a finished file is already on disk and no download of it is active: a `file` URI. Progress is complete. The file's last-used time is updated. The origin is not contacted.
- Otherwise: `http://127.0.0.1:<port>/<token>/<id>`, and the download starts or joins one already running.

`token` contains at least 128 bits of randomness, chosen anew for each server instance, never written to disk, and never logged. Request paths contain it, so request lines are not logged either. `id` is a non-empty path segment with no slash. It is not a secret: anyone who knows the public URL may be able to guess it. A request with the wrong token is answered exactly like a request for an unknown id, so a guesser cannot learn whether that video is cached or on screen.

Marking a URL on screen makes its download outrank background work. Clearing that mark does not by itself start a download.

A loopback URL already handed to a player keeps serving the body after the download finishes, including when a short file finishes before the player connects. Clearing the cache makes that URL answer 404. A later resolve of the same remote URL returns the file, when the file is still there.

### Cache control

| Action | Result |
| --- | --- |
| Read the ceiling | The current byte limit. |
| Set the ceiling | A negative value is stored as zero. The same value as before does nothing. Otherwise the least recently used finished files are deleted until finished bytes are within the ceiling, or no deletable file remains. Files for URLs that are on screen, awaited, or downloading are kept, so usage may sit above the ceiling while those URLs are open. |
| Read usage | Bytes of finished files only. |
| Read the finished file | The file, or nothing if it is absent or a download is still active. |
| Clear finished files | Deletes finished files and forgets finished streams, so a loopback URL issued earlier answers 404. Active downloads and their incomplete files remain. Progress for a URL that is not still downloading returns to unknown. |
| Purge everything not on screen | Cancels and deletes every download and every file except URLs that are on screen or awaited. Stray files in the cache folder go too. An empty folder succeeds. |
| Drop one URL | Cancels that download, deletes its finished and incomplete files, and clears its progress. |
| Wait for one download | If a download is active, waits for it and treats the URL as on screen until the wait ends. Returns the finished file, or nothing if the download failed. If no download is active, returns the finished file as above. |
| Progress | Unknown until the length is known, then the fraction written from the start, in `0..1`, and complete when the file is finished. |
| Readable ranges | The prefix from the start, plus any range fetched out of order. Empty until something is readable. The whole file when it is finished. |
| Shut down | Stops accepting connections and cancels downloads. The port is released. |

The stored name keeps a recognised video or audio extension from the URL path, ignoring the query: `webm`, `mp4`, `m4v`, `mov`, `ogg`, `mkv`. Anything else is not stored under one of those extensions. The same URL, including its query, always maps to the same entry. A different query is a different entry.

Incomplete data sits beside finished files, is excluded from the reported size, and is removed when its download is abandoned. A finished file replaces the incomplete one before the finished file is reported.

A single object larger than the ceiling is not kept. Its incomplete data is removed and the download fails.

### After the process dies, and when the disk is unhappy

Playhead and session mute live in the process. After the process dies they are gone: the next launch starts at the beginning and muted.

Incomplete downloads left behind by a kill are deleted on the next launch. They are not served as finished files and they are not counted in the size shown in Settings.

A finished file that has been truncated or altered is discarded. Playback then loads that source once more, through the normal loading state. If that load also fails, the reader sees **Couldn't play** and Retry. There is no second silent attempt.

When there is not enough free space to finish a download, the download fails, incomplete files from that attempt are removed, the reader sees the normal error and Retry, and the app stays responsive.

### Scheduling

- Downloads for URLs that are on screen or awaited start immediately and are not paused for background work.
- While any such download is unfinished, background downloads pause.
- Otherwise at most two background downloads run.
- An explicit prefetch does nothing if a finished file exists or a download is already known. Otherwise it queues a background download.
- At most six prefetches may be waiting to start. Further prefetches drop waiting ones, not ones that have started, until six remain.
- Automatic swipe, feed, and gallery preparation must not use this queue to line up a list of later videos.

These two counts are ceilings. A smaller number is allowed.

### What a loopback client sees

One request per connection. The response ends with `Connection: close`.

Accepted methods are `GET` and `HEAD`, compared without case sensitivity. `HEAD` returns the same headers and no body. Any other method, once the token and id are valid, is `405` with an empty body.

These are minimum protections:

| Request | Status |
| --- | --- |
| Closed connection, or bytes that are not a request line | No status line. The connection closes. |
| Request line longer than 8 KiB, or more than 64 header lines | `431`. The surplus is not buffered. A line of exactly 8 KiB is still a request. |
| `Host` present and not `127.0.0.1:<port>` or `localhost:<port>` | `400` |
| Missing token, wrong token, unknown id, guessed id, extra path segment, or empty id | `404`, and those cases are indistinguishable |
| Idle connection that sends no request | Closed after 5 s |

A line may end with CR LF or with LF alone. Header names are matched without case. Only the first range in a `Range` header is used. The query string on the loopback path is ignored.

At most 16 client connections are served at once. Further connections are closed with no status. A page in a browser on the same device cannot read media without the token, and a foreign `Host` is rejected.

Successful `GET` and `HEAD` always include `Accept-Ranges: bytes` and `Content-Type`. The type is the origin's type when it sent one, otherwise `video/webm`.

Byte ranges, once the total length is known:

| `Range` | Result |
| --- | --- |
| Absent | `200`, the whole object, `Content-Length` set |
| `bytes=start-end` inside the object | `206`, `Content-Range: bytes start-end/total` with inclusive indexes, body is that slice |
| `bytes=start-` | `206` from `start` through the last byte |
| `bytes=-N` with `N > 0` | `206` of the last `N` bytes, or the whole object if `N` is longer than the object |
| `bytes=-0`, a start past the end, or an end before the start | `416` with `Content-Range: bytes */total` and an empty body |

Before the length is known, an open range must not advertise a `Content-Length` larger than the bytes that will actually be sent. Omitting `Content-Length` is correct. A client that asked for `bytes=0-` on a chunked origin still receives the origin body.

The body is readable as it arrives. A client blocked on a byte that is not yet present waits. It is not given a hole. A seek well ahead of the bytes already stored is fetched from the origin on its own and becomes readable without waiting for the forward download to reach it. The forward download continues. That is how a WebM whose index sits at the end of the file can seek while the picture is still downloading. A range that would begin at or beyond the cache ceiling is not fetched.

If the origin answers `429`, the loopback client receives `429` and that download is not retried inside the server. If the origin never sends headers, the client receives `502` within about 10 s.

If the origin closes before the promised length, or fails another way that is not a rate limit, the server retries at most four more times. The total time spent waiting is bounded (no more than about 15 s). Progress may be followed by another attempt inside that same budget. When the budget is exhausted the client receives `502` if nothing was stored, or the bytes that were stored and then a completed response. The connection does not stay open. Pressing Retry cancels any of those server retries still in flight and starts one fresh request.

Before the first frame, a silent connection is only `firstFrameTimeout`. After the first frame, if bytes stop, `stallTimeout` starts at the last byte. It is not retried in the background. When it expires, the reader sees **Couldn't play** and Retry.

If the origin ignores a range request and returns `200`, the stored file is still byte-exact: the download starts again from the first byte.

Resolving, prefetch, and cache work that touches disk run off the main thread. On-screen marks and progress may be observed from any thread. Shutdown stops the listener.

## Preloading

Automatic preparation covers two items only: the video on screen, and the next video. "Prepared" means a bounded fetch, a warm decoder, or a size-limited conversion. It does not mean a finished download of every later file.

- The video after next is not fetched, decoded, or converted.
- A video that has been left, and is not the new "next", drops its decoder and any in-flight conversion. Its disk file may remain until the cache ceiling or a purge removes it.
- A spoiler is not prepared and does not autoplay. It stays a covered still until the reader reveals it.
- Metered networks and data saver prepare only the current item. The next clip is not requested, and an existing next-clip warm is cleared.
- Changing page cancels the previous next-clip request. Leaving the screen clears it. A clear from one screen does not cancel a warm that a replacement screen has already taken over.
- The next clip is not warmed until the current page has settled. A fling does not open a transfer per card.
- The in-memory warm for that next clip is a single prefix of at most 1 MB, from the first byte, over HTTPS only. A smaller prefix is allowed. Plain HTTP is refused. The prefix lives in process memory, is not written as its own plaintext file, and expires within about a minute. A newer warm replaces it. There is only one such prefix. A failure, a cancel, a non-media response, or an origin that ignores the range and would require reading past the prefix cap leaves the warm empty and does not surface as a playback error.

Home asks for at most one upcoming clip, and drops it when preload is turned off or the feed leaves. The gallery asks for the next playable, non-spoiler clip only when clip preload is allowed on the current network.

## WebM

WebM is an ordinary cached video on Android. The local server stores it, serves it, and honours a far seek so the end of the file (the index) can be read while the forward download continues. Playback starts from the prefix already received. Bytes that have not been fetched are not invented.

On iOS the engine follows the system:

- Where WebKit can decode WebM (iOS 17.4 and later), the viewer plays a local document and does not convert. That document is confined to one staged folder. A file URL outside that folder loads nothing and the viewer shows its error and Retry. The page does not navigate away, does not open windows, and keeps no persistent media cache or cookies.
- Where it cannot, and whenever playback chooses conversion, the app fetches through its own client when the source is remote, then converts to a system-playable MP4.

Strict encrypted DNS plays from a copy the app fetched. The system player is not given the remote URL.

### Size-limited conversion

Playback conversion has no duration cap. Length of the source is not by itself a reason to stop.

The output size ceiling is the named parameter `convertedOutputLimit`. Its value is not fixed here. It is set from memory measurements on the reference devices so that 100 swipes stay inside the memory budget. The measurement is recorded with that budget's result. Length is unlimited. Size is the only ceiling.

- The whole clip is converted when the output fits in `convertedOutputLimit`.
- If the output would pass that limit, conversion stops. The playable result is the portion that fit. Reported duration and seeking match that portion, not the unseen rest of the source. Loop and completion use that duration.
- The reader can tell a portion from a full clip when the output reached the limit and the source was larger.
- If the limit stops the job before a single playable frame or audio packet exists, there is no output file and the caller sees conversion failure.
- The caller's original bytes, name, and file protection are unchanged. Source container metadata is not copied into the output.
- Video, when present, is H.264 with even dimensions. Audio, when present, is AAC. The system player can decode the output and can produce a picture from it when the source had video.
- A corrupt input produces no output file and does not modify the input.

At most the current clip and the next clip may be staged or converted. Swiping away cancels the job that is no longer current or next, and deletes that job's partial output and staged copy. Cancellation that arrives before the job is registered still prevents the job from running. A cancellation that was already consumed cannot cancel a different request.

Save-to-Photos uses the same size ceiling, keeps the original, and the caller owns the output. Failure and cancellation leave no partial MP4. Playback conversion and a Photos export do not share an unbounded job.

## Audio, focus, and swipes

- Every video starts muted until the reader unmutes one. That choice is process-wide, default muted, and not a saved setting. After an unmute, the next video opens with sound for the rest of the process. Muting again applies to the next video too. The choice dies with the process.
- iOS also stays muted when the playback setting says to start muted, even if the session was unmuted. Inline previews are always muted.
- Inline interest is silent: volume stays at zero even when the session is unmuted. Audible interest (the fullscreen viewer) plays at full volume even when the shared playback's muted flag is set. When the last audible surface leaves, mute follows that flag again.
- A page that is no longer the active page pauses immediately, before the next page can become audible. Two players are never audible at once. Silence is volume zero or a paused player, not a later fade.
- The handoff grace keeps a decoder warm across a handoff of the same source. It does not keep the previous source audible.
- Only an unmuted player asks the system for audio focus. A muted player does not pause or duck other apps. Music already playing in another app keeps playing under a muted video, and yields when the video is unmuted.
- A transient interruption (a short alarm or notification that asks the player to duck) ducks for the interruption, or pauses if ducking is not available, and then restores playback if the reader still wanted it. That restoration is not a new user choice.
- A lasting loss of focus (a phone call, or another app taking audio) pauses playback. It resumes only when focus returns, the reader had wanted it playing, the page is active, and there is no error. A user pause stays paused.
- Unplugging headphones, or disconnecting the Bluetooth output, during unmuted playback pauses it. Sound does not continue on the built-in loudspeaker. Muted playback is unchanged.
- Hold-for-double-speed does not change mute or which player is held. Releasing the hold restores the previous speed.
- Rotation and other configuration changes keep the same player, the same playhead, and the same mute. They do not start a new origin fetch.
- Leaving the foreground pauses the viewer, unless that player is the one already in picture-in-picture. Only the active viewer page may enter picture-in-picture. Feed autoplay is the one active player and is silent. Shared inline playback cannot enter picture-in-picture.
- Shared inline playback pauses as soon as its screen stops or the app leaves the foreground. It does not keep playing in the background. Its decoder follows the handoff grace and is not held for the rest of the session. Returning to the foreground resumes it only when the surface is active again and the reader had not paused.
- Returning to the foreground resumes the viewer only when the reader had asked to play, the page is active, and there is no error.
- A user pause is the reader's choice. A lifecycle pause, a rotation, a focus loss that already had a user pause, and a swipe do not overwrite it. The first interest from a surface that was not already interested does clear it, so a surface that has just appeared may play.

## Failures the reader sees

There is no hidden automatic retry when `firstFrameTimeout` or `stallTimeout` expires. The reader sees **Couldn't play** and Retry. Retry cancels any local-server retry still in flight and starts one fresh request. It never resumes the stalled transfer and it never reuses the failed player.

| Situation | What the reader observes |
| --- | --- |
| Pool cannot take a slot | No player, not playing, not a failure. The still image remains. When a slot later frees, a surface that is still interested gets a player without a new gesture. |
| `firstFrameTimeout` expires in Opening or Buffering | The HUD shows **Couldn't play** and Retry by the end of that timeout, measured from entering Opening. Nothing reloads itself. Waiting does not start or run the clock. |
| Stall after the first frame | The HUD shows **Couldn't play** and Retry by the end of `stallTimeout`, measured from the last byte. Before the first frame this clock does not run. Nothing reloads itself. |
| A later first frame after the silent internal Failed state | That failure clears and playback is Playing. |
| A later first frame after **Couldn't play** | **Couldn't play** stays. Only Retry clears it. |
| Other player error | **Video unavailable** and Retry. |
| Origin or loopback `429` | Loopback status `429`. The viewer shows **Video rate limited. Try again later.** and a countdown. It reloads itself at most three times, so a refusing CDN is not hammered. Each wait is at least the server's `Retry-After` and at least 5 s, plus up to 3 s of jitter. After that, Retry stays until the reader asks. This visible countdown is the only automatic reload. |
| Loopback `502`, `404`, `416` | The player fails or ends. The viewer shows **Video unavailable** unless the status was `429`. |
| Wait for a download that failed | Nothing. No partial path is returned as a finished file. |
| Share when no finished file exists | The share sheet receives the link instead of a file. |
| iOS file that cannot be staged or decoded | "This video couldn't be loaded. Check your connection, then retry, or save the file to play it." Retry is visible. A first-frame timeout or a stall does not retry itself first. |
| iOS conversion failure | "This WebM couldn't be converted for playback on this iOS version. Save the file to play it." No output file remains. |
| Photos conversion failure | The export fails and no partial MP4 remains. The original is still there. |
| Spoiler | No playback and no error. The cover stays until the reader reveals it. |
| Prefetch or prefix warm fails | No error is shown. Playback of the current video is unchanged. |
| Corrupt cached file | The bad entry is discarded and the source loads once more through the normal loading state. If that load fails, **Couldn't play** and Retry. |
| Disk full, or an object over the ceiling | The normal error and Retry. No crash. |

## Settings

- The video cache limit applies immediately. Lowering it trims the least recently used finished files and keeps what is on screen or downloading. Settings shows the current usage. Clearing the media cache removes finished video files, leaves an active download running, and then reads zero finished bytes.
- Card autoplay is Always, Wi-Fi only, or Never. A spoiler never autoplays in any mode.
- Preload of the next clip follows its setting. Off means the next clip is not prepared and a stored warm is cleared. A metered network or data saver prepares only the current item when the setting requires Wi-Fi or an unmetered link.
- The viewer loops while the duration is unknown or the clip is at most 30 s, unless the reader turns looping off. A per-clip override lasts for that clip only and resets when the clip changes. Inline shared playback loops until a caller turns looping off.
- The iOS start-muted setting keeps the next video muted even if this process was unmuted.
- App, site, and board playback settings supply autoplay, start-muted, loop, and preload. The value in effect is the most specific one that is set, which is the value the settings screen already shows for that board.

## Threading and lifecycle

- Player commands and published playback flags are updated on the main thread. Eviction is delivered on the main thread even if the pool was asked from another thread.
- Taking and releasing a reference is safe on the thread that holds the surface. Callers do not use a playback after its last release.
- Disk, origin, and cache work runs off the main thread. Serving a connected player must not wait on the main thread.
- Decoder teardown does not run on the frame that disposed the surface. Pending teardowns stay bounded.
- The local server and the pool outlive a single screen. Shutdown is for process end and tests.
- With the app lock on, leaving the app purges the video cache except the video that is on screen or awaited, so unlock resumes that playback. The cache is not encrypted. A ceiling of zero means finished files are removed when they are not kept for an open video.
- iOS clears its 128 MB image cache when native caches are cleared. That does not delete a video that is on screen.
- Process death drops playhead and session mute, and the next launch deletes leftover incomplete downloads. See [After the process dies](#after-the-process-dies-and-when-the-disk-is-unhappy).

## Before deletion

Record today's behaviour before the previous playback sources are deleted. Each recording stores inputs, observable outputs, and timings as a JSON fixture under `qa/video-characterization/`. The rewrite runs the same scenarios and compares. Parity is the default. A difference is allowed only when this specification says the new behaviour on purpose.

Every recording states the commit, the device or emulator, the Android or iOS version, and the network profile.

| ID | Record | How | Where |
| --- | --- | --- | --- |
| CH-01 | Existing unit and instrumented suites passing as they are: loopback server, prefix warm, rate-limit policy, play/pause session rules, off-frame release, playback smoke | Run and archive the JUnit XML | CI |
| CH-02 | Inline to fullscreen handoff. For gaps of 100, 200, 300, and 600 ms with no surface showing the video, record whether the same player and the same local stream survive, and where the playhead is. This is the recording that answers the [open question](#open-question). | Instrumented test with a fake clock or real delays, and a counting fake origin | CI (emulator) |
| CH-03 | Pool saturation. Five surfaces each wanting playback at once, at equal and at differing on-screen fractions. Record which surface gets no player, and whether a later change of interest frees one. | Instrumented, players counted | CI (emulator) |
| CH-04 | Process restart with leftover incomplete downloads (kill the app mid-download). Record whether they survive the next launch, and whether they count in the cache size shown in Settings. | Device or emulator, list the cache folder | Device |
| CH-05 | Disk full or low storage mid-download. Record whether the video ends in an error, whether incomplete files remain, and whether the app stays responsive. | Device | Device |
| CH-06 | Network loss mid-stream, and the origin closing early. Record loopback status, how many retries, the total wait, and what the viewer shows. | JVM test with a fake origin that drops connections | CI |
| CH-07 | Stalled network mid-body (connected, then no bytes). Record whether playback buffers without end or fails. | JVM test with a fake origin that stalls | CI |
| CH-08 | Origin ignores HTTP ranges on a resume (answers 200 to a ranged request). Record whether the output restarts from byte 0 and stays byte-exact. | JVM test | CI |
| CH-09 | Repeated pause and resume while scrubbing to new targets. Record whether every target is reached and whether playback resumes correctly. | Instrumented | CI (emulator) |
| CH-10 | Rate-limited origin (429 with and without `Retry-After`). Record the countdown, the automatic reload count (at most 3), and the wait spread from jitter. | JVM for timing; instrumented for the text | CI |
| CH-11 | Background and return, with and without picture-in-picture, and rotation during playback. Record play, pause, and playhead. Include shared inline playback, not only the viewer. | Instrumented or device | Device preferred |
| CH-12 | Audio focus. Another app playing music, muted versus unmuted video, and interruptions (call, alarm). | Manual on device | Device |
| CH-13 | Headphones unplugged or Bluetooth disconnected during unmuted playback. | Manual on device | Device |
| CH-14 | App lock. Leave the app with the lock on while a video plays. Record which cached files remain and whether playback resumes after unlock. | Device | Device |
| CH-15 | Cache limit change (300 MB down to 100 MB) with files on disk. Record eviction order (least recently used first) and whether on-screen videos are kept. | JVM test on a temporary folder | CI |
| CH-16 | Loopback probes from a second client: no token, wrong token, guessed id from the public URL, oversized request, many idle connections, non-loopback interface. | JVM with sockets; device for a real second app | CI and device |
| CH-17 | Performance baseline. Swipe-to-next-video time, memory over 100 swipes, frame timing at 120 Hz, memory on a 1,000-reply thread. | Macrobenchmark or Instruments | Real devices (Pixel 10 Pro XL, iPhone with ProMotion, iPad) |
| CH-18 | iOS WebM. A WebM on iOS 17.4 and later (WebKit path) and on older iOS (conversion path), including a long or large WebM. | XCUITest | Simulator (CI) and device |

## Black-box acceptance tests

Each test drives observable behaviour or the signatures in [Caller compatibility](#caller-compatibility). None may depend on a private type, a log line, or a source layout.

**Device only:** 11, 26, 33, 34, 35, 37, 44, 45, 47, 49, and 51. Tests 32 and 36 need a simulator and a device. Tests 48 and 50 are device for the real transition and may check state in CI. Every other test runs in CI (JVM, Robolectric, emulator, or iOS simulator).

### Shared playback

1. Two requests for the same source share one playback. A different source is a different playback. The last release makes the next request a new playback with a zero playhead.
2. A second request does not change mute, speed, or loop already set.
3. Inline to fullscreen, completed within the handoff grace (at least `OrbinMotion.viewerOpen`), keeps the same player and the same playhead, and does not contact the origin again. Closing within that same grace does not restart playback.
4. After the grace ends with no interest, the decoder is released. A later interest on that same playback resumes at the playhead from the release.
5. Setting speed and loop while a player exists is visible on that player without recreating it.
6. Pausing during playback holds a user pause, and a further toggle resumes. From the ended state, resume starts at zero. A user pause survives backgrounding and a swipe away and back.
7. A scrub past a known duration clamps to the end. During the scrub, the scrub target follows the finger and the polled playhead does not. Ending the scrub resumes only if the clip was playing and the user had not paused.
8. Silent interest stays at volume zero. Audible interest plays at full volume even when the muted flag is set. Dropping the audible surface restores silence while the muted flag remains set.
9. A prefetch of a `file` URI does not create a download. A prefetch of an `https` URL can finish into a cached file without a player.
10. With the ceiling full, silent takeover uses `silentTakeoverRatio` (2). A silent request at 0.40 takes a silent holder at 0.20. A silent request at 0.39 does not take a silent holder at 0.20. A silent request at 0.51 does not take a silent holder at 0.50. A full-screen silent request takes a silent holder that is only a sliver (the holder's fraction is at most half). A silent holder at 0 is taken by any visible request. A request that may be heard takes any silent holder. A silent request does not take a holder that may be heard. The owner who loses the player is told on the main thread, and a later interest resumes at the stored playhead. A player nobody wants can be taken by any new request. A tie may take any of the tied least-important players.
11. **Device only.** Releasing eight players in one frame does not delay that frame with decoder teardown. Live players never exceed the ceiling, and the ceiling is at most four.

### Local server

12. The first resolve of a remote object is a loopback URL. Reading it yields the origin bytes and one origin request. After the file is finished, resolve returns a `file` URI and the origin is not contacted again.
13. A `Range` of the last 1024 bytes, issued while a multi-megabyte object is still downloading from the start, returns `206` and those exact bytes, without waiting for the forward download to reach that range. A following read from the start still receives the object in order.
14. A request without the token, with a different token, with an extra path segment, with an unknown id, or with an id guessed from the public URL and no valid token, all return the same `404`. A second server instance uses a different token of at least 128 bits.
15. A request line longer than 8 KiB and a request with 65 header lines both return `431` without the server retaining the surplus. A line of exactly 8 KiB is parsed. LF-only line endings are accepted.
16. Once the length is known, `bytes=-0` returns `416` and `Content-Range: bytes */<length>`, not `206`.
17. An open range against a chunked origin either omits `Content-Length` or sets it to the real body size, and the body matches. It is not a value near the top of a 64-bit length.
18. An origin that closes before the promised length ends the loopback response (`200` with the bytes received, or `502`) after at most four retries and within about 15 s of waiting. The test fails if the connection is still open past that budget.
19. An origin `429` is returned to the loopback client as `429`.
20. Lowering the ceiling deletes the least recently used finished file first and leaves a newer one that fits. Clearing finished files reports zero bytes. Purging what is not on screen keeps the file still watched, drops a finished file that was unwatched, drops a prefetch still in progress, and leaves the cache empty of that prefetch.
21. A short object that finishes before the client connects is still returned in full from the URL already issued. After the finished cache is cleared, that same URL returns `404`.
22. A `Host` for another site returns `400`. `POST` to a valid stream returns `405`. `HEAD` returns the media headers and an empty body.
23. An object larger than the ceiling leaves no finished file and no incomplete file.
24. Seven waiting prefetches result in at most six queued. While a watched download is unfinished, background prefetches do not run ahead of it. With nothing watched, at most two background downloads run.
25. A wait on a failed download returns nothing. Reported cache size ignores incomplete files.
26. **Device only.** The listener does not accept a connection on a non-loopback address.

### Preload, WebM, swipe, budgets

27. Given three playable clips, settling on the first prepares only the first and the second. The third has no fetch, no decoder, and no conversion. Swiping to the second leaves only the new current clip and the new next clip prepared.
28. A spoiler next to the current clip is not prepared. With preload disabled, or on a metered network when the setting requires Wi-Fi, the next clip is not prepared and a warm already stored for it is cleared. Card autoplay Always, Wi-Fi only, and Never follow the effective App, Site, or Board setting. A spoiler never autoplays.
29. A prefix warm is at most 1 MB, may be smaller, is HTTPS only, expires within about a minute, and a second warm replaces the first. A failed warm does not set a playback error.
30. A WebM whose converted output would exceed `convertedOutputLimit` produces a playable MP4 no larger than that limit. There is no duration cap. The original file's bytes are unchanged. Seek past the portion clamps. Reported duration equals the portion. A WebM that fits is converted in full, however long it is.
31. Cancelling a conversion, including a cancel issued before the job is registered, leaves no output file. A corrupt WebM leaves no output file and does not modify the input.
32. On a WebM-capable system the viewer plays without producing an MP4. A file URL outside the staged folder does not load.
33. **Device only** for captured audio. State may be checked in CI. Swiping from an unmuted video to the next pauses or silences the previous before the next is audible. At no sample are two players both above volume zero. The next video opens unmuted if and only if the session was left unmuted and, on iOS, the start-muted setting allows it. An inline loop stays silent throughout.
34. **Device only.** After 100 swipes through distinct videos, live players are still within the ceiling (at most four, one of them active), at most one prefix is held, no converted output remains for a clip more than one swipe behind, and playback memory is not higher than after the first handful of swipes by more than noise. The recorded `convertedOutputLimit` is the one this run used.
35. **Device only.** On Wi-Fi, with the next video already prepared, the time from swipe settle to that video's first frame is at most 300 ms.
36. The iOS decoded image cache is capped at 128 MB and 250 images. Playback of 100 videos does not increase that cap.
37. **Device only.** Leaving the app with the lock on removes every cached video except the one still on screen, which still plays after unlock.

### Failures, focus, and the machine

38. A surface that was refused a player receives one when another player is released or no longer wanted, without a new reader gesture. The refusal itself is not shown as an error.
39. An origin that answers `200` to a ranged resume still leaves a byte-exact file, restarted from the first byte.
40. After shutdown, the port no longer accepts connections and in-flight downloads are cancelled.
41. No first frame within `firstFrameTimeout` (3 s) shows **Couldn't play** and Retry by the end of that timeout, measured from entering Opening, including a surface that stays in Opening and never reaches Buffering. The loading indicator may appear after `loadingIndicatorDelay` (300 ms) and is not itself a failure. The fail clock does not run while Waiting. Nothing reloads on its own.
42. A stall after the first frame shows **Couldn't play** and Retry by the end of `stallTimeout` (5 s), measured from the last byte. Before the first frame, silence is only `firstFrameTimeout` (3 s). Nothing reloads on its own.
43. Retry after Couldn't play issues one fresh request. It cancels any local-server retry still in flight, does not resume the stalled transfer, and does not reuse the failed player.
44. **Device only.** Killing the process mid-download and launching again deletes leftover incomplete files. They do not appear in the cache size. Playhead and session mute start over.
45. **Device only.** With almost no free space, a download fails, incomplete files from the attempt are removed, the reader sees the normal error and Retry, and the app stays responsive.
46. A cached file truncated or altered on disk is discarded. The source loads once more through the normal loading state. If that load fails, the reader sees **Couldn't play** and Retry. There is no further silent attempt.
47. **Device only.** Unplugging headphones or disconnecting Bluetooth audio during unmuted playback pauses it. Audio does not continue on the loudspeaker.
48. Rotation keeps the same player, playhead, and mute, and does not contact the origin again.
49. **Device only.** A muted video does not interrupt music in another app. An unmuted video takes focus. A transient interruption ducks or pauses and can resume. A call pauses playback.
50. Shared inline playback pauses when the app leaves the foreground or its screen stops, and it does not enter picture-in-picture. The viewer may remain in picture-in-picture. Returning resumes inline playback only if the surface is active and the reader had not paused.
51. **Device only.** Immersive scrolling keeps at least 99% of frames on time at 120 Hz. A 1,000-reply thread that includes video stays under 300 MB.
52. With reduced motion on, the viewer open and close are a 120 ms linear crossfade, and a handoff that finishes within the handoff grace still keeps the same player and does not restart. The grace is at least the full `OrbinMotion.viewerOpen` (220 ms), not the 120 ms crossfade.
53. A surface that is granted a player and stays in Opening, never reaching Buffering, shows **Couldn't play** and Retry within `firstFrameTimeout` (3 s), measured from entering Opening. A surface left in Waiting does not start that clock. A loading indicator at 300 ms does not count as that failure.
54. While the local server is still retrying an early close (at most four tries, within about 15 s), pressing Retry cancels that in-flight retry and starts one fresh request.
55. A first frame that arrives during the silent internal Failed state clears that failure and playback is Playing. The same late first frame does not clear **Couldn't play**. Once **Couldn't play** is shown, only Retry clears it.

## Similarity gate

Before the previous playback sources and their credits are deleted, compare the new video files with:

1. The three current Android playback files named in [Withdrawn sources](#withdrawn-sources).
2. The upstream project's video sources from its PR #89: `lib/services/video_server.dart`, `lib/widgets/video_players.dart`, `lib/widgets/media_video.dart`, the feed player module, and `video_scrub_gesture.dart`. The feed player module is named here only as that module. A specific source filename for it was not confirmed.

Tools:

- JPlag, for token and structure similarity. It supports Kotlin. It does not support Dart.
- For the Dart originals, a normalized-token overlap: identifiers replaced by a placeholder, comments and whitespace removed, 8-token windows. Plus a lexical check for distinctive names and comments.
- A search of the new files for distinctive names and comments from the old files and from those Dart sources.

All of the following must hold:

- JPlag average similarity between the new Kotlin files and the old Kotlin files is under 10%.
- No single matched token run is longer than 30 tokens, except a public API or a platform call, and our own caller-compatibility signatures in the appendix.
- Normalized 8-token-window overlap with the Dart sources is under 2%.
- No shared run of 12 or more tokens, except public protocol strings.
- No copied comments, and no private names from the old implementation, in the new code.

Anything over a threshold goes to a human reviewer who did not write the new code. That reviewer decides whether it is shared platform idiom or derivation.

Scores are evidence, not proof of independence. The clean-room process (this specification as the only design source) is the main guarantee. This gate is practical caution, not legal advice.

## Open question

Characterization answers this. This specification does not, and it must not be answered by reading the previous sources.

Does opening today's inline loop in the fullscreen viewer start a second player, or continue the same one? CH-02 records the answer.

The replacement's required behaviour is separate, and is already decided: a handoff that completes within the handoff grace (at least `OrbinMotion.viewerOpen`) keeps the same player and does not restart.

A missing first frame is `firstFrameTimeout` (3 s). A stall after the first frame is `stallTimeout` (5 s). `loadingIndicatorDelay` (300 ms) only shows a loading indicator. Neither fail clock is open. Both failures show **Couldn't play** and wait for Retry. A late first frame does not clear **Couldn't play**.

## Withdrawn sources

When a replacement meets this contract, the similarity gate, and the characterization comparison, delete these files. They are the previous Android playback implementation. Do not open them to implement this specification.

| Path | What it is |
| --- | --- |
| `media/src/main/kotlin/com/orbin/media/video/MediaVideo.kt` | Shared playback session. |
| `media/src/main/kotlin/com/orbin/media/video/VideoPlayers.kt` | Process-wide player pool and lease. |
| `media/src/main/kotlin/com/orbin/media/video/VideoServer.kt` | Loopback stream and disk cache. |

No other file in the tree is that implementation. Mentions elsewhere in design notes, the feature-parity audit, settings copy, and the FFmpeg package notes are not this playback code. The FFmpeg licence texts under `iosApp/Orbin/ThirdPartyNotices/` stay.

## Caller compatibility

Signatures only. Behaviour is specified above. Callers keep compiling against these declarations. The replacement may satisfy them with the same types or with an adapter.

```kotlin
class MediaVideo {
    val source: String
    var muted: Boolean
    var rate: Float
    var loop: Boolean
    val isPlaying: StateFlow<Boolean>
    val isBuffering: StateFlow<Boolean>
    val hasFirstFrame: StateFlow<Boolean>
    val failed: StateFlow<Boolean>
    val positionMs: StateFlow<Long>
    val durationMs: StateFlow<Long>
    val scrubPositionMs: StateFlow<Long?>
    val player: StateFlow<Player?>
    val currentPlayer: Player?
    val priority: Float

    fun want(context: Context, owner: Any, audible: Boolean = false, shownFraction: Float = 1f)
    fun unwant(owner: Any)
    fun togglePlay(context: Context)
    fun startScrub()
    fun scrubTo(targetMs: Long)
    fun endScrub()
    fun prefetch(context: Context)
    fun release(owner: Any)

    companion object {
        fun obtain(source: String, muted: Boolean = true): MediaVideo
    }
}

object VideoPlayers {
    fun acquire(
        context: Context,
        mediaSourceFactory: DefaultMediaSourceFactory,
        priority: Float,
        muted: Boolean,
        onEvicted: () -> Unit,
    ): VideoLease?

    fun release(lease: VideoLease)
    fun defaultMediaSourceFactory(context: Context): DefaultMediaSourceFactory
}

class VideoLease {
    val player: ExoPlayer
    var priority: Float
    var wanted: Boolean
    fun release()
}

class VideoServer {
    fun maxCacheBytes(): Long
    suspend fun setMaxCacheBytes(bytes: Long)
    suspend fun source(url: String): String
    fun watch(url: String)
    fun unwatch(url: String)
    suspend fun prefetch(url: String)
    fun progressOf(url: String): StateFlow<Float?>
    fun loadedOf(url: String): StateFlow<List<Pair<Float, Float>>>
    suspend fun cachedFile(url: String): File?
    suspend fun downloadedFile(url: String, onProgress: ((Float?) -> Unit)? = null): File?
    suspend fun evict(url: String)
    suspend fun cacheSize(): Long
    suspend fun clearCache()
    suspend fun purgeUnwatched()
    fun close()
}

object SessionAudio {
    var muted: Boolean
}

interface VideoCacheRepository {
    suspend fun usageBytes(): Long
    suspend fun clear()
    suspend fun clearExceptOpenVideos()
    suspend fun setMaxCacheBytes(bytes: Long)
}

class VideoPreloader {
    fun prefetch(url: String, scope: CoroutineScope, owner: Any? = null): Job?
    fun clear(owner: Any? = null)
}

interface VideoMediaEntryPoint {
    fun videoServer(): VideoServer
}
```
