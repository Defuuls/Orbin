package com.orbin.data.diagnostics

import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.core.content.edit
import com.orbin.core.common.dispatchers.Dispatcher
import com.orbin.core.common.dispatchers.OrbinDispatcher
import com.orbin.data.cache.SqliteMediaResponseCache
import com.orbin.data.crypto.LocalDataCipher
import com.orbin.data.database.OrbinDatabase
import com.orbin.domain.repository.DiagnosticsRepository
import com.orbin.provider.api.ProviderDiagnostics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Records uncaught exceptions locally and detects a startup crash loop. Provider diagnostics are
 * kept in memory and contain only provider id, operation, duration and outcome, never board/thread
 * identifiers or URLs.
 */
@Singleton
class DiagnosticsRepositoryImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @Dispatcher(OrbinDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
        private val providerDiagnostics: Provider<ProviderDiagnostics>,
    ) : DiagnosticsRepository {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        private var launchStartedAt = SystemClock.elapsedRealtime()

        private val store =
            CrashLogStore(
                directory =
                    context.filesDir
                        .resolve(DIAGNOSTICS_DIR)
                        .absolutePath
                        .toPath(),
                encrypt = LocalDataCipher::encrypt,
                decrypt = LocalDataCipher::decrypt,
            )

        fun install() {
            launchStartedAt = SystemClock.elapsedRealtime()
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    if (SystemClock.elapsedRealtime() - launchStartedAt < STARTUP_WINDOW_MILLIS) {
                        val count = prefs.getInt(KEY_STARTUP_CRASHES, 0) + 1
                        prefs.edit(commit = true) { putInt(KEY_STARTUP_CRASHES, count) }
                    }
                    store.record(format(thread, throwable))
                }
                previous?.uncaughtException(thread, throwable)
            }
        }

        override fun isCrashLooping(): Boolean = prefs.getInt(KEY_STARTUP_CRASHES, 0) >= CRASH_LOOP_THRESHOLD

        override fun markLaunchSucceeded() {
            if (prefs.getInt(KEY_STARTUP_CRASHES, 0) != 0) {
                prefs.edit { putInt(KEY_STARTUP_CRASHES, 0) }
            }
        }

        override suspend fun hasReports(): Boolean =
            withContext(ioDispatcher) {
                store.readAll().isNotEmpty() || providerDiagnostics.get().snapshot().isNotEmpty()
            }

        override suspend fun exportReport(): String? =
            withContext(ioDispatcher) {
                val sections = mutableListOf<String>()
                val reports = store.readAll()
                if (reports.isNotEmpty()) {
                    sections += reports.joinToString("\n\n${"-".repeat(SEPARATOR_WIDTH)}\n\n")
                }
                val providerEvents = providerDiagnostics.get().snapshot()
                if (providerEvents.isNotEmpty()) {
                    sections +=
                        buildString {
                            appendLine("provider diagnostics (no board/thread/url data):")
                            providerEvents.forEach { event ->
                                appendLine(
                                    "${event.provider} ${event.operation} " +
                                        "${event.durationMillis}ms ${event.outcome}",
                                )
                            }
                        }.trimEnd()
                }
                sections
                    .takeIf { it.isNotEmpty() }
                    ?.joinToString("\n\n${"=".repeat(SEPARATOR_WIDTH)}\n\n")
            }

        override suspend fun clearReports() {
            withContext(ioDispatcher) {
                store.clear()
                providerDiagnostics.get().clear()
            }
        }

        override suspend fun resetLocalData() {
            withContext(ioDispatcher) {
                context.deleteDatabase(OrbinDatabase.NAME)
                val mediaCacheDb = context.getDatabasePath(SqliteMediaResponseCache.NAME)
                mediaCacheDb.delete()
                File(mediaCacheDb.path + "-wal").delete()
                File(mediaCacheDb.path + "-shm").delete()
                context.deleteDatabase(SqliteMediaResponseCache.NAME)
                File(context.filesDir, "datastore").deleteRecursively()
                File(context.filesDir, "managed-media").deleteRecursively()
                File(context.filesDir, "download-partials").deleteRecursively()
                com.orbin.data.crypto.SettingsInitializationMarker
                    .clear()
                File(context.cacheDir, "clipboard_images").deleteRecursively()
                File(context.cacheDir, "updates").deleteRecursively()
                store.clear()
                providerDiagnostics.get().clear()
                prefs.edit(commit = true) { putInt(KEY_STARTUP_CRASHES, 0) }
            }
        }

        private fun format(
            thread: Thread,
            throwable: Throwable,
        ): String {
            val stackTrace =
                redactDiagnostics(
                    StringWriter()
                        .also { writer ->
                            PrintWriter(writer).use(throwable::printStackTrace)
                        }.toString(),
                )

            return buildString {
                appendLine("time: ${SimpleDateFormat(TIME_FORMAT, Locale.US).format(Date())}")
                appendLine("app: ${appVersion()}")
                appendLine("android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("thread: ${thread.name}")
                appendLine()
                append(stackTrace)
            }
        }

        private fun appVersion(): String =
            runCatching {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                "${info.versionName} (${info.longVersionCode})"
            }.getOrDefault("unknown")

        internal companion object {
            const val PREFS_NAME = "orbin_diagnostics"
            const val KEY_STARTUP_CRASHES = "startup_crashes"
            const val DIAGNOSTICS_DIR = "diagnostics"
            const val TIME_FORMAT = "yyyy-MM-dd HH:mm:ss z"
            const val SEPARATOR_WIDTH = 40
            const val STARTUP_WINDOW_MILLIS = 10_000L
            const val CRASH_LOOP_THRESHOLD = 2
            private val URL_REGEX =
                Regex(
                    """(?:https?|wss?|ftps?|file|content|socks(?:4a?|5h?)?)://\S+""",
                    RegexOption.IGNORE_CASE,
                )
            private val PATH_REGEX =
                Regex(
                    """(?:/data/(?:user/\d+|data)|/storage/emulated/\d+|/sdcard|/Users/[^/\s]+|/home/[^/\s]+)\S*""",
                )
            private val BEARER_REGEX = Regex("""Bearer\s+[A-Za-z0-9\-._~+/]+=*""", RegexOption.IGNORE_CASE)
            private val AUTH_HEADER_REGEX =
                Regex(
                    """\b(Authorization|Cookie|Set-Cookie|X-Auth-Token|Api-Key)\s*[:=]\s*\S+""",
                    RegexOption.IGNORE_CASE,
                )

            fun redactDiagnostics(text: String): String =
                text
                    .replace(URL_REGEX, "[url]")
                    .replace(PATH_REGEX, "[path]")
                    .replace(BEARER_REGEX, "Bearer [redacted]")
                    .replace(AUTH_HEADER_REGEX) { "${it.groupValues[1]}: [redacted]" }
        }
    }
