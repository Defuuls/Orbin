plugins {
    alias(libs.plugins.orbin.kmp.compose)
    alias(libs.plugins.roborazzi)
}

// New design system and, later, every screen. Compose only until a screen needs presentation state.
// The only allowed project dependencies then are :presentation and :domain.
kotlin {
    android {
        namespace = "com.orbin.ui"

        // Compose resources are packaged as Android assets. Library modules opt in explicitly.
        androidResources {
            enable = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":presentation"))
            implementation(libs.kotlinx.datetime)
            implementation(libs.cmp.resources)
            implementation(libs.coil.compose)
            implementation(libs.cmp.navigationevent.compose)
        }
        androidMain.dependencies {
            implementation(project.dependencies.platform(libs.compose.bom))
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.truth)
            implementation(libs.robolectric)
            implementation(libs.roborazzi)
            implementation(libs.roborazzi.compose)
            implementation(libs.roborazzi.rule)
            implementation(libs.compose.ui.test.junit4)
            implementation(libs.compose.ui.test.manifest)
        }
    }
}

compose.resources {
    packageOfResClass = "com.orbin.ui.resources"
}

// Screenshot tests stay on the Roborazzi tasks. The plain `test` task still runs the other host tests.
val roborazziInvoked =
    gradle.startParameter.taskNames.any { it.contains("roborazzi", ignoreCase = true) }

tasks.withType<Test>().configureEach {
    if (name.startsWith("test") && !roborazziInvoked) {
        filter {
            excludeTestsMatching("*ScreenshotTest")
            isFailOnNoMatchingTests = false
        }
    }
}
