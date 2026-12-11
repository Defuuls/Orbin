#!/usr/bin/env python3
"""Fail when a numbered item of the video playback specification has no test.

The items are the black-box acceptance tests (``T1`` to ``T55``) and the
characterization recordings (``CH-01`` to ``CH-18``) in
``docs/media/video-playback-spec.md``. An item is covered when:

- a Kotlin or Swift test function's name starts with its marker, ``t41_`` for
  acceptance test 41 or ``ch06_`` for CH-06 (the previous implementation's own
  tests under ``media/src/test/.../media/video/`` never count), or
- ``qa/video-characterization/device-scripts.json`` lists it under ``covers``,
  for items only a real device can run, or
- for a CH item, a recording with that ``id`` is committed under
  ``qa/video-characterization/baseline/`` (CH-01 is recorded by a script, not a test).

Items not covered yet are listed in ``qa/video-characterization/trace-pending.txt``.
The check fails when an item is neither covered nor pending, and when a pending
item is already covered, so the pending list can only shrink. It is empty
before the old playback files are deleted.
"""

from __future__ import annotations

import json
import re
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SPEC = ROOT / "docs" / "media" / "video-playback-spec.md"
PENDING = ROOT / "qa" / "video-characterization" / "trace-pending.txt"
DEVICE_SCRIPTS = ROOT / "qa" / "video-characterization" / "device-scripts.json"
BASELINES = ROOT / "qa" / "video-characterization" / "baseline"

ACCEPTANCE_HEADING = "## Black-box acceptance tests"
CH_ROW = re.compile(r"^\|\s*(CH-\d{2})\s*\|", re.MULTILINE)
NUMBERED = re.compile(r"^(\d{1,3})\.\s", re.MULTILINE)
TEST_NAME = re.compile(r"\bfun\s+`?(t\d{1,3}|ch\d{2})_|\bfunc\s+test_?(t\d{1,3}|ch\d{2})_", re.IGNORECASE)
TEST_SUFFIXES = (".kt", ".swift")
# The previous implementation's own tests. They are not evidence for the specification, so a name
# there never counts as coverage. The folder goes away with the old playback sources.
EXCLUDED_PREFIXES = ("media/src/test/kotlin/com/orbin/media/video/",)


@dataclass(frozen=True)
class Result:
    uncovered: tuple[str, ...]
    stale_pending: tuple[str, ...]
    unknown_pending: tuple[str, ...]

    @property
    def ok(self) -> bool:
        return not (self.uncovered or self.stale_pending or self.unknown_pending)


def spec_items(text: str) -> set[str]:
    """Every acceptance test as ``T<n>`` and every recording as ``CH-<nn>``."""
    items = set(CH_ROW.findall(text))
    start = text.find(ACCEPTANCE_HEADING)
    if start < 0:
        raise ValueError("specification has no acceptance-test section")
    end = text.find("\n## ", start + len(ACCEPTANCE_HEADING))
    section = text[start : end if end >= 0 else len(text)]
    items.update(f"T{int(n)}" for n in NUMBERED.findall(section))
    return items


def marker_item(marker: str) -> str:
    marker = marker.lower()
    if marker.startswith("ch"):
        return f"CH-{marker[2:]}"
    return f"T{int(marker[1:])}"


def covered_in_source(text: str) -> set[str]:
    found = set()
    for match in TEST_NAME.finditer(text):
        marker = match.group(1) or match.group(2)
        found.add(marker_item(marker))
    return found


def covered_by_device_scripts(text: str) -> set[str]:
    data = json.loads(text) if text.strip() else {}
    return set(data.get("covers", []))


def covered_by_recordings(texts: list[str]) -> set[str]:
    """CH ids of committed recordings. Acceptance tests are never covered by a recording."""
    ids = set()
    for text in texts:
        item = json.loads(text).get("id", "")
        if CH_ROW.match(f"| {item} |"):
            ids.add(item)
    return ids


def load_pending(text: str) -> list[str]:
    return [line.strip() for line in text.splitlines() if line.strip() and not line.startswith("#")]


def check(items: set[str], covered: set[str], pending: list[str]) -> Result:
    pending_set = set(pending)
    return Result(
        uncovered=tuple(sorted(items - covered - pending_set, key=sort_key)),
        stale_pending=tuple(sorted(pending_set & covered, key=sort_key)),
        unknown_pending=tuple(sorted(pending_set - items, key=sort_key)),
    )


def sort_key(item: str) -> tuple[int, int]:
    return (0, int(item[1:])) if item.startswith("T") else (1, int(item[3:]))


def tracked_test_sources() -> list[Path]:
    out = subprocess.run(
        ["git", "ls-files", "-co", "--exclude-standard"], cwd=ROOT, check=True, capture_output=True, text=True
    ).stdout
    return [
        ROOT / line
        for line in out.splitlines()
        if line.endswith(TEST_SUFFIXES)
        and not line.startswith(EXCLUDED_PREFIXES)
        and re.search(r"(^|/)(src/[A-Za-z]*[Tt]est[A-Za-z]*|[A-Za-z]*Tests?)/", line)
    ]


def main() -> int:
    items = spec_items(SPEC.read_text(encoding="utf-8"))
    covered: set[str] = set()
    for path in tracked_test_sources():
        if path.is_file():
            covered |= covered_in_source(path.read_text(encoding="utf-8", errors="replace"))
    if DEVICE_SCRIPTS.is_file():
        covered |= covered_by_device_scripts(DEVICE_SCRIPTS.read_text(encoding="utf-8"))
    if BASELINES.is_dir():
        covered |= covered_by_recordings([p.read_text(encoding="utf-8") for p in sorted(BASELINES.rglob("*.json"))])
    pending = load_pending(PENDING.read_text(encoding="utf-8")) if PENDING.is_file() else []
    result = check(items, covered, pending)
    print(f"Video spec items: {len(items)}; covered: {len(items & covered)}; pending: {len(pending)}")
    if result.uncovered:
        print("No test and not pending: " + ", ".join(result.uncovered))
    if result.stale_pending:
        print("Covered now, remove from trace-pending.txt: " + ", ".join(result.stale_pending))
    if result.unknown_pending:
        print("Not in the specification, remove from trace-pending.txt: " + ", ".join(result.unknown_pending))
    return 0 if result.ok else 1


if __name__ == "__main__":
    sys.exit(main())
