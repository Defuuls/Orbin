package com.orbin.presentation.settings

import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.DohProvider
import com.orbin.core.model.DownloadOrganization
import com.orbin.core.model.FormFactor
import com.orbin.core.model.JumpButtonEdge
import com.orbin.core.model.LiveRefreshInterval
import com.orbin.core.model.NightSchedule
import com.orbin.core.model.ReaderFont
import com.orbin.core.model.ReaderFontSize
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.SwipeAction
import com.orbin.core.model.SwipeTarget
import com.orbin.core.model.SwipeToReturnSensitivity
import com.orbin.core.model.ThreadLayout
import com.orbin.core.model.VIDEO_CACHE_MEGABYTE_OPTIONS
import com.orbin.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first

internal fun settingChoices(): List<ChoiceSpec> = lookChoices() + motionChoices() + readerChoices() + swipeChoices()

private fun lookChoices(): List<ChoiceSpec> =
    listOf(
        enumChoice(
            "themeMode",
            SettingsSection.APPEARANCE,
            SettingsCopy.THEME,
            "themeMode",
            AppThemeMode.entries,
            { it.title() },
            { it.themeMode },
        ) { setThemeMode(it) },
        enumChoice(
            "catalogMode",
            SettingsSection.APPEARANCE,
            SettingsCopy.CATALOG,
            "catalogMode",
            CatalogMode.entries,
            { it.label },
            { it.catalogMode },
        ) { setCatalogMode(it) },
        enumChoice(
            "sharpPreviews",
            SettingsSection.APPEARANCE,
            SettingsCopy.SHARP_PREVIEWS,
            "sharpPreviews",
            SharpPreviewsMode.entries,
            { it.label },
            { it.sharpPreviews },
        ) { setSharpPreviews(it) },
        enumChoice(
            "feedLayout",
            SettingsSection.APPEARANCE,
            SettingsCopy.FEED_LAYOUT,
            "syncViewMode",
            com.orbin.core.model.SyncViewMode.entries,
            { it.label },
            { it.syncViewMode },
            SettingPlatform.ANDROID,
        ) { setSyncViewMode(it) },
        enumChoice(
            "navigationStyle",
            SettingsSection.APPEARANCE,
            SettingsCopy.NAVIGATION_STYLE,
            "syncNavigationStyle",
            com.orbin.core.model.SyncNavigationStyle.entries,
            { it.label },
            { it.syncNavigationStyle },
            SettingPlatform.ANDROID,
        ) { setSyncNavigationStyle(it) },
        enumChoice(
            "fabAction",
            SettingsSection.APPEARANCE,
            SettingsCopy.FAB_ACTION,
            "syncFabAction",
            com.orbin.core.model.SyncFabAction.entries,
            { it.label },
            { it.syncFabAction },
            SettingPlatform.ANDROID,
        ) { setSyncFabAction(it) },
        enumChoice(
            "cardAutoplay",
            SettingsSection.PLAYBACK,
            SettingsCopy.CARD_AUTOPLAY,
            "cardAutoplay",
            CardAutoplayMode.entries,
            { it.label },
            { it.cardAutoplay },
        ) { setCardAutoplay(it) },
    )

private fun motionChoices(): List<ChoiceSpec> =
    listOf(
        nightChoice("nightStart", SettingsCopy.NIGHT_START) { it.nightSchedule.startMinute },
        nightChoice("nightEnd", SettingsCopy.NIGHT_END) { it.nightSchedule.endMinute },
        enumChoice(
            "dohProvider",
            SettingsSection.PRIVACY,
            SettingsCopy.DNS_PROVIDER,
            "dohProvider",
            DohProvider.entries,
            { it.label },
            { it.dohProvider },
        ) { setDohProvider(it) },
        enumChoice(
            "threadLayout",
            SettingsSection.READING,
            SettingsCopy.THREAD_LAYOUT,
            "threadLayout",
            ThreadLayout.entries,
            { it.title() },
            { it.threadLayout },
        ) { setThreadLayout(it) },
        enumChoice(
            "liveRefresh",
            SettingsSection.READING,
            SettingsCopy.LIVE_REFRESH,
            "threadReading",
            LiveRefreshInterval.entries,
            { it.label },
            { it.threadReading.liveRefresh },
        ) { value ->
            setThreadReadingSettings(latest().threadReading.copy(liveRefresh = value))
        },
        enumChoice(
            "jumpButtonEdge",
            SettingsSection.READING,
            SettingsCopy.JUMP_BUTTON,
            "threadReading",
            JumpButtonEdge.entries,
            { it.label },
            { it.threadReading.jumpButtonEdge },
        ) { value ->
            setThreadReadingSettings(latest().threadReading.copy(jumpButtonEdge = value))
        },
    )

