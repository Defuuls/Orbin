# Device benchmarks

Physical-device measurements for the performance budgets in `docs/redesign-plan.md`. The same 100-item fixture and the same pass/fail rules run on a Pixel, an iPhone and an iPad. A device whose refresh rate is below 90 Hz (a 60 Hz iPad, for example) is still scored with these numbers and is reported as **not a reference device**.

Clips are not in git. `scripts/gen_bench_clips.sh` builds them locally. Nothing in a measured run contacts a site.

## Metric, test, statistic

| Metric | Android test | iOS test | Judged statistic | Target |
| --- | --- | --- | --- | --- |
| M1 cold start to the first shell | `DevicePerfBenchmark.coldStart` | `DevicePerfTests.testColdStart` | Median of 10 cold launches | < 1,500 ms |
| M1r cold start with the iOS Compose root | — | `DevicePerfTests.testColdStartComposeRoot` (`-OrbinComposeRoot YES`) | Median of 10 cold launches, read only from that test; then that median against `testColdStart`'s from the same run | < 1,500 ms, and no higher than `testColdStart`'s median |
| M2a immersive frames on time | `DevicePerfBenchmark.immersiveFrames` | `DevicePerfTests.testImmersiveFrames` | Pooled share of on-time frames over exactly 5 error-free runs, at least 100 frames each, after 1 warm-up | >= 99% |
| M2b Home feed frames on time | `DevicePerfBenchmark.feedFrames` | `DevicePerfTests.testFeedFrames` | Pooled share of on-time frames over exactly 5 error-free runs, at least 100 frames each, after 1 warm-up | >= 99% |
| M3 next video after a swipe | `DevicePerfBenchmark.immersiveFrames` | `DevicePerfTests.testImmersiveFrames` | P90 of prepared `VideoFirstFrame` samples. Any unprepared clip fails. Fewer than 95% of the 500 clips prepared fails | <= 300 ms |
| M4 memory over 100 immersive swipes | `DevicePerfBenchmark.immersiveMemory` | `DevicePerfTests.testImmersiveMemory` | Median of the 3 runs of (swipe 100 − swipe 5), after 1 warm-up | <= 10% and <= 20 MB |
| M5 1,000-reply thread with video | `DevicePerfBenchmark.longThread` | `DevicePerfTests.testLongThread` | Highest peak of 3 runs, after 1 warm-up | < 300 MB |

M1 is the first frame of the shell on both platforms. Android reads `timeToInitialDisplayMs` from `StartupTimingMetric` (`StartupMode.COLD`). The app does not call `reportFullyDrawn()`, so time-to-full-display is not used. iOS reads `XCTApplicationLaunchMetric`, which is also time to first frame. Cold start launches the normal shell, not the perf fixture, so the first frame is the reader shell.

M2 counts frames, not a hitch ratio. On Android a frame is on time when `frameOverrunMs <= 0`. The scripts pool every frame from exactly five measured iterations, and each iteration must contain at least 100 frames (one per swipe). A one-frame run does not pass. An errored iOS run is a failure, not a run that is dropped. On iOS a `CADisplayLink` in the app compares each frame's timestamp delta with the budget the previous frame was given (`previousTargetTimestamp - previousTimestamp`, which is that frame's `duration`). The app exports `onTime` and `late`. `scripts/bench_ios.sh` divides on-time frames by on-time plus late.

