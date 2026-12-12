#!/usr/bin/env python3
"""Fail when a file outside the Phase 4 allowlist picks up an old reference.

The allowlist is ``scripts/old_design_allowlist.txt``: one file path per line,
the files that still contain a banned reference. A folder prefix does not count.
The check fails when a file that is not listed contains a reference, and when a
listed file no longer contains one, so the list can only shrink.

kotlin-inject is banned, the same as Hilt and the old design names.

This file, its test, the plan, the handoff (HANDOFF.md) and the allowlist are not
scanned. They name the patterns, or they list the files that contain them.
"""

from __future__ import annotations

import re
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ALLOWLIST = ROOT / "scripts" / "old_design_allowlist.txt"
IMPORT_ALLOWLIST = ROOT / "scripts" / "old_ui_import_allowlist.txt"
EXEMPT = frozenset(
    {
        "HANDOFF.md",
        "docs/redesign-plan.md",
        "scripts/old_design_allowlist.txt",
        "scripts/old_ui_import_allowlist.txt",
        "scripts/old_design_references.py",
        "scripts/tests/test_old_design_references.py",
        "scripts/ui_next_color_literal_baseline.txt",
    }
)
# git ls-files includes iosApp/ and app-ios/. Colours and the old names are read from
# Kotlin, Swift, plist and xcassets JSON, XML, CSS, HTML and Markdown.
TEXT_SUFFIXES = {
    ".cfg",
    ".css",
    ".gradle",
    ".html",
    ".js",
    ".json",
    ".kts",
    ".kt",
    ".md",
    ".plist",
    ".pro",
    ".properties",
    ".py",
    ".strings",
    ".svg",
    ".swift",
    ".toml",
    ".txt",
    ".xcconfig",
    ".xml",
    ".yaml",
    ".yml",
}

# Tailwind orange 50–950: the old accent ramp, not only the two endpoint swatches.
# An Android literal may prefix one or two alpha digits (0xFFFB923C, 0x1FFB923C, 0xFFC2410CL).
ORANGE_RAMP = (
    "fff7ed",
    "ffedd5",
    "fed7aa",
    "fdba74",
    "fb923c",
    "f97316",
    "ea580c",
    "c2410c",
    "9a3412",
    "7c2d12",
    "431407",
)
# Leading 1–2 digits cover an Android alpha byte (0xFFFB923C, 0x1FFB923C).
# Trailing 2 digits cover #RRGGBBAA (#FB923CFF).
ORANGE = re.compile(
    "(?i)(?<![0-9a-f])(?:[0-9a-f]{1,2})?(?:"
    + "|".join(ORANGE_RAMP)
    + ")(?:[0-9a-f]{2})?(?![0-9a-f])"
)
# Grounds and accents from the retired palettes. The orange ramp is separate.
# 0B1021 midnight navy, 141B33 its raised pair, 0A0A0C / F4F2ED the obsidian and
# titanium grounds, 9E3608 / FF7A3D international orange, 00D4FF the old electric cyan.
OLD_PALETTE = (
    "0b1021",
    "141b33",
    "0a0a0c",
    "f4f2ed",
    "9e3608",
    "ff7a3d",
    "00d4ff",
)
OLD_HEX = re.compile(
    "(?i)(?<![0-9a-f])(?:[0-9a-f]{1,2})?(?:"
    + "|".join(OLD_PALETTE)
    + ")(?:[0-9a-f]{2})?(?![0-9a-f])"
)
# Consumers of the old UI modules. Files inside ui-next/ and ui-sync/ are the modules
# themselves; this flags everyone else, including Gradle project() dependencies.
OLD_UI_IMPORT = re.compile(
    r"""(?m)^[ \t]*(?:@testable[ \t]+)?import[ \t]+com\.orbin\.(?:uinext|uisync)\b"""
    r"""|^[ \t]*(?:@testable[ \t]+)?import[ \t]+(?:UINext|UISync)\b"""
    r"""|projects\.ui(?:Next|Sync)\b"""
    r"""|project\(\s*(?:path\s*=\s*)?":ui-(?:next|sync)"\s*\)"""
)
PALETTE = re.compile(r"AccentPalettes?")
MIDNIGHT = re.compile(r"Midnight Electric")
NEKOSURF = re.compile(r"NekoSurf")
OPTIC = re.compile(r"OPTIC-26")
CHEVRON = re.compile(r"M192,262 L294,262")
LOGO = re.compile(
    r"orbin-icon-mark(?:-small)?|orbin-icon-favicon|orbin-brand-showcase|"
    r"card-stack-icon-preview|launcher-icons-before"
)
HILT = re.compile(r"(?i)hilt")
INJECT = re.compile(r"(?i)kotlin-inject|kotlinInject|me\.tatarka\.inject")

CONTENT_PATTERNS = (
    ("orange", ORANGE),
    ("old-palette", OLD_HEX),
    ("palette", PALETTE),
    ("midnight", MIDNIGHT),
    ("nekosurf", NEKOSURF),
    ("optic", OPTIC),
    ("chevron", CHEVRON),
    ("logo", LOGO),
    ("hilt", HILT),
    ("kotlin-inject", INJECT),
)


@dataclass(frozen=True)
class Hit:
    path: str
    line: int
    kind: str
    text: str