private fun readerChoices(): List<ChoiceSpec> =
    listOf(
        enumChoice(
            "readerFontSize",
            SettingsSection.READING,
            SettingsCopy.FONT_SIZE,
            "androidReader",
            ReaderFontSize.entries,
            { it.label },
            { it.androidReader.fontSize },
            SettingPlatform.ANDROID,
        ) { value -> setAndroidReaderSettings(latest().androidReader.copy(fontSize = value)) },
        enumChoice(
            "swipeToReturnSensitivity",
            SettingsSection.READING,
            SettingsCopy.SWIPE_SENSITIVITY,
            "androidReader",
            SwipeToReturnSensitivity.entries,
            { it.label },
            { it.androidReader.swipeToReturnSensitivity },
            SettingPlatform.ANDROID,
        ) { value ->
            setAndroidReaderSettings(latest().androidReader.copy(swipeToReturnSensitivity = value))
        },
        enumChoice(
            "downloadOrganization",
            SettingsSection.DATA,
            SettingsCopy.DOWNLOAD_ORGANIZATION,
            "androidReader",
            DownloadOrganization.entries,
            { it.label },
            { it.androidReader.downloadOrganization },
            SettingPlatform.ANDROID,
        ) { value ->
            setAndroidReaderSettings(latest().androidReader.copy(downloadOrganization = value))
        },
        enumChoice(
            "defaultCatalogSort",
            SettingsSection.READING,
            SettingsCopy.CATALOG_SORT,
            "androidReader",
            CatalogSort.entries,
            { it.title() },
            { it.androidReader.defaultCatalogSort },
            SettingPlatform.ANDROID,
        ) { value ->
            setAndroidReaderSettings(latest().androidReader.copy(defaultCatalogSort = value))
        },
        fontChoice("titleFont", SettingsCopy.TITLE_FONT) { it.titles },
        fontChoice("bodyFont", SettingsCopy.BODY_FONT) { it.body },
        fontChoice("replyFont", SettingsCopy.REPLY_FONT) { it.replies },
        columnChoice("unfoldedFeedColumns", SettingsCopy.UNFOLDED_COLUMNS, FormFactor.FOLDABLE, "unfoldedFeedColumns"),
        columnChoice("tabletFeedColumns", SettingsCopy.TABLET_COLUMNS, FormFactor.TABLET, "tabletFeedColumns"),
        columnChoice("layout_columnsPortrait", SettingsCopy.COLUMNS_PORTRAIT, null, "androidReader"),
        columnChoice("layout_columnsLandscape", SettingsCopy.COLUMNS_LANDSCAPE, null, "androidReader"),
        cacheChoice(),
        preloadChoice("preloadThumbnails", SettingsCopy.PRELOAD_THUMBNAILS) { it.thumbnails },
        preloadChoice("preloadImages", SettingsCopy.PRELOAD_IMAGES) { it.images },
        preloadChoice("preloadClips", SettingsCopy.PRELOAD_CLIPS) { it.clips },
    )

private fun swipeChoices(): List<ChoiceSpec> =
    listOf(
        swipeSlot("postSwipeAction1", SettingsCopy.POST_SWIPE_1, SwipeTarget.POST, 0),
        swipeSlot("postSwipeAction2", SettingsCopy.POST_SWIPE_2, SwipeTarget.POST, 1),
        swipeSlot("postSwipeAction3", SettingsCopy.POST_SWIPE_3, SwipeTarget.POST, 2),
        swipeSlot("replySwipeAction1", SettingsCopy.REPLY_SWIPE_1, SwipeTarget.REPLY, 0),
        swipeSlot("replySwipeAction2", SettingsCopy.REPLY_SWIPE_2, SwipeTarget.REPLY, 1),
        swipeSlot("replySwipeAction3", SettingsCopy.REPLY_SWIPE_3, SwipeTarget.REPLY, 2),
    )

@Suppress("LongParameterList")
private fun <E> enumChoice(
    id: String,
    section: SettingsSection,
    label: SettingsCopy,
    field: String,
    values: List<E>,
    labelOf: (E) -> String,
    selected: (AppSettings) -> E,
    platform: SettingPlatform = SettingPlatform.ALL,
    write: suspend SettingsRepository.(E) -> Unit,
): ChoiceSpec =
    ChoiceSpec(
        id = id,
        section = section,
        label = label,
        field = field,
        platform = platform,
        options = { values.map(labelOf) },
        selected = { values.indexOfOrZero(selected(it.settings)) },
        write = { repo, _, index -> repo.write(values[index]) },
    )

private suspend fun SettingsRepository.latest(): AppSettings = settings.first()

private fun nightChoice(
    id: String,
    label: SettingsCopy,
    minute: (AppSettings) -> Int,
): ChoiceSpec {
    val values = NightSchedule.CHOICES
    return ChoiceSpec(
        id = id,
        section = SettingsSection.APPEARANCE,
        label = label,
        field = "nightSchedule",
        enabled = { it.settings.nightSchedule.enabled },
        options = { values.map { choice -> NightSchedule.label(choice) } },
        selected = { values.indexOfOrZero(minute(it.settings)) },
        trailing = TrailingKind.MACHINE,
        write = { repo, snap, index ->
            val schedule = snap.settings.nightSchedule
            val next =
                if (id == "nightStart") {
                    schedule.copy(startMinute = values[index])
                } else {
                    schedule.copy(endMinute = values[index])
                }
            repo.setNightSchedule(next)
        },
    )
}

