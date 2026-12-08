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

    def test_a_bare_designsystem_color_literal_fails(self) -> None:
        problems = violet_role_parity.bare_designsystem_literals(
            {"core/designsystem/src/commonMain/Theme.kt": "val ink = Color(0xFF112233)\n"}
        )
        self.assertEqual(
            ["core/designsystem/src/commonMain/Theme.kt has a bare Color(0x...) literal"],
            problems,
        )

    def test_a_ui_next_literal_must_trace_to_a_token(self) -> None:
        palette = violet_role_parity.PALETTE.read_text(encoding="utf-8")
        tokens = violet_role_parity.token_hexes(palette)
        stray = violet_role_parity.ui_next_literal_problems(
            {"ui-next/src/commonMain/Sample.kt": "val x = Color(0xFF112233)\n"},
            tokens,
            set(),
        )
        self.assertTrue(any("does not trace" in problem for problem in stray))
        traced = violet_role_parity.ui_next_literal_problems(
            {"ui-next/src/commonMain/Sample.kt": "val x = Color(0xFF7C3AED)\n"},
            tokens,
            set(),
        )
        self.assertEqual([], traced)
