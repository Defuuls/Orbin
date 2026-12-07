plugins {
    alias(libs.plugins.orbin.kmp.compose)
    alias(libs.plugins.roborazzi)
}

// The redesign's one GUI (docs/redesign-plan.md): the design system and the screens, drawn by the
// same code on Android, iPhone and iPad. Phase 0 holds only the spike that measures whether that
// is fast enough; nothing in the shipped apps reaches it except a hidden debug entry.
kotlin {
    android {
        namespace = "com.orbin.ui"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:model"))
            implementation(project(":provider:api"))
            implementation(libs.coil.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.immutable)
        }
        androidMain.dependencies {
            // Pins the Android side to the app's Compose release.
            implementation(project.dependencies.platform(libs.compose.bom))
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.truth)
            implementation(libs.androidx.activity.compose)
            implementation(libs.robolectric)
            implementation(libs.androidx.test.core)
            implementation(libs.roborazzi)
            implementation(libs.roborazzi.compose)
            implementation(libs.roborazzi.rule)
            implementation(libs.compose.ui.test.junit4)
            implementation(libs.compose.ui.test.manifest)
        }
    }
}

// Screenshot tests run only under the Roborazzi tasks, as in :ui-next.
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
