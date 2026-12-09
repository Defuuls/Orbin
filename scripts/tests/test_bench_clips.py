from __future__ import annotations

import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parents[1]
if str(SCRIPTS) not in sys.path:
    sys.path.insert(0, str(SCRIPTS))

import bench_clips


class BenchClipsTest(unittest.TestCase):
    def test_committed_manifest_matches_the_catalog_and_the_gate(self) -> None:
        document = bench_clips.load_manifest()
        self.assertEqual(document, bench_clips.catalog())
        self.assertEqual(bench_clips.validate_manifest(document), [])
        self.assertFalse(document["sha256Reproducible"])
        self.assertTrue(all(item["width"] >= 1920 and item["height"] >= 1080 for item in document["items"]))
        self.assertTrue(all(item["durationSeconds"] >= 10 for item in document["items"]))
        self.assertEqual({item["fps"] for item in document["items"]}, {30, 60})
        self.assertTrue(all(item["codec"] == "h264" for item in document["items"]))

    def test_one_generated_clip_matches_its_spec(self) -> None:
        if shutil.which("ffmpeg") is None or shutil.which("ffprobe") is None:
            self.skipTest("ffmpeg is not installed")
        document = bench_clips.catalog()
        with tempfile.TemporaryDirectory() as tmp:
            problems = bench_clips.ensure_clips(document, Path(tmp), only=0)
            self.assertEqual(problems, [])
            probed = bench_clips.probe(Path(tmp) / "clip-000.mp4")
            self.assertEqual(probed["codec"], "h264")
            self.assertGreaterEqual(probed["width"], 1920)
            self.assertGreaterEqual(probed["height"], 1080)
            self.assertGreaterEqual(probed["duration"], 10)


if __name__ == "__main__":
    unittest.main()
