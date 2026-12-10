package com.orbin.platform

import platform.Foundation.NSDate
import platform.Foundation.NSLock
import platform.Foundation.NSThread
import platform.Foundation.NSURL
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.timeIntervalSinceNow
import platform.UIKit.UIPasteboardOptionExpirationDate
import platform.UIKit.UIPasteboardOptionLocalOnly
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the share sheet and the clipboard are handed. Pinned from `:app-ios` before sharing moved here. */
class IosShareItemsTest {
    @Test
    fun textComesFirstThenTheLink() {
        val items = textShareItems("A thread", "https://example.test/g/thread/1")

        assertEquals(2, items.size)
        assertEquals("A thread", items[0])
        assertEquals("https://example.test/g/thread/1", (items[1] as NSURL).absoluteString)
    }

    @Test
    fun noLinkSharesTheTextAlone() {
        assertEquals(listOf<Any>("Just text"), textShareItems("Just text", null))
    }

    @Test
    fun aBlankLinkIsLeftOut() {
        assertEquals(listOf<Any>("Text"), textShareItems("Text", ""))
        assertEquals(listOf<Any>("Text"), textShareItems("Text", "   "))
    }

    @Test
    fun aPaddedLinkIsTrimmedToTheSameUrl() {
        val items = textShareItems("Post", "  https://example.test/g/thread/1\n")

        assertEquals(2, items.size)
        assertEquals("Post", items[0])
        assertEquals("https://example.test/g/thread/1", (items[1] as NSURL).absoluteString)
        assertEquals("https://example.test/g/thread/1", normalizedShareLink("  https://example.test/g/thread/1\n"))
    }

    @Test
    fun anInvalidLinkIsLeftOut() {
        assertEquals(listOf<Any>("Post"), textShareItems("Post", "not a url"))
        assertEquals(null, normalizedShareLink("not a url"))
        assertEquals(null, normalizedShareLink("https://ex ample.test"))
    }

    @Test
    fun blankTextAndNoLinkSharesNothing() {
        assertEquals(emptyList(), textShareItems("   ", null))
        assertEquals(emptyList(), textShareItems(" \n ", "not a url"))
        assertEquals(false, IosShareSheet().shareText("   ", null))
        assertEquals(false, IosShareSheet().shareText("", "not a url"))
    }

    @Test
    fun aFileIsSharedAsItsFileUrl() {
        val items = fileShareItems("/tmp/orbin/a b.webm")

        assertEquals(1, items.size)
        val url = items[0] as NSURL
        assertTrue(url.fileURL)
        assertEquals("/tmp/orbin/a b.webm", url.path)
    }

    @Test
    fun copiedTextIsPlainUtf8() {
        assertEquals(listOf(mapOf<Any?, Any>("public.utf8-plain-text" to "copied")), clipboardItems("copied"))
    }

    @Test
    fun copiedTextStaysOnThisDeviceAndExpiresAfterAMinute() {
        val options = clipboardOptions()

        assertEquals(true, options[UIPasteboardOptionLocalOnly])
        val expires = options[UIPasteboardOptionExpirationDate] as NSDate
        val remaining = expires.timeIntervalSinceNow
        assertTrue(
            remaining > CLIPBOARD_EXPIRATION_SECONDS - 5 && remaining <= CLIPBOARD_EXPIRATION_SECONDS,
            "$remaining",
        )
        assertEquals(2, options.size)
    }

    @Test
    fun presentationFromABackgroundThreadRunsOnTheMainThread() {
        assertTrue(NSThread.isMainThread)
        val lock = NSLock()
        var finished = false
        var sawMain = false
        NSThread.detachNewThreadWithBlock {
            val main = onMainThread { NSThread.isMainThread }
            lock.lock()
            sawMain = main
            finished = true
            lock.unlock()
        }
        val deadline = NSDate.dateWithTimeIntervalSinceNow(2.0)
        var done = false
        var onMain = false
        while (!done && deadline.timeIntervalSinceNow > 0.0) {
            lock.lock()
            done = finished
            onMain = sawMain
            lock.unlock()
            if (!done) NSThread.sleepForTimeInterval(0.01)
        }
        assertTrue(done)
        assertTrue(onMain)
    }
}
