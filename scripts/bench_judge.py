#!/usr/bin/env python3
"""Apply the device-perf pass/fail rules to Android or iOS results.

The judged statistics are the ones QA confirmed: median cold start, pooled frame share,
P90 video start, median memory growth, and the highest long-thread peak.
"""

from __future__ import annotations

import argparse
import json
import math
import sys
from pathlib import Path

COLD_START_MS = 1500
FRAME_SHARE = 0.99
VIDEO_P90_MS = 300
MEMORY_GROWTH = 0.10
MEMORY_GROWTH_MB = 20
THREAD_MB = 300


class Verdict:
    def __init__(self) -> None:
        self.rows: list[tuple[str, str, str, str, str, str]] = []
        self.failed = False

    def add(self, metric: str, test: str, statistic: str, value: str, target: str, ok: bool) -> None:
        self.rows.append((metric, test, statistic, value, target, "PASS" if ok else "FAIL"))
        self.failed = self.failed or not ok

    def render(self, header: list[str]) -> str:
        lines = header + [""]
        lines.append(f"{'metric':<6} {'test':<22} {'statistic':<28} {'value':<22} {'target':<24} result")
        for metric, test, statistic, value, target, result in self.rows:
            lines.append(f"{metric:<6} {test:<22} {statistic:<28} {value:<22} {target:<24} {result}")
        lines.append("")
        lines.append("OVERALL " + ("FAIL" if self.failed else "PASS"))
        return "\n".join(lines)


def median(values: list[float]) -> float:
    ordered = sorted(values)
    count = len(ordered)
    if count == 0:
        raise ValueError("empty")
    mid = count // 2
    if count % 2:
        return float(ordered[mid])
    return (ordered[mid - 1] + ordered[mid]) / 2


def percentile(values: list[float], percent: float) -> float:
    ordered = sorted(values)
    if not ordered:
        raise ValueError("empty")
    if len(ordered) == 1:
        return float(ordered[0])
    rank = (percent / 100) * (len(ordered) - 1)
    low = math.floor(rank)
    high = math.ceil(rank)
    if low == high:
        return float(ordered[low])
    weight = rank - low
    return ordered[low] * (1 - weight) + ordered[high] * weight


def flatten(runs: object) -> list[float]:
    if not isinstance(runs, list) or not runs:
        return []
    if isinstance(runs[0], list):
        return [float(value) for row in runs for value in row]
    return [float(value) for value in runs]


def metric_runs(record: dict, group: str, name: str) -> list[float]:
    metric = record.get(group, {}).get(name, {})
    if not isinstance(metric, dict):
        return []
    return flatten(metric.get("runs", []))


