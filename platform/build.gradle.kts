plugins {
    alias(libs.plugins.orbin.kmp.android)
}

// The native islands both apps reach through narrow interfaces (plan decision A4): the system share
// sheet, the clipboard, and SaveToLibrary. Video stays out until the clean-room integration.
// Nothing here knows about screens, data or the network: files arrive already staged, and fetching
// them stays in :media and :app-ios.
kotlin {
    android {
        namespace = "com.orbin.platform"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
        }
        androidMain.dependencies {
            // FileProvider, for handing a staged file to the receiving app.
            implementation(libs.androidx.core.ktx)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.truth)
            implementation(libs.robolectric)
        }
    }
}
