#!/usr/bin/env python3
"""Repository consistency checks.

Run: python3 scripts/validate_repo.py [--fix-links]
"""

from __future__ import annotations

import argparse
import json
import re
import shlex
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BASE_URL = "https://github.com/Defuuls/Orbin"
MARKETING_IMAGES = (
    "docs/assets/orbin-hero-screenshot.png",
    "docs/assets/orbin-thread-screenshot.png",
)

failures: list[str] = []
notes: list[str] = []


def fail(check: str, message: str) -> None:
    failures.append(f"[{check}] {message}")


def git_tags() -> set[str]:
    try:
        out = subprocess.check_output(["git", "tag"], cwd=ROOT, text=True)
    except subprocess.CalledProcessError:
        return set()
    return set(out.split())


def read(rel: str) -> str:
    return (ROOT / rel).read_text(encoding="utf-8")


def gradle_version() -> tuple[str, str]:
    text = read("gradle.properties")
    code = re.search(r"^orbin\.versionCode=(\d+)$", text, re.M)
    name = re.search(r"^orbin\.versionName=(.+)$", text, re.M)
    if not code or not name:
        fail("version", "gradle.properties is missing orbin.versionCode/orbin.versionName")
        return ("", "")
    return (code.group(1), name.group(1).strip())


def tag_for(version: str, tags: set[str]) -> str | None:
    for candidate in (f"v{version}", "v" + version.replace(" ", "-")):
        if candidate in tags:
            return candidate
    return None


def check_version_consistency(version_name: str) -> None:
    number = version_name.split("-", 1)[0]
    codename_slug = version_name.split("-", 1)[1] if "-" in version_name else ""
    codename = codename_slug.replace("-", " ")

    readme = read("README.md")
    if f"releases/tag/v{version_name}" not in readme:
        fail("version", f"README.md current-release link does not point at v{version_name}")
    if codename and f"[{number} — {codename}]" not in readme:
        fail("version", f"README.md current-release label is not '{number} — {codename}'")
    # The highlight is optional, but one naming an old release is how the README
    # came to advertise "What's new in 128" beside a current release of 139.
    highlight = re.search(r"^\*\*What's new in ([^:\n]*):\*\*", readme, re.M)
    if highlight and highlight.group(1).strip() != number:
        fail(
            "version",
            f"README.md says \"What's new in {highlight.group(1).strip()}\" but the current release is {number}; "
            "set 'highlight' in release/next.toml, or drop the line",
        )

    home = read("docs/wiki/Home.md")
    if codename and f"**v{number} — {codename}**" not in home:
        fail("version", f"docs/wiki/Home.md current-release row is not 'v{number} — {codename}'")

    changelog = read("CHANGELOG.md")
    if not re.search(rf"^## \[{re.escape(version_name)}\] - \d{{4}}-\d{{2}}-\d{{2}}$", changelog, re.M):
        fail("version", f"CHANGELOG.md has no dated '## [{version_name}]' heading")
        return

    section = re.split(
        r"^## \[", changelog.split(f"## [{version_name}] - ", 1)[1], maxsplit=1, flags=re.M
    )[0]
    if not re.search(r"^- ", section, re.M):
        fail("version", f"CHANGELOG.md's '{version_name}' section has no entries")


def changelog_parts() -> tuple[list[str], dict[str, str], str]:
    text = read("CHANGELOG.md")
    headings = [h for h in re.findall(r"^## \[([^\]]+)\]", text, re.M) if h != "Unreleased"]
    refs = dict(re.findall(r"^\[([^\]]+)\]:\s*(.+?)\s*$", text, re.M))
    return headings, refs, text


