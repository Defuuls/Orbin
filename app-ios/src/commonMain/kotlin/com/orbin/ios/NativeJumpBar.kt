package com.orbin.ios

/**
 * One row of the native reader's Jump Bar. [kind] is `home`, `all`, `favorite`, `board` or `go`
 * (a typed board code the list doesn't know yet, opened on [providerId]).
 */
data class NativeJumpEntry(
    val id: String,
    val kind: String,
    val providerId: String?,
    val code: String?,
    val title: String,
    val subtitle: String,
    val isFavorite: Boolean,
)

/** Where the feed opens on launch: `home`, `all` or `board` with its site and code. */
data class NativeLaunchTarget(
    val kind: String,
    val providerId: String?,
    val code: String?,
)

/** The stored launch value for Home, the default. */
const val NATIVE_LAUNCH_HOME = ""

/** The stored launch value for All. */
const val NATIVE_LAUNCH_ALL = "all"

private val BOARD_CODE = Regex("^[A-Za-z0-9_+-]{1,32}$")

/** A typed board code without its slashes (`/g/`, `g/` and `g` all give `g`), or null when it can't be one. */
fun nativeBoardCode(query: String): String? = query.trim().trim('/').takeIf { BOARD_CODE.matches(it) }

/**
 * The Jump Bar for [query]: Home and All, then favorites, then every other board, each filtered by
 * code or title. A typed code that matches a board exactly puts that board first; one no board
 * matches adds a "Go to" row on [defaultProviderId], so any board can be opened by its code.
 */
fun nativeJumpBarEntries(
    query: String,
    boards: List<NativeBoardRecord>,
    defaultProviderId: String?,
): List<NativeJumpEntry> {
    val text = query.trim()
    val code = nativeBoardCode(text)

    fun matches(board: NativeBoardRecord) =
        text.isEmpty() ||
            board.code.contains(text.trim('/'), ignoreCase = true) ||
            board.title.contains(text, ignoreCase = true)
    val shortcuts =
        listOf(
            NativeJumpEntry("home", "home", null, null, "Home", "Boards you follow or star", false),
            NativeJumpEntry("all", "all", null, null, "All", "New threads from across the site", false),
        ).filter { text.isEmpty() || it.title.startsWith(text, ignoreCase = true) }
    val favorites = boards.filter { it.isFavorite && matches(it) }.sortedBy { it.code.lowercase() }
    val others = boards.filter { !it.isFavorite && matches(it) }
    val listed = (favorites + others).map { it.toJumpEntry() }
    val exact = code?.let { c -> listed.firstOrNull { it.code.equals(c, ignoreCase = true) } }
    val typed =
        when {
            code == null || defaultProviderId == null -> emptyList()
            exact != null -> listOf(exact)
            else -> listOf(NativeJumpEntry("go/$code", "go", defaultProviderId, code, "Go to /$code/", "", false))
        }
    return typed + shortcuts + listed.filterNot { it == exact }
}

private fun NativeBoardRecord.toJumpEntry() =
    NativeJumpEntry(
        id = id,
        kind = if (isFavorite) "favorite" else "board",
        providerId = providerId,
        code = code,
        title = "/$code/ — $title",
        subtitle = siteLabel,
        isFavorite = isFavorite,
    )

/**
 * Accessibility identifier for one Jump Bar row: `jump-bar-entry-<id>`. Home's id is `home`.
 * The SwiftUI row uses this same string; it stays internal so it is not added to the OrbinKit
 * header.
 */
internal fun nativeJumpBarRowIdentifier(entry: NativeJumpEntry): String = "jump-bar-entry-${entry.id}"

/** Title and subtitle as the row's one accessibility label. An empty subtitle is the title alone. */
internal fun nativeJumpBarRowLabel(entry: NativeJumpEntry): String =
    if (entry.subtitle.isEmpty()) entry.title else "${entry.title}, ${entry.subtitle}"

/** The stored launch value for a Jump Bar row. */
fun nativeLaunchValue(entry: NativeJumpEntry): String =
    when (entry.kind) {
        "home" -> NATIVE_LAUNCH_HOME
        "all" -> NATIVE_LAUNCH_ALL
        else ->
            if (entry.providerId != null && entry.code != null) {
                "${entry.providerId}/${entry.code}"
            } else {
                NATIVE_LAUNCH_HOME
            }
    }

/** Reads a stored launch value; anything unreadable opens Home. */
fun nativeLaunchTarget(stored: String): NativeLaunchTarget {
    if (stored == NATIVE_LAUNCH_ALL) return NativeLaunchTarget("all", null, null)
    val providerId = stored.substringBefore('/', "")
    val code = nativeBoardCode(stored.substringAfter('/', ""))
    return if (providerId.isNotEmpty() && code != null) {
        NativeLaunchTarget("board", providerId, code)
    } else {
        NativeLaunchTarget("home", null, null)
    }
}
