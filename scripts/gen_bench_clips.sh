#!/usr/bin/env bash
# Generate the gitignored 1080p device-perf clips from fixtures/device-perf/feed.json.
set -euo pipefail
cd "$(dirname "$0")/.."
exec python3 scripts/bench_clips.py "$@"
