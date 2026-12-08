package com.orbin.media.video

import okhttp3.Call
import okhttp3.OkHttpClient
import java.io.File
import java.util.ArrayDeque

internal sealed interface LocatedMedia {
    val couldntPlay: Boolean

    data class OnDisk(
        val file: File,
        override val couldntPlay: Boolean = false,
    ) : LocatedMedia

    data class Streaming(
        val id: String,
        override val couldntPlay: Boolean = false,
    ) : LocatedMedia
}

@Suppress("TooManyFunctions")
internal class LoopbackCache(
    private val root: File,
    private val origin: OkHttpClient,
    private val freeBytes: () -> Long,
    private val nowMs: () -> Long,
    private val onUpdate: (String, Float?, List<Pair<Float, Float>>) -> Unit,
) {
    private val lock = Gate()
    private val disk = DiskLayout(root)
    private val entries = linkedMapOf<String, StreamEntry>()
    private val byId = hashMapOf<String, StreamEntry>()
    private val waitingPrefetch = ArrayDeque<String>()
    private val pausedBackground = ArrayDeque<String>()
    private var ceilingBytes: Long = PlaybackBudgets.DEFAULT_CACHE_BYTES
    private val pump = OriginPump(origin, this)

    val byteCeiling: Long
        get() = synchronized(lock) { ceilingBytes }

    fun open() {
        root.mkdirs()
        disk.prepare()
        synchronized(lock) { restoreFinished() }
    }

    fun shutdown() {
        synchronized(lock) {
            entries.values.forEach { cancelCalls(it) }
            wake()
        }
        pump.shutdown()
    }

    fun resolve(url: String): LocatedMedia =
        synchronized(lock) {
            val entry = entryFor(url)
            entry.watched = true
            val ready = finishedCopy(entry)
            if (ready != null) return LocatedMedia.OnDisk(ready)
            if (entry.couldntPlay) return LocatedMedia.Streaming(entry.id, couldntPlay = true)
            if (!entry.running && !entry.finished) begin(entry, singleAttempt = false, background = false)
            publish(entry)
            kick()
            LocatedMedia.Streaming(entry.id, entry.couldntPlay)
        }

    fun retryFresh(url: String): LocatedMedia =
        synchronized(lock) {
            val entry = entryFor(url)
            cancelCalls(entry)
            discardBytes(entry)
            entry.finished = false
            entry.settled = false
            entry.failureStatus = null
            entry.exhaustedPartial = false
            entry.couldntPlay = false
            entry.total = null
            entry.watched = true
            begin(entry, singleAttempt = true, background = false)
            publish(entry)
            LocatedMedia.Streaming(entry.id)
        }

    fun watch(url: String) {
        synchronized(lock) {
            entryFor(url).watched = true
            kick()
        }
    }

    fun unwatch(url: String) {
        synchronized(lock) {
            entries[url]?.watched = false
            kick()
        }
    }

    fun prefetch(url: String) {
        synchronized(lock) {
            val entry = entryFor(url)
            if (entry.finished || entry.known) return
            while (waitingPrefetch.size >= PlaybackBudgets.WAITING_PREFETCHES) {
                val dropped = waitingPrefetch.removeFirst()
                entries[dropped]?.takeIf { !it.running && !it.finished }?.known = false
            }
            waitingPrefetch.addLast(url)
            entry.known = true
            kick()
        }
    }

    fun evict(url: String) {
        synchronized(lock) { forget(url, cancel = true) }
    }

    fun setCeiling(bytes: Long) {
        synchronized(lock) {
            val next = bytes.coerceAtLeast(0L)
            if (next == ceilingBytes) return
            ceilingBytes = next
            trimFinished()
        }
    }

    fun usageBytes(): Long =
        synchronized(lock) {
            entries.values.filter { it.finished }.sumOf { readyFile(it).length() }
        }

    fun finishedFile(url: String): File? =
        synchronized(lock) {
            val entry = entries[url] ?: return null
            if (!entry.finished || entry.running) return null
            readyFile(entry).takeIf { it.isFile }
        }

    fun awaitFile(url: String): File? {
        synchronized(lock) {
            val entry = entryFor(url)
            if (!entry.running && entry.settled.not() && entry.finished.not()) {
                return finishedCopy(entry)
            }
            entry.awaited = true
            kick()
        }
        try {
            synchronized(lock) {
                val entry = entryFor(url)
                while (!entry.settled && !entry.finished) park()
                return if (entry.finished) readyFile(entry).takeIf { it.isFile } else null
            }
        } finally {
            synchronized(lock) {
                entries[url]?.awaited = false
                kick()
            }
        }
    }

    fun clearFinished() {
        synchronized(lock) {
            entries.values.filter { it.finished && !it.running }.map { it.remoteUrl }.forEach {
                forget(
                    it,
                    cancel = false,
                )
            }
        }
    }

    fun purgeExceptOpen() {
        synchronized(lock) {
            val keep =
                entries.values
                    .filter { it.watched || it.awaited }
                    .map { it.id }
                    .toSet()
            entries.values
                .filter { !it.watched && !it.awaited }
                .map { it.remoteUrl }
                .forEach { forget(it, cancel = true) }
            disk.deleteStrayExcept(keep)
        }
    }

    fun find(id: String): StreamEntry? = synchronized(lock) { byId[id] }

    fun isCurrent(
        entry: StreamEntry,
        generation: Int,
    ): Boolean = synchronized(lock) { entry.generation == generation }

    fun prefixEnd(entry: StreamEntry): Long = synchronized(lock) { entry.coverage.prefixEnd() }

    fun attachCall(
        entry: StreamEntry,
        generation: Int,
        call: Call,
        guardGeneration: Boolean,
    ): Boolean =
        synchronized(lock) {
            if (guardGeneration && entry.generation != generation) return false
            entry.calls.add(call)
            true
        }

    fun rewind(
        entry: StreamEntry,
        generation: Int,
    ) {
        synchronized(lock) {
            if (entry.generation != generation) return
            entry.coverage.clear()
            entry.total = null
            disk.truncate(disk.partial(entry.id))
            publish(entry)
            wake()
        }
    }

    fun noteDescription(
        entry: StreamEntry,
        generation: Int,
        total: Long?,
        mediaType: String?,
    ) {
        synchronized(lock) {
            if (entry.generation != generation && entry.gaps.isEmpty()) return
            if (total != null && total >= 0L) entry.total = total
            if (!mediaType.isNullOrBlank()) entry.contentType = mediaType
            publish(entry)
            wake()
        }
    }

    fun exceedsCeiling(entry: StreamEntry): Boolean =
        synchronized(lock) {
            val total = entry.total ?: return false
            total > ceilingBytes
        }

    fun applyChunk(
        entry: StreamEntry,
        generation: Int,
        position: Long,
        data: ByteArray,
        length: Int,
        guardGeneration: Boolean,
    ): StoreWrite {
        val decision = synchronized(lock) { chunkDecision(entry, generation, position, length, guardGeneration) }
        if (decision != StoreWrite.OK) return decision
        synchronized(lock) {
            if (guardGeneration && entry.generation != generation) return StoreWrite.STOPPED
            disk.write(disk.partial(entry.id), position, data, length)
            if (length > 0) entry.coverage.add(position, position + length - 1L)
            publish(entry)
            wake()
        }
        return StoreWrite.OK
    }

    private fun chunkDecision(
        entry: StreamEntry,
        generation: Int,
        position: Long,
        length: Int,
        guardGeneration: Boolean,
    ): StoreWrite =
        when {
            guardGeneration && entry.generation != generation -> StoreWrite.STOPPED
            position >= ceilingBytes || (entry.total != null && entry.total!! > ceilingBytes) -> StoreWrite.TOO_BIG
            freeBytes() < length -> StoreWrite.DISK_FULL
            else -> StoreWrite.OK
        }

    fun markFinished(
        entry: StreamEntry,
        generation: Int,
    ) {
        synchronized(lock) {
            if (entry.generation != generation) return
            val total = entry.total
            if (total != null && entry.coverage.prefixEnd() < total) return
            val partial = disk.partial(entry.id)
            val ready = readyFile(entry)
            if (partial.isFile) movePartial(partial, ready)
            entry.digest = ready.takeIf { it.isFile }?.let(disk::digest)
            entry.finished = ready.isFile
            entry.settled = true
            entry.running = false
            entry.failureStatus = null
            entry.exhaustedPartial = false
            entry.lastUsedMs = nowMs()
            if (entry.total == null && ready.isFile) entry.total = ready.length()
            if (ready.isFile) disk.save(entry, ready)
            publish(entry)
            wake()
            kick()
        }
    }

    fun markFailed(
        entry: StreamEntry,
        generation: Int,
        status: Int,
    ) {
        synchronized(lock) {
            if (entry.generation != generation || entry.finished) return
            entry.failureStatus = status
            entry.settled = true
            entry.running = false
            if (entry.refetchUsed) entry.couldntPlay = true
            publish(entry)
            wake()
            kick()
        }
    }

    fun markPartial(
        entry: StreamEntry,
        generation: Int,
    ) {
        synchronized(lock) {
            if (entry.generation != generation) return
            entry.exhaustedPartial = entry.coverage.prefixEnd() > 0L
            entry.failureStatus = if (entry.exhaustedPartial) null else LoopbackCodes.BAD_GATEWAY
            entry.settled = true
            entry.running = false
            publish(entry)
            wake()
            kick()
        }
    }

    fun dropPartial(
        entry: StreamEntry,
        generation: Int,
    ) {
        synchronized(lock) {
            if (entry.generation != generation) return
            discardBytes(entry)
            publish(entry)
            wake()
        }
    }

    fun gapFinished(
        entry: StreamEntry,
        start: Long,
        completed: Boolean,
    ) {
        synchronized(lock) {
            entry.gaps.remove(start)
            if (completed && entry.total != null && entry.coverage.prefixEnd() >= entry.total!!) {
                val partial = disk.partial(entry.id)
                val ready = readyFile(entry)
                if (partial.isFile) movePartial(partial, ready)
                entry.finished = ready.isFile
                entry.settled = true
                entry.running = false
                entry.digest = ready.takeIf { it.isFile }?.let(disk::digest)
                if (ready.isFile) disk.save(entry, ready)
            }
            publish(entry)
            wake()
        }
    }

    fun awaitByte(
        entry: StreamEntry,
        index: Long,
    ): Long? =
        synchronized(lock) {
            while (!entry.coverage.contains(index) && !entry.settled) park()
            if (!entry.coverage.contains(index)) return null
            var end = index
            while (entry.coverage.contains(end + 1L)) end++
            end
        }

    fun awaitRange(
        entry: StreamEntry,
        start: Long,
        endInclusive: Long,
    ): Boolean =
        synchronized(lock) {
            while (!covers(entry, start, endInclusive) && !entry.settled) park()
            covers(entry, start, endInclusive)
        }

    fun readBytes(
        entry: StreamEntry,
        offset: Long,
        length: Int,
    ): ByteArray =
        synchronized(lock) {
            val file = if (entry.finished) readyFile(entry) else disk.partial(entry.id)
            disk.read(file, offset, length)
        }

    fun scheduleGap(
        entry: StreamEntry,
        start: Long,
        endInclusive: Long,
    ) {
        val launch =
            synchronized(lock) {
                if (start >= ceilingBytes || entry.coverage.contains(start) || !entry.gaps.add(start)) return
                true
            }
        if (launch) pump.fetchGap(entry, start, endInclusive)
    }

    fun waitForLength(entry: StreamEntry): Long? =
        synchronized(lock) {
            while (entry.total == null && !entry.settled) park()
            entry.total
        }

    fun finishedLength(entry: StreamEntry): Long? =
        synchronized(lock) {
            if (!entry.finished) null else entry.total ?: readyFile(entry).takeIf { it.isFile }?.length()
        }

    fun mediaType(entry: StreamEntry): String = synchronized(lock) { entry.contentType }

    fun knownLength(entry: StreamEntry): Long? = synchronized(lock) { entry.total }

    fun failureStatus(entry: StreamEntry): Int? = synchronized(lock) { entry.failureStatus }

    fun isSettled(entry: StreamEntry): Boolean = synchronized(lock) { entry.settled }

    fun hasPrefix(entry: StreamEntry): Boolean =
        synchronized(lock) { entry.coverage.prefixEnd() > 0L || entry.finished }

    @Suppress("ReturnCount")
    private fun finishedCopy(entry: StreamEntry): File? {
        if (!entry.finished || entry.running) return null
        val file = readyFile(entry)
        if (!file.isFile) return null
        val actual = runCatching { disk.digest(file) }.getOrNull()
        if (actual != null && actual == entry.digest) {
            entry.lastUsedMs = nowMs()
            disk.save(entry, file)
            publish(entry)
            return file
        }
        disk.delete(file)
        disk.delete(disk.metaPath(entry.id))
        entry.finished = false
        entry.digest = null
        entry.coverage.clear()
        if (entry.refetchUsed) {
            entry.couldntPlay = true
            entry.settled = true
            entry.failureStatus = LoopbackCodes.BAD_GATEWAY
            publish(entry)
            return null
        }
        entry.refetchUsed = true
        entry.settled = false
        return null
    }

    private fun begin(
        entry: StreamEntry,
        singleAttempt: Boolean,
        background: Boolean,
    ) {
        entry.generation += 1
        entry.running = true
        entry.background = background
        entry.settled = false
        entry.failureStatus = null
        entry.exhaustedPartial = false
        entry.known = true
        val generation = entry.generation
        pump.start(entry, generation, singleAttempt)
    }

    @Suppress("CyclomaticComplexMethod")
    private fun kick() {
        entries.values
            .filter { it.foreground() && !it.finished && !it.running && !it.settled && !it.couldntPlay }
            .forEach { begin(it, singleAttempt = false, background = false) }
        val foregroundBusy =
            entries.values.any { it.foreground() && !it.finished && it.failureStatus == null && !it.settled }
        if (foregroundBusy) {
            entries.values.filter { it.background && it.running }.forEach { pauseBackground(it) }
            return
        }
        var slots = PlaybackBudgets.BACKGROUND_DOWNLOADS - entries.values.count { it.background && it.running }
        while (slots > 0 && pausedBackground.isNotEmpty()) {
            val url = pausedBackground.removeFirst()
            val entry = entries[url] ?: continue
            if (!entry.finished && !entry.running) begin(entry, singleAttempt = false, background = true)
            slots--
        }
        while (slots > 0 && waitingPrefetch.isNotEmpty()) {
            val url = waitingPrefetch.removeFirst()
            val entry = entries[url] ?: continue
            if (!entry.finished && !entry.running) begin(entry, singleAttempt = false, background = true)
            slots--
        }
    }

    private fun pauseBackground(entry: StreamEntry) {
        cancelCalls(entry)
        entry.background = true
        entry.known = true
        if (!pausedBackground.contains(entry.remoteUrl)) pausedBackground.addLast(entry.remoteUrl)
    }

    private fun cancelCalls(entry: StreamEntry) {
        entry.generation += 1
        entry.calls.toList().forEach { call -> runCatching { call.cancel() } }
        entry.calls.clear()
        entry.running = false
        wake()
    }

    private fun forget(
        url: String,
        cancel: Boolean,
    ) {
        val entry = entries.remove(url) ?: return
        byId.remove(entry.id)
        if (cancel) cancelCalls(entry)
        discardBytes(entry)
        disk.delete(readyFile(entry))
        disk.delete(disk.metaPath(entry.id))
        waitingPrefetch.remove(url)
        pausedBackground.remove(url)
        onUpdate(url, null, emptyList())
        wake()
    }

    private fun discardBytes(entry: StreamEntry) {
        entry.coverage.clear()
        disk.delete(disk.partial(entry.id))
    }

    private fun trimFinished() {
        val victims =
            entries.values
                .filter { it.finished && !it.watched && !it.awaited && !it.running }
                .sortedBy { it.lastUsedMs }
        var used = victims.sumOf { readyFile(it).length() } + keptUsage(victims)
        for (victim in victims) {
            if (used <= ceilingBytes) break
            used -= readyFile(victim).length()
            forget(victim.remoteUrl, cancel = false)
        }
    }

    private fun keptUsage(victims: List<StreamEntry>): Long {
        val dropping = victims.map { it.remoteUrl }.toSet()
        return entries.values.filter { it.finished && it.remoteUrl !in dropping }.sumOf { readyFile(it).length() }
    }

    private fun restoreFinished() {
        disk.loadAll().forEach { meta ->
            val extension = storedExtension(meta.url)
            val ready = disk.ready(streamId(meta.url), extension)
            if (!ready.isFile || ready.length() != meta.length) {
                disk.delete(ready)
                disk.delete(disk.metaPath(streamId(meta.url)))
                return@forEach
            }
            val entry = entryFor(meta.url)
            entry.finished = true
            entry.settled = true
            entry.known = true
            entry.total = meta.length
            entry.digest = meta.digest
            entry.contentType = meta.mediaType
            entry.lastUsedMs = meta.lastUsedMs
            if (meta.length > 0L) entry.coverage.add(0L, meta.length - 1L)
        }
    }

    private fun entryFor(url: String): StreamEntry =
        entries.getOrPut(url) {
            StreamEntry(url, streamId(url), storedExtension(url)).also { byId[it.id] = it }
        }

    private fun readyFile(entry: StreamEntry): File = disk.ready(entry.id, entry.extension)

    private fun publish(entry: StreamEntry) {
        val total = entry.total
        val fraction =
            when {
                entry.finished -> FINISHED_FRACTION
                total == null || total <= 0L -> null
                else -> (entry.coverage.prefixEnd().toFloat() / total.toFloat()).coerceIn(0f, FINISHED_FRACTION)
            }
        val loaded =
            when {
                entry.finished -> listOf(0f to FINISHED_FRACTION)
                total == null || total <= 0L -> emptyList()
                else -> entry.coverage.fractions(total)
            }
        onUpdate(entry.remoteUrl, fraction, loaded)
    }

    private fun movePartial(
        partial: File,
        ready: File,
    ) {
        ready.parentFile?.mkdirs()
        if (ready.exists()) ready.delete()
        if (!partial.renameTo(ready)) {
            partial.copyTo(ready, overwrite = true)
            partial.delete()
        }
    }

    private fun park() {
        @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
        (lock as java.lang.Object).wait(WAIT_SLICE_MS)
    }

    private fun wake() {
        @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
        (lock as java.lang.Object).notifyAll()
    }

    private class Gate

    private fun covers(
        entry: StreamEntry,
        start: Long,
        endInclusive: Long,
    ): Boolean {
        var index = start
        while (index <= endInclusive) {
            if (!entry.coverage.contains(index)) return false
            index++
        }
        return true
    }

    companion object {
        private const val WAIT_SLICE_MS = 50L
        private const val FINISHED_FRACTION = 1f
    }
}
