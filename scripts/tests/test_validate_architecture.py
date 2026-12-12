from __future__ import annotations

import sys
import tempfile
import unittest
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
ROOT = SCRIPTS_DIR.parent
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

    def test_old_design_import_fails(self) -> None:
        errors = validate_architecture.old_design_import_errors(
            "ui/src/Bad.kt",
            "com.orbin.uinext.tokens.ReaderTokens",
        )
        self.assertTrue(any("com.orbin.uinext.tokens" in error for error in errors))
        self.assertEqual(
            validate_architecture.old_design_import_errors("ui/src/Ok.kt", "com.orbin.ui.tokens.OrbinMetrics"),
            [],
        )

    def test_old_design_mention_outside_an_import_is_ignored(self) -> None:
        self.assertEqual(
            validate_architecture.old_design_import_errors("ui/src/Ok.kt", "com.orbin.ui.theme.OrbinTheme"),
            [],
        )

    def test_each_old_design_package_import_fails(self) -> None:
        for package in validate_architecture.OLD_DESIGN_PACKAGES:
            errors = validate_architecture.old_design_import_errors(
                "presentation/src/Bad.kt",
                package + ".Something",
            )
            self.assertTrue(any(package in error for error in errors), package)



class PlatformLeafTest(unittest.TestCase):
    def test_no_project_dependencies_is_allowed(self) -> None:
        self.assertEqual(validate_architecture.platform_dependency_errors(set()), [])

    def test_each_project_dependency_is_reported_in_order(self) -> None:
        errors = validate_architecture.platform_dependency_errors({":media", ":core:model"})

        self.assertEqual(len(errors), 2)
        self.assertIn(":core:model", errors[0])
        self.assertIn(":media", errors[1])
        self.assertTrue(all("depends on no other project" in error for error in errors))

    def test_the_real_platform_module_has_no_project_dependencies(self) -> None:
        self.assertEqual(validate_architecture.project_dependencies(":platform"), set())


class PlaybackLeafTest(unittest.TestCase):
    def test_no_project_dependencies_is_allowed(self) -> None:
        self.assertEqual(validate_architecture.playback_dependency_errors(set()), [])

    def test_a_dependency_on_media_is_reported(self) -> None:
        errors = validate_architecture.playback_dependency_errors({":media"})

        self.assertEqual(len(errors), 1)
        self.assertIn(":playback has forbidden dependency :media", errors[0])
        self.assertIn("depends on no other project", errors[0])

    def test_the_real_playback_module_has_no_project_dependencies(self) -> None:
        self.assertIn(":playback", validate_architecture.included_modules())
        self.assertEqual(validate_architecture.project_dependencies(":playback"), set())


class PlaybackAndroidTest(unittest.TestCase):
    def test_depending_on_the_core_alone_is_allowed(self) -> None:
        self.assertEqual(validate_architecture.playback_android_dependency_errors({":playback"}), [])
        self.assertEqual(validate_architecture.playback_android_dependency_errors(set()), [])

    def test_a_dependency_on_media_is_reported(self) -> None:
        errors = validate_architecture.playback_android_dependency_errors({":playback", ":media"})

        self.assertEqual(errors, [":playback-android has forbidden dependency :media; it may depend only on :playback"])

    def test_every_other_project_is_reported(self) -> None:
        errors = validate_architecture.playback_android_dependency_errors({":network", ":platform"})

        self.assertEqual(len(errors), 2)

    def test_the_real_module_depends_on_the_core_alone(self) -> None:
        self.assertIn(":playback-android", validate_architecture.included_modules())
        self.assertEqual(validate_architecture.project_dependencies(":playback-android"), {":playback"})


class CleanRoomImportTest(unittest.TestCase):
    def test_an_import_from_the_old_playback_package_fails(self) -> None:
        errors = validate_architecture.clean_room_import_errors("a/X.kt", "com.orbin.media.video.VideoPlayer")

        self.assertEqual(len(errors), 1)
        self.assertIn("a/X.kt imports com.orbin.media.video.VideoPlayer", errors[0])

    def test_any_media_import_fails(self) -> None:
        self.assertEqual(len(validate_architecture.clean_room_import_errors("a/X.kt", "com.orbin.media.di.Thing")), 1)
        self.assertEqual(len(validate_architecture.clean_room_import_errors("a/X.kt", "com.orbin.media")), 1)

    def test_lookalike_and_unrelated_packages_pass(self) -> None:
        for imported in ("com.orbin.mediaviewer.X", "com.orbin.playback.PlayerEngine", "androidx.media3.common.Player"):
            self.assertEqual(validate_architecture.clean_room_import_errors("a/X.kt", imported), [], imported)

    def test_the_real_clean_room_sources_import_nothing_from_media(self) -> None:
        for module in (":playback", ":playback-android"):
            for path, imported in validate_architecture.source_imports(module):
                self.assertEqual(validate_architecture.clean_room_import_errors(str(path), imported), [], str(path))


