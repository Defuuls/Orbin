#!/usr/bin/env python3
"""Fail fast when Orbin's module dependency rules drift.

This complements Gradle and detekt by checking project-to-project dependencies and source imports at
the repository boundary. Keep the rules boring and explicit: architecture should be visible in one
file and cheap enough to run on every PR.
"""
from __future__ import annotations

import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
PROJECT_DEP = re.compile(r'project\(\s*"(:[^"]+)"\s*\)')
IMPORT = re.compile(r"^import\s+([\w.]+)", re.MULTILINE)
# Packages that belong to the previous reader. New :ui and :presentation code must not touch them.
OLD_DESIGN_PACKAGES = (
    "com.orbin.uinext.tokens",
    "com.orbin.uinext.components",
    "com.orbin.core.designsystem",
    "com.orbin.uisync.theme",
    "com.orbin.uisync.components",
)
# :ui may depend only on :presentation and :domain. Compose is not a project dependency.
UI_ALLOWED_DEPS = {":presentation", ":domain"}


def module_path(module: str) -> pathlib.Path:
    return ROOT.joinpath(*module.lstrip(":").split(":"))


def project_dependencies(module: str) -> set[str]:
    build = module_path(module) / "build.gradle.kts"
    if not build.exists():
        return set()
    return set(PROJECT_DEP.findall(build.read_text(encoding="utf-8")))


def included_modules() -> list[str]:
    settings = (ROOT / "settings.gradle.kts").read_text(encoding="utf-8")
    return re.findall(r'include\("(:[^"]+)"\)', settings)


def source_imports(module: str) -> list[tuple[pathlib.Path, str]]:
    source_dirs = (
        "src/main/kotlin",
        "src/commonMain/kotlin",
        "src/androidMain/kotlin",
        "src/iosMain/kotlin",
    )
    found: list[tuple[pathlib.Path, str]] = []
    for rel in source_dirs:
        root = module_path(module) / rel
        if not root.exists():
            continue
        for file in root.rglob("*.kt"):
            text = file.read_text(encoding="utf-8")
            found.extend((file, match.group(1)) for match in IMPORT.finditer(text))
    return found


def dependency_cycles(graph: dict[str, set[str]]) -> list[list[str]]:
    cycles: list[list[str]] = []
    visiting: list[str] = []
    visited: set[str] = set()

    def visit(node: str) -> None:
        if node in visiting:
            start = visiting.index(node)
            cycle = visiting[start:] + [node]
            if cycle not in cycles:
                cycles.append(cycle)
            return
        if node in visited:
            return
        visiting.append(node)
        for child in sorted(graph.get(node, set())):
            if child in graph:
                visit(child)
        visiting.pop()
        visited.add(node)

    for module in sorted(graph):
        visit(module)
    return cycles


def fail(errors: list[str], message: str) -> None:
    errors.append(message)


def ui_dependency_errors(deps: set[str]) -> list[str]:
    """:ui may depend only on :presentation and :domain, plus Compose from the catalog."""
    allowed = ", ".join(sorted(UI_ALLOWED_DEPS))
    return [
        f":ui has forbidden dependency {dep}; allowed project dependencies are {allowed}"
        for dep in sorted(deps)
        if dep not in UI_ALLOWED_DEPS
    ]


def platform_dependency_errors(deps: set[str]) -> list[str]:
    """:platform wraps the system (share sheet, clipboard) and nothing else, so it depends on no project."""
    return [
        f":platform has forbidden dependency {dep}; it wraps the system and depends on no other project"
        for dep in sorted(deps)
    ]


def old_design_import_errors(path: str, imported: str) -> list[str]:
    """Import-only. A repo-wide hex and name scan lives in scripts/old_design_references.py."""
    for package in OLD_DESIGN_PACKAGES:
        if imported == package or imported.startswith(package + "."):
            return [f"{path} imports old design package {package}: import {imported}"]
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


def check_core_model_purity(errors: list[str]) -> None:
    """Prevent Android/infrastructure imports from slipping into the pure core model source tree."""
    forbidden_prefixes = (
        "android.",
        "androidx.",
        "com.orbin.data.",
        "com.orbin.domain.",
        "com.orbin.feature.",
        "com.orbin.network.",
        "com.orbin.provider.",
    )
    for file, imported in source_imports(":core:model"):
        if imported.startswith(forbidden_prefixes):
            fail(errors, f"{file.relative_to(ROOT)} imports forbidden outer layer: import {imported}")


