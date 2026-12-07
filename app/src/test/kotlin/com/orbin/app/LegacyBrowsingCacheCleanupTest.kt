package com.orbin.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35])
class LegacyBrowsingCacheCleanupTest {
    @Test
    fun `startup retires all old caches without constructing media players`() {
        val context = RuntimeEnvironment.getApplication()
        val caches = listOf("http-cache", "image_cache", "media3-video-cache").map { context.cacheDir.resolve(it) }
        caches.forEach { directory ->
            directory.mkdirs()
            directory.resolve("private-url-and-content").writeText("sensitive")
        }
        context.openOrCreateDatabase("exoplayer_internal.db", 0, null).use {
            it.execSQL("CREATE TABLE legacy (url TEXT)")
        }
        val unrelated = context.cacheDir.resolve("unrelated").apply { writeText("keep") }

        retireLegacyBrowsingCaches(context)
        retireLegacyBrowsingCaches(context)

        caches.forEach { assertFalse(it.exists()) }
        assertFalse(context.getDatabasePath("exoplayer_internal.db").exists())
        assertTrue(unrelated.exists())
        unrelated.delete()
    }

    @Test
    fun `startup removes web view data a killed process left behind`() {
        val context = RuntimeEnvironment.getApplication()
        val leftovers =
            listOf(context.dataDir.resolve("app_webview"), context.cacheDir.resolve("WebView")).onEach {
                it.resolve("Default").mkdirs()
                it.resolve("Default/Cookies").writeText("cf_clearance=verification-token")
            }

        removeLeftoverWebViewData(context)
        removeLeftoverWebViewData(context)

        leftovers.forEach { assertFalse(it.exists()) }
    }

    @Test
    fun `startup deletes the removed in-app browser's logins and cache, and is safe to repeat`() {
        val context = RuntimeEnvironment.getApplication()
        val browser =
            listOf(
                context.dataDir.resolve("app_webview_browser"),
                context.cacheDir.resolve("WebView_browser"),
                context.cacheDir.resolve("webview_browser"),
            ).onEach {
                it.resolve("Default").mkdirs()
                it.resolve("Default/Login Data").writeText("saved-password")
            }
        val unrelated = context.dataDir.resolve("app_webview_other").apply { mkdirs() }

        retireInAppBrowserData(context)
        retireInAppBrowserData(context)

        browser.forEach { assertFalse(it.exists()) }
        assertTrue(unrelated.exists())
        unrelated.deleteRecursively()
    }
}
