#!/usr/bin/env python3
"""Fail when new design code picks up the previous reader's names or orange accent.

The scan covers the new modules (:ui, :presentation) and the Library host files added for the
screen. Older stacks stay where they are until Phase 4 deletes them; they are not an allowlist
of exceptions inside the new code. ALLOWLIST stays empty.
"""
from __future__ import annotations

import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]

# New code only. Do not add entries to excuse a match.
ALLOWLIST: tuple[str, ...] = ()

NEW_ROOTS = (
    "ui",
    "presentation",
    "app/src/main/kotlin/com/orbin/app/navigation/LibraryDestination.kt",
    "app-ios/src/commonMain/kotlin/com/orbin/ios/LibraryFlag.kt",
    "app-ios/src/iosMain/kotlin/com/orbin/ios/LibraryHost.kt",
)

OLD_NAME = re.compile(r"(?<![A-Za-z0-9])(Sync|Apollo|Next|Native)[A-Z][A-Za-z0-9_]*")
ORANGE = re.compile(r"FB923C|FDBA74|FFF4ED|E5A50A", re.IGNORECASE)
OLD_IMPORT = re.compile(
    r"com\.orbin\.(?:uinext|uisync|core\.designsystem)\b",
)


def scan() -> list[str]:
    errors: list[str] = []
    for path in _files():
        rel = path.relative_to(ROOT).as_posix()
        if rel in ALLOWLIST:
            continue
        text = path.read_text(encoding="utf-8")
        for pattern, label in (
            (OLD_NAME, "old design name"),
            (ORANGE, "old orange accent"),
            (OLD_IMPORT, "old design import"),
        ):
            match = pattern.search(text)
            if match:
                errors.append(f"{rel} contains {label} {match.group(0)}")
    return errors


def _files() -> list[pathlib.Path]:
    found: list[pathlib.Path] = []
    for root in NEW_ROOTS:
        path = ROOT / root
        if path.is_file() and path.suffix == ".kt":
            found.append(path)
        elif path.is_dir():
            found.extend(file for file in path.rglob("*.kt") if "build" not in file.parts)
    return found


def main() -> int:
    errors = scan()
    if errors:
        print("Old design references:")
        for error in errors:
            print(f"  - {error}")
        return 1
    print(f"Old design reference scan passed ({len(_files())} files, allowlist {len(ALLOWLIST)}).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