def main() -> int:
    errors: list[str] = []
    modules = included_modules()
    deps = {module: project_dependencies(module) for module in modules}

    for cycle in dependency_cycles(deps):
        fail(errors, "project dependency cycle: " + " -> ".join(cycle))

    # Feature modules are leaves in the product graph. They may share domain/core/UI primitives,
    # but must not call sideways into another feature.
    feature_modules = {m for m in modules if m.startswith(":feature:")}
    for module in sorted(feature_modules):
        sideways = deps[module] & feature_modules
        if sideways:
            fail(errors, f"{module} depends on feature module(s): {', '.join(sorted(sideways))}")

        own_package = "com.orbin.feature." + module.split(":")[-1]
        for file, imported in source_imports(module):
            if imported.startswith("com.orbin.feature.") and not imported.startswith(own_package + "."):
                fail(errors, f"{file.relative_to(ROOT)} imports another feature: {imported}")

    # The pure model module is the innermost ring and may not acquire project dependencies.
    if deps.get(":core:model"):
        fail(errors, f":core:model must remain dependency-free, found {sorted(deps[':core:model'])}")

    # :core:common is platform-neutral primitives and may not acquire project dependencies.
    if deps.get(":core:common"):
        fail(errors, f":core:common must remain dependency-free, found {sorted(deps[':core:common'])}")

    # :core:network may depend only on :core:model and :core:common.
    allowed_core_network = {":core:model", ":core:common"}
    for dep in sorted(deps.get(":core:network", set())):
        if dep not in allowed_core_network:
            fail(errors, f":core:network has forbidden dependency {dep}")

    # :core:data may depend only on shared inner modules. :provider:common is the shared media-url
    # rules; deleted-thread archive parsing runs every media URL through them, and it is not an engine.
    allowed_core_data = {
        ":core:model",
        ":core:common",
        ":core:network",
        ":domain",
        ":storage",
        ":provider:api",
        ":provider:common",
    }
    for dep in sorted(deps.get(":core:data", set())):
        if dep not in allowed_core_data:
            fail(errors, f":core:data has forbidden dependency {dep}")

    # Domain may depend only inward on :core:model, :core:common and the provider SPI, never concrete infrastructure.
    allowed_domain = {":core:model", ":core:common", ":provider:api"}
    for dep in sorted(deps.get(":domain", set())):
        if dep not in allowed_domain:
            fail(errors, f":domain must not depend on infrastructure module {dep}")

    # Provider implementations may use the SPI/core/network plumbing, but never app/features/data
    # or each other. This keeps an engine replaceable and independently testable. The shared engine
    # code (:provider:common) and the shared engine test suite (:provider:testing) are libraries every
    # engine may use; they depend on nothing but the SPI.
    provider_forbidden_packages = (
        "com.orbin.app.",
        "com.orbin.data.",
        "com.orbin.feature.",
        "com.orbin.media.",
        "com.orbin.uinext.",
    )
    provider_libraries = {":provider:api", ":provider:common", ":provider:testing"}
    for library in sorted(provider_libraries - {":provider:api"}):
        for dep in sorted(deps.get(library, set())):
            if dep.startswith(":provider:") and dep not in provider_libraries:
                fail(errors, f"{library} must not depend on provider implementation {dep}")
    for module in sorted(m for m in modules if m.startswith(":provider:") and m != ":provider:api"):
        for dep in sorted(deps[module]):
            if dep.startswith(":feature:") or dep in {":app", ":data", ":media", ":ui-next"}:
                fail(errors, f"{module} has forbidden dependency {dep}")
            if dep.startswith(":provider:") and dep not in provider_libraries:
                fail(errors, f"{module} must not depend on provider implementation {dep}")
        for file, imported in source_imports(module):
            if imported.startswith(provider_forbidden_packages):
                fail(errors, f"{file.relative_to(ROOT)} imports forbidden outer layer: {imported}")

    # ui-next and ui-sync are presentation-only. Enforce the source-level seam as well as explicit
    # Gradle dependencies.
    for ui_module, allowed_pkg in (
        (":ui-next", "com.orbin.uinext."),
        (":ui-sync", "com.orbin.uisync."),
    ):
        for dep in sorted(deps.get(ui_module, set())):
            if dep.startswith(":feature:") or dep.startswith(":provider:") or dep in {":data", ":domain", ":network"}:
                fail(errors, f"{ui_module} has forbidden dependency {dep}")
        allowed_ui_packages = (allowed_pkg, "com.orbin.core.designsystem.")
        for file, imported in source_imports(ui_module):
            if imported.startswith("com.orbin.") and not imported.startswith(allowed_ui_packages):
                fail(errors, f"{file.relative_to(ROOT)} crosses {ui_module} presentation seam: {imported}")

    # Inside ui-next, shared pieces sit below whole screens (redesign step 10): files in the tokens and
    # components packages may not import from com.orbin.uinext.screens.
    for file, imported in source_imports(":ui-next"):
        package = file.read_text(encoding="utf-8")
        match = re.search(r"^package\s+([\w.]+)", package, re.MULTILINE)
        if not match or not match.group(1).startswith(("com.orbin.uinext.components", "com.orbin.uinext.tokens")):
            continue
        if imported.startswith("com.orbin.uinext.screens."):
            fail(errors, f"{file.relative_to(ROOT)} imports a screen from a shared package: {imported}")

    # :app-ios is the iOS composition root, as :app is Android's: nothing depends on it, and it may
    # only use modules that build for iOS — never the Android-only app, data or feature layers.
    for module in sorted(m for m in modules if ":app-ios" in deps[m]):
        fail(errors, f"{module} depends on the iOS app module :app-ios")
    android_only = {":app", ":data", ":network", ":media", ":core:common-android", ":core:testing"}
    for dep in sorted(deps.get(":app-ios", set())):
        if dep.startswith(":feature:") or dep in android_only:
            fail(errors, f":app-ios depends on Android-only module {dep}")

    # :core:graph is the composition shared by both apps (kotlin-inject). It builds for iOS, so it
    # may use only shared modules; and only the two composition roots may depend on it, or wiring
    # would leak inward into domain, data or features.
    for dep in sorted(deps.get(":core:graph", set())):
        if dep.startswith(":feature:") or dep in android_only or dep == ":app-ios":
            fail(errors, f":core:graph depends on Android-only or app module {dep}")
    for module in sorted(m for m in modules if ":core:graph" in deps[m] and m not in {":app", ":app-ios"}):
        fail(errors, f"{module} depends on :core:graph; only :app and :app-ios may")

    # :storage is the local database shared with iOS: it builds only on the domain contracts and the
    # model, never on networking, providers or anything Android-only.
    for dep in sorted(deps.get(":storage", set())):
        if dep not in {":domain", ":core:model"}:
            fail(errors, f":storage may depend only on :domain and :core:model, found {dep}")

    # Prevent Android/infrastructure imports from slipping into the pure core model source tree.
    check_core_model_purity(errors)

    # :platform is a leaf both apps and the old screens reach for the system's share sheet and clipboard.
    for error in platform_dependency_errors(deps.get(":platform", set())):
        fail(errors, error)

    # The redesigned screens, their ViewModels and their Android routes stay free of Hilt.
    check_old_di_free(errors)

    # :presentation sits on domain and core, never on Compose UI or a data implementation.
    # :ui may depend only on :presentation and :domain, and neither module may import the old theme.
    if ":presentation" in deps:
        presentation_imports = [
            (str(path.relative_to(ROOT)), imported) for path, imported in source_imports(":presentation")
        ]
        check_presentation(":presentation", deps[":presentation"], presentation_imports, errors)
        for path, imported in presentation_imports:
            for error in old_design_import_errors(path, imported):
                fail(errors, error)
    for module in sorted(m for m in modules if m == ":ui" or m.startswith(":ui:")):
        for error in ui_dependency_errors(deps.get(module, set())):
            fail(errors, error)
        ui_imports = [(str(path.relative_to(ROOT)), imported) for path, imported in source_imports(module)]
        check_ui_module(module, deps.get(module, set()), ui_imports, errors)
        for path, imported in ui_imports:
            for error in old_design_import_errors(path, imported):
                fail(errors, error)

    if errors:
        print("Architecture validation failed:")
        for error in errors:
            print(f"  - {error}")
        return 1

    print(f"Architecture validation passed for {len(modules)} modules.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
