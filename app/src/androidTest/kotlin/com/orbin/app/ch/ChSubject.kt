package com.orbin.app.ch

import android.content.Context
import com.orbin.media.di.VideoMediaEntryPoint
import dagger.hilt.android.EntryPointAccessors
import java.io.File

/**
 * The loopback server and cache as the CH scenarios drive it: exactly the caller-compatibility
 * signatures from `docs/media/video-playback-spec.md`, nothing more.
 *
 * Each implementation under comparison supplies one binding. Scenarios are written once against
 * this interface and run against every binding, so old and new are measured by the same code.
 */
interface ChServer {
    fun maxCacheBytes(): Long

    suspend fun setMaxCacheBytes(bytes: Long)

    suspend fun source(url: String): String

    fun watch(url: String)

    fun unwatch(url: String)

    suspend fun prefetch(url: String)

    suspend fun cachedFile(url: String): File?

    suspend fun downloadedFile(url: String): File?

    suspend fun evict(url: String)

    suspend fun cacheSize(): Long

    suspend fun clearCache()

    suspend fun purgeUnwatched()

    fun close()
}

/** One implementation under comparison. */
interface ChSubject {
    /** `old` or `new`; part of every recording's file name. */
    val name: String

    fun server(context: Context): ChServer
}

/**
 * The implementation that ships today, reached only through the app's Hilt graph and the
 * caller-compatibility signatures. No CH code may import anything else from `com.orbin.media.video`.
 */
object ShippedSubject : ChSubject {
    override val name = "old"

    override fun server(context: Context): ChServer {
        val server =
            EntryPointAccessors
                .fromApplication(context.applicationContext, VideoMediaEntryPoint::class.java)
                .videoServer()
        return object : ChServer {
            override fun maxCacheBytes() = server.maxCacheBytes()

            override suspend fun setMaxCacheBytes(bytes: Long) = server.setMaxCacheBytes(bytes)

            override suspend fun source(url: String) = server.source(url)

            override fun watch(url: String) = server.watch(url)

            override fun unwatch(url: String) = server.unwatch(url)

            override suspend fun prefetch(url: String) = server.prefetch(url)

            override suspend fun cachedFile(url: String) = server.cachedFile(url)

            override suspend fun downloadedFile(url: String) = server.downloadedFile(url)

            override suspend fun evict(url: String) = server.evict(url)

            override suspend fun cacheSize() = server.cacheSize()

            override suspend fun clearCache() = server.clearCache()

            override suspend fun purgeUnwatched() = server.purgeUnwatched()

            override fun close() = server.close()
        }
    }
}

/** Every implementation the scenarios run against. The clean-room implementation joins in PR6. */
val chSubjects: List<ChSubject> = listOf(ShippedSubject)
