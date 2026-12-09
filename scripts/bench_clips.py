#!/usr/bin/env python3
"""Generate and check the device-perf video fixture.

Clips are not committed. ``scripts/gen_bench_clips.sh`` writes them under
``fixtures/device-perf/clips/`` (gitignored) from the committed manifest. libx264
is not bit-stable across ffmpeg builds, so the committed manifest records specs
and this tool checks those with ffprobe. SHA-256 sums are written next to the
clips for the machine that generated them; a mismatch does not fail the run when
the specs match.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MANIFEST_PATH = ROOT / "fixtures" / "device-perf" / "feed.json"
CLIPS_DIR = ROOT / "fixtures" / "device-perf" / "clips"
SUMS_NAME = "SHA256SUMS"

# Fixed seed for the noise filter. The pattern itself (testsrc / testsrc2) is deterministic.
NOISE_SEED = 48271
WIDTH = 1920
HEIGHT = 1080
DURATION_CYCLE = (10, 12, 15, 20, 30, 10, 15, 10, 20, 12)
THREAD_REPLIES = 1000
ITEM_COUNT = 100


def catalog() -> dict:
    """The fixed 100-item fixture. Even items are 30 fps, odd items are 60 fps."""
    items = []
    for index in range(ITEM_COUNT):
        fps = 30 if index % 2 == 0 else 60
        items.append(
            {
                "index": index,
                "id": f"device-perf-{index:03d}",
                "title": f"Device perf item {index + 1}",
                "file": f"clip-{index:03d}.mp4",
                "width": WIDTH,
                "height": HEIGHT,
                "fps": fps,
                "durationSeconds": DURATION_CYCLE[index % len(DURATION_CYCLE)],
                "codec": "h264",
                "bitrateKbps": 8000 if fps == 30 else 12000,
                "source": "testsrc2" if index % 2 == 0 else "testsrc",
                "noiseSeed": NOISE_SEED + index,
            }
        )
    return {
        "version": 1,
        "sha256Reproducible": False,
        "sha256Note": (
            "libx264 is not bit-stable across ffmpeg builds. "
            "gen_bench_clips.sh records SHA-256 beside the clips and verifies specs with ffprobe."
        ),
        "noiseSeed": NOISE_SEED,
        "threadReplies": THREAD_REPLIES,
        "threadVideo": "clip-000.mp4",
        "items": items,
    }


def load_manifest(path: Path = MANIFEST_PATH) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def write_manifest(path: Path = MANIFEST_PATH) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(catalog(), indent=2) + "\n", encoding="utf-8")


def validate_manifest(document: dict) -> list[str]:
    """Return human-readable problems. An empty list means the fixture matches the gate."""
    problems: list[str] = []
    items = document.get("items")
    if not isinstance(items, list) or len(items) != ITEM_COUNT:
        problems.append(f"expected {ITEM_COUNT} items, found {len(items) if isinstance(items, list) else 'none'}")
        return problems
    if document.get("threadReplies") != THREAD_REPLIES:
        problems.append(f"threadReplies must be {THREAD_REPLIES}")
    fps_seen: set[int] = set()
    files: set[str] = set()
    for item in items:
        label = item.get("file", item.get("id", "?"))
        if item.get("width", 0) < WIDTH or item.get("height", 0) < HEIGHT:
            problems.append(f"{label} is below 1080p")
        if item.get("durationSeconds", 0) < 10:
            problems.append(f"{label} is shorter than 10s")
        if item.get("codec") != "h264":
            problems.append(f"{label} is not h264")
        fps = item.get("fps")
        if fps not in (30, 60):
            problems.append(f"{label} fps must be 30 or 60, found {fps}")
        else:
            fps_seen.add(fps)
        filename = item.get("file")
        if not filename or filename in files:
            problems.append(f"duplicate or missing clip file at index {item.get('index')}")
        files.add(filename)
    if fps_seen != {30, 60}:
        problems.append(f"fixture must mix 30 and 60 fps, found {sorted(fps_seen)}")
    if document.get("threadVideo") not in files:
        problems.append("threadVideo is not one of the fixture clips")
    return problems


def ffmpeg_source(item: dict) -> str:
    size = f"{item['width']}x{item['height']}"
    rate = item["fps"]
    duration = item["durationSeconds"]
    if item["source"] == "testsrc2":
        return f"testsrc2=size={size}:rate={rate}:duration={duration}"
    return f"testsrc=size={size}:rate={rate}:duration={duration}"


def generate_clip(item: dict, destination: Path, ffmpeg: str = "ffmpeg") -> None:
    destination.parent.mkdir(parents=True, exist_ok=True)
    bitrate = f"{item['bitrateKbps']}k"
    keyint = int(item["fps"]) * 2
    source = ffmpeg_source(item)
    noise = f"all_seed={item['noiseSeed']}:all_strength=4:all_flags=t+u"
    filter_graph = f"noise={noise}"
    command = [
        ffmpeg,
        "-y",
        "-hide_banner",
        "-loglevel",
        "error",
        "-f",
        "lavfi",
        "-i",
        source,
        "-vf",
        filter_graph,
        "-c:v",
        "libx264",
        "-preset",
        "ultrafast",
        "-pix_fmt",
        "yuv420p",
        "-profile:v",
        "high",
        "-b:v",
        bitrate,
        "-minrate",
        bitrate,
        "-maxrate",
        bitrate,
        "-bufsize",
        bitrate,
        "-x264-params",
        f"nal-hrd=cbr:force-cfr=1:keyint={keyint}:min-keyint={keyint}:scenecut=0",
        "-an",
        "-movflags",
        "+faststart",
        str(destination),
    ]
    subprocess.run(command, check=True)


def probe(path: Path, ffprobe: str = "ffprobe") -> dict:
    command = [
        ffprobe,
        "-v",
        "error",
        "-select_streams",
        "v:0",
        "-show_entries",
        "stream=codec_name,width,height,avg_frame_rate,duration,bit_rate",
        "-show_entries",
        "format=duration,bit_rate",
        "-of",
        "json",
        str(path),
    ]
    result = subprocess.run(command, check=True, capture_output=True, text=True)
    parsed = json.loads(result.stdout)
    stream = parsed["streams"][0]
    fmt = parsed.get("format", {})
    rate = stream.get("avg_frame_rate", "0/1")
    num, _, den = rate.partition("/")
    fps = float(num) / float(den or 1)
    duration = float(stream.get("duration") or fmt.get("duration") or 0)
    bitrate = int(stream.get("bit_rate") or fmt.get("bit_rate") or 0)
    return {
        "codec": stream.get("codec_name"),
        "width": int(stream["width"]),
        "height": int(stream["height"]),
        "fps": fps,
        "duration": duration,
        "bitrateKbps": bitrate / 1000.0,
    }


def spec_problems(item: dict, actual: dict) -> list[str]:
    problems = []
    label = item["file"]
    if actual["codec"] != "h264":
        problems.append(f"{label}: codec {actual['codec']} != h264")
    if actual["width"] != item["width"] or actual["height"] != item["height"]:
        problems.append(f"{label}: {actual['width']}x{actual['height']} != {item['width']}x{item['height']}")
    if abs(actual["fps"] - item["fps"]) > 0.1:
        problems.append(f"{label}: fps {actual['fps']} != {item['fps']}")
    if actual["duration"] + 0.05 < item["durationSeconds"]:
        problems.append(f"{label}: duration {actual['duration']:.3f}s < {item['durationSeconds']}s")
    if abs(actual["duration"] - item["durationSeconds"]) > 0.25:
        problems.append(f"{label}: duration {actual['duration']:.3f}s differs from {item['durationSeconds']}s")
    expected = item["bitrateKbps"]
    if actual["bitrateKbps"] <= 0 or abs(actual["bitrateKbps"] - expected) / expected > 0.25:
        problems.append(f"{label}: bitrate {actual['bitrateKbps']:.0f} kbps differs from {expected} kbps")
    return problems


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def write_sums(directory: Path, items: list[dict]) -> Path:
    lines = []
    for item in items:
        path = directory / item["file"]
        lines.append(f"{sha256(path)}  {item['file']}")
    sums = directory / SUMS_NAME
    sums.write_text("\n".join(lines) + "\n", encoding="utf-8")
    return sums


def read_sums(path: Path) -> dict[str, str]:
    found = {}
    if not path.exists():
        return found
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line:
            continue
        digest, name = line.split(maxsplit=1)
        found[name.strip()] = digest
    return found


def ensure_clips(
    manifest: dict,
    directory: Path = CLIPS_DIR,
    *,
    ffmpeg: str = "ffmpeg",
    ffprobe: str = "ffprobe",
    only: int | None = None,
) -> list[str]:
    """Generate missing clips and return spec problems. SHA-256 is recorded, not required."""
    if shutil.which(ffmpeg) is None or shutil.which(ffprobe) is None:
        raise SystemExit("ffmpeg and ffprobe must be on PATH to generate device-perf clips")
    directory.mkdir(parents=True, exist_ok=True)
    items = manifest["items"] if only is None else [manifest["items"][only]]
    previous = read_sums(directory / SUMS_NAME)
    problems: list[str] = []
    sha_mismatch = False
    for item in items:
        path = directory / item["file"]
        if path.exists() and previous.get(item["file"]) == sha256(path):
            continue
        if path.exists() and item["file"] in previous:
            sha_mismatch = True
        if not path.exists() or item["file"] not in previous or previous.get(item["file"]) != sha256(path):
            # Regenerate when the file is missing or its hash drifted from this machine's sums.
            if path.exists() and previous.get(item["file"]) not in (None, sha256(path)):
                path.unlink()
            if not path.exists():
                generate_clip(item, path, ffmpeg=ffmpeg)
        actual = probe(path, ffprobe=ffprobe)
        problems.extend(spec_problems(item, actual))
    if only is None:
        write_sums(directory, manifest["items"])
    if sha_mismatch:
        print(
            "note: SHA-256 changed across encodes; libx264 is not bit-reproducible. Verified specs with ffprobe.",
            file=sys.stderr,
        )
    return problems


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Generate or check device-perf clips")
    parser.add_argument("--write-manifest", action="store_true", help="rewrite fixtures/device-perf/feed.json")
    parser.add_argument("--check-manifest", action="store_true", help="check the committed manifest only")
    parser.add_argument("--only", type=int, default=None, help="generate a single clip index")
    parser.add_argument("--clips", type=Path, default=CLIPS_DIR)
    args = parser.parse_args(argv)

    if args.write_manifest:
        write_manifest()
        print(f"wrote {MANIFEST_PATH}")
        return 0

    document = load_manifest()
    problems = validate_manifest(document)
    if problems:
        print("\n".join(problems), file=sys.stderr)
        return 1
    if args.check_manifest:
        print(f"manifest ok: {ITEM_COUNT} clips, {THREAD_REPLIES} replies")
        return 0

    problems = ensure_clips(document, args.clips, only=args.only)
    if problems:
        print("\n".join(problems), file=sys.stderr)
        return 1
    print(f"clips ok in {args.clips}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
