#!/usr/bin/env python3
"""Apply the device-perf pass/fail rules to Android or iOS results.

The judged statistics are the ones QA confirmed: median cold start, pooled frame share,
P90 video start, median memory growth, and the highest long-thread peak.
"""

from __future__ import annotations

import argparse
import json
import math
import re
import sys
from pathlib import Path

COLD_START_MS = 1500
FRAME_SHARE = 0.99
FRAME_RUNS = 5
MIN_FRAMES_PER_RUN = 100
VIDEO_P90_MS = 300
VIDEO_CLIPS = 500
VIDEO_PREPARED_SHARE = 0.95
MEMORY_GROWTH = 0.10
MEMORY_GROWTH_MB = 20
MEMORY_RUNS = 3
THREAD_MB = 300
COLD_TEST = "testColdStart"
EXISTING_ROOT_COLD_TEST = "testColdStartExistingRoot"
TEST_NAME = re.compile(r"\btest[A-Z][A-Za-z0-9_]*")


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


def finite(values: list[float]) -> bool:
    return all(math.isfinite(value) for value in values)


def frame_share(samples: list[float]) -> tuple[int, int]:
    on_time = sum(1 for sample in samples if sample <= 0)
    return on_time, len(samples)


def judge_frames(
    verdict: Verdict,
    metric: str,
    test: str,
    runs: list[tuple[int, int]],
    samples: list[float] | None = None,
) -> None:
    """[runs] is (on time, total) for each measured iteration. One frame is not a run."""
    if samples is not None and not finite(samples):
        verdict.add(metric, test, "pooled on time", "non-finite sample", ">= 99%", False)
        return
    short = [total for _, total in runs if total < MIN_FRAMES_PER_RUN]
    if len(runs) != FRAME_RUNS or short:
        verdict.add(
            metric,
            test,
            "pooled on time",
            f"{len(runs)} runs",
            f"{FRAME_RUNS} runs, >= {MIN_FRAMES_PER_RUN} frames each",
            False,
        )
        return
    on_time = sum(count for count, _ in runs)
    total = sum(count for _, count in runs)
    share = on_time / total
    verdict.add(
        metric,
        test,
        "pooled on time",
        f"{share * 100:.2f}% ({on_time}/{total})",
        ">= 99%",
        share >= FRAME_SHARE,
    )


def judge_cold(verdict: Verdict, test: str, samples: list[float], metric: str = "M1") -> None:
    if len(samples) < 10 or not finite(samples):
        detail = "non-finite sample" if samples and not finite(samples) else f"{len(samples)} samples"
        verdict.add(metric, test, "median of 10", detail, "< 1500 ms", False)
        return
    value = median(samples)
    verdict.add(metric, test, f"median of {len(samples)}", f"{value:.1f} ms", "< 1500 ms", value < COLD_START_MS)


def judge_video(verdict: Verdict, test: str, prepared: list[float], unprepared: int) -> None:
    """Fail when any clip is unprepared, or when fewer than 95% of the 500 clips are prepared."""
    if not finite(prepared):
        verdict.add("M3", test, "P90 prepared", "non-finite sample", "<= 300 ms and >= 95% prepared", False)
        return
    share = len(prepared) / VIDEO_CLIPS
    if not prepared or unprepared or share < VIDEO_PREPARED_SHARE:
        verdict.add(
            "M3",
            test,
            "P90 prepared",
            f"{len(prepared)} prepared, {unprepared} unprepared",
            "<= 300 ms, 0 unprepared, >= 95% of 500",
            False,
        )
        return
    value = percentile(prepared, 90)
    verdict.add(
        "M3",
        test,
        f"P90 of {len(prepared)}",
        f"{value:.1f} ms ({unprepared} unprepared)",
        "<= 300 ms, 0 unprepared, >= 95% of 500",
        value <= VIDEO_P90_MS,
    )


