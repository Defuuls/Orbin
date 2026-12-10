package com.orbin.platform

import android.app.Application
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** The intents and clips handed to the system. Pinned from `:media` before sharing moved here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidShareSheetTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val uri = Uri.parse("content://com.orbin.app.fileprovider/shared-media/abc/1234.webm")

    @Test
    fun aFileIsSentAsAStreamTheReceiverMayReadOnce() {
        val send = fileSendIntent(uri, "video/webm", "1234.webm")

        assertThat(send.action).isEqualTo(Intent.ACTION_SEND)
        assertThat(send.type).isEqualTo("video/webm")
        assertThat(send.streamExtra()).isEqualTo(uri)
        assertThat(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotEqualTo(0)
        assertThat(
            send.clipData!!
                .description.label
                .toString(),
        ).isEqualTo("1234.webm")
        assertThat(send.clipData!!.itemCount).isEqualTo(1)
        assertThat(send.clipData!!.getItemAt(0).uri).isEqualTo(uri)
        assertThat(send.hasExtra(Intent.EXTRA_TEXT)).isFalse()
    }

    @Test
    fun aClipLabelIsKeptVerbatim() {
        val send = fileSendIntent(uri, "image/png", "A post (1).png")

        assertThat(
            send.clipData!!
                .description.label
                .toString(),
        ).isEqualTo("A post (1).png")
    }

    @Test
    fun aLinkIsSentAsPlainTextWithNoFileAccess() {
        val send = textSendIntent("https://example.test/src/9876.mp4", null)

        assertThat(send.action).isEqualTo(Intent.ACTION_SEND)
        assertThat(send.type).isEqualTo("text/plain")
        assertThat(send.getStringExtra(Intent.EXTRA_TEXT)).isEqualTo("https://example.test/src/9876.mp4")
        assertThat(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isEqualTo(0)
        assertThat(send.clipData).isNull()
    }

    @Test
    fun textAndLinkAreSentOnSeparateLines() {
        val send = textSendIntent("A thread", "https://example.test/g/thread/1")

        assertThat(send.getStringExtra(Intent.EXTRA_TEXT)).isEqualTo("A thread\nhttps://example.test/g/thread/1")
    }

    @Test
    fun blankTextLeavesOnlyTheLink() {
        val send = textSendIntent("  ", "https://example.test/g/thread/1")

        assertThat(send.getStringExtra(Intent.EXTRA_TEXT)).isEqualTo("https://example.test/g/thread/1")
    }

    @Test
    fun aBlankLinkIsLeftOut() {
        assertThat(textSendIntent("Text", "").getStringExtra(Intent.EXTRA_TEXT)).isEqualTo("Text")
        assertThat(textSendIntent("Text", "   ").getStringExtra(Intent.EXTRA_TEXT)).isEqualTo("Text")
    }

    @Test
    fun aPaddedLinkIsTrimmed() {
        val send = textSendIntent("Post", "  https://example.test/g/thread/1\n")

        assertThat(send.getStringExtra(Intent.EXTRA_TEXT)).isEqualTo("Post\nhttps://example.test/g/thread/1")
        assertThat(normalizedShareLink("  https://example.test/g/thread/1\n"))
            .isEqualTo("https://example.test/g/thread/1")
    }

    @Test
    fun anInvalidLinkIsLeftOut() {
        assertThat(textSendIntent("Post", "not a url").getStringExtra(Intent.EXTRA_TEXT)).isEqualTo("Post")
        assertThat(normalizedShareLink("not a url")).isNull()
        assertThat(normalizedShareLink("https://ex ample.test")).isNull()
    }

    @Test
    fun onlyHttpAndHttpsLinksWithAHostAreShared() {
        assertThat(normalizedShareLink("  HTTPS://Example.TEST/a  ")).isEqualTo("HTTPS://Example.TEST/a")
        assertThat(normalizedShareLink("mailto:a@b.test")).isNull()
        assertThat(normalizedShareLink("tel:+15551212")).isNull()
        assertThat(normalizedShareLink("ftp://example.test/a")).isNull()
        assertThat(normalizedShareLink("https://")).isNull()
        assertThat(normalizedShareLink("https:///missing-host")).isNull()
        assertThat(normalizedShareLink("   ")).isNull()
        assertThat(normalizedShareLink(null)).isNull()
        assertThat(normalizedShareLink("http://[bad")).isNull()
        assertThat(normalizedShareLink("https://user@")).isNull()
        assertThat(normalizedShareLink("https://user@host/x")).isNull()
        assertThat(normalizedShareLink("http://[::1]/ok")).isEqualTo("http://[::1]/ok")
        assertThat(normalizedShareLink("https://exa<mple.test/a")).isNull()
    }

    @Test
    fun aMissingMimeTypeIsAWildcard() {
        assertThat(fileSendIntent(uri, null, "file").type).isEqualTo("*/*")
    }

    @Test
    fun blankTextAndNoLinkDoesNotOpenASheet() {
        assertThat(AndroidShareSheet(app).shareText("   ", null)).isFalse()
        assertThat(AndroidShareSheet(app).shareText(" \n ", "   ")).isFalse()
        assertThat(AndroidShareSheet(app).shareText("", "not a url")).isFalse()
        assertThat(shadowOf(app).nextStartedActivity).isNull()
    }

    @Test
    fun aFileOutsideTheProviderPathsDoesNotOpenASheet() {
        val outside = File(app.filesDir, "note.txt").apply { writeText("x") }

        assertThat(
            AndroidShareSheet(app).shareFile(SharedFile(outside.absolutePath, "text/plain", "note.txt")),
        ).isFalse()
        assertThat(shadowOf(app).nextStartedActivity).isNull()
    }

    @Test
    fun shareTextOpensAChooserInANewTask() {
        assertThat(AndroidShareSheet(app).shareText("Post", "https://example.test/a.png")).isTrue()

        val started = shadowOf(app).nextStartedActivity
        assertThat(started.action).isEqualTo(Intent.ACTION_CHOOSER)
        assertThat(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isNotEqualTo(0)
        @Suppress("DEPRECATION")
        val wrapped = started.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertThat(wrapped.getStringExtra(Intent.EXTRA_TEXT)).isEqualTo("Post\nhttps://example.test/a.png")
    }

    @Test
    fun aChooserNothingCanShowReportsFalseInsteadOfCrashing() {
        shadowOf(app).checkActivities(true)

        assertThat(AndroidShareSheet(app).shareText("Post", null)).isFalse()
        assertThat(shadowOf(app).nextStartedActivity).isNull()
    }

    @Test
    fun copiedTextIsPlainTextMarkedSensitive() {
        AndroidClipboard(app).copyText("copied")

        val clip = app.getSystemService(ClipboardManager::class.java).primaryClip!!
        assertThat(clip.getItemAt(0).text.toString()).isEqualTo("copied")
        assertThat(clip.description.label.toString()).isEqualTo(CLIP_LABEL)
        assertThat(clip.description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN)).isTrue()
        assertThat(clip.description.extras!!.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE)).isTrue()
    }

    @Test
    fun blankTextLeavesTheClipboardAlone() {
        val clipboard = app.getSystemService(ClipboardManager::class.java)
        AndroidClipboard(app).copyText("kept")

        AndroidClipboard(app).copyText("   ")

        assertThat(
            clipboard.primaryClip!!
                .getItemAt(0)
                .text
                .toString(),
        ).isEqualTo("kept")
    }

    @Suppress("DEPRECATION")
    private fun Intent.streamExtra(): Uri? = getParcelableExtra(Intent.EXTRA_STREAM)
}
