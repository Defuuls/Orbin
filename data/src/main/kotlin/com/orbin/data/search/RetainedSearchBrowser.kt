package com.orbin.data.search

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.orbin.core.common.web.WebViewBrowsingData
import com.orbin.provider.api.FourchanSearchSession
import com.orbin.provider.api.fourchanSearchInspectionScript
import com.orbin.provider.api.isFourchanWebSearchUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Application context avoids retaining the Activity while the Search destination is covered.
 *
 * This is the one place Orbin's traffic leaves its own HTTP client: the page, its verification
 * frames and their DNS lookups go through the system WebView. [clearBrowsingData] removes the
 * cookies, site storage and cache WebView wrote to disk as soon as the browser is closed.
 */
@SuppressLint("SetJavaScriptEnabled")
class RetainedSearchBrowser(
    context: Context,
    val session: FourchanSearchSession,
    scope: CoroutineScope,
    private val clearBrowsingData: (WebView) -> Unit = { WebViewBrowsingData.clear(it) },
) {
    private var requestId = -1L
    private var closed = false
    val view =
        WebView(context.applicationContext).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.safeBrowsingEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.javaScriptCanOpenWindowsAutomatically = false
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webViewClient =
                object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean = request.isForMainFrame && !isFourchanWebSearchUrl(request.url.toString())

                    override fun onPageStarted(
                        view: WebView,
                        url: String?,
                        favicon: Bitmap?,
                    ) {
                        session.started(url, requestId)
                    }

                    override fun onPageFinished(
                        view: WebView,
                        url: String?,
                    ) {
                        if (closed || url == null) return
                        if (view.url != url || view.progress < WEB_PAGE_PROGRESS_COMPLETE) return
                        if (!isFourchanWebSearchUrl(url)) return
                        val token = requestId
                        val offset = session.state.value.offset
                        view.evaluateJavascript(
                            fourchanSearchInspectionScript(offset),
                        ) { payload -> session.page(url, payload, token) }
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError,
                    ) {
                        if (!closed &&
                            request.isForMainFrame
                        ) {
                            session.fail(
                                request.url.toString(),
                                "4chan search could not load. Retry the search.",
                                requestId,
                            )
                        }
                    }
                }
        }
    private val requests =
        scope.launch {
            session.state.map { it.requestUrl to it.requestId }.distinctUntilChanged().collect { (url, token) ->
                if (!closed && url != null && token != requestId) {
                    view.stopLoading()
                    requestId = token
                    view.loadUrl(url)
                }
            }
        }

    fun close() {
        if (closed) return
        closed = true
        requests.cancel()
        view.stopLoading()
        (view.parent as? ViewGroup)?.removeView(view)
        // Before destroy(): the cache is cleared through the view, which cannot be used afterwards.
        clearBrowsingData(view)
        view.destroy()
    }
}

private const val WEB_PAGE_PROGRESS_COMPLETE = 100
