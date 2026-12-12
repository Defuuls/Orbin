from __future__ import annotations

import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import ios_paths

REPO_ROOT = SCRIPTS_DIR.parent


class GlobTest(unittest.TestCase):
    def test_double_star_matches_across_folders(self) -> None:
        self.assertTrue(ios_paths.affects_ios(["app-ios/src/iosMain/kotlin/com/orbin/ios/RedesignThread.kt"]))
        self.assertTrue(ios_paths.affects_ios(["iosApp/OrbinUITests/StartupSmokeTests.swift"]))

    def test_single_star_stays_in_the_root(self) -> None:
        self.assertTrue(ios_paths.affects_ios(["build.gradle.kts"]))
        self.assertTrue(ios_paths.affects_ios(["settings.gradle.kts"]))
        self.assertFalse(ios_paths.affects_ios(["app/build.gradle.kts"]))
        self.assertFalse(ios_paths.affects_ios(["feature/search/build.gradle.kts"]))

    def test_a_folder_prefix_does_not_match_a_longer_name(self) -> None:
        self.assertFalse(ios_paths.affects_ios(["ui-sync/src/Foo.kt"]))
        self.assertFalse(ios_paths.affects_ios(["gradlew.sh"]))
        self.assertTrue(ios_paths.affects_ios(["ui/src/commonMain/Foo.kt"]))

    def test_exact_files_match_only_themselves(self) -> None:
        self.assertTrue(ios_paths.affects_ios(["CHANGELOG.md"]))
        self.assertTrue(ios_paths.affects_ios([".github/workflows/ios.yml"]))
        self.assertFalse(ios_paths.affects_ios(["docs/CHANGELOG.md"]))
        self.assertFalse(ios_paths.affects_ios([".github/workflows/ci.yml"]))

    def test_dots_are_literal(self) -> None:
        self.assertFalse(ios_paths.affects_ios(["gradleXproperties"]))

    def test_android_only_and_docs_changes_skip_ios(self) -> None:
        android_only = [
            "app/src/main/kotlin/com/orbin/app/search/SearchRoute.kt",
            "data/src/main/kotlin/com/orbin/data/backup/BackupService.kt",
            "feature/settings/src/main/kotlin/com/orbin/feature/settings/SettingsViewModel.kt",
            "docs/redesign-plan.md",
            "HANDOFF.md",
            "release/next.toml",
        ]
        self.assertFalse(ios_paths.affects_ios(android_only))

    def test_one_ios_path_among_many_is_enough(self) -> None:
        self.assertTrue(ios_paths.affects_ios(["docs/redesign-plan.md", "presentation/src/commonMain/X.kt"]))

    def test_an_empty_change_skips_ios(self) -> None:
        self.assertFalse(ios_paths.affects_ios([]))

    def test_the_gate_reruns_ios_when_it_changes_itself(self) -> None:
        self.assertTrue(ios_paths.affects_ios(["scripts/ios_paths.py"]))
        self.assertTrue(ios_paths.affects_ios(["scripts/tests/test_ios_paths.py"]))


class WorkflowTest(unittest.TestCase):
    """The workflow must not keep a second copy of the path list, or the two can drift apart."""

    def setUp(self) -> None:
        self.workflow = (REPO_ROOT / ".github/workflows/ios.yml").read_text(encoding="utf-8")

    def test_the_workflow_has_no_paths_filter(self) -> None:
        self.assertNotIn("paths:", self.workflow)

    def test_the_workflow_calls_this_script(self) -> None:
        self.assertIn("scripts/ios_paths.py", self.workflow)

    def test_both_macos_jobs_wait_for_the_gate(self) -> None:
        self.assertEqual(self.workflow.count("needs: changes"), 2)
        self.assertEqual(self.workflow.count("if: needs.changes.outputs.ios == 'true'"), 2)


class DecideTest(unittest.TestCase):
    def test_manual_runs_always_build(self) -> None:
        self.assertTrue(ios_paths.decide("workflow_dispatch", None, None))

    def test_unknown_events_always_build(self) -> None:
        self.assertTrue(ios_paths.decide("merge_group", "a", "b"))

    def test_a_missing_or_zero_base_builds(self) -> None:
        self.assertTrue(ios_paths.decide("push", None, "abc"))
        self.assertTrue(ios_paths.decide("push", "0000000000000000000000000000000000000000", "abc"))
        self.assertTrue(ios_paths.decide("pull_request", "abc", None))

    def test_a_git_error_builds(self) -> None:
        error = subprocess.CalledProcessError(128, ["git"], stderr="bad revision")
        with mock.patch.object(ios_paths, "changed_paths", side_effect=error):
            self.assertTrue(ios_paths.decide("pull_request", "abc", "def"))

    def test_the_diff_decides_a_pull_request(self) -> None:
        with mock.patch.object(ios_paths, "changed_paths", return_value=["docs/x.md"]):
            self.assertFalse(ios_paths.decide("pull_request", "abc", "def"))
        with mock.patch.object(ios_paths, "changed_paths", return_value=["iosApp/x.swift"]):
            self.assertTrue(ios_paths.decide("push", "abc", "def"))


class GitDiffTest(unittest.TestCase):
    """Runs the real three-dot diff against a throwaway repository."""

    def git(self, *args: str) -> str:
        return subprocess.run(
            ["git", *args], cwd=self.repo, check=True, capture_output=True, text=True
        ).stdout.strip()

    def commit(self, path: str, message: str) -> str:
        target = Path(self.repo) / path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(message, encoding="utf-8")
        self.git("add", path)
        self.git("commit", "-q", "-m", message)
        return self.git("rev-parse", "HEAD")

    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.repo = self.tmp.name
        self.git("init", "-q", "-b", "main")
        self.git("config", "user.email", "test@example.com")
        self.git("config", "user.name", "Test")
        self.git("config", "commit.gpgsign", "false")
        self.base = self.commit("README.md", "start")
        self.cwd = os.getcwd()
        os.chdir(self.repo)

    def tearDown(self) -> None:
        os.chdir(self.cwd)
        self.tmp.cleanup()

    def test_only_the_branch_side_counts(self) -> None:
        self.git("checkout", "-q", "-b", "feature")
        head = self.commit("docs/notes.md", "docs")
        self.git("checkout", "-q", "main")
        main_tip = self.commit("iosApp/App.swift", "ios on main")
        self.assertEqual(ios_paths.changed_paths(main_tip, head), ["docs/notes.md"])
        self.assertFalse(ios_paths.decide("pull_request", main_tip, head))

    def test_an_ios_change_on_the_branch_builds(self) -> None:
        self.git("checkout", "-q", "-b", "feature")
        head = self.commit("app-ios/src/Foo.kt", "ios")
        self.assertTrue(ios_paths.decide("pull_request", self.base, head))

    def test_an_unknown_sha_builds(self) -> None:
        self.assertTrue(ios_paths.decide("push", "deadbeef" * 5, self.base))


class OutputTest(unittest.TestCase):
    def test_writes_github_output(self) -> None:
        with tempfile.NamedTemporaryFile("r", delete=False) as handle:
            path = handle.name
        try:
            with mock.patch.dict(os.environ, {"GITHUB_OUTPUT": path}), mock.patch("sys.stdout"):
                self.assertEqual(ios_paths.main(["--event", "workflow_dispatch"]), 0)
            self.assertEqual(Path(path).read_text(encoding="utf-8"), "ios=true\n")
        finally:
            os.unlink(path)


if __name__ == "__main__":
    unittest.main()