def load_json(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def load_benchmarks(directory: Path) -> list[dict]:
    records: list[dict] = []
    for path in sorted(directory.rglob("*-benchmarkData.json")):
        document = load_json(path)
        records.extend(record for record in document.get("benchmarks", []) if isinstance(record, dict))
    return records


def find_record(records: list[dict], name: str) -> dict | None:
    for record in records:
        if record.get("name") == name:
            return record
    return None


def frame_share(samples: list[float]) -> tuple[int, int]:
    on_time = sum(1 for sample in samples if sample <= 0)
    return on_time, len(samples)


def judge_frames(verdict: Verdict, metric: str, test: str, on_time: int, total: int) -> None:
    if total <= 0:
        verdict.add(metric, test, "pooled on time", "no frames", ">= 99%", False)
        return
    share = on_time / total
    verdict.add(
        metric,
        test,
        "pooled on time",
        f"{share * 100:.2f}% ({on_time}/{total})",
        ">= 99%",
        share >= FRAME_SHARE,
    )


def judge_cold(verdict: Verdict, test: str, samples: list[float]) -> None:
    if len(samples) < 10:
        verdict.add("M1", test, "median of 10", f"{len(samples)} samples", "< 1500 ms", False)
        return
    value = median(samples)
    verdict.add("M1", test, f"median of {len(samples)}", f"{value:.1f} ms", "< 1500 ms", value < COLD_START_MS)


def judge_video(verdict: Verdict, test: str, prepared: list[float], unprepared: int) -> None:
    if not prepared:
        verdict.add("M3", test, "P90 prepared", f"0 prepared, {unprepared} unprepared", "<= 300 ms", False)
        return
    value = percentile(prepared, 90)
    verdict.add(
        "M3",
        test,
        f"P90 of {len(prepared)}",
        f"{value:.1f} ms ({unprepared} unprepared)",
        "<= 300 ms",
        value <= VIDEO_P90_MS,
    )


def judge_growth(verdict: Verdict, test: str, deltas: list[tuple[float, float]]) -> None:
    """deltas are (growth fraction, growth megabytes) per run."""
    if len(deltas) < 3:
        verdict.add("M4", test, "median of 3", f"{len(deltas)} runs", "<= 10% and <= 20 MB", False)
        return
    growth = median([item[0] for item in deltas])
    megabytes = median([item[1] for item in deltas])
    verdict.add(
        "M4",
        test,
        f"median of {len(deltas)}",
        f"{growth * 100:.1f}% and {megabytes:.1f} MB",
        "<= 10% and <= 20 MB",
        growth <= MEMORY_GROWTH and megabytes <= MEMORY_GROWTH_MB,
    )


def judge_peak(verdict: Verdict, test: str, peaks_mb: list[float]) -> None:
    if len(peaks_mb) < 3:
        verdict.add("M5", test, "max peak of 3", f"{len(peaks_mb)} runs", "< 300 MB", False)
        return
    peak = max(peaks_mb)
    verdict.add("M5", test, f"max of {len(peaks_mb)}", f"{peak:.1f} MB", "< 300 MB", peak < THREAD_MB)


def judge_android(benchmark_dir: Path, sidecar_dir: Path) -> Verdict:
    verdict = Verdict()
    records = load_benchmarks(benchmark_dir)
    cold = find_record(records, "coldStart")
    judge_cold(verdict, "coldStart", metric_runs(cold or {}, "metrics", "timeToInitialDisplayMs"))
    immersive = find_record(records, "immersiveFrames") or {}
    on_time, total = frame_share(metric_runs(immersive, "sampledMetrics", "frameOverrunMs"))
    judge_frames(verdict, "M2a", "immersiveFrames", on_time, total)
    feed = find_record(records, "feedFrames") or {}
    on_time, total = frame_share(metric_runs(feed, "sampledMetrics", "frameOverrunMs"))
    judge_frames(verdict, "M2b", "feedFrames", on_time, total)
    prepared = metric_runs(immersive, "sampledMetrics", "videoFirstFrameMs")
    unprepared = len(metric_runs(immersive, "sampledMetrics", "videoFirstFrameUnpreparedMs"))
    judge_video(verdict, "immersiveFrames", prepared, unprepared)
    judge_growth(verdict, "immersiveMemory", android_growth(sidecar_dir / "m4.json"))
    judge_peak(verdict, "longThread", android_peaks(sidecar_dir / "m5.json"))
    return verdict


def android_growth(path: Path) -> list[tuple[float, float]]:
    if not path.is_file():
        return []
    deltas = []
    for run in load_json(path).get("runs", []):
        start = float(run["swipe5PssKb"])
        end = float(run["swipe100PssKb"])
        if start <= 0:
            continue
        deltas.append(((end - start) / start, (end - start) / 1024))
    return deltas


def android_peaks(path: Path) -> list[float]:
    if not path.is_file():
        return []
    return [float(run["peakPssKb"]) / 1024 for run in load_json(path).get("runs", [])]


def judge_ios(result_dir: Path, cold_samples: list[float]) -> Verdict:
    verdict = Verdict()
    judge_cold(verdict, "testColdStart", cold_samples)
    immersive = ios_runs(result_dir / "m2a.json")
    on_time = sum(int(run.get("onTime", 0)) for run in immersive)
    late = sum(int(run.get("late", 0)) for run in immersive)
    judge_frames(verdict, "M2a", "testImmersiveFrames", on_time, on_time + late)
    feed = ios_runs(result_dir / "m2b.json")
    on_time = sum(int(run.get("onTime", 0)) for run in feed)
    late = sum(int(run.get("late", 0)) for run in feed)
    judge_frames(verdict, "M2b", "testFeedFrames", on_time, on_time + late)
    prepared = [
        float(sample["ms"])
        for run in immersive
        for sample in run.get("samples", [])
        if sample.get("prepared") is True
    ]
    unprepared = sum(
        1 for run in immersive for sample in run.get("samples", []) if sample.get("prepared") is False
    )
    judge_video(verdict, "testImmersiveFrames", prepared, unprepared)
    judge_growth(verdict, "testImmersiveMemory", ios_growth(result_dir / "m4.json"))
    judge_peak(verdict, "testLongThread", ios_peaks(result_dir / "m5.json"))
    return verdict


def ios_runs(path: Path) -> list[dict]:
    if not path.is_file():
        return []
    runs = load_json(path).get("runs", [])
    return [run for run in runs if isinstance(run, dict) and "error" not in run]


def ios_growth(path: Path) -> list[tuple[float, float]]:
    deltas = []
    for run in ios_runs(path):
        start = float(run.get("swipe5Bytes", 0))
        end = float(run.get("swipe100Bytes", 0))
        if start <= 0:
            continue
        deltas.append(((end - start) / start, (end - start) / (1024 * 1024)))
    return deltas


def ios_peaks(path: Path) -> list[float]:
    return [float(run.get("peakBytes", 0)) / (1024 * 1024) for run in ios_runs(path)]


def launch_samples(document: object) -> list[float]:
    """Pull XCTApplicationLaunchMetric samples out of an xcresulttool JSON document, in milliseconds."""
    found: list[float] = []

    def walk(node: object, armed: bool) -> None:
        if isinstance(node, dict):
            label = " ".join(
                str(node.get(key, ""))
                for key in ("identifier", "name", "displayName", "title")
            )
            next_armed = armed or "AppLaunch" in label or "testColdStart" in label
            measurements = node.get("measurements")
            if next_armed and isinstance(measurements, list):
                for item in measurements:
                    if isinstance(item, dict) and "value" in item:
                        found.append(float(item["value"]) * (1000 if float(item["value"]) < 30 else 1))
                    elif isinstance(item, (int, float)) and not isinstance(item, bool):
                        found.append(float(item) * (1000 if float(item) < 30 else 1))
            for value in node.values():
                walk(value, next_armed)
        elif isinstance(node, list):
            for item in node:
                walk(item, armed)

    walk(document, False)
    return found


def header_lines(args: argparse.Namespace) -> list[str]:
    refresh = args.refresh_hz
    reference = "yes" if refresh is None or refresh >= 90 else "no (reported, not a reference device)"
    lines = [
        "Orbin device benchmarks",
        f"commit: {args.commit}",
        f"build: {args.build}",
        f"device: {args.device}",
        f"os: {args.os}",
        f"refresh Hz: {refresh if refresh is not None else 'unknown'}",
        f"reference device: {reference}",
    ]
    return lines


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Judge device-perf results")
    parser.add_argument("platform", choices=("android", "ios"))
    parser.add_argument("--results", type=Path, required=True)
    parser.add_argument("--sidecar", type=Path)
    parser.add_argument("--cold", type=Path, help="xcresulttool JSON or a {\"samplesMs\": []} file")
    parser.add_argument("--commit", default="unknown")
    parser.add_argument("--build", default="unknown")
    parser.add_argument("--device", default="unknown")
    parser.add_argument("--os", default="unknown")
    parser.add_argument("--refresh-hz", type=float)
    args = parser.parse_args(argv)

    if args.platform == "android":
        verdict = judge_android(args.results, args.sidecar or args.results)
    else:
        cold: list[float] = []
        if args.cold and args.cold.is_file():
            document = load_json(args.cold)
            cold = document.get("samplesMs", []) or launch_samples(document)
        verdict = judge_ios(args.results, [float(value) for value in cold])
    print(verdict.render(header_lines(args)))
    return 1 if verdict.failed else 0


if __name__ == "__main__":
    sys.exit(main())
