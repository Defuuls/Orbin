package com.orbin.feature.settings

import com.orbin.core.model.AccentStrength
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.DohProvider
import com.orbin.core.model.LiveRefreshInterval
import com.orbin.core.model.MAX_DIM_OVERLAY_LEVEL
import com.orbin.core.model.NightSchedule
import com.orbin.core.model.NsfwMode
import com.orbin.core.model.ReaderFont
import com.orbin.core.model.ReaderFonts
import com.orbin.core.model.SEQUENTIAL_POST_SWIPE_ACTIONS
import com.orbin.core.model.SEQUENTIAL_REPLY_SWIPE_ACTIONS
import com.orbin.core.model.SequentialSwipeSet
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.StickyThreadsMode
import com.orbin.core.model.SwipeAction
import com.orbin.core.model.SwipeTarget
import com.orbin.core.model.SyncNavigationStyle
import com.orbin.core.model.SyncViewMode
import com.orbin.core.model.ThreadLayout
import com.orbin.core.model.ThreadReadingSettings
import com.orbin.core.model.VIDEO_CACHE_MEGABYTE_OPTIONS
import com.orbin.uinext.screens.OFF_LABEL
import com.orbin.uinext.screens.ON_LABEL
import com.orbin.uinext.screens.SettingFilterRule
import com.orbin.uinext.screens.SettingItem
import com.orbin.uinext.screens.SettingKind
import kotlin.math.abs

/**
 * Searchable, in-place settings grouped into the 12 power-user sections.
 *
 * Each section separates everyday controls from its `"Advanced"` disclosure rows.
 */
@Suppress("LongParameterList")
internal fun buildSettings(
    settings: AppSettings,
    vm: SettingsViewModel,
    updateState: String,
    strings: SettingsStrings,
    imageCacheLabel: String = strings.get(R.string.settings_image_cache_empty),
    videoCacheLabel: String = strings.get(R.string.settings_image_cache_empty),
    clearArmed: Boolean = false,
    checkUpdatesOnLaunch: Boolean = true,
    dns: DnsRowState = DnsRowState(),
    mediaCacheLabel: String = imageCacheLabel,
    playbackRows: List<SettingItem> = emptyList(),
): SettingsModel {
    val rows = Rows(strings)
    val androidById = rows.androidReaderGroups(settings, vm).flatMap { it.second }.associateBy { it.id }

    fun readerRow(id: String): SettingItem = checkNotNull(androidById[id]) { "Missing reader row: $id" }

    val appearancePrimary = rows.appearancePrimaryRows(settings, vm) + listOf(readerRow("readerFontSize"))
    val appearanceAdvanced =
        rows.appearanceAdvancedRows(settings, vm) +
            listOf(readerRow("animateImageTransitions"), readerRow("animateHidePosts"))
    val feedPrimary =
        rows.feedPrimaryRows(settings, vm) +
            listOf(readerRow("defaultCatalogSort"), readerRow("showPostAuthor"))
    val feedAdvanced = rows.feedAdvancedRows(settings, vm) + FEED_READER_ADVANCED_IDS.map(::readerRow)

    val threadsPrimary = rows.threadsPrimaryRows(settings, vm)
    val threadsAdvanced = rows.threadsAdvancedRows(settings.threadReading, vm)

    val gesturesPrimary =
        listOf(readerRow("swipeToReturn")) +
            rows.postSwipePrimaryRows(settings, vm) +
            rows.replySwipePrimaryRows(settings, vm)
    val gesturesAdvanced =
        listOf(readerRow("swipeToReturnDim"), readerRow("swipeToReturnSensitivity")) +
            rows.postSwipeAdvancedRows(settings, vm) +
            rows.replySwipeAdvancedRows(settings, vm)

    val mediaPrimary = rows.mediaPrimaryRows(settings, vm) + playbackRows
    val mediaAdvanced = emptyList<SettingItem>()

    val dataPrimary =
        listOf(readerRow("dataSavingMode"), readerRow("downloadOrganization")) +
            rows.dataPrimaryRows(settings, vm, imageCacheLabel, videoCacheLabel, clearArmed, mediaCacheLabel)
    val dataAdvanced = rows.mediaPreloadRows(settings, vm)

    val filtersPrimary = rows.filtersPrimaryRows(settings, vm) + rows.filterEditors(settings)
    val filtersAdvanced =
        listOf(
            readerRow("showImagePosts"),
            readerRow("showGifPosts"),
            readerRow("showAlbumPosts"),
            readerRow("showVideoPosts"),
            readerRow("showTextPosts"),
        )

    val navigationPrimary =
        rows.navigationPrimaryRows(settings, vm) +
            listOf(readerRow("confirmExit"), readerRow("showBottomNavLabels"))
    val navigationAdvanced =
        listOf(
            readerRow("expandedToolbar"),
            readerRow("toolbarQuickReturn"),
            readerRow("transparentStatusBar"),
        )

    val watchedPrimary = rows.watchedPrimaryRows(settings, vm)
    val watchedAdvanced = rows.watchedAdvancedRows(settings, vm) + listOf(readerRow("dimViewedImages"))

    val privacyPrimary = rows.privacyPrimaryRows(settings, dns, vm)
    val privacyAdvanced =
        rows.privacyAdvancedRows(settings, vm) +
            listOf(
                readerRow("hideNsfwInRecents"),
                readerRow("incognitoKeyboard"),
                readerRow("incognitoCustomTabs"),
            )

    val backupPrimary = rows.backupRows(strings)
    val backupAdvanced = listOf(rows.restoreAllDefaultsRow())

    val advancedPrimary = rows.advancedSectionRows(settings, vm, updateState, checkUpdatesOnLaunch)

    val sections =
        listOf(
            SettingsSectionSpec("appearance", "Appearance", appearancePrimary, appearanceAdvanced),
            SettingsSectionSpec("feed", "Feed and cards", feedPrimary, feedAdvanced),
            SettingsSectionSpec("threads", "Threads and replies", threadsPrimary, threadsAdvanced),
            SettingsSectionSpec("gestures", "Gestures", gesturesPrimary, gesturesAdvanced),
            SettingsSectionSpec("media", "Media and playback", mediaPrimary, mediaAdvanced),
            SettingsSectionSpec("data", "Data and speed", dataPrimary, dataAdvanced),
            SettingsSectionSpec("filters", "Filters and content", filtersPrimary, filtersAdvanced),
            SettingsSectionSpec("navigation", "Home, Saved and navigation", navigationPrimary, navigationAdvanced),
            SettingsSectionSpec("watched", "Watched and notifications", watchedPrimary, watchedAdvanced),
            SettingsSectionSpec("privacy", "Privacy and security", privacyPrimary, privacyAdvanced),
            SettingsSectionSpec("backup", "Backup and sync", backupPrimary, backupAdvanced),
            SettingsSectionSpec("advanced", "Advanced", advancedPrimary, emptyList()),
        )

    return SettingsModel(sections, rows.toggles.toMap(), rows.choices.toMap(), rows.texts.toMap())
}

