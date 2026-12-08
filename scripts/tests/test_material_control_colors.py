from __future__ import annotations

import sys
import unittest
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import material_control_colors


def _problems(source: str) -> list[str]:
    return material_control_colors.problems_in({"Sample.kt": source})


class MaterialControlColorsTest(unittest.TestCase):
    def test_the_repo_passes_explicit_colours(self) -> None:
        self.assertEqual([], material_control_colors.material_color_problems())

    def test_badge_requires_container_and_content(self) -> None:
        self.assertEqual([], _problems('Badge(containerColor = fill, contentColor = ink)'))
        self.assertTrue(_problems("Badge(containerColor = fill)"))
        self.assertTrue(_problems("Badge()"))

    def test_linear_progress_requires_color_and_track(self) -> None:
        self.assertEqual([], _problems("LinearProgressIndicator(color = fill, trackColor = track)"))
        self.assertTrue(_problems("LinearProgressIndicator(color = fill)"))
        self.assertTrue(_problems("LinearProgressIndicator(modifier = Modifier)"))

    def test_circular_progress_requires_color_and_track(self) -> None:
        self.assertEqual(
            [],
            _problems("CircularProgressIndicator(color = fill, trackColor = track)"),
        )
        self.assertTrue(_problems("CircularProgressIndicator(color = fill)"))
        self.assertTrue(_problems("CircularProgressIndicator()"))

    def test_colors_parameter_covers_the_filled_controls(self) -> None:
        for name in (
            "Button",
            "FilledTonalButton",
            "FilledIconButton",
            "Checkbox",
            "RadioButton",
            "Switch",
            "Slider",
            "FilterChip",
        ):
            self.assertEqual([], _problems(f"{name}(onClick = {{ }}, colors = defaults)"), name)
            self.assertTrue(_problems(f"{name}(onClick = {{ }})"), name)

    def test_floating_action_button_requires_container_and_content(self) -> None:
        self.assertEqual(
            [],
            _problems("FloatingActionButton(onClick = {}, containerColor = fill, contentColor = ink)"),
        )
        self.assertTrue(_problems("FloatingActionButton(onClick = {}, containerColor = fill)"))

    def test_text_button_is_not_a_filled_control(self) -> None:
        self.assertEqual([], _problems("TextButton(onClick = {}) { Text(label) }"))
