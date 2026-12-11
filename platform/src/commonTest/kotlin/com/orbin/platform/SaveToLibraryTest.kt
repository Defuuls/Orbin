package com.orbin.platform

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SaveToLibraryTest {
    @Test
    fun aPrivateSaveCopiesAndRegistersAndDoesNotExport() =
        runTest {
            val store = FakeStore()
            val list = FakeDownloads()
            val library = library(store, list)
            val result =
                library.save(
                    file("a.jpg"),
                    LibraryDestination.PrivateDownloads,
                    PhotosConsent(granted = false),
                )

            val saved = assertIs<SaveResult.Private>(result)
            assertEquals("/downloads/a.jpg", saved.path)
            assertEquals("a.jpg", saved.fileName)
            assertEquals(1, list.entries.size)
            assertTrue(list.entries.single().privateFile)
            assertEquals("https://files.example/a.jpg", list.entries.single().sourceUrl)
            assertTrue(store.exports.isEmpty())
        }

    @Test
    fun photosWithoutConsentWritesNothing() =
        runTest {
            val store = FakeStore()
            val list = FakeDownloads()
            val result =
                library(store, list).save(
                    file("a.jpg"),
                    LibraryDestination.Photos,
                    PhotosConsent(granted = false),
                )

            assertIs<SaveResult.NeedsConsent>(result)
            assertTrue(store.copies.isEmpty())
            assertTrue(store.exports.isEmpty())
            assertTrue(list.entries.isEmpty())
        }

    @Test
    fun aConsentedPhotoExportsAndIsListedAsPublic() =
        runTest {
            val store = FakeStore()
            val list = FakeDownloads()
            val result =
                library(store, list).save(
                    file("a.jpg"),
                    LibraryDestination.Photos,
                    PhotosConsent(granted = true),
                )

            assertIs<SaveResult.Photos>(result)
            assertEquals("a.jpg", store.exports.single())
            assertEquals(false, list.entries.single().privateFile)
        }

    @Test
    fun aContentUriDoesNotReplaceThePhotosFileName() =
        runTest {
            val store =
                FakeStore(export = StoreExport.Saved("content://media/external/images/media/12345"))
            val list = FakeDownloads()
            val result =
                library(store, list).save(
                    file("Album/evening.jpg"),
                    LibraryDestination.Photos,
                    PhotosConsent(granted = true),
                )

            assertEquals("evening.jpg", assertIs<SaveResult.Photos>(result).fileName)
            assertEquals("evening.jpg", list.entries.single().fileName)
            assertEquals("content://media/external/images/media/12345", list.entries.single().path)
        }

    @Test
    fun aFilePhotosCannotHoldStaysPrivateEvenWhenPhotosWasAsked() =
        runTest {
            val store = FakeStore()
            val list = FakeDownloads()
            val result =
                library(store, list).save(
                    file("clip.webm"),
                    LibraryDestination.Photos,
                    PhotosConsent(granted = true),
                )

            assertIs<SaveResult.Private>(result)
            assertTrue(store.exports.isEmpty())
            assertTrue(list.entries.single().privateFile)
        }

    @Test
    fun aMissingFileDoesNotRegister() =
        runTest {
            val store = FakeStore(copy = null)
            val list = FakeDownloads()
            val result =
                library(store, list).save(
                    file("a.jpg"),
                    LibraryDestination.PrivateDownloads,
                    PhotosConsent(granted = false),
                )

            assertEquals(SaveFailure.Storage, assertIs<SaveResult.Failed>(result).reason)
            assertTrue(list.entries.isEmpty())
        }

    @Test
    fun aListRejectionIsAFailedSave() =
        runTest {
            val list = FakeDownloads(accept = false)
            val result =
                library(FakeStore(), list).save(
                    file("a.jpg"),
                    LibraryDestination.PrivateDownloads,
                    PhotosConsent(granted = false),
                )

            assertEquals(SaveFailure.List, assertIs<SaveResult.Failed>(result).reason)
        }

    @Test
    fun aRefusedFileIsNotCopied() =
        runTest {
            val store = FakeStore()
            val blocked = library(store, FakeDownloads()) { false }
            val result =
                blocked.save(
                    file("a.jpg"),
                    LibraryDestination.PrivateDownloads,
                    PhotosConsent(granted = false),
                )

            assertEquals(SaveFailure.Refused, assertIs<SaveResult.Failed>(result).reason)
            assertTrue(store.copies.isEmpty())
        }

    @Test
    fun anInsecureAddressIsRefusedBeforeTheCopy() =
        runTest {
            val store = FakeStore()
            val result =
                library(store, FakeDownloads()).save(
                    file("a.jpg").copy(sourceUrl = "http://files.example/a.jpg"),
                    LibraryDestination.PrivateDownloads,
                    PhotosConsent(granted = false),
                )

            assertEquals(SaveFailure.Refused, assertIs<SaveResult.Failed>(result).reason)
            assertTrue(store.copies.isEmpty())
        }

    @Test
    fun aBlankPathIsMissing() =
        runTest {
            val result =
                library(FakeStore(), FakeDownloads()).save(
                    file("a.jpg").copy(path = "  "),
                    LibraryDestination.PrivateDownloads,
                    PhotosConsent(granted = false),
                )

            assertEquals(SaveFailure.Missing, assertIs<SaveResult.Failed>(result).reason)
        }

    @Test
    fun photosDeniedByTheSystemDoesNotJoinTheList() =
        runTest {
            val list = FakeDownloads()
            val store = FakeStore(export = StoreExport.Denied)
            val result =
                library(store, list).save(
                    file("a.jpg"),
                    LibraryDestination.Photos,
                    PhotosConsent(granted = true),
                )

            assertEquals(SaveFailure.PhotosDenied, assertIs<SaveResult.Failed>(result).reason)
            assertTrue(list.entries.isEmpty())
        }

    @Test
    fun aFailedPhotosWriteIsStorage() =
        runTest {
            val result =
                library(FakeStore(export = StoreExport.Failed), FakeDownloads()).save(
                    file("a.jpg"),
                    LibraryDestination.Photos,
                    PhotosConsent(granted = true),
                )

            assertEquals(SaveFailure.Storage, assertIs<SaveResult.Failed>(result).reason)
        }
}

