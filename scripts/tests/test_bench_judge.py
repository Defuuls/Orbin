from __future__ import annotations

import argparse
import json
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parents[1]
if str(SCRIPTS) not in sys.path:
    sys.path.insert(0, str(SCRIPTS))

import bench_judge


def benchmark(name: str, **metrics: dict) -> dict:
    sampled = {}
    single = {}
    for key, runs in metrics.items():
        bucket = sampled if key[:1].islower() and isinstance(runs, list) and runs and isinstance(runs[0], list) else single
        # Frame and video samples are nested lists. Startup samples are flat.
        if runs and isinstance(runs[0], list):
            sampled[key] = {"runs": runs}
        else:
            single[key] = {"runs": runs, "median": 0}
    return {"name": name, "metrics": single, "sampledMetrics": sampled}


class BenchJudgeTest(unittest.TestCase):
    def test_frame_share_counts_non_positive_overrun_as_on_time(self) -> None:
        on_time, total = bench_judge.frame_share([-1.0, 0.0, 0.5, 2.0])
        self.assertEqual((on_time, total), (2, 4))

    def test_android_pass_and_fail(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            results = root / "benchmarks"
            results.mkdir()
            sidecar = root / "sidecar"
            sidecar.mkdir()
            on_time = [[0.0] * 100 for _ in range(5)]
            late = [[0.0] * 90 + [4.0] * 10 for _ in range(5)]
            records = [
                benchmark("coldStart", timeToInitialDisplayMs=[800, 900, 700, 850, 820, 810, 790, 830, 840, 860]),
                benchmark("immersiveFrames", frameOverrunMs=on_time),
                benchmark("feedFrames", frameOverrunMs=late),
            ]
            records[1]["sampledMetrics"]["videoFirstFrameMs"] = {"runs": [[100.0] * 100 for _ in range(5)]}
            records[1]["sampledMetrics"]["videoFirstFrameUnpreparedMs"] = {"runs": []}
            (results / "all-benchmarkData.json").write_text(
                json.dumps({"benchmarks": records}),
                encoding="utf-8",
            )
            (sidecar / "m4.json").write_text(
                json.dumps(
                    {
                        "runs": [
                            {"swipe5PssKb": 100_000, "swipe100PssKb": 105_000},
                            {"swipe5PssKb": 100_000, "swipe100PssKb": 102_000},
                            {"swipe5PssKb": 100_000, "swipe100PssKb": 104_000},
                        ]
                    }
                ),
                encoding="utf-8",
            )
            (sidecar / "m5.json").write_text(
                json.dumps(
                    {
                        "runs": [
                            {"peakPssKb": 200_000, "reachedEnd": True},
                            {"peakPssKb": 250_000, "reachedEnd": True},
                            {"peakPssKb": 180_000, "reachedEnd": True},
                        ]
                    }
                ),
                encoding="utf-8",
            )
            verdict = bench_judge.judge_android(results, sidecar)
            by_metric = {row[0]: row[-1] for row in verdict.rows}
            self.assertEqual(by_metric["M1"], "PASS")
            self.assertEqual(by_metric["M2a"], "PASS")
            self.assertEqual(by_metric["M2b"], "FAIL")
            self.assertEqual(by_metric["M3"], "PASS")
            self.assertEqual(by_metric["M4"], "PASS")
            self.assertEqual(by_metric["M5"], "PASS")
            self.assertTrue(verdict.failed)

    def test_ch17_record_carries_every_row_and_the_run_metadata(self) -> None:
        verdict = bench_judge.Verdict()
        verdict.add("M3", "immersiveFrames", "P90 of 500", "210.0 ms (0 unprepared)", "<= 300 ms", True)
        verdict.add("M4", "immersiveMemory", "median of 3", "12.0% and 25.0 MB", "<= 10% and <= 20 MB", False)
        args = argparse.Namespace(
            platform="android",
            ch_subject="old",
            commit="abc1234",
            device="Pixel 10 Pro XL",
            os="17",
            ch_network="clips stored on the device (no network fetch)",
            build="benchmarkRelease",
            refresh_hz=120.0,
        )
        record = bench_judge.ch17_record(verdict, args)
        self.assertEqual(record["id"], "CH-17")
        self.assertEqual(record["subject"], "old")
        self.assertEqual(record["commit"], "abc1234")
        self.assertEqual(record["network"], "clips stored on the device (no network fetch)")
        self.assertEqual(record["outputs"]["overall"], "FAIL")
        self.assertEqual([row["metric"] for row in record["outputs"]["rows"]], ["M3", "M4"])
        self.assertEqual(record["outputs"]["rows"][1]["result"], "FAIL")
        self.assertEqual(record["inputs"], {"build": "benchmarkRelease", "refreshHz": 120.0})

    def test_ch_out_writes_a_recording_beside_the_verdict(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / "nested" / "ch-17.json"
            status = bench_judge.main(["android", "--results", tmp, "--commit", "abc", "--ch-out", str(out)])
            self.assertEqual(status, 1)  # no results at all fails every metric
            record = json.loads(out.read_text(encoding="utf-8"))
        self.assertEqual(record["id"], "CH-17")
        self.assertEqual(record["outputs"]["overall"], "FAIL")
        self.assertTrue(record["outputs"]["rows"])

    def test_ios_memory_growth_uses_physical_footprint(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            megabyte = 1024 * 1024
            (root / "m2a.json").write_text(
                json.dumps(
                    {
                        "runs": [
                            {
                                "onTime": 99,
                                "late": 1,
                                "samples": [{"ms": 100, "prepared": True}] * 100,
                            }
                        ]
                        * 5
                    }
                ),
                encoding="utf-8",
            )
            (root / "m2b.json").write_text(
                json.dumps({"runs": [{"onTime": 100, "late": 0}] * 5}),
                encoding="utf-8",
            )
            (root / "m4.json").write_text(
                json.dumps(
                    {
                        "runs": [
                            {"swipe5Bytes": 100 * megabyte, "swipe100Bytes": 110 * megabyte},
                            {"swipe5Bytes": 100 * megabyte, "swipe100Bytes": 108 * megabyte},
                            {"swipe5Bytes": 100 * megabyte, "swipe100Bytes": 109 * megabyte},
                        ]
                    }
                ),
                encoding="utf-8",
            )
            (root / "m5.json").write_text(
                json.dumps(
                    {
                        "runs": [
                            {"peakBytes": 250 * megabyte, "reachedEnd": True},
                            {"peakBytes": 260 * megabyte, "reachedEnd": True},
                            {"peakBytes": 240 * megabyte, "reachedEnd": True},
                        ]
                    }
                ),
                encoding="utf-8",
            )
            verdict = bench_judge.judge_ios(root, [1000, 1100, 900, 1200, 1000, 1000, 1000, 1000, 1000, 1000])
            by_metric = {row[0]: row[-1] for row in verdict.rows}
            self.assertEqual(by_metric["M1"], "PASS")
            self.assertEqual(by_metric["M2a"], "PASS")
            self.assertEqual(by_metric["M4"], "PASS")
            self.assertEqual(by_metric["M5"], "PASS")
            self.assertFalse(verdict.failed)

    def test_launch_samples_read_milliseconds(self) -> None:
        document = {
            "tests": [
                {
                    "name": "testColdStart",
                    "identifier": "XCTApplicationLaunchMetric",
                    "measurements": [{"value": 0.8}, {"value": 0.9}],
                }
            ]
        }
        self.assertEqual(bench_judge.launch_samples(document), [800.0, 900.0])

    def launch_document(self) -> dict:
        def test(name: str, seconds: list[float]) -> dict:
            return {
                "name": f"{name}()",
                "children": [
                    {
                        "identifier": "XCTApplicationLaunchMetric",
                        "measurements": [{"value": value} for value in seconds],
                    }
                ],
            }

        return {
            "tests": [
                {"name": "DevicePerfTests", "children": [test("testColdStart", [0.8, 0.9])]},
                {"name": "DevicePerfTests", "children": [test("testColdStartComposeRoot", [1.1, 1.2])]},
                {"name": "DevicePerfTests", "children": [test("testFeedFrames", [5.0])]},
            ]
        }

    def test_each_cold_start_test_reads_only_its_own_launches(self) -> None:
        document = self.launch_document()
        self.assertEqual(bench_judge.launch_samples(document, "testColdStart"), [800.0, 900.0])
        self.assertEqual(bench_judge.launch_samples(document, "testColdStartComposeRoot"), [1100.0, 1200.0])

    def test_a_launch_metric_under_no_test_name_counts_for_testColdStart_only(self) -> None:
        document = {"metrics": [{"identifier": "AppLaunch", "measurements": [0.7]}]}
        self.assertEqual(bench_judge.launch_samples(document), [700.0])
        self.assertEqual(bench_judge.launch_samples(document, "testColdStartComposeRoot"), [])

    def compose_root_rows(self, root: list[float], native: list[float]) -> list[str]:
        verdict = bench_judge.Verdict()
        bench_judge.judge_compose_root_cold(verdict, root, native)
        return [row[-1] for row in verdict.rows]

    def test_the_compose_root_passes_when_fast_and_no_slower_than_the_native_root(self) -> None:
        self.assertEqual(self.compose_root_rows([1000.0] * 10, [1000.0] * 10), ["PASS", "PASS"])
        self.assertEqual(self.compose_root_rows([900.0] * 10, [1000.0] * 10), ["PASS", "PASS"])

    def test_the_compose_root_fails_when_slower_than_the_native_root(self) -> None:
        self.assertEqual(self.compose_root_rows([1001.0] * 10, [1000.0] * 10), ["PASS", "FAIL"])

    def test_the_compose_root_fails_over_budget_or_without_samples(self) -> None:
        self.assertEqual(self.compose_root_rows([1500.0] * 10, [1600.0] * 10)[0], "FAIL")
        self.assertEqual(self.compose_root_rows([], [1000.0] * 10), ["FAIL", "FAIL"])
        self.assertEqual(self.compose_root_rows([1000.0] * 10, []), ["PASS", "FAIL"])
        self.assertEqual(self.compose_root_rows([float("nan")] + [1000.0] * 9, [1000.0] * 10), ["FAIL", "FAIL"])

    def test_ios_verdict_judges_the_compose_root_on_its_own_row(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for name in ("m2a.json", "m2b.json", "m4.json", "m5.json"):
                (root / name).write_text(json.dumps({"runs": []}), encoding="utf-8")
            verdict = bench_judge.judge_ios(root, [1000.0] * 10, [1200.0] * 10)
            rows = {(row[0], row[2]): row[-1] for row in verdict.rows}
            self.assertEqual(rows[("M1", "median of 10")], "PASS")
            self.assertEqual(rows[("M1r", "median of 10")], "PASS")
            self.assertEqual(rows[("M1r", "median vs testColdStart")], "FAIL")
            without = bench_judge.judge_ios(root, [1000.0] * 10)
            self.assertNotIn("M1r", {row[0] for row in without.rows})

    def test_cold_boundary_nan_and_empty(self) -> None:
        self.assertEqual(self.cold([1499.0] * 10), "PASS")
        self.assertEqual(self.cold([1500.0] * 10), "FAIL")
        self.assertEqual(self.cold([1000.0] * 9 + [float("nan")]), "FAIL")
        self.assertEqual(self.cold([float("inf")] + [1000.0] * 9), "FAIL")
        self.assertEqual(self.cold([]), "FAIL")

    def test_video_coverage_boundary_nan_and_empty(self) -> None:
        self.assertEqual(self.video([100.0] * 475, 0), "PASS")
        self.assertEqual(self.video([300.0] * 500, 0), "PASS")
        self.assertEqual(self.video([100.0] * 474, 0), "FAIL")
        self.assertEqual(self.video([100.0] * 500, 1), "FAIL")
        self.assertEqual(self.video([100.0], 499), "FAIL")
        self.assertEqual(self.video([300.1] * 500, 0), "FAIL")
        self.assertEqual(self.video([100.0] * 499 + [float("nan")], 0), "FAIL")
        self.assertEqual(self.video([float("inf")] * 500, 0), "FAIL")
        self.assertEqual(self.video([], 0), "FAIL")

    def test_peak_is_independent_of_order_and_rejects_non_finite(self) -> None:
        for peaks in ([100.0, 250.0, 200.0], [200.0, 100.0, 250.0], [250.0, 200.0, 100.0]):
            self.assertEqual(self.peak(peaks), "PASS")
        for peaks in ([100.0, 300.0, 200.0], [300.0, 100.0, 200.0], [200.0, 100.0, 300.0]):
            self.assertEqual(self.peak(peaks), "FAIL")
        for peaks in (
            [float("nan"), 100.0, 100.0],
            [100.0, float("nan"), 100.0],
            [100.0, 100.0, float("inf")],
        ):
            self.assertEqual(self.peak(peaks), "FAIL")
        self.assertEqual(self.peak([]), "FAIL")

    def test_growth_boundary_nan_and_empty(self) -> None:
        self.assertEqual(self.growth([(0.10, 20.0)] * 3), "PASS")
        self.assertEqual(self.growth([(0.10, 20.1)] * 3), "FAIL")
        self.assertEqual(self.growth([(0.11, 1.0)] * 3), "FAIL")
        self.assertEqual(self.growth([(float("nan"), 1.0), (0.01, 1.0), (0.01, 1.0)]), "FAIL")
        self.assertEqual(self.growth([]), "FAIL")

    def test_one_frame_and_a_short_run_do_not_pass(self) -> None:
        verdict = bench_judge.Verdict()
        bench_judge.judge_frames(verdict, "M2a", "immersiveFrames", [(1, 1)])
        self.assertEqual(verdict.rows[-1][-1], "FAIL")
        verdict = bench_judge.Verdict()
        bench_judge.judge_frames(
            verdict,
            "M2a",
            "immersiveFrames",
            [(100, 100)] * 5,
            samples=[-1.0] * 499 + [float("nan")],
        )
        self.assertEqual(verdict.rows[-1][-1], "FAIL")
        verdict = bench_judge.Verdict()
        bench_judge.judge_frames(verdict, "M2a", "immersiveFrames", [(99, 100)] * 5)
        self.assertEqual(verdict.rows[-1][-1], "PASS")
        verdict = bench_judge.Verdict()
        bench_judge.judge_frames(verdict, "M2a", "immersiveFrames", [(98, 100)] * 5)
        self.assertEqual(verdict.rows[-1][-1], "FAIL")

    def test_ios_does_not_drop_errored_runs(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            good = {"onTime": 1, "late": 0, "samples": [{"ms": 100, "prepared": True}]}
            (root / "m2a.json").write_text(
                json.dumps({"runs": [{"error": "boom"}] * 4 + [good]}),
                encoding="utf-8",
            )
            (root / "m2b.json").write_text(json.dumps({"runs": [{"onTime": 100, "late": 0}] * 5}), encoding="utf-8")
            (root / "m4.json").write_text(json.dumps({"runs": []}), encoding="utf-8")
            (root / "m5.json").write_text(json.dumps({"runs": []}), encoding="utf-8")
            verdict = bench_judge.judge_ios(root, [1000.0] * 10)
            by_metric = {row[0]: row[-1] for row in verdict.rows}
            self.assertEqual(by_metric["M2a"], "FAIL")
            self.assertEqual(by_metric["M3"], "FAIL")
            self.assertTrue(verdict.failed)

    def cold(self, samples: list[float]) -> str:
        verdict = bench_judge.Verdict()
        bench_judge.judge_cold(verdict, "coldStart", samples)
        return verdict.rows[-1][-1]

    def video(self, prepared: list[float], unprepared: int) -> str:
        verdict = bench_judge.Verdict()
        bench_judge.judge_video(verdict, "immersiveFrames", prepared, unprepared)
        return verdict.rows[-1][-1]

    def peak(self, peaks: list[float]) -> str:
        verdict = bench_judge.Verdict()
        bench_judge.judge_peak(verdict, "longThread", peaks)
        return verdict.rows[-1][-1]

    def growth(self, deltas: list[tuple[float, float]]) -> str:
        verdict = bench_judge.Verdict()
        bench_judge.judge_growth(verdict, "immersiveMemory", deltas)
        return verdict.rows[-1][-1]


if __name__ == "__main__":
    unittest.main()
