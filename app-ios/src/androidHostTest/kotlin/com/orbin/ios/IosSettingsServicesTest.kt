package com.orbin.ios

import com.orbin.presentation.settings.DeviceSyncState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class IosSettingsServicesTest {
    @Test
    fun eachClearStepReachesItsOwnReaderCleanup() =
        runTest {
            val reader = RecordingReader()
            val services = services(reader)
            services.clearImageCache()
            assertEquals(listOf("images"), reader.steps)
            services.clearVideoCache()
            assertEquals(listOf("images", "video"), reader.steps)
            services.clearDeviceActivity()
            assertEquals(listOf("images", "video", "reader"), reader.steps)
        }

    @Test
    fun deviceSyncMirrorsTheCloudControllersState() =
        runTest {
            val cloud = cloud()
            val services = services(RecordingReader(), cloud)
            val state = cloud.state.value
            assertEquals(
                DeviceSyncState(enabled = state.enabled, available = state.available, detail = state.detail),
                services.deviceSync.first(),
            )
        }

    private fun TestScope.cloud() = CloudSyncController(NoLocal, NoTransport, backgroundScope, { true }, { false }, {})

    private fun TestScope.services(
        reader: ReaderCleanup,
        cloud: CloudSyncController = cloud(),
    ) = IosSettingsServices(
        IosBackup(
            settings = FakeSettings(),
            boardPreferences = FakeBoardPreferences(),
            bookmarks = FakeBookmarks(),
            providers = emptyList(),
            files = NoFiles,
            scope = backgroundScope,
            appVersion = "1",
            isAuthorized = { true },
        ),
        cloud,
        reader,
    )

    private class RecordingReader : ReaderCleanup {
        val steps = mutableListOf<String>()

        override suspend fun clearImageCaches() {
            steps += "images"
        }

        override suspend fun clearVideoCache() {
            steps += "video"
        }

        override suspend fun clearReaderState() {
            steps += "reader"
        }
    }

    private object NoFiles : BackupFiles {
        override suspend fun share(
            fileName: String,
            contents: String,
        ) = false

        override suspend fun pick(): String? = null
    }

    private object NoLocal : CloudSyncLocalStore {
        override suspend fun snapshot() = emptyList<CloudSyncItem>()

        override suspend fun apply(items: List<CloudSyncItem>) = Unit

        override suspend fun rememberSynced(items: List<CloudSyncItem>) = Unit
    }

    private object NoTransport : CloudSyncTransport {
        override suspend fun availability() = CloudAvailability(false, "Off")

        override suspend fun fetch(known: List<CloudSyncItem>) = emptyList<CloudSyncItem>()

        override suspend fun save(items: List<CloudSyncItem>) = Unit

        override suspend fun deleteAll() = Unit
    }
}
