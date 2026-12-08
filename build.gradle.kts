import com.google.devtools.ksp.gradle.KspAATask
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters

// Top-level build file. Convention plugins live in `build-logic` and are applied per-module.
//
// Security dependency pins are declared once, as data, in `gradle/security-pins.txt`, and applied
// to both scopes that need them: the plugin classpath immediately below, and every project
// configuration further down. See that file for the format, and for what went wrong when the two
// scopes each spelled the rules out longhand.

buildscript {
    // A Kotlin build script's buildscript block runs before any top-level declaration in the same
    // file exists — that asymmetry is exactly why the pin rules were duplicated in the first
    // place. So the table is read and the rule is built here, in the scope that runs first, and
    // parked on `extra` for the project side further down to pick up and reuse verbatim.
    val pins = providers.fileContents(
        layout.projectDirectory.file("gradle/security-pins.txt"),
    ).asText.get()
        .lineSequence()
        .map { it.substringBefore('#').trim() }
        .filter { it.isNotEmpty() }
        .map { line ->
            val (coordinate, version, reason) = line.split('|').map(String::trim)
            Triple(
                Regex(coordinate.split("*").joinToString(".*") { Regex.escape(it) }),
                version,
                reason,
            )
        }
        .toList()

    // Numeric segments, compared left to right and zero-padded: 2.0.6 < 2.0.6.1, 4.5.13 < 4.5.14.
    // Pre-release suffixes ("-alpha1", "-beta1") are stripped before splitting, and a pre-release
    // candidate ranks lower than the same numeric stable version (so 1.85-beta1 < 1.85).
    fun segments(version: String): List<Long> =
        version.substringBefore('-').split('.', '-').mapNotNull { it.toLongOrNull() }

    fun outranks(pinned: String, requested: String): Boolean {
        val left = segments(pinned)
        val right = segments(requested)
        for (index in 0 until maxOf(left.size, right.size)) {
            val a = left.getOrElse(index) { 0L }
            val b = right.getOrElse(index) { 0L }
            if (a != b) return a > b
        }
        val pinnedPreRelease = '-' in pinned
        val requestedPreRelease = '-' in requested
        return !pinnedPreRelease && requestedPreRelease
    }

    // A pin is a floor, not an exact version. Forcing exactly downgrades anything that already
    // resolved higher, which is how the httpclient pin was quietly pulling 4.5.14 back to 4.5.13 —
    // an older build than the one the tree had asked for, in the name of security.
    val applyPins: (org.gradle.api.artifacts.DependencyResolveDetails) -> Unit = { details ->
        val coordinate = "${details.requested.group}:${details.requested.name}"
        val pin = pins.firstOrNull { it.first.matches(coordinate) }
        if (pin != null && outranks(pin.second, details.requested.version.orEmpty())) {
            details.useVersion(pin.second)
            details.because(pin.third)
        }
    }
    extra["orbin.securityPinRule"] = applyPins

    configurations.classpath {
        resolutionStrategy.eachDependency { applyPins(this) }
    }
}

// Plugins are declared here with `apply false` so their classpath is available to subprojects.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.roborazzi) apply false
    // Root-only: unused/misdeclared dependency advice via `./gradlew buildHealth`.
    alias(libs.plugins.dependency.analysis)
    alias(libs.plugins.kover)
}

// KSP 2.3.13 clears shared library-symbol caches during concurrent executions.
// Keep processors serialized until https://github.com/google/ksp/issues/3286 is fixed.
abstract class OrbinKspExecutionGate : BuildService<BuildServiceParameters.None>

val kspExecutionGate =
    gradle.sharedServices.registerIfAbsent(
        "orbinKspExecutionGate",
        OrbinKspExecutionGate::class.java,
    ) {
        maxParallelUsages.set(1)
    }

// The very same rule the plugin classpath was patched with, reused rather than restated.
@Suppress("UNCHECKED_CAST")
val applySecurityPin = extra["orbin.securityPinRule"] as (DependencyResolveDetails) -> Unit

fun ResolutionStrategy.applySecurityDependencyPatches() {
    eachDependency { applySecurityPin(this) }
}

configurations.configureEach {
    resolutionStrategy.applySecurityDependencyPatches()
}