def judge_growth(verdict: Verdict, test: str, deltas: list[tuple[float, float]]) -> None:
    """deltas are (growth fraction, growth megabytes) per run."""
    numbers = [part for item in deltas for part in item]
    if len(deltas) != MEMORY_RUNS or not finite(numbers):
        detail = "non-finite sample" if deltas and not finite(numbers) else f"{len(deltas)} runs"
        verdict.add("M4", test, "median of 3", detail, "<= 10% and <= 20 MB", False)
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
    if len(peaks_mb) != MEMORY_RUNS or not finite(peaks_mb):
        detail = "non-finite sample" if peaks_mb and not finite(peaks_mb) else f"{len(peaks_mb)} runs"
        verdict.add("M5", test, "max peak of 3", detail, "< 300 MB", False)
        return
    # max() of finite numbers does not depend on sample order. Non-finite values are rejected above.
    peak = max(peaks_mb)
    verdict.add("M5", test, f"max of {len(peaks_mb)}", f"{peak:.1f} MB", "< 300 MB", peak < THREAD_MB)


def judge_android(benchmark_dir: Path, sidecar_dir: Path) -> Verdict:
    verdict = Verdict()
    records = load_benchmarks(benchmark_dir)
    cold = find_record(records, "coldStart")
    judge_cold(verdict, "coldStart", metric_runs(cold or {}, "metrics", "timeToInitialDisplayMs"))
    immersive = find_record(records, "immersiveFrames") or {}
    judge_frame_metric(verdict, "M2a", "immersiveFrames", nested_samples(immersive, "sampledMetrics", "frameOverrunMs"))
    feed = find_record(records, "feedFrames") or {}
    judge_frame_metric(verdict, "M2b", "feedFrames", nested_samples(feed, "sampledMetrics", "frameOverrunMs"))
    prepared_runs = nested_samples(immersive, "sampledMetrics", "videoFirstFrameMs")
    unprepared_runs = nested_samples(immersive, "sampledMetrics", "videoFirstFrameUnpreparedMs")
    judge_video(
        verdict,
        "immersiveFrames",
        [sample for run in prepared_runs for sample in run],
        sum(len(run) for run in unprepared_runs),
    )
    judge_growth(verdict, "immersiveMemory", android_growth(sidecar_dir / "m4.json"))
    peaks, note = android_peaks(sidecar_dir / "m5.json")
    if note:
        verdict.add("M5", "longThread", "max peak of 3", note, "< 300 MB", False)
    else:
        judge_peak(verdict, "longThread", peaks)
    return verdict


def judge_frame_metric(verdict: Verdict, metric: str, test: str, runs: list[list[float]]) -> None:
    samples = [sample for run in runs for sample in run]
    totals = [frame_share(run) for run in runs]
    judge_frames(verdict, metric, test, totals, samples)


def nested_samples(record: dict, group: str, name: str) -> list[list[float]]:
    metric = record.get(group, {}).get(name, {})
    if not isinstance(metric, dict):
        return []
    runs = metric.get("runs", [])
    if not isinstance(runs, list) or not runs:
        return []
    if isinstance(runs[0], list):
        return [[float(value) for value in row] for row in runs]
    return [[float(value) for value in runs]]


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


def android_peaks(path: Path) -> tuple[list[float], str | None]:
    if not path.is_file():
        return [], "missing"
    runs = [run for run in load_json(path).get("runs", []) if isinstance(run, dict)]
    note = run_note(runs, MEMORY_RUNS, require_end=True)
    if note:
        return [], note
    return [float(run["peakPssKb"]) / 1024 for run in runs], None


def run_note(runs: list[dict], expected: int, require_end: bool = False) -> str | None:
    if len(runs) != expected:
        return f"{len(runs)} runs"
    errors = sum(1 for run in runs if "error" in run)
    if errors:
        return f"{errors} errors"
    if require_end and any(run.get("reachedEnd") is not True for run in runs):
        return "did not reach the end"
    return None


