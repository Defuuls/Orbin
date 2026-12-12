package com.orbin.playback.android.cache

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** What the player should open for a source (spec, Local serving, Address). */
sealed interface Resolution {
    /** Not `http` or `https`: opened as given, without the cache. */
    data class AsGiven(
        val source: String,
    ) : Resolution

    /** A finished file is on disk and no download of it is active. The origin is not contacted. */
    data class Finished(
        val file: File,
    ) : Resolution

    /** Stream it through the loopback server under [key]; the download starts or joins one running. */
    data class Stream(
        val key: String,
    ) : Resolution
}

/** What the loopback server serves for a key. */
sealed interface CacheSource {
    data class Finished(
        val file: File,
        val length: Long,
        val contentType: String?,
    ) : CacheSource

    /** Still downloading. Close the reader when the response ends. */
    class Streaming(
        val reader: DownloadReader,
    ) : CacheSource
}

/**
 * The process-wide video disk cache and its downloads (spec, Local serving: Cache control,
 * Scheduling, After the process dies). The loopback server in front of it comes in PR3b.
 *
 * One owner: every change to the index, the on-screen marks and the set of downloads happens on
 * one coroutine, in the order the calls were made. [resolve], [watch], [unwatch] and
 * [cancelServerRetries] never wait and are safe on the main thread; they read an immutable snapshot
 * of the finished files and hand the change to the owner. Every disk operation runs on [io].
 */
