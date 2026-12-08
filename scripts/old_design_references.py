#!/usr/bin/env python3
"""Fail when a new file picks up the old design or the old DI.

The allowlist is the Phase 4 section of docs/redesign-plan.md (three fences).
A match under ``allow-design`` is a leftover deleted with the old stacks.
A Hilt or kotlin-inject match under ``allow-di`` stays until SharedGraph is the
only composition root; an orange hex or an old name there still fails.
``allow-keep`` is attribution, upgrade migrations, the changelog and release
codenames: not old design, and not deleted.

This file, its test and the plan are not scanned. They name the patterns so the
check can describe them.
"""

from __future__ import annotations

import re
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PLAN = ROOT / "docs" / "redesign-plan.md"
EXEMPT = frozenset(
    {
        "docs/redesign-plan.md",
        "scripts/old_design_references.py",
        "scripts/tests/test_old_design_references.py",
    }
)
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
DI_KINDS = frozenset({"hilt", "kotlin-inject"})

ORANGE = re.compile(r"(?i)(?<![0-9a-f])(?:c2410c|fb923c|fdba74|ea580c|431407)(?![0-9a-f])")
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


def fence(plan: str, tag: str) -> list[str]:
    match = re.search(rf"```{tag}\n(.*?)```", plan, re.S)
    if not match:
        raise ValueError(f"docs/redesign-plan.md is missing the ```{tag} fence in Phase 4")
    paths = []
    for raw in match.group(1).splitlines():
        line = raw.strip()
        if line and not line.startswith("#"):
            paths.append(line)
    if not paths:
        raise ValueError(f"```{tag} is empty")
    return paths


def covers(path: str, prefixes: list[str]) -> bool:
    for prefix in prefixes:
        if prefix.endswith("/"):
            if path.startswith(prefix):
                return True
        elif path == prefix:
            return True
    return False


def bucket(hit: Hit, design: list[str], di: list[str], keep: list[str]) -> str:
    """``violation`` is a new reference. ``phase4`` and ``keep`` are allowed."""
    if hit.kind not in DI_KINDS and covers(hit.path, keep):
        return "keep"
    if covers(hit.path, design):
        return "phase4"
    if hit.kind in DI_KINDS and covers(hit.path, di):
        return "phase4"
    return "violation"


def hits_in(path: str, text: str) -> list[Hit]:
    found: list[Hit] = []
    for number, line in enumerate(text.splitlines(), 1):
        for kind, pattern in CONTENT_PATTERNS:
            if pattern.search(line):
                found.append(Hit(path, number, kind, line.strip()[:160]))
    if LOGO.search(path):
        found.append(Hit(path, 0, "logo", path))
    return found


def tracked_files() -> list[str]:
    out = subprocess.check_output(["git", "ls-files"], cwd=ROOT, text=True)
    return [line for line in out.splitlines() if line and line not in EXEMPT]


def missing_prefixes(files: list[str], prefixes: list[str]) -> list[str]:
    missing = []
    for prefix in prefixes:
        if prefix.endswith("/"):
            if not any(path.startswith(prefix) for path in files):
                missing.append(prefix)
        elif prefix not in files:
            missing.append(prefix)
    return missing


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
        for number, line in enumerate(text.splitlines(), 1):
            for kind, pattern in CONTENT_PATTERNS:
                if pattern.search(line):
                    found.append(Hit(rel, number, kind, line.strip()[:160]))
    return found


def classify(hits: list[Hit], design: list[str], di: list[str], keep: list[str]) -> dict[str, list[Hit]]:
    groups: dict[str, list[Hit]] = {"violation": [], "phase4": [], "keep": []}
    for hit in hits:
        groups[bucket(hit, design, di, keep)].append(hit)
    return groups


def main() -> int:
    plan = PLAN.read_text(encoding="utf-8")
    try:
        design, di, keep = fence(plan, "allow-design"), fence(plan, "allow-di"), fence(plan, "allow-keep")
    except ValueError as error:
        print(error)
        return 1
    files = tracked_files()
    stale = missing_prefixes(files, design + di + keep)
    hits = scan(files)
    groups = classify(hits, design, di, keep)
    violations = groups["violation"]
    print(
        f"old-design check: {len(groups['phase4'])} on the Phase 4 list, "
        f"{len(groups['keep'])} kept, {len(violations)} new"
    )
    if stale:
        print("allowlist paths that are not in the tree:")
        for path in stale:
            print(f"  {path}")
    for hit in violations:
        where = f"{hit.path}:{hit.line}" if hit.line else hit.path
        print(f"{where}: {hit.kind}: {hit.text}")
    return 1 if violations or stale else 0


if __name__ == "__main__":
    sys.exit(main())
