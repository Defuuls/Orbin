plugins {
    alias(libs.plugins.orbin.android.library)
}

// The Android half of the clean-room video playback (docs/media/video-playback-spec.md): the
// ExoPlayer engine the :playback core drives. PR3 adds the loopback server here. It depends on
// :playback and nothing else in the project, which keeps it away from the previous playback in
// :media (scripts/validate_architecture.py enforces that).
android {
    namespace = "com.orbin.playback.android"
}

dependencies {
    api(project(":playback"))

    // The engine hands screens a Media3 Player to draw into, so Media3's player types are API.
    api(libs.media3.exoplayer)
    api(libs.media3.common)

    // The disk cache's downloads (PR3a) fetch with the app's own OkHttp client, passed in.
    api(libs.okhttp)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.media3.test.utils)
    testImplementation(libs.media3.test.utils.robolectric)
}

// This module is new and small, so it holds a far higher bar than the repo-wide floor. A few lines
// only run on a device (decoder teardown timing); everything else is covered on the JVM.
kover {
    reports {
        verify {
            rule {
                minBound(90)
            }
        }
    }
}