def judge_root_against_existing(verdict: Verdict, root: list[float], existing: list[float]) -> None:
    """M1r: the shipped Compose root (testColdStart) launches no slower than the existing root.

    The root's own budget is M1, judged on the same samples; this row only compares the medians.
    """
    if len(root) < 10 or len(existing) < 10 or not finite(root) or not finite(existing):
        verdict.add("M1r", COLD_TEST, f"median vs {EXISTING_ROOT_COLD_TEST}", "missing samples", "<= existing", False)
        return
    shipped, old = median(root), median(existing)
    verdict.add(
        "M1r",
        COLD_TEST,
        f"median vs {EXISTING_ROOT_COLD_TEST}",
        f"{shipped:.1f} vs {old:.1f} ms",
        "<= existing",
        shipped <= old,
    )


def judge_ios(
    result_dir: Path,
    cold_samples: list[float],
    existing_root_cold_samples: list[float] | None = None,
) -> Verdict:
    """[existing_root_cold_samples] is None for results from before the existing-root test existed."""
    verdict = Verdict()
    judge_cold(verdict, COLD_TEST, cold_samples)
    if existing_root_cold_samples is not None:
        judge_root_against_existing(verdict, cold_samples, existing_root_cold_samples)
    immersive = ios_runs(result_dir / "m2a.json")
    judge_ios_frames(verdict, "M2a", "testImmersiveFrames", immersive)
    feed = ios_runs(result_dir / "m2b.json")
    judge_ios_frames(verdict, "M2b", "testFeedFrames", feed)
    note = run_note(immersive, FRAME_RUNS)
    if note:
        verdict.add("M3", "testImmersiveFrames", "P90 prepared", note, "<= 300 ms, 0 unprepared, >= 95% of 500", False)
    else:
        prepared = [
            float(sample["ms"])
            for run in immersive
            for sample in run.get("samples", [])
            if isinstance(sample, dict) and sample.get("prepared") is True
        ]
        unprepared = sum(
            1
            for run in immersive
            for sample in run.get("samples", [])
            if isinstance(sample, dict) and sample.get("prepared") is False
        )
        judge_video(verdict, "testImmersiveFrames", prepared, unprepared)
    growth, growth_note = ios_growth(result_dir / "m4.json")
    if growth_note:
        verdict.add("M4", "testImmersiveMemory", "median of 3", growth_note, "<= 10% and <= 20 MB", False)
    else:
        judge_growth(verdict, "testImmersiveMemory", growth)
    peaks, peak_note = ios_peaks(result_dir / "m5.json")
    if peak_note:
        verdict.add("M5", "testLongThread", "max peak of 3", peak_note, "< 300 MB", False)
    else:
        judge_peak(verdict, "testLongThread", peaks)
    return verdict


def judge_ios_frames(verdict: Verdict, metric: str, test: str, runs: list[dict]) -> None:
    note = run_note(runs, FRAME_RUNS)
    if note:
        verdict.add(metric, test, "pooled on time", note, f"{FRAME_RUNS} runs, >= {MIN_FRAMES_PER_RUN} frames each", False)
        return
    totals = [(int(run.get("onTime", 0)), int(run.get("onTime", 0)) + int(run.get("late", 0))) for run in runs]
    judge_frames(verdict, metric, test, totals)


def ios_runs(path: Path) -> list[dict]:
    if not path.is_file():
        return []
    runs = load_json(path).get("runs", [])
    return [run for run in runs if isinstance(run, dict)]


def ios_growth(path: Path) -> tuple[list[tuple[float, float]], str | None]:
    runs = ios_runs(path)
    note = run_note(runs, MEMORY_RUNS)
    if note:
        return [], note
    deltas = []
    for run in runs:
        start = float(run.get("swipe5Bytes", 0))
        end = float(run.get("swipe100Bytes", 0))
        if start <= 0:
            continue
        deltas.append(((end - start) / start, (end - start) / (1024 * 1024)))
    return deltas, None


def ios_peaks(path: Path) -> tuple[list[float], str | None]:
    runs = ios_runs(path)
    note = run_note(runs, MEMORY_RUNS, require_end=True)
    if note:
        return [], note
    return [float(run.get("peakBytes", 0)) / (1024 * 1024) for run in runs], None


