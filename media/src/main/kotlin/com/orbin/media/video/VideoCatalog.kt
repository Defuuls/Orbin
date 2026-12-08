@file:Suppress("TooManyFunctions", "ReturnCount")

package com.orbin.media.video

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.ArrayDeque

internal const val MAX_BACKGROUND_DOWNLOADS = 2
internal const val MAX_WAITING_PREFETCHES = 6

/**
 * The process-wide set of videos this server knows about: who is on screen,
 * which downloads are running, and the bytes already finished.
 */
internal class VideoCatalog(
    private val disk: VideoDisk,
    private val originCalls: okhttp3.OkHttpClient,
    private val ceiling: () -> Long,
    private val clock: () -> Long,
) : LoopbackStreams {
    private val lock = Any()
    private val byUrl = HashMap<String, TransferSession>()
    private val byId = HashMap<String, TransferSession>()
    private val extensions = HashMap<String, String>()
    private val watched = HashSet<String>()
    private val awaited = HashSet<String>()
    private val silentRefetch = HashSet<String>()
    private val waiting = ArrayDeque<String>()
    private val background = HashSet<String>()
    private val progress = HashMap<String, MutableStateFlow<Float?>>()
    private val loaded = HashMap<String, MutableStateFlow<List<Pair<Float, Float>>>>()
    private val fileOnly = HashMap<String, File>()

    fun watch(url: String) {
        if (!url.isRemote()) return
        synchronized(lock) { watched.add(url) }
    }

    fun unwatch(url: String) {
        synchronized(lock) { watched.remove(url) }
    }

    fun progressOf(url: String): StateFlow<Float?> =
        synchronized(lock) {
            progress.getOrPut(url) { MutableStateFlow(currentFraction(url)) }
        }

    fun loadedOf(url: String): StateFlow<List<Pair<Float, Float>>> =
        synchronized(lock) {
            loaded.getOrPut(url) { MutableStateFlow(currentRanges(url)) }
        }

    /** Loopback registration for [url], starting or joining its download. Null when the file is already finished. */
    fun beginForeground(url: String): TransferSession? {
        synchronized(lock) {
            watched.add(url)
            val existing = byUrl[url]
            if (existing != null && !existing.isFinished()) return existing
            val finished = finishedFile(url)
            if (finished != null && !disk.integrityMismatch(videoStreamId(url), finished)) {
                touch(finished)
                fileOnly[videoStreamId(url)] = finished
                publish(url, null)
                return null
            }
            if (finished != null && disk.integrityMismatch(videoStreamId(url), finished)) {
                if (!silentRefetch.add(url)) {
                    publishFailure(url)
                    return null
                }
                disk.deleteEntry(videoStreamId(url), extension(url))
            } else if (existing?.isFailed() == true && url in silentRefetch) {
                return existing
            }
            return startLocked(url, foreground = true)
        }
    }

    fun prefetch(url: String) {
        if (!url.isRemote()) return
        synchronized(lock) {
            if (finishedFile(url) != null || byUrl.containsKey(url)) return
            waiting.remove(url)
            waiting.addLast(url)
            while (waiting.size > MAX_WAITING_PREFETCHES) waiting.removeFirst()
            pumpLocked()
        }
    }

    fun cachedFile(url: String): File? {
        return synchronized(lock) {
            val session = byUrl[url]
            val published = session?.publishedFile()
            if (published != null) return published
            if (session != null && !session.isFinished()) return null
            finishedFile(url)
        }
    }

    fun failureStatus(url: String): Int? = synchronized(lock) { byUrl[url]?.failedStatus() }

    /** Drops an in-flight retry and allows exactly one new request. */
    fun abandonForRetry(url: String) {
        synchronized(lock) {
            silentRefetch.remove(url)
            stopLocked(url, deletePartial = true)
        }
    }

    fun evict(url: String) {
        synchronized(lock) {
            silentRefetch.remove(url)
            watched.remove(url)
            awaited.remove(url)
            stopLocked(url, deletePartial = true)
            disk.deleteEntry(videoStreamId(url), extension(url))
            fileOnly.remove(videoStreamId(url))
            publishFailure(url)
        }
    }

    fun markAwaited(url: String) {
        synchronized(lock) { awaited.add(url) }
    }

    fun clearAwaited(url: String) {
        synchronized(lock) { awaited.remove(url) }
    }

    fun isActive(url: String): Boolean = synchronized(lock) { byUrl[url]?.isFinished() == false }

    fun trim() {
        synchronized(lock) { disk.trimTo(ceiling(), protectedPaths()) }
    }

    fun clearFinished() {
        synchronized(lock) {
            val active = byUrl.filterValues { !it.isFinished() }.keys
            disk.finishedVideoFiles().forEach { it.delete() }
            byUrl.filterValues { it.isFinished() }.keys.forEach { url ->
                val id = videoStreamId(url)
                byId.remove(id)
                fileOnly.remove(id)
                disk.metaFile(id).delete()
            }
            byUrl.entries.removeIf { it.value.isFinished() }
            progress.keys.filter { it !in active }.forEach { key -> progress[key]?.value = null }
        }
    }

    fun purgeExceptOpen() {
        synchronized(lock) {
            val keep = watched + awaited
            val dropping = byUrl.keys.filter { it !in keep }
            dropping.forEach { stopLocked(it, deletePartial = true) }
            waiting.removeIf { it !in keep }
            disk.deleteAllExcept(protectedPaths())
            progress.keys.filter { it !in keep }.forEach { key -> progress[key]?.value = null }
        }
    }

    fun closeAll() {
        synchronized(lock) {
            byUrl.values.toList().forEach { it.cancel() }
            byUrl.clear()
            byId.clear()
            waiting.clear()
            background.clear()
        }
    }

    override fun open(id: String): ServedMedia? =
        synchronized(lock) {
            val session = byId[id]
            if (session != null) {
                val file = session.publishedFile()
                return ServedMedia(session.contentType(), session, file)
            }
            val file = fileOnly[id] ?: return null
            if (!file.isFile) return null
            return ServedMedia("video/webm", null, file)
        }

    private fun startLocked(
        url: String,
        foreground: Boolean,
    ): TransferSession {
        val id = videoStreamId(url)
        val ext = extension(url)
        extensions[url] = ext
        val session =
            TransferSession(
                remoteUrl = url,
                id = id,
                disk = disk,
                extension = ext,
                originCalls = originCalls,
                ceilingBytes = ceiling,
                clock = clock,
            ) { onSession(url) }
        byUrl[url] = session
        byId[id] = session
        if (!foreground) background.add(url)
        session.start()
        return session
    }

    private fun onSession(url: String) {
        synchronized(lock) {
            val session = byUrl[url] ?: return
            publish(url, session)
            if (session.isFinished() || session.failedStatus() != null) {
                background.remove(url)
                pumpLocked()
            }
        }
    }

    private fun pumpLocked() {
        if (foregroundBusy()) return
        while (background.size < MAX_BACKGROUND_DOWNLOADS && waiting.isNotEmpty()) {
            val url = waiting.removeFirst()
            if (finishedFile(url) != null || byUrl.containsKey(url)) continue
            startLocked(url, foreground = false)
        }
    }

    private fun foregroundBusy(): Boolean = (watched + awaited).any { url -> byUrl[url]?.isFinished() == false }

    private fun stopLocked(
        url: String,
        deletePartial: Boolean,
    ) {
        waiting.remove(url)
        background.remove(url)
        val session = byUrl.remove(url)
        byId.remove(videoStreamId(url))
        session?.cancel()
        if (deletePartial) disk.partialFile(videoStreamId(url), extension(url)).delete()
    }

    private fun finishedFile(url: String): File? {
        val file = disk.finishedFile(videoStreamId(url), extension(url))
        return file.takeIf { it.isFile }
    }

    private fun extension(url: String): String = extensions[url] ?: videoExtension(url)

    private fun touch(file: File) {
        file.setLastModified(clock())
    }

    private fun protectedPaths(): Set<String> {
        val urls = watched + awaited + byUrl.filterValues { !it.isFinished() }.keys
        return urls
            .flatMap { url ->
                val id = videoStreamId(url)
                val ext = extension(url)
                listOf(
                    disk.finishedFile(id, ext).absolutePath,
                    disk.partialFile(id, ext).absolutePath,
                    disk.metaFile(id).absolutePath,
                )
            }.toSet()
    }

    private fun publish(
        url: String,
        session: TransferSession?,
    ) {
        progress.getOrPut(url) { MutableStateFlow(null) }.value = session?.prefixFraction()
        loaded.getOrPut(url) { MutableStateFlow(emptyList()) }.value = session?.coveredFractions().orEmpty()
    }

    private fun publishFailure(url: String) {
        progress.getOrPut(url) { MutableStateFlow(null) }.value = null
        loaded.getOrPut(url) { MutableStateFlow(emptyList()) }.value = emptyList()
    }

    private fun currentFraction(url: String): Float? = byUrl[url]?.prefixFraction()

    private fun currentRanges(url: String): List<Pair<Float, Float>> = byUrl[url]?.coveredFractions().orEmpty()
}

private fun String.isRemote(): Boolean = startsWith("https://") || startsWith("http://")
