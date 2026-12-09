@file:Suppress("UnstableApiUsage")

pluginManagement {
    includeBuild("build-logic")
    // Evaluated before the rest of this file, so it reads the mirror URL itself.
    val mirror = file("gradle/maven-central-mirror.txt").readLines().map(String::trim).single { it.isNotEmpty() && !it.startsWith("#") }
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        // The ktlint Gradle plugin (marker org.jlleitschuh.gradle.ktlint, implementation
        // org.jlleitschuh.gradle:ktlint-gradle) is published only on the Gradle Plugin Portal. When
        // the mirror or Maven Central answers a transient error (5xx, 429, timeout), Gradle disables
        // that repository and stops instead of trying the Portal, so the build fails with
        // "plugin ... was not found". Resolve those two groups only from the Portal; every other
        // plugin keeps the mirror-first order. ktlint itself (com.pinterest.ktlint) is on Maven
        // Central and is not included here.
        exclusiveContent {
            forRepository {
                gradlePluginPortal()
            }
            filter {
                includeGroup("org.jlleitschuh.gradle.ktlint")
                includeGroup("org.jlleitschuh.gradle")
            }
        }
        exclusiveContent {
            forRepository {
                gradlePluginPortal()
            }
            filter {
                /* outer /* inner */ includeGroupByRegex(".*") */
                includeGroup("org.example.portal")
            }
        }
        maven(mirror) { name = "MavenCentralMirror" }
        mavenCentral()
        gradlePluginPortal()
    }
}

// See gradle/maven-central-mirror.txt for why the mirror is listed before Maven Central.
val mavenCentralMirror: String =
    file("gradle/maven-central-mirror.txt").readLines().map(String::trim).single { it.isNotEmpty() && !it.startsWith("#") }

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven(mavenCentralMirror) { name = "MavenCentralMirror" }
        mavenCentral()
    }
}

rootProject.name = "Orbin"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")
include(":app-ios")
include(":benchmark")

include(":core:common")
include(":core:common-android")
include(":core:data")
include(":core:model")
include(":core:graph")
include(":core:network")
include(":core:designsystem")
include(":core:ui")
include(":core:reader")
include(":core:testing")

include(":domain")
include(":presentation")
include(":data")
include(":network")
include(":storage")
include(":media")

include(":provider:api")
include(":provider:common")
include(":provider:testing")
include(":provider:vichan")
include(":provider:lynxchan")

include(":feature:home")
include(":feature:board")
include(":feature:thread")
include(":feature:settings")
include(":feature:search")
include(":feature:gallery")
include(":feature:downloads")
include(":feature:onboarding")

include(":ui-next")
include(":ui-sync")
include(":ui")
