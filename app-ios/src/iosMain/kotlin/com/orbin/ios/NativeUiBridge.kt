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
import kotlinx.cinterop.ExperimentalForeignApi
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
                val engine = nativeViewerEngine(nativeViewerMediaKind(url, isVideo = true), supportsWebM)
                val convert = engine == NativeViewerEngine.CONVERTED_VIDEO
                if (!convert) {
                    if (SystemMediaPolicy.permits(url)) {
                        onUpdate(NativePlaybackState.ready(url, engine))
                        return@launch
                    }
                    val fetch = StagedStreaming.fetch
                    if (fetch == null) {
                        onUpdate(NativePlaybackState.failed(PLAYBACK_FAILED_MESSAGE))
                        return@launch
                    }
                    StagedStreaming.gate.withPermit {
                        holdStagedMedia(url, fetch, ::stageFetchedMedia, ::releaseSavedMedia, ::savedMediaFileUrl) {
                            onUpdate(it.toNativePlayback().withEngine(engine))
                        }
                    }
                    return@launch
                }
                // WebM on a system whose WebKit cannot decode it (before iOS 17.4): get a local
                // copy through the app's own client (encrypted DNS), convert it to H.264 MP4 with
                // the bundled converter, and play that in AVPlayer. Held until cancelled.
                holdConvertedPlayback(url, onUpdate)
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
    ): NativeWebMPlayer? = makeWebMPlayer(playableUrl, muted, loop = true)

    /** As [makeWebMPlayer], with the loop setting applied from the start. */
    fun makeWebMPlayer(
        playableUrl: String,
        muted: Boolean,
        loop: Boolean,
    ): NativeWebMPlayer? {
        if (!SystemMediaPolicy.permits(playableUrl)) return null
        return NativeWebMPlayer(playableUrl, muted, loop)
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
        AppGraph.scope.launch(Dispatchers.IO) {
            val downloads = nativeUiDownloads()
            val key = ThreadKey(ProviderId(providerId), BoardId(boardCode), ThreadId(threadId))
            val thread = NativeUiThreads.get(key)
            val post = thread?.allPosts?.firstOrNull { post -> post.attachments.any { it.sourceUrl == sourceUrl } }
            val file = post?.attachments?.firstOrNull { it.sourceUrl == sourceUrl }
            if (thread == null || file == null) {
                withContext(Dispatchers.Main) { onResult(NativeSaveResult.REFUSED) }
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
                withContext(Dispatchers.Main) { onResult(NativeSaveResult.NEEDS_CONFIRMATION) }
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
            val result = if (queued) NativeSaveResult.SAVED else NativeSaveResult.REFUSED
            withContext(Dispatchers.Main) { onResult(result) }
        }
    }
}

/**
 * One WebM page; Swift keeps it while shown and calls [close] when the viewer goes away.
 *
 * The page draws no controls of its own: the viewer's chrome drives it (play, pause, seek, mute,
 * speed, loop) through the methods here, and reads its state with [readState]. Touches fall through
 * to SwiftUI, so the viewer's own gestures (paging, scrubbing, zoom, hold for 2x) work on WebM too.
 */
