package com.orbin.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.orbin.core.model.CatalogMode
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Copies the SwiftUI reader's `orbin.native.*` defaults and `hidden_threads.txt` into the shared
 * preferences file.
 *
 * The reader still uses those copies, so this never deletes them. A shared key that already has a
 * value is left alone, and [Keys.migrated] is set only after that write reads back. Later launches
 * see the marker and do nothing, which keeps a choice made after the copy. An unreadable
 * `hidden_threads.txt` still copies the other values, but the marker waits until the file can be
 * read or the older `orbin.native.hiddenThreads` string already holds the list.
 *
 * Hidden-thread lines are `provider/board/thread`. Blank lines, duplicates, and anything else are
 * dropped. The newest 500 ids are kept, matching the reader, which appends and drops the oldest.
 * A non-empty defaults string wins over the file, which is what the reader does when both exist.
 */
object IosNativePersistenceMigration {
    /**
     * Returns true when the copy is finished (including when a previous launch finished it).
     * False means the hidden-thread file still needs another try, or the write did not read back.
     */
    suspend fun migrate(
        preferences: DataStore<Preferences>,
        legacy: IosNativeLegacy,
        fileUnreadable: Boolean = false,
    ): Boolean {
        val before = preferences.data.first()
        if (before[Keys.migrated] == true) return true
        val deferFile = fileUnreadable && legacy.hiddenThreadsDefaults.isNullOrEmpty()
        val source = if (deferFile) legacy.copy(hiddenThreadsFile = null) else legacy
        val plan = planIosNativeMigration(source, before)
        val written = recordWrites(preferences, plan, markDone = !deferFile)
        val after = preferences.data.first()
        val marked = after[Keys.migrated] == true
        val valuesLanded = written.matches(after)
        if (deferFile) return false
        if (marked && valuesLanded) return true
        if (marked) preferences.edit { it.remove(Keys.migrated) }
        return false
    }

    /** The feed mode copied from `orbin.native.feedDisplayMode`, or empty when the reader never set one. */
    fun feedDisplayMode(preferences: Preferences): String = preferences[Keys.feedDisplayMode].orEmpty()

    /** The alternate icon name copied from `orbin.native.appIcon`. The reader's own default is `Default`. */
    fun appIcon(preferences: Preferences): String = preferences[Keys.appIcon] ?: DEFAULT_APP_ICON

    /** Hidden thread ids copied from the reader, oldest first. */
    fun hiddenThreadIds(preferences: Preferences): List<String> = decodeHiddenThreadIds(preferences[Keys.hiddenThreads])

    /** Drops the copied hidden-thread list. The marker stays, so the file is not copied back in. */
    suspend fun clearHiddenThreads(preferences: DataStore<Preferences>) {
        preferences.edit { it.remove(Keys.hiddenThreads) }
    }

    private suspend fun recordWrites(
        preferences: DataStore<Preferences>,
        plan: IosNativeWritePlan,
        markDone: Boolean,
    ): IosNativeWritePlan {
        val written = IosNativeWritePlan()
        preferences.edit { prefs ->
            if (prefs[Keys.migrated] == true) return@edit
            copyAbsent(prefs, plan.strings, written.strings)
            copyAbsent(prefs, plan.bools, written.bools)
            if (markDone) prefs[Keys.migrated] = true
        }
        return written
    }
}

/**
 * One snapshot of the reader's stored values. Null means that key or file was absent, which is
 * different from an empty string or an explicit `false`.
 */