internal data class SettingsSectionSpec(
    val id: String,
    val title: String,
    val rows: List<SettingItem>,
    val advancedRows: List<SettingItem> = emptyList(),
)

/**
 * Collects the rows and, as it goes, what each one does.
 */
@Suppress("LargeClass", "TooManyFunctions")
internal class Rows(
    private val strings: SettingsStrings,
) {
    val toggles = mutableMapOf<String, () -> Unit>()
    val choices = mutableMapOf<String, (Int) -> Unit>()
    val texts = mutableMapOf<String, (String) -> Unit>()

    fun appearancePrimaryRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> =
        listOf(
            themeModeRow(settings, vm),
            toggle(
                "sunsetSunriseTheme",
                "Sunset to sunrise",
                settings.sunsetSunriseTheme,
                vm::setSunsetSunriseTheme,
                "Switch between light and dark themes at sunrise and sunset",
            ),
            toggle(
                "amoled",
                strings.get(R.string.settings_true_black),
                settings.amoled,
                vm::setAmoled,
                "Use pure black backgrounds when dark mode is active",
            ),
            choice(
                "accentTheme",
                strings.get(R.string.settings_accent_theme),
                AccentTheme.entries,
                settings.accentTheme,
                Enum<*>::titleCase,
                vm::setAccentTheme,
                hint = "Choose Orbin's accent palette",
            ),
            choice(
                "accentStrength",
                "Accent strength",
                AccentStrength.entries,
                settings.accentStrength,
                AccentStrength::label,
                vm::setAccentStrength,
                hint = "Intensity of accent highlights across surfaces",
            ),
            action(
                CUSTOM_COLOR,
                "Custom color",
                settings.customColorArgb?.let(::hexColor) ?: OFF_LABEL,
                "Pick any accent color or choose from flat swatches",
            ),
            toggle(
                "roundedCorners",
                "Rounded corners",
                settings.roundedCorners,
                vm::setRoundedCorners,
                "Round card and media preview corners",
            ),
        )

    private fun themeModeRow(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): SettingItem {
        val night = settings.nightSchedule
        val themeOptions = listOf("Dark", "Light", "System", "Scheduled")
        val selectedThemeIndex =
            when {
                night.enabled -> THEME_SCHEDULED_INDEX
                settings.themeMode == AppThemeMode.DARK -> THEME_DARK_INDEX
                settings.themeMode == AppThemeMode.LIGHT -> THEME_LIGHT_INDEX
                else -> THEME_SYSTEM_INDEX
            }
        choices["themeMode"] = { index ->
            when (index) {
                THEME_DARK_INDEX -> {
                    vm.setNightSchedule(night.copy(enabled = false))
                    vm.setThemeMode(AppThemeMode.DARK)
                }
                THEME_LIGHT_INDEX -> {
                    vm.setNightSchedule(night.copy(enabled = false))
                    vm.setThemeMode(AppThemeMode.LIGHT)
                }
                THEME_SYSTEM_INDEX -> {
                    vm.setNightSchedule(night.copy(enabled = false))
                    vm.setThemeMode(AppThemeMode.SYSTEM)
                }
                THEME_SCHEDULED_INDEX -> vm.setNightSchedule(night.copy(enabled = true))
            }
        }
        return SettingItem(
            id = "themeMode",
            label = strings.get(R.string.settings_theme),
            value = themeOptions[selectedThemeIndex],
            kind = SettingKind.CHOICE,
            options = themeOptions,
            selected = selectedThemeIndex,
            hint = "Dark, Light, System, or Scheduled night mode",
        )
    }

    fun appearanceAdvancedRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> {
        val night = settings.nightSchedule
        val motionOptions = listOf(null, true, false)
        val motionLabels = mapOf(null to "System", true to "On", false to "Off")
        val dimPercent = (settings.dimOverlayLevel.coerceIn(0f, MAX_DIM_OVERLAY_LEVEL) * PERCENT_SCALE).toInt()
        val closestDim = DIM_LEVEL_PERCENTS.minByOrNull { abs(it - dimPercent) } ?: 0
        return listOf(
            toggle(
                "syncDynamicColor",
                "Material You dynamic color",
                settings.syncDynamicColor,
                vm::setSyncDynamicColor,
                "Extract Android 16+ wallpaper palette",
            ),
            choice(
                NIGHT_START,
                "Night starts",
                NightSchedule.CHOICES,
                night.startMinute,
                NightSchedule::label,
                { vm.setNightSchedule(night.copy(startMinute = it)) },
                hint = "Time when scheduled night mode turns on",
            ),
            choice(
                NIGHT_END,
                "Night ends",
                NightSchedule.CHOICES,
                night.endMinute,
                NightSchedule::label,
                { vm.setNightSchedule(night.copy(endMinute = it)) },
                hint = "Time when scheduled night mode turns off",
            ),
            choice(
                "dimOverlayLevel",
                "Dim overlay",
                DIM_LEVEL_PERCENTS,
                closestDim,
                { if (it == 0) OFF_LABEL else "$it%" },
                { percent -> vm.setDimOverlayLevel(percent / PERCENT_FLOAT_SCALE) },
                hint = "Darken the reader surface for low-light reading",
            ),
            choice(
                "reduceMotionOverride",
                "Reduce motion",
                motionOptions,
                settings.reduceMotionOverride,
                { motionLabels.getValue(it) },
                vm::setReduceMotionOverride,
                hint = "Override system reduced-motion setting",
            ),
            toggle(
                TINTED_MEDIA_BACKGROUND,
                "Tinted media background",
                settings.tintedMediaBackground,
                vm::setTintedMediaBackground,
                "Full-screen pictures sit on a dark shade of their own colors",
            ),
        ) + fontRows(settings, vm) + themeSharingRows(settings, vm)
    }

    private fun fontRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> {
        val fonts = settings.readerFonts
        val fontChoice = {
            id: String,
            label: String,
            hint: String,
            value: ReaderFont,
            save: (ReaderFont) -> ReaderFonts,
            ->
            choice(id, label, ReaderFont.entries, value, ReaderFont::label, { vm.setReaderFonts(save(it)) }, hint)
        }
        return listOf(
            fontChoice(TITLE_FONT, "Title font", "Typeface for thread subjects and headings", fonts.titles) {
                fonts.copy(titles = it)
            },
            fontChoice(BODY_FONT, "Body text font", "Typeface for post body text", fonts.body) {
                fonts.copy(body = it)
            },
            fontChoice(REPLY_FONT, "Reply font", "Typeface for thread replies", fonts.replies) {
                fonts.copy(replies = it)
            },
        )
    }

    private fun themeSharingRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> {
        val saved = ThemeSharing.saved(settings.savedThemes)
        return buildList {
            add(
                text(
                    SAVE_THEME,
                    "Save this theme",
                    "Name it, then tap Done",
                    vm::saveCurrentTheme,
                    "Save your current look locally",
                ),
            )
            if (saved.isNotEmpty()) {
                add(
                    choice(
                        APPLY_THEME,
                        "Saved themes",
                        saved,
                        null,
                        { it.name },
                        vm::applySavedTheme,
                        "Apply a previously saved theme",
                    ),
                )
                add(
                    choice(
                        REMOVE_THEME,
                        "Remove a saved theme",
                        saved,
                        null,
                        { it.name },
                        vm::removeSavedTheme,
                        "Delete a saved theme from this device",
                    ),
                )
            }
            add(action(SHARE_THEME, "Share this theme", "Share", "Sends the theme as text you can paste back"))
            add(
                text(
                    IMPORT_THEME,
                    "Import a theme",
                    "Paste a shared theme here",
                    vm::importTheme,
                    "Paste exported theme JSON to apply it",
                ),
            )
        }
    }

    fun feedPrimaryRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> {
        val closestSpeed =
            SNAP_SPEED_OPTIONS.minByOrNull { abs(it - settings.snapAnimationSpeed) } ?: DEFAULT_SNAP_SPEED
        val closestShare =
            CARD_SHARE_OPTIONS.minByOrNull { abs(it - settings.cardImageSharePercent) }
                ?: com.orbin.core.model.DEFAULT_CARD_IMAGE_SHARE_PERCENT
        return listOf(
            choice(
                "catalogMode",
                strings.get(R.string.settings_catalog_view),
                CatalogMode.entries,
                settings.catalogMode,
                CatalogMode::label,
                vm::setCatalogMode,
                hint = "Default catalog presentation (List, Grid, or Card)",
            ),
            choice(
                "syncViewMode",
                "Feed layout",
                SyncViewMode.entries,
                settings.syncViewMode,
                { it.label },
                vm::setSyncViewMode,
                hint = "Choose how posts are laid out in feeds",
            ),
            toggle(
                SNAP_TO_CARDS,
                "Snap to cards",
                settings.snapToCards,
                vm::setSnapToCards,
                "Snap feed scrolling cleanly to card boundaries",
            ),
            toggle(
                FLING_SKIPS_CARDS,
                "Fling skips cards",
                settings.flingSkipsCards,
                vm::setFlingSkipsCards,
                "Allow a fast fling to advance past multiple cards",
            ),
            choice(
                SNAP_ANIMATION_SPEED,
                "Snap animation speed",
                SNAP_SPEED_OPTIONS,
                closestSpeed,
                { "${it}x" },
                vm::setSnapAnimationSpeed,
                hint = "Speed multiplier for card-snap animations",
            ),
            choice(
                "stickyThreadsMode",
                "Pinned threads",
                StickyThreadsMode.entries,
                settings.stickyThreadsMode,
                StickyThreadsMode::label,
                vm::setStickyThreadsMode,
                hint = "How pinned board threads appear in catalogs",
            ),
            choice(
                "cardImageSharePercent",
                "Card image height",
                CARD_SHARE_OPTIONS,
                closestShare,
                { "$it%" },
                vm::setCardImageSharePercent,
                hint = "Share of card height used by media previews",
            ),
        )
    }

    fun feedAdvancedRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> =
        listOf(
            toggle(
                "showStickyThreads",
                strings.get(R.string.settings_sticky),
                settings.showStickyThreads,
                vm::setShowStickyThreads,
                "Include pinned threads at the top of catalogs",
            ),
        )

    fun threadsPrimaryRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> =
        listOf(
            choice(
                "threadLayout",
                strings.get(R.string.settings_thread_layout),
                ThreadLayout.entries,
                settings.threadLayout,
                Enum<*>::titleCase,
                vm::setThreadLayout,
                hint = "Nested replies or flat chronological stream",
            ),
            choice(
                "autoCollapseDepth",
                "Auto-collapse depth",
                AUTO_COLLAPSE_OPTIONS,
                AUTO_COLLAPSE_OPTIONS.minByOrNull { abs(it - settings.autoCollapseDepth) } ?: 0,
                { if (it == 0) OFF_LABEL else "Depth $it" },
                vm::setAutoCollapseDepth,
                hint = "Collapse reply branches deeper than this level",
            ),
            toggle(
                "autoScrollToLastSeen",
                strings.get(R.string.settings_last_seen),
                settings.autoScrollToLastSeen,
                vm::setAutoScrollToLastSeen,
                "Resume threads at the last post you read",
            ),
            toggle(
                "openThreadComments",
                "Open comments from chat button",
                settings.openThreadComments,
                vm::setOpenThreadComments,
                "Off opens thread videos; on opens comments",
            ),
        )

    fun threadsAdvancedRows(
        reading: ThreadReadingSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> {
        val save = { next: ThreadReadingSettings -> vm.setThreadReadingSettings(next) }
        return listOf(
            toggle(
                HIGHLIGHT_NEW_REPLIES,
                "Highlight new replies",
                reading.highlightNewReplies,
                { save(reading.copy(highlightNewReplies = it)) },
                "Mark replies posted since your last visit with a dot",
            ),
            toggle(
                NEW_REPLY_BACKGROUND,
                "Tint new replies",
                reading.newReplyBackground,
                { save(reading.copy(newReplyBackground = it)) },
                "Also shade the background of new replies",
            ),
            toggle(
                MARK_OP_REPLIES,
                "Mark the OP's replies",
                reading.markOpReplies,
                { save(reading.copy(markOpReplies = it)) },
                "Show the OP badge on replies by the original poster",
            ),
            toggle(
                COLORFUL_INDENTS,
                "Colored indents",
                reading.colorfulIndents,
                { save(reading.copy(colorfulIndents = it)) },
                "Give each reply depth its own line color",
            ),
            toggle(
                QUOTE_PREVIEWS,
                "Preview quotes",
                reading.quotePreviews,
                { save(reading.copy(quotePreviews = it)) },
                "Tapping a quote shows that post first, with Go to post",
            ),
            toggle(
                VOLUME_KEY_NAVIGATION,
                "Volume keys move between posts",
                reading.volumeKeyNavigation,
                { save(reading.copy(volumeKeyNavigation = it)) },
                "Volume down goes to next post and up to previous post",
            ),
            choice(
                LIVE_REFRESH,
                "Live refresh",
                LiveRefreshInterval.entries,
                reading.liveRefresh,
                { it.label },
                { save(reading.copy(liveRefresh = it)) },
                "How often an open thread checks for new replies",
            ),
        )
    }

    fun postSwipePrimaryRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> {
        val swipes = settings.swipeSettings
        val sequential = swipes.posts.sequential
        val save = { next: SequentialSwipeSet ->
            vm.setSwipeSettings(swipes.withSurface(SwipeTarget.POST, swipes.posts.copy(sequential = next)))
        }
        return listOf(
            toggle(
                POST_SWIPE_ENABLED,
                "Post swipe actions",
                sequential.enabled,
                { on -> save(sequential.copy(enabled = on)) },
                "Swipe a post right to step through up to three actions",
            ),
            toggle(
                SWIPE_TO_HIDE_POSTS,
                "Swipe left to hide",
                swipes.swipeToHidePosts,
                { on -> vm.setSwipeSettings(swipes.copy(swipeToHidePosts = on)) },
                "Swipe left on a feed post to hide it",
            ),
        )
    }

    fun postSwipeAdvancedRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> {
        val swipes = settings.swipeSettings
        val sequential = swipes.posts.sequential
        val save = { next: SequentialSwipeSet ->
            vm.setSwipeSettings(swipes.withSurface(SwipeTarget.POST, swipes.posts.copy(sequential = next)))
        }
        val slots =
            (0 until SequentialSwipeSet.MAX_ACTIONS).map { slot ->
                choice(
                    POST_SWIPE_SLOT_IDS[slot],
                    POST_SWIPE_SLOT_LABELS[slot],
                    listOf(SwipeAction.NONE) + SEQUENTIAL_POST_SWIPE_ACTIONS,
                    sequential.actions.getOrNull(slot) ?: SwipeAction.NONE,
                    { it.label },
                    { action -> save(sequential.copy(actions = sequential.actions.withSlot(slot, action))) },
                    hint = "Action triggered at post swipe step ${slot + 1}",
                )
            }
        return slots +
            toggle(
                POST_SWIPE_VIBRATE,
                "Vibrate on each action",
                sequential.vibrate,
                { on -> save(sequential.copy(vibrate = on)) },
                "Vibrate lightly as you cross each post swipe step",
            )
    }

    fun replySwipePrimaryRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> {
        val swipes = settings.swipeSettings
        val sequential = swipes.replies.sequential
        val save = { next: SequentialSwipeSet ->
            vm.setSwipeSettings(swipes.withSurface(SwipeTarget.REPLY, swipes.replies.copy(sequential = next)))
        }
        return listOf(
            toggle(
                REPLY_SWIPE_ENABLED,
                "Reply swipe actions",
                sequential.enabled,
                { on -> save(sequential.copy(enabled = on)) },
                "Swipe a reply right to step through up to three actions",
            ),
        )
    }

    fun replySwipeAdvancedRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> {
        val swipes = settings.swipeSettings
        val sequential = swipes.replies.sequential
        val save = { next: SequentialSwipeSet ->
            vm.setSwipeSettings(swipes.withSurface(SwipeTarget.REPLY, swipes.replies.copy(sequential = next)))
        }
        val slots =
            REPLY_SWIPE_SLOT_IDS.mapIndexed { slot, id ->
                choice(
                    id,
                    REPLY_SWIPE_SLOT_LABELS[slot],
                    listOf(SwipeAction.NONE) + SEQUENTIAL_REPLY_SWIPE_ACTIONS,
                    sequential.actions.getOrNull(slot) ?: SwipeAction.NONE,
                    { it.label },
                    { action -> save(sequential.copy(actions = sequential.actions.withSlot(slot, action))) },
                    hint = "Action triggered at reply swipe step ${slot + 1}",
                )
            }
        return slots +
            toggle(
                REPLY_SWIPE_VIBRATE,
                "Vibrate on each reply action",
                sequential.vibrate,
                { on -> save(sequential.copy(vibrate = on)) },
                "Vibrate lightly as you cross each reply swipe step",
            )
    }

    fun mediaPrimaryRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> =
        listOf(
            choice(
                CARD_AUTOPLAY,
                "Autoplay in cards",
                CardAutoplayMode.entries,
                settings.cardAutoplay,
                { it.label },
                vm::setCardAutoplay,
                hint = "The card in view plays its video or GIF muted",
            ),
            toggle(
                PEEK_MEDIA_ON_LONG_PRESS,
                "Peek media",
                settings.peekMediaOnLongPress,
                vm::setPeekMediaOnLongPress,
                "Hold a post's picture to see it large; let go to close it",
            ),
            choice(
                "sharpPreviews",
                strings.get(R.string.settings_sharp_previews),
                SharpPreviewsMode.entries,
                settings.sharpPreviews,
                SharpPreviewsMode::label,
                vm::setSharpPreviews,
                hint = strings.get(R.string.settings_sharp_previews_hint),
            ),
            toggle(
                "fullscreenAutoAdvance",
                strings.get(R.string.settings_auto_advance),
                settings.fullscreenAutoAdvance,
                vm::setFullscreenAutoAdvance,
                "Advance to the next item when a video finishes",
            ),
        )

    fun mediaPreloadRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> {
        val preload = settings.mediaPreload
        return listOf(
            choice(
                PRELOAD_THUMBNAILS,
                "Preload thumbnails",
                SharpPreviewsMode.entries,
                preload.thumbnails,
                SharpPreviewsMode::label,
                { vm.setMediaPreload(preload.copy(thumbnails = it)) },
                hint = "Thumbnails of the files either side of the one you are viewing",
            ),
            choice(
                PRELOAD_IMAGES,
                "Preload images",
                SharpPreviewsMode.entries,
                preload.images,
                SharpPreviewsMode::label,
                { vm.setMediaPreload(preload.copy(images = it)) },
                hint = "Full pictures either side, so swiping to them is instant",
            ),
            choice(
                PRELOAD_CLIPS,
                "Preload clips",
                SharpPreviewsMode.entries,
                preload.clips,
                SharpPreviewsMode::label,
                { vm.setMediaPreload(preload.copy(clips = it)) },
                hint = "The start of the next video, when Preload next clip is on",
            ),
        )
    }

    fun dataPrimaryRows(
        settings: AppSettings,
        vm: SettingsViewModel,
        imageCacheLabel: String,
        videoCacheLabel: String,
        clearArmed: Boolean,
        mediaCacheLabel: String,
    ): List<SettingItem> =
        listOf(
            choice(
                "videoCacheLimit",
                strings.get(R.string.settings_video_cache_limit),
                VIDEO_CACHE_MEGABYTE_OPTIONS,
                settings.videoCacheMegabytes,
                ::formatCacheLimitMb,
                vm::setVideoCacheMegabytes,
                hint = "Maximum disk space used for streaming video cache",
            ),
            action(
                "clearMediaCache",
                strings.get(R.string.settings_clear_media_cache),
                mediaCacheLabel,
                strings.get(R.string.settings_clear_media_cache_hint),
                destructive = true,
            ),
            action(
                "clearImageCache",
                strings.get(R.string.settings_clear_image_cache),
                imageCacheLabel,
                "Remove cached thumbnail and preview images",
                destructive = true,
            ),
            action(
                "clearVideoCache",
                strings.get(R.string.settings_clear_video_cache),
                videoCacheLabel,
                "Remove cached streaming video segments",
                destructive = true,
            ),
            action(
                "clearActivity",
                strings.get(R.string.settings_clear_activity),
                strings.get(
                    if (clearArmed) R.string.settings_clear_activity_armed else R.string.settings_clear_activity_action,
                ),
                strings.get(R.string.settings_clear_activity_hint),
                destructive = true,
            ),
        )

    fun filtersPrimaryRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> =
        listOf(
            choice(
                "nsfwMode",
                "NSFW media",
                NsfwMode.entries,
                settings.nsfwMode,
                NsfwMode::label,
                vm::setNsfwMode,
                hint = "How NSFW threads and media are handled in feeds",
            ),
            toggle(
                "coverNsfwMedia",
                strings.get(R.string.settings_cover_nsfw),
                settings.coverNsfwMedia,
                vm::setCoverNsfwMedia,
                "Blur NSFW previews until tapped",
            ),
            toggle(
                "coverViolent",
                strings.get(R.string.settings_cover_violent),
                settings.coverViolentMedia,
                vm::setCoverViolentMedia,
                "Blur previews on posts labelled as violent",
            ),
        )

    fun filterEditors(settings: AppSettings): List<SettingItem> =
        listOf(
            SettingItem(
                id = "hiddenThreadPatterns",
                label = strings.get(R.string.settings_hidden_threads),
                value = settings.hiddenThreadPatterns.size.toString(),
                kind = SettingKind.TEXT,
                hint = "Hide threads matching keywords or regular expressions",
                filterRules = settings.hiddenThreadPatterns.map { SettingFilterRule(pattern = it) },
            ),
            SettingItem(
                id = "postFilterRules",
                label = strings.get(R.string.settings_hidden_posts),
                value = settings.postFilterRules.size.toString(),
                kind = SettingKind.TEXT,
                hint = "Hide or highlight posts by text, name, tripcode, or country",
                filterRules =
                    settings.postFilterRules.map {
                        SettingFilterRule(it.kind.name, it.pattern, it.regex, it.action.name)
                    },
            ),
        )

    fun navigationPrimaryRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> =
        listOf(
            choice(
                "syncNavigationStyle",
                "Navigation style",
                SyncNavigationStyle.entries,
                settings.syncNavigationStyle,
                { it.label },
                vm::setSyncNavigationStyle,
                hint = "Choose between bottom navigation bar and drawer",
            ),
            toggle(
                "showSavedMediaTab",
                strings.get(R.string.settings_saved_tab),
                settings.showSavedMediaTab,
                vm::setShowSavedMediaTab,
                "Show the Downloads tab inside Saved",
            ),
            toggle(
                "collectionNewestFirst",
                "Newest saved items first",
                settings.collectionNewestFirst,
                vm::setCollectionNewestFirst,
                "Order Saved collections with most recent additions first",
            ),
            toggle(
                HIDE_BARS_ON_SCROLL,
                "Hide bars while scrolling",
                settings.hideBarsOnScroll,
                vm::setHideBarsOnScroll,
                "Toolbar and bottom bar slide away as you scroll down",
            ),
            toggle(
                BACK_OPENS_DRAWER,
                "Back opens the drawer",
                settings.backOpensDrawer,
                vm::setBackOpensDrawer,
                "On Home, Back shows your boards instead of leaving the app",
            ),
        )

    fun watchedPrimaryRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> =
        listOf(
            choice(
                "watchedArchiveDays",
                "Watched archive retention",
                WATCHED_ARCHIVE_DAY_OPTIONS,
                WATCHED_ARCHIVE_DAY_OPTIONS.minByOrNull { abs(it - settings.watchedArchiveDays) }
                    ?: com.orbin.core.model.DEFAULT_WATCHED_ARCHIVE_DAYS,
                { "$it days" },
                vm::setWatchedArchiveDays,
                hint = "How long watched threads stay archived locally",
            ),
            choice(
                "historyRetentionDays",
                "History retention",
                HISTORY_RETENTION_DAY_OPTIONS,
                HISTORY_RETENTION_DAY_OPTIONS.minByOrNull { abs(it - settings.historyRetentionDays) }
                    ?: com.orbin.core.model.DEFAULT_HISTORY_RETENTION_DAYS,
                { "$it days" },
                vm::setHistoryRetentionDays,
                hint = "How long browsing history entries are kept",
            ),
            toggle(
                "saveBrowsingHistory",
                strings.get(R.string.settings_save_browsing_history),
                settings.saveBrowsingHistory,
                vm::setSaveBrowsingHistory,
                strings.get(R.string.settings_save_browsing_history_hint),
            ),
            toggle(
                "saveSearchHistory",
                strings.get(R.string.settings_save_search_history),
                settings.saveSearchHistory,
                vm::setSaveSearchHistory,
                strings.get(R.string.settings_save_search_history_hint),
            ),
        )

    fun watchedAdvancedRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> =
        listOf(
            toggle(
                "historySessionOnly",
                strings.get(R.string.settings_session_history),
                settings.historySessionOnly,
                vm::setHistorySessionOnly,
                strings.get(R.string.settings_session_history_hint),
            ),
            toggle(
                MARK_READ_ON_SCROLL,
                "Mark read on scroll",
                settings.markReadOnScroll,
                vm::setMarkReadOnScroll,
                "Threads you scroll past count as read while history is saved",
            ),
        )

    fun privacyPrimaryRows(
        settings: AppSettings,
        dns: DnsRowState,
        vm: SettingsViewModel,
    ): List<SettingItem> =
        listOf(
            toggle(
                "biometric",
                strings.get(R.string.settings_app_lock),
                settings.biometricLockEnabled,
                vm::setBiometricLock,
                "Require device authentication when opening Orbin",
            ),
            toggle(
                "screenPrivacy",
                strings.get(R.string.settings_screen_privacy),
                settings.screenPrivacyEnabled,
                vm::setScreenPrivacy,
                strings.get(R.string.settings_screen_privacy_hint),
            ),
            choice(
                "dohProvider",
                strings.get(R.string.settings_doh_provider),
                DohProvider.entries,
                settings.dohProvider,
                DohProvider::label,
                vm::setDohProvider,
                hint = "DNS-over-HTTPS resolver used for all app requests",
            ),
            strictDns(dns, vm),
            toggle(
                "openLinksInApp",
                strings.get(R.string.settings_open_links_in_app),
                settings.openLinksInApp,
                vm::setOpenLinksInApp,
                strings.get(R.string.settings_open_links_in_app_hint),
            ),
        )

    fun privacyAdvancedRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> =
        listOf(
            toggle(
                "privateSavedFiles",
                strings.get(R.string.settings_private_files),
                settings.privateSavedFiles,
                vm::setPrivateSavedFiles,
                strings.get(R.string.settings_private_files_hint),
            ),
            toggle(
                "askBeforePhotos",
                strings.get(R.string.settings_ask_photos),
                settings.askBeforePhotos,
                vm::setAskBeforePhotos,
                strings.get(R.string.settings_ask_photos_hint),
            ),
        )

    fun backupRows(strings: SettingsStrings): List<SettingItem> =
        listOf(
            action(
                "exportBackup",
                strings.get(R.string.settings_export),
                strings.get(R.string.settings_export_action),
                "Export all settings, boards, bookmarks, history, and board overrides",
            ),
            action(
                "importBackup",
                strings.get(R.string.settings_import),
                strings.get(R.string.settings_import_action),
                "Import settings, collections, and per-board overrides from a backup",
            ),
        )

    fun restoreAllDefaultsRow(): SettingItem =
        action(
            "restoreAllDefaults",
            "Restore all defaults",
            "Reset",
            "Reset every setting across all sections to factory defaults",
            destructive = true,
        )

    fun advancedSectionRows(
        settings: AppSettings,
        vm: SettingsViewModel,
        updateState: String,
        checkUpdatesOnLaunch: Boolean,
    ): List<SettingItem> =
        listOf(
            toggle(
                "developerOverlay",
                "Developer overlay",
                settings.developerOverlay,
                vm::setDeveloperOverlay,
                "Show frame timing and diagnostics overlay",
            ),
            toggle(
                "deepMediaScan",
                "Deep media scan",
                settings.deepMediaScan,
                vm::setDeepMediaScan,
                "Fetch reply media across catalog sweeps (slow, one request per thread)",
            ),
            toggle(
                "updateOnLaunch",
                strings.get(R.string.settings_update_on_launch),
                checkUpdatesOnLaunch,
                vm::setCheckUpdatesOnLaunch,
                "Check for new Orbin releases when the app opens",
            ),
            action(
                "checkUpdates",
                strings.get(R.string.settings_check_updates),
                updateState,
                "Check GitHub releases for a newer version of Orbin",
            ),
        )

    fun text(
        id: String,
        label: String,
        placeholder: String,
        onCommit: (String) -> Unit,
        hint: String? = null,
    ): SettingItem {
        texts[id] = { value -> if (value.isNotBlank()) onCommit(value) }
        return SettingItem(id = id, label = label, value = placeholder, kind = SettingKind.TEXT, hint = hint)
    }

    fun toggle(
        id: String,
        label: String,
        value: Boolean,
        onChange: (Boolean) -> Unit,
        hint: String? = null,
    ): SettingItem {
        toggles[id] = { onChange(!value) }
        return SettingItem(
            id = id,
            label = label,
            value = if (value) ON_LABEL else OFF_LABEL,
            kind = SettingKind.TOGGLE,
            hint = hint,
            checked = value,
        )
    }

    fun strictDns(
        dns: DnsRowState,
        vm: SettingsViewModel,
    ): SettingItem =
        toggle(
            "strictDns",
            strings.get(R.string.settings_strict_dns),
            dns.strict,
            vm::setStrictDns,
            hint =
                strings.get(
                    when {
                        dns.strict -> R.string.settings_strict_dns_hint_on
                        dns.fallbackActive -> R.string.settings_strict_dns_hint_fallback
                        else -> R.string.settings_strict_dns_hint_off
                    },
                ),
        )

    fun <T> choice(
        id: String,
        label: String,
        values: List<T>,
        selected: T?,
        text: (T) -> String,
        onChange: (T) -> Unit,
        hint: String? = null,
    ): SettingItem {
        choices[id] = { index -> values.getOrNull(index)?.let(onChange) }
        return SettingItem(
            id = id,
            label = label,
            value = selected?.let(text) ?: values.size.toString(),
            kind = SettingKind.CHOICE,
            options = values.map(text),
            selected = selected?.let(values::indexOf) ?: -1,
            hint = hint,
        )
    }

    fun action(
        id: String,
        label: String,
        value: String,
        hint: String? = null,
        destructive: Boolean = false,
    ): SettingItem = SettingItem(id, label, value, SettingKind.ACTION, hint = hint, destructive = destructive)
}

/** Searches sections, labels, hints, options, and synonyms across regular and advanced rows. */
internal fun filterPowerUserSections(
    sections: List<SettingsSectionSpec>,
    query: String,
): List<SettingsSectionSpec> {
    val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return sections
    return sections.mapNotNull { section ->
        val sectionSynonyms = sectionSynonyms(section.id, section.title)
        val matchesItem: (SettingItem) -> Boolean = { item ->
            val searchable =
                listOf(section.title, item.label, item.hint.orEmpty())
                    .plus(if (item.secret) emptyList() else item.options + item.value)
                    .plus(sectionSynonyms)
                    .plus(itemSynonyms(item.id))
            words.all { word -> searchable.any { it.contains(word, ignoreCase = true) } }
        }
        val matchedRows = section.rows.filter(matchesItem)
        val matchedAdvanced = section.advancedRows.filter(matchesItem)
        if (matchedRows.isEmpty() && matchedAdvanced.isEmpty()) {
            null
        } else {
            section.copy(rows = matchedRows, advancedRows = matchedAdvanced)
        }
    }
}

private fun sectionSynonyms(
    id: String,
    title: String,
): List<String> =
    when (id) {
        "appearance" ->
            listOf(
                "dark",
                "night",
                "amoled",
                "oled",
                "black",
                "color",
                "palette",
                "font",
                "typography",
                "light",
                "sunset",
                "sunrise",
                "theme",
            )
        "feed" ->
            listOf(
                "snap",
                "card",
                "cards",
                "grid",
                "compact",
                "columns",
                "layout",
                "catalog",
                "board",
                "fling",
                "sticky",
                "pinned",
            )
        "threads" ->
            listOf("thread", "reply", "replies", "comment", "comments", "quote", "indent", "op", "collapse")
        "gestures" ->
            listOf("gesture", "gestures", "swipe", "haptic", "vibrate")
        "media" ->
            listOf("video", "audio", "sound", "mute", "autoplay", "loop", "gif", "playback", "player", "peek")
        "data" ->
            listOf("data", "speed", "cache", "storage", "preload", "bandwidth", "saver", "clear", "download")
        "filters" ->
            listOf("filter", "hide", "nsfw", "spoiler", "regex", "violent", "content")
        "navigation" ->
            listOf("home", "saved", "tab", "tabs", "bar", "drawer", "navigation", "toolbar")
        "watched" ->
            listOf("watched", "watch", "notification", "notifications", "history", "read", "archive", "retention")
        "privacy" ->
            listOf("dns", "doh", "lock", "biometric", "incognito", "shield", "recents", "security", "links")
        "backup" ->
            listOf("export", "import", "backup", "restore", "sync", "json", "defaults", "override")
        "advanced" ->
            listOf("advanced", "update", "updates", "version", "debug", "developer", "overlay", "scan")
        else -> listOf(title)
    }

private fun itemSynonyms(id: String): List<String> =
    when (id) {
        "themeMode", "sunsetSunriseTheme", "accentTheme", "accentStrength", "amoled", "nightStart", "nightEnd" ->
            listOf("dark", "night", "amoled", "oled", "theme", "appearance", "sunset", "sunrise", "scheduled")
        SNAP_TO_CARDS, FLING_SKIPS_CARDS, SNAP_ANIMATION_SPEED, "catalogMode", "syncViewMode" ->
            listOf("snap", "fling", "card", "grid", "columns", "feed", "speed")
        "dohProvider", "strictDns" ->
            listOf("dns", "doh", "privacy", "security")
        "exportBackup", "importBackup", "restoreAllDefaults" ->
            listOf("export", "import", "backup", "restore", "reset", "defaults")
        else -> emptyList()
    }

private val FEED_READER_ADVANCED_IDS =
    listOf(
        "showFeedScrollbar",
        "showNewReplyCount",
        "showPageDividers",
        "longPressSelectsText",
        "layout_columnsPortrait",
        "layout_columnsLandscape",
        "unfoldedFeedColumns",
        "tabletFeedColumns",
        "layout_imageAboveTitle",
        "layout_fullWidth",
        "layout_singleLineTitles",
        "layout_thumbnailAlignRight",
        "layout_typeIndicators",
        "layout_showSaveButton",
        "layout_showHideButton",
        "layout_showShareButton",
        "layout_hideAllButtons",
        "layout_thickDivider",
        "layout_textPreviewBorder",
    )

private const val MEGABYTES_PER_GIGABYTE = 1024
private const val THEME_DARK_INDEX = 0
private const val THEME_LIGHT_INDEX = 1
private const val THEME_SYSTEM_INDEX = 2
private const val THEME_SCHEDULED_INDEX = 3
private const val PERCENT_SCALE = 100
private const val PERCENT_FLOAT_SCALE = 100f
private const val DEFAULT_SNAP_SPEED = 1.0f
private val DIM_LEVEL_PERCENTS = listOf(0, 15, 30, 45, 60)
private val SNAP_SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
private val CARD_SHARE_OPTIONS = listOf(30, 40, 50, 55, 65, 80)
private val AUTO_COLLAPSE_OPTIONS = listOf(0, 2, 3, 4, 5, 6, 8)
private val WATCHED_ARCHIVE_DAY_OPTIONS = listOf(3, 7, 14, 30, 90)
private val HISTORY_RETENTION_DAY_OPTIONS = listOf(7, 14, 30, 90, 365)

private fun formatCacheLimitMb(megabytes: Int): String =
    if (megabytes >= MEGABYTES_PER_GIGABYTE && megabytes % MEGABYTES_PER_GIGABYTE == 0) {
        "${megabytes / MEGABYTES_PER_GIGABYTE} GB"
    } else {
        "$megabytes MB"
    }

/**
 * The sections and rows, plus what each one does.
 */
internal class SettingsModel(
    val sections: List<SettingsSectionSpec>,
    private val toggles: Map<String, () -> Unit>,
    private val choices: Map<String, (Int) -> Unit>,
    private val texts: Map<String, (String) -> Unit>,
) {
    val groups: List<Pair<String, List<SettingItem>>>
        get() = sections.map { it.title to (it.rows + it.advancedRows) }

    val count: Int get() = groups.sumOf { it.second.size }

    fun toggle(id: String) = toggles[id]?.invoke()

    fun choose(
        id: String,
        index: Int,
    ) = choices[id]?.invoke(index)

    fun commit(
        id: String,
        value: String,
    ) = texts[id]?.invoke(value.trim())
}

private fun Enum<*>.titleCase(): String = name.lowercase().replace('_', ' ').replaceFirstChar(Char::uppercase)

/** The strict encrypted DNS row's inputs: the reader's choice, and whether a fallback is happening. */
internal data class DnsRowState(
    val strict: Boolean = false,
    val fallbackActive: Boolean = false,
)

private const val SNAP_TO_CARDS = "snap_to_cards"
private const val FLING_SKIPS_CARDS = "fling_skips_cards"
private const val SNAP_ANIMATION_SPEED = "snap_animation_speed"
private const val HIDE_BARS_ON_SCROLL = "hideBarsOnScroll"
private const val TINTED_MEDIA_BACKGROUND = "tintedMediaBackground"
private const val PRELOAD_THUMBNAILS = "preloadThumbnails"
private const val PRELOAD_IMAGES = "preloadImages"
private const val PRELOAD_CLIPS = "preloadClips"
private const val NIGHT_START = "nightStart"
private const val NIGHT_END = "nightEnd"
internal const val CUSTOM_COLOR = "customColor"
private const val TITLE_FONT = "titleFont"
private const val BODY_FONT = "bodyFont"
private const val REPLY_FONT = "replyFont"
private const val SAVE_THEME = "saveTheme"
private const val APPLY_THEME = "applySavedTheme"
private const val REMOVE_THEME = "removeSavedTheme"
internal const val SHARE_THEME = "shareTheme"
private const val IMPORT_THEME = "importTheme"

/** 0xFF2E7D32 -> "#2E7D32". */
internal fun hexColor(argb: Long): String =
    "#" + (argb and RGB_MASK).toString(HEX_RADIX).uppercase().padStart(RGB_DIGITS, '0')

private const val RGB_MASK = 0xFFFFFFL
private const val HEX_RADIX = 16
private const val RGB_DIGITS = 6
private const val BACK_OPENS_DRAWER = "backOpensDrawer"
private const val MARK_READ_ON_SCROLL = "markReadOnScroll"
private const val PEEK_MEDIA_ON_LONG_PRESS = "peekMediaOnLongPress"
private const val CARD_AUTOPLAY = "cardAutoplay"
private const val POST_SWIPE_ENABLED = "postSwipeEnabled"
private const val POST_SWIPE_VIBRATE = "postSwipeVibrate"
private const val SWIPE_TO_HIDE_POSTS = "swipeToHidePosts"
private val POST_SWIPE_SLOT_IDS = listOf("postSwipeAction1", "postSwipeAction2", "postSwipeAction3")
private val POST_SWIPE_SLOT_LABELS = listOf("First swipe action", "Second swipe action", "Third swipe action")

/**
 * [this] with [slot] set to [action], keeping the order of the others.
 */
internal fun List<SwipeAction>.withSlot(
    slot: Int,
    action: SwipeAction,
): List<SwipeAction> {
    val padded = toMutableList()
    while (padded.size <= slot) padded += SwipeAction.NONE
    padded[slot] = action
    return padded.filter { it != SwipeAction.NONE }
}

private const val REPLY_SWIPE_ENABLED = "replySwipeEnabled"
private const val REPLY_SWIPE_VIBRATE = "replySwipeVibrate"
private const val REPLY_SWIPE_ACTION_1 = "replySwipeAction1"
private const val REPLY_SWIPE_ACTION_2 = "replySwipeAction2"
private const val REPLY_SWIPE_ACTION_3 = "replySwipeAction3"
private val REPLY_SWIPE_SLOT_IDS = listOf(REPLY_SWIPE_ACTION_1, REPLY_SWIPE_ACTION_2, REPLY_SWIPE_ACTION_3)
private val REPLY_SWIPE_SLOT_LABELS =
    listOf("First reply swipe action", "Second reply swipe action", "Third reply swipe action")
private const val HIGHLIGHT_NEW_REPLIES = "highlightNewReplies"
private const val NEW_REPLY_BACKGROUND = "newReplyBackground"
private const val MARK_OP_REPLIES = "markOpReplies"
private const val COLORFUL_INDENTS = "colorfulIndents"
private const val QUOTE_PREVIEWS = "quotePreviews"
private const val VOLUME_KEY_NAVIGATION = "volumeKeyNavigation"
private const val LIVE_REFRESH = "liveRefresh"