class NativeWebMPlayer internal constructor(
    url: String,
    muted: Boolean,
    loop: Boolean,
) {
    // WKWebView holds its navigation delegate weakly; this keeps it alive with the page.
    private val delegate = WebMPageDelegate({ loadFailed = true })

    /** True when the page or its video failed to load; the viewer then shows its error and Retry. */
    var loadFailed: Boolean = false
        private set

    val view: UIView =
        WKWebView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0), configuration = webMViewConfiguration()).apply {
            applyWebMPolicy(delegate)
            opaque = false
            backgroundColor = UIColor.blackColor
            scrollView.scrollEnabled = false
            userInteractionEnabled = false
            val html =
                "<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width," +
                    "initial-scale=1,maximum-scale=1\">" +
                    "<style>html,body{margin:0;width:100%;height:100%;background:#000;overflow:hidden}" +
                    "video{width:100%;height:100%;object-fit:contain}</style></head><body>" +
                    "<video id=\"v\" src=\"${url.escapeHtmlAttribute()}\" autoplay playsinline " +
                    "${if (loop) "loop " else ""}${if (muted) "muted " else ""}" +
                    "onerror=\"window.__orbinError=1\"></video>" +
                    "<script>document.getElementById('v').addEventListener('error'," +
                    "function(){window.__orbinError=1});</script></body></html>"
            if (!loadWebMDocument(html, url, delegate)) loadFailed = true
        }

    private fun run(script: String) {
        val wrapped = "(function(){var v=document.getElementById('v');if(!v)return;$script})()"
        (view as WKWebView).evaluateJavaScript(wrapped, null)
    }

    fun play() = run("if(v.ended)v.currentTime=0;var p=v.play();if(p&&p.catch)p.catch(function(){});")

    fun pause() = run("v.pause();")

    fun seek(seconds: Double) {
        if (!seconds.isFinite() || seconds < 0.0) return
        run("v.currentTime=$seconds;")
    }

    fun setMuted(muted: Boolean) = run("v.muted=$muted;")

    fun setLoop(loop: Boolean) = run("v.loop=$loop;")

    fun setRate(rate: Float) {
        if (!rate.isFinite() || rate <= 0f) return
        run("v.playbackRate=$rate;v.defaultPlaybackRate=$rate;")
    }

    /**
     * Reads "playing,position,duration,failed" from the page. [onState] runs on the main thread;
     * fields are -1 when unknown. Failed is 1 when the video element reported an error.
     */
    fun readState(onState: (playing: Boolean, position: Double, duration: Double, failed: Boolean) -> Unit) {
        readPlaybackState { state -> onState(state.playing, state.position, state.duration, state.failed) }
    }

    /**
     * Reads the current WebM video element state including [NativeWebMState.ended] (`v.ended`)
     * so non-looping playback completion and auto-advance can be handled natively.
     */
    fun readPlaybackState(onState: (NativeWebMState) -> Unit) {
        if (loadFailed) {
            onState(NativeWebMState(playing = false, position = -1.0, duration = -1.0, failed = true, ended = false))
            return
        }
        val script =
            "(function(){var v=document.getElementById('v');if(!v)return '0,-1,-1,0,0';" +
                "var f=(window.__orbinError||v.error)?1:0;" +
                "return (v.paused?'0':'1')+','+v.currentTime+','+(isFinite(v.duration)?v.duration:-1)+','+f+','+(v.ended?'1':'0')})()"
        (view as WKWebView).evaluateJavaScript(script) { result, _ ->
            val parts = (result as? String)?.split(',') ?: emptyList()
            val playing = parts.getOrNull(0) == "1"
            val position = parts.getOrNull(1)?.toDoubleOrNull() ?: -1.0
            val duration = parts.getOrNull(2)?.toDoubleOrNull() ?: -1.0
            val failed = parts.getOrNull(WEBM_FAILED_FIELD) == "1"
            val ended = parts.getOrNull(WEBM_ENDED_FIELD) == "1"
            onState(
                NativeWebMState(
                    playing = playing,
                    position = position,
                    duration = duration,
                    failed = failed,
                    ended = ended,
                ),
            )
        }
    }

    fun close() {
        val webView = view as WKWebView
        webView.navigationDelegate = null
        webView.UIDelegate = null
        webView.tearDownMedia()
        delegate.releaseLocalDocument()
    }
}

/** Snapshot of a [NativeWebMPlayer] video element's state. */
data class NativeWebMState(
    val playing: Boolean,
    val position: Double,
    val duration: Double,
    val failed: Boolean,
    val ended: Boolean,
)

private const val WEBM_FAILED_FIELD = 3
private const val WEBM_ENDED_FIELD = 4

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

/**
 * Playback settings and controls for the native viewer. Everything here reads or drives playback
 * through the app's own policy; Swift never fetches or opens media itself.
 */
