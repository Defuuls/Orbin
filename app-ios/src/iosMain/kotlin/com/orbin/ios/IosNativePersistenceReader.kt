@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.orbin.ios

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.orbin.data.settings.IosNativeLegacy
import com.orbin.data.settings.iosHiddenThreadsFilePath
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask

/** What [readInstalledHiddenThreadsFile] found. [Text] with null means the file is not there. */
internal sealed interface HiddenThreadsFileRead {
    data class Text(
        val value: String?,
    ) : HiddenThreadsFileRead

    data object Unreadable : HiddenThreadsFileRead
}

/**
 * Copies the installed reader's defaults into [preferences]. Safe on every launch: a finished
 * copy returns without writing, and a file that cannot be read leaves the marker unset.
 */
internal suspend fun migrateInstalledIosNativePersistence(preferences: DataStore<Preferences>): Boolean {
    val file = readInstalledHiddenThreadsFile()
    val legacy =
        readInstalledIosNativeLegacy(
            hiddenThreadsFile = (file as? HiddenThreadsFileRead.Text)?.value,
        )
    return migrateIosNativePersistence(
        preferences,
        legacy,
        fileUnreadable = file is HiddenThreadsFileRead.Unreadable,
    )
}

internal fun readInstalledIosNativeLegacy(hiddenThreadsFile: String?): IosNativeLegacy {
    val defaults = NSUserDefaults.standardUserDefaults
    val strings =
        IosNativeLegacy.STRING_KEYS.associateWith { key ->
            if (defaults.objectForKey(key) == null) null else defaults.stringForKey(key)
        }
    val bools =
        IosNativeLegacy.BOOL_KEYS.associateWith { key ->
            if (defaults.objectForKey(key) == null) null else defaults.boolForKey(key)
        }
    return IosNativeLegacy.from(strings, bools, hiddenThreadsFile)
}

internal fun readInstalledHiddenThreadsFile(): HiddenThreadsFileRead {
    val support =
        NSSearchPathForDirectoriesInDomains(
            NSApplicationSupportDirectory,
            NSUserDomainMask,
            true,
        ).firstOrNull() as? String
    return readHiddenThreadsFile(support)
}

internal fun readHiddenThreadsFile(applicationSupport: String?): HiddenThreadsFileRead {
    if (applicationSupport.isNullOrBlank()) return HiddenThreadsFileRead.Unreadable
    return try {
        readHiddenThreadsAt(iosHiddenThreadsFilePath(applicationSupport).toPath())
    } catch (_: IOException) {
        HiddenThreadsFileRead.Unreadable
    }
}

private fun readHiddenThreadsAt(path: Path): HiddenThreadsFileRead {
    val files = FileSystem.SYSTEM
    if (!files.exists(path)) return HiddenThreadsFileRead.Text(null)
    val size = files.metadata(path).size ?: return HiddenThreadsFileRead.Unreadable
    val text =
        files.read(path) {
            if (size > HIDDEN_THREADS_READ_LIMIT) skip(size - HIDDEN_THREADS_READ_LIMIT)
            readByteArray().decodeToString()
        }
    return HiddenThreadsFileRead.Text(text)
}

/** A bloated file keeps its tail, which is where the reader appends the newest ids. */
private const val HIDDEN_THREADS_READ_LIMIT = 256 * 1024
