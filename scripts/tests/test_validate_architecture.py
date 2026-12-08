from __future__ import annotations

import sys
import unittest
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import validate_architecture


class UiBoundaryTest(unittest.TestCase):
    def test_presentation_dependency_is_allowed(self) -> None:
        self.assertEqual(validate_architecture.ui_dependency_errors({":presentation"}), [])

    def test_domain_dependency_is_allowed(self) -> None:
        self.assertEqual(validate_architecture.ui_dependency_errors({":domain"}), [])

    def test_model_data_and_provider_dependencies_fail(self) -> None:
        errors = validate_architecture.ui_dependency_errors({":core:model", ":data", ":provider:api"})
        self.assertEqual(len(errors), 3)
        self.assertTrue(any(":core:model" in error for error in errors))
        self.assertTrue(any(":data" in error for error in errors))
        self.assertTrue(any(":provider:api" in error for error in errors))

    def test_forbidden_import_fails(self) -> None:
        errors = validate_architecture.ui_import_errors("ui/src/Bad.kt", "com.orbin.core.model.Post")
        self.assertEqual(len(errors), 1)
        self.assertEqual(validate_architecture.ui_import_errors("ui/src/Ok.kt", "com.orbin.ui.tokens.OrbinMetrics"), [])
        self.assertEqual(
            len(validate_architecture.ui_import_errors("ui/src/Bad.kt", "com.orbin.provider.api.Provider")),
            1,
        )
        self.assertEqual(len(validate_architecture.ui_import_errors("ui/src/Bad.kt", "com.orbin.data.Repo")), 1)

    def test_old_design_package_fails(self) -> None:
        text = "import com.orbin.uinext.tokens.ReaderTokens\n"
        errors = validate_architecture.old_design_errors("ui/src/Bad.kt", text)
        self.assertTrue(any("com.orbin.uinext.tokens" in error for error in errors))
        self.assertEqual(validate_architecture.old_design_errors("ui/src/Ok.kt", "package com.orbin.ui\n"), [])

    def test_old_orange_hex_fails(self) -> None:
        for sample in ("Color(0xFFC2410C)", "color = #FB923C", "0xffc2410c"):
            errors = validate_architecture.old_design_errors("ui/src/Bad.kt", sample)
            self.assertTrue(errors, sample)

    def test_other_old_packages_fail(self) -> None:
        for package in validate_architecture.OLD_DESIGN_PACKAGES:
            errors = validate_architecture.old_design_errors("presentation/src/Bad.kt", f"import {package}.Something")
            self.assertTrue(any(package in error for error in errors), package)

    def test_repository_currently_passes(self) -> None:
        self.assertEqual(validate_architecture.main(), 0)


if __name__ == "__main__":
    unittest.main()
