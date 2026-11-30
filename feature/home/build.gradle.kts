plugins {
    alias(libs.plugins.orbin.android.feature)
}

android {
    namespace = "com.orbin.feature.home"

    // Opt in: library modules don't ship Android resources by default (see gradle.properties).
    // This module's user-facing strings live in res/values/strings.xml so they can be translated.
    androidResources {
        enable = true
    }
}

dependencies {
    implementation(libs.kermit)
    implementation(project(":media"))
    implementation(project(":core:reader"))
    implementation(project(":ui-next"))
    implementation(project(":ui-sync"))
    implementation(libs.androidx.activity.compose)

    // The feed's counts are plural resources now, so checking them means resolving them — which
    // needs a real resource table and a composition to read it from.
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
