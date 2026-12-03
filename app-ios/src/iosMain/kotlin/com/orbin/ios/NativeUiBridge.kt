@file:OptIn(
    kotlin.experimental.ExperimentalNativeApi::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
)

package com.orbin.ios

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.allowsSystemNetworkFeatures
import com.orbin.domain.link.LinkPolicy
import com.orbin.uinext.components.NextPlatform
import com.orbin.uinext.components.NextTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.WebKit.WKWebView
import kotlin.concurrent.AtomicReference
import kotlin.native.ref.WeakReference

/*
 * What the native SwiftUI reader uses instead of making requests of its own.
 *
 * Swift draws; Kotlin fetches. Images and saves go through the app's own client, so they keep its
 * encrypted DNS, identification and download rules. Video goes to the system players only when
 * [SystemMediaPolicy] allows it, and is otherwise fetched here and played from a local copy. Links
 * follow [LinkPolicy] and open in the hardened in-app browser. A repository check
 * (`scripts/validate_repo.py`) keeps networking APIs out of the Swift sources, so a new screen
 * cannot quietly go around this.
 */

/** Work the native reader started; Swift cancels it when its view goes away. */
class NativeUiTask internal constructor(
    private val job: Job,
) {
    fun cancel() {
        job.cancel()
    }
}

object NativeUiMedia {
    /**
     * Reports the address the system player may open for [url]: [url] itself when streaming is
     * allowed, otherwise a local copy once fetched. The copy is held until the task is cancelled.
     */
    fun preparePlayback(
        url: String,
        onUpdate: (NativePlaybackState) -> Unit,
    ): NativeUiTask {
        ensureNativeUiAppStarted()
        val job =
            AppGraph.scope.launch(Dispatchers.Main) {
                if (SystemMediaPolicy.permits(url)) {
                    onUpdate(NativePlaybackState.ready(url))
                    return@launch
                }
                val fetch = StagedStreaming.fetch
                if (fetch == null) {
                    onUpdate(NativePlaybackState.Failed)
                    return@launch
                }
                StagedStreaming.gate.withPermit {
                    holdStagedMedia(url, fetch, ::stageFetchedMedia, ::releaseSavedMedia, ::savedMediaFileUrl) {
                        onUpdate(it.toNativePlayback())
                    }
                }
            }
        return NativeUiTask(job)
    }

    /**
     * A WebM player page for [playableUrl], from [preparePlayback], in the same in-memory media
     * store and navigation rule as the Compose reader's. Null when the system may not load it.
     */
    fun makeWebMPlayer(
        playableUrl: String,
        muted: Boolean,
    ): NativeWebMPlayer? {
        if (!SystemMediaPolicy.permits(playableUrl)) return null
        return NativeWebMPlayer(playableUrl, muted)
    }

