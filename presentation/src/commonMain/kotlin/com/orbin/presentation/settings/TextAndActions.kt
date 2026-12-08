package com.orbin.presentation.settings

import com.orbin.core.model.ApolloSwipeAction
import com.orbin.core.model.PostFilterAction
import com.orbin.core.model.PostFilterKind
import com.orbin.core.model.PostFilterRule

private const val COLOR_RADIX = 16

internal fun textRows(): List<TextSpec> =
    listOf(
        TextSpec(
            id = "customColor",
            section = SettingsSection.APPEARANCE,
            label = SettingsCopy.CUSTOM_COLOR,
            field = "customColorArgb",
            read = {
                it.settings.customColorArgb
                    ?.toString(COLOR_RADIX)
                    .orEmpty()
            },
            write = { repo, _, text -> repo.setCustomColor(parseColor(text)) },
        ),
        TextSpec(
            id = "hiddenThreadPatterns",
            section = SettingsSection.READING,
            label = SettingsCopy.HIDDEN_PATTERNS,
            field = "hiddenThreadPatterns",
            read = { it.settings.hiddenThreadPatterns.joinToString("\n") },
            write = { repo, _, text -> repo.setHiddenThreadPatterns(lines(text)) },
        ),
        TextSpec(
            id = "postFilterRules",
            section = SettingsSection.READING,
            label = SettingsCopy.FILTER_RULES,
            field = "postFilterRules",
            read = { snap -> snap.settings.postFilterRules.joinToString("\n") { rule -> rule.pattern } },
            write = { repo, _, text ->
                repo.setPostFilterRules(lines(text).map { pattern -> textRule(pattern) })
            },
        ),
        TextSpec(
            id = "nativeLaunchBoard",
            section = SettingsSection.READING,
            label = SettingsCopy.LAUNCH_BOARD,
            field = "nativeLaunchBoard",
            platform = SettingPlatform.IOS,
            read = { it.settings.nativeLaunchBoard },
            write = { repo, _, text -> repo.setNativeLaunchBoard(text.trim()) },
        ),
        TextSpec(
            id = "iosCommentTheme",
            section = SettingsSection.APPEARANCE,
            label = SettingsCopy.COMMENT_THEME,
            field = "iosCommentTheme",
            platform = SettingPlatform.IOS,
            read = { it.settings.iosCommentTheme },
            write = { repo, snap, text ->
                val settings = snap.settings
                repo.setIosDisplayPreferences(
                    settings.iosCompactPosts,
                    settings.iosLargeCards,
                    text.trim().ifEmpty { settings.iosCommentTheme },
                    settings.iosTextSize,
                )
            },
        ),
    )

internal fun actionRows(): List<ActionSpec> =
    listOf(
        ActionSpec("saveTheme", SettingsSection.APPEARANCE, SettingsCopy.SAVE_THEME, field = "savedThemes"),
        ActionSpec("shareTheme", SettingsSection.APPEARANCE, SettingsCopy.SHARE_THEME, field = "savedThemes"),
        ActionSpec("importTheme", SettingsSection.APPEARANCE, SettingsCopy.IMPORT_THEME, field = "savedThemes"),
        ActionSpec(
            "clearActivity",
            SettingsSection.DATA,
            SettingsCopy.CLEAR_ACTIVITY,
        ),
        ActionSpec(
            "clearDownloadHistory",
            SettingsSection.DATA,
            SettingsCopy.CLEAR_DOWNLOADS,
            SettingPlatform.ANDROID,
        ),
        ActionSpec(
            "clearMediaCache",
            SettingsSection.DATA,
            SettingsCopy.CLEAR_MEDIA,
            detail = { snap -> snap.imageCacheLabel },
        ),
        ActionSpec(
            "clearImageCache",
            SettingsSection.DATA,
            SettingsCopy.CLEAR_IMAGES,
            detail = { snap -> snap.imageCacheLabel },
        ),
        ActionSpec(
            "clearVideoCache",
            SettingsSection.DATA,
            SettingsCopy.CLEAR_VIDEO,
            detail = { snap -> snap.videoCacheLabel },
        ),
        ActionSpec("exportBackup", SettingsSection.BACKUP, SettingsCopy.EXPORT),
        ActionSpec("importBackup", SettingsSection.BACKUP, SettingsCopy.IMPORT),
        ActionSpec(
            "cloudSyncNow",
            SettingsSection.BACKUP,
            SettingsCopy.CLOUD_NOW,
            SettingPlatform.IOS,
            detail = { it.deviceSync.detail },
        ),
        ActionSpec(
            "cloudSyncDelete",
            SettingsSection.BACKUP,
            SettingsCopy.CLOUD_DELETE,
            SettingPlatform.IOS,
        ),
        ActionSpec(
            "checkUpdates",
            SettingsSection.UPDATES,
            SettingsCopy.CHECK_UPDATES,
            SettingPlatform.ANDROID,
            detail = { it.updateName },
        ),
        ActionSpec(
            "releaseNotes",
            SettingsSection.ABOUT,
            SettingsCopy.RELEASE_NOTES,
            detail = { it.versionName },
        ),
        ActionSpec(
            "resetPlayback",
            SettingsSection.PLAYBACK,
            SettingsCopy.RESET_PLAYBACK,
            field = "playbackPreferences",
        ),
    )

internal fun infoRows(): List<ActionSpec> =
    listOf(
        ActionSpec(
            "version",
            SettingsSection.ABOUT,
            SettingsCopy.VERSION,
            detail = { it.versionName },
        ),
    )