def launch_samples(document: object, test: str = COLD_TEST) -> list[float]:
    """Pull one test's XCTApplicationLaunchMetric samples out of an xcresulttool JSON document, in ms.

    A node naming a test sets which test the nodes under it belong to, matched by the whole name, so
    testColdStart never collects testColdStartExistingRoot's launches. A launch metric under no test
    name at all counts for testColdStart, as older result documents only had that one.
    """
    found: list[float] = []

    def walk(node: object, current: str | None) -> None:
        if isinstance(node, dict):
            label = " ".join(
                str(node.get(key, ""))
                for key in ("identifier", "name", "displayName", "title")
            )
            named = TEST_NAME.search(label)
            if named:
                current = named.group(0)
            armed = current == test or (current is None and test == COLD_TEST and "AppLaunch" in label)
            measurements = node.get("measurements")
            if armed and isinstance(measurements, list):
                for item in measurements:
                    if isinstance(item, dict) and "value" in item:
                        found.append(float(item["value"]) * (1000 if float(item["value"]) < 30 else 1))
                    elif isinstance(item, (int, float)) and not isinstance(item, bool):
                        found.append(float(item) * (1000 if float(item) < 30 else 1))
            for value in node.values():
                walk(value, current)
        elif isinstance(node, list):
            for item in node:
                walk(item, current)

    walk(document, None)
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


def ch17_record(verdict: Verdict, args: argparse.Namespace) -> dict:
    """The verdict as a CH-17 recording, in the shape qa/video-characterization/README.md describes."""
    rows = [
        {"metric": metric, "test": test, "statistic": statistic, "value": value, "target": target, "result": result}
        for metric, test, statistic, value, target, result in verdict.rows
    ]
    return {
        "id": "CH-17",
        "scenario": f"device budgets, {args.platform}",
        "subject": args.ch_subject,
        "commit": args.commit,
        "device": args.device,
        "os": args.os,
        "network": args.ch_network,
        "inputs": {"build": args.build, "refreshHz": args.refresh_hz},
        "outputs": {"rows": rows, "overall": "FAIL" if verdict.failed else "PASS"},
        "timingsMs": {},
        "notes": [
            "Rows are bench_judge.py's verdict, unchanged. M3 is swipe to first frame, "
            "M4 memory growth over 100 swipes, M2 frame timing, M5 the long-thread peak."
        ],
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Judge device-perf results")
    parser.add_argument("platform", choices=("android", "ios"))
    parser.add_argument("--results", type=Path, required=True)
    parser.add_argument("--sidecar", type=Path)
    parser.add_argument(
        "--cold",
        type=Path,
        help='xcresulttool JSON, or {"samplesMs": [], "composeRootSamplesMs": []}',
    )
    parser.add_argument("--commit", default="unknown")
    parser.add_argument("--build", default="unknown")
    parser.add_argument("--device", default="unknown")
    parser.add_argument("--os", default="unknown")
    parser.add_argument("--refresh-hz", type=float)
    parser.add_argument("--ch-out", type=Path, help="also write the verdict as a CH-17 recording to this file")
    parser.add_argument("--ch-subject", default="old", choices=("old", "new"))
    parser.add_argument("--ch-network", default="clips stored on the device (no network fetch)")
    args = parser.parse_args(argv)

    if args.platform == "android":
        verdict = judge_android(args.results, args.sidecar or args.results)
    else:
        cold: list[float] = []
        existing: list[float] = []
        if args.cold and args.cold.is_file():
            document = load_json(args.cold)
            cold = document.get("samplesMs", []) or launch_samples(document, COLD_TEST)
            existing = document.get("existingRootSamplesMs", []) or launch_samples(document, EXISTING_ROOT_COLD_TEST)
        verdict = judge_ios(
            args.results,
            [float(value) for value in cold],
            [float(value) for value in existing],
        )
    print(verdict.render(header_lines(args)))
    if args.ch_out:
        args.ch_out.parent.mkdir(parents=True, exist_ok=True)
        args.ch_out.write_text(json.dumps(ch17_record(verdict, args), indent=2) + "\n", encoding="utf-8")
        print(f"CH-17 recording written to {args.ch_out}")
    return 1 if verdict.failed else 0


if __name__ == "__main__":
    sys.exit(main())