class OldInjectionFreeTest(unittest.TestCase):
    MESSAGE = "uses Dagger injection in redesigned code; take it as a parameter instead"

    def errors(self, text: str) -> list[str]:
        return validate_architecture.old_di_reference_errors("ui/src/X.kt", text)

    def test_clean_file_passes(self) -> None:
        self.assertEqual(self.errors("package a\n\nimport com.orbin.presentation.X\n\nfun f() = 1\n"), [])

    def test_each_banned_package_import_fails(self) -> None:
        for package in validate_architecture.OLD_DI_PACKAGES:
            self.assertEqual(len(self.errors(f"package a\n\nimport {package}.Something\n")), 1, package)

    def test_fully_qualified_reference_fails_with_its_line(self) -> None:
        errors = self.errors("package a\n\n@dagger.Module\nobject M\n")
        self.assertEqual(errors, [f"ui/src/X.kt:3 {self.MESSAGE}"])

    def test_comments_and_strings_are_ignored(self) -> None:
        text = (
            "package a\n"
            "// dagger.Lazy used to supply this\n"
            "/* javax.inject.Inject\n   dagger.Module */\n"
            'val s = "dagger.Lazy"\n'
            'val t = """\njavax.inject.Named\n"""\n'
            "fun dagger() = 1\n"
        )
        self.assertEqual(self.errors(text), [])

    def test_line_numbers_survive_a_block_comment(self) -> None:
        errors = self.errors("/*\n\n*/\nimport dagger.Lazy\n")
        self.assertEqual(errors, [f"ui/src/X.kt:4 {self.MESSAGE}"])

    def test_names_that_only_start_alike_pass(self) -> None:
        self.assertEqual(self.errors("import com.orbin.daggerish.X\nval daggerCount = 1\nval x = javax.injection\n"), [])

    def test_check_walks_only_the_redesigned_roots(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            files = {
                "ui/src/commonMain/kotlin/Bad.kt": "import dagger.Lazy\n",
                "presentation/src/commonTest/kotlin/Bad.kt": "\nimport javax.inject.Inject\n",
                "app/src/main/kotlin/com/orbin/app/redesign/Route.kt": "@dagger.Module\nobject M\n",
                "app/src/main/kotlin/com/orbin/app/di/Module.kt": "import dagger.Module\n",
            }
            for rel, text in files.items():
                path = root / rel
                path.parent.mkdir(parents=True)
                path.write_text(text, encoding="utf-8")
            errors: list[str] = []
            validate_architecture.check_old_di_free(errors, root)
        self.assertEqual(
            sorted(errors),
            [
                f"app/src/main/kotlin/com/orbin/app/redesign/Route.kt:1 {self.MESSAGE}",
                f"presentation/src/commonTest/kotlin/Bad.kt:2 {self.MESSAGE}",
                f"ui/src/commonMain/kotlin/Bad.kt:1 {self.MESSAGE}",
            ],
        )


class ValidateArchitectureTest(unittest.TestCase):
    def test_repository_passes(self) -> None:
        self.assertEqual(0, validate_architecture.main())

    def test_validator_stays_under_400_lines(self) -> None:
        lines = (SCRIPTS_DIR / "validate_architecture.py").read_text(encoding="utf-8").splitlines()
        self.assertLess(len(lines), 400)

    def test_moved_checks_are_the_helper_functions(self) -> None:
        import architecture_rules

        self.assertIs(validate_architecture.old_di_reference_errors, architecture_rules.old_di_reference_errors)
        self.assertIs(validate_architecture.check_old_di_free, architecture_rules.check_old_di_free)
        self.assertIs(validate_architecture.check_presentation, architecture_rules.check_presentation)
        self.assertIs(validate_architecture.check_ui_module, architecture_rules.check_ui_module)
        self.assertIs(validate_architecture.fail, architecture_rules.fail)
        self.assertIs(
            validate_architecture.platform_dependency_errors,
            architecture_rules.platform_dependency_errors,
        )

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


if __name__ == "__main__":
    unittest.main()
