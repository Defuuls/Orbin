plugins {
    alias(libs.plugins.orbin.android.application)
    alias(libs.plugins.orbin.android.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.androidx.baselineprofile)
}

val orbinVersionCode = providers.gradleProperty("orbin.versionCode").get().toInt()
val orbinVersionName = providers.gradleProperty("orbin.versionName").get()

android {
    namespace = "com.orbin.app"

    defaultConfig {
        applicationId = "com.orbin.app"
        // Declared in gradle.properties so the two shipped APKs cannot drift apart in version.
        versionCode = orbinVersionCode
        versionName = orbinVersionName
        testInstrumentationRunner = "com.orbin.app.HiltTestRunner"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("release")
        }
        // The baseline-profile plugin creates these release-shaped target variants lazily.
        // Fixtures must never enter the normal debug or shipped release source sets.
        configureEach {
            if (name == "benchmarkRelease" || name == "nonMinifiedRelease") {
                sourceSets.getByName(name) {
                    kotlin.directories.add("src/benchmark/kotlin")
                    res.directories.add("src/benchmark/res")
                }
                // The fixture calls the redesigned feed and thread entry points. Only these
                // variants compile that source, so the shipping app does not take this edge.
                project.dependencies.add("${name}Implementation", project(":ui"))
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

extensions.configure<com.android.build.api.variant.ApplicationAndroidComponentsExtension> {
    // The profile plugin copies release's source-set manifest during finalizeDsl. Append fixtures
    // through the variant API afterward, preserving release's own manifest and production builds.
    onVariants(selector().withBuildType("benchmarkRelease")) { variant ->
        variant.sources.manifests.addStaticManifestFile("src/benchmarkRelease/AndroidManifest.xml")
    }
    onVariants(selector().withBuildType("nonMinifiedRelease")) { variant ->
        variant.sources.manifests.addStaticManifestFile("src/nonMinifiedRelease/AndroidManifest.xml")
    }
}

baselineProfile {
    filter {
        // Fixture orchestration is not shipped; keep only the production paths it exercises.
        exclude("com.orbin.app.benchmark.**")
    }
}

dependencies {
    implementation(libs.kermit)
    // Architecture layers
    implementation(project(":domain"))
    implementation(project(":presentation"))
    implementation(project(":ui"))
    implementation(project(":core:data"))
    implementation(project(":data"))
    implementation(project(":core:graph"))
    implementation(project(":network"))
    implementation(project(":media"))
    implementation(project(":platform"))
    implementation(project(":core:common-android"))
    implementation(project(":core:model"))
    implementation(project(":core:ui"))
    implementation(project(":core:reader"))
    implementation(project(":core:designsystem"))

    // Providers (registered via Hilt @IntoSet)

    // Feature modules
    implementation(project(":presentation"))
    implementation(project(":ui"))
    implementation(project(":ui-next"))
    implementation(project(":ui-sync"))
    implementation(project(":ui"))
    implementation(project(":presentation"))
    implementation(project(":feature:home"))
    implementation(project(":feature:board"))
    implementation(project(":feature:thread"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:search"))
    implementation(project(":feature:gallery"))
    implementation(project(":feature:downloads"))
    implementation(project(":feature:onboarding"))

    // Compose + framework
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.window.size)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    implementation(libs.kotlinx.serialization.json)

    // Applies the baseline profile on devices without Play's profile delivery.
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":benchmark"))

    debugImplementation(libs.compose.ui.tooling)

    testImplementation(project(":core:testing"))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.truth)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(project(":core:testing"))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.hilt.android.testing)
    androidTestImplementation(libs.androidx.datastore.preferences)
    androidTestImplementation(libs.room.runtime)
    // Video characterization (CH) scenarios: a scripted HTTPS origin for the loopback server.
    androidTestImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.okhttp.tls)
    kspAndroidTest(libs.hilt.compiler)
    implementation(libs.slf4j.nop)
    debugImplementation(libs.compose.ui.test.manifest)
}
