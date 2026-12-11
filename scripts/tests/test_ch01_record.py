from __future__ import annotations

import sys
import unittest
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import ch01_record as ch01

XML = """<?xml version="1.0"?>
<testsuites>
  <testsuite name="com.orbin.media.video.AlphaTest" tests="3" failures="0" errors="0" skipped="1">
    <testcase name="secret_method_name" classname="com.orbin.media.video.AlphaTest"/>
  </testsuite>
  <testsuite name="com.orbin.media.share.OtherTest" tests="9" failures="1" errors="0" skipped="0"/>
  <testsuite name="com.orbin.app.VideoPlaybackSmokeTest" tests="2" failures="0" errors="0" skipped="0"/>
</testsuites>
"""


class Ch01RecordTest(unittest.TestCase):
    def test_keeps_only_playback_suites_and_counts(self) -> None:
        suites = ch01.suites_in(XML)
        self.assertEqual(
            suites,
            [
                {"suite": "AlphaTest", "tests": 3, "failures": 0, "errors": 0, "skipped": 1},
                {"suite": "VideoPlaybackSmokeTest", "tests": 2, "failures": 0, "errors": 0, "skipped": 0},
            ],
        )

    def test_single_testsuite_root(self) -> None:
        xml = '<testsuite name="com.orbin.media.video.BetaTest" tests="1" failures="1" errors="0" skipped="0"/>'
        self.assertEqual(ch01.suites_in(xml)[0]["failures"], 1)

    def test_merge_sums_split_suites(self) -> None:
        a = {"suite": "S", "tests": 1, "failures": 0, "errors": 0, "skipped": 0}
        b = {"suite": "S", "tests": 2, "failures": 1, "errors": 0, "skipped": 0}
        self.assertEqual(ch01.merge([a, b]), [{"suite": "S", "tests": 3, "failures": 1, "errors": 0, "skipped": 0}])

    def test_record_has_metadata_totals_and_no_method_names(self) -> None:
        result = ch01.record(ch01.suites_in(XML), "abc", "JVM", "Linux", "none")
        self.assertEqual(result["id"], "CH-01")
        self.assertEqual(result["outputs"]["totals"], {"tests": 5, "failures": 0, "errors": 0, "skipped": 1})
        self.assertTrue(result["outputs"]["allPassed"])
        self.assertNotIn("secret_method_name", str(result))

    def test_failure_marks_not_all_passed(self) -> None:
        suites = [{"suite": "S", "tests": 1, "failures": 0, "errors": 1, "skipped": 0}]
        self.assertFalse(ch01.record(suites, "c", "d", "o", "n")["outputs"]["allPassed"])


if __name__ == "__main__":
    unittest.main()