class LibraryFilesTest {
    @Test
    fun kindsFollowTheExtensionAndWebmStaysOutOfPhotos() {
        assertEquals(LibraryMediaKind.Photo, libraryMediaKind("Shot.JPG"))
        assertEquals(LibraryMediaKind.Photo, libraryMediaKind("a.jpeg"))
        assertEquals(LibraryMediaKind.Photo, libraryMediaKind("a.png"))
        assertEquals(LibraryMediaKind.Photo, libraryMediaKind("a.gif"))
        assertEquals(LibraryMediaKind.Photo, libraryMediaKind("a.heic"))
        assertEquals(LibraryMediaKind.Photo, libraryMediaKind("a.webp"))
        assertEquals(LibraryMediaKind.Video, libraryMediaKind("clip.mp4"))
        assertEquals(LibraryMediaKind.Video, libraryMediaKind("clip.m4v"))
        assertEquals(LibraryMediaKind.Video, libraryMediaKind("clip.mov"))
        assertEquals(LibraryMediaKind.Other, libraryMediaKind("clip.webm"))
        assertEquals(LibraryMediaKind.Other, libraryMediaKind("notes.pdf"))
        assertEquals(LibraryMediaKind.Other, libraryMediaKind("song.mp3"))
    }

    @Test
    fun onlyHttpsWithAHostIsAccepted() {
        assertEquals(LibrarySource.Accepted, librarySource("https://files.example/a.jpg"))
        assertEquals(LibrarySource.Accepted, librarySource("  HTTPS://Files.Example/a.jpg  "))
        assertEquals(LibrarySource.Refused, librarySource("http://files.example/a.jpg"))
        assertEquals(LibrarySource.Refused, librarySource("https://"))
        assertEquals(LibrarySource.Refused, librarySource("https://user@files.example/a.jpg"))
        assertEquals(LibrarySource.Refused, librarySource("file:///tmp/a.jpg"))
        assertEquals(LibrarySource.Refused, librarySource(""))
    }

    @Test
    fun namesLoseTraversalAndTheNextFreeCopyIsChosen() {
        assertEquals("outside.jpg", libraryFileName("../outside.jpg"))
        assertEquals("bar.jpg", libraryFileName("foo/bar.jpg"))
        assertEquals("bar.jpg", libraryFileName("foo\\bar.jpg"))
        assertEquals("_", libraryFileName(".."))
        assertEquals("download", libraryFileName("   "))
        assertEquals("a.jpg", libraryCopyName("a.jpg", emptySet()))
        assertEquals("a (2).jpg", libraryCopyName("a.jpg", setOf("a.jpg")))
        assertEquals("a (3).jpg", libraryCopyName("a.jpg", setOf("a.jpg", "a (2).jpg")))
        assertEquals("readme (2)", libraryCopyName("readme", setOf("readme")))
    }

    @Test
    fun photosStayBlockedUntilConsentAndNeverForOtherFiles() {
        assertEquals(StoreExport.Denied, blockedPhotosExport(LibraryMediaKind.Photo, PhotosConsent(granted = false)))
        assertEquals(StoreExport.Denied, blockedPhotosExport(LibraryMediaKind.Video, PhotosConsent(granted = false)))
        assertEquals(StoreExport.Denied, blockedPhotosExport(LibraryMediaKind.Other, PhotosConsent(granted = true)))
        assertEquals(null, blockedPhotosExport(LibraryMediaKind.Photo, PhotosConsent(granted = true)))
    }
}

private fun library(
    store: FakeStore,
    downloads: FakeDownloads,
    permit: (LibraryFile) -> Boolean = { true },
) = SaveToLibrary(store, downloads, permit)

private fun file(name: String) =
    LibraryFile(
        path = "/staged/$name",
        fileName = name,
        mimeType = "image/jpeg",
        sourceUrl = "https://files.example/$name",
    )

private class FakeStore(
    private val copy: String? = "/downloads/a.jpg",
    private val export: StoreExport = StoreExport.Saved("photos://a.jpg"),
) : LibraryStore {
    val copies = mutableListOf<String>()
    val exports = mutableListOf<String>()

    override suspend fun copyPrivate(
        sourcePath: String,
        fileName: String,
    ): String? {
        copies += fileName
        return if (copy == null) null else "/downloads/$fileName"
    }

    override suspend fun exportToPhotos(
        sourcePath: String,
        fileName: String,
        mimeType: String?,
        consent: PhotosConsent,
    ): StoreExport {
        check(consent.granted) { "exported without consent" }
        exports += fileName
        return export
    }
}

private class FakeDownloads(
    private val accept: Boolean = true,
) : DownloadsList {
    val entries = mutableListOf<ListedDownload>()

    override suspend fun register(entry: ListedDownload): Boolean {
        entries += entry
        return accept
    }
}
