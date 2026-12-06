@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.orbin.ios

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSKeyValueObservingProtocol
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.addObserver
import platform.Foundation.distantPast
import platform.Foundation.removeObserver
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIBarButtonItemStyle
import platform.UIKit.UIBarButtonSystemItem
import platform.UIKit.UIColor
import platform.UIKit.UIImage
import platform.UIKit.UINavigationBar
import platform.UIKit.UINavigationItem
import platform.UIKit.UIProgressView
import platform.UIKit.UIProgressViewStyle
import platform.UIKit.UIToolbar
import platform.UIKit.UIViewController
import platform.WebKit.WKAudiovisualMediaTypeAll
import platform.WebKit.WKFrameInfo
import platform.WebKit.WKMediaCaptureType
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKNavigationResponse
import platform.WebKit.WKNavigationResponsePolicy
import platform.WebKit.WKPermissionDecision
import platform.WebKit.WKSecurityOrigin
import platform.WebKit.WKUIDelegateProtocol
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebsiteDataStore
import platform.WebKit.WKWindowFeatures
import platform.darwin.NSObject
import kotlin.coroutines.resume

internal actual val supportsInAppBrowser: Boolean = true

/**
 * Where the browser keeps sites' cookies, storage and cache until "Clear local activity". This is
 * the system's persistent web store; nothing else in Orbin uses it (search and the video players
 * have their own throwaway stores), so it holds only pages opened in the browser.
 */
private val browserWebsiteData: WKWebsiteDataStore
    get() = WKWebsiteDataStore.defaultDataStore()

internal actual suspend fun clearInAppBrowserData() =
    withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine { continuation ->
            browserWebsiteData.removeDataOfTypes(WKWebsiteDataStore.allWebsiteDataTypes(), NSDate.distantPast) {
                if (continuation.isActive) continuation.resume(Unit)
            }
        }
    }

/**
 * The browser's web view settings. Pages get JavaScript and site storage, as in any browser, but
 * no pop-up windows, no media that plays before a tap, and fraudulent-site warnings stay on.
 * WebKit blocks third-party cookies and mixed content on its own.
 */
private fun browserViewConfiguration(): WKWebViewConfiguration =
    WKWebViewConfiguration().apply {
        websiteDataStore = WKWebsiteDataStore.nonPersistentDataStore()
        allowsInlineMediaPlayback = true
        mediaTypesRequiringUserActionForPlayback = WKAudiovisualMediaTypeAll
        preferences.javaScriptCanOpenWindowsAutomatically = false
        preferences.fraudulentWebsiteWarningEnabled = true
        defaultWebpagePreferences.allowsContentJavaScript = true
    }

/**
 * Applies [allowsInAppBrowserNavigation] to every load, refuses downloads, and denies the camera,
 * microphone and motion sensors. Location needs a usage description Orbin does not declare, so
 * WebKit refuses it without asking. File uploads open the system picker, which shares only what
 * the person picks; iOS gives apps no way to turn it off.
 */
