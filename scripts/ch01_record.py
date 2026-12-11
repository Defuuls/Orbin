#!/usr/bin/env python3
"""Write the CH-01 recording: the shipped playback's own test suites, as they pass today.

CH-01 in docs/media/video-playback-spec.md asks for the existing suites to be run
and archived. This reads JUnit XML and keeps, per suite, only its class's simple
name and its counts. Test method names, messages and stack traces are left out,
so the recording carries nothing from the shipped implementation but suite names.

Usage:
  scripts/ch01_record.py --commit SHA --device "JVM (Robolectric)" --os "..." \
      [--scenario TEXT] --out FILE XML_DIR [XML_DIR ...]
"""

from __future__ import annotations

import argparse
import json
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

# The shipped playback's suites: its JVM tests and the instrumented playback smoke test.
SUITE_PREFIXES = ("com.orbin.media.video.", "com.orbin.app.VideoPlaybackSmokeTest")
COUNTS = ("tests", "failures", "errors", "skipped")


def suites_in(xml_text: str) -> list[dict[str, object]]:
    root = ET.fromstring(xml_text)
    nodes = [root] if root.tag == "testsuite" else list(root.iter("testsuite"))
    found = []
    for node in nodes:
        name = node.get("name", "")
        if not name.startswith(SUITE_PREFIXES):
            continue
        entry: dict[str, object] = {"suite": name.rsplit(".", 1)[-1]}
        for key in COUNTS:
            entry[key] = int(node.get(key, "0") or 0)
        found.append(entry)
    return found


def merge(entries: list[dict[str, object]]) -> list[dict[str, object]]:
    """One row per suite name; instrumented runs can split a class across files."""
    merged: dict[str, dict[str, object]] = {}
    for entry in entries:
        row = merged.setdefault(str(entry["suite"]), {"suite": entry["suite"], **{k: 0 for k in COUNTS}})
        for key in COUNTS:
            row[key] = int(row[key]) + int(entry[key])
    return [merged[name] for name in sorted(merged)]


def record(
    suites: list[dict[str, object]], commit: str, device: str, os_name: str, network: str, scenario: str = "existing playback suites"
) -> dict[str, object]:
    totals = {key: sum(int(s[key]) for s in suites) for key in COUNTS}
    return {
        "id": "CH-01",
        "scenario": scenario,
        "subject": "old",
        "commit": commit,
        "device": device,
        "os": os_name,
        "network": network,
        "inputs": {"suitePrefixes": list(SUITE_PREFIXES)},
        "outputs": {"suites": suites, "totals": totals, "allPassed": totals["failures"] == 0 and totals["errors"] == 0},
        "timingsMs": {},
        "notes": ["Counts only. Test method names, messages and stack traces are not recorded."],
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--commit", required=True)
    parser.add_argument("--device", required=True)
    parser.add_argument("--os", dest="os_name", required=True)
    parser.add_argument("--network", default="none (offline suites)")
    parser.add_argument("--scenario", default="existing playback suites")
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("dirs", nargs="+", type=Path)
    args = parser.parse_args(argv)
    entries = []
    for directory in args.dirs:
        for path in sorted(directory.rglob("*.xml")):
            entries.extend(suites_in(path.read_text(encoding="utf-8")))
    suites = merge(entries)
    if not suites:
        print("no playback suites found", file=sys.stderr)
        return 1
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(record(suites, args.commit, args.device, args.os_name, args.network, args.scenario), indent=2) + "\n")
    print(f"{len(suites)} suites written to {args.out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
