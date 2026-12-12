#!/usr/bin/env python3
"""Rule checks for scripts/validate_architecture.py.

Kept beside that script so the validator itself stays under 400 lines. The checks are the same
functions the validator used to define inline.
"""
from __future__ import annotations

import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parents[1]


def fail(errors: list[str], message: str) -> None:
    errors.append(message)


def leaf_dependency_errors(module: str, deps: set[str], why: str) -> list[str]:
    """A leaf module depends on no other project. [why] finishes the sentence in the error."""
    return [f"{module} has forbidden dependency {dep}; {why} and depends on no other project" for dep in sorted(deps)]


def platform_dependency_errors(deps: set[str]) -> list[str]:
    """:platform wraps the system (share sheet, clipboard) and nothing else, so it depends on no project."""
    return leaf_dependency_errors(":platform", deps, "it wraps the system")


def playback_dependency_errors(deps: set[str]) -> list[str]:
    """:playback is the clean-room playback core. It is pure rules on virtual time, so it depends on no
    project, which also keeps it from reaching the previous playback sources in :media."""
    return leaf_dependency_errors(":playback", deps, "it is the pure playback core")


# The previous playback lives in :media (docs/media/video-playback-spec.md, "Withdrawn sources").
# The clean-room modules must not reach it, by dependency or by import.
OLD_PLAYBACK_PACKAGE = "com.orbin.media"


def playback_android_dependency_errors(deps: set[str]) -> list[str]:
    """:playback-android is the clean-room Android engine. It builds on the :playback core alone."""
    return [
        f":playback-android has forbidden dependency {dep}; it may depend only on :playback"
        for dep in sorted(deps - {":playback"})
    ]


def clean_room_import_errors(path: str, imported: str) -> list[str]:
    """A clean-room playback source file may not import anything from :media, where the old playback lives."""
    if imported == OLD_PLAYBACK_PACKAGE or imported.startswith(OLD_PLAYBACK_PACKAGE + "."):
        return [f"{path} imports {imported}; the clean-room playback must not reach the previous playback in :media"]
    return []


# Compose UI, including the Compose half of navigationevent. runtime-annotation is not UI.
COMPOSE_UI_PREFIXES = (
    "androidx.compose.",
    "androidx.navigationevent.compose.",
    "org.jetbrains.compose.ui.",
    "org.jetbrains.compose.foundation.",
    "org.jetbrains.compose.material.",
    "org.jetbrains.compose.animation.",
    "org.jetbrains.compose.runtime.",
)

# Repository and data implementations, and concrete engines. Domain contracts stay allowed.
DATA_IMPLEMENTATION_PREFIXES = (
    "com.orbin.data.",
    "com.orbin.core.data.",
    "com.orbin.storage.",
    "com.orbin.network.",
    "com.orbin.provider.vichan.",
    "com.orbin.provider.lynxchan.",
    "com.orbin.provider.common.",
    "com.orbin.provider.testing.",
)

# :presentation may depend on domain and the shared model/common core, including the provider SPI.
# :core:network is not allowed: presentation never opens a connection. :core:reader and the UI
# modules are not allowed either; those are reached from :ui later, not from ViewModels.
PRESENTATION_ALLOWED_DEPS = {
    ":domain",
    ":core:model",
    ":core:common",
    ":provider:api",
}

# Source imports presentation must not take, even when the Gradle edge is already forbidden.
PRESENTATION_UI_IMPORTS = (
    "com.orbin.core.ui.",
    "com.orbin.uinext.",
    "com.orbin.uisync.",
    "com.orbin.core.designsystem.",
    "com.orbin.feature.",
    "com.orbin.core.reader.",
)

# A future :ui may depend on :presentation, not on data, repositories or engines.
UI_FORBIDDEN_IMPORTS = DATA_IMPLEMENTATION_PREFIXES + ("com.orbin.domain.repository.", "com.orbin.provider.")


def check_presentation(
    module: str,
    deps: set[str],
    imports: list[tuple[str, str]],
    errors: list[str],
) -> None:
    """`:presentation` depends only on domain and core, and never imports Compose UI or data code."""
    for dep in sorted(deps):
        if dep not in PRESENTATION_ALLOWED_DEPS:
            fail(errors, f"{module} has forbidden dependency {dep}")
    for path, imported in imports:
        if imported.startswith(COMPOSE_UI_PREFIXES):
            fail(errors, f"{path} imports Compose UI, which {module} must not: import {imported}")
        if imported.startswith(DATA_IMPLEMENTATION_PREFIXES):
            fail(errors, f"{path} imports a data or repository implementation: import {imported}")
        if imported.startswith(PRESENTATION_UI_IMPORTS):
            fail(errors, f"{path} imports a UI or feature package, which {module} must not: import {imported}")


def check_ui_module(
    module: str,
    deps: set[str],
    imports: list[tuple[str, str]],
    errors: list[str],
) -> None:
    """`:ui` may not import data, repository or provider modules directly."""
    for dep in sorted(deps):
        if dep in {":data", ":core:data", ":storage", ":network"} or dep.startswith(":provider:"):
            fail(errors, f"{module} has forbidden dependency {dep}")
    for path, imported in imports:
        if imported.startswith(UI_FORBIDDEN_IMPORTS):
            fail(errors, f"{path} imports data, a repository or a provider: import {imported}")


# Hilt belongs to the old stack. Redesigned code receives what it needs as parameters (on Android,
# `AppServices` from MainActivity), so Phase 4 removes Hilt by replacing the one module that builds
# them. A fully qualified reference counts as much as an import.
OLD_DI_PACKAGES = ("dagger", "javax.inject", "androidx.hilt")
OLD_DI_REFERENCE = re.compile(
    r"\b(?:" + "|".join(re.escape(package) for package in OLD_DI_PACKAGES) + r")\.[A-Za-z_]"
)
OLD_DI_FREE_ROOTS = (
    "presentation/src",
    "ui/src",
    "app/src/main/kotlin/com/orbin/app/redesign",
)
_COMMENT_OR_STRING = re.compile(
    r'//[^\n]*|/\*.*?\*/|"""(?:.|\n)*?"""|"(?:\\.|[^"\\\n])*"',
    re.DOTALL,
)


def _blank_out(match: re.Match[str]) -> str:
    """Replace a comment or string with spaces, keeping its newlines so line numbers stay right."""
    return re.sub(r"[^\n]", " ", match.group(0))


def old_di_reference_errors(path: str, text: str) -> list[str]:
    """Every Hilt, Dagger or javax.inject reference in code, ignoring comments and strings."""
    code = _COMMENT_OR_STRING.sub(_blank_out, text)
    errors = []
    for match in OLD_DI_REFERENCE.finditer(code):
        line = code.count("\n", 0, match.start()) + 1
        errors.append(f"{path}:{line} uses Dagger injection in redesigned code; take it as a parameter instead")
    return errors


def check_old_di_free(errors: list[str], root: pathlib.Path = ROOT) -> None:
    for rel in OLD_DI_FREE_ROOTS:
        base = root / rel
        if not base.exists():
            continue
        for file in sorted(base.rglob("*.kt")):
            for error in old_di_reference_errors(str(file.relative_to(root)), file.read_text(encoding="utf-8")):
                fail(errors, error)
