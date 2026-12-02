package com.orbin.media

import android.content.Context
import coil3.ImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Prefetches images into Coil caches.
 *
 * Callers must pass a lifecycle-scoped [CoroutineScope] (typically `viewModelScope` or a
 * `rememberCoroutineScope` tied to a composition). The previous default
 * `CoroutineScope(Dispatchers.Default)` was unstructured and could not be cancelled when the
 * screen left.
 */
class ImagePreloader(
    private val context: Context,
    private val imageLoader: ImageLoader,
) {
    /** Prefetch a single image URL under [scope]. */
    fun prefetch(
        url: String,
        scope: CoroutineScope,
        maxDimensionPx: Int? = DEFAULT_PREFETCH_MAX_PX,
    ) {
        if (url.isBlank()) return
        scope.launch {
            imageLoader.execute(buildRequest(url, maxDimensionPx))
        }
    }

    /** Prefetch multiple image URLs in batch; the caller can cancel an obsolete viewport job. */
    fun prefetchBatch(
        urls: List<String>,
        scope: CoroutineScope,
        maxDimensionPx: Int? = DEFAULT_PREFETCH_MAX_PX,
    ): Job? {
        val distinct = urls.filter { it.isNotBlank() }.distinct()
        if (distinct.isEmpty()) return null
        return scope.launch {
            val disposables = distinct.map { url -> imageLoader.enqueue(buildRequest(url, maxDimensionPx)) }
            try {
                disposables.forEach { it.job.await() }
            } finally {
                disposables.forEach { it.dispose() }
            }
        }
    }

    private fun buildRequest(
        url: String,
        maxDimensionPx: Int?,
    ): ImageRequest {
        val builder =
            ImageRequest
                .Builder(context)
                .data(url)
                .precision(Precision.INEXACT)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
        if (maxDimensionPx != null && maxDimensionPx > 0) {
            builder.size(Size(maxDimensionPx, maxDimensionPx))
        }
        return builder.build()
    }

    private companion object {
        const val DEFAULT_PREFETCH_MAX_PX = 720
    }
}
