plugins {
    alias(libs.plugins.orbin.android.feature)
}

android {
    namespace = "com.orbin.feature.board"
}

dependencies {
    implementation(project(":ui-next"))
    implementation(project(":ui-sync"))
    implementation(project(":media"))
    implementation(project(":provider:api"))
    implementation(project(":core:reader"))
    implementation(libs.androidx.paging.compose)

    // asSnapshot(), for asserting on what the catalog's PagingData actually holds.
    testImplementation(libs.androidx.paging.testing)
    testImplementation(project(":core:data"))
}
