package com.orbin.app.navigation

import com.google.common.truth.Truth.assertThat
import com.orbin.platform.LibraryStore
import com.orbin.platform.ListedDownload
import com.orbin.platform.PhotosConsent
import com.orbin.platform.SaveFailure
import com.orbin.platform.SaveResult
import com.orbin.platform.SaveToLibrary
import com.orbin.platform.StoreExport
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DisplayedFileSaverTest {
    @Test
    fun aPrivateSaveStagesCopiesAndRegisters() =
        runTest {
            val harness = harness()
            val result = harness.saver.save(request(privateSavedFiles = true))

            val saved = result as SaveResult.Private
            assertThat(saved.fileName).isEqualTo("evening.jpg")
            assertThat(harness.staged).containsExactly("https://files.example/evening.jpg")
            assertThat(harness.store.exports).isEmpty()
            assertThat(harness.listed).hasSize(1)
            assertThat(harness.listed.single().privateFile).isTrue()
            assertThat(harness.enqueued).isEmpty()
        }

    @Test
    fun askBeforePhotosDoesNotStageOrCopy() =
        runTest {
            val harness = harness()
            val off = harness.saver.save(request(privateSavedFiles = false, askBeforePhotos = false))
            val on = harness.saver.save(request(privateSavedFiles = false, askBeforePhotos = true))

            assertThat(off).isEqualTo(SaveResult.NeedsConsent)
            assertThat(on).isEqualTo(SaveResult.NeedsConsent)
            assertThat(harness.staged).isEmpty()
            assertThat(harness.store.copies).isEmpty()
            assertThat(harness.store.exports).isEmpty()
            assertThat(harness.listed).isEmpty()
        }

    @Test
    fun consentExportsToPhotosAndListsIt() =
        runTest {
            val harness = harness()
            val result = harness.saver.save(request(privateSavedFiles = false, consented = true))

            assertThat(result).isInstanceOf(SaveResult.Photos::class.java)
            assertThat(harness.store.exports).containsExactly("evening.jpg")
            assertThat(harness.listed.single().privateFile).isFalse()
        }

    @Test
    fun webmStaysPrivateEvenAfterConsent() =
        runTest {
            val harness = harness()
            val result =
                harness.saver.save(
                    request(fileName = "clip.webm", privateSavedFiles = false, consented = true),
                )

            assertThat(result).isInstanceOf(SaveResult.Private::class.java)
            assertThat(harness.store.exports).isEmpty()
            assertThat(harness.listed.single().privateFile).isTrue()
        }

    @Test
    fun aPrivateSaveWithoutALocalFileJoinsTheDownloadQueue() =
        runTest {
            val harness = harness(stagePath = null)
            val result = harness.saver.save(request(privateSavedFiles = true))

            assertThat(result).isEqualTo(SaveResult.Queued)
            assertThat(harness.enqueued).containsExactly("https://files.example/evening.jpg" to true)
            assertThat(harness.store.copies).isEmpty()
        }

    @Test
    fun aPhotosSaveWithoutALocalFileDoesNotExport() =
        runTest {
            val harness = harness(stagePath = null)
            val result = harness.saver.save(request(privateSavedFiles = false, consented = true))

            assertThat(result).isEqualTo(SaveResult.Failed(SaveFailure.Missing))
            assertThat(harness.enqueued).isEmpty()
            assertThat(harness.store.exports).isEmpty()
        }

    @Test
    fun aQueueFailureIsReported() =
        runTest {
            val harness = harness(stagePath = null, enqueueId = -1L)
            val result = harness.saver.save(request(privateSavedFiles = true))

            assertThat(result).isEqualTo(SaveResult.Failed(SaveFailure.Storage))
        }

    @Test
    fun aFilteredNameIsRefusedBeforeStaging() =
        runTest {
            val harness = harness()
            val result = harness.saver.save(request(fileName = "cp.webm", privateSavedFiles = true))

            assertThat(result).isEqualTo(SaveResult.Failed(SaveFailure.Refused))
            assertThat(harness.staged).isEmpty()
            assertThat(harness.store.copies).isEmpty()
        }

    @Test
    fun anInsecureAddressIsRefused() =
        runTest {
            val harness = harness()
            val result =
                harness.saver.save(
                    request(sourceUrl = "http://files.example/evening.jpg", privateSavedFiles = true),
                )

            assertThat(result).isEqualTo(SaveResult.Failed(SaveFailure.Refused))
            assertThat(harness.staged).isEmpty()
        }

    @Test
    fun aListRejectionSurfacesAfterTheCopy() =
        runTest {
            val harness = harness(listAccepts = false)
            val result = harness.saver.save(request(privateSavedFiles = true))

            assertThat(result).isEqualTo(SaveResult.Failed(SaveFailure.List))
            assertThat(harness.store.copies).hasSize(1)
        }
}

private fun request(
    fileName: String = "evening.jpg",
    sourceUrl: String = "https://files.example/evening.jpg",
    privateSavedFiles: Boolean = true,
    askBeforePhotos: Boolean = true,
    consented: Boolean = false,
) = DisplayedSave(fileName, sourceUrl, privateSavedFiles, askBeforePhotos, consented)

private fun harness(
    stagePath: String? = "/staged/evening.jpg",
    enqueueId: Long = 4L,
    listAccepts: Boolean = true,
): Harness {
    val store = RecordingStore()
    val listed = mutableListOf<ListedDownload>()
    val staged = mutableListOf<String>()
    val enqueued = mutableListOf<Pair<String, Boolean>>()
    val saver =
        DisplayedFileSaver(
            library =
                SaveToLibrary(
                    store,
                    { entry ->
                        listed += entry
                        listAccepts
                    },
                ) { _ -> true },
            stage = { url, _ ->
                staged += url
                stagePath
            },
            enqueue = { url, _, privateTarget ->
                enqueued += url to privateTarget
                enqueueId
            },
        )
    return Harness(saver, store, listed, staged, enqueued)
}

private class Harness(
    val saver: DisplayedFileSaver,
    val store: RecordingStore,
    val listed: List<ListedDownload>,
    val staged: List<String>,
    val enqueued: List<Pair<String, Boolean>>,
)

private class RecordingStore : LibraryStore {
    val copies = mutableListOf<String>()
    val exports = mutableListOf<String>()

    override suspend fun copyPrivate(
        sourcePath: String,
        fileName: String,
    ): String? {
        copies += fileName
        return "/downloads/$fileName"
    }

    override suspend fun exportToPhotos(
        sourcePath: String,
        fileName: String,
        mimeType: String?,
        consent: PhotosConsent,
    ): StoreExport {
        check(consent.granted)
        exports += fileName
        return StoreExport.Saved("photos://$fileName")
    }
}
