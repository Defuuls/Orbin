#!/usr/bin/env python3
"""Decide whether a change can affect what the iOS app compiles, for the iOS workflow's gate job.

The iOS workflow (`.github/workflows/ios.yml`) runs on every pull request and every push to
`main`, so its two macOS checks always report and can be required on `main`. Its first job calls
this script. When no changed file matches `IOS_PATHS`, the macOS jobs are skipped, and GitHub
counts a skipped required check as passing. This list is the only copy of the iOS paths.

    python3 scripts/ios_paths.py --event pull_request --base <base sha> --head <head sha>
    python3 scripts/ios_paths.py --event push --base <before sha> --head <after sha>
    python3 scripts/ios_paths.py --event workflow_dispatch

Writes `ios=true` or `ios=false` to the file named by GITHUB_OUTPUT (or stdout without it).
Anything it cannot decide (a manual run, a missing base, a git error) counts as `true`, so the
gate fails toward running the macOS jobs, never toward skipping them.
"""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
from collections.abc import Iterable

# Glob rules follow GitHub's `paths` filter: `**` matches across folders, `*` stays inside one.
IOS_PATHS = (
    "app-ios/**",
    "iosApp/**",
    "ui-next/**",
    # Phase 2 screens and the new player bring :ui and :media into the iOS app. Add "playback/**"
    # when the clean-room player (PR5) brings :playback into the iOS framework.
    "ui/**",
    "media/**",
    "platform/**",
    "core/designsystem/**",
    "core/ui/**",
    "core/reader/**",
    "core/model/**",
    "core/common/**",
    "domain/**",
    "presentation/**",
    "provider/**",
    "storage/**",
    "core/data/**",
    "core/graph/**",
    "core/network/**",
    "build-logic/**",
    "gradle/**",
    "*.gradle.kts",
    "gradle.properties",
    "gradlew",
    "gradlew.bat",
    "CHANGELOG.md",
    "scripts/ios_paths.py",
    "scripts/tests/test_ios_paths.py",
    "scripts/prepare_ios_framework_metadata.py",
    "scripts/tests/test_prepare_ios_framework_metadata.py",
    "scripts/prepare_ios_purpose_strings.py",
    "scripts/tests/test_prepare_ios_purpose_strings.py",
    "scripts/boot_ios_simulator.py",
    "scripts/tests/test_boot_ios_simulator.py",
    ".github/actions/setup-jdk-gradle/**",
    ".github/actions/setup-xcodegen/**",
    ".github/workflows/ios.yml",
    ".github/workflows/testflight.yml",
)

ZERO_SHA = re.compile(r"^0+$")


def glob_to_regex(pattern: str) -> re.Pattern[str]:
    """Translate one GitHub-style path glob into an anchored regular expression."""
    out = []
    i = 0
    while i < len(pattern):
        if pattern.startswith("**", i):
            out.append(".*")
            i += 2
        elif pattern[i] == "*":
            out.append("[^/]*")
            i += 1
        elif pattern[i] == "?":
            out.append("[^/]")
            i += 1
        else:
            out.append(re.escape(pattern[i]))
            i += 1
    return re.compile("^" + "".join(out) + "$")


PATTERNS = tuple(glob_to_regex(p) for p in IOS_PATHS)


def affects_ios(paths: Iterable[str]) -> bool:
    """True when any changed path matches the iOS paths."""
    return any(pattern.match(path) for path in paths for pattern in PATTERNS)


def changed_paths(base: str, head: str) -> list[str]:
    """Files changed on `head` since it left `base` (three-dot diff). Raises on a git error."""
    result = subprocess.run(
        ["git", "diff", "--name-only", f"{base}...{head}"],
        check=True,
        capture_output=True,
        text=True,
    )
    return [line for line in result.stdout.splitlines() if line]


def decide(event: str, base: str | None, head: str | None) -> bool:
    """Whether the macOS jobs should run for this event."""
    if event not in ("pull_request", "push"):
        return True
    if not base or not head or ZERO_SHA.match(base):
        return True
    try:
        return affects_ios(changed_paths(base, head))
    except (subprocess.CalledProcessError, OSError) as error:
        print(f"ios_paths: could not diff {base}...{head}, running iOS jobs: {error}", file=sys.stderr)
        return True


def write_output(ios: bool) -> None:
    line = f"ios={'true' if ios else 'false'}\n"
    target = os.environ.get("GITHUB_OUTPUT")
    if target:
        with open(target, "a", encoding="utf-8") as handle:
            handle.write(line)
    sys.stdout.write(line)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--event", required=True)
    parser.add_argument("--base")
    parser.add_argument("--head")
    args = parser.parse_args(argv)
    write_output(decide(args.event, args.base, args.head))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