def load_list(path: Path, text: str | None = None) -> list[str]:
    raw = path.read_text(encoding="utf-8") if text is None else text
    paths: list[str] = []
    for line in raw.splitlines():
        entry = line.strip()
        if not entry or entry.startswith("#"):
            continue
        paths.append(entry)
    return paths


def load_allowlist(text: str | None = None) -> list[str]:
    return load_list(ALLOWLIST, text)


def load_import_allowlist(text: str | None = None) -> list[str]:
    return load_list(IMPORT_ALLOWLIST, text)


def tracked_files() -> list[str]:
    out = subprocess.check_output(["git", "ls-files"], cwd=ROOT, text=True)
    return [line for line in out.splitlines() if line and line not in EXEMPT]


def hits_in(path: str, text: str) -> list[Hit]:
    found: list[Hit] = []
    for number, line in enumerate(text.splitlines(), 1):
        for kind, pattern in CONTENT_PATTERNS:
            if pattern.search(line):
                found.append(Hit(path, number, kind, line.strip()[:160]))
    if LOGO.search(path):
        found.append(Hit(path, 0, "logo", path))
    return found


def scan(files: list[str] | None = None) -> list[Hit]:
    names = tracked_files() if files is None else files
    found: list[Hit] = []
    for rel in names:
        if rel in EXEMPT:
            continue
        path = ROOT / rel
        if not path.is_file():
            continue
        if LOGO.search(rel):
            found.append(Hit(rel, 0, "logo", rel))
        if path.suffix.lower() not in TEXT_SUFFIXES:
            continue
        data = path.read_bytes()
        if b"\0" in data:
            continue
        text = data.decode("utf-8", errors="replace")
        found.extend(hit for hit in hits_in(rel, text) if hit.line)
    return found


def files_with_references(hits: list[Hit]) -> set[str]:
    return {hit.path for hit in hits}


def unexpected(allowlist: list[str], hits: list[Hit]) -> list[Hit]:
    """References in files the allowlist does not name. A folder does not cover its children."""
    allowed = set(allowlist)
    return [hit for hit in hits if hit.path not in allowed]


def stale(allowlist: list[str], hits: list[Hit]) -> list[str]:
    """Listed files that no longer contain a banned reference, including folder prefixes."""
    present = files_with_references(hits)
    return [path for path in allowlist if path not in present]


def render_allowlist(paths: set[str]) -> str:
    body = "\n".join(sorted(paths))
    return (
        "# Files that still contain a banned old-design reference.\n"
        "# One path per line. A folder does not cover the files inside it.\n"
        "# Remove a line once that file no longer contains one. Do not add a line for a new file.\n"
        f"{body}\n"
    )


def render_import_allowlist(paths: set[str]) -> str:
    body = "\n".join(sorted(paths))
    return (
        "# Files outside ui-next/ and ui-sync/ that still import those modules.\n"
        "# One path per line. Remove a line once the file no longer imports them.\n"
        f"{body}\n"
    )


def import_hits_in(path: str, text: str) -> list[Hit]:
    if path.startswith(("ui-next/", "ui-sync/")):
        return []
    found: list[Hit] = []
    for number, line in enumerate(text.splitlines(), 1):
        if OLD_UI_IMPORT.search(line):
            found.append(Hit(path, number, "old-ui-import", line.strip()[:160]))
    return found


def scan_imports(files: list[str] | None = None) -> list[Hit]:
    names = tracked_files() if files is None else files
    found: list[Hit] = []
    for rel in names:
        if rel in EXEMPT or rel.startswith(("ui-next/", "ui-sync/")):
            continue
        path = ROOT / rel
        if not path.is_file() or path.suffix.lower() not in {".kt", ".kts", ".swift"}:
            continue
        data = path.read_bytes()
        if b"\0" in data:
            continue
        found.extend(import_hits_in(rel, data.decode("utf-8", errors="replace")))
    return found


def main() -> int:
    try:
        allowlist = load_allowlist()
        import_allowlist = load_import_allowlist()
    except OSError as error:
        print(error)
        return 1
    hits = scan()
    fresh = unexpected(allowlist, hits)
    leftover = stale(allowlist, hits)
    imports = scan_imports()
    fresh_imports = unexpected(import_allowlist, imports)
    stale_imports = stale(import_allowlist, imports)
    print(
        f"old-design check: {len(files_with_references(hits))} files with a reference, "
        f"{len(fresh)} not allowlisted, {len(leftover)} stale allowlist entries"
    )
    print(
        f"old-ui import check: {len(files_with_references(imports))} files, "
        f"{len(fresh_imports)} not allowlisted, {len(stale_imports)} stale allowlist entries"
    )
    for hit in fresh + fresh_imports:
        where = f"{hit.path}:{hit.line}" if hit.line else hit.path
        print(f"not allowlisted: {where}: {hit.kind}: {hit.text}")
    for path in leftover:
        print(f"stale allowlist entry (no banned reference left): {path}")
    for path in stale_imports:
        print(f"stale import allowlist entry (no ui-next/ui-sync import left): {path}")
    return 1 if fresh or leftover or fresh_imports or stale_imports else 0


if __name__ == "__main__":
    sys.exit(main())
