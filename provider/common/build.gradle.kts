plugins {
    alias(libs.plugins.orbin.kmp.library)
}

// Code every engine shares: the bounded HTTP read, the mapping of transport failures to the
// provider contract, and request-path checks. Shared with iOS; engines depend on it, never on each other.
kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":provider:api"))
            implementation(project(":core:common"))
            api(libs.ktor.client.core)
            api(libs.kotlinx.serialization.json)
            api(libs.kotlinx.immutable)
            implementation(libs.kotlinx.coroutines.core)
        }
        jvmTest.dependencies {
            implementation(libs.junit)
            implementation(libs.truth)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}
