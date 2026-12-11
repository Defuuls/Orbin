#!/usr/bin/env bash
# Build the release-like benchmark variant, push the local clips, run the device journeys,
# and print PASS/FAIL. Exits non-zero if any metric fails or a result is missing.
set -euo pipefail
cd "$(dirname "$0")/.."

if ! command -v adb >/dev/null 2>&1; then
  echo "adb is not on PATH" >&2
  exit 1
fi

scripts/gen_bench_clips.sh
device_count="$(adb devices | awk 'NR > 1 && $2 == "device" { count++ } END { print count + 0 }')"
if [[ "$device_count" -lt 1 ]]; then
  echo "No authorized Android device. Connect the Pixel and accept USB debugging." >&2
  adb devices -l
  exit 1
fi

echo "Device model: $(adb shell getprop ro.product.model)"
echo "Android: $(adb shell getprop ro.build.version.release)"
refresh="$(adb shell dumpsys display | awk -F= '/refreshRate/ { print $2; exit }' | tr -d '[:space:]')"
echo "Refresh rate field: ${refresh:-unknown}"

./gradlew :app:installBenchmarkRelease :benchmark:assembleBenchmarkRelease \
  -Pkotlin.native.enableKlibsCrossCompilation=true \
  -Porbin.warningsAsErrors=true
adb shell mkdir -p /data/local/tmp/orbin-device-perf/clips
adb push fixtures/device-perf/feed.json /data/local/tmp/orbin-device-perf/feed.json
adb push fixtures/device-perf/clips/. /data/local/tmp/orbin-device-perf/clips/
adb shell settings put global animator_duration_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global window_animation_scale 1

set +e
./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.orbin.benchmark.DevicePerfBenchmark \
  -Pkotlin.native.enableKlibsCrossCompilation=true \
  -Porbin.warningsAsErrors=true
gradle_status=$?
set -e

sidecar="$(mktemp -d)"
adb pull /sdcard/Download/orbin-device-perf "$sidecar" || true
mkdir -p "$sidecar/orbin-device-perf"

refresh_args=()
# CH_OUT=path writes the verdict as a CH-17 recording too (qa/video-characterization/README.md).
# CH_SUBJECT is old (the shipped playback, the default) or new (the clean-room replacement).
ch_args=()
if [[ -n "${CH_OUT:-}" ]]; then
  ch_args=(--ch-out "$CH_OUT" --ch-subject "${CH_SUBJECT:-old}")
fi
if [[ -n "${refresh:-}" ]]; then
  refresh_args=(--refresh-hz "$refresh")
fi
set +e
python3 scripts/bench_judge.py android \
  --results benchmark/build/outputs/connected_android_test_additional_output \
  --sidecar "$sidecar/orbin-device-perf" \
  --commit "$(git rev-parse HEAD)" \
  --build benchmarkRelease \
  --device "$(adb shell getprop ro.product.model | tr -d '\r')" \
  --os "$(adb shell getprop ro.build.version.release | tr -d '\r')" \
  ${refresh_args[@]+"${refresh_args[@]}"} \
  ${ch_args[@]+"${ch_args[@]}"}
judge_status=$?
set -e
if [[ "$gradle_status" -ne 0 || "$judge_status" -ne 0 ]]; then
  exit 1
fi
