from __future__ import annotations

import sys
import unittest
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import video_spec_trace as trace

SPEC = """# Spec

| ID | Record |
| --- | --- |
| CH-01 | suites |
| CH-17 | perf |

## Black-box acceptance tests

1. Two requests share.
2. Mute stays.
10. Takeover.

## Similarity gate

1. Not a test.
"""


class VideoSpecTraceTest(unittest.TestCase):
    def test_reads_tests_and_recordings_but_not_later_lists(self) -> None:
        self.assertEqual(trace.spec_items(SPEC), {"T1", "T2", "T10", "CH-01", "CH-17"})

    def test_real_spec_has_55_tests_and_18_recordings(self) -> None:
        items = trace.spec_items(trace.SPEC.read_text(encoding="utf-8"))
        self.assertEqual(len([i for i in items if i.startswith("T")]), 55)
        self.assertEqual(len([i for i in items if i.startswith("CH-")]), 18)

    def test_markers_in_kotlin_and_swift_names(self) -> None:
        source = """
            fun ch06_originClosesEarly() = Unit
            @Test fun t41_firstFrameTimeout() {}
            fun `t2_secondRequestKeepsMute`() {}
            func test_ch18_webkitPath() {}
            func testT36_imageCacheCap() {}
            fun helper_t3() {}
            fun t3() {}
        """
        self.assertEqual(trace.covered_in_source(source), {"CH-06", "T41", "T2", "CH-18", "T36"})

    def test_device_scripts_cover_listed_items(self) -> None:
        self.assertEqual(trace.covered_by_device_scripts('{"covers": ["CH-17", "T35"]}'), {"CH-17", "T35"})
        self.assertEqual(trace.covered_by_device_scripts(""), set())

    def test_recordings_cover_ch_items_only(self) -> None:
        texts = ['{"id": "CH-01"}', '{"id": "CH-16", "x": 1}', '{"id": "T5"}', "{}"]
        self.assertEqual(trace.covered_by_recordings(texts), {"CH-01", "CH-16"})

    def test_pending_ignores_comments_and_blank_lines(self) -> None:
        self.assertEqual(trace.load_pending("# note\n\nT1\n CH-02 \n"), ["T1", "CH-02"])

    def test_gap_fails(self) -> None:
        result = trace.check({"T1", "T2"}, covered={"T1"}, pending=[])
        self.assertFalse(result.ok)
        self.assertEqual(result.uncovered, ("T2",))

    def test_pending_entry_that_is_now_covered_fails(self) -> None:
        result = trace.check({"T1", "T2"}, covered={"T1", "T2"}, pending=["T2"])
        self.assertEqual(result.stale_pending, ("T2",))
        self.assertFalse(result.ok)

    def test_pending_entry_not_in_spec_fails(self) -> None:
        result = trace.check({"T1"}, covered={"T1"}, pending=["T99"])
        self.assertEqual(result.unknown_pending, ("T99",))
        self.assertFalse(result.ok)

    def test_covered_or_pending_passes(self) -> None:
        self.assertTrue(trace.check({"T1", "CH-02"}, covered={"T1"}, pending=["CH-02"]).ok)

    def test_ordering_puts_tests_before_recordings_numerically(self) -> None:
        result = trace.check({"T10", "T2", "CH-03", "CH-01"}, covered=set(), pending=[])
        self.assertEqual(result.uncovered, ("T2", "T10", "CH-01", "CH-03"))


if __name__ == "__main__":
    unittest.main()
