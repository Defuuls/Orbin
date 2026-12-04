package com.orbin.uinext.screens

/** Search display text, options, and synonyms without inspecting text-field contents or secret values. */
internal fun filterSettings(
    groups: List<Pair<String, List<SettingItem>>>,
    query: String,
): List<Pair<String, List<SettingItem>>> {
    val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return groups
    return groups.mapNotNull { (heading, rows) ->
        val headingSynonyms = sectionSynonyms(heading)
        val matches =
            rows.filter { item ->
                val searchable =
                    listOf(heading, item.label, item.hint.orEmpty())
                        .plus(if (item.secret) emptyList() else item.options + item.value)
                        .plus(headingSynonyms)
                        .plus(itemSynonyms(item.id))
                words.all { word -> searchable.any { it.contains(word, ignoreCase = true) } }
            }
        if (matches.isEmpty()) null else heading to matches
    }
}

private val SECTION_SYNONYMS: List<Pair<List<String>, List<String>>> =
    listOf(
        listOf("Appearance", "Theme") to
            listOf("dark", "night", "amoled", "oled", "black", "color", "palette", "font", "typography", "light"),
        listOf("Feed", "card") to
            listOf("snap", "card", "cards", "grid", "compact", "columns", "layout", "catalog", "board"),
        listOf("Thread", "repl") to
            listOf("thread", "reply", "replies", "comment", "comments", "quote", "indent", "op"),
        listOf("Gesture") to
            listOf("gesture", "gestures", "swipe", "haptic", "vibrate"),
        listOf("Media", "playback") to
            listOf("video", "audio", "sound", "mute", "autoplay", "loop", "gif", "playback", "player"),
        listOf("Data", "speed", "Storage") to
            listOf("data", "speed", "cache", "storage", "preload", "bandwidth", "saver", "clear"),
        listOf("Filter", "Hidden") to
            listOf("filter", "hide", "nsfw", "spoiler", "regex", "violent", "content"),
        listOf("navigation", "Home") to
            listOf("home", "saved", "tab", "tabs", "bar", "drawer", "navigation"),
        listOf("Watched", "notification") to
            listOf("watched", "watch", "notification", "notifications", "history", "read"),
        listOf("Privacy", "security") to
            listOf("dns", "doh", "lock", "biometric", "incognito", "shield", "recents", "security"),
        listOf("Backup", "sync") to
            listOf("export", "import", "backup", "restore", "cloud", "sync", "json"),
        listOf("Advanced") to
            listOf("advanced", "update", "updates", "version", "about", "help", "debug"),
    )

private fun sectionSynonyms(heading: String): List<String> =
    SECTION_SYNONYMS
        .firstOrNull { (keys, _) -> keys.any { heading.contains(it, ignoreCase = true) } }
        ?.second
        .orEmpty()

private fun itemSynonyms(id: String): List<String> =
    when (id) {
        "themeMode", "accentTheme", "amoled", "nightTimer", "nightStart", "nightEnd" ->
            listOf("dark", "night", "amoled", "oled", "theme", "appearance")
        "catalogMode", "feedColumns", "syncViewMode", "layout_columnsPortrait", "layout_columnsLandscape" ->
            listOf("snap", "card", "grid", "columns", "feed")
        "dohProvider", "strictDns" ->
            listOf("dns", "doh", "privacy", "security")
        "exportBackup", "importBackup", "cloudSyncEnable", "cloudSyncNow" ->
            listOf("export", "import", "backup", "restore", "sync")
        else -> emptyList()
    }
