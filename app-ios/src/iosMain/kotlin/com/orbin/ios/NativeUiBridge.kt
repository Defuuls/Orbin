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
import com.orbin.core.model.MediaViewerPlayerPool
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.allowsSystemNetworkFeatures
import com.orbin.core.model.mediaViewerPoolChange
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
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerActionAtItemEndNone
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.actionAtItemEnd
import platform.AVFoundation.muted
import platform.AVFoundation.pause
import platform.AVFoundation.playImmediatelyAtRate
import platform.AVFoundation.rate
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.CoreGraphics.CGRectMake
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.NSData
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.WebKit.WKWebView
import platform.darwin.NSObjectProtocol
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
                    onUpdate(
                        NativePlaybackState.failed(
                            "In-app media fetch is unavailable under strict encrypted DNS. Save the file to play offline.",
                        ),
                    )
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
     * store and navigation rule as the Compose reader's. Returns a typed [NativeWebMPlayerResult]
     * with a non-null [NativeWebMPlayerResult.failureReason] instead of null so Swift can show
     * an error + Retry/Save instead of a black screen.
     */
    fun makeWebMPlayerResult(
        playableUrl: String,
        muted: Boolean,
    ): NativeWebMPlayerResult {
        if (!SystemMediaPolicy.permits(playableUrl)) {
            return NativeWebMPlayerResult(
                player = null,
                failureReason = "Strict encrypted DNS blocks remote WebM playback. Save the file to play offline.",
            )
        }
        val player = NativeWebMPlayer(playableUrl, muted)
        if (player.loadResult != LocalWebMDocumentResult.LOADED) {
            player.close()
            return NativeWebMPlayerResult(
                player = null,
                failureReason = "This WebM couldn\u2019t be opened (${player.loadResult.name}). You can still save it.",
            )
        }
        return NativeWebMPlayerResult(player = player, failureReason = null)
    }

    fun makeWebMPlayer(
        playableUrl: String,
        muted: Boolean,
    ): NativeWebMPlayer? = makeWebMPlayerResult(playableUrl, muted).player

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

/** Typed outcome of creating a [NativeWebMPlayer] so Swift never sees an unexplained black screen. */
data class NativeWebMPlayerResult(
    val player: NativeWebMPlayer?,
    val failureReason: String?,
)

/** One WebM page; Swift keeps it while shown and calls [close] when the viewer goes away. */
class NativeWebMPlayer internal constructor(
    url: String,
    muted: Boolean,
) {
    // WKWebView holds its navigation delegate weakly; this keeps it alive with the page.
    private val delegate = WebMPageDelegate()
    internal var loadResult: LocalWebMDocumentResult = LocalWebMDocumentResult.LOADED
        private set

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
            loadResult = loadWebMDocument(html, url, delegate)
        }

    fun setMuted(muted: Boolean) {
        (view as WKWebView).evaluateJavaScript("document.querySelector('video').muted=$muted", null)
    }

    fun setPlaybackRate(rate: Float) {
        (view as WKWebView).evaluateJavaScript("document.querySelector('video').playbackRate=$rate", null)
    }

    fun setLoop(loop: Boolean) {
        (view as WKWebView).evaluateJavaScript("document.querySelector('video').loop=$loop", null)
    }

    fun close() {
        val webView = view as WKWebView
        webView.navigationDelegate = null
        webView.UIDelegate = null
        webView.tearDownMedia()
        delegate.releaseLocalDocument()
    }
}

/**
 * Configures the shared `AVAudioSession` for the media viewer: `.playback` when unmuted so audio
 * plays even with the Silent switch on, and `.ambient` when muted so background music is not ducked.
 */
object NativeAudioSession {
    fun configure(muted: Boolean) {
        val session = AVAudioSession.sharedInstance()
        val category = if (muted) AVAudioSessionCategoryAmbient else AVAudioSessionCategoryPlayback
        session.setCategory(category, error = null)
        session.setActive(true, error = null)
    }

    fun deactivate() {
        AVAudioSession.sharedInstance().setActive(false, error = null)
    }
}

