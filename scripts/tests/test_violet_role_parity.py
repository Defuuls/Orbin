from __future__ import annotations

import sys
import unittest
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import violet_role_parity


class VioletRoleParityTest(unittest.TestCase):
    def test_the_repo_tokens_match(self) -> None:
        self.assertEqual([], violet_role_parity.parity_problems())

    def test_a_drifted_fill_fails(self) -> None:
        palette = violet_role_parity.PALETTE.read_text(encoding="utf-8")
        mirrors = "const val FILL_ARGB = 0xFF000000\n"
        problems = violet_role_parity.problems_in(palette, mirrors)
        self.assertTrue(any("FILL_ARGB" in problem for problem in problems))

    def test_an_unmapped_constant_fails(self) -> None:
        palette = violet_role_parity.PALETTE.read_text(encoding="utf-8")
        mirrors = "\n".join(
            path.read_text(encoding="utf-8")
            for path in sorted(violet_role_parity.THEME_DIR.glob("*.kt"))
        )
        mirrors += "\nconst val EXTRA_ARGB = 0xFF112233\n"
        problems = violet_role_parity.problems_in(palette, mirrors)
        self.assertIn("EXTRA_ARGB has no :ui token mapping", problems)

    def test_every_mapping_names_at_least_one_theme(self) -> None:
        self.assertTrue(all(themes for _, themes in violet_role_parity.MAPPINGS.values()))
