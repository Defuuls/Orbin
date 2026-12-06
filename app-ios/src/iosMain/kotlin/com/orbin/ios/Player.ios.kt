package com.orbin.ios

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import androidx.compose.ui.viewinterop.UIKitViewController
import com.orbin.uinext.components.FeedPlaybackControls
import com.orbin.uinext.components.mediaPlaybackSpeed
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerItemStatusReadyToPlay
import platform.AVFoundation.AVPlayerItemStatusUnknown
import platform.AVFoundation.AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.defaultRate
import platform.AVFoundation.duration
import platform.AVFoundation.muted
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.rate
import platform.AVFoundation.seekToTime
import platform.AVFoundation.status
import platform.AVFoundation.timeControlStatus
import platform.AVKit.AVPlayerViewController
import platform.CoreGraphics.CGRectMake
import platform.CoreMedia.CMTime
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.NSLog
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationState.UIApplicationStateActive
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIColor
import platform.UIKit.UIDevice
import platform.WebKit.WKWebView
import platform.WebKit.WKWebsiteDataStore
import kotlin.coroutines.resume

/**
 * AVKit's player for the file, drawn without the system's controls: those took every touch, so a
 * vertical swipe could not reach the viewer's pager. [VideoControls] sits over it instead.
 */
@OptIn(ExperimentalForeignApi::class) // AVAudioSession's NSError out-parameter, left null.
@Composable
internal actual fun NativePlayer(
    url: String,
    active: Boolean,
    loop: Boolean,
    modifier: Modifier,
    autoPlay: Boolean,
    initiallyMuted: Boolean,
    preloader: NativeMediaPreloader?,
    feedMode: Boolean,
    onFeedLike: (() -> Unit)?,
    onPlayIntentChange: ((Boolean) -> Unit)?,
    onMuteIntentChange: ((Boolean) -> Unit)?,
    playbackSpeed: Float,
    onDoubleTapSave: (() -> Unit)?,
    onPlaybackReadyChange: ((Boolean) -> Unit)?,
    onPlaybackEnded: (() -> Unit)?,
) {
    // AVPlayer streams in a system media process, outside this app's encrypted DNS.
    if (!systemLoadPermitted(url)) {
        // A feed or inline card keeps its thumbnail; the full viewer has room to say why.
        if (!feedMode) StreamingBlockedNotice(modifier)
        return
    }
    val handoff = remember(url, preloader) { NativePlaybackContinuity.takeNative(url) }
    val bookmark = remember(url, preloader) { handoff?.bookmark ?: NativePlaybackContinuity.bookmark(url) }
    // Inline thread tiles share their screen's players; elsewhere this is null and each is new.
    val inlinePlayers = LocalInlineAVPlayers.current
    val player =
        remember(url, preloader) {
            handoff?.player ?: preloader?.takeNative(url)
                ?: NSURL.URLWithString(url)?.let { inlinePlayers.playerFor(it).apply { muted = initiallyMuted } }
        } ?: return
    val controller =
        remember {
            AVPlayerViewController().apply {
                showsPlaybackControls = false
                allowsPictureInPicturePlayback = !feedMode
            }
        }
    var muted by remember(player) { mutableStateOf(bookmark?.muted ?: player.muted) }
    val currentLoop = rememberUpdatedState(loop)
    val currentSpeed = rememberUpdatedState(mediaPlaybackSpeed(playbackSpeed))
    val reportIntent by rememberUpdatedState(onPlayIntentChange)
    val reportMuteIntent by rememberUpdatedState(onMuteIntentChange)
    val reportReady by rememberUpdatedState(onPlaybackReadyChange)
    val reportEnded by rememberUpdatedState(onPlaybackEnded)
    val currentActive = rememberUpdatedState(active)
    val foreground =
        remember(player) {
            mutableStateOf(
                !feedMode || UIApplication.sharedApplication.applicationState == UIApplicationStateActive,
            )
        }
    var playRequested by remember(player) { mutableStateOf(active && (bookmark?.playing ?: autoPlay)) }
    var appliedInitialIntent by remember(player) { mutableStateOf(false) }
    var appliedInitialAudio by remember(player) { mutableStateOf(false) }
    var state by remember(player) { mutableStateOf(VideoState(loading = active && autoPlay)) }
    val duration = remember(player) { ReadyMediaDuration() }
    DisposableEffect(player, player.currentItem) {
        val item = player.currentItem ?: return@DisposableEffect onDispose {}
        val center = NSNotificationCenter.defaultCenter
        val observer =
            center.addObserverForName(
                name = AVPlayerItemDidPlayToEndTimeNotification,
                `object` = item,
                queue = NSOperationQueue.mainQueue,
            ) {
                val visibleAndForeground = currentActive.value && foreground.value
                if (currentLoop.value && visibleAndForeground && playRequested) {
                    val zero = CMTimeMakeWithSeconds(seconds = 0.0, preferredTimescale = SEEK_TIMESCALE)
                    player.seekToTime(zero, toleranceBefore = zero, toleranceAfter = zero) { finished ->
                        val canResumeLoop =
                            currentLoop.value && currentActive.value && foreground.value && playRequested
                        if (finished && canResumeLoop) {
                            player.play()
                            player.rate = currentSpeed.value
                        }
                    }
                } else if (!currentLoop.value) {
                    val completedWhilePlaying = playRequested && visibleAndForeground
                    playRequested = false
                    reportIntent?.invoke(false)
                    if (completedWhilePlaying) reportEnded?.invoke()
                }
            }
        onDispose { center.removeObserver(observer) }
    }
    DisposableEffect(player) {
        val center = NSNotificationCenter.defaultCenter
        val resignObserver =
            center.addObserverForName(
                name = UIApplicationWillResignActiveNotification,
                `object` = null,
                queue = NSOperationQueue.mainQueue,
            ) {
                foreground.value = false
                player.pause()
            }
        val backgroundObserver =
            center.addObserverForName(
                name = UIApplicationDidEnterBackgroundNotification,
                `object` = null,
                queue = NSOperationQueue.mainQueue,
            ) {
                foreground.value = false
                player.pause()
            }
        val foregroundObserver =
            center.addObserverForName(
                name = UIApplicationDidBecomeActiveNotification,
                `object` = null,
                queue = NSOperationQueue.mainQueue,
            ) {
                foreground.value = true
            }
        onDispose {
            // Observers first: replacing the item while they are still registered can
            // deliver a callback that seeks or plays a player being torn down.
            center.removeObserver(foregroundObserver)
            center.removeObserver(resignObserver)
            center.removeObserver(backgroundObserver)
            // URL replacement reuses the controller. An old effect may retire after UIKit has
            // attached its successor; detach only the player this effect actually owns.
            if (controller.player == player) controller.player = null
            NativePlaybackContinuity.retain(
                url,
                player,
                PlaybackBookmark(seconds(player.currentTime()), playRequested, muted),
                recycle = inlinePlayers?.let { pool -> pool::recycle },
            )
            reportReady?.invoke(false)
        }
    }
    // Audio policy must not change a manually started or paused player's playback state.
    LaunchedEffect(player, initiallyMuted, active) {
        muted =
            if (!appliedInitialAudio && bookmark != null) {
                bookmark.muted
            } else if (feedMode) {
                initiallyMuted
            } else {
                initiallyMuted && SessionAudio.muted
            }
        appliedInitialAudio = true
        player.muted = muted
        if (active) {
            val category = if (muted) AVAudioSessionCategoryAmbient else AVAudioSessionCategoryPlayback
            val session = AVAudioSession.sharedInstance()
            session.setCategory(category, error = null)
            session.setActive(true, error = null)
        }
    }
    LaunchedEffect(player) {
        if (handoff == null && bookmark != null && bookmark.position > 0.0) {
            player.seekToTime(CMTimeMakeWithSeconds(bookmark.position, SEEK_TIMESCALE))
        }
    }
    LaunchedEffect(player, active, autoPlay) {
        playRequested = active && (if (!appliedInitialIntent) bookmark?.playing ?: autoPlay else autoPlay)
        if (active) appliedInitialIntent = true
    }
    LaunchedEffect(player, active, playRequested, foreground.value) {
        if (active && playRequested && foreground.value) {
            val knownDuration = state.duration
            if (knownDuration > 0.0 && seconds(player.currentTime()) >= knownDuration - 0.1) {
                val zero = CMTimeMakeWithSeconds(seconds = 0.0, preferredTimescale = SEEK_TIMESCALE)
                player.seekToTime(zero, toleranceBefore = zero, toleranceAfter = zero) { finished ->
                    val shouldPlay = active && playRequested && foreground.value
                    if (finished && shouldPlay) {
                        player.play()
                        player.rate = currentSpeed.value
                    }
                }
            } else {
                player.play()
                player.rate = currentSpeed.value
            }
        } else {
            player.pause()
        }
    }
    LaunchedEffect(player, playbackSpeed) {
        player.defaultRate = currentSpeed.value
        // Changing speed must not resume a clip paused by controls or the system.
        if (active && foreground.value && player.rate > 0f) player.rate = currentSpeed.value
    }
    LaunchedEffect(player, active) {
        if (!active) {
            reportReady?.invoke(false)
            return@LaunchedEffect
        }
        var reported = false
        var previousPosition = seconds(player.currentTime())
        var playbackStarted = false
        while (true) {
            // Says why a video stays black: decoder exhaustion shows as AVFoundation -11839 or -11819.
            player.currentItem?.error?.takeIf { !reported }?.let {
                reported = true
                NSLog("OrbinVideo AVPlayer failed: %@ %ld", it.domain, it.code)
            }
            val item = player.currentItem
            val failed = item?.status == AVPlayerItemStatusFailed || item?.error != null
            val ready = !failed && item?.status == AVPlayerItemStatusReadyToPlay
            val position = seconds(player.currentTime())
            if (player.rate > 0f && position > previousPosition) playbackStarted = true
            previousPosition = position
            val loading =
                !failed &&
                    playRequested &&
                    (
                        item == null ||
                            item.status == AVPlayerItemStatusUnknown ||
                            player.timeControlStatus == AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
                    )
            // AVItem readiness alone precedes decode/render. Audio has no video surface, so an
            // advancing media clock is also evidence that the selected item has actually started.
            val displayed = (controller.player == player && controller.readyForDisplay) || playbackStarted
            state =
                VideoState(
                    playing = !failed && player.rate > 0f,
                    position = position,
                    duration = duration.read(ready) { item?.let { seconds(it.duration) } ?: 0.0 },
                    loading = loading,
                    displayReady = ready && displayed && !loading,
                    failed = failed,
                )
            NativePlaybackContinuity.remember(url, PlaybackBookmark(position, playRequested, muted))
            reportReady?.invoke(state.displayReady && foreground.value)
            delay(CONTROLS_REFRESH_MS)
        }
    }
    Box(modifier) {
        UIKitViewController(
            factory = { controller },
            // The interop factory runs once per host, not once per remembered player. A URL
            // replacement must attach the player that the playback effects and controls use.
            // Only the page on screen offers picture in picture: neighbours composed by the pager
            // are not PiP sources.
            update = {
                if (it.player != player) it.player = player
                it.allowsPictureInPicturePlayback = !feedMode
                it.canStartPictureInPictureAutomaticallyFromInline = active && !feedMode
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
            properties = PASS_THROUGH,
        )
        val togglePlay: () -> Unit = {
            playRequested = if (feedMode || state.loading) !playRequested else player.rate <= 0f
            if (!playRequested) {
                player.pause()
            } else {
                if (state.duration > 0.0 && state.position >= state.duration - 0.1) {
                    val zero = CMTimeMakeWithSeconds(seconds = 0.0, preferredTimescale = SEEK_TIMESCALE)
                    player.seekToTime(zero, toleranceBefore = zero, toleranceAfter = zero) { finished ->
                        val shouldPlay = playRequested && currentActive.value && foreground.value
                        if (finished && shouldPlay) {
                            player.play()
                            player.rate = currentSpeed.value
                        }
                    }
                } else {
                    player.play()
                    player.rate = currentSpeed.value
                }
            }
            reportIntent?.invoke(playRequested)
        }
        val toggleMute: () -> Unit = {
            muted = SessionAudio.toggle(muted)
            reportMuteIntent?.invoke(muted)
            player.muted = muted
            val category = if (muted) AVAudioSessionCategoryAmbient else AVAudioSessionCategoryPlayback
            val session = AVAudioSession.sharedInstance()
            session.setCategory(category, error = null)
            session.setActive(true, error = null)
        }
        if (feedMode) {
            FeedPlaybackControls(
                playing = playRequested,
                muted = muted,
                onPlayPause = togglePlay,
                onMuteToggle = toggleMute,
                progress = state.feedProgress,
                onDoubleTap = onFeedLike,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            VideoControls(
                state = state.copy(muted = muted),
                onTogglePlay = togglePlay,
                onSeekTo = { target ->
                    player.seekToTime(CMTimeMakeWithSeconds(seconds = target, preferredTimescale = SEEK_TIMESCALE))
                },
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

private val VideoState.feedProgress: Float
    get() = if (duration > 0.0) (position / duration).toFloat() else 0f

private val VideoState.atEnd: Boolean
    get() = duration > 0.0 && position >= duration - 0.05 && !playing

/** A media time in seconds, or 0 while it is not yet known. */
@OptIn(ExperimentalForeignApi::class)
private fun seconds(time: CValue<CMTime>): Double = CMTimeGetSeconds(time).takeIf { it.isFinite() } ?: 0.0

internal actual val supportsWebM: Boolean
    get() {
        val parts =
            UIDevice.currentDevice.systemVersion
                .split('.')
                .mapNotNull(String::toIntOrNull)
        return (parts.firstOrNull() ?: 0) > 17 ||
            ((parts.firstOrNull() ?: 0) == 17 && (parts.getOrNull(1) ?: 0) >= 4)
    }

/**
 * WebKit plays the WebM container on iOS 17.4+, which AVPlayer does not. The file plays inline in
 * a page of its own (loaded directly, WebKit would hand it to the system's full-screen player) and
 * the page takes no touches: [VideoControls] drives it through script.
 */
@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun NativeWebMPlayer(
    url: String,
    modifier: Modifier,
    active: Boolean,
    autoPlay: Boolean,
    initiallyMuted: Boolean,
    loop: Boolean,
    preloader: NativeMediaPreloader?,
    feedMode: Boolean,
    onFeedLike: (() -> Unit)?,
    onPlayIntentChange: ((Boolean) -> Unit)?,
    onMuteIntentChange: ((Boolean) -> Unit)?,
    playbackSpeed: Float,
    onDoubleTapSave: (() -> Unit)?,
    onPlaybackReadyChange: ((Boolean) -> Unit)?,
    onPlaybackEnded: (() -> Unit)?,
) {
    // WebKit fetches the file in its own network process, outside this app's encrypted DNS.
    if (!systemLoadPermitted(url)) {
        // A feed or inline card keeps its thumbnail; the full viewer has room to say why.
        if (!feedMode) StreamingBlockedNotice(modifier)
        return
    }
    val handoff = remember(url, preloader) { NativePlaybackContinuity.takeWebM(url) }
    val bookmark = remember(url, preloader) { handoff?.bookmark ?: NativePlaybackContinuity.bookmark(url) }
    var muted by remember(url, initiallyMuted) { mutableStateOf(bookmark?.muted ?: initiallyMuted) }
    var playRequested by remember(url) { mutableStateOf(active && (bookmark?.playing ?: autoPlay)) }
    var appliedInitialIntent by remember(url) { mutableStateOf(false) }
    val reportIntent by rememberUpdatedState(onPlayIntentChange)
    val reportMuteIntent by rememberUpdatedState(onMuteIntentChange)
    val reportReady by rememberUpdatedState(onPlaybackReadyChange)
    val reportEnded by rememberUpdatedState(onPlaybackEnded)
    var playCommand by remember(url) { mutableIntStateOf((bookmark?.command ?: -1) + 1) }
    var foreground by remember(url) {
        mutableStateOf(
            !feedMode || UIApplication.sharedApplication.applicationState == UIApplicationStateActive,
        )
    }
    val currentActive by rememberUpdatedState(active)
    val currentLoop by rememberUpdatedState(loop)
    // Read mutable intent when dispatching, including notifications before another UI frame.
    val request by rememberUpdatedState {
        WebMPlaybackRequest(playCommand, playRequested && currentActive && foreground, muted, loop, playbackSpeed)
    }
    val live = remember(url) { LiveWebMSession() }
    val restorePosition = bookmark?.position?.takeIf { it.isFinite() && it > 0.0 }
    val navigation =
        remember(url) {
            WebMPageDelegate { webView ->
                if (live.active && webView.hasPlaybackSurface()) {
                    if (handoff == null && restorePosition != null) {
                        webView.evaluateJavaScript(
                            "(function(){var v=document.getElementById('v');if(!v||v.__orbinRestoredPosition)return;" +
                                "v.__orbinRestoredPosition=true;" +
                                "function restore(){v.currentTime=$restorePosition;}" +
                                "if(v.readyState>=1)restore();" +
                                "else v.addEventListener('loadedmetadata',restore,{once:true});})()",
                            completionHandler = null,
                        )
                    }
                    webView.evaluateJavaScript(webMPlaybackScript(request()), completionHandler = null)
                }
            }
        }
    val webView =
        remember(url, preloader) {
            val warmed = handoff?.view ?: preloader?.takeWebM(url)
            if (warmed != null) {
                warmed.applyWebMPolicy(navigation)
                if (!warmed.loading && live.active && warmed.hasPlaybackSurface()) {
                    if (handoff == null && restorePosition != null) {
                        warmed.evaluateJavaScript(
                            "(function(){var v=document.getElementById('v');if(!v||v.__orbinRestoredPosition)return;" +
                                "v.__orbinRestoredPosition=true;" +
                                "function restore(){v.currentTime=$restorePosition;}" +
                                "if(v.readyState>=1)restore();" +
                                "else v.addEventListener('loadedmetadata',restore,{once:true});})()",
                            completionHandler = null,
                        )
                    }
                    warmed.evaluateJavaScript(webMPlaybackScript(request()), completionHandler = null)
                }
                return@remember warmed
            }
            // In-memory only: the default store keeps WebKit's cache and cookies on disk,
            // which would undo the app's choice not to persist media (see AppGraph).
            // One shared store: a new store per view means a new WebContent process per video.
            WKWebView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0), configuration = webMViewConfiguration()).apply {
                applyWebMPolicy(navigation)
                opaque = false
                backgroundColor = UIColor.blackColor
                scrollView.scrollEnabled = false
                scrollView.bounces = false
                userInteractionEnabled = false
                val html =
                    "<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width," +
                        "initial-scale=1,maximum-scale=1\">" +
                        "<style>html,body{margin:0;width:100%;height:100%;" +
                        "background:#000;overflow:hidden}" +
                        "video{width:100%;height:100%;object-fit:contain}</style>" +
                        "</head><body><video id=\"v\" src=\"${url.escapeHtmlAttribute()}\" " +
                        "${if (muted) "muted " else ""}" +
                        "${if (loop) "loop " else ""}playsinline>" +
                        "</video></body></html>"
                loadWebMDocument(html, url, navigation)
            }
        }
    var state by remember(webView) { mutableStateOf(VideoState(loading = active && autoPlay)) }
    LaunchedEffect(webView, active, muted) {
        if (active) {
            val category = if (muted) AVAudioSessionCategoryAmbient else AVAudioSessionCategoryPlayback
            val session = AVAudioSession.sharedInstance()
            session.setCategory(category, error = null)
            session.setActive(true, error = null)
        }
    }
    LaunchedEffect(webView, active, autoPlay) {
        playRequested = active && (if (!appliedInitialIntent) bookmark?.playing ?: autoPlay else autoPlay)
        if (active) appliedInitialIntent = true
        playCommand++
    }
    // Apply controls immediately, then retry the same command after document/media loading.
    // Repeated polling only reports state once that command has been acknowledged by the page.
    LaunchedEffect(webView, playCommand, muted, loop, playbackSpeed) {
        val sent = request()
        webView.script(webMPlaybackScript(sent))?.let(::parseWebMState)?.let {
            if (playCommand == sent.command) {
                state = it.copy(loading = sent.play && (it.loading || !it.playing) && !it.atEnd)
                reportReady?.invoke(it.displayReady && currentActive && foreground)
            }
        }
    }
    LaunchedEffect(webView) {
        while (true) {
            val sent = request()
            webView.script(webMPlaybackScript(sent))?.let(::parseWebMState)?.let {
                if (playCommand == sent.command) {
                    state = it.copy(loading = sent.play && (it.loading || !it.playing) && !it.atEnd)
                    NativePlaybackContinuity.remember(
                        url,
                        PlaybackBookmark(it.position, playRequested, muted, playCommand),
                    )
                    reportReady?.invoke(it.displayReady && currentActive && foreground)
                    val completedClip = !currentLoop && it.atEnd
                    if (completedClip && playRequested) {
                        playRequested = false
                        playCommand++
                        reportIntent?.invoke(false)
                        if (currentActive && foreground) reportEnded?.invoke()
                    }
                }
            }
            delay(CONTROLS_REFRESH_MS)
        }
    }
    DisposableEffect(webView) {
        val center = NSNotificationCenter.defaultCenter
        val resignObserver =
            center.addObserverForName(
                name = UIApplicationWillResignActiveNotification,
                `object` = null,
                queue = NSOperationQueue.mainQueue,
            ) {
                if (!live.active) return@addObserverForName
                foreground = false
                playCommand++
                webView.evaluateJavaScript(
                    webMPlaybackScript(request().copy(command = playCommand, play = false, muted = muted)),
                    completionHandler = null,
                )
            }
        val backgroundObserver =
            center.addObserverForName(
                name = UIApplicationDidEnterBackgroundNotification,
                `object` = null,
                queue = NSOperationQueue.mainQueue,
            ) {
                if (!live.active) return@addObserverForName
                foreground = false
                playCommand++
                webView.evaluateJavaScript(
                    webMPlaybackScript(request().copy(command = playCommand, play = false, muted = muted)),
                    completionHandler = null,
                )
            }
        val foregroundObserver =
            center.addObserverForName(
                name = UIApplicationDidBecomeActiveNotification,
                `object` = null,
                queue = NSOperationQueue.mainQueue,
            ) {
                if (!live.active) return@addObserverForName
                foreground = true
                playCommand++
                webView.evaluateJavaScript(
                    webMPlaybackScript(request().copy(command = playCommand, play = playRequested && currentActive)),
                    completionHandler = null,
                )
            }
        onDispose {
            live.active = false
            navigation.releaseLocalDocument()
            center.removeObserver(foregroundObserver)
            center.removeObserver(resignObserver)
            center.removeObserver(backgroundObserver)
            // A neighbouring pager page must not keep playing audio or video.
            webView.navigationDelegate = null
            webView.UIDelegate = null
            webView.evaluateJavaScript(
                webMPlaybackScript(WebMPlaybackRequest(playCommand + 1, false, muted, loop, playbackSpeed)),
                null,
            )
            reportReady?.invoke(false)
        }
    }
    Box(modifier) {
        key(webView) {
            UIKitView(
                factory = { webView },
                onRelease = { released ->
                    NativePlaybackContinuity.retain(
                        url,
                        released,
                        PlaybackBookmark(state.position, playRequested, muted, playCommand),
                    )
                },
                modifier = Modifier.fillMaxSize(),
                properties = PASS_THROUGH,
            )
        }
        val toggleMute: () -> Unit = {
            muted = SessionAudio.toggle(muted)
            reportMuteIntent?.invoke(muted)
            val category = if (muted) AVAudioSessionCategoryAmbient else AVAudioSessionCategoryPlayback
            val session = AVAudioSession.sharedInstance()
            session.setCategory(category, error = null)
            session.setActive(true, error = null)
            webView.evaluateJavaScript(
                webMPlaybackScript(
                    WebMPlaybackRequest(playCommand, playRequested && active && foreground, muted, loop, playbackSpeed),
                ),
                null,
            )
        }
        val togglePlay: () -> Unit = {
            playRequested = if (feedMode || state.loading) !playRequested else !state.playing
            playCommand++
            state =
                state.copy(
                    playing = playRequested && state.displayReady && !state.loading,
                    loading = playRequested && (!state.displayReady || state.loading),
                )
            webView.evaluateJavaScript(
                webMPlaybackScript(
                    WebMPlaybackRequest(playCommand, playRequested && active && foreground, muted, loop, playbackSpeed),
                ),
                null,
            )
            reportIntent?.invoke(playRequested)
        }
        if (feedMode) {
            FeedPlaybackControls(
                playing = playRequested && !state.atEnd,
                muted = muted,
                onPlayPause = togglePlay,
                onMuteToggle = toggleMute,
                progress = state.feedProgress,
                onDoubleTap = onFeedLike,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            VideoControls(
                state = state.copy(muted = muted),
                onTogglePlay = togglePlay,
                onSeekTo = { target ->
                    webView.evaluateJavaScript("document.getElementById('v').currentTime=$target", null)
                },
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/**
 * Lets go of everything a video page holds. Blanking the page alone is not enough: WebKit keeps
 * the previous page, media player and decoder included, in its back-forward cache, and the view
 * itself lives until Kotlin's collector frees the wrapper. Unload the element first, then the page.
 */
internal fun WKWebView.tearDownMedia() {
    evaluateJavaScript(
        "document.querySelectorAll('video').forEach(function(v){v.pause();v.removeAttribute('src');v.load()})",
        null,
    )
    stopLoading()
    loadHTMLString("", baseURL = null)
    // UIKit interop owns attachment/removal of this view. Only stop its media here;
    // Compose may still have a queued interop transaction for the host.
}

/** One in-memory store for every video page, so they share a WebContent process. */
internal val mediaDataStore: WKWebsiteDataStore by lazy { WKWebsiteDataStore.nonPersistentDataStore() }

/** Runs [script] in the page and gives back its result as text, or null if it had none. */
private suspend fun WKWebView.script(script: String): String? {
    // A promoted view is briefly detached while UIKit interop transfers it into the active page.
    // Do not acknowledge play until WebKit has a window; the regular state poll retries it there.
    if (!hasPlaybackSurface()) return null
    return suspendCancellableCoroutine { continuation ->
        evaluateJavaScript(script) { result, _ ->
            if (continuation.isActive) continuation.resume(result as? String)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun WKWebView.hasPlaybackSurface(): Boolean =
    window != null &&
        bounds.useContents {
            size.width > MIN_WEBM_PLAYBACK_EDGE_POINTS && size.height > MIN_WEBM_PLAYBACK_EDGE_POINTS
        }

/** Muted inline preview for a catalog video; the thumbnail remains visible underneath until loaded. */
@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun NativeInlineLoop(
    url: String,
    modifier: Modifier,
    loop: Boolean,
    muted: Boolean,
) {
    // A preview is not worth a lookup the reader asked not to make; the thumbnail stays.
    if (!systemLoadPermitted(url)) return
    val navigation = remember(url) { WebMPageDelegate() }
    val webView =
        remember(url, loop, muted) {
            WKWebView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0), configuration = webMViewConfiguration()).apply {
                applyWebMPolicy(navigation)
                scrollView.scrollEnabled = false
                scrollView.bounces = false
                userInteractionEnabled = false
                val escapedUrl = url.escapeHtmlAttribute()
                val html =
                    "<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width," +
                        "initial-scale=1,maximum-scale=1\">" +
                        "<style>html,body{margin:0;width:100%;height:100%;" +
                        "background:transparent;overflow:hidden}" +
                        "video{width:100%;height:100%;object-fit:contain}</style>" +
                        "</head><body><video src=\"$escapedUrl\" autoplay " +
                        "${if (muted) "muted " else ""}${if (loop) "loop " else ""}playsinline>" +
                        "</video></body></html>"
                loadHTMLString(string = html, baseURL = null)
            }
        }
    DisposableEffect(webView) {
        onDispose {
            // Clear delegates before tearing the document down: tearDownMedia starts a
            // navigation, and WKWebView holds only a weak reference to the delegate.
            webView.navigationDelegate = null
            webView.UIDelegate = null
            webView.tearDownMedia()
        }
    }
    // Display only: taps must reach the card or post underneath, which opens the player.
    key(webView) {
        UIKitView(factory = { webView }, modifier = modifier, properties = PASS_THROUGH)
    }
}

private const val SEEK_TIMESCALE = 600
private const val CONTROLS_REFRESH_MS = 250L
private const val MIN_WEBM_PLAYBACK_EDGE_POINTS = 1.0

/**
 * The first frame comes from AVFoundation, not a web view: a WKWebView per card started a web
 * process and a video decoder for every video in view, which is what made long feeds and catalogs
 * crawl. Frames are decoded off the main thread, a few at a time, at card size, and kept in
 * [VideoFrames] so scrolling back is free. WebM, which AVFoundation can't open, keeps its thumbnail.
 */
@Composable
internal actual fun NativeVideoFrame(
    url: String,
    modifier: Modifier,
) {
    if (isWebMUrl(url)) return
    if (!systemLoadPermitted(url)) return
    var frame by remember(url) { mutableStateOf(VideoFrames.cached(url)) }
    LaunchedEffect(url) {
        if (frame == null) {
            // Fast flings cancel this delay and never open the file.
            awaitVideoLoadSettle()
            frame = VideoFrames.load(url)
        }
    }
    frame?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier) }
}

/** Mutable flag for a WebM page: Compose state is not safe to write from a WebKit callback. */
private class LiveWebMSession(
    var active: Boolean = true,
)

/** A native view that only draws; touches fall through to the Compose content behind it. */
@OptIn(ExperimentalComposeUiApi::class)
private val PASS_THROUGH = UIKitInteropProperties(interactionMode = null)

internal fun String.escapeHtmlAttribute(): String =
    replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
