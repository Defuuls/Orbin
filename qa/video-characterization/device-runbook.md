# Device recordings (CH-04, 05, 11 to 14, 17, 18)

These recordings need a real device: the Pixel 10 Pro XL, an iPhone with ProMotion, and an iPad. Record
them on the shipped app first (`subject` `old`). They are recorded again on the replacement before the
old playback is deleted. Commit each file under `baseline/<device>/`, for example
`baseline/pixel-10-pro-xl/`. Use the format in [README.md](README.md), and write down what you saw, not
what the specification says should happen.

## CH-17: performance budgets (scripted)

The existing device benchmarks measure these, and `bench_judge.py` judges them. Set `CH_OUT` to save
the verdict as a recording:

```bash
CH_OUT=qa/video-characterization/baseline/pixel-10-pro-xl/ch-17-device-budgets-android-old.json \
  scripts/bench_android.sh
CH_OUT=qa/video-characterization/baseline/iphone/ch-17-device-budgets-ios-old.json \
  DEVICE_NAME="<iPhone name>" scripts/bench_ios.sh
CH_OUT=qa/video-characterization/baseline/ipad/ch-17-device-budgets-ios-old.json \
  DEVICE_NAME="<iPad name>" scripts/bench_ios.sh
```

M3 is swipe to first frame (P90, budget 300 ms) and M4 is memory growth over 100 swipes. M2 is frame
timing, and M5 is the 1,000-reply thread. The benchmarks play clips stored on the device, so the
recording's `network` says so. The specification's Wi-Fi swipe is measured again on the real
immersive screen in Phase 2 step 4.

## Manual recordings

Copy this skeleton for each one. Fill `inputs` with what you did and `outputs` with what you saw.

```json
{
  "id": "CH-12",
  "scenario": "muted video while music plays",
  "subject": "old",
  "commit": "<git rev-parse --short HEAD of the build>",
  "device": "<model>",
  "os": "<Android or iOS version>",
  "network": "<Wi-Fi, cellular, or offline>",
  "inputs": {},
  "outputs": {},
  "timingsMs": {},
  "notes": []
}
```

| ID | What to do | What to record in `outputs` |
| --- | --- | --- |
| CH-04 | Start a long video, kill the app mid-download (swipe it away or `adb shell am force-stop`), and launch again | The cache folder listing before and after the relaunch, and the cache size Settings shows |
| CH-05 | Fill the device until little space is free, then play an uncached video | What the viewer shows, whether incomplete files remain, and whether the app stays responsive |
| CH-11 | Background the app and return while a video plays, with and without picture-in-picture, and rotate during playback. Do this for the viewer and for an inline feed video. | Playing or paused, and the playhead, after each step |
| CH-12 | Play music in another app, then open a muted video, unmute it, and trigger an alarm and a call | Whether the music keeps playing, ducks or stops, and what the video does after each interruption |
| CH-13 | During unmuted playback, unplug wired headphones, then disconnect Bluetooth audio | Whether playback pauses, and whether sound moves to the loudspeaker |
| CH-14 | Turn the app lock on, leave the app while a video plays, then return and unlock | Which cached video files remain, and whether playback resumes |
| CH-18 | On iOS 17.4 or later and on an older iOS, open a WebM, including a long or large one | Which path played it (WebKit page or converted MP4), the output size if converted, and any error text |
