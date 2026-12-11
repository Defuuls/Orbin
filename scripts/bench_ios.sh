#!/usr/bin/env bash
# Run OrbinPerfTests in Release on the device named by DEVICE_NAME and print PASS/FAIL.
# Exits non-zero if any metric fails or a result is missing.
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ -z "${DEVICE_NAME:-}" ]]; then
  echo "Set DEVICE_NAME to the iPhone or iPad name shown by 'xcrun devicectl list devices'." >&2
  exit 1
fi
if ! command -v xcodebuild >/dev/null 2>&1 || ! command -v xcodegen >/dev/null 2>&1; then
  echo "xcodebuild and xcodegen must be on PATH" >&2
  exit 1
fi

scripts/gen_bench_clips.sh
xcodegen --spec iosApp/project.yml
# This process is the only one that exports the variable. The Orbin target's
# post-build script bundles feed.json and the clips only when it is set, when
# the OrbinPerf scheme or target is building, and never for a Release archive.
export ORBIN_BUNDLE_DEVICE_PERF=1
rm -rf /tmp/orbin-device-perf-results /tmp/orbin-device-perf.xcresult
mkdir -p /tmp/orbin-device-perf-results

set +e
xcodebuild test \
  -project iosApp/Orbin.xcodeproj \
  -scheme OrbinPerf \
  -configuration Release \
  -destination "platform=iOS,name=${DEVICE_NAME}" \
  -only-testing:OrbinPerfTests \
  -resultBundlePath /tmp/orbin-device-perf.xcresult
xcode_status=$?
set -e

cold_json=/tmp/orbin-device-perf-cold.json
if command -v xcrun >/dev/null 2>&1; then
  if xcrun xcresulttool get test-results tests --path /tmp/orbin-device-perf.xcresult > "$cold_json" 2>/dev/null; then
    :
  elif xcrun xcresulttool get --legacy --format json --path /tmp/orbin-device-perf.xcresult > "$cold_json" 2>/dev/null; then
    :
  else
    rm -f "$cold_json"
  fi
fi

refresh="$(python3 - <<'PY'
import json
from pathlib import Path
rate = 0.0
for path in Path("/tmp/orbin-device-perf-results").glob("*.json"):
    document = json.loads(path.read_text())
    for run in document.get("runs", []):
        rate = max(rate, float(run.get("refreshHz") or 0))
print(f"{rate:.0f}" if rate else "0")
PY
)"

refresh_args=()
# CH_OUT=path writes the verdict as a CH-17 recording too (qa/video-characterization/README.md).
# CH_SUBJECT is old (the shipped playback, the default) or new (the clean-room replacement).
ch_args=()
if [[ -n "${CH_OUT:-}" ]]; then
  ch_args=(--ch-out "$CH_OUT" --ch-subject "${CH_SUBJECT:-old}")
fi
if [[ "$refresh" != "0" ]]; then
  refresh_args=(--refresh-hz "$refresh")
fi
set +e
python3 scripts/bench_judge.py ios \
  --results /tmp/orbin-device-perf-results \
  --cold "${cold_json:-/tmp/missing-cold.json}" \
  --commit "$(git rev-parse HEAD)" \
  --build Release \
  --device "$DEVICE_NAME" \
  --os "iOS" \
  ${refresh_args[@]+"${refresh_args[@]}"} \
  ${ch_args[@]+"${ch_args[@]}"}
judge_status=$?
set -e
if [[ "$xcode_status" -ne 0 || "$judge_status" -ne 0 ]]; then
  exit 1
fi
