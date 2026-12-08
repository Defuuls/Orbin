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
        self.allowlist = check.load_allowlist()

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

    def test_new_file_inside_an_allowlisted_folder_fails(self) -> None:
        self.assertTrue(any(path.startswith("feature/") for path in self.allowlist))
        new_file = "feature/settings/src/main/kotlin/com/orbin/feature/settings/BrandNew.kt"
        self.assertNotIn(new_file, self.allowlist)
        hilt = check.Hit(new_file, 1, "hilt", "@HiltViewModel")
        inject = check.Hit(new_file, 2, "kotlin-inject", "kotlin-inject")
        self.assertEqual(check.unexpected(self.allowlist, [hilt]), [hilt])
        self.assertEqual(check.unexpected(self.allowlist, [inject]), [inject])

    def test_a_folder_prefix_does_not_allow_a_child(self) -> None:
        allow = ["feature/"]
        hit = check.Hit("feature/settings/src/main/kotlin/com/orbin/feature/settings/BrandNew.kt", 1, "hilt", "Hilt")
        self.assertEqual(check.unexpected(allow, [hit]), [hit])
        self.assertEqual(check.stale(allow, [hit]), ["feature/"])

    def test_stale_allowlist_entry_fails(self) -> None:
        kept = check.Hit("feature/A.kt", 1, "hilt", "@HiltViewModel")
        self.assertEqual(check.stale(["feature/A.kt", "feature/Gone.kt"], [kept]), ["feature/Gone.kt"])
        self.assertEqual(check.unexpected(["feature/A.kt", "feature/Gone.kt"], [kept]), [])

    def test_listed_file_with_a_reference_is_not_a_violation(self) -> None:
        listed = next(path for path in self.allowlist if path.startswith("feature/"))
        hit = check.Hit(listed, 1, "hilt", "@HiltViewModel")
        self.assertEqual(check.unexpected(self.allowlist, [hit]), [])
        self.assertNotIn(listed, check.stale(self.allowlist, [hit]))

    def test_current_tree_matches_the_allowlist(self) -> None:
        hits = check.scan(check.tracked_files())
        fresh = check.unexpected(self.allowlist, hits)
        leftover = check.stale(self.allowlist, hits)
        problems = [f"not allowlisted: {hit.path}:{hit.line}: {hit.kind}" for hit in fresh]
        problems += [f"stale: {path}" for path in leftover]
        self.assertEqual(problems, [], "\n".join(problems))


if __name__ == "__main__":
    unittest.main()
