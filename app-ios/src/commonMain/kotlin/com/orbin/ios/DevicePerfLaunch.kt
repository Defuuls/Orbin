package com.orbin.ios

/**
 * Explicit switch for the on-device performance fixture.
 *
 * Release builds honour it. It is off unless the process was launched with the argument or the
 * environment variable, so App Store launches never enter the fixture and never read its clips.
 * The debug-only `-OrbinUITestBundledDirectory` flag is a different switch and does not enable this.
 */
const val DEVICE_PERF_ARGUMENT = "-OrbinDevicePerfFixture"
const val DEVICE_PERF_ENVIRONMENT = "ORBIN_DEVICE_PERF_FIXTURE"

fun devicePerfFixtureRequested(
    arguments: List<String>,
    environmentValue: String?,
): Boolean = DEVICE_PERF_ARGUMENT in arguments || environmentValue == "1"
