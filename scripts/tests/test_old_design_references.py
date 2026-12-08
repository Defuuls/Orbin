from __future__ import annotations

import sys
import unittest
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import old_design_references


class OldDesignReferencesTest(unittest.TestCase):
    def test_allowlist_is_empty(self) -> None:
        self.assertEqual(old_design_references.ALLOWLIST, ())

    def test_new_modules_have_no_old_design_references(self) -> None:
        self.assertEqual(old_design_references.scan(), [])