On iOS both roots emit one `ShellDrawn` `os_signpost` event (`subsystem` `io.github.defuuls.orbin.perf`, `category` `Launch`, the root's name as its message) when the shell first draws, so an Instruments trace can line the two launches up. The judged M1 number is still `XCTApplicationLaunchMetric`.

M3 starts when the pager settles on the new page and the player is asked to play. It ends on one event on both platforms: the first frame presented while that player is playing. On Android that is `VideoFrameMetadataListener` while `Player.isPlaying` is true. On iOS that is `AVPlayerItemVideoOutput.hasNewPixelBuffer` while `timeControlStatus == .playing`. A paused preload can render a frame before play; that frame does not end the interval. `onRenderedFirstFrame` and `AVPlayerLayer.isReadyForDisplay` are not the end event. The interval is an async trace section (`Trace.beginAsyncSection` / `Trace.endAsyncSection` on Android, `os_signpost` on iOS), because the play request and the presented frame are different turns of the looper. The section name is `VideoFirstFrame` when that clip was already prepared, and `VideoFirstFrameUnprepared` otherwise. Any unprepared sample fails the metric. Fewer than 95% of the 500 clips (5 runs of 100 swipes) prepared also fails. A non-finite sample fails. Android reads the sections back from the Perfetto trace (`videoFirstFrameMs`). iOS emits the same names with `os_signpost` (`subsystem` `io.github.defuuls.orbin.perf`, `category` `Video`) and records every sample in the result JSON.

M4 samples process memory at swipe 5 and swipe 100. Android uses `dumpsys meminfo` TOTAL PSS. iOS uses `phys_footprint`. `MemoryUsageMetric` (mode Max) is also recorded in the Android benchmark JSON. The judged growth is the median of the three (swipe 100 − swipe 5) deltas. The live player count at swipe 100 is included in the sidecar. One player is held for the page on screen.

M5 opens the fixture thread of 1,000 replies plus the opening post, with one local video, and scrolls until the last item is visible (`THREAD_SETTLED_INDEX` is 1000, the last reply). The run fails if it stops before that. It keeps the highest process-memory sample. Android reports PSS. iOS reports `phys_footprint`. The worst of the three runs is the result. A non-finite sample fails, and the highest peak does not depend on the order of the runs.

M2b scrolls the redesigned feed entry point (`PostCard` media rows today, `com.orbin.ui.feed.FeedScreen` once that package is on main). M5 scrolls the redesigned thread entry point (`PostCard` for the opening video and `ReplyRow` for each reply today, `com.orbin.ui.thread.ThreadScreen` once that package is on main). The benchmark adapter only supplies the fixture and those calls. It does not draw a top bar, a row, or a composer.

The feed gesture is one fling from 90% to 10% of the screen height (80% of the screen), repeated 100 times. The immersive gesture is one page change per swipe, 100 times, through the 100 clips. Playback of the clip that just became current starts when that swipe's animation settles. The next clip is prepared before the play request. Compilation on Android is `CompilationMode.Partial()`.

## Fixture

`fixtures/device-perf/feed.json` is the shared list of 100 items, in order, plus the 1,000-reply thread. Both platforms read that file. The Android benchmark build loads it from the app media directory after `scripts/bench_android.sh` stages the files at `/data/local/tmp/orbin-device-perf`. The iOS app copies them into `DevicePerfClips` only when `scripts/bench_ios.sh` exports `ORBIN_BUNDLE_DEVICE_PERF=1`, or when the OrbinPerf scheme (or an OrbinPerf target) is building. A Release archive never includes them, even if the clips directory exists.

The fixture runs only when asked:

- Android launches `com.orbin.app.benchmark.DevicePerfActivity`, which exists only in the benchmark variants.
- iOS launches with `-OrbinDevicePerfFixture YES` or `ORBIN_DEVICE_PERF_FIXTURE=1`. `devicePerfFixtureRequested` is false otherwise, including for normal Release and App Store launches. `-OrbinUITestBundledDirectory` stays debug-only and does not turn this on.

No journey requests a board, a thread, or a clip from the network. A missing clip fails the run.

`scripts/gen_bench_clips.sh` (and `scripts/bench_android.sh` / `scripts/bench_ios.sh`, which call it when the clips are absent) encodes each row with ffmpeg. Sources are `testsrc2` (even items, 30 fps) and `testsrc` (odd items, 60 fps), then a noise filter with seed `48271 + index`. libx264 is not bit-stable across ffmpeg builds, so the script records SHA-256 next to the clips and checks width, height, frame rate, duration, codec and bitrate with ffprobe. The 480×270 unit-test clip under `app/src/benchmark/res/raw/` is not used here.

| File | Source | Resolution | fps | Duration | Codec | Bitrate |
| --- | --- | --- | ---: | ---: | --- | ---: |
| `clip-000.mp4` | testsrc2 | 1920×1080 | 30 | 10 s | h264 | 8000 kbps |
| `clip-001.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-002.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-003.mp4` | testsrc | 1920×1080 | 60 | 20 s | h264 | 12000 kbps |
| `clip-004.mp4` | testsrc2 | 1920×1080 | 30 | 30 s | h264 | 8000 kbps |
| `clip-005.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-006.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-007.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-008.mp4` | testsrc2 | 1920×1080 | 30 | 20 s | h264 | 8000 kbps |
| `clip-009.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-010.mp4` | testsrc2 | 1920×1080 | 30 | 10 s | h264 | 8000 kbps |
| `clip-011.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-012.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-013.mp4` | testsrc | 1920×1080 | 60 | 20 s | h264 | 12000 kbps |
| `clip-014.mp4` | testsrc2 | 1920×1080 | 30 | 30 s | h264 | 8000 kbps |
| `clip-015.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-016.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-017.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-018.mp4` | testsrc2 | 1920×1080 | 30 | 20 s | h264 | 8000 kbps |
| `clip-019.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-020.mp4` | testsrc2 | 1920×1080 | 30 | 10 s | h264 | 8000 kbps |
| `clip-021.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-022.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-023.mp4` | testsrc | 1920×1080 | 60 | 20 s | h264 | 12000 kbps |
| `clip-024.mp4` | testsrc2 | 1920×1080 | 30 | 30 s | h264 | 8000 kbps |
| `clip-025.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-026.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-027.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-028.mp4` | testsrc2 | 1920×1080 | 30 | 20 s | h264 | 8000 kbps |
| `clip-029.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-030.mp4` | testsrc2 | 1920×1080 | 30 | 10 s | h264 | 8000 kbps |
| `clip-031.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-032.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-033.mp4` | testsrc | 1920×1080 | 60 | 20 s | h264 | 12000 kbps |
| `clip-034.mp4` | testsrc2 | 1920×1080 | 30 | 30 s | h264 | 8000 kbps |
| `clip-035.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-036.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-037.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-038.mp4` | testsrc2 | 1920×1080 | 30 | 20 s | h264 | 8000 kbps |
| `clip-039.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-040.mp4` | testsrc2 | 1920×1080 | 30 | 10 s | h264 | 8000 kbps |
| `clip-041.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-042.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-043.mp4` | testsrc | 1920×1080 | 60 | 20 s | h264 | 12000 kbps |
| `clip-044.mp4` | testsrc2 | 1920×1080 | 30 | 30 s | h264 | 8000 kbps |
| `clip-045.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-046.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-047.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-048.mp4` | testsrc2 | 1920×1080 | 30 | 20 s | h264 | 8000 kbps |
| `clip-049.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-050.mp4` | testsrc2 | 1920×1080 | 30 | 10 s | h264 | 8000 kbps |
| `clip-051.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-052.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-053.mp4` | testsrc | 1920×1080 | 60 | 20 s | h264 | 12000 kbps |
| `clip-054.mp4` | testsrc2 | 1920×1080 | 30 | 30 s | h264 | 8000 kbps |
| `clip-055.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-056.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-057.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-058.mp4` | testsrc2 | 1920×1080 | 30 | 20 s | h264 | 8000 kbps |
| `clip-059.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-060.mp4` | testsrc2 | 1920×1080 | 30 | 10 s | h264 | 8000 kbps |
| `clip-061.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-062.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-063.mp4` | testsrc | 1920×1080 | 60 | 20 s | h264 | 12000 kbps |
| `clip-064.mp4` | testsrc2 | 1920×1080 | 30 | 30 s | h264 | 8000 kbps |
| `clip-065.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-066.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-067.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-068.mp4` | testsrc2 | 1920×1080 | 30 | 20 s | h264 | 8000 kbps |
| `clip-069.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-070.mp4` | testsrc2 | 1920×1080 | 30 | 10 s | h264 | 8000 kbps |
| `clip-071.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-072.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-073.mp4` | testsrc | 1920×1080 | 60 | 20 s | h264 | 12000 kbps |
| `clip-074.mp4` | testsrc2 | 1920×1080 | 30 | 30 s | h264 | 8000 kbps |
| `clip-075.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-076.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-077.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-078.mp4` | testsrc2 | 1920×1080 | 30 | 20 s | h264 | 8000 kbps |
| `clip-079.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-080.mp4` | testsrc2 | 1920×1080 | 30 | 10 s | h264 | 8000 kbps |
| `clip-081.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-082.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-083.mp4` | testsrc | 1920×1080 | 60 | 20 s | h264 | 12000 kbps |
| `clip-084.mp4` | testsrc2 | 1920×1080 | 30 | 30 s | h264 | 8000 kbps |
| `clip-085.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-086.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-087.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-088.mp4` | testsrc2 | 1920×1080 | 30 | 20 s | h264 | 8000 kbps |
| `clip-089.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-090.mp4` | testsrc2 | 1920×1080 | 30 | 10 s | h264 | 8000 kbps |
| `clip-091.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |
| `clip-092.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-093.mp4` | testsrc | 1920×1080 | 60 | 20 s | h264 | 12000 kbps |
| `clip-094.mp4` | testsrc2 | 1920×1080 | 30 | 30 s | h264 | 8000 kbps |
| `clip-095.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-096.mp4` | testsrc2 | 1920×1080 | 30 | 15 s | h264 | 8000 kbps |
| `clip-097.mp4` | testsrc | 1920×1080 | 60 | 10 s | h264 | 12000 kbps |
| `clip-098.mp4` | testsrc2 | 1920×1080 | 30 | 20 s | h264 | 8000 kbps |
| `clip-099.mp4` | testsrc | 1920×1080 | 60 | 12 s | h264 | 12000 kbps |


## Before you run

Charge the device to at least 80%, then unplug it. Stay on Wi-Fi with battery saver and Low Power Mode off. Turn auto-brightness off and leave the screen on (timeout as long as it goes). Set the highest refresh rate the device allows (Smooth Display on a Pixel; ProMotion on an iPhone or an iPad Pro) and write down the rate you actually got. Let the device sit idle, screen on, for 10 minutes before the first journey and again if it feels warm. Close other apps, turn on Do Not Disturb, and use portrait. Turn app lock off, and finish first-run setup once so a cold start opens the shell rather than onboarding.

Keep the device unlocked on the home screen while a script runs. Do not touch it.

### Pixel

1. Settings → About phone → tap **Build number** 7 times to turn on Developer options.
2. Settings → System → Developer options → turn on **USB debugging**.
3. Plug the phone in and accept **Allow USB debugging**. Tick "Always allow from this computer".
4. `adb devices -l` shows the Pixel as `device`, not `unauthorized`.

The script installs the `benchmarkRelease` build: R8 on, resources shrunk, `debuggable` false, `<profileable android:shell="true" />`, signed with the debug key. That is the release-shaped variant the baseline-profile plugin already creates. The debug app (`applicationIdSuffix` `.debug`, no R8) is not comparable.

### iPhone and iPad

1. In `iosApp/project.yml`, set `ORBIN_TEAM_ID` to your personal team, then `xcodegen --spec iosApp/project.yml`.
2. Open the project, select the Orbin target, and under Signing & Capabilities choose your team and automatic signing. Do the same for OrbinPerfTests if Xcode asks.
3. Connect the device, tap Trust, then Settings → Privacy & Security → Developer Mode → on, and restart.
4. The `Orbin` scheme tests in Debug. Device runs use the `OrbinPerf` scheme, whose test action is Release. `scripts/bench_ios.sh` passes `-scheme OrbinPerf -configuration Release`.
5. A free personal team's provisioning expires after 7 days. If the app will not launch, run the script again so it reinstalls.

## Run

Android, from the repo root, with one device attached:

```bash
scripts/bench_android.sh
```

That generates any missing clips, installs `benchmarkRelease`, pushes the fixture to `/data/local/tmp/orbin-device-perf`, runs `:benchmark:connectedBenchmarkReleaseAndroidTest` for `com.orbin.benchmark.DevicePerfBenchmark`, and prints the judged table. Raw Macrobenchmark JSON and traces stay under `benchmark/build/outputs/connected_android_test_additional_output/`. PSS checkpoints are pulled from `/sdcard/Download/orbin-device-perf/`.

iOS, on a Mac, once per device:

```bash
DEVICE_NAME="Your iPhone" scripts/bench_ios.sh
DEVICE_NAME="Your iPad" scripts/bench_ios.sh
```

`DEVICE_NAME` is the name from `xcrun devicectl list devices` (or `xcrun xctrace list devices`). The script generates clips, regenerates the Xcode project, runs `xcodebuild test` for `OrbinPerfTests` in Release, and prints the table. The xcresult is `/tmp/orbin-device-perf.xcresult`. Per-run JSON is `/tmp/orbin-device-perf-results/`.

Order on each device: cool down, then the script (cold start, immersive frames and video start, feed frames, immersive memory, long thread). If a result lands within 5% of its target, cool down for another 10 minutes and run that journey again. Send both.

The scripts exit non-zero when any metric fails or a result is missing. They do not retry a failed iteration.

## Results

| Metric | Pixel | iPhone | iPad |
| --- | --- | --- | --- |
| M1 cold start, median ms (target < 1,500) | | | |
| M2a immersive frames on time, % (target >= 99) | | | |
| M2b feed frames on time, % (target >= 99) | | | |
| M3 video start, P90 ms (target <= 300) | | | |
| M4 memory growth swipe 5 to 100, % and MB (target <= 10% and <= 20 MB) | | | |
| M5 long-thread peak memory, MB (target < 300) | | | |
| Refresh rate | | | |
| Reference device (yes / no) | | | |
| Device verdict | | | |

Send, for each device: the model, OS version, refresh rate, battery level at the start, the commit SHA, the build (`benchmarkRelease` or Release), the printed table, and the raw folder or xcresult.
