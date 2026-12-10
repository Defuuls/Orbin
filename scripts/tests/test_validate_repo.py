from __future__ import annotations

import hashlib
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import validate_repo


class ValidateRepoTest(unittest.TestCase):
    def setUp(self) -> None:
        validate_repo.failures.clear()
        validate_repo.notes.clear()

    def tearDown(self) -> None:
        validate_repo.failures.clear()
        validate_repo.notes.clear()

    def test_privacy_hosts_requires_every_contacted_host_in_the_policy(self) -> None:
        sources = {
            "app/src/main/kotlin/Api.kt": 'val a = "https://api.tracker.io/v1"; val b = "https://boards.4chan.org/g/"',
            "iosApp/Orbin/Sync.swift": 'let u = "https://Sync.Example-Cloud.com/x"',
        }

        validate_repo.check_privacy_hosts(sources, "We contact `boards.4chan.org` only.")

        self.assertEqual(
            [
                "[privacy-hosts] api.tracker.io (in app/src/main/kotlin/Api.kt) is not listed in PRIVACY.md "
                "under 'Who the app talks to'",
                "[privacy-hosts] sync.example-cloud.com (in iosApp/Orbin/Sync.swift) is not listed in PRIVACY.md "
                "under 'Who the app talks to'",
            ],
            validate_repo.failures,
        )

    def test_native_networking_refuses_swift_that_fetches_or_browses_by_itself(self) -> None:
        sources = {
            "iosApp/Orbin/NativeReader/New.swift": (
                "import WebKit\n"
                "let task = URLSession.shared.dataTask(with: u)\n"
                "AsyncImage(url: u)\n"
                "let p = AVPlayer(url: u)\n"
                "let s = SFSafariViewController(url: u)\n"
                "UIApplication.shared.open(u)\n"
                "let d = try? Data(contentsOf: u)\n"
            ),
        }

        validate_repo.check_native_networking(sources)

        rules = [failure.split(" uses ")[1].split(" ")[0] for failure in validate_repo.failures]
        self.assertEqual(
            ["async-image", "contents-of-url", "open-url", "safari", "system-player-url", "url-session", "web-view"],
            rules,
        )

    def test_native_networking_ignores_comments_strings_tests_and_lookalike_names(self) -> None:
        sources = {
            "iosApp/Orbin/NativeReader/Doc.swift": (
                "/// Never URLSession or AsyncImage here.\n"
                "/* WKWebView */ let label = \"Open in Safari: SFSafariViewController\"\n"
                "func application(_ a: UIApplication, handleEventsForBackgroundURLSession id: String) {}\n"
                "NavigationLink(destination: Detail()) { Text(\"x\") }\n"
            ),
            "iosApp/OrbinUITests/Smoke.swift": "let task = URLSession.shared.dataTask(with: u)\n",
        }

        validate_repo.check_native_networking(sources)

        self.assertEqual([], validate_repo.failures)

    def test_native_networking_allowlist_counts_are_exact_and_stale_entries_fail(self) -> None:
        viewer = "iosApp/Orbin/NativeReader/NativeViewerControls.swift"
        sources = {
            viewer: "let a = AVPlayer(url: ready)\nlet b = AVPlayer(url: other)\n",
            "iosApp/Orbin/MediaConversion.swift": "// no longer reads the output\n",
            "iosApp/Orbin/CloudSync.swift": "let a = try? Data(contentsOf: x)\nlet b = try? Data(contentsOf: y)\n",
        }

        validate_repo.check_native_networking(sources)

        self.assertEqual(2, len(validate_repo.failures))
        self.assertIn(f"{viewer} uses system-player-url 2x, but 1x is allowed", validate_repo.failures[0])
        self.assertIn("MediaConversion.swift no longer uses system-player-url", validate_repo.failures[1])

    def test_native_networking_passes_on_the_current_tree(self) -> None:
        validate_repo.check_native_networking()

        self.assertEqual([], validate_repo.failures)

    def test_fixture_privacy_catches_what_points_at_a_person(self) -> None:
        files = {
            "provider/jschan/src/jvmTest/resources/fixtures/thread.json": (
                '{"postId": 1, "name": "Bob", "userId": "a1b2c3", "tripcode": "!abc", "email": "", '
                '"replies": [{"postId": 2, "name": "Anonymous", "userId": "000000", "ip": "10.1.2.3"}]}'
            ),
            "provider/vichan/src/jvmTest/resources/golden/comments.txt": "from 81.2.69.160, mail bob@mail.net\n",
        }

        validate_repo.check_fixture_privacy(files)

        self.assertEqual(
            [
                "[fixture-privacy] provider/jschan/src/jvmTest/resources/fixtures/thread.json: IP address 10.1.2.3 "
                "(use 192.0.2.x)",
                '[fixture-privacy] provider/jschan/src/jvmTest/resources/fixtures/thread.json: poster name "Bob" '
                '(use "Anonymous")',
                '[fixture-privacy] provider/jschan/src/jvmTest/resources/fixtures/thread.json: poster userId "a1b2c3" '
                '(use "000000")',
                "[fixture-privacy] provider/jschan/src/jvmTest/resources/fixtures/thread.json: tripcode (remove it)",
                "[fixture-privacy] provider/jschan/src/jvmTest/resources/fixtures/thread.json: ip (remove it)",
                "[fixture-privacy] provider/vichan/src/jvmTest/resources/golden/comments.txt: IP address 81.2.69.160 "
                "(use 192.0.2.x)",
                "[fixture-privacy] provider/vichan/src/jvmTest/resources/golden/comments.txt: email address "
                "bob@mail.net (use one at example.org)",
            ],
            validate_repo.failures,
        )

    def test_fixture_privacy_allows_placeholders_and_non_posts(self) -> None:
        files = {
            "provider/lynxchan/src/jvmTest/resources/fixtures/thread.json": (
                '{"threadId": 1, "name": "Anonymous", "id": "000000", "email": null, '
                '"posts": [{"postId": 2, "name": "", "id": ""}]}'
            ),
            # Boards are not posts: their names are board names.
            "provider/jschan/src/jvmTest/resources/fixtures/boards.json": '{"boards": [{"_id": "b", "name": "Random"}]}',
            "provider/vichan/src/jvmTest/resources/golden/comments.txt": (
                "v1.2.3 build 10.0.0, 192.0.2.7, 999.1.1.1, a@example.org, 1.2.3.4.5\n"
            ),
        }

        validate_repo.check_fixture_privacy(files)

        self.assertEqual([], validate_repo.failures)

    def test_fixture_privacy_reads_only_provider_test_resources(self) -> None:
        self.assertTrue(validate_repo.is_fixture("provider/jschan/src/jvmTest/resources/fixtures/thread.json"))
        self.assertTrue(validate_repo.is_fixture("provider/vichan/src/jvmTest/resources/golden/comments.txt"))
        self.assertFalse(validate_repo.is_fixture("provider/jschan/src/commonMain/resources/x.json"))
        self.assertFalse(validate_repo.is_fixture("app/src/test/resources/x.json"))
        self.assertFalse(validate_repo.is_fixture("provider/jschan/src/jvmTest/kotlin/X.kt"))

    def test_fixture_privacy_reports_broken_json(self) -> None:
        validate_repo.check_fixture_privacy({"provider/x/src/jvmTest/resources/a.json": "{"})

        self.assertEqual(1, len(validate_repo.failures))
        self.assertIn("a.json: not valid JSON", validate_repo.failures[0])

    def test_privacy_hosts_ignores_tests_tooling_and_placeholders(self) -> None:
        sources = {
            "app/src/test/kotlin/ApiTest.kt": '"https://only-in-a-test.io/"',
            "app-ios/src/androidHostTest/kotlin/T.kt": '"https://host-test-only.io/"',
            "scripts/run-orbin/src/Drive.kt": '"https://tooling-only.io/"',
            "core/testing/src/main/kotlin/Fakes.kt": '"https://fake-only.io/"',
            "app/src/main/kotlin/Docs.kt": '// https://www.apache.org/licenses "https://i.example.org/a" "https://x.invalid/"',
        }

        validate_repo.check_privacy_hosts(sources, "")

        self.assertEqual([], validate_repo.failures)

    MIRROR = "# comment\nhttps://mirror.example/maven2/\n"
    ROOT_BUILD = 'file("gradle/maven-central-mirror.txt")\nsystemProperty("robolectric.dependency.repo.url", m)'
    GOOD_SETTINGS = (
        'val m = file("gradle/maven-central-mirror.txt")\n'
        "repositories {\n"
        "    google()\n"
        '    maven(m) { name = "MavenCentralMirror" }\n'
        "    mavenCentral()\n"
        "}\n"
        "pluginManagement {\n"
        "    repositories {\n"
        '        maven(m) { name = "MavenCentralMirror" }\n'
        "        gradlePluginPortal()\n"
        "    }\n"
        "}\n"
    )

    def mirror_files(self, **overrides: str) -> dict[str, str]:
        files = {
            validate_repo.MIRROR_FILE: self.MIRROR,
            "settings.gradle.kts": self.GOOD_SETTINGS,
            "build-logic/settings.gradle.kts": self.GOOD_SETTINGS,
            "build.gradle.kts": self.ROOT_BUILD,
        }
        files.update(overrides)
        return files

    def test_maven_mirror_accepts_mirror_before_central_everywhere(self) -> None:
        validate_repo.check_maven_mirror(self.mirror_files())

        self.assertEqual([], validate_repo.failures)

    def test_maven_mirror_rejects_mirror_listed_after_central(self) -> None:
        after = self.GOOD_SETTINGS.replace(
            '    maven(m) { name = "MavenCentralMirror" }\n    mavenCentral()\n',
            '    mavenCentral()\n    maven(m) { name = "MavenCentralMirror" }\n',
        )

        validate_repo.check_maven_mirror(self.mirror_files(**{"build-logic/settings.gradle.kts": after}))

        self.assertEqual(
            ["[maven-mirror] build-logic/settings.gradle.kts:2 lists Maven Central or the plugin portal without the mirror before it"],
            validate_repo.failures,
        )

    def test_maven_mirror_rejects_a_repository_block_without_the_mirror(self) -> None:
        settings = self.GOOD_SETTINGS + "pluginManagement {\n    repositories {\n        mavenCentral()\n    }\n}\n"

        validate_repo.check_maven_mirror(self.mirror_files(**{"settings.gradle.kts": settings}))

        self.assertEqual(
            ["[maven-mirror] settings.gradle.kts:14 lists Maven Central or the plugin portal without the mirror before it"],
            validate_repo.failures,
        )

    def test_maven_mirror_requires_plugin_repositories(self) -> None:
        # build-logic once had none, so its kotlin-dsl plugin still came from the plugin portal.
        without = self.GOOD_SETTINGS[: self.GOOD_SETTINGS.index("pluginManagement")]

        validate_repo.check_maven_mirror(self.mirror_files(**{"build-logic/settings.gradle.kts": without}))

        self.assertEqual(
            ["[maven-mirror] build-logic/settings.gradle.kts has no pluginManagement repositories listing the mirror"],
            validate_repo.failures,
        )

    def test_maven_mirror_must_precede_the_plugin_portal(self) -> None:
        settings = self.GOOD_SETTINGS.replace(
            '        maven(m) { name = "MavenCentralMirror" }\n        gradlePluginPortal()\n',
            '        gradlePluginPortal()\n        maven(m) { name = "MavenCentralMirror" }\n',
        )

        validate_repo.check_maven_mirror(self.mirror_files(**{"settings.gradle.kts": settings}))

        self.assertEqual(
            ["[maven-mirror] settings.gradle.kts:8 lists Maven Central or the plugin portal without the mirror before it"],
            validate_repo.failures,
        )

    MIRROR_ORDER_FAILURE = (
        "[maven-mirror] settings.gradle.kts:8 lists Maven Central or the plugin portal without the mirror before it"
    )

    def settings_with_exclusive_portal(self, filter_body: str | None) -> str:
        """Plugin repositories: exclusiveContent, then the mirror, then the general portal."""
        lines = [
            "        exclusiveContent {\n",
            "            forRepository { gradlePluginPortal() }\n",
        ]
        if filter_body is not None:
            lines.append("            filter {\n")
            lines.append(filter_body)
            lines.append("            }\n")
        lines.append('        maven(m) { name = "MavenCentralMirror" }\n')
        lines.append("        gradlePluginPortal()\n")
        return self.GOOD_SETTINGS.replace(
            '        maven(m) { name = "MavenCentralMirror" }\n        gradlePluginPortal()\n',
            "".join(lines),
        )

    def test_maven_mirror_allows_an_exclusive_portal_before_the_mirror(self) -> None:
        # includeGroup("...") is an exact group, so that portal is not a Maven Central fallback
        # and may precede the mirror. The general portal still follows it.
        exclusive = self.settings_with_exclusive_portal('                includeGroup("org.example.portal-only")\n')

        validate_repo.check_maven_mirror(
            self.mirror_files(**{"settings.gradle.kts": exclusive, "build-logic/settings.gradle.kts": exclusive})
        )

        self.assertEqual([], validate_repo.failures)

    def test_maven_mirror_allows_an_exclusive_module_before_the_mirror(self) -> None:
        settings = self.settings_with_exclusive_portal(
            '                includeModule("org.example", "portal-only")\n'
        )

        validate_repo.check_maven_mirror(self.mirror_files(**{"settings.gradle.kts": settings}))

        self.assertEqual([], validate_repo.failures)

    def test_maven_mirror_rejects_exclusive_content_without_a_filter(self) -> None:
        settings = self.settings_with_exclusive_portal(None)

        validate_repo.check_maven_mirror(self.mirror_files(**{"settings.gradle.kts": settings}))

        self.assertEqual([self.MIRROR_ORDER_FAILURE], validate_repo.failures)

    def test_maven_mirror_rejects_exclusive_content_with_an_empty_filter(self) -> None:
        settings = self.settings_with_exclusive_portal("")

        validate_repo.check_maven_mirror(self.mirror_files(**{"settings.gradle.kts": settings}))

        self.assertEqual([self.MIRROR_ORDER_FAILURE], validate_repo.failures)

    def test_maven_mirror_rejects_exclusive_content_with_a_catch_all_regex(self) -> None:
        settings = self.settings_with_exclusive_portal('                includeGroupByRegex(".*")\n')

        validate_repo.check_maven_mirror(self.mirror_files(**{"settings.gradle.kts": settings}))

        self.assertEqual([self.MIRROR_ORDER_FAILURE], validate_repo.failures)

    def test_maven_mirror_rejects_exclusive_content_with_a_wildcard_or_broad_prefix(self) -> None:
        for filter_body in (
            '                includeGroup("org.*")\n',
            '                includeGroup("")\n',
            '                includeModule("org.example", "")\n',
            '                includeModuleByRegex(".*", ".*")\n',
            '                includeGroupAndSubgroups("")\n',
            '                includeGroupAndSubgroups("org")\n',
            '                includeGroupAndSubgroups("com")\n',
            '                includeGroup("org.example.portal-only")\n                includeGroupByRegex(".*")\n',
        ):
            with self.subTest(filter_body=filter_body):
                validate_repo.failures.clear()
                settings = self.settings_with_exclusive_portal(filter_body)
                validate_repo.check_maven_mirror(self.mirror_files(**{"settings.gradle.kts": settings}))
                self.assertEqual([self.MIRROR_ORDER_FAILURE], validate_repo.failures)

    def test_maven_mirror_exclusive_content_does_not_hide_a_portal_before_the_mirror(self) -> None:
        hidden = self.GOOD_SETTINGS.replace(
            '        maven(m) { name = "MavenCentralMirror" }\n        gradlePluginPortal()\n',
            "        exclusiveContent {\n"
            "            forRepository { gradlePluginPortal() }\n"
            "        }\n"
            "        gradlePluginPortal()\n"
            '        maven(m) { name = "MavenCentralMirror" }\n',
        )

        validate_repo.check_maven_mirror(self.mirror_files(**{"settings.gradle.kts": hidden}))

        self.assertEqual(
            ["[maven-mirror] settings.gradle.kts:8 lists Maven Central or the plugin portal without the mirror before it"],
            validate_repo.failures,
        )

    def test_maven_mirror_sees_past_nested_blocks(self) -> None:
        # The plugin repositories nest `google { content { ... } }`; a shortcut match ending at the
        # first closing brace would end the block there and never see the misplaced mirror.
        nested = (
            'val m = file("gradle/maven-central-mirror.txt")\n'
            "pluginManagement {\n"
            "    repositories {\n"
            "        google {\n"
            "            content {\n"
            '                includeGroupByRegex("androidx.*")\n'
            "            }\n"
            "        }\n"
            "        mavenCentral()\n"
            '        maven(m) { name = "MavenCentralMirror" }\n'
            "    }\n"
            "}\n"
        )

        validate_repo.check_maven_mirror(self.mirror_files(**{"settings.gradle.kts": nested}))

        self.assertEqual(
            ["[maven-mirror] settings.gradle.kts:3 lists Maven Central or the plugin portal without the mirror before it"],
            validate_repo.failures,
        )

    def test_maven_mirror_requires_one_https_url_and_robolectric_wiring(self) -> None:
        validate_repo.check_maven_mirror(
            self.mirror_files(**{validate_repo.MIRROR_FILE: "http://a/\nhttp://b/\n", "build.gradle.kts": ""})
        )

        self.assertEqual(
            [
                "[maven-mirror] gradle/maven-central-mirror.txt must hold exactly one https:// URL",
                "[maven-mirror] build.gradle.kts does not point Robolectric's downloads at the mirror",
            ],
            validate_repo.failures,
        )

    def test_maven_mirror_passes_for_the_repository_as_it_is(self) -> None:
        validate_repo.check_maven_mirror()

        self.assertEqual([], validate_repo.failures)

    MIRROR_FIXTURES = Path(__file__).resolve().parent / "mirror_fixtures"
    # QA's settings fixtures insert into the root pluginManagement repositories block, which opens on line 7.
    FIXTURE_MIRROR_ORDER_FAILURE = (
        "[maven-mirror] settings.gradle.kts:7 lists Maven Central or the plugin portal without the mirror before it"
    )

    def check_mirror_fixture(self, case: str) -> None:
        folder = self.MIRROR_FIXTURES / case
        validate_repo.check_maven_mirror(
            self.mirror_files(
                **{
                    "settings.gradle.kts": (folder / "settings.gradle.kts").read_text(),
                    "build-logic/settings.gradle.kts": (folder / "build-logic-settings.gradle.kts").read_text(),
                }
            )
        )

    def test_maven_mirror_accepts_raw_strings_char_literals_and_nested_comments(self) -> None:
        # Triple-quoted literals, braces inside strings and char literals, and nested block comments
        # are still a specific exclusive filter. QA cases E06, G02, G03, and G06.
        for case in ("E06", "G02", "G03", "G06"):
            with self.subTest(case=case):
                validate_repo.failures.clear()
                self.check_mirror_fixture(case)
                self.assertEqual([], validate_repo.failures)

    def test_maven_mirror_rejects_interpolation_and_decoded_star_escapes(self) -> None:
        # `$all`, `${all}`, and `\u002E\u002A` (which decodes to `.*`) are not specific literals.
        # QA cases E08, E09, and E12.
        for case in ("E08", "E09", "E12"):
            with self.subTest(case=case):
                validate_repo.failures.clear()
                self.check_mirror_fixture(case)
                self.assertEqual([self.FIXTURE_MIRROR_ORDER_FAILURE], validate_repo.failures)

    def test_maven_mirror_sees_a_portal_past_strings_and_comments(self) -> None:
        # A `}` inside a raw string, a character literal, or a line comment does not end the
        # repositories block, and a mirror name inside a raw string is not the mirror. QA cases G01, G04, and G05.
        for case in ("G01", "G04", "G05"):
            with self.subTest(case=case):
                validate_repo.failures.clear()
                self.check_mirror_fixture(case)
                self.assertEqual([self.FIXTURE_MIRROR_ORDER_FAILURE], validate_repo.failures)

    def test_maven_mirror_sees_a_portal_after_quote_runs_and_backtick_identifiers(self) -> None:
        # A raw string consumes every quote in its closing run, and an ordinary string or
        # character literal stops at a newline. A backtick identifier is not a string, so a
        # quote inside it cannot hide a portal placed before the mirror.
        for case in ("G08", "G09", "G10", "G11", "G12"):
            with self.subTest(case=case):
                validate_repo.failures.clear()
                self.check_mirror_fixture(case)
                self.assertEqual([self.FIXTURE_MIRROR_ORDER_FAILURE], validate_repo.failures)

    def test_maven_mirror_accepts_a_raw_include_whose_closing_run_has_extra_quotes(self) -> None:
        # """org.example"""" is the literal org.example" (the quote before the closing three).
        # It is still one specific group, so the exclusive portal may precede the mirror.
        filter_body = "                includeGroup(" + '"""' + "org.example" + '"' * 4 + ")\n"
        settings = self.settings_with_exclusive_portal(filter_body)

        validate_repo.check_maven_mirror(self.mirror_files(**{"settings.gradle.kts": settings}))

        self.assertEqual([], validate_repo.failures)

    def test_kotlin_boolean_direct_return_must_not_use_bool_value(self) -> None:
        validate_repo.check_kotlin_boolean_bool_value(
            {
                "shared/src/commonMain/kotlin/Flags.kt": "fun redesignFeedEnabled(): Boolean = true\n",
                "iosApp/Orbin/App.swift": "let on = redesignFeedEnabled().boolValue\n",
            }
        )
        self.assertEqual(len(validate_repo.failures), 1)
        self.assertIn("redesignFeedEnabled().boolValue", validate_repo.failures[0])
        self.assertIn("Swift Bool", validate_repo.failures[0])

    def test_kotlin_boolean_callback_parameter_may_use_bool_value(self) -> None:
        validate_repo.check_kotlin_boolean_bool_value(
            {
                "app-ios/src/iosMain/kotlin/Bridge.kt": "fun load(onUpdate: (Boolean) -> Unit) {}\n",
                "iosApp/Orbin/App.swift": "let loadingValue = loading.boolValue\n",
            }
        )
        self.assertEqual(validate_repo.failures, [])

    def test_kotlin_boolean_suspend_result_may_use_bool_value(self) -> None:
        validate_repo.check_kotlin_boolean_bool_value(
            {
                "shared/src/commonMain/kotlin/Flags.kt": "suspend fun redesignFeedEnabled(): Boolean = true\n",
                "iosApp/Orbin/App.swift": "let on = (try await redesignFeedEnabled()).boolValue\n",
            }
        )
        self.assertEqual(validate_repo.failures, [])

    def test_kotlin_boolean_passes_for_the_repository_as_it_is(self) -> None:
        validate_repo.check_kotlin_boolean_bool_value()
        self.assertEqual(validate_repo.failures, [])

    def test_privacy_hosts_passes_for_the_repository_as_it_is(self) -> None:
        validate_repo.check_privacy_hosts()

        self.assertEqual([], validate_repo.failures)

    def test_tracked_hygiene_flags_files_not_on_the_allowlist(self) -> None:
        tracked_files = "\n".join(
            [
                "README.md",
                "scripts/run-orbin/README.md",
                "scripts/run-orbin/NOTES.md",
                "NOTES.md",
                ".scratch/settings.json",
                "scripts/__pycache__/foo.pyc",
            ]
        )
        with mock.patch("subprocess.check_output", return_value=tracked_files):
            validate_repo.check_tracked_hygiene()

        self.assertEqual(
            validate_repo.failures,
            [
                "[hygiene] tracked file not on the allowlist: scripts/run-orbin/NOTES.md",
                "[hygiene] tracked file not on the allowlist: NOTES.md",
                "[hygiene] tracked file not on the allowlist: .scratch/settings.json",
                "[hygiene] tracked Python bytecode artifact: scripts/__pycache__/foo.pyc",
            ],
        )

    def test_tracked_hygiene_allows_clean_tree(self) -> None:
        tracked_files = "\n".join(
            [
                ".gitignore",
                "README.md",
                "docs/design-system/IMPLEMENTATION.md",
                "scripts/run-orbin/README.md",
                "scripts/validate_repo.py",
            ]
        )
        with mock.patch("subprocess.check_output", return_value=tracked_files):
            validate_repo.check_tracked_hygiene()

        self.assertEqual(validate_repo.failures, [])

    def test_tracked_hygiene_passes_for_the_repository_as_it_is(self) -> None:
        validate_repo.check_tracked_hygiene()

        self.assertEqual(validate_repo.failures, [])

    def check_workflow_options(self, content: str) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            workflows = root / ".github/workflows"
            workflows.mkdir(parents=True)
            (workflows / "benchmark.yml").write_text(content, encoding="utf-8")
            with mock.patch.object(validate_repo, "ROOT", root):
                validate_repo.check_emulator_options()

    def test_emulator_serial_console_conflict_is_rejected(self) -> None:
        for options in (
            "-no-window -show-kernel -logcat '*:E'",
            '"-no-window -logcat \'*:E\' -show-kernel"',
        ):
            with self.subTest(options=options):
                validate_repo.failures.clear()
                self.check_workflow_options(f"          emulator-options: {options}\n")
                self.assertEqual(len(validate_repo.failures), 1)
                self.assertIn("benchmark.yml:1", validate_repo.failures[0])
                self.assertIn("-show-kernel", validate_repo.failures[0])
                self.assertIn("-logcat", validate_repo.failures[0])

    def test_each_emulator_diagnostic_option_is_safe_alone(self) -> None:
        for options in ("-no-window -show-kernel", "-no-window -logcat '*:E'", "-no-window"):
            with self.subTest(options=options):
                self.check_workflow_options(f"          emulator-options: {options}\n")
                self.assertEqual(validate_repo.failures, [])

    def test_emulator_flags_in_separate_steps_do_not_conflict(self) -> None:
        self.check_workflow_options(
            "      - with:\n"
            "          emulator-options: -show-kernel\n"
            "      - with:\n"
            "          emulator-options: -logcat '*:E'\n"
        )
        self.assertEqual(validate_repo.failures, [])

    def test_emulator_option_comments_are_not_arguments(self) -> None:
        self.check_workflow_options("          emulator-options: -show-kernel # -logcat is an alternative\n")
        self.assertEqual(validate_repo.failures, [])

    def test_repository_emulator_options_have_no_serial_console_conflict(self) -> None:
        validate_repo.check_emulator_options()
        self.assertEqual(validate_repo.failures, [])

    def test_image_refs_resolve_with_exact_case(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            assets = root / "docs" / "assets"
            assets.mkdir(parents=True)
            (assets / "Hero.png").write_bytes(b"png")
            (root / "README.md").write_text("placeholder\n", encoding="utf-8")

            ok = "![Hero](docs/assets/Hero.png)\n<img src=\"docs/assets/Hero.png\" alt=\"Hero\">\n"
            self.assertEqual([], validate_repo.image_reference_errors("README.md", ok, root))

            wrong_case = "![Hero](docs/assets/hero.png)\n"
            errors = validate_repo.image_reference_errors("README.md", wrong_case, root)
            self.assertEqual(["README.md:1 -> docs/assets/hero.png does not resolve to a file"], errors)

            missing = "![Gone](docs/assets/missing.png)\n"
            errors = validate_repo.image_reference_errors("README.md", missing, root)
            self.assertEqual(["README.md:1 -> docs/assets/missing.png does not resolve to a file"], errors)

            prose = "The file docs/assets/hero.png is mentioned, but not as an image.\n"
            self.assertEqual([], validate_repo.image_reference_errors("README.md", prose, root))

    def test_site_image_src_resolves_through_the_copied_asset(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            site = root / "site"
            site.mkdir()
            assets = root / "docs" / "assets"
            assets.mkdir(parents=True)
            (assets / "Thread.png").write_bytes(b"png")
            (site / "index.html").write_text("<img src=\"assets/Thread.png\" alt=\"Thread\">\n", encoding="utf-8")
            published = {"assets/Thread.png": "docs/assets/Thread.png"}

            self.assertEqual(
                [],
                validate_repo.image_reference_errors("site/index.html", (site / "index.html").read_text(), root, published),
            )

            wrong = "<img src=\"assets/thread.png\" width=\"1200\" height=\"760\" alt=\"Thread\">\n"
            errors = validate_repo.image_reference_errors("site/index.html", wrong, root, published)
            self.assertEqual(["site/index.html:1 -> assets/thread.png does not resolve to a file"], errors)

    def _gallery_root(self, tmp: str, goldens: tuple[str, ...]) -> Path:
        root = Path(tmp)
        (root / "docs" / "design-system").mkdir(parents=True)
        screenshots = root / "ui" / "src" / "androidHostTest" / "screenshots"
        screenshots.mkdir(parents=True)
        for name in goldens:
            (screenshots / name).write_bytes(b"png")
        return root

    def test_design_gallery_that_shows_every_golden_passes(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = self._gallery_root(tmp, ("root_dark.png", "root_light.png"))
            text = (
                "| Root | ![root dark](../../ui/src/androidHostTest/screenshots/root_dark.png) |\n"
                '<img src="../../ui/src/androidHostTest/screenshots/root_light.png" alt="root light">\n'
            )

            self.assertEqual([], validate_repo.design_gallery_errors(text, root))

    def test_design_gallery_names_a_golden_it_does_not_show(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = self._gallery_root(tmp, ("root_dark.png", "root_light.png", "zz_new.png"))
            text = "![root dark](../../ui/src/androidHostTest/screenshots/root_dark.png)\n"
            prose = "The light golden is root_light.png, named but not shown.\n"

            self.assertEqual(
                [
                    "docs/design-system/gallery.md does not show ui/src/androidHostTest/screenshots/root_light.png",
                    "docs/design-system/gallery.md does not show ui/src/androidHostTest/screenshots/zz_new.png",
                ],
                validate_repo.design_gallery_errors(text + prose, root),
            )

    def test_design_gallery_reports_a_broken_or_wrong_case_image(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = self._gallery_root(tmp, ("root_dark.png",))
            text = (
                "![root dark](../../ui/src/androidHostTest/screenshots/root_dark.png)\n"
                "![renamed](../../ui/src/androidHostTest/screenshots/root_gone.png)\n"
                "![case](../../ui/src/androidHostTest/screenshots/Root_Dark.png)\n"
            )

            self.assertEqual(
                [
                    "docs/design-system/gallery.md:2 -> ../../ui/src/androidHostTest/screenshots/root_gone.png "
                    "does not resolve to a file",
                    "docs/design-system/gallery.md:3 -> ../../ui/src/androidHostTest/screenshots/Root_Dark.png "
                    "does not resolve to a file",
                ],
                validate_repo.design_gallery_errors(text, root),
            )

    def test_design_gallery_fails_when_the_goldens_are_missing(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = self._gallery_root(tmp, ())

            self.assertEqual(
                ["ui/src/androidHostTest/screenshots has no PNG goldens"],
                validate_repo.design_gallery_errors("", root),
            )

    def test_design_gallery_ignores_goldens_outside_the_redesign_folder(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = self._gallery_root(tmp, ("root_dark.png",))
            older = root / "ui-next" / "src" / "test" / "screenshots"
            older.mkdir(parents=True)
            (older / "old_feed.png").write_bytes(b"png")
            text = "![root dark](../../ui/src/androidHostTest/screenshots/root_dark.png)\n"

            self.assertEqual([], validate_repo.design_gallery_errors(text, root))

    def test_repository_design_gallery_shows_every_golden(self) -> None:
        validate_repo.check_design_gallery()
        self.assertEqual([], validate_repo.failures)

    def test_repository_images_resolve(self) -> None:
        validate_repo.check_image_references()
        validate_repo.check_marketing_hashes()
        self.assertEqual([], validate_repo.failures)

    def test_reference_style_and_unquoted_src_resolve(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            assets = root / "docs" / "assets"
            assets.mkdir(parents=True)
            (assets / "Hero.png").write_bytes(b"png")
            (root / "README.md").write_text("placeholder\n", encoding="utf-8")
            reference = "![Hero][hero]\n\n[hero]: docs/assets/Hero.png\n"
            self.assertEqual([], validate_repo.image_reference_errors("README.md", reference, root))
            self.assertEqual(
                [],
                validate_repo.missing_shown_images("README.md", reference, ("docs/assets/Hero.png",)),
            )
            collapsed = "![Hero][]\n\n[Hero]: docs/assets/Hero.png\n"
            self.assertEqual([], validate_repo.image_reference_errors("README.md", collapsed, root))
            unquoted = "<img src=docs/assets/Hero.png width=1200 height=720 alt=Hero>\n"
            self.assertEqual([], validate_repo.image_reference_errors("README.md", unquoted, root))
            self.assertEqual(
                [],
                validate_repo.missing_shown_images("README.md", unquoted, ("docs/assets/Hero.png",)),
            )

    def test_deleting_the_readme_hero_or_site_images_fails(self) -> None:
        readme = validate_repo.read("README.md")
        without_hero = "\n".join(
            line for line in readme.splitlines() if "orbin-hero-screenshot.png" not in line
        )
        self.assertEqual(
            ["README.md does not show docs/assets/orbin-hero-screenshot.png"],
            validate_repo.missing_shown_images(
                "README.md", without_hero, validate_repo.REQUIRED_IMAGES["README.md"]
            ),
        )
        prose = "See docs/assets/orbin-hero-screenshot.png in the notes.\n"
        self.assertEqual(
            ["README.md does not show docs/assets/orbin-hero-screenshot.png"],
            validate_repo.missing_shown_images("README.md", prose, validate_repo.REQUIRED_IMAGES["README.md"]),
        )

        page = validate_repo.read("site/index.html")
        without_images = "\n".join(line for line in page.splitlines() if "<img" not in line)
        self.assertEqual(
            [
                "site/index.html does not show assets/orbin-hero-screenshot.png",
                "site/index.html does not show assets/orbin-thread-screenshot.png",
            ],
            validate_repo.missing_shown_images(
                "site/index.html", without_images, validate_repo.REQUIRED_IMAGES["site/index.html"]
            ),
        )

    def test_marketing_hash_must_match_the_approved_bytes(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            image = "docs/assets/orbin-hero-screenshot.png"
            path = root / image
            path.parent.mkdir(parents=True)
            path.write_bytes(b"approved")
            digest = hashlib.sha256(b"approved").hexdigest()
            recorded = f"- `{image}` sha256 `{digest}`\n"
            self.assertEqual([], validate_repo.marketing_hash_errors(recorded, root, (image,)))
            wrong = recorded.replace(digest, "0" * 64)
            self.assertIn("sha256 is", validate_repo.marketing_hash_errors(wrong, root, (image,))[0])
            self.assertIn(
                "does not record a sha256",
                validate_repo.marketing_hash_errors("no hashes here\n", root, (image,))[0],
            )


if __name__ == "__main__":
    unittest.main()