data class IosNativeLegacy(
    val commentTheme: String? = null,
    val compactMode: Boolean? = null,
    val largeCards: Boolean? = null,
    val textSize: String? = null,
    val feedDisplayMode: String? = null,
    val appIcon: String? = null,
    val hiddenThreadsDefaults: String? = null,
    val hiddenThreadsFile: String? = null,
) {
    companion object {
        const val COMMENT_THEME = "orbin.native.commentTheme"
        const val COMPACT_MODE = "orbin.native.compactMode"
        const val LARGE_CARDS = "orbin.native.largeCards"
        const val TEXT_SIZE = "orbin.native.textSize"
        const val FEED_DISPLAY_MODE = "orbin.native.feedDisplayMode"
        const val APP_ICON = "orbin.native.appIcon"
        const val HIDDEN_THREADS = "orbin.native.hiddenThreads"

        val STRING_KEYS =
            listOf(COMMENT_THEME, TEXT_SIZE, FEED_DISPLAY_MODE, APP_ICON, HIDDEN_THREADS)
        val BOOL_KEYS = listOf(COMPACT_MODE, LARGE_CARDS)

        fun from(
            strings: Map<String, String?>,
            bools: Map<String, Boolean?>,
            hiddenThreadsFile: String?,
        ): IosNativeLegacy =
            IosNativeLegacy(
                commentTheme = strings[COMMENT_THEME],
                compactMode = bools[COMPACT_MODE],
                largeCards = bools[LARGE_CARDS],
                textSize = strings[TEXT_SIZE],
                feedDisplayMode = strings[FEED_DISPLAY_MODE],
                appIcon = strings[APP_ICON],
                hiddenThreadsDefaults = strings[HIDDEN_THREADS],
                hiddenThreadsFile = hiddenThreadsFile,
            )
    }
}

/** `Application Support/Orbin/hidden_threads.txt`, the file the SwiftUI reader writes. */
fun iosHiddenThreadsFilePath(applicationSupport: String): String {
    val root = applicationSupport.trimEnd('/', '\\')
    return "$root/Orbin/hidden_threads.txt"
}

/** Preference names this copy uses. The display keys are the ones [SettingsStore] already reads. */
object IosNativePersistenceKeys {
    val migrated = booleanPreferencesKey("ios_native_persistence_migrated")
    val commentTheme = stringPreferencesKey("ios_comment_theme")
    val compactPosts = booleanPreferencesKey("ios_compact_posts")
    val largeCards = booleanPreferencesKey("ios_large_cards")
    val textSize = stringPreferencesKey("ios_text_size")
    val catalogMode = stringPreferencesKey("catalog_mode")
    val feedDisplayMode = stringPreferencesKey("ios_feed_display_mode")
    val appIcon = stringPreferencesKey("ios_app_icon")
    val hiddenThreads = stringPreferencesKey("ios_hidden_threads")
}

private object Keys {
    val migrated = IosNativePersistenceKeys.migrated
    val commentTheme = IosNativePersistenceKeys.commentTheme
    val compactPosts = IosNativePersistenceKeys.compactPosts
    val largeCards = IosNativePersistenceKeys.largeCards
    val textSize = IosNativePersistenceKeys.textSize
    val catalogMode = IosNativePersistenceKeys.catalogMode
    val feedDisplayMode = IosNativePersistenceKeys.feedDisplayMode
    val appIcon = IosNativePersistenceKeys.appIcon
    val hiddenThreads = IosNativePersistenceKeys.hiddenThreads
}

internal class IosNativeWritePlan {
    val strings = linkedMapOf<Preferences.Key<String>, String>()
    val bools = linkedMapOf<Preferences.Key<Boolean>, Boolean>()

    fun matches(preferences: Preferences): Boolean {
        val stringsMatch = strings.all { (key, value) -> preferences[key] == value }
        val boolsMatch = bools.all { (key, value) -> preferences[key] == value }
        return stringsMatch && boolsMatch
    }
}

private class PlanBuilder(
    private val prefs: Preferences,
) {
    val plan = IosNativeWritePlan()

    fun string(
        key: Preferences.Key<String>,
        value: String?,
    ) {
        if (value != null && key !in prefs) plan.strings[key] = value
    }

    fun bool(
        key: Preferences.Key<Boolean>,
        value: Boolean?,
    ) {
        if (value != null && key !in prefs) plan.bools[key] = value
    }
}

internal fun planIosNativeMigration(
    legacy: IosNativeLegacy,
    prefs: Preferences,
): IosNativeWritePlan {
    val builder = PlanBuilder(prefs)
    val display = iosFeedDisplayChoice(legacy.feedDisplayMode)
    if (display != null) {
        builder.string(Keys.feedDisplayMode, display.mode)
        builder.string(Keys.catalogMode, display.catalogMode)
        builder.bool(Keys.compactPosts, display.compactPosts)
        builder.bool(Keys.largeCards, display.largeCards)
    } else {
        builder.bool(Keys.compactPosts, legacy.compactMode)
        builder.bool(Keys.largeCards, legacy.largeCards)
    }
    builder.string(Keys.commentTheme, acceptedCommentTheme(legacy.commentTheme))
    builder.string(Keys.textSize, acceptedTextSize(legacy.textSize))
    builder.string(Keys.appIcon, acceptedAppIcon(legacy.appIcon))
    resolveHiddenThreadIds(legacy)?.let { ids ->
        builder.string(Keys.hiddenThreads, hiddenThreadsJson.encodeToString(ListSerializer(String.serializer()), ids))
    }
    return builder.plan
}