private class BrowserPageDelegate(
    private val onChromeChanged: () -> Unit,
) : NSObject(),
    WKNavigationDelegateProtocol,
    WKUIDelegateProtocol,
    NSKeyValueObservingProtocol {
    override fun observeValueForKeyPath(
        keyPath: String?,
        ofObject: Any?,
        change: Map<Any?, *>?,
        context: COpaquePointer?,
    ) {
        onChromeChanged()
    }

    @ObjCSignatureOverride
    override fun webView(
        webView: WKWebView,
        didStartProvisionalNavigation: WKNavigation?,
    ) {
        onChromeChanged()
    }

    @ObjCSignatureOverride
    override fun webView(
        webView: WKWebView,
        didReceiveServerRedirectForProvisionalNavigation: WKNavigation?,
    ) {
        onChromeChanged()
    }

    @ObjCSignatureOverride
    override fun webView(
        webView: WKWebView,
        didCommitNavigation: WKNavigation?,
    ) {
        onChromeChanged()
    }

    @ObjCSignatureOverride
    override fun webView(
        webView: WKWebView,
        didFinishNavigation: WKNavigation?,
    ) {
        onChromeChanged()
    }

    @ObjCSignatureOverride
    override fun webView(
        webView: WKWebView,
        didFailNavigation: WKNavigation?,
        withError: NSError,
    ) {
        onChromeChanged()
    }

    @ObjCSignatureOverride
    override fun webView(
        webView: WKWebView,
        didFailProvisionalNavigation: WKNavigation?,
        withError: NSError,
    ) {
        onChromeChanged()
    }

    override fun webViewWebContentProcessDidTerminate(webView: WKWebView) {
        onChromeChanged()
    }

    override fun webView(
        webView: WKWebView,
        decidePolicyForNavigationAction: WKNavigationAction,
        decisionHandler: (WKNavigationActionPolicy) -> Unit,
    ) {
        val url = decidePolicyForNavigationAction.request.URL?.absoluteString
        val mainFrame = decidePolicyForNavigationAction.targetFrame?.mainFrame != false
        decisionHandler(
            if (allowsInAppBrowserNavigation(url, mainFrame)) {
                WKNavigationActionPolicy.WKNavigationActionPolicyAllow
            } else {
                WKNavigationActionPolicy.WKNavigationActionPolicyCancel
            },
        )
    }

    override fun webView(
        webView: WKWebView,
        decidePolicyForNavigationResponse: WKNavigationResponse,
        decisionHandler: (WKNavigationResponsePolicy) -> Unit,
    ) {
        // Whatever WebKit cannot show would become a download, and the browser never saves files.
        decisionHandler(
            if (decidePolicyForNavigationResponse.canShowMIMEType) {
                WKNavigationResponsePolicy.WKNavigationResponsePolicyAllow
            } else {
                WKNavigationResponsePolicy.WKNavigationResponsePolicyCancel
            },
        )
    }

    /** target=_blank and window.open load in this view, through the same navigation rule. */
    override fun webView(
        webView: WKWebView,
        createWebViewWithConfiguration: WKWebViewConfiguration,
        forNavigationAction: WKNavigationAction,
        windowFeatures: WKWindowFeatures,
    ): WKWebView? {
        val url = forNavigationAction.request.URL?.absoluteString
        if (forNavigationAction.targetFrame == null && allowsInAppBrowserNavigation(url, mainFrame = true)) {
            webView.loadRequest(forNavigationAction.request)
        }
        return null
    }

    override fun webView(
        webView: WKWebView,
        requestMediaCapturePermissionForOrigin: WKSecurityOrigin,
        initiatedByFrame: WKFrameInfo,
        type: WKMediaCaptureType,
        decisionHandler: (WKPermissionDecision) -> Unit,
    ) {
        decisionHandler(WKPermissionDecision.WKPermissionDecisionDeny)
    }

    override fun webView(
        webView: WKWebView,
        requestDeviceOrientationAndMotionPermissionForOrigin: WKSecurityOrigin,
        initiatedByFrame: WKFrameInfo,
        decisionHandler: (WKPermissionDecision) -> Unit,
    ) {
        decisionHandler(WKPermissionDecision.WKPermissionDecisionDeny)
    }
}

/**
 * Native UIKit in-app browser hosting a hardened [WKWebView] with a navigation bar and toolbar
 * (Back, Forward, Reload, Open in Safari, Done).
 */