def check_changelog_links(tags: set[str], fix: bool) -> None:
    headings, refs, text = changelog_parts()

    duplicates = {h for h in headings if headings.count(h) > 1}
    if duplicates:
        fail("changelog", f"duplicate version headings: {sorted(duplicates)}")

    missing = [h for h in headings if h not in refs]
    if missing and not fix:
        fail("changelog", f"{len(missing)} heading(s) with no link ref: {missing[:8]}")

    if not tags:
        notes.append("skipping tag-existence checks — no tags in this checkout")
        return

    pending = {f"v{headings[0]}", "v" + headings[0].replace(" ", "-")} if headings else set()
    unknown: list[str] = []
    for name, url in refs.items():
        compare = re.search(r"/compare/(.+?)\.\.\.(.+)$", url)
        release = re.search(r"/releases/tag/(.+)$", url)
        parts = list(compare.groups()) if compare else ([release.group(1)] if release else [])
        for part in parts:
            if part == "HEAD" or part in tags:
                continue
            if part in pending:
                notes.append(f"[{name}] points at {part}, not tagged yet (the release being prepared)")
                continue
            unknown.append(f"[{name}] -> {part}")
    if unknown:
        fail("changelog", f"link ref(s) pointing at non-existent tags: {unknown}")

    if fix and missing:
        _backfill_refs(headings, refs, text, tags)


def _backfill_refs(headings: list[str], refs: dict[str, str], text: str, tags: set[str]) -> None:
    lines = [f"[Unreleased]: {refs['Unreleased']}"] if "Unreleased" in refs else []
    for index, heading in enumerate(headings):
        if heading in refs:
            lines.append(f"[{heading}]: {refs[heading]}")
            continue
        current = tag_for(heading, tags)
        previous = tag_for(headings[index + 1], tags) if index + 1 < len(headings) else None
        if current and previous:
            url = f"{BASE_URL}/compare/{previous}...{current}"
        elif current:
            url = f"{BASE_URL}/releases/tag/{current}"
        else:
            continue
        lines.append(f"[{heading}]: {url}")

    body = text.rstrip("\n").split("\n")
    cut = len(body)
    ref_re = re.compile(r"^\[([^\]]+)\]:\s*(.+?)\s*$")
    while cut > 0 and (ref_re.match(body[cut - 1]) or body[cut - 1].strip() == ""):
        cut -= 1
    (ROOT / "CHANGELOG.md").write_text("\n".join(body[:cut] + [""] + lines) + "\n", encoding="utf-8")
    print(f"fixed: rewrote {len(lines)} CHANGELOG link refs")


