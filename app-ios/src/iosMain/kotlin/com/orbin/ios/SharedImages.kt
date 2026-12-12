package com.orbin.ios

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.serviceLoaderEnabled

/**
 * The one image loader for the shared screens on iOS. Bytes come only through [AppGraph.client],
 * so pictures get the same encrypted DNS, user agent and no-URL-cache policy as everything else.
 * Discovered components are off, so a fetcher with its own HTTP client can never be picked up.
 */
internal val sharedImages: ImageLoader by lazy {
    ImageLoader
        .Builder(PlatformContext.INSTANCE)
        .serviceLoaderEnabled(false)
        .components {
            add(KtorNetworkFetcherFactory(httpClient = { AppGraph.client }))
        }.build()
}

/**
 * Makes [sharedImages] Coil's singleton, so a shared screen that is handed no loader (Feed,
 * Immersive, Thread, Search, Library) still loads through the app's client. Safe to call twice.
 */
internal fun installSharedImages() {
    SingletonImageLoader.setSafe { sharedImages }
}