@Suppress("TooManyFunctions") // One function per row of the spec's cache-control table.
class VideoCache(
    private val folder: File,
    private val origin: Origin,
    io: CoroutineDispatcher,
    initialCeilingBytes: Long = DEFAULT_CEILING_BYTES,
    private val storage: CacheStorage = CacheStorage.Files,
    private val wallClockMs: () -> Long = System::currentTimeMillis,
    private val monotonicMs: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
) {
    private data class Entry(
        val file: File,
        val length: Long,
        val contentType: String?,
        val lastUsed: Long,
    )

    private sealed interface Command {
        data class Watch(
            val url: String,
        ) : Command

        data class Unwatch(
            val url: String,
        ) : Command

        data class CancelRetries(
            val url: String,
        ) : Command

        data class Prefetch(
            val url: String,
            val done: CompletableDeferred<Unit>,
        ) : Command

        data class Await(
            val url: String,
            val reply: CompletableDeferred<File?>,
        ) : Command

        data class AwaitEnded(
            val url: String,
            val reply: CompletableDeferred<File?>,
            val state: DownloadState,
        ) : Command

        data class Done(
            val download: Download,
        ) : Command

        data class SetCeiling(
            val bytes: Long,
            val done: CompletableDeferred<Unit>,
        ) : Command

        data class Query<T>(
            val reply: CompletableDeferred<T>,
            val run: () -> T,
        ) : Command
    }

    private val scope = CoroutineScope(SupervisorJob() + io)
    private val commands = Channel<Command>(Channel.UNLIMITED)

    /** Finished files by key, published by the owner for [resolve]. */
    private val snapshot = AtomicReference<Map<String, Entry>>(emptyMap())

    // Owned by the command loop.
    private val index = HashMap<String, Entry>()
    private val watched = HashMap<String, Int>()
    private val awaited = HashMap<String, Int>()
    private val downloads = LinkedHashMap<String, Download>()

    // Readable from any thread.
    private val progress = ConcurrentHashMap<String, MutableStateFlow<Float?>>()
    private val loaded = ConcurrentHashMap<String, MutableStateFlow<List<Pair<Float, Float>>>>()

    private val shutDown = AtomicBoolean(false)

    @Volatile private var ceiling: Long = initialCeilingBytes.coerceAtLeast(0)

    init {
        scope.launch {
            loadIndex()
            for (command in commands) handle(command)
        }
    }

    // Calls that never wait.

    /**
     * What the player should open for [source]. An `http` or `https` source is marked on screen and
     * its download starts or joins one already running, unless a finished file is used.
     */
    fun resolve(source: String): Resolution {
        if (!isRemote(source)) return Resolution.AsGiven(source)
        val key = CacheNames.key(source)
        commands.trySend(Command.Watch(source))
        val entry = snapshot.get()[key]
        return if (entry != null) Resolution.Finished(entry.file) else Resolution.Stream(key)
    }

    /** Mark [url] on screen: its download outranks background work. Counted: each watch needs an unwatch. */
    fun watch(url: String) {
        if (isRemote(url)) commands.trySend(Command.Watch(url))
    }

    /** Clear one on-screen mark. This does not start a download. */
    fun unwatch(url: String) {
        if (isRemote(url)) commands.trySend(Command.Unwatch(url))
    }

    /** Retry: cancel the download in flight (and its retries), so the next resolve is one fresh request. */
    fun cancelServerRetries(url: String) {
        if (isRemote(url)) commands.trySend(Command.CancelRetries(url))
    }

    /** The byte limit right now. */
    val ceilingBytes: Long get() = ceiling

    /** Unknown (null) until the length is known, then the fraction written from the start, then 1. */
    fun progressOf(url: String): StateFlow<Float?> = progressFlow(url).asStateFlow()

    /** The readable ranges as fractions of the object: the prefix, any range fetched out of order, or all of it. */
    fun loadedOf(url: String): StateFlow<List<Pair<Float, Float>>> = loadedFlow(url).asStateFlow()

    // Calls that wait for the owner.

    /** Queue a background download, unless a finished file exists or a download is already known. */
    suspend fun prefetch(url: String) {
        if (!isRemote(url)) return
        val done = CompletableDeferred<Unit>()
        commands.send(Command.Prefetch(url, done))
        done.await()
    }

    /** A negative value is stored as zero. Lowering it deletes least recently used finished files. */
    suspend fun setCeilingBytes(bytes: Long) {
        val done = CompletableDeferred<Unit>()
        commands.send(Command.SetCeiling(bytes, done))
        done.await()
    }

    /** Bytes of finished files only. */
    suspend fun usageBytes(): Long = query { index.values.sumOf { it.length } }

    /** The finished file, or null if it is absent or a download of it is active. */
    suspend fun cachedFile(url: String): File? =
        query {
            if (url in downloads) null else index[CacheNames.key(url)]?.file?.takeIf { it.exists() }
        }

    /**
     * Wait for [url]'s active download, treating it as on screen meanwhile, and return its finished
     * file, or null if it failed. With no active download, the finished file as [cachedFile] gives it.
     */
    suspend fun awaitDownload(url: String): File? {
        val reply = CompletableDeferred<File?>()
        commands.send(Command.Await(url, reply))
        return reply.await()
    }

    /** Delete finished files and forget them. Active downloads and their incomplete files remain. */
    suspend fun clearFinished() = query { clearFinishedNow() }

    /** Cancel and delete everything except what is on screen or awaited, stray files included. */
    suspend fun purgeNotOnScreen() = query { purgeNow() }

    /** Cancel [url]'s download, delete its finished and incomplete files, and clear its progress. */
    suspend fun drop(url: String) = query { dropNow(url) }

    /** What the loopback server should serve for [key], or null when it is not known. */
    suspend fun open(key: String): CacheSource? = query { openNow(key) }

    /** Cancel every download and stop. For process end and tests. */
    suspend fun shutdown() {
        if (!shutDown.compareAndSet(false, true)) return
        query {
            downloads.values.toList().forEach(Download::cancel)
            downloads.clear()
        }
        commands.close()
        scope.cancel()
    }

    /** The scheduler's counts right now, for invariant tests. */
    internal data class SchedulerCounts(
        val foregroundBusy: Boolean,
        val backgroundRunning: Int,
        val backgroundWaiting: Int,
        val keptKeys: Set<String>,
    )

    internal suspend fun schedulerCounts(): SchedulerCounts =
        query {
            val foreground = watched.keys + awaited.keys
            val (front, back) = downloads.values.partition { it.url in foreground }
            SchedulerCounts(
                foregroundBusy = front.any { !it.state.value.isDone },
                backgroundRunning = back.count { it.permit.value && !it.state.value.isDone },
                backgroundWaiting = back.count { !it.started },
                keptKeys = keptKeys(),
            )
        }

    private suspend fun <T> query(run: () -> T): T {
        val reply = CompletableDeferred<T>()
        commands.send(Command.Query(reply, run))
        return reply.await()
    }

    // The owner.

    private fun handle(command: Command) {
        when (command) {
            is Command.Watch -> {
                watched.merge(command.url, 1, Int::plus)
                ensure(command.url, foreground = true)
            }
            is Command.Unwatch -> {
                watched.computeIfPresent(command.url) { _, n -> (n - 1).takeIf { it > 0 } }
                trimToCeiling()
            }
            is Command.CancelRetries -> downloads.remove(command.url)?.cancel()
            is Command.Prefetch -> {
                if (index[CacheNames.key(command.url)] == null && command.url !in downloads) {
                    downloads[command.url] = newDownload(command.url)
                }
                command.done.complete(Unit)
            }
            is Command.Await -> await(command)
            is Command.AwaitEnded -> {
                awaited.computeIfPresent(command.url) { _, n -> (n - 1).takeIf { it > 0 } }
                command.reply.complete(command.state.finished)
                trimToCeiling()
            }
            is Command.Done -> done(command.download)
            is Command.SetCeiling -> {
                val bytes = command.bytes.coerceAtLeast(0)
                if (bytes != ceiling) {
                    ceiling = bytes
                    trimToCeiling()
                }
                command.done.complete(Unit)
            }
            is Command.Query<*> -> command.answer()
        }
        schedule()
    }

    private fun <T> Command.Query<T>.answer() {
        reply.complete(run())
    }

    /** Make sure [url] has a finished file or a download; touch the file when it is used. */
    private fun ensure(
        url: String,
        foreground: Boolean,
    ) {
        val key = CacheNames.key(url)
        val entry = index[key]
        when {
            entry != null && entry.file.exists() -> touch(key, entry)
            entry != null -> forget(key)
            else -> Unit
        }
        if (index[key] == null && url !in downloads && foreground) downloads[url] = newDownload(url)
    }

    private fun touch(
        key: String,
        entry: Entry,
    ) {
        val now = wallClockMs()
        index[key] = entry.copy(lastUsed = now)
        entry.file.setLastModified(now)
        publish()
    }

    private fun await(command: Command.Await) {
        val download = downloads[command.url]
        if (download == null) {
            command.reply.complete(index[CacheNames.key(command.url)]?.file?.takeIf { it.exists() })
            return
        }
        awaited.merge(command.url, 1, Int::plus)
        scope.launch {
            val state = download.awaitDone()
            commands.send(Command.AwaitEnded(command.url, command.reply, state))
        }
    }

    private fun done(download: Download) {
        if (downloads[download.url] === download) downloads.remove(download.url)
        val state = download.state.value
        val finished = state.finished
        if (finished != null) {
            val now = wallClockMs()
            // The file's time is its last use, so the order survives a restart.
            finished.setLastModified(now)
            index[download.key] = Entry(finished, state.totalLength ?: finished.length(), state.contentType, now)
            publish()
            trimToCeiling()
        }
        // A replaced download (Retry, drop) must not overwrite its successor's progress.
        if (download.url !in downloads) publishProgress(download.url, state)
    }

    private fun newDownload(url: String): Download {
        val download =
            Download(
                url = url,
                key = CacheNames.key(url),
                finishedFile = CacheNames.finished(folder, url),
                origin = origin,
                storage = storage,
                scope = scope,
                ceilingBytes = { ceiling },
                wallClockMs = wallClockMs,
                onDone = { commands.trySend(Command.Done(it)) },
            )
        followProgress(download)
        return download
    }

    /**
     * Who may move bytes. On-screen and awaited downloads run at once. While any of them is
     * unfinished, background downloads pause; otherwise at most [MAX_BACKGROUND_RUNNING] run. At
     * most [MAX_BACKGROUND_WAITING] wait to start; beyond that the oldest waiting ones are dropped.
     */
    private fun schedule() {
        val foreground = watched.keys + awaited.keys
        val (front, back) = downloads.values.partition { it.url in foreground }
        front.forEach {
            it.permit.value = true
            it.start()
        }
        val foregroundBusy = front.any { !it.state.value.isDone }
        val ordered = back.sortedByDescending { it.started } // already started first, then in arrival order
        ordered.forEachIndexed { i, download ->
            val runs = !foregroundBusy && i < MAX_BACKGROUND_RUNNING
            download.permit.value = runs
            if (runs) download.start()
        }
        val waiting = ordered.filter { !it.started }
        waiting.dropLast(MAX_BACKGROUND_WAITING).forEach {
            downloads.remove(it.url)
            it.cancel()
        }
    }

    // Ceiling and deletion.

    private fun keptKeys(): Set<String> = (watched.keys + awaited.keys + downloads.keys).map(CacheNames::key).toSet()

    private fun trimToCeiling() {
        var usage = index.values.sumOf { it.length }
        if (usage <= ceiling) return
        val kept = keptKeys()
        for ((key, entry) in index.entries.sortedBy { it.value.lastUsed }.map { it.key to it.value }) {
            if (usage <= ceiling) break
            if (key in kept) continue
            deleteFinished(entry.file)
            index.remove(key)
            usage -= entry.length
            resetProgressForKey(key)
        }
        publish()
    }

    private fun clearFinishedNow() {
        index.values.forEach { deleteFinished(it.file) }
        val cleared = index.keys.toSet()
        index.clear()
        publish()
        cleared.forEach(::resetProgressForKey)
    }

    private fun purgeNow() {
        val keepUrls = watched.keys + awaited.keys
        downloads.values.filter { it.url !in keepUrls }.forEach {
            downloads.remove(it.url)
            it.cancel()
        }
        val keepKeys = keepUrls.map(CacheNames::key).toSet()
        folder.listFiles().orEmpty().forEach { file ->
            if (file.name.substringBefore('.') !in keepKeys) file.deleteRecursively()
        }
        index.keys.retainAll(keepKeys)
        publish()
        progress.keys.filter { it !in keepUrls }.forEach { resetProgress(it) }
    }

    private fun dropNow(url: String) {
        downloads.remove(url)?.cancel()
        val file = CacheNames.finished(folder, url)
        deleteFinished(file)
        CacheNames.part(file).delete()
        index.remove(CacheNames.key(url))
        publish()
        resetProgress(url)
    }

    private fun openNow(key: String): CacheSource? {
        downloads.values.firstOrNull { it.key == key }?.let { return CacheSource.Streaming(it.openReader()) }
        val entry = index[key] ?: return null
        if (!entry.file.exists()) {
            forget(key)
            return null
        }
        return CacheSource.Finished(entry.file, entry.length, entry.contentType)
    }

    private fun forget(key: String) {
        index[key]?.let { deleteFinished(it.file) }
        index.remove(key)
        publish()
    }

    private fun deleteFinished(file: File) {
        file.delete()
        CacheNames.meta(file).delete()
    }

    private fun publish() = snapshot.set(HashMap(index))

    // Startup.

    /**
     * Rebuild the index from the folder. Incomplete downloads left by a killed process are deleted,
     * and a finished file whose length does not match its meta is discarded.
     */
    private fun loadIndex() {
        folder.mkdirs()
        val files = folder.listFiles().orEmpty()
        files.filter { it.name.endsWith(CacheNames.PART_SUFFIX) || it.name.endsWith(TEMP_SUFFIX) }.forEach(File::delete)
        for (file in files) {
            val key = CacheNames.keyOfFinished(file.name) ?: continue
            if (!file.isFile) continue
            val meta = CacheMeta.readBeside(file)
            if (meta == null || meta.length != file.length()) {
                deleteFinished(file)
                continue
            }
            index[key] = Entry(file, meta.length, meta.contentType, file.lastModified())
        }
        // A meta whose finished file is gone is left from an interrupted finish or delete.
        folder.listFiles().orEmpty().filter { it.name.endsWith(CacheNames.META_SUFFIX) }.forEach { meta ->
            if (!File(meta.path.removeSuffix(CacheNames.META_SUFFIX)).exists()) meta.delete()
        }
        publish()
        trimToCeiling()
    }

    // Progress.

    private fun progressFlow(url: String) =
        progress.getOrPut(url) { MutableStateFlow(if (snapshot.get().containsKey(CacheNames.key(url))) 1f else null) }

    private fun loadedFlow(url: String) =
        loaded.getOrPut(url) {
            MutableStateFlow(if (snapshot.get().containsKey(CacheNames.key(url))) WHOLE else emptyList())
        }

    /** Publish at most every [PROGRESS_INTERVAL_MS] or 1%, and always at the end (performance review). */
    private fun followProgress(download: Download) {
        scope.launch {
            var lastAt = Long.MIN_VALUE
            var lastFraction = -1f
            download.state.first { state ->
                val fraction = fractionOf(state)
                val now = monotonicMs()
                val due =
                    state.isDone ||
                        lastAt == Long.MIN_VALUE ||
                        now - lastAt >= PROGRESS_INTERVAL_MS ||
                        (fraction != null && fraction - lastFraction >= PROGRESS_STEP)
                if (due && !state.isDone) {
                    publishProgress(download.url, state)
                    lastAt = now
                    lastFraction = fraction ?: -1f
                }
                state.isDone
            }
        }
    }

    private fun publishProgress(
        url: String,
        state: DownloadState,
    ) {
        progressFlow(url).value = if (state.failure != null) null else fractionOf(state)
        loadedFlow(url).value =
            when {
                state.finished != null -> WHOLE
                state.failure != null -> emptyList()
                else -> {
                    val total = state.totalLength?.takeIf { it > 0 }
                    if (total ==
                        null
                    ) {
                        emptyList()
                    } else {
                        state.ranges.ranges.map {
                            it.first.toFloat() / total to
                                (it.last + 1).toFloat() / total
                        }
                    }
                }
            }
    }

    private fun fractionOf(state: DownloadState): Float? =
        when {
            state.finished != null -> 1f
            else -> state.totalLength?.takeIf { it > 0 }?.let { state.ranges.prefixEnd.toFloat() / it }
        }

    private fun resetProgress(url: String) {
        if (url in downloads) return
        progress[url]?.value = null
        loaded[url]?.value = emptyList()
    }

    private fun resetProgressForKey(key: String) {
        progress.keys.filter { CacheNames.key(it) == key }.forEach(::resetProgress)
    }

    companion object {
        /** Spec, Budgets: 300 MB, as 300 × 1024 × 1024 bytes. */
        const val DEFAULT_CEILING_BYTES = 300L * 1024 * 1024

        /** The ceilings Settings offers, in MB of 1024 × 1024 bytes. */
        val CEILING_CHOICES_MB = listOf(100, 300, 500, 1024)

        const val MAX_BACKGROUND_RUNNING = 2
        const val MAX_BACKGROUND_WAITING = 6

        const val PROGRESS_INTERVAL_MS = 100L
        const val PROGRESS_STEP = 0.01f

        private const val TEMP_SUFFIX = ".tmp"
        private const val NANOS_PER_MILLI = 1_000_000L
        private val WHOLE = listOf(0f to 1f)

        fun isRemote(source: String): Boolean =
            source.startsWith("http://", ignoreCase = true) || source.startsWith("https://", ignoreCase = true)
    }
}