internal class InAppBrowserViewController(
    private val initialUrl: String,
    private val onOpenExternal: (String) -> Unit,
) : UIViewController(nibName = null, bundle = null) {
    // WKWebView holds its delegates weakly; the controller keeps this one alive.
    private val delegate = BrowserPageDelegate(::refreshChrome)
    private var observing = false
    private var closed = false

    private val webView =
        WKWebView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0), configuration = browserViewConfiguration()).apply {
            translatesAutoresizingMaskIntoConstraints = false
            navigationDelegate = delegate
            UIDelegate = delegate
            allowsBackForwardNavigationGestures = false
            allowsLinkPreview = false
        }

    private val navItem = UINavigationItem(title = initialUrl)
    private val navBar =
        UINavigationBar().apply {
            translatesAutoresizingMaskIntoConstraints = false
        }
    private val progressView =
        UIProgressView(progressViewStyle = UIProgressViewStyle.UIProgressViewStyleBar).apply {
            translatesAutoresizingMaskIntoConstraints = false
            hidden = true
        }
    private val toolbar =
        UIToolbar().apply {
            translatesAutoresizingMaskIntoConstraints = false
        }

    private lateinit var backItem: UIBarButtonItem
    private lateinit var forwardItem: UIBarButtonItem

    override fun viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor.systemBackgroundColor

        val doneItem =
            UIBarButtonItem(
                barButtonSystemItem = UIBarButtonSystemItem.UIBarButtonSystemItemDone,
                target = this,
                action = NSSelectorFromString("onDoneTapped"),
            )
        val reloadItem =
            UIBarButtonItem(
                barButtonSystemItem = UIBarButtonSystemItem.UIBarButtonSystemItemRefresh,
                target = this,
                action = NSSelectorFromString("onReloadTapped"),
            )
        val openExternalItem =
            UIBarButtonItem(
                image = UIImage.systemImageNamed("safari"),
                style = UIBarButtonItemStyle.UIBarButtonItemStylePlain,
                target = this,
                action = NSSelectorFromString("onOpenExternalTapped"),
            )
        backItem =
            UIBarButtonItem(
                image = UIImage.systemImageNamed("chevron.backward"),
                style = UIBarButtonItemStyle.UIBarButtonItemStylePlain,
                target = this,
                action = NSSelectorFromString("onBackTapped"),
            )
        forwardItem =
            UIBarButtonItem(
                image = UIImage.systemImageNamed("chevron.forward"),
                style = UIBarButtonItemStyle.UIBarButtonItemStylePlain,
                target = this,
                action = NSSelectorFromString("onForwardTapped"),
            )
        val flex = {
            UIBarButtonItem(
                barButtonSystemItem = UIBarButtonSystemItem.UIBarButtonSystemItemFlexibleSpace,
                target = null,
                action = null,
            )
        }

        navItem.leftBarButtonItem = doneItem
        navBar.setItems(listOf(navItem), animated = false)
        toolbar.setItems(
            listOf(backItem, flex(), forwardItem, flex(), reloadItem, flex(), openExternalItem),
            animated = false,
        )

        view.addSubview(navBar)
        view.addSubview(webView)
        view.addSubview(progressView)
        view.addSubview(toolbar)

        val safeArea = view.safeAreaLayoutGuide
        NSLayoutConstraint.activateConstraints(
            listOf(
                navBar.topAnchor.constraintEqualToAnchor(safeArea.topAnchor),
                navBar.leadingAnchor.constraintEqualToAnchor(view.leadingAnchor),
                navBar.trailingAnchor.constraintEqualToAnchor(view.trailingAnchor),
                progressView.topAnchor.constraintEqualToAnchor(navBar.bottomAnchor),
                progressView.leadingAnchor.constraintEqualToAnchor(view.leadingAnchor),
                progressView.trailingAnchor.constraintEqualToAnchor(view.trailingAnchor),
                webView.topAnchor.constraintEqualToAnchor(navBar.bottomAnchor),
                webView.leadingAnchor.constraintEqualToAnchor(view.leadingAnchor),
                webView.trailingAnchor.constraintEqualToAnchor(view.trailingAnchor),
                webView.bottomAnchor.constraintEqualToAnchor(toolbar.topAnchor),
                toolbar.leadingAnchor.constraintEqualToAnchor(view.leadingAnchor),
                toolbar.trailingAnchor.constraintEqualToAnchor(view.trailingAnchor),
                toolbar.bottomAnchor.constraintEqualToAnchor(safeArea.bottomAnchor),
            ),
        )

        CHROME_KEY_PATHS.forEach { keyPath ->
            webView.addObserver(delegate, forKeyPath = keyPath, options = 0uL, context = null)
        }
        observing = true
        NSURL.URLWithString(initialUrl)?.let { webView.loadRequest(NSURLRequest.requestWithURL(it)) }
        refreshChrome()
    }

    override fun viewDidDisappear(animated: Boolean) {
        super.viewDidDisappear(animated)
        if (beingDismissed) {
            closePage()
        }
    }

    private fun refreshChrome() {
        val currentUrl = webView.URL?.absoluteString?.takeIf { it.isNotBlank() } ?: initialUrl
        navItem.title = webView.title?.takeIf { it.isNotBlank() } ?: currentUrl
        backItem.enabled = webView.canGoBack
        forwardItem.enabled = webView.canGoForward
        val loading = webView.loading
        progressView.hidden = !loading
        if (loading) {
            progressView.setProgress(webView.estimatedProgress.toFloat().coerceIn(0f, 1f), animated = true)
        }
    }

    private fun closePage() {
        if (closed) return
        closed = true
        if (observing) {
            CHROME_KEY_PATHS.forEach { keyPath -> webView.removeObserver(delegate, forKeyPath = keyPath) }
            observing = false
        }
        webView.stopLoading()
        webView.navigationDelegate = null
        webView.UIDelegate = null
        webView.loadHTMLString("", baseURL = null)
    }

    @ObjCAction
    fun onDoneTapped() {
        closePage()
        dismissViewControllerAnimated(true, completion = null)
    }

    @ObjCAction
    fun onBackTapped() {
        if (webView.canGoBack) webView.goBack()
    }

    @ObjCAction
    fun onForwardTapped() {
        if (webView.canGoForward) webView.goForward()
    }

    @ObjCAction
    fun onReloadTapped() {
        webView.reload()
    }

    @ObjCAction
    fun onOpenExternalTapped() {
        val current = webView.URL?.absoluteString?.takeIf { it.isNotBlank() } ?: initialUrl
        onOpenExternal(current)
    }
}

private val CHROME_KEY_PATHS =
    listOf("URL", "title", "loading", "estimatedProgress", "canGoBack", "canGoForward")