private fun fontChoice(
    id: String,
    label: SettingsCopy,
    pick: (com.orbin.core.model.ReaderFonts) -> ReaderFont,
): ChoiceSpec =
    enumChoice(
        id,
        SettingsSection.APPEARANCE,
        label,
        "readerFonts",
        ReaderFont.entries,
        { it.label },
        { pick(it.readerFonts) },
    ) { value ->
        val fonts = latest().readerFonts
        val next =
            when (id) {
                "titleFont" -> fonts.copy(titles = value)
                "bodyFont" -> fonts.copy(body = value)
                else -> fonts.copy(replies = value)
            }
        setReaderFonts(next)
    }

private fun columnChoice(
    id: String,
    label: SettingsCopy,
    form: FormFactor?,
    field: String,
): ChoiceSpec {
    val values =
        when (form) {
            FormFactor.FOLDABLE -> (1..FormFactor.FOLDABLE.maxFeedColumns).toList()
            FormFactor.TABLET -> (1..FormFactor.TABLET.maxFeedColumns).toList()
            else -> (1..FormFactor.TABLET.maxFeedColumns).toList()
        }
    return ChoiceSpec(
        id = id,
        section = SettingsSection.READING,
        label = label,
        field = field,
        platform = SettingPlatform.ANDROID,
        options = { values.map { count -> count.toString() } },
        selected = { values.indexOfOrZero(columnValue(it.settings, id)) },
        trailing = TrailingKind.MACHINE,
        write = { repo, snap, index -> repo.writeColumns(snap.settings, id, form, values[index]) },
    )
}

private fun columnValue(
    settings: AppSettings,
    id: String,
): Int =
    when (id) {
        "unfoldedFeedColumns" -> settings.unfoldedFeedColumns
        "tabletFeedColumns" -> settings.tabletFeedColumns
        "layout_columnsPortrait" -> settings.layoutNow().columnsPortrait
        else -> settings.layoutNow().columnsLandscape
    }

private suspend fun SettingsRepository.writeColumns(
    settings: AppSettings,
    id: String,
    form: FormFactor?,
    count: Int,
) {
    when {
        form != null -> setFeedColumns(form, count)
        id == "layout_columnsPortrait" ->
            setAndroidReaderSettings(
                settings.androidReader.withLayout(
                    settings.syncViewMode,
                    settings.layoutNow().copy(columnsPortrait = count),
                ),
            )
        else ->
            setAndroidReaderSettings(
                settings.androidReader.withLayout(
                    settings.syncViewMode,
                    settings.layoutNow().copy(columnsLandscape = count),
                ),
            )
    }
}

private fun cacheChoice(): ChoiceSpec {
    val values = VIDEO_CACHE_MEGABYTE_OPTIONS
    return ChoiceSpec(
        id = "videoCacheLimit",
        section = SettingsSection.DATA,
        label = SettingsCopy.VIDEO_CACHE_LIMIT,
        field = "videoCacheMegabytes",
        options = { values.map { size -> "$size MB" } },
        selected = { values.indexOfOrZero(it.settings.videoCacheMegabytes) },
        trailing = TrailingKind.MACHINE,
        write = { repo, _, index -> repo.setVideoCacheMegabytes(values[index]) },
    )
}

private fun preloadChoice(
    id: String,
    label: SettingsCopy,
    pick: (com.orbin.core.model.MediaPreload) -> SharpPreviewsMode,
): ChoiceSpec =
    enumChoice(
        id,
        SettingsSection.PLAYBACK,
        label,
        "mediaPreload",
        SharpPreviewsMode.entries,
        { it.label },
        { pick(it.mediaPreload) },
    ) { value ->
        val preload = latest().mediaPreload
        val next =
            when (id) {
                "preloadThumbnails" -> preload.copy(thumbnails = value)
                "preloadImages" -> preload.copy(images = value)
                else -> preload.copy(clips = value)
            }
        setMediaPreload(next)
    }

private fun swipeSlot(
    id: String,
    label: SettingsCopy,
    target: SwipeTarget,
    index: Int,
): ChoiceSpec {
    val values = SwipeAction.choicesFor(target)
    return ChoiceSpec(
        id = id,
        section = SettingsSection.READING,
        label = label,
        field = "swipeSettings",
        options = { values.map { action -> action.label } },
        selected = { snap ->
            val action =
                snap.settings.swipeSettings
                    .sequentialSet(target)
                    .slot(index)
            values.indexOfOrZero(action)
        },
        write = { repo, snap, chosen ->
            repo.patchSwipe(snap.settings) { swipe ->
                swipe.sequential(target) { set -> set.withSlot(index, values[chosen]) }
            }
        },
    )
}
