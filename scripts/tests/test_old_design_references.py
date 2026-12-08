from __future__ import annotations

import sys
import unittest
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import old_design_references as check


class OldDesignReferenceTest(unittest.TestCase):
    def setUp(self) -> None:
        plan = check.PLAN.read_text(encoding="utf-8")
        self.design = check.fence(plan, "allow-design")
        self.di = check.fence(plan, "allow-di")
        self.keep = check.fence(plan, "allow-keep")

    def test_patterns_catch_each_old_reference(self) -> None:
        sample = "\n".join(
            [
                "Color(0xFFC2410C) and #fb923c and #FDBA74",
                "AccentPalettes Midnight Electric NekoSurf OPTIC-26",
                "see orbin-icon-mark.svg",
                "M192,262 L294,262 L508,512",
                "@HiltViewModel kotlin-inject",
            ]
        )
        kinds = {hit.kind for hit in check.hits_in("notes/new.kt", sample)}
        self.assertEqual(
            kinds,
            {"orange", "palette", "midnight", "nekosurf", "optic", "logo", "chevron", "hilt", "kotlin-inject"},
        )

    def test_new_orange_outside_the_allowlist_fails(self) -> None:
        hit = check.Hit("notes/brand-new.md", 4, "orange", "#FB923C")
        self.assertEqual(check.bucket(hit, self.design, self.di, self.keep), "violation")

    def test_same_orange_in_ui_next_is_phase4(self) -> None:
        hit = check.Hit("ui-next/src/commonMain/kotlin/New.kt", 1, "orange", "#FB923C")
        self.assertEqual(check.bucket(hit, self.design, self.di, self.keep), "phase4")

    def test_hilt_in_the_app_stays_and_orange_there_does_not(self) -> None:
        hilt = check.Hit("app/src/main/kotlin/com/orbin/app/MainActivity.kt", 10, "hilt", "@HiltAndroidApp")
        orange = check.Hit("app/src/main/kotlin/com/orbin/app/MainActivity.kt", 11, "orange", "#C2410C")
        self.assertEqual(check.bucket(hilt, self.design, self.di, self.keep), "phase4")
        self.assertEqual(check.bucket(orange, self.design, self.di, self.keep), "violation")

    def test_kept_attribution_is_not_a_violation(self) -> None:
        hit = check.Hit(
            "core/model/src/commonMain/kotlin/com/orbin/core/model/Settings.kt",
            349,
            "nekosurf",
            "matching NekoSurf",
        )
        self.assertEqual(check.bucket(hit, self.design, self.di, self.keep), "keep")

    def test_a_new_hilt_use_outside_the_di_list_fails(self) -> None:
        hit = check.Hit("presentation/src/FeedViewModel.kt", 1, "hilt", "@HiltViewModel")
        self.assertEqual(check.bucket(hit, self.design, self.di, self.keep), "violation")

    def test_stale_allowlist_entry_is_reported(self) -> None:
        self.assertEqual(check.missing_prefixes(["ui-next/A.kt"], ["ui-next/", "gone/Old.kt"]), ["gone/Old.kt"])

    def test_current_tree_has_no_new_reference(self) -> None:
        plan = check.PLAN.read_text(encoding="utf-8")
        files = check.tracked_files()
        stale = check.missing_prefixes(files, self.design + self.di + self.keep)
        groups = check.classify(check.scan(files), self.design, self.di, self.keep)
        problems = [f"stale allowlist: {path}" for path in stale]
        problems += [f"{hit.path}:{hit.line}: {hit.kind}: {hit.text}" for hit in groups["violation"]]
        self.assertEqual(problems, [], "\n".join(problems))


if __name__ == "__main__":
    unittest.main()