    /** The image at [url], fetched through the app's client, or null when it could not be. */
    fun loadImage(
        url: String,
        onResult: (NSData?) -> Unit,
    ): NativeUiTask {
        val safe = LinkPolicy.sanitize(url)
        val job =
            AppGraph.scope.launch(Dispatchers.IO) {
                val data =
                    safe?.let {
                        try {
                            ktorMediaFetch(AppGraph.client)(it) { _, _ -> }.takeIf(ByteArray::isNotEmpty)?.toNSData()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (
                            @Suppress("TooGenericExceptionCaught") _: Exception,
                        ) {
                            null
                        }
                    }
                withContext(Dispatchers.Main) { onResult(data) }
            }
        return NativeUiTask(job)
    }

    /**
     * Saves the file at [sourceUrl] from a thread the native reader opened, through the app's
     * downloads: private saved files stay out of Photos, the save appears in Downloads, and
     * "Ask before saving to Photos" is honoured. Pass [confirmed] after asking.
     */
    fun save(
        providerId: String,
        boardCode: String,
        threadId: Long,
        sourceUrl: String,
        confirmed: Boolean,
        onResult: (NativeSaveResult) -> Unit,
    ) {
        val downloads = nativeUiDownloads()
        AppGraph.scope.launch(Dispatchers.Main) {
            val key = ThreadKey(ProviderId(providerId), BoardId(boardCode), ThreadId(threadId))
            val thread = NativeUiThreads.get(key)
            val post = thread?.allPosts?.firstOrNull { post -> post.attachments.any { it.sourceUrl == sourceUrl } }
            val file = post?.attachments?.firstOrNull { it.sourceUrl == sourceUrl }
            if (thread == null || file == null) {
                onResult(NativeSaveResult.REFUSED)
                return@launch
            }
            val settings = AppGraph.settingsStore.settings.first()
            if (nativeSaveNeedsConfirmation(
                    settings.askBeforePhotos,
                    settings.privateSavedFiles,
                    file.originalFileName,
                    confirmed,
                )
            ) {
                onResult(NativeSaveResult.NEEDS_CONFIRMATION)
                return@launch
            }
            val queued =
                downloads.save(
                    file,
                    key,
                    thread.originalPost.subject,
                    privateTarget = settings.privateSavedFiles,
                    postId = post.id.value,
                )
            onResult(if (queued) NativeSaveResult.SAVED else NativeSaveResult.REFUSED)
        }
    }
}

/** One WebM page; Swift keeps it while shown and calls [close] when the viewer goes away. */
class NativeWebMPlayer internal constructor(
    url: String,
    muted: Boolean,
) {
    // WKWebView holds its navigation delegate weakly; this keeps it alive with the page.
    private val delegate = WebMPageDelegate()

    val view: UIView =
        WKWebView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0), configuration = webMViewConfiguration()).apply {
            applyWebMPolicy(delegate)
            opaque = false
            backgroundColor = UIColor.blackColor
            scrollView.scrollEnabled = false
            val html =
                "<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width," +
                    "initial-scale=1,maximum-scale=1\">" +
                    "<style>html,body{margin:0;width:100%;height:100%;background:#000;overflow:hidden}" +
                    "video{width:100%;height:100%;object-fit:contain}</style></head><body>" +
                    "<video src=\"${url.escapeHtmlAttribute()}\" autoplay loop playsinline controls " +
                    "${if (muted) "muted" else ""}></video></body></html>"
            loadWebMDocument(html, url, delegate)
        }

    fun setMuted(muted: Boolean) {
        (view as WKWebView).evaluateJavaScript("document.querySelector('video').muted=$muted", null)
    }

    fun close() {
        val webView = view as WKWebView
        webView.navigationDelegate = null
        webView.UIDelegate = null
        webView.tearDownMedia()
    }
}

/** Opens links from the native reader by the same rule as the Compose reader's [ReaderUriHandler]. */
object NativeUiLinks {
    private val system =
        object : UriHandler {
            override fun openUri(uri: String) {
                NSURL.URLWithString(uri)?.let {
                    UIApplication.sharedApplication.openURL(
                        it,
                        options = emptyMap<Any?, Any?>(),
                        completionHandler = null,
                    )
                }
            }
        }

    fun open(url: String) {
        ensureNativeUiAppStarted()
        ReaderUriHandler(
            openLinksInApp = { NativeUiSettings.current.openLinksInApp },
            inAppAvailable = supportsInAppBrowser,
            openInApp = ::presentBrowser,
            external = system,
            allowsSystemNetworkFeatures = { NativeUiSettings.current.allowsSystemNetworkFeatures },
        ).openUri(url)
    }

    private fun presentBrowser(url: String) {
        val presenter = topViewController() ?: return
        var weakController: WeakReference<UIViewController>? = null
        val controller =
            ComposeUIViewController {
                val settings by AppGraph.settingsStore.settings.collectAsState(NativeUiSettings.current)
                val palette = readerPalette(settings)
                NextTheme(
                    darkTheme = palette.dark,
                    amoled = palette.amoled,
                    palette = palette,
                    platform = NextPlatform.IOS,
                ) {
                    InAppBrowserScreen(
                        url,
                        onClose = { weakController?.get()?.dismissViewControllerAnimated(true, completion = null) },
                        external = system,
                    )
                }
            }.apply { modalPresentationStyle = UIModalPresentationFullScreen }
        weakController = WeakReference(controller)
        presenter.presentViewController(controller, animated = true, completion = null)
    }
}

/** The latest settings, for decisions taken outside composition. */
internal object NativeUiSettings {
    @kotlin.concurrent.Volatile
    var current: AppSettings = AppSettings.Default
        private set

    init {
        AppGraph.scope.launch { AppGraph.settingsStore.settings.collect { current = it } }
    }
}

/** Threads the native reader has loaded, so a save can find the file's full details. */
internal object NativeUiThreads {
    private const val KEPT = 8

    // Written by the loader and read on the main thread: each update swaps in a new map.
    private val threads = AtomicReference<Map<ThreadKey, Thread>>(emptyMap())

    fun remember(thread: Thread) {
        while (true) {
            val before = threads.value
            val after =
                LinkedHashMap(before).apply {
                    remove(thread.key)
                    put(thread.key, thread)
                    while (size > KEPT) remove(keys.first())
                }
            if (threads.compareAndSet(before, after)) return
        }
    }

    fun get(key: ThreadKey): Thread? = threads.value[key]

    fun clear() {
        threads.value = emptyMap()
    }
}