internal fun platformToggles(): List<ToggleSpec> =
    listOf(
        ToggleSpec(
            id = "updateOnLaunch",
            section = SettingsSection.UPDATES,
            label = SettingsCopy.UPDATE_ON_LAUNCH,
            field = "updates",
            platform = SettingPlatform.ANDROID,
            read = { it.checkUpdatesOnLaunch },
            write = { _, _, _ -> },
        ),
        toggleWith(
            "iosCompactPosts",
            SettingsSection.APPEARANCE,
            SettingsCopy.COMPACT_ROWS,
            "iosCompactPosts",
            SettingPlatform.IOS,
            read = { it.iosCompactPosts },
            write = { settings, on ->
                setIosDisplayPreferences(on, settings.iosLargeCards, settings.iosCommentTheme, settings.iosTextSize)
            },
        ),
        toggleWith(
            "iosLargeCards",
            SettingsSection.APPEARANCE,
            SettingsCopy.LARGE_CARDS,
            "iosLargeCards",
            SettingPlatform.IOS,
            read = { it.iosLargeCards },
            write = { settings, on ->
                setIosDisplayPreferences(settings.iosCompactPosts, on, settings.iosCommentTheme, settings.iosTextSize)
            },
        ),
        toggle(
            "swipeAnywhereToGoBack",
            SettingsSection.READING,
            SettingsCopy.SWIPE_ANYWHERE,
            "swipeAnywhereToGoBack",
            SettingPlatform.IOS,
            read = { it.swipeAnywhereToGoBack },
            write = { setSwipeAnywhereToGoBack(it) },
        ),
        ToggleSpec(
            id = "cloudSyncEnable",
            section = SettingsSection.BACKUP,
            label = SettingsCopy.CLOUD_ENABLE,
            field = "deviceSync",
            platform = SettingPlatform.IOS,
            enabled = { it.deviceSync.available },
            read = { it.deviceSync.enabled },
            write = { _, _, _ -> },
        ),
    )

internal fun platformChoices(): List<ChoiceSpec> =
    listOf(
        providerChoice(),
        textSizeChoice(),
        apolloChoice("shortSwipeRight", SettingsCopy.SHORT_SWIPE_RIGHT) { it.shortRight },
        apolloChoice("longSwipeRight", SettingsCopy.LONG_SWIPE_RIGHT) { it.longRight },
        apolloChoice("shortSwipeLeft", SettingsCopy.SHORT_SWIPE_LEFT) { it.shortLeft },
        apolloChoice("longSwipeLeft", SettingsCopy.LONG_SWIPE_LEFT) { it.longLeft },
    )

internal fun parseColor(text: String): Long? {
    val trimmed = text.trim().removePrefix("#")
    if (trimmed.isEmpty()) return null
    return trimmed.toLongOrNull(COLOR_RADIX)
}

private fun lines(text: String): List<String> = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

private fun textRule(pattern: String): PostFilterRule =
    PostFilterRule(PostFilterKind.TEXT, pattern, regex = false, action = PostFilterAction.HIDE)

private fun providerChoice(): ChoiceSpec =
    ChoiceSpec(
        id = "activeProvider",
        section = SettingsSection.READING,
        label = SettingsCopy.CURRENT_SITE,
        field = "activeProviderId",
        enabled = { it.providers.isNotEmpty() },
        options = { snap -> snap.providers.map { it.label } },
        selected = { snap ->
            snap.providers.indexOfFirst { it.id == snap.settings.activeProviderId }.coerceAtLeast(0)
        },
        write = { repo, snap, index ->
            val chosen = snap.providers.getOrNull(index)?.id
            if (chosen != null) {
                repo.setActiveProviderId(
                    com.orbin.core.model
                        .ProviderId(chosen),
                )
            }
        },
    )

private fun textSizeChoice(): ChoiceSpec {
    val values = listOf("Small", "Normal", "Large", "Extra Large")
    return ChoiceSpec(
        id = "iosTextSize",
        section = SettingsSection.APPEARANCE,
        label = SettingsCopy.TEXT_SIZE,
        field = "iosTextSize",
        platform = SettingPlatform.IOS,
        options = { values },
        selected = { values.indexOfOrZero(it.settings.iosTextSize) },
        write = { repo, snap, index ->
            repo.setIosDisplayPreferences(
                snap.settings.iosCompactPosts,
                snap.settings.iosLargeCards,
                snap.settings.iosCommentTheme,
                values[index],
            )
        },
    )
}

private fun apolloChoice(
    id: String,
    label: SettingsCopy,
    pick: (com.orbin.core.model.ApolloSwipeConfig) -> ApolloSwipeAction,
): ChoiceSpec =
    ChoiceSpec(
        id = id,
        section = SettingsSection.READING,
        label = label,
        field = "apolloSwipeConfig",
        platform = SettingPlatform.IOS,
        options = { ApolloSwipeAction.entries.map { it.label } },
        selected = { ApolloSwipeAction.entries.indexOfOrZero(pick(it.settings.apolloSwipeConfig)) },
        write = { repo, snap, index ->
            val config = snap.settings.apolloSwipeConfig
            val action = ApolloSwipeAction.entries[index]
            val next =
                when (id) {
                    "shortSwipeRight" -> config.copy(shortRight = action)
                    "longSwipeRight" -> config.copy(longRight = action)
                    "shortSwipeLeft" -> config.copy(shortLeft = action)
                    else -> config.copy(longLeft = action)
                }
            repo.setApolloSwipeConfig(next)
        },
    )

internal fun colorProblem(text: String): Boolean {
    val trimmed = text.trim().removePrefix("#")
    return trimmed.isNotEmpty() && trimmed.toLongOrNull(COLOR_RADIX) == null
}
