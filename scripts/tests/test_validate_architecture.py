from __future__ import annotations

import sys
import unittest
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
ROOT = SCRIPTS_DIR.parent
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import validate_architecture


class ValidateArchitectureTest(unittest.TestCase):
    def test_repository_passes(self) -> None:
        self.assertEqual(0, validate_architecture.main())

    def test_presentation_compose_ui_import_fails(self) -> None:
        errors: list[str] = []
        validate_architecture.check_presentation(
            ":presentation",
            {":domain"},
            [("presentation/src/Screen.kt", "androidx.compose.ui.Modifier")],
            errors,
        )
        self.assertTrue(errors)
        self.assertIn("Compose UI", errors[0])

    def test_presentation_data_implementation_import_fails(self) -> None:
        errors: list[str] = []
        validate_architecture.check_presentation(
            ":presentation",
            {":domain"},
            [("presentation/src/Screen.kt", "com.orbin.data.repository.ThreadRepositoryImpl")],
            errors,
        )
        self.assertTrue(errors)
        self.assertIn("data or repository", errors[0])

    def test_presentation_repository_module_dependency_fails(self) -> None:
        errors: list[str] = []
        validate_architecture.check_presentation(
            ":presentation",
            {":domain", ":data", ":core:data"},
            [],
            errors,
        )
        self.assertEqual(2, len(errors))
        self.assertTrue(any(":data" in error for error in errors))
        self.assertTrue(any(":core:data" in error for error in errors))

    def test_presentation_ui_feature_and_reader_imports_fail(self) -> None:
        cases = (
            "com.orbin.core.ui.theme.Theme",
            "com.orbin.uinext.screens.Feed",
            "com.orbin.uisync.Home",
            "com.orbin.core.designsystem.theme.Shape",
            "com.orbin.feature.home.HomeViewModel",
            "com.orbin.core.reader.FeedRows",
        )
        for imported in cases:
            with self.subTest(imported=imported):
                errors: list[str] = []
                validate_architecture.check_presentation(
                    ":presentation",
                    {":domain"},
                    [("presentation/src/Screen.kt", imported)],
                    errors,
                )
                self.assertTrue(errors, imported)
                self.assertIn(imported, errors[0])

    def test_presentation_core_network_dependency_fails(self) -> None:
        errors: list[str] = []
        validate_architecture.check_presentation(
            ":presentation",
            {":domain", ":core:network"},
            [("presentation/src/Screen.kt", "com.orbin.network.NetworkConfig")],
            errors,
        )
        self.assertTrue(any(":core:network" in error for error in errors))
        self.assertTrue(any("com.orbin.network.NetworkConfig" in error for error in errors))

    def test_presentation_domain_import_passes(self) -> None:
        errors: list[str] = []
        validate_architecture.check_presentation(
            ":presentation",
            {":domain"},
            [("presentation/src/Screen.kt", "com.orbin.domain.sites.SiteListModel")],
            errors,
        )
        self.assertEqual([], errors)

    def test_ui_cannot_import_data_or_providers(self) -> None:
        errors: list[str] = []
        validate_architecture.check_ui_module(
            ":ui",
            {":presentation", ":provider:vichan"},
            [
                (":ui/src/Feed.kt", "com.orbin.data.repository.ThreadRepositoryImpl"),
                (":ui/src/Feed.kt", "com.orbin.provider.api.ImageBoardProvider"),
                (":ui/src/Feed.kt", "com.orbin.domain.repository.SettingsRepository"),
            ],
            errors,
        )
        self.assertGreaterEqual(len(errors), 4)

    def test_presentation_copy_lives_in_resources(self) -> None:
        xml = (ROOT / "presentation/src/commonMain/resources/copy/messages.xml").read_text(encoding="utf-8")
        hint = "Orbin only connects over encrypted DNS."
        self.assertIn(hint, xml)
        for path in (ROOT / "presentation/src").rglob("*.kt"):
            text = path.read_text(encoding="utf-8")
            self.assertNotIn(hint, text, str(path.relative_to(ROOT)))
