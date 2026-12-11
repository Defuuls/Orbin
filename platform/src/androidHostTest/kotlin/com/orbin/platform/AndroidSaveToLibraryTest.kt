package com.orbin.platform

import android.app.Application
import android.os.Environment
import android.provider.MediaStore
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Private copies stay in the app Downloads directory. Gallery writes require consent. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidSaveToLibraryTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    @Test
    fun aPrivateCopyLandsInAppDownloadsAndKeepsTheBytes() =
        runTest {
            val source = staged("private-plain.jpg", byteArrayOf(1, 2, 3, 4))
            val copied = AndroidLibraryStore(app).copyPrivate(source.absolutePath, "private-plain.jpg")

            val dest = File(checkNotNull(copied))
            assertThat(dest.isFile).isTrue()
            assertThat(dest.readBytes()).isEqualTo(byteArrayOf(1, 2, 3, 4))
            assertThat(dest.parentFile!!.canonicalPath).isEqualTo(appDownloadsDir(app).canonicalPath)
            assertThat(namedImages("private-plain.jpg")).isEqualTo(0)
        }

    @Test
    fun aTraversalNameCannotLeaveTheDownloadsDirectory() =
        runTest {
            val source = staged("inside-traversal.jpg", byteArrayOf(9))
            val copied = AndroidLibraryStore(app).copyPrivate(source.absolutePath, "../outside-traversal.jpg")

            val dest = File(checkNotNull(copied))
            assertThat(dest.name).isEqualTo("outside-traversal.jpg")
            assertThat(dest.parentFile!!.canonicalPath).isEqualTo(appDownloadsDir(app).canonicalPath)
        }

    @Test
    fun aSecondCopyDoesNotClobberTheFirst() =
        runTest {
            val source = staged("twice.jpg", byteArrayOf(1))
            val store = AndroidLibraryStore(app)
            val first = File(checkNotNull(store.copyPrivate(source.absolutePath, "twice.jpg")))
            val second = File(checkNotNull(store.copyPrivate(source.absolutePath, "twice.jpg")))

            assertThat(first.name).isEqualTo("twice.jpg")
            assertThat(second.name).isEqualTo("twice (2).jpg")
            assertThat(first.isFile).isTrue()
            assertThat(second.isFile).isTrue()
        }

    @Test
    fun aMissingSourceIsNotCreated() =
        runTest {
            val copied = AndroidLibraryStore(app).copyPrivate(File(app.cacheDir, "missing.jpg").absolutePath, "a.jpg")

            assertThat(copied).isNull()
            assertThat(appDownloadsDir(app).list().orEmpty()).isEmpty()
        }

    @Test
    fun photosWithoutConsentDoesNotInsertAGalleryRow() =
        runTest {
            val source = staged("denied.jpg", byteArrayOf(1, 2, 3))
            val result =
                AndroidLibraryStore(app).exportToPhotos(
                    source.absolutePath,
                    "denied.jpg",
                    "image/jpeg",
                    PhotosConsent(granted = false),
                )

            assertThat(result).isEqualTo(StoreExport.Denied)
            assertThat(namedImages("denied.jpg")).isEqualTo(0)
        }

    @Test
    fun webmIsNotSentToTheGallery() =
        runTest {
            val source = staged("clip.webm", byteArrayOf(1))
            val result =
                AndroidLibraryStore(app).exportToPhotos(
                    source.absolutePath,
                    "clip.webm",
                    "video/webm",
                    PhotosConsent(granted = true),
                )

            assertThat(result).isEqualTo(StoreExport.Denied)
            assertThat(namedImages("clip.webm")).isEqualTo(0)
            assertThat(namedVideos("clip.webm")).isEqualTo(0)
        }

    @Test
    fun aConsentedPhotoIsPublishedToTheGallery() =
        runTest {
            val source = staged("published.jpg", byteArrayOf(7, 8, 9))
            val result =
                AndroidLibraryStore(app).exportToPhotos(
                    source.absolutePath,
                    "published.jpg",
                    "image/jpeg",
                    PhotosConsent(granted = true),
                )

            assertThat(result).isInstanceOf(StoreExport.Saved::class.java)
            assertThat(namedImages("published.jpg")).isEqualTo(1)
        }

    @Test
    fun theAppDownloadsDirectoryIsNotPublicStorage() {
        val dir = appDownloadsDir(app)
        val public = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

        assertThat(dir.canonicalPath).doesNotContain(public.canonicalPath)
        assertThat(dir.name).isEqualTo("Orbin")
    }

    private fun staged(
        name: String,
        bytes: ByteArray,
    ): File = File(app.cacheDir, name).apply { writeBytes(bytes) }

    private fun namedImages(name: String): Int = count(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, name)

    private fun namedVideos(name: String): Int = count(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, name)

    private fun count(
        uri: android.net.Uri,
        name: String,
    ): Int =
        app.contentResolver
            .query(
                uri,
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                arrayOf(name),
                null,
            )?.use { it.count } ?: 0
}
