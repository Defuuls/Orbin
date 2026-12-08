# Video playback specification

This document is the behaviour contract for Orbin's shared video playback. It states what callers can observe: public inputs and outputs, playback states, preload limits, WebM results, the local byte stream as a client sees it, audio across a swipe, failures, threading, and the memory and timing budgets in `docs/redesign-plan.md`.

A replacement is written from this document alone. It must keep the public types and methods below so current callers still compile. It must not preserve any previous internal layout, control flow, or naming. Where this document sets a ceiling that today's device conversion does not enforce, the ceiling is the requirement.

Out of scope: visual design, catalog layout, and still-image decoding except the memory cap in [Budgets](#budgets). FFmpeg's own licence notices stay where they are; they are not part of this playback surface.

## Budgets

Measured on a Wi-Fi link, on an iPhone with ProMotion, an iPad, and a Pixel 10 Pro XL:

| Budget | Required result |
| --- | --- |
| Swipe to the next video | The next video is playing within 300 ms of the swipe settling, when that video was the prepared one and the origin is reachable. "Playing" means the first frame has been shown or the playhead has advanced. |
| Memory across swipes | Process memory attributable to playback stays flat across 100 swipes. Player count, decoded frames, prepared clips, and converted outputs do not grow with the number of swipes. |
| iOS decoded image cache | At most 128 MB of decoded image data, and at most 250 images. Playback must not raise that cap, store video frames in it, or size it as a fraction of device RAM. |
| Simultaneous decoders | At most four live players in the process. Feed autoplay uses at most one of them. |
| Disk cache | Default 300 MiB (300 × 1024 × 1024 bytes) of finished video files. The limit is configurable, including zero. Incomplete downloads do not count. |
| Player buffer | A player may start once about 500 ms is buffered, needs about 1 s after a rebuffer, keeps about 1.5 s when the stream allows, and does not hold more than about 8 s ahead. |
| Prepare set | Only the video on screen and the next video are prepared. Nothing further ahead is fetched, decoded, or converted. On a metered network or with data saver on, only the video on screen is loaded. |

Phase 0 missed the swipe and memory budgets when too many videos were prepared, when WebM was converted on device with no ceiling, and when the image cache tracked a quarter of RAM. Those three outcomes are forbidden. The third round of that spike is the lesson this section encodes; its raw numbers were not kept, so the table above is the contract.

## Shared video

`MediaVideo` is one playback of one source, shared by every surface that shows that source (an inline loop and a fullscreen viewer are the same playback).

### Obtaining it

`MediaVideo.obtain(source, muted = true)` returns the live instance for `source`, or creates one. Each successful obtain holds one reference. The `muted` argument applies only when the instance is created. A later obtain of the same source returns the same instance and ignores `muted`.

`release(owner)` drops that caller's interest (see [Interest](#interest)) and one reference. The last reference destroys the instance: a later obtain starts over, with mute, rate, loop, pause, failure, and playhead at their initial values. Destroy is immediate. It does not wait for the grace interval below.

Initial values on a new instance: muted as given, rate `1`, loop on, not playing, not buffering, no first frame, not failed, position `0`, duration `0`, no scrub target, no player.

### Interest

Surfaces do not own the player. They declare interest.

`want(context, owner, audible = false, shownFraction = 1)` registers `owner`. `shownFraction` is clamped to `0..1`. The first registration from an owner clears a user pause. Any pending release of the player is cancelled, and playback starts or resumes unless the user has paused.

`unwant(owner)` drops that owner. Unknown owners do nothing. If any owner remains, loudness and pool priority update immediately and the player stays. If none remain, the player stays for 250 ms. Interest declared again in that window keeps the same player, the same playhead, and the same local stream. No new origin fetch is started for a stream that was already open. If the window expires with no interest, the player is released and the source is no longer treated as on screen. The playhead is remembered on that instance so a later `want` seeks back to it.

`priority` is the highest interest. An owner with `audible = true` contributes `2`. Any other owner contributes its shown fraction. A fullscreen surface passes audible interest. An inline surface does not.

### What callers read

All of these are observable for the life of the instance:

| Member | Meaning |
| --- | --- |
| `source` | The source string passed to `obtain`. |
| `muted` | When set, loudness updates immediately. |
| `rate` | Playback speed. When set, the live player uses it immediately. Held for the next player. |
| `loop` | When true, the clip repeats. When false, it plays once and ends. Applied immediately and held for the next player. |
| `isPlaying` | True only while the playhead is advancing. |
| `isBuffering` | True while the player is waiting on data and has not failed. |
| `hasFirstFrame` | Becomes true when the first frame is shown. A later first frame also clears failure. Not cleared merely because the player was released. |
| `failed` | Becomes true when the player reports an error. Buffering is cleared. Not cleared merely because the player was released. |
| `positionMs` | Playhead while playing and not scrubbing, refreshed about every 50 ms. Stands still while paused or while scrubbing. |
| `durationMs` | Known duration once the player is ready and the duration is positive. Stays at the last known value. |
| `scrubPositionMs` | The scrub target while a scrub is active, otherwise empty. |
| `player` / `currentPlayer` | The live Media3 `Player`, or empty when none is held. Inline playback binds this object directly. |

`prefetch(context)` asks the local cache to fetch an `http` or `https` source in the background without showing it. Any other scheme does nothing. Prefetch does not count as interest and does not start playback.

### Transport

`togglePlay(context)`: if the playhead is advancing, pause and remember that the user paused. If it is not, clear that pause; if the clip has ended, seek to the start; then play. If no player exists, start one.

`startScrub()` pauses and remembers whether it was playing. With no player, it does nothing.

`scrubTo(targetMs)` seeks. If the duration is known and positive, the target is clamped inside the clip. Otherwise it is clamped at zero. The scrub target is published. The polled playhead does not move until the scrub ends.

`endScrub()` clears the scrub target. Playback resumes only if it was playing when the scrub began and the user has not paused.

### Playback states

```text
Idle  --want, not user-paused-->  Opening
Opening  --player acquired-->  Buffering
Opening  --pool refuses-->  Idle
Buffering  --first frame-->  Playing
Buffering  --error-->  Failed
Playing  --data stall-->  Buffering
Playing  --user pause or scrub start-->  Paused
Playing  --media ends and loop is off-->  Ended
Paused  --toggle or end of scrub that should resume-->  Playing
Ended  --toggle-->  Playing at the start
Playing or Paused  --last interest gone for 250 ms, or pool eviction-->  Suspended
Suspended  --want-->  Opening at the remembered playhead
Failed  --later first frame-->  Playing
Any  --last release-->  destroyed
```

Eviction and the 250 ms release both remember the playhead, clear the published player, and report not playing and not buffering. They do not by themselves clear the first-frame or failure flags.

While a source is being resolved, losing the player (eviction, or the instance being replaced) abandons that resolution. An `http` source that was marked on screen for that attempt is unmarked if playback will not use it.

An `http` or `https` source is opened through the local server in [Local serving](#local-serving). Any other source is opened as given (a `file` URI plays without the server).

## Player pool

`VideoPlayers` is the process-wide pool behind `MediaVideo`.

`acquire(context, mediaSourceFactory, priority, muted, onEvicted)` returns a lease or nothing.

- At most four leases exist.
- When a slot is free, the request gets a lease.
- When all four are held, the lowest-priority lease is the candidate. If several share that priority, the one acquired earliest is the candidate.
- A candidate that is still wanted is taken only when the new priority is at least 0.25 higher. Otherwise `acquire` returns nothing and no lease changes.
- A candidate that is not wanted is taken even if its priority is higher.
- The taken lease is notified through `onEvicted` on the main thread. The slot is free before the new player is created. The notice must not deadlock if it asks for another lease. After the call, the pool still holds at most four live players.
- `muted` controls whether this player asks for audio focus at creation. Loudness can change later.

`VideoLease` exposes its Media3 `ExoPlayer`, a mutable `priority`, a mutable `wanted` flag (true until the holder says otherwise), and `release()`. `release()` is safe to call more than once. Releasing a lease the pool no longer holds does not release a different player's resources.

`defaultMediaSourceFactory(context)` is the factory `MediaVideo` uses so local and remote reads share the app's media transport.

Stopping a player returns at once. Releasing its decoder does not run inside the frame that dropped the surface: the player is told to stop immediately, and destruction runs later on the main thread once that thread is idle (about 500 ms later). At most 16 destructions wait. A 17th runs the oldest destruction immediately so the wait stays bounded.

## Local serving

`VideoServer` is the process-wide cache and loopback stream. The app injects one instance. Tests may construct one with a cache directory and an HTTP client. The app instance stores files under the application cache directory in `orbin_video_cache`.

Upstream bytes are fetched with the app's video HTTP stack (encrypted DNS and the app's request policy). The player's reads of the loopback address do not use that stack: they are not proxied, and a redirect off the loopback host is not followed.

### Address

The listener binds only `127.0.0.1`, on an ephemeral port.

`source(url)` marks `url` as on screen and returns what the player should open:

- If a finished file for `url` is already on disk and no download of it is active: a `file` URI for that file. Progress is complete. The file's last-used time is updated. The origin is not contacted.
- Otherwise: `http://127.0.0.1:<port>/<token>/<id>`, and the download starts or joins one already running.

`token` is 32 hexadecimal characters, chosen anew for each server instance, never written to disk, and never logged. Request paths contain it, so request lines are not logged either. `id` is a non-empty path segment with no slash, and it is a pure function of the remote URL: two server instances given the same URL publish the same id and different tokens. The id is not a secret. Anyone who knows the public URL can reconstruct it. A request with the wrong token is answered exactly like a request for an unknown id.

`watch(url)` marks `url` on screen so its download outranks background work. `unwatch(url)` clears that mark. Neither starts a download by itself.

### Cache control

| Method | Result |
| --- | --- |
| `maxCacheBytes()` | The current ceiling. |
| `setMaxCacheBytes(bytes)` | A negative value is stored as zero. The same value as before does nothing. Otherwise the oldest finished files are deleted until the finished bytes are within the ceiling, or no deletable file remains. Files for URLs that are on screen, awaited, or downloading are kept, so usage may sit above the ceiling while those URLs are open. |
| `cacheSize()` | Bytes of finished files only. |
| `cachedFile(url)` | The finished file, or nothing if it is absent or a download of `url` is still active. |
| `clearCache()` | Deletes finished files and forgets finished streams, so a loopback URL issued earlier answers 404. Active downloads and their incomplete files remain. Progress for a URL that is not still downloading returns to unknown. |
| `purgeUnwatched()` | Cancels and deletes every download and every file except URLs that are on screen or awaited. Stray files in the cache directory go too. An empty directory succeeds. Progress for everything removed returns to unknown. |
| `evict(url)` | Cancels that download, deletes its finished and incomplete files, and clears its progress. |
| `downloadedFile(url, onProgress)` | If a download is active, waits for it, counting the URL as awaited (same priority as on screen) until the wait ends. Returns the finished file, or nothing if the download failed. If no download is active, returns `cachedFile`. |
| `progressOf(url)` | Unknown until the length is known, then the fraction of the file written from the start, in `0..1`, and `1` when the file is finished. |
| `loadedOf(url)` | Fractional intervals that are actually readable: the prefix from the start, plus any range fetched out of order. Empty until something is readable. One full interval when the file is finished. |
| `close()` | Stops accepting connections and cancels downloads. |

Finished filenames keep a recognised extension from the URL path, ignoring the query: `webm`, `mp4`, `m4v`, `mov`, `ogg`, `mkv`. Anything else is stored as `.bin`. The same URL, including its query, always maps to the same file in a given directory. Incomplete data is stored beside finished files, is excluded from `cacheSize`, and is removed when its download is abandoned. A finished file replaces the incomplete one before `cachedFile` reports it.

A single object larger than the current ceiling is not kept. Its incomplete data is removed and the download fails.

### Scheduling

- Downloads for URLs that are on screen or awaited start immediately and are not paused for background work.
- While any such download is unfinished, background downloads pause.
- Otherwise at most two background downloads run.
- `prefetch(url)` does nothing if a finished file exists or a download is already known. Otherwise it queues a background download.
- At most six prefetches may be waiting to start. Further prefetches drop waiting ones (not ones that have started) until six remain.
- At most 16 downloads that have just finished remain answerable at their old loopback URL, so a player that connects after a short file has already been written still receives the body. Older finished URLs then answer 404 even though `source(url)` would now return the file. `clearCache` drops them immediately.

### What a loopback client sees

One request per connection. The response ends with `Connection: close`.

Accepted methods are `GET` and `HEAD`, compared without case sensitivity. `HEAD` returns the same headers and no body. Any other method, once the token and id are valid, is `405` with an empty body.

Routing, before the stream is considered:

| Request | Status |
| --- | --- |
| Closed connection, or bytes that are not a request line | No status line. The connection closes. |
| Request line longer than 8192 bytes, or more than 64 header lines | `431`. The surplus is not buffered. A line of exactly 8192 bytes is still a request. |
| `Host` present and not `127.0.0.1:<port>` or `localhost:<port>` | `400` |
| Missing token, wrong token, unknown id, extra path segment, or empty id | `404`, and those cases are indistinguishable |
| Idle connection that sends no request | Closed after 5 s |

A line may end with CR LF or with LF alone. Header names are matched without case. Only the first range in a `Range` header is used. The query string on the loopback path is ignored.

At most 16 client connections are served at once. Further connections are closed with no status.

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

The body is readable as it arrives. A client blocked on a byte that is not yet present waits; it is not given a hole. A range whose start lies more than 256 KiB beyond the contiguous prefix already stored is fetched from the origin on its own and becomes readable without waiting for the prefix to reach it. The forward download continues. That is how a WebM whose index sits at the end of the file can seek while the picture is still downloading. A range that would begin at or beyond the cache ceiling is not fetched.

If the origin answers `429`, the loopback client receives `429` and the download is not retried. If the origin never sends headers, the client receives `502` after about 10 s. Any other origin failure, or a connection that closes before the promised length, is retried at most four more times. Waits are 0.5 s, 1 s, 2 s, and 4 s, and never longer than 5 s. An attempt that advances the stored prefix refreshes that retry count. An attempt that adds nothing spends one retry. When the budget is exhausted the client receives `502` if nothing was stored, or the bytes that were stored and then a completed response. The connection does not stay open.

If the origin ignores a range request and returns `200`, the download starts again from the first byte.

`source`, `prefetch`, and the cache methods that touch disk do that work off the main thread. `watch`, `unwatch`, and progress may be observed from any thread. `close` stops the listener.

## Preloading

Automatic preparation covers two items only: the video on screen, and the next video. "Prepared" means a bounded fetch, a warm decoder, or a bounded conversion. It does not mean a finished download of every later file.

- The video after next is not fetched, decoded, or converted.
- A video that has been left, and is not the new "next", drops its decoder and any in-flight conversion. Its disk file may remain until the cache ceiling or a purge removes it.
- A spoiler is not prepared and does not autoplay. It stays a covered still until the reader reveals it.
- Metered networks and data saver prepare only the current item. The next clip is not requested, and an existing next-clip warm is cleared.
- Changing page cancels the previous next-clip request. Leaving the screen clears it. A clear from one screen does not cancel a warm that a replacement screen has already taken over.
- The next clip is not warmed until the current page has settled. A fling does not open a transfer per card.
- The in-memory warm for that next clip is a single prefix of at most 1 MiB, from the first byte, over HTTPS only. Plain HTTP is refused. The prefix lives in process memory, is not written as its own plaintext file, and expires 60 s after it was stored. A newer warm replaces it. There is only one such prefix. A failure, a cancel, a non-media response, or an origin that ignores the range and would require reading past 1 MiB leaves the warm empty and does not surface as a playback error.
- `VideoServer.prefetch` remains available for an explicit single-URL request. Automatic swipe, feed, and gallery preparation must not use it to queue a list of later videos.

Home asks for at most one upcoming clip, and drops it when preload is turned off or the feed leaves. The gallery asks for the next playable, non-spoiler clip only when clip preload is allowed on the current network.

## WebM

WebM is an ordinary cached video on Android: the local server stores it, serves it, and honours a far range so the end of the file (the index) can be read while the forward download continues. Playback starts from the prefix already received. Bytes that have not been fetched are not invented.

On iOS the engine follows the system:

- Where WebKit can decode WebM (iOS 17.4 and later), the viewer plays a local document and does not convert. That document is confined to one staged folder. A file URL outside that folder loads nothing and the viewer shows its error and Retry. The page does not navigate away, does not open windows, and keeps no persistent media cache or cookies.
- Where it cannot, and whenever playback chooses conversion, the app fetches through its own client when the source is remote, then converts to a system-playable MP4.

Strict encrypted DNS plays from a copy the app fetched. The system player is not given the remote URL.

### Bounded conversion

On-device conversion for playback has two hard ceilings. Work stops when either is reached:

- 30 seconds of source timeline, the same horizon the viewer already treats as a short clip.
- 64 MiB of converted output.

The whole clip is converted only when it sits inside both ceilings. A longer or larger WebM yields a portion, not an open-ended job.

Converted-portion behaviour:

- The playable duration is the portion that was converted. It is never longer than 30 s, and the file is never larger than 64 MiB.
- Seeking is clamped to that portion. Playback ends at the end of the portion. Loop and completion follow the viewer's ordinary rules against that duration, not against the unseen rest of the source.
- The caller can tell a portion from a full clip because the reported duration is shorter than the source when the source exceeded a ceiling.
- If the ceilings stop the job before a single playable frame or audio packet exists, there is no output file and the caller sees conversion failure.
- The caller's original bytes, name, and file protection are unchanged. Source container metadata is not copied into the output.
- Video, when present, is H.264 with even dimensions. Audio, when present, is AAC. The system player can decode the output and can produce a picture from it when the source had video.
- A corrupt input produces no output file and does not modify the input.

At most the current clip and the next clip may be staged or converted. Swiping away cancels the job that is no longer current or next, and deletes that job's partial output and staged copy. Cancellation that arrives before the job is registered still prevents the job from running. A second request cannot be cancelled by a tombstone that was already consumed.

Save-to-Photos uses the same converter, keeps the original, and the caller owns the output. Failure and cancellation leave no partial MP4. Playback conversion and a Photos export do not share an unbounded job.

## Audio and mute while swiping

- Every video starts muted until the reader unmutes one. That choice is `SessionAudio.muted`, process-wide, default true, and not a saved setting. After an unmute, the next video opens with sound for the rest of the process. Muting again applies to the next video too.
- iOS also stays muted when the playback setting says to start muted, even if the session is unmuted. Inline previews are always muted.
- An inline interest is silent: volume stays at zero even when the session is unmuted. An audible interest (the fullscreen viewer) plays at full volume even if the shared video's muted flag is set. When the last audible owner leaves, mute follows the muted flag again.
- A page that is no longer the active page pauses immediately, before the next page can become audible. Two players are never audible at once. Silence is volume zero or a paused player, not a later fade.
- The 250 ms grace keeps a decoder warm across a handoff of the same source. It does not keep the previous source audible.
- Only an unmuted player asks the system for audio focus. A muted player does not pause or duck other apps. Once focus is held, a focus loss pauses or ducks that player.
- Hold-for-double-speed does not change mute or which player is held. Releasing the hold restores the previous speed.
- Leaving the foreground pauses playback, unless that player is the one already in picture-in-picture. Only the active viewer page, not a feed row, may enter picture-in-picture. Feed autoplay is at most one player and is silent.
- Returning to the foreground resumes only when the reader had asked to play, the page is active, and there is no error.
- A user pause is the reader's choice. A lifecycle pause and a swipe do not overwrite it. The first `want` from a new owner does clear it, so a surface that has just appeared may play.

## Errors callers see

| Situation | What the caller observes |
| --- | --- |
| Pool cannot take a slot | `acquire` returns nothing. The shared video stays without a player, not playing, and does not set `failed`. |
| Player error other than rate limit | Shared video `failed` is true and buffering is false. The viewer shows "Video unavailable" and a Retry action. |
| Origin or loopback `429` | Loopback status `429`. The viewer shows "Video rate limited. Try again later." and a countdown. It reloads itself at most three times. Each wait is at least the server's `Retry-After` and at least 5 s, plus up to 3 s of jitter. After that, Retry stays on screen and nothing reloads until the reader asks. |
| Loopback `502`, `404`, `416` | The player fails or ends. The viewer shows "Video unavailable" unless the status was `429`. |
| `downloadedFile` after a failed download | Nothing. No partial path is returned as a finished file. |
| Share when no finished file exists | The share sheet receives the link instead of a file. |
| iOS file that cannot be staged or decoded | "This video couldn't be loaded. Check your connection, then retry, or save the file to play it." Automatic retries wait 0.8 s and then 2.4 s, then Retry. |
| iOS conversion failure | "This WebM couldn't be converted for playback on this iOS version. Save the file to play it." No output file remains. |
| Photos conversion failure | The export fails and no partial MP4 remains. The original is still there. |
| Spoiler | No playback and no error. The cover stays until the reader reveals it. |
| Prefetch or prefix warm fails | No error is shown. Playback of the current video is unchanged. |

Retry on the viewer starts a new load of the same source. It does not reuse a player that has already failed.

## Threading and lifecycle

- Player commands and the shared video's published playback flags are updated on the main thread. Eviction is delivered on the main thread even if the pool was called from another thread.
- `obtain` and `release` are safe to call from the thread that holds the surface. The last `release` cancels that instance's work. Callers do not use an instance after its last release.
- Disk, origin, and cache work for the local server runs off the main thread. Serving a connected player must not wait on the main thread.
- Decoder teardown does not run on the frame that disposed the surface. See [Player pool](#player-pool).
- The local server and the pool outlive a single screen. `close` on the server is for process shutdown and tests.
- With the app lock on, leaving the app purges the video cache except the video that is on screen or awaited, so unlock resumes that playback. The cache is not encrypted. A ceiling of zero means finished files are removed when they are not kept for an open video.
- Clearing the unified media cache clears finished video files and reports the new size. It does not cancel an open video's download.
- iOS clears its 128 MB image cache when native caches are cleared. That does not delete a video that is on screen.

## Callers

| Caller | What it uses |
| --- | --- |
| `InlineLoop` | `MediaVideo.obtain`, silent `want` / `unwant`, `release` on dispose. Shows the picture only after the first frame. Cropped thumbnails crop the video; every other scale shows the whole frame. Loops, because a new shared video loops until told otherwise. Drops interest when the surface is inactive or the screen stops, and takes it back on start if still active. |
| `VideoPlayer` | Not the shared video. Its own player. `VideoServer.watch` while the page is active, `unwatch` otherwise, and `source` for `http` and `https`. Pauses when the page is inactive so the next page is the only one that can be heard. Mute reads and writes `SessionAudio`. Loops while the duration is unknown or at most 30 s, unless the viewer overrides that for the current clip. Remembers a playhead for a non-looping clip that is not already near the end. Rate limit and generic failure use the messages in [Errors callers see](#errors-callers-see). |
| `GalleryScreen`, `SavedMediaLibraryScreen` | `SessionAudio` for the viewer mute state. The gallery asks the feed model to warm only the next clip. |
| `GalleryViewModel.prefetchAround` | Prefix warm of the next playable, non-spoiler clip when clip preload is allowed. Cancels the previous warm. Clears it when the screen is destroyed or preload is off. |
| `SubscribedFeedViewModel` | At most one feed prefix warm. Cleared when preload is disabled or the feed leaves. |
| `VideoPreloader` / prefix cache | The 1 MiB HTTPS prefix in [Preloading](#preloading). Owner-scoped clear. |
| `MediaFileShare` | `cachedFile` only. A miss falls back to fetching or to sharing the link. |
| `VideoCacheRepository` | `cacheSize`, `clearCache`, `purgeUnwatched`, `setMaxCacheBytes`. Settings offers 100, 300, 500, and 1024 MB. The default is 300 MB. |
| `LockedExitCleanup` | `clearExceptOpenVideos` when leaving with the app lock on. |
| `VideoMediaEntryPoint` | The process-wide `VideoServer`. |
| iOS viewer | System player, WebM page, or converted MP4, as in [WebM](#webm). Same mute, pause-on-swipe, and bounded next-clip rules. |

`VideoPlayers` is only reached through `MediaVideo`. No screen constructs a pool lease itself.

## Black-box acceptance tests

Each test drives the public API or a loopback client. None may depend on a private type, a log line, or a source layout.

### Shared playback

1. Two obtains of the same source return one instance. A third source is a different instance. The last `release` makes the next obtain a new instance with a zero playhead.
2. A second obtain does not change mute, rate, or loop already set on the instance.
3. `want` then `unwant`, then `want` again from a new owner inside 250 ms, keeps the same player and playhead and does not contact the origin a second time.
4. After `unwant` of the only owner, waiting longer than 250 ms releases the player. A later `want` on that same instance resumes at the playhead from the release.
5. Setting rate and loop while a player exists is visible on that player without recreating it.
6. `togglePlay` during playback pauses, and a further toggle resumes. From the ended state it starts at zero.
7. `scrubTo` beyond a known duration clamps to the end. During the scrub, `scrubPositionMs` follows the finger and `positionMs` does not. `endScrub` resumes only if the clip was playing and the user had not paused.
8. A silent `want` stays at volume zero. An audible `want` plays at full volume even when `muted` is true. Dropping the audible owner restores silence while `muted` remains true.
9. `prefetch` of a `file` URI does not create a download. `prefetch` of an `https` URL can complete into `cachedFile` without a player.
10. A fifth wanted player, no higher than 0.24 above the lowest wanted lease, does not evict. A request at least 0.25 above that lease does, the evicted owner is told on the main thread, and a later `want` resumes at the stored playhead. An unwanted lease is taken even when its priority is higher.
11. Releasing eight players in one frame returns without waiting on decoder teardown. The live pool size never exceeds four.

### Local server

12. The first `source` of a remote object is a loopback URL. Reading it yields the origin bytes and one origin request. After the file is finished, `source` returns a `file` URI and the origin is not contacted again.
13. A `Range` of the last 1024 bytes, issued while a multi-megabyte object is still downloading from the start, returns `206` and those exact bytes. A following read from the start still receives the object in order.
14. A request without the token, with a different token of the same length, with an extra path segment, or with an unknown id, all return `404`. A second server instance for the same URL uses the same id and a different 32-character token.
15. A request line longer than 8192 bytes and a request with 65 header lines both return `431` without the server retaining the surplus. A line of exactly 8192 bytes is parsed. LF-only line endings are accepted.
16. Once the length is known, `bytes=-0` returns `416` and `Content-Range: bytes */<length>`, not `206`.
17. An open range against a chunked origin either omits `Content-Length` or sets it to the real body size, and the body matches. It is not a value near the top of a 64-bit length.
18. An origin that closes before the promised length ends the loopback response (`200` with the bytes received, or `502`) after at most four retries. The test fails if the connection is still open past that budget.
19. An origin `429` is returned to the loopback client as `429`.
20. Lowering the ceiling deletes the oldest finished file first and leaves a newer one that fits. `clearCache` reports zero bytes. `purgeUnwatched` keeps the file still watched, drops a finished file that was unwatched, drops a prefetch still in progress, and leaves the cache empty of that prefetch.
21. A short object that finishes before the client connects is still returned in full from the URL `source` already issued. After `clearCache`, that same URL returns `404`.
22. A `Host` for another site returns `400`. `POST` to a valid stream returns `405`. `HEAD` returns the media headers and an empty body.
23. An object larger than the ceiling leaves no finished file and no incomplete file.
24. Seven waiting prefetches result in at most six queued. While a watched download is unfinished, background prefetches do not run ahead of it. With nothing watched, at most two background downloads run.
25. `downloadedFile` on a failed download returns nothing. `cacheSize` ignores incomplete files.
26. The listener does not accept a connection on a non-loopback address.

### Preload, WebM, swipe, budgets

27. Given three playable clips, settling on the first prepares only the first and the second. The third has no fetch, no decoder, and no conversion. Swiping to the second drops the first unless it is now the previous current item's neighbour under the same rule: only the new current and the new next remain prepared.
28. A spoiler next to the current clip is not prepared. With preload disabled, or on a metered network when the setting requires Wi-Fi, the next clip is not prepared and a warm already stored for it is cleared.
29. A prefix warm is at most 1 MiB, HTTPS only, expires by 60 s, and a second warm replaces the first. A failed warm does not set a playback error.
30. A WebM longer than 30 s, or one whose converted output would exceed 64 MiB, produces a playable MP4 no longer than 30 s and no larger than 64 MiB. The original file's bytes are unchanged. Seek past the portion clamps. Reported duration equals the portion.
31. Cancelling a conversion, including a cancel issued before the job is registered, leaves no output file. A corrupt WebM leaves no output file and does not modify the input.
32. On a WebM-capable system the viewer plays without producing an MP4. A file URL outside the staged folder does not load.
33. Swiping from an unmuted video to the next pauses or silences the previous before the next is audible. At no sample are two players both above volume zero. The next video opens unmuted if and only if the session was left unmuted (and, on iOS, the start-muted setting allows it). An inline loop stays silent throughout.
34. After 100 swipes through distinct videos, live players are still at most four, at most one prefix is held, no converted output remains for a clip more than one swipe behind, and playback memory is not higher than after the first handful of swipes by more than noise.
35. On Wi-Fi, with the next video already prepared, the time from swipe settle to that video playing is at most 300 ms.
36. The iOS decoded image cache is capped at 128 MB. Playback of 100 videos does not increase that cap.
37. Leaving the app with the lock on removes every cached video except the one still on screen, which still plays after unlock.

## Withdrawn sources

When a replacement meets this contract and its callers, delete these files. They are the previous Android playback implementation and the attribution that names it. Do not open them to implement this specification.

| Path | What it is |
| --- | --- |
| `media/src/main/kotlin/com/orbin/media/video/MediaVideo.kt` | Shared playback session. |
| `media/src/main/kotlin/com/orbin/media/video/VideoPlayers.kt` | Process-wide player pool and lease. |
| `media/src/main/kotlin/com/orbin/media/video/VideoServer.kt` | Loopback stream and disk cache. |

No other file in the tree is that implementation. Mentions of the same upstream project in design notes, the feature-parity audit, settings copy, and the FFmpeg package notes are not this playback code. The FFmpeg licence texts under `iosApp/Orbin/ThirdPartyNotices/` stay.