internal data class IosFeedDisplayChoice(
    val mode: String,
    val catalogMode: String,
    val compactPosts: Boolean,
    val largeCards: Boolean,
)

internal fun iosFeedDisplayChoice(raw: String?): IosFeedDisplayChoice? {
    val mode = raw?.trim()?.takeIf { it in FEED_DISPLAY_MODES } ?: return null
    return when (mode) {
        "Card" -> IosFeedDisplayChoice(mode, CatalogMode.CARD.name, compactPosts = false, largeCards = false)
        "Full Card" -> IosFeedDisplayChoice(mode, CatalogMode.CARD.name, compactPosts = false, largeCards = true)
        "Grid" -> IosFeedDisplayChoice(mode, CatalogMode.GRID.name, compactPosts = false, largeCards = false)
        else -> IosFeedDisplayChoice(mode, CatalogMode.LIST.name, compactPosts = true, largeCards = false)
    }
}

internal fun acceptedCommentTheme(raw: String?): String? = raw?.trim()?.takeIf { it in COMMENT_THEMES }

internal fun acceptedTextSize(raw: String?): String? = raw?.trim()?.takeIf { it in TEXT_SIZES }

internal fun acceptedAppIcon(raw: String?): String? {
    val name = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return name.takeIf { APP_ICON.matches(it) }
}

internal fun resolveHiddenThreadIds(legacy: IosNativeLegacy): List<String>? {
    val defaults = legacy.hiddenThreadsDefaults
    if (!defaults.isNullOrEmpty()) return parseHiddenThreadIds(defaults)
    val file = legacy.hiddenThreadsFile ?: return null
    return parseHiddenThreadIds(file)
}

internal fun parseHiddenThreadIds(raw: String): List<String> {
    val ordered = linkedMapOf<String, Unit>()
    for (line in raw.lineSequence()) {
        val id = line.trim()
        if (!isHiddenThreadId(id)) continue
        ordered.remove(id)
        ordered[id] = Unit
    }
    if (ordered.size <= HIDDEN_THREAD_CAP) return ordered.keys.toList()
    return ordered.keys.toList().takeLast(HIDDEN_THREAD_CAP)
}

internal fun isHiddenThreadId(value: String): Boolean = HIDDEN_THREAD_ID.matches(value)

private fun decodeHiddenThreadIds(encoded: String?): List<String> {
    if (encoded.isNullOrBlank()) return emptyList()
    val decoded =
        runCatching {
            hiddenThreadsJson.decodeFromString(ListSerializer(String.serializer()), encoded)
        }.getOrNull() ?: return emptyList()
    return decoded.filter(::isHiddenThreadId)
}

private fun <T> copyAbsent(
    prefs: MutablePreferences,
    planned: Map<Preferences.Key<T>, T>,
    written: MutableMap<Preferences.Key<T>, T>,
) {
    planned.forEach { (key, value) ->
        if (key !in prefs) {
            prefs[key] = value
            written[key] = value
        }
    }
}

private const val DEFAULT_APP_ICON = "Default"
private const val HIDDEN_THREAD_CAP = 500

private val COMMENT_THEMES = setOf("rainbow", "ocean", "forest", "monochrome")
private val TEXT_SIZES = setOf("Small", "Normal", "Large", "Extra Large")
private val FEED_DISPLAY_MODES = setOf("Card", "Full Card", "Grid", "Detail")
private val APP_ICON = Regex("""[A-Za-z0-9][A-Za-z0-9 ._-]{0,63}""")
private val HIDDEN_THREAD_ID = Regex("""[^/\s]+/[^/\s]+/[0-9]{1,18}""")
private val hiddenThreadsJson = Json { ignoreUnknownKeys = true }
