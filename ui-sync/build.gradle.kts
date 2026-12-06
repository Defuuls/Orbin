plugins {
    alias(libs.plugins.orbin.android.library)
    alias(libs.plugins.orbin.android.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.orbin.uisync"
}

dependencies {
    api(project(":core:designsystem"))
    implementation(project(":core:model"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.immutable)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    // Compose UI tests for the post swipe row and the bars that hide on scroll, hosted by
    // Robolectric. Both are already in the catalog.
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
