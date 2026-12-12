plugins {
    alias(libs.plugins.orbin.kmp.library)
}

// The clean-room video playback core (docs/media/video-playback-spec.md): the playback state
// machine, its fail clocks, player-pool arbitration and the preload set. Pure Kotlin with an
// injected clock, so every rule is tested on virtual time. Engines (ExoPlayer, AVPlayer) and the
// loopback server live in the platform modules and drive this core through narrow interfaces.
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
