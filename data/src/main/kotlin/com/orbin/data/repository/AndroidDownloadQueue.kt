package com.orbin.data.repository

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import com.orbin.core.model.DownloadStatus
import com.orbin.data.database.dao.DownloadDao
import com.orbin.data.worker.DownloadWorker
import com.orbin.domain.repository.ManagedMediaFiles
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidDownloadQueue
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dao: DownloadDao,
        private val managedMediaFiles: ManagedMediaFiles? = null,
    ) : DownloadPlatformQueue {
        override suspend fun privateFileExists(id: Long): Boolean = managedMediaFiles?.contains("download-$id") == true

        private val workManager: WorkManager
            get() = WorkManager.getInstance(context)

        private val migrationMutex = Mutex()

        override suspend fun enqueue(id: Long) =
            withContext(Dispatchers.IO) {
                prepare()
                migrationMutex.withLock { schedule(id) }
            }

        private fun schedule(id: Long) {
            workManager.enqueueUniqueWork("download-$id", ExistingWorkPolicy.KEEP, downloadWorkRequest(id)).result.get()
        }

        /** Retire pre-upgrade WorkSpecs rather than retaining plaintext input as a fallback. */
        suspend fun prepare() =
            withContext(Dispatchers.IO) {
                migrationMutex.withLock {
                    val migration = context.getSharedPreferences("download-security", Context.MODE_PRIVATE)
                    if (!migration.getBoolean("opaque-inputs", false)) {
                        val oldWork = workManager.getWorkInfosByTag(DownloadWorker::class.java.name).get()
                        oldWork.filterNot { it.state.isFinished }.forEach {
                            workManager.cancelWorkById(it.id).result.get()
                        }
                        workManager.pruneWork().result.get()
                        // Active encrypted records are the authority for re-creating interrupted work.
                        dao
                            .all()
                            .filter { it.status in setOf(DownloadStatus.QUEUED.name, DownloadStatus.RUNNING.name) }
                            .forEach { schedule(it.id) }
                        check(
                            migration
                                .edit()
                                .putBoolean("opaque-inputs", true)
                                .putBoolean("retry-constraints", true)
                                .commit(),
                        ) { "Could not record download migration" }
                    }
                    // Re-enqueue unfinished work so it picks up network constraints and backoff.
                    if (!migration.getBoolean("retry-constraints", false)) {
                        val unfinished = workManager.getWorkInfosByTag(DownloadWorker::class.java.name).get()
                        unfinished.filterNot { it.state.isFinished }.forEach {
                            workManager.cancelWorkById(it.id).result.get()
                        }
                        workManager.pruneWork().result.get()
                        dao
                            .all()
                            .filter { it.status in setOf(DownloadStatus.QUEUED.name, DownloadStatus.RUNNING.name) }
                            .forEach { schedule(it.id) }
                        check(
                            migration.edit().putBoolean("retry-constraints", true).commit(),
                        ) { "Could not record download retry migration" }
                    }
                }
            }

        override suspend fun cancelAll() =
            withContext(Dispatchers.IO) {
                prepare()
                migrationMutex.withLock {
                    workManager.cancelAllWorkByTag(DownloadWorker::class.java.name).result.get()
                    workManager.pruneWork().result.get()
                    Unit
                }
            }

        override fun downloadedFileExists(
            fileName: String,
            relativeDir: String,
        ): Boolean {
            val path = "${Environment.DIRECTORY_DOWNLOADS}/Orbin/$relativeDir".trimEnd('/')
            return runCatching {
                context.contentResolver
                    .query(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        arrayOf(MediaStore.Downloads._ID),
                        "${MediaStore.Downloads.DISPLAY_NAME} = ? AND (" +
                            "${MediaStore.Downloads.RELATIVE_PATH} = ? OR " +
                            "${MediaStore.Downloads.RELATIVE_PATH} = ?)",
                        arrayOf(fileName, path, "$path/"),
                        null,
                    )?.use { it.moveToFirst() } ?: false
            }.getOrDefault(true)
        }

        override fun writeTextFile(
            fileName: String,
            content: String,
        ): Boolean {
            val safeName = sanitizeFileName(fileName)
            val values =
                ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, MIME_TEXT_PLAIN)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Orbin")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
            val resolver = context.contentResolver
            var target: android.net.Uri? = null
            return runCatching {
                val inserted =
                    resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: error("Unable to create MediaStore download entry")
                target = inserted
                resolver.openOutputStream(inserted)?.use { output ->
                    output.write(content.toByteArray())
                } ?: error("Unable to open default downloads folder")
                ContentValues()
                    .apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                    .also { resolver.update(inserted, it, null, null) }
            }.onFailure {
                target?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
            }.isSuccess
        }

        override fun saveFile(
            path: String,
            fileName: String,
            mimeType: String,
        ): Boolean {
            val values =
                ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, sanitizeFileName(fileName))
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Orbin")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
            val resolver = context.contentResolver
            var target: android.net.Uri? = null
            return runCatching {
                val inserted =
                    resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: error("Unable to create MediaStore download entry")
                target = inserted
                resolver.openOutputStream(inserted)?.use { output ->
                    File(path).inputStream().use { it.copyTo(output) }
                } ?: error("Unable to open default downloads folder")
                ContentValues()
                    .apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                    .also { resolver.update(inserted, it, null, null) }
            }.onFailure {
                target?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
            }.isSuccess
        }

        private companion object {
            const val MIME_TEXT_PLAIN = "text/plain"
        }
    }

/** A one-shot download that waits for a network connection and backs off between retries. */
internal fun downloadWorkRequest(id: Long): OneTimeWorkRequest {
    val inputData = Data.Builder().putLong(DownloadWorker.KEY_ID, id).build()
    return OneTimeWorkRequestBuilder<DownloadWorker>()
        .setInputData(inputData)
        .setConstraints(
            Constraints
                .Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build(),
        ).setBackoffCriteria(
            BackoffPolicy.EXPONENTIAL,
            WorkRequest.MIN_BACKOFF_MILLIS,
            TimeUnit.MILLISECONDS,
        ).build()
}
