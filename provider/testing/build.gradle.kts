plugins {
    alias(libs.plugins.orbin.kmp.library)
}

// Test support every engine shares: comment corpora, the conformance suite and fake servers.
// Engines use it from their test source sets only.
kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":provider:api"))
        }
    }
}