@OptIn(ExperimentalForeignApi::class)
object NativeUiPlayback {
    /** The playback settings in force for a board, with the session's mute choice applied. */
    fun options(
        providerId: String,
        boardCode: String,
    ): NativeViewerOptions {
        val settings = NativeUiSettings.current
        val playback = settings.playbackPreferences.resolve(ProviderId(providerId), BoardId(boardCode))
        return NativeViewerOptions(
            autoplay = playback.autoplay,
            startMuted = nativeViewerStartsMuted(playback.startMuted, SessionAudio.muted),
            loop = playback.loopVideos,
            autoAdvance = settings.fullscreenAutoAdvance,
            webMPageSupported = supportsWebM,
        )
    }

    /** Remembers a mute choice for the rest of the session, as the Compose player does. */
    fun rememberMute(muted: Boolean) {
        SessionAudio.muted = muted
    }

    /**
     * `.playback` while unmuted, so video sound plays with the silent switch on; `.ambient` while
     * muted, so a muted video never interrupts the reader's own music. The native viewer activates
     * the session again after a switch (`NativeViewerControls.toggleMute`).
     */
    fun applyAudioSession(muted: Boolean) {
        val category = if (muted) AVAudioSessionCategoryAmbient else AVAudioSessionCategoryPlayback
        val session = AVAudioSession.sharedInstance()
        session.setCategory(category, error = null)
        session.setActive(true, error = null)
    }

    /** Tells the viewer when the app lock or privacy screen covers it, and when it lifts. */
    fun observeCovered(listener: (Boolean) -> Unit): () -> Unit =
        observeAppLock { state -> listener(state.locked || state.obscured) }

    /**
     * Every file in a thread the native reader loaded, in thread order and with every attachment of
     * each post, for the viewer's pager. Empty when the thread is no longer remembered.
     */
    fun threadFiles(
        providerId: String,
        boardCode: String,
        threadId: Long,
    ): List<NativeViewerMediaItem> {
        val thread = NativeUiThreads.get(ThreadKey(ProviderId(providerId), BoardId(boardCode), ThreadId(threadId)))
        return thread?.let { nativeViewerThreadMedia(it.allPosts) } ?: emptyList()
    }

    /**
     * Prepares the file at [sourceUrl] for the share sheet: a copy fetched through the app's client
     * (encrypted DNS) and staged. [onReady] gets a local `file:` address, or null when no copy
     * could be made (the viewer then shares the link).
     * The staged copy is released by [releaseSharedFile] once the sheet closes.
     */
    fun shareFile(
        sourceUrl: String,
        onReady: (String?) -> Unit,
    ): NativeUiTask {
        val job =
            AppGraph.scope.launch(Dispatchers.Main) {
                val fetch = StagedStreaming.fetch
                if (needsNoNameLookup(sourceUrl)) {
                    // Already a local copy: share it as it is.
                    onReady(sourceUrl.takeIf { NSURL.URLWithString(it)?.isFileURL() == true })
                    return@launch
                }
                if (fetch == null) {
                    onReady(null)
                    return@launch
                }
                val staged =
                    try {
                        val bytes = withContext(Dispatchers.IO) { fetch(sourceUrl) { _, _ -> } }
                        check(bytes.isNotEmpty()) { "Empty media" }
                        val name = stagedMediaName(sourceUrl.substringBefore('?').substringAfterLast('/'))
                        stageFetchedMedia(bytes, name)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (
                        @Suppress("TooGenericExceptionCaught") _: Exception,
                    ) {
                        null
                    }
                onReady(staged?.let(::savedMediaFileUrl))
            }
        return NativeUiTask(job)
    }

    /** Releases a copy staged by [shareFile]. */
    fun releaseSharedFile(fileUrl: String) {
        val path = NSURL.URLWithString(fileUrl)?.path ?: return
        if (path.contains("/Orbin/MediaExport/")) {
            AppGraph.scope.launch(Dispatchers.IO) { releaseSavedMedia(path) }
        }
    }
}
