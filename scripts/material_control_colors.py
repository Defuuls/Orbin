#!/usr/bin/env python3
"""Fail when a Material control is left on the default primary colour.

ui-next, app, and feature call sites must pass the colour parameters that
control draws with. Wrappers that already do are not special: their Material
call is what this check reads.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCAN_ROOTS = (
    ROOT / "ui-next/src",
    ROOT / "app/src",
    ROOT / "feature",
)

# Longer names first so Button does not steal FilledTonalButton.
WIDGETS: tuple[tuple[str, tuple[str, ...]], ...] = (
    ("CircularProgressIndicator", ("color", "trackColor")),
    ("LinearProgressIndicator", ("color", "trackColor")),
    ("SmallFloatingActionButton", ("containerColor", "contentColor")),
    ("FloatingActionButton", ("containerColor", "contentColor")),
    ("FilledTonalButton", ("colors",)),
    ("FilledIconButton", ("colors",)),
    ("FilterChip", ("colors",)),
    ("RadioButton", ("colors",)),
    ("Checkbox", ("colors",)),
    ("Switch", ("colors",)),
    ("Slider", ("colors",)),
    ("Button", ("colors",)),
    ("Badge", ("containerColor", "contentColor")),
)
CALL = re.compile(r"\b(" + "|".join(name for name, _ in WIDGETS) + r")\s*\(")
REQUIRED = dict(WIDGETS)
BLOCK_COMMENT = re.compile(r"/\*.*?\*/", re.S)
LINE_COMMENT = re.compile(r"//.*?$", re.M)


def strip_comments(text: str) -> str:
    return LINE_COMMENT.sub("", BLOCK_COMMENT.sub("", text))


def argument_list(text: str, open_paren: int) -> str:
    depth = 1
    index = open_paren
    while index < len(text) and depth:
        if text[index] == "(":
            depth += 1
        elif text[index] == ")":
            depth -= 1
        index += 1
    return text[open_paren : index - 1]


def missing_params(name: str, arguments: str) -> list[str]:
    missing = []
    for param in REQUIRED[name]:
        if re.search(rf"\b{param}\s*=", arguments) is None:
            missing.append(param)
    return missing


def problems_in(sources: dict[str, str]) -> list[str]:
    found: list[str] = []
    for path in sorted(sources):
        text = strip_comments(sources[path])
        for match in CALL.finditer(text):
            arguments = argument_list(text, match.end())
            missing = missing_params(match.group(1), arguments)
            if not missing:
                continue
            line = text.count("\n", 0, match.start()) + 1
            found.append(f"{path}:{line} {match.group(1)} is missing {', '.join(missing)}")
    return found


def _sources() -> dict[str, str]:
    found: dict[str, str] = {}
    for root in SCAN_ROOTS:
        if not root.exists():
            continue
        for path in sorted(root.rglob("*.kt")):
            found[path.relative_to(ROOT).as_posix()] = path.read_text(encoding="utf-8")
    return found


def material_color_problems() -> list[str]:
    return problems_in(_sources())


def main() -> int:
    found = material_color_problems()
    if found:
        print("material control colours failed:")
        for problem in found:
            print(f"  - {problem}")
        return 1
    print("material control colours passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
