package com.orbin.presentation.settings

import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.UpdateStatus
import com.orbin.presentation.runOnMain
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.SiteDetector
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Backup, updates, cache measurement, and a second site add. Split so the main test class stays small. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsFollowUpTest {
    @Test
    fun exportFailureIsReported() =
        runOnMain {
            val harness = harness()
            harness.services.exportFails = true
            harness.model.onIntent(SettingsIntent.Activate("exportBackup"))
            advanceUntilIdle()
            assertEquals(SettingsCopy.BACKUP_FAILED, harness.page().notice?.copy)
        }

    @Test
    fun aNewerReleaseIsOffered() =
        runOnMain {
            val harness = harness()
            harness.updates.next =
                OrbinResult.Success(
                    UpdateStatus.Available(
                        "v1",
                        "One",
                        "https://example.com",
                        "https://example.com/a.apk",
                        "https://example.com/a.sha256",
                    ),
                )
            harness.model.onIntent(SettingsIntent.Activate("checkUpdates"))
            advanceUntilIdle()
            assertEquals("One", harness.services.offered)
            assertEquals("One", harness.page().snapshot.updateName)
        }

    @Test
    fun appearedRemeasuresTheCaches() =
        runOnMain {
            listOf(false, true).forEach { redesign ->
                val harness = harness(redesign = redesign)
                advanceUntilIdle()
                val measured = harness.services.calls.count { it == "imageCacheBytes" }
                assertTrue(measured >= 1, "redesign=$redesign")
                harness.services.imageBytes = 2 * 1024
                harness.services.videoBytes = 5 * 1024 * 1024
                harness.model.onIntent(SettingsIntent.Appeared)
                advanceUntilIdle()
                val again = harness.services.calls.count { it == "imageCacheBytes" }
                assertTrue(again > measured, "redesign=$redesign")
                assertEquals("2 KB", harness.page().snapshot.imageCacheLabel)
                assertEquals("5 MB", harness.page().snapshot.videoCacheLabel)
            }
        }

    @Test
    fun oneAddWaitsWhileAnotherIsRunning() =
        runOnMain {
            val gate = CompletableDeferred<com.orbin.provider.api.SiteDetection>()
            val harness = harness(detector = SiteDetector { gate.await() })
            harness.model.onIntent(SettingsIntent.SiteDraft("https://one.example"))
            harness.model.onIntent(SettingsIntent.AddSite)
            advanceUntilIdle()
            assertTrue(harness.page().addingSite)
            harness.model.onIntent(SettingsIntent.SiteDraft("https://two.example"))
            harness.model.onIntent(SettingsIntent.AddSite)
            gate.complete(
                com.orbin.provider.api.SiteDetection
                    .Found(EngineKind.VICHAN),
            )
            advanceUntilIdle()
            assertEquals(
                listOf("one.example"),
                harness.userSites.sites.value
                    .map { it.address.host },
            )
        }
}
