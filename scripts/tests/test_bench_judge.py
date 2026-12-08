from __future__ import annotations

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
            records = [
                benchmark("coldStart", timeToInitialDisplayMs=[800, 900, 700, 850, 820, 810, 790, 830, 840, 860]),
                benchmark("immersiveFrames", frameOverrunMs=[[-1, -1, 0], [-0.2, -0.4]]),
                benchmark("feedFrames", frameOverrunMs=[[-1, 5], [4, 6]]),
            ]
            records[1]["sampledMetrics"]["videoFirstFrameMs"] = {"runs": [[100, 120, 140], [160, 180]]}
            records[1]["sampledMetrics"]["videoFirstFrameUnpreparedMs"] = {"runs": [[900]]}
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
                json.dumps({"runs": [{"peakPssKb": 200_000}, {"peakPssKb": 250_000}, {"peakPssKb": 180_000}]}),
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
                    {"runs": [{"peakBytes": 250 * megabyte}, {"peakBytes": 260 * megabyte}, {"peakBytes": 240 * megabyte}]}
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


if __name__ == "__main__":
    unittest.main()
