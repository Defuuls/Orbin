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

    def test_the_whole_orange_ramp_matches_including_android_literals(self) -> None:
        samples = [
            "#fff7ed",
            "#ffedd5",
            "#fed7aa",
            "#fdba74",
            "#fb923c",
            "#f97316",
            "#ea580c",
            "#c2410c",
            "#9a3412",
            "#7c2d12",
            "#431407",
            "Color(0xFFFB923C)",
            "Color(0x1FFB923C)",
            "0xFFFDBA74",
            "0xFFC2410CL",
            "0xFFEA580C",
            "#FB923CFF",
            "#fdba74ff",
            "#C2410CFF",
        ]
        for sample in samples:
            self.assertTrue(check.ORANGE.search(sample), sample)
        for kept in ("#6b28d0", "#a78bfa", "#0e0b24", "#5a5478", "#b9b3d9", "#8b5cf6", "#7c3aed", "#f7f6fc"):
            self.assertIsNone(check.ORANGE.search(kept), kept)

    def test_retired_palette_hexes_match_including_android_literals(self) -> None:
        samples = [
            "#0B1021",
            "#141b33",
            "#0A0A0C",
            "#F4F2ED",
            "#9E3608",
            "#ff7a3d",
            "#00D4FF",
            "Color(0xFF0B1021)",
            "Color(0xFF141B33)",
            "0xFF00D4FF",
            "#0B1021FF",
        ]
        for sample in samples:
            self.assertTrue(check.OLD_HEX.search(sample), sample)
        for kept in ("#0E0B24", "#16123A", "#22D3EE", "#8B5CF6", "#F7F6FC", "#6D28D9"):
            self.assertIsNone(check.OLD_HEX.search(kept), kept)
        # The current mark filenames are not the retired asset names.
        for name in ("docs/assets/orbin-mark.svg", "docs/assets/orbin-mark-small.svg"):
            self.assertIsNone(check.LOGO.search(name), name)

    def test_a_swift_file_with_an_orange_hex_is_banned(self) -> None:
        swift = "iosApp/Orbin/BrandNew.swift"
        self.assertNotIn(swift, self.allowlist)
        self.assertIn(".swift", check.TEXT_SUFFIXES)
        text = "\n".join(
            [
                "let author = UIColor(named: \"#fdba74\")",
                "let accent = 0xFFFB923C",
                "let ink = \"#6B28D0\"",
            ]
        )
        hits = check.hits_in(swift, text)
        self.assertTrue(hits)
        self.assertTrue(all(hit.path == swift and hit.kind == "orange" for hit in hits))
        self.assertEqual(check.unexpected(self.allowlist, hits), hits)
        covered = [path for path in check.tracked_files() if path.startswith(("iosApp/", "app-ios/"))]
        self.assertTrue(any(path.endswith(".swift") for path in covered))
        self.assertTrue(any(path.endswith((".json", ".plist", ".xml")) for path in covered))

    def test_trailing_alpha_orange_fails_in_kotlin_and_swift(self) -> None:
        for path in (
            "app/src/main/kotlin/com/orbin/app/BrandNew.kt",
            "iosApp/Orbin/BrandNew.swift",
        ):
            self.assertNotIn(path, self.allowlist)
            hits = check.hits_in(path, 'let accent = "#FB923CFF"\n')
            self.assertTrue(hits, path)
            self.assertTrue(all(hit.kind == "orange" and hit.path == path for hit in hits))
            self.assertEqual(check.unexpected(self.allowlist, hits), hits)

    def test_each_old_ui_import_form_fails_when_the_file_is_new(self) -> None:
        importers = check.load_import_allowlist()
        samples = [
            ("feature/new/build.gradle.kts", "implementation(projects.uiNext)"),
            ("feature/new/build.gradle.kts", "implementation(projects.uiSync)"),
            ("feature/new/build.gradle.kts", 'api(project(path = ":ui-next"))'),
            ("feature/new/build.gradle.kts", 'api(project(path = ":ui-sync"))'),
            ("iosApp/Orbin/BrandNew.swift", "import UINext"),
            ("iosApp/Orbin/BrandNew.swift", "@testable import UISync"),
            ("iosApp/Orbin/BrandNew.swift", "@testable import UINext"),
            ("iosApp/Orbin/BrandNew.swift", "import UISync"),
        ]
        for path, line in samples:
            hits = check.import_hits_in(path, line + "\n")
            self.assertTrue(hits, line)
            self.assertEqual(check.unexpected(importers, hits), hits, line)

    def test_a_new_old_ui_import_fails_and_a_stale_import_entry_fails(self) -> None:
        importers = check.load_import_allowlist()
        self.assertTrue(importers)
        new_file = "feature/settings/src/main/kotlin/com/orbin/feature/settings/BrandNew.kt"
        self.assertNotIn(new_file, importers)
        kotlin_hit = check.Hit(new_file, 1, "old-ui-import", "import com.orbin.uinext.tokens.ReaderTokens")
        swift_hit = check.Hit("iosApp/Orbin/BrandNew.swift", 1, "old-ui-import", "import UINext")
        self.assertEqual(check.unexpected(importers, [kotlin_hit]), [kotlin_hit])
        self.assertEqual(check.unexpected(importers, [swift_hit]), [swift_hit])
        kept = check.Hit(importers[0], 1, "old-ui-import", "import com.orbin.uisync.theme.ReaderTheme")
        self.assertEqual(check.stale([importers[0], "feature/Gone.kt"], [kept]), ["feature/Gone.kt"])

    def test_current_imports_match_the_import_allowlist(self) -> None:
        importers = check.load_import_allowlist()
        hits = check.scan_imports(check.tracked_files())
        fresh = check.unexpected(importers, hits)
        leftover = check.stale(importers, hits)
        problems = [f"not allowlisted: {hit.path}:{hit.line}" for hit in fresh]
        problems += [f"stale: {path}" for path in leftover]
        self.assertEqual(problems, [], "\n".join(problems))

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