// Apply code-quality tooling uniformly. Centralizing it here keeps per-module build files thin
// and guarantees the `detekt` / `ktlintCheck` tasks exist on every module for CI.
// Test coverage, merged across every module that has JVM tests into one report:
// `./gradlew koverHtmlReport` to read it, `koverVerify` (run in CI) to hold the line. The benchmark
// is an instrumentation-only test app, and core:testing is the tests' own fixtures.
val koverExcludedProjects = setOf(":benchmark", ":core:testing")

dependencies {
    subprojects.filter { it.path !in koverExcludedProjects }.forEach { kover(it) }
}

kover {
    reports {
        filters {
            excludes {
                // Generated: Hilt, Room, Compose singletons and resources, BuildConfig.
                classes(
                    "*Hilt_*",
                    "*_HiltModules*",
                    "*_Factory*",
                    "*_MembersInjector",
                    "*_Impl*",
                    "*ComposableSingletons*",
                    "*.BuildConfig",
                    "*.R",
                    "*.R$*",
                    "dagger.*",
                    "hilt_aggregated_deps.*",
                    "*.resources.*",
                )
                annotatedBy("androidx.compose.ui.tooling.preview.Preview")
            }
        }
        total {
            verify {
                rule {
                    // Merged line coverage was 50.35% when this rule went in; this is that, less a point of slack:
                    // raise it as tests are added, never lower it to let a change through.
                    minBound(49)
                }
            }
        }
    }
}

// Robolectric downloads its Android runtime jars itself, outside Gradle's repositories, from Maven
// Central by default; point it at the same mirror (see gradle/maven-central-mirror.txt).
val mavenCentralMirror: String =
    file("gradle/maven-central-mirror.txt").readLines().map(String::trim).single { it.isNotEmpty() && !it.startsWith("#") }

subprojects {
    tasks.withType<Test>().configureEach {
        systemProperty("robolectric.dependency.repo.url", mavenCentralMirror)
        systemProperty("robolectric.dependency.repo.id", "MavenCentralMirror")
    }

    tasks.withType<KspAATask>().configureEach {
        usesService(kspExecutionGate)
        // Invalidate outputs cached before the processor concurrency guard existed.
        inputs.property("orbin.ksp.executionGateVersion", 1)
    }

    configurations.configureEach {
        resolutionStrategy.applySecurityDependencyPatches()
    }

    apply(plugin = "io.gitlab.arturbosch.detekt")
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    if (path !in koverExcludedProjects) apply(plugin = "org.jetbrains.kotlinx.kover")

    extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
        buildUponDefaultConfig = true
        parallel = true
        config.setFrom(rootProject.files("config/detekt/detekt.yml"))
        if (path == ":presentation") {
            config.from(rootProject.files("config/detekt/presentation.yml"))
        }
        basePath = rootProject.projectDir.absolutePath
    }
    // detekt's default source set is src/main and src/test; multiplatform code lives elsewhere.
    pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
        extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
            source.from(
                "src/commonMain/kotlin",
                "src/commonTest/kotlin",
                "src/jvmTest/kotlin",
                "src/androidMain/kotlin",
                "src/iosMain/kotlin",
                "src/iosTest/kotlin",
                "src/androidHostTest/kotlin",
            )
        }
    }

    extensions.configure<org.jlleitschuh.gradle.ktlint.KtlintExtension> {
        version.set("1.4.1")
        android.set(true)
        ignoreFailures.set(false)
        filter {
            // Exclude generated sources.
            exclude("**/build/**")
            exclude("**/generated/**")
            exclude { it.file.path.replace('\\', '/').contains("/build/") }
        }
    }

    // detekt should analyze with type resolution where possible and not fail the whole run early.
    tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
        jvmTarget = "17"
        reports {
            html.required.set(true)
            sarif.required.set(true)
            xml.required.set(false)
        }
    }

    // Gradle 9.4+ fails test tasks that discover zero tests. Several feature modules have no
    // unit tests yet, but their unit-test classpaths still contain generated classes, which
    // trips the "test sources present" heuristic. Restore the pre-9.4 behavior.
    tasks.withType<Test>().configureEach {
        failOnNoDiscoveredTests = false
    }
}
