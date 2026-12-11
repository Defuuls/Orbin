@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.orbin.ios

import com.orbin.core.model.allowsSystemNetworkFeatures
import com.orbin.domain.link.LinkPolicy
import com.orbin.platform.topViewController
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSError
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.create
import platform.UIKit.UIAction
import platform.UIKit.UIButton
import platform.UIKit.UIButtonTypeSystem
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIControlStateNormal
import platform.UIKit.UIModalPresentationPageSheet
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIViewController
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebsiteDataStore
import platform.darwin.NSObject

/** What a UI test looks for when Help has opened inside the app. */
internal const val HELP_BROWSER = "settings-help-browser"

private const val HELP_BROWSER_CLOSE = "settings-help-browser-close"

/**
 * `accessibilityIdentifier` lives on a category. Casting to that protocol fails Kotlin's instance
 * check and the exception aborts the process, so the setter is called as Objective-C does.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun UIView.identify(id: String) {
    performSelector(
        aSelector = NSSelectorFromString("setAccessibilityIdentifier:"),
        withObject = NSString.create(string = id),
    )
}

/** Height of the Close control, in points. The settings rows use the same 52. */
private const val CLOSE_BAR_POINTS = 52.0

/**
 * Opens Help in a web view inside the app. The page can only follow https links
 * [LinkPolicy] accepts, and nothing opens under Strict DNS.
 */
internal fun presentHelpBrowser(url: String) {
    val safe = helpBrowserTarget(url, NativeUiSettings.current.allowsSystemNetworkFeatures) ?: return
    val presenter = topViewController() ?: return
    val page = HelpBrowserController(safe)
    page.modalPresentationStyle = UIModalPresentationPageSheet
    presenter.presentViewController(page, animated = true, completion = null)
}

internal class HelpBrowserController(
    private val url: String,
) : UIViewController(nibName = null, bundle = null) {
    private val navigation = HelpBrowserNavigation()
    private var web: WKWebView? = null
    private var close: UIButton? = null

    override fun viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor.whiteColor
        view.identify(HELP_BROWSER)
        title = "Help"
        val dismiss =
            UIButton.buttonWithType(UIButtonTypeSystem).apply {
                setTitle("Close", forState = UIControlStateNormal)
                val action =
                    UIAction.actionWithHandler { _ ->
                        dismissViewControllerAnimated(true, null)
                    }
                addAction(action, UIControlEventTouchUpInside)
                identify(HELP_BROWSER_CLOSE)
            }
        view.addSubview(dismiss)
        close = dismiss
        val page =
            WKWebView(
                frame = CGRectMake(0.0, 0.0, 0.0, 0.0),
                configuration =
                    WKWebViewConfiguration().apply {
                        websiteDataStore = WKWebsiteDataStore.nonPersistentDataStore()
                        defaultWebpagePreferences.allowsContentJavaScript = true
                    },
            )
        page.navigationDelegate = navigation
        page.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        page.identify(HELP_BROWSER)
        view.addSubview(page)
        web = page
        val target = NSURL.URLWithString(url) ?: return
        page.loadRequest(NSURLRequest.requestWithURL(target))
    }

    override fun viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        val width = view.bounds.useContents { size.width }
        val height = view.bounds.useContents { size.height }
        close?.setFrame(CGRectMake(0.0, 0.0, width, CLOSE_BAR_POINTS))
        web?.setFrame(CGRectMake(0.0, CLOSE_BAR_POINTS, width, (height - CLOSE_BAR_POINTS).coerceAtLeast(0.0)))
    }
}

/**
 * Stays on https pages. A tap that leaves https, including javascript and file URLs, is cancelled.
 * WKWebView holds this weakly, so the controller keeps it.
 */
private class HelpBrowserNavigation :
    NSObject(),
    WKNavigationDelegateProtocol {
    override fun webView(
        webView: WKWebView,
        decidePolicyForNavigationAction: WKNavigationAction,
        decisionHandler: (WKNavigationActionPolicy) -> Unit,
    ) {
        val address = decidePolicyForNavigationAction.request.URL?.absoluteString
        val allow = address != null && LinkPolicy.sanitize(address) != null
        decisionHandler(
            if (allow) {
                WKNavigationActionPolicy.WKNavigationActionPolicyAllow
            } else {
                WKNavigationActionPolicy.WKNavigationActionPolicyCancel
            },
        )
    }

    @ObjCSignatureOverride
    override fun webView(
        webView: WKWebView,
        didFailNavigation: WKNavigation?,
        withError: NSError,
    ) = Unit

    @ObjCSignatureOverride
    override fun webView(
        webView: WKWebView,
        didFailProvisionalNavigation: WKNavigation?,
        withError: NSError,
    ) = Unit
}
