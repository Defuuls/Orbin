#!/usr/bin/env python3
"""Fail when a mirrored design constant drifts from its :ui token.

ui-next and ui-sync cannot depend on :ui, so core:designsystem mirrors the tokens.
Every hex constant and named white role in that theme package must be mapped here,
and the value must equal the token in every theme the mapping names.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PALETTE = ROOT / "ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinPalette.kt"
THEME_DIR = ROOT / "core/designsystem/src/commonMain/kotlin/com/orbin/core/designsystem/theme"

# Constant -> (token, themes where that token is the one in force).
MAPPINGS: dict[str, tuple[str, tuple[str, ...]]] = {
    "TEXT_ON_LIGHT_ARGB": ("Accents.Violet.textOnLight", ("light",)),
    "TEXT_ON_DARK_ARGB": ("Accents.Violet.textOnDark", ("dark", "amoled")),
    "FILL_ARGB": ("Accents.Violet.fill", ("light", "dark", "amoled")),
    "MARK_ARGB": ("Accents.Violet.mark", ("light", "dark", "amoled")),
    "UNREAD_HIGHLIGHT_ARGB": ("Accents.Violet.mark@alpha-1F", ("light", "dark", "amoled")),
    "onFill": ("Accents.Violet.onFill", ("light", "dark", "amoled")),
    "DARK_ARGB": ("darkSurfaces.ground", ("dark",)),
}

CONST_HEX = re.compile(r"const val ([A-Z0-9_]+) = (0x[0-9A-Fa-f]+)")
WHITE_ROLE = re.compile(r"val (onFill) = Color\.White")
COLOR_FIELD = re.compile(r"(\w+)\s*=\s*Color\(0x([0-9A-Fa-f]+)\)")


def _field_color(text: str, field: str) -> int | None:
    match = re.search(rf"\b{field}\s*=\s*Color\(0x([0-9A-Fa-f]+)\)", text)
    if match is None:
        return None
    return int(match.group(1), 16)


def token_values(palette: str) -> dict[str, int]:
    values: dict[str, int] = {}
    for field in ("textOnLight", "textOnDark", "fill", "onFill", "mark"):
        color = _field_color(palette, field)
        if color is None:
            raise ValueError(f"Accents.Violet {field} is missing")
        values[field] = color
    dark = re.search(
        r"private val darkSurfaces =\s*SurfaceColors\(\s*ground = Color\(0x([0-9A-Fa-f]+)\)",
        palette,
    )
    if dark is None:
        raise ValueError("darkSurfaces.ground is missing")
    values["darkSurfaces.ground"] = int(dark.group(1), 16)
    return values


def mirrored_values(sources: str) -> dict[str, int]:
    found = {name: int(hex_digits, 16) for name, hex_digits in CONST_HEX.findall(sources)}
    found.update({name: 0xFFFFFFFF for name in WHITE_ROLE.findall(sources)})
    return found


def expected(token: str, tokens: dict[str, int]) -> int:
    if token == "Accents.Violet.mark@alpha-1F":
        return (tokens["mark"] & 0x00FFFFFF) | 0x1F000000
    if token == "Accents.Violet.textOnLight":
        return tokens["textOnLight"]
    if token == "Accents.Violet.textOnDark":
        return tokens["textOnDark"]
    if token == "Accents.Violet.fill":
        return tokens["fill"]
    if token == "Accents.Violet.onFill":
        return tokens["onFill"]
    if token == "Accents.Violet.mark":
        return tokens["mark"]
    if token == "darkSurfaces.ground":
        return tokens["darkSurfaces.ground"]
    raise ValueError(f"unmapped token {token}")


def problems_in(palette: str, mirrors: str) -> list[str]:
    tokens = token_values(palette)
    constants = mirrored_values(mirrors)
    found: list[str] = []
    for name in sorted(constants):
        if name not in MAPPINGS:
            found.append(f"{name} has no :ui token mapping")
    for name, (token, themes) in sorted(MAPPINGS.items()):
        if name not in constants:
            found.append(f"{name} is mapped to {token} but is not declared")
            continue
        if not themes:
            found.append(f"{name} does not name a theme")
            continue
        actual = constants[name]
        want = expected(token, tokens)
        if actual != want:
            found.append(f"{name} is 0x{actual:08X}, {token} is 0x{want:08X} ({', '.join(themes)})")
    return found


def parity_problems() -> list[str]:
    palette = PALETTE.read_text(encoding="utf-8")
    mirrors = "\n".join(path.read_text(encoding="utf-8") for path in sorted(THEME_DIR.glob("*.kt")))
    return problems_in(palette, mirrors)


def main() -> int:
    found = parity_problems()
    if found:
        print("violet role parity failed:")
        for problem in found:
            print(f"  - {problem}")
        return 1
    print(f"violet role parity passed for {len(MAPPINGS)} mirrored values")
    return 0


if __name__ == "__main__":
    sys.exit(main())