/**
 * Bounded 3-player `AVPlayer` pool for the SwiftUI vertical media viewer, backed by
 * [MediaViewerPlayerPool] (`CURRENT`, `NEXT`, `PREVIOUS`).
 */
class NativeMediaViewerPool {
    private class Entry(
        val player: AVPlayer,
        var url: String?,
        var endObserver: NSObjectProtocol? = null,
    )

    private val entries = linkedMapOf<Int, Entry>()
    private var currentIndex: Int = -1
    private var currentMuted: Boolean = true
    private var currentRate: Float = 1f
    private var currentLoop: Boolean = true
    private var released: Boolean = false

    fun update(
        current: Int,
        readyUrls: List<String?>,
        muted: Boolean,
        rate: Float,
        loop: Boolean,
        settled: Boolean,
    ) {
        if (released) return
        currentIndex = current
        currentMuted = muted
        currentRate = rate
        currentLoop = loop
        val slots = MediaViewerPlayerPool.slots(current, readyUrls.size)
        val slotByIndex = slots.associateBy { it.index }
        val change = mediaViewerPoolChange(entries.keys, current, readyUrls.size)

        for ((from, to) in change.reuse) {
            val reused = entries.remove(from) ?: continue
            clearObserver(reused)
            reused.player.pause()
            reused.url = null
            entries[to] = reused
        }
        for (drop in change.free) {
            val removed = entries.remove(drop) ?: continue
            clearObserver(removed)
            removed.player.pause()
            removed.player.replaceCurrentItemWithPlayerItem(null)
        }
        for (index in change.acquire) {
            if (index !in entries && entries.size < MediaViewerPlayerPool.MAX_PLAYERS) {
                entries[index] = Entry(AVPlayer(), url = null)
            }
        }

        for ((index, entry) in entries) {
            val slot = slotByIndex[index] ?: continue
            val url = readyUrls.getOrNull(index)
            if (url != null && entry.url != url && slot.prepares(settled)) {
                val nsUrl = NSURL.URLWithString(url)
                if (nsUrl != null) {
                    clearObserver(entry)
                    val item = AVPlayerItem(uRL = nsUrl)
                    entry.player.actionAtItemEnd = AVPlayerActionAtItemEndNone
                    entry.player.replaceCurrentItemWithPlayerItem(item)
                    entry.url = url
                    installEndObserver(entry, item)
                }
            }
            entry.player.muted = muted
            if (slot.plays && entry.url != null) {
                entry.player.playImmediatelyAtRate(rate)
            } else {
                entry.player.pause()
            }
        }
    }

    fun playerFor(index: Int): AVPlayer? = entries[index]?.player

    fun setMuted(muted: Boolean) {
        currentMuted = muted
        entries.values.forEach { it.player.muted = muted }
    }

    fun setRate(rate: Float) {
        currentRate = rate
        val current = entries[currentIndex]?.player ?: return
        if (current.rate != 0f) {
            current.rate = rate
        }
    }

    fun setLoop(loop: Boolean) {
        currentLoop = loop
    }

    fun release() {
        released = true
        entries.values.forEach { entry ->
            clearObserver(entry)
            entry.player.pause()
            entry.player.replaceCurrentItemWithPlayerItem(null)
        }
        entries.clear()
    }

    private fun installEndObserver(
        entry: Entry,
        item: AVPlayerItem,
    ) {
        entry.endObserver =
            NSNotificationCenter.defaultCenter.addObserverForName(
                name = AVPlayerItemDidPlayToEndTimeNotification,
                `object` = item,
                queue = NSOperationQueue.mainQueue,
            ) { _ ->
                if (!released && currentLoop) {
                    entry.player.seekToTime(CMTimeMakeWithSeconds(seconds = 0.0, preferredTimescale = 600))
                    if (entries[currentIndex]?.player === entry.player) {
                        entry.player.playImmediatelyAtRate(currentRate)
                    }
                }
            }
    }

    private fun clearObserver(entry: Entry) {
        entry.endObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        entry.endObserver = null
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
