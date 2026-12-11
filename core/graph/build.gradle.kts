plugins {
    alias(libs.plugins.orbin.kmp.android)
}

// The object graph shared by Android and iOS. Each platform supplies what only it can make
// (the HTTP engine, the opened database, the DataStore, a dispatcher) and gets back the same
// providers, stores and repositories. Android reads the bindings through `SharedGraphModule`
// in :app; iOS builds the graph in `AppGraph`.
kotlin {
    android {
        namespace = "com.orbin.graph"
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":core:data"))
            api(project(":storage"))
            api(project(":provider:api"))
            implementation(project(":provider:vichan"))
            implementation(project(":provider:lynxchan"))
            implementation(project(":provider:common"))
            api(libs.ktor.client.core)
            api(libs.kotlinx.serialization.json)
            api(libs.kotlinx.coroutines.core)
            // OrbinDatabase is a RoomDatabase, which :storage keeps as an implementation detail.
            implementation(libs.room.runtime)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}