def check_relative_links() -> None:
    link_re = re.compile(r"\[([^\]]*)\]\(([^)\s]+)(?:\s+\"[^\"]*\")?\)")
    tracked = subprocess.check_output(["git", "ls-files", "*.md"], cwd=ROOT, text=True).split()
    for rel in tracked:
        path = ROOT / rel
        for number, line in enumerate(path.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            for _, target in link_re.findall(line):
                if target.startswith(("http://", "https://", "mailto:", "#")):
                    continue
                target = target.split("#")[0]
                if target and not (path.parent / target).resolve().exists():
                    fail("links", f"{rel}:{number} -> {target} does not exist")


def check_release_tooling() -> None:
    """Keep the manifest-driven cutter honest about every synchronized release artifact."""
    for required in ("scripts/prepare_release.py", ".github/workflows/cut-release.yml"):
        if not (ROOT / required).exists():
            fail("release-tooling", f"{required} is missing; the release cutter is incomplete")
            return

    script = read("scripts/prepare_release.py")
    if "app/build.gradle.kts" in script:
        fail("release-tooling", "prepare_release.py still acts on app/build.gradle.kts; the version lives in gradle.properties")
    for expected in ("orbin.versionCode", "orbin.versionName", "gradle.properties", "CHANGELOG.md"):
        if expected not in script:
            fail("release-tooling", f"prepare_release.py never references {expected}")
    for doc in ("README.md", "docs/wiki/Home.md"):
        if doc not in script:
            fail("release-tooling", f"prepare_release.py does not update {doc}")
    if "What's new in" not in script:
        fail("release-tooling", "prepare_release.py no longer maintains the README release highlight")
    site_builder = read("scripts/build_site.py")
    readme = read("README.md")
    page = read("site/index.html")
    for image in MARKETING_IMAGES:
        name = Path(image).name
        if not (ROOT / image).is_file():
            fail("release-tooling", f"{image} is missing")
        if image not in script:
            fail("release-tooling", f"prepare_release.py does not reference {image}")
        if name not in site_builder:
            fail("release-tooling", f"build_site.py does not publish {name}")
        if name not in page:
            fail("release-tooling", f"site/index.html does not show {name}")
    if "docs/assets/orbin-hero-screenshot.png" not in readme:
        fail("release-tooling", "README.md does not show docs/assets/orbin-hero-screenshot.png")

    workflow = read(".github/workflows/cut-release.yml")
    code = "\n".join(line for line in workflow.splitlines() if not line.lstrip().startswith("#"))
    for expected in ("release/next.toml", "scripts/prepare_release.py", "scripts/validate_repo.py", "release.yml"):
        if expected not in code:
            fail("release-tooling", f"cut-release.yml never references {expected}")
    for image in MARKETING_IMAGES:
        if image not in code:
            fail("release-tooling", f"cut-release.yml never references {image}")

    stale = sorted(p.name for p in (ROOT / ".github/workflows").glob("cut-[0-9]*.yml"))
    if stale:
        fail("release-tooling", f"per-release cutter workflow(s) present, use release/next.toml instead: {stale}")


# Top-level hidden files and directories the repository already ships.
ALLOWED_TOP_LEVEL_DOTS = frozenset({
    ".codespellrc",
    ".editorconfig",
    ".github",
    ".gitignore",
})
# Top-level markdown files the repository already ships.
ALLOWED_TOP_LEVEL_MARKDOWN = frozenset({
    "CHANGELOG.md",
    "CONTRIBUTING.md",
    "PRIVACY.md",
    "README.md",
    "SECURITY.md",
})
# All-caps markdown names already used in the tree. A tracked file whose
# basename is only uppercase letters, digits, underscores or hyphens plus
# ".md", and is not in this set, is treated as an unlisted instruction file.
ALLOWED_CAPS_MARKDOWN = frozenset({
    "CHANGELOG.md",
    "CONTRIBUTING.md",
    "IMPLEMENTATION.md",
    "PRIVACY.md",
    "README.md",
    "SECURITY.md",
})
CAPS_MARKDOWN = re.compile(r"^[A-Z0-9_-]+\.md$")


def check_tracked_hygiene() -> None:
    tracked = subprocess.check_output(["git", "ls-files"], cwd=ROOT, text=True).splitlines()
    for rel in tracked:
        if "__pycache__/" in rel or rel.endswith((".pyc", ".pyo")):
            fail("hygiene", f"tracked Python bytecode artifact: {rel}")
            continue
        parts = Path(rel).parts
        top = parts[0]
        name = parts[-1]
        if top.startswith(".") and top not in ALLOWED_TOP_LEVEL_DOTS:
            fail("hygiene", f"tracked file not on the allowlist: {rel}")
            continue
        if len(parts) == 1 and name.endswith(".md") and name not in ALLOWED_TOP_LEVEL_MARKDOWN:
            fail("hygiene", f"tracked file not on the allowlist: {rel}")
            continue
        if CAPS_MARKDOWN.fullmatch(name) and name not in ALLOWED_CAPS_MARKDOWN:
            fail("hygiene", f"tracked file not on the allowlist: {rel}")


def check_emulator_options() -> None:
    """Check the one-line emulator option fields used by repository workflows."""
    directory = ROOT / ".github/workflows"
    for path in sorted([*directory.glob("*.yml"), *directory.glob("*.yaml")]):
        for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
            match = re.match(r"^\s*emulator-options:\s*(.+?)\s*$", line)
            if not match:
                continue
            location = f"{path.relative_to(ROOT).as_posix()}:{number}"
            try:
                arguments = shlex.split(match.group(1), comments=True)
                if len(arguments) == 1:
                    # A quoted YAML scalar contains the command line as one string.
                    arguments = shlex.split(arguments[0], comments=True)
            except ValueError as error:
                fail("emulator-options", f"{location} has invalid option quoting: {error}")
                continue
            flags = {argument.split("=", 1)[0] for argument in arguments}
            if {"-show-kernel", "-logcat"} <= flags:
                fail(
                    "emulator-options",
                    f"{location} combines -show-kernel and -logcat; both claim the emulator serial console. "
                    "Keep only one diagnostic option.",
                )


# Hosts in source that the app never contacts: documentation placeholders and licence headers.
PLACEHOLDER_HOSTS = {"www.apache.org"}
PLACEHOLDER_SUFFIXES = (".example", ".invalid", ".test", "example.org", "example.com")
# Production source only: tests, build logic and tooling name hosts the shipped app never reaches.
NON_SHIPPED_PARTS = {"test", "androidTest", "jvmTest", "commonTest", "iosTest", "androidHostTest", "benchmark"}
NON_SHIPPED_PREFIXES = ("scripts/", "build-logic/", "benchmark/", "core/testing/", "iosApp/OrbinNativeTests/", "iosApp/OrbinUITests/")
HOST_PATTERN = re.compile(r"https://([A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+)")


def contacted_hosts(sources: dict[str, str]) -> dict[str, str]:
    """Each real host written into shipped source, with one file that names it."""
    hosts: dict[str, str] = {}
    for rel, text in sorted(sources.items()):
        if rel.startswith(NON_SHIPPED_PREFIXES) or NON_SHIPPED_PARTS & set(Path(rel).parts):
            continue
        for host in HOST_PATTERN.findall(text):
            host = host.lower()
            if host in PLACEHOLDER_HOSTS or host.endswith(PLACEHOLDER_SUFFIXES):
                continue
            hosts.setdefault(host, rel)
    return hosts


def check_privacy_hosts(sources: dict[str, str] | None = None, policy: str | None = None) -> None:
    """Every host the app can contact must be named in PRIVACY.md.

    The policy promises a complete list. It drifted once already, when a web search, reverse image
    search and iCloud sync were added without it; a host that reaches the source without reaching
    the policy now fails here instead.
    """
    if sources is None:
        tracked = subprocess.check_output(["git", "ls-files", "*.kt", "*.swift"], cwd=ROOT, text=True).splitlines()
        sources = {rel: read(rel) for rel in tracked}
    if policy is None:
        policy = read("PRIVACY.md")
    policy = policy.lower()
    for host, rel in sorted(contacted_hosts(sources).items()):
        if host not in policy:
            fail("privacy-hosts", f"{host} (in {rel}) is not listed in PRIVACY.md under 'Who the app talks to'")


# Engine test fixtures are cleaned copies of real site responses. Cleaning keeps the markup and
# structure, and replaces anything that points at a person: poster names become "Anonymous",
# poster ids become "000000", tripcodes, emails and IPs are removed. This check catches a slip
# before it reaches the public history.
FIXTURE_SUFFIXES = (".json", ".txt", ".html")
FIXTURE_TEST_PARTS = {"test", "jvmTest", "commonTest", "androidHostTest"}
IPV4 = re.compile(r"(?<![\d.])(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})(?![\d.])")
# Documentation ranges (RFC 5737) may stand in for an address.
DOCUMENTATION_IPV4 = ("192.0.2.", "198.51.100.", "203.0.113.")
EMAIL = re.compile(r"[A-Za-z0-9._%+-]+@([A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+)")
# An object with one of these keys is a post on some engine.
POST_KEYS = {"no", "postId", "threadId"}
PLACEHOLDER_POSTER_NAMES = {"", "Anonymous"}
PLACEHOLDER_POSTER_ID = "000000"
POSTER_ID_KEYS = {"id", "userId"}
REMOVED_POSTER_KEYS = {"trip", "tripcode", "email", "ip"}


def is_fixture(rel: str) -> bool:
    path = Path(rel)
    return rel.startswith("provider/") and path.suffix in FIXTURE_SUFFIXES and bool(FIXTURE_TEST_PARTS & set(path.parts))


def post_problems(node: object) -> list[str]:
    """Poster fields in [node] (decoded JSON, any depth) that still point at a person."""
    problems: list[str] = []
    if isinstance(node, dict):
        if POST_KEYS & node.keys():
            name = node.get("name")
            if name is not None and name not in PLACEHOLDER_POSTER_NAMES:
                problems.append(f'poster name "{name}" (use "Anonymous")')
            for key in sorted(POSTER_ID_KEYS & node.keys()):
                value = node[key]
                if isinstance(value, str) and value not in ("", PLACEHOLDER_POSTER_ID):
                    problems.append(f'poster {key} "{value}" (use "{PLACEHOLDER_POSTER_ID}")')
            for key in sorted(REMOVED_POSTER_KEYS & node.keys()):
                if node[key]:
                    problems.append(f"{key} (remove it)")
        for value in node.values():
            problems.extend(post_problems(value))
    elif isinstance(node, list):
        for value in node:
            problems.extend(post_problems(value))
    return problems


def check_fixture_privacy(files: dict[str, str] | None = None) -> None:
    """Engine fixtures carry no IP address, email address, poster name, poster id or tripcode."""
    if files is None:
        tracked = subprocess.check_output(["git", "ls-files", "provider/"], cwd=ROOT, text=True).splitlines()
        files = {rel: read(rel) for rel in tracked if is_fixture(rel)}
    for rel, text in sorted(files.items()):
        if not is_fixture(rel):
            continue
        for match in IPV4.finditer(text):
            address = match.group(0)
            if all(int(octet) <= 255 for octet in match.groups()) and not address.startswith(DOCUMENTATION_IPV4):
                fail("fixture-privacy", f"{rel}: IP address {address} (use 192.0.2.x)")
        for match in EMAIL.finditer(text):
            if not match.group(1).lower().endswith(PLACEHOLDER_SUFFIXES):
                fail("fixture-privacy", f"{rel}: email address {match.group(0)} (use one at example.org)")
        if rel.endswith(".json"):
            try:
                decoded = json.loads(text)
            except json.JSONDecodeError as error:
                fail("fixture-privacy", f"{rel}: not valid JSON ({error.msg} at line {error.lineno})")
                continue
            for problem in post_problems(decoded):
                fail("fixture-privacy", f"{rel}: {problem}")


# The native iOS reader draws in Swift and fetches nothing itself: images, video, saves and links
# go through Kotlin (app-ios NativeUiBridge.kt), which keeps the app's encrypted DNS, strict-DNS
# media policy, identification, download rules and link rule. Each rule is an API that would let a
# Swift screen go around that. Only the shipped app is scanned; tests may use anything.
NATIVE_SWIFT_ROOT = "iosApp/Orbin/"
NATIVE_NETWORK_RULES = {
    "url-session": re.compile(r"\bURLSession\b"),
    "async-image": re.compile(r"\bAsyncImage\b"),
    "system-player-url": re.compile(r"\b(?:AVPlayer|AVPlayerItem|AVURLAsset)\s*\(\s*url\s*:"),
    "safari": re.compile(r"\bSFSafariViewController\b|\bimport\s+SafariServices\b"),
    "web-view": re.compile(r"\bWKWebView\b|\bimport\s+WebKit\b"),
    "open-url": re.compile(r"\bUIApplication\.shared\.open\s*\(|\.openURL\b|\bLink\s*\("),
    "contents-of-url": re.compile(r"\b(?:Data|String|NSData)\s*\(\s*contentsOf\s*:"),
}
# (file, rule) -> (exact count, why it is safe). A new use, or a use going away, fails the check.
NATIVE_NETWORK_ALLOWED = {
    ("iosApp/Orbin/NativeReader/NativeViewerControls.swift", "system-player-url"): (
        1,
        "plays only the address NativeUiMedia.preparePlayback cleared: the media policy's, a staged local copy, "
        "or a local MP4 converted from WebM",
    ),
    ("iosApp/Orbin/NativeReader/NativeThreadView.swift", "open-url"): (
        1,
        "replaces the link-tap action: quotes scroll, web links go to NativeUiLinks.open, the rest is dropped",
    ),
    ("iosApp/Orbin/MediaConversion.swift", "system-player-url"): (1, "reads the local file it just converted"),
    ("iosApp/Orbin/CloudSync.swift", "contents-of-url"): (2, "reads the app's own executable and provisioning profile"),
}
SWIFT_STRING = re.compile(r'"(?:\\.|[^"\\\n])*"')
SWIFT_BLOCK_COMMENT = re.compile(r"/\*.*?\*/", re.S)
SWIFT_LINE_COMMENT = re.compile(r"//[^\n]*")


def swift_code(text: str) -> str:
    """[text] without comments or string literals, so prose and messages never count as calls."""
    text = SWIFT_BLOCK_COMMENT.sub(" ", text)
    text = SWIFT_STRING.sub('""', text)
    return SWIFT_LINE_COMMENT.sub(" ", text)


def check_native_networking(sources: dict[str, str] | None = None) -> None:
    """The shipped Swift sources use no networking or browsing API outside the allowlist."""
    if sources is None:
        tracked = subprocess.check_output(["git", "ls-files", f"{NATIVE_SWIFT_ROOT}*.swift"], cwd=ROOT, text=True)
        sources = {rel: read(rel) for rel in tracked.splitlines()}
    seen: dict[tuple[str, str], int] = {}
    for rel, text in sorted(sources.items()):
        if not rel.startswith(NATIVE_SWIFT_ROOT) or not rel.endswith(".swift"):
            continue
        code = swift_code(text)
        for rule, pattern in NATIVE_NETWORK_RULES.items():
            count = len(pattern.findall(code))
            if count:
                seen[(rel, rule)] = count
    for (rel, rule), count in sorted(seen.items()):
        allowed = NATIVE_NETWORK_ALLOWED.get((rel, rule))
        if allowed is None:
            fail(
                "native-networking",
                f"{rel} uses {rule} ({count}x): fetch and open links through Kotlin's NativeUiMedia / NativeUiLinks",
            )
        elif allowed[0] != count:
            fail("native-networking", f"{rel} uses {rule} {count}x, but {allowed[0]}x is allowed ({allowed[1]})")
    for (rel, rule), (count, _) in sorted(NATIVE_NETWORK_ALLOWED.items()):
        if (rel, rule) not in seen and rel in sources:
            fail("native-networking", f"{rel} no longer uses {rule}: remove its allowlist entry")


MIRROR_FILE = "gradle/maven-central-mirror.txt"
# Each Gradle settings file whose repositories must try the mirror before Maven Central.
MIRROR_SETTINGS = ("settings.gradle.kts", "build-logic/settings.gradle.kts")
REPOSITORIES_OPEN = re.compile(r"\brepositories\s*\{")


def mirror_url(text: str) -> str | None:
    """The single URL in the mirror file, or None when it is missing, repeated or not HTTPS."""
    lines = [line.strip() for line in text.splitlines() if line.strip() and not line.strip().startswith("#")]
    if len(lines) != 1 or not lines[0].startswith("https://"):
        return None
    return lines[0]


def repositories_blocks(text: str) -> list[tuple[int, str]]:
    """(line, body) of each `repositories { ... }` block, matching braces so nested blocks such as
    `google { content { ... } }` stay inside the body they belong to."""
    blocks = []
    for opening in REPOSITORIES_OPEN.finditer(text):
        depth, index = 1, opening.end()
        while depth and index < len(text):
            depth += {"{": 1, "}": -1}.get(text[index], 0)
            index += 1
        blocks.append((text.count("\n", 0, opening.start()) + 1, text[opening.end() : index - 1]))
    return blocks


def check_maven_mirror(files: dict[str, str] | None = None) -> None:
    """Every repository list tries the Maven Central mirror before Maven Central itself.

    Gradle stops at a repository that answers with an error such as HTTP 429 rather than trying
    the next one, so the mirror only helps when it comes first. It is wired in by hand in each
    settings file and in the root build file (for Robolectric's own downloads), which cannot share
    code, so this check keeps the copies from drifting apart.
    """
    if files is None:
        names = (MIRROR_FILE, *MIRROR_SETTINGS, "build.gradle.kts")
        files = {rel: read(rel) for rel in names if (ROOT / rel).exists()}
    if MIRROR_FILE not in files or mirror_url(files[MIRROR_FILE]) is None:
        fail("maven-mirror", f"{MIRROR_FILE} must hold exactly one https:// URL")
    for rel in MIRROR_SETTINGS:
        text = files.get(rel, "")
        if "maven-central-mirror.txt" not in text:
            fail("maven-mirror", f"{rel} does not read {MIRROR_FILE}")
        if "pluginManagement" not in text:
            # Without one, plugins come from the Gradle Plugin Portal alone, which redirects
            # their jars to Maven Central: the mirror would never be tried for them.
            fail("maven-mirror", f"{rel} has no pluginManagement repositories listing the mirror")
        for line, body in repositories_blocks(text):
            # The plugin portal redirects to Maven Central, so the mirror must come before it too.
            upstream = [i for i in (body.find("mavenCentral()"), body.find("gradlePluginPortal()")) if i != -1]
            if not upstream:
                continue
            mirror = body.find('name = "MavenCentralMirror"')
            if mirror == -1 or mirror > min(upstream):
                fail("maven-mirror", f"{rel}:{line} lists Maven Central or the plugin portal without the mirror before it")
    root = files.get("build.gradle.kts", "")
    if "robolectric.dependency.repo.url" not in root or "maven-central-mirror.txt" not in root:
        fail("maven-mirror", "build.gradle.kts does not point Robolectric's downloads at the mirror")


_BLOCK_COMMENT = re.compile(r"/\*.*?\*/", re.S)
_LINE_COMMENT = re.compile(r"//.*?$", re.M)
_KOTLIN_STRING = re.compile(r'"""[\s\S]*?"""|"(?:\\.|[^"\\])*"')
_FUN_BOOLEAN = re.compile(
    r"(?P<mods>(?:(?:public|private|internal|protected|override|open|final|suspend|inline|"
    r"operator|infix|actual|expect|abstract)\s+)*)"
    r"fun\s+(?P<generic><[^>]*>\s*)?(?:[\w.]+\.)?(?P<name>\w+)\s*\([^)]*\)\s*:\s*(?P<ret>[^\s={]+)"
)
_PROP_BOOLEAN = re.compile(
    r"(?:val|var)\s+(?P<name>\w+)\s*:\s*(?P<ret>[^\s={]+)"
)
_SWIFT_BOOL_VALUE = r"\b{name}\s*(?:\([^)]*\))?\s*\.boolValue\b"


def _kotlin_source(text: str) -> str:
    text = _BLOCK_COMMENT.sub("", text)
    text = _KOTLIN_STRING.sub('""', text)
    return _LINE_COMMENT.sub("", text)


def _scope_kind(header: str) -> str:
    if re.search(r"\b(class|interface)\b", header):
        return "class"
    if re.search(r"\bobject\b", header) and not re.search(r"\bfun\b", header):
        return "object"
    if re.search(r"\bfun\b", header):
        return "fun"
    return "other"


def _accepts_boolean_api(stack: list[str]) -> bool:
    return all(kind == "object" for kind in stack)


def _blank_parens(text: str) -> str:
    """Hide constructor and parameter lists so their Boolean properties are not an API."""
    chars = list(text)
    depth = 0
    start = None
    for index, char in enumerate(chars):
        if char == "(":
            if depth == 0:
                start = index
            depth += 1
        elif char == ")" and depth:
            depth -= 1
            if depth == 0 and start is not None:
                for cursor in range(start + 1, index):
                    if chars[cursor] != "\n":
                        chars[cursor] = " "
                start = None
    return "".join(chars)


def _names_in(header: str) -> set[str]:
    """Direct non-null Boolean getters. Suspend, nullable, generic, and Flow results are KotlinBoolean."""
    header = _blank_parens(header)
    names: set[str] = set()
    for match in _FUN_BOOLEAN.finditer(header):
        if "suspend" in match.group("mods").split() or match.group("generic"):
            continue
        if match.group("ret") == "Boolean":
            names.add(match.group("name"))
    for match in _PROP_BOOLEAN.finditer(header):
        if match.group("ret") == "Boolean":
            names.add(match.group("name"))
    return names


def direct_boolean_names(source: str) -> set[str]:
    """Top-level and object members whose declared return type is exactly Boolean."""
    code = _kotlin_source(source)
    names: set[str] = set()
    stack: list[str] = []
    start = 0
    for index, char in enumerate(code):
        if char not in "{}":
            continue
        chunk = code[start:index]
        if char == "{":
            if _accepts_boolean_api(stack):
                names.update(_names_in(chunk))
            stack.append(_scope_kind(chunk))
        else:
            if _accepts_boolean_api(stack):
                names.update(_names_in(chunk))
            if stack:
                stack.pop()
        start = index + 1
    if _accepts_boolean_api(stack):
        names.update(_names_in(code[start:]))
    return names


def _shared_kotlin(rel: str) -> bool:
    path = rel.replace("\\", "/")
    return path.endswith(".kt") and (
        "/commonMain/" in f"/{path}" or "/iosMain/" in f"/{path}" or path.startswith("shared/")
    )


def check_kotlin_boolean_bool_value(files: dict[str, str] | None = None) -> None:
    """A direct non-null Boolean is Swift Bool. Callbacks, suspend, and nullables stay KotlinBoolean.

    Only `fun name(): Boolean` and `val name: Boolean` at file scope or in an object are checked.
    Swift may still call `.boolValue` on a lambda parameter, a generic, a Flow, or a suspend result.
    """
    if files is None:
        tracked = subprocess.check_output(["git", "ls-files", "-z"], cwd=ROOT).decode().split("\0")
        files = {
            rel: read(rel)
            for rel in tracked
            if rel.endswith(".swift") or _shared_kotlin(rel)
        }
    names: set[str] = set()
    swift: dict[str, str] = {}
    for rel, text in files.items():
        path = rel.replace("\\", "/")
        if _shared_kotlin(path):
            names.update(direct_boolean_names(text))
        elif path.endswith(".swift"):
            swift[path] = text
    if not names:
        return
    pattern = re.compile("|".join(_SWIFT_BOOL_VALUE.format(name=re.escape(name)) for name in sorted(names, key=len, reverse=True)))
    for rel, text in sorted(swift.items()):
        for number, line in enumerate(text.splitlines(), start=1):
            if ".boolValue" not in line:
                continue
            match = pattern.search(line)
            if match:
                fail(
                    "kotlin-boolean",
                    f"{rel}:{number} reads {match.group(0)}; a Kotlin non-null Boolean is Swift Bool, "
                    "so drop .boolValue. Callback parameters, generics, Flows, and suspend results "
                    "are KotlinBoolean and may keep it",
                )


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--fix-links", action="store_true", help="backfill missing CHANGELOG link refs")
    args = parser.parse_args()

    tags = git_tags()
    if not tags:
        notes.append("no git tags visible — run with full history for tag checks to mean anything")

    _, version_name = gradle_version()
    if version_name:
        check_version_consistency(version_name)
    check_changelog_links(tags, args.fix_links)
    check_relative_links()
    check_release_tooling()
    check_emulator_options()
    check_tracked_hygiene()
    check_privacy_hosts()
    check_fixture_privacy()
    check_native_networking()
    check_maven_mirror()
    check_kotlin_boolean_bool_value()

    for note in notes:
        print(f"note: {note}")
    if failures:
        print(f"\n{len(failures)} problem(s):\n")
        for failure in failures:
            print(f"  {failure}")
        return 1
    print("\nall repository consistency checks passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
