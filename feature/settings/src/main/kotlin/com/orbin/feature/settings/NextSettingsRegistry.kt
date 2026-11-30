package com.orbin.feature.settings

import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.DohProvider
import com.orbin.core.model.LiveRefreshInterval
import com.orbin.core.model.NightSchedule
import com.orbin.core.model.ReaderFont
import com.orbin.core.model.ReaderFonts
import com.orbin.core.model.SEQUENTIAL_REPLY_SWIPE_ACTIONS
import com.orbin.core.model.SequentialSwipeSet
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.SwipeAction
import com.orbin.core.model.SwipeTarget
import com.orbin.core.model.ThreadLayout
import com.orbin.core.model.ThreadReadingSettings
import com.orbin.core.model.VIDEO_CACHE_MEGABYTE_OPTIONS
import com.orbin.uinext.screens.OFF_LABEL
import com.orbin.uinext.screens.ON_LABEL
import com.orbin.uinext.screens.SettingFilterRule
import com.orbin.uinext.screens.SettingItem
import com.orbin.uinext.screens.SettingKind

/**
 * Searchable, in-place settings grouped by the reader's task.
 *
 * Rows are built from [AppSettings], so the displayed value and its setter stay together.
 * Appearance comes first; privacy, local data and updates have their own named sections.
 */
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
): SettingsModel {
    val rows = Rows(strings)
    val preferences =
        rows.preferences(settings, vm, checkUpdatesOnLaunch) +
            rows.appearanceExtras(settings, vm) + rows.privacyExtras(settings, vm) +
            rows.historyAndMediaExtras(settings, vm) + rows.readingExtras(settings, vm) +
            rows.filterEditors(settings) + rows.strictDns(dns, vm)
    val data = rows.data(settings, vm, updateState, imageCacheLabel, videoCacheLabel, clearArmed, mediaCacheLabel)
    val androidGroups = rows.androidReaderGroups(settings, vm)
    val appearanceIds =
        setOf(
            "themeMode",
            "accentTheme",
            "amoled",
            "catalogMode",
            "sharpPreviews",
            REPLY_SWIPE_ENABLED,
            REPLY_SWIPE_ACTION_1,
            REPLY_SWIPE_ACTION_2,
            REPLY_SWIPE_ACTION_3,
            REPLY_SWIPE_VIBRATE,
            "syncDynamicColor",
            "syncViewMode",
            "syncNavigationStyle",
            "syncFabAction",
            HIDE_BARS_ON_SCROLL,
            BACK_OPENS_DRAWER,
            TINTED_MEDIA_BACKGROUND,
            MARK_READ_ON_SCROLL,
            PEEK_MEDIA_ON_LONG_PRESS,
            CARD_AUTOPLAY,
        ) + POST_SWIPE_IDS + LOOK_IDS
    val baseGroups =
        listOf(
            strings.get(R.string.settings_section_appearance) to preferences.filter { it.id in appearanceIds },
            strings.get(R.string.settings_section_privacy) to
                preferences.filterNot { it.id in appearanceIds || it.id == "updateOnLaunch" },
            strings.get(R.string.settings_section_data) to data.filterNot { it.id == "checkUpdates" },
            strings.get(R.string.settings_section_updates) to
                (preferences.filter { it.id == "updateOnLaunch" } + data.filter { it.id == "checkUpdates" }),
        )
    val groups = baseGroups.insertAfterAppearance(androidGroups)
    return SettingsModel(groups, rows.toggles.toMap(), rows.choices.toMap(), rows.texts.toMap())
}

/**
 * Collects the rows and, as it goes, what each one does.
 *
 * A row's effect is recorded from the same value the row displays, so the two cannot drift: a
 * toggle's closure flips the state it was built from rather than re-reading it later.
 */
@Suppress("LargeClass")
internal class Rows(
    private val strings: SettingsStrings,
) {
    val toggles = mutableMapOf<String, () -> Unit>()
    val choices = mutableMapOf<String, (Int) -> Unit>()

    /**
     * Empty while no row is a text field.
     *
     * Kept rather than removed because `:ui-next` still renders [SettingKind.TEXT] and the screen
     * still routes commits through [SettingsModel.commit], so a text row can be added back here
     * alone, without re-plumbing either.
     */
    val texts = mutableMapOf<String, (String) -> Unit>()

    @Suppress("LongMethod")
    fun appearanceExtras(
        settings: AppSettings,
        vm: SettingsViewModel,
    ) = listOf(
        choice(
            "accentTheme",
            strings.get(R.string.settings_accent_theme),
            AccentTheme.entries,
            settings.accentTheme,
            Enum<*>::titleCase,
            vm::setAccentTheme,
        ),
        toggle(
            "syncDynamicColor",
            "Material You dynamic color",
            settings.syncDynamicColor,
            vm::setSyncDynamicColor,
            "Extract Android 16+ wallpaper palette",
        ),
        choice(
            "syncViewMode",
            "Feed layout",
            com.orbin.core.model.SyncViewMode.entries,
            settings.syncViewMode,
            { it.label },
            vm::setSyncViewMode,
        ),
        choice(
            "syncNavigationStyle",
            "Navigation style",
            com.orbin.core.model.SyncNavigationStyle.entries,
            settings.syncNavigationStyle,
            { it.label },
            vm::setSyncNavigationStyle,
        ),
        choice(
            "syncFabAction",
            "Floating button long-press",
            com.orbin.core.model.SyncFabAction.entries,
            settings.syncFabAction,
            { it.label },
            vm::setSyncFabAction,
        ),
        toggle(
            HIDE_BARS_ON_SCROLL,
            "Hide bars while scrolling",
            settings.hideBarsOnScroll,
            vm::setHideBarsOnScroll,
            "The toolbar and bottom bar slide away as you scroll down and return as you scroll up",
        ),
        toggle(
            BACK_OPENS_DRAWER,
            "Back opens the drawer",
            settings.backOpensDrawer,
            vm::setBackOpensDrawer,
            "On Home, Back shows your boards instead of leaving the app",
        ),
        toggle(
            MARK_READ_ON_SCROLL,
            "Mark read on scroll",
            settings.markReadOnScroll,
            vm::setMarkReadOnScroll,
            "Threads you scroll past on Home or a board count as read, while browsing history is saved",
        ),
        toggle(
            PEEK_MEDIA_ON_LONG_PRESS,
            "Peek media",
            settings.peekMediaOnLongPress,
            vm::setPeekMediaOnLongPress,
            "Hold a post's picture to see it large; let go to close it",
        ),
        choice(
            CARD_AUTOPLAY,
            "Autoplay in cards",
            com.orbin.core.model.CardAutoplayMode.entries,
            settings.cardAutoplay,
            { it.label },
            vm::setCardAutoplay,
            hint = "The card in view plays its video or GIF muted",
        ),
    ) + postSwipeRows(settings, vm) + replySwipeRows(settings, vm) +
        toggle(
            TINTED_MEDIA_BACKGROUND,
            "Tinted media background",
            settings.tintedMediaBackground,
            vm::setTintedMediaBackground,
            "Full-screen pictures sit on a dark shade of their own colors instead of black",
        ) + lookRows(settings, vm)

    /**
     * The reply swipe in threads: an on/off switch, the first, second and third action a right
     * swipe steps through, and a vibrate toggle. The opening post doesn't swipe.
     */
    private fun replySwipeRows(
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
                )
            }
        return listOf(
            toggle(
                REPLY_SWIPE_ENABLED,
                "Reply swipe actions",
                sequential.enabled,
                { on -> save(sequential.copy(enabled = on)) },
                "Swipe a reply right to step through up to three actions",
            ),
        ) + slots +
            toggle(REPLY_SWIPE_VIBRATE, "Vibrate on each reply action", sequential.vibrate, { on ->
                save(sequential.copy(vibrate = on))
            })
    }

    /** What the media viewer fetches ahead of the file on screen: Always, Wi-Fi only or Never, each. */
    private fun mediaPreloadRows(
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

    /**
     * The look: night mode on a timer, a picked color, a font for each part of the reader, and
     * themes saved, shared as text and imported by pasting that text back.
     */
    private fun lookRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> {
        val night = settings.nightSchedule
        val fonts = settings.readerFonts
        val saved = ThemeSharing.saved(settings.savedThemes)
        val fontChoice = { id: String, label: String, value: ReaderFont, save: (ReaderFont) -> ReaderFonts ->
            choice(id, label, ReaderFont.entries, value, ReaderFont::label, { vm.setReaderFonts(save(it)) })
        }
        return buildList {
            add(
                toggle(
                    NIGHT_TIMER,
                    "Night mode on a timer",
                    night.enabled,
                    { on -> vm.setNightSchedule(night.copy(enabled = on)) },
                    "Dark between the times below and light otherwise, whatever Theme says",
                ),
            )
            add(
                choice(NIGHT_START, "Night starts", NightSchedule.CHOICES, night.startMinute, NightSchedule::label, {
                    vm.setNightSchedule(night.copy(startMinute = it))
                }),
            )
            add(
                choice(NIGHT_END, "Night ends", NightSchedule.CHOICES, night.endMinute, NightSchedule::label, {
                    vm.setNightSchedule(night.copy(endMinute = it))
                }),
            )
            add(
                action(
                    CUSTOM_COLOR,
                    "Custom color",
                    settings.customColorArgb?.let(::hexColor) ?: OFF_LABEL,
                    "Pick any color for buttons, highlights and the bars, in place of the accent",
                ),
            )
            add(fontChoice(TITLE_FONT, "Title font", fonts.titles) { fonts.copy(titles = it) })
            add(fontChoice(BODY_FONT, "Body text font", fonts.body) { fonts.copy(body = it) })
            add(fontChoice(REPLY_FONT, "Reply font", fonts.replies) { fonts.copy(replies = it) })
            add(text(SAVE_THEME, "Save this theme", "Name it, then tap Done", vm::saveCurrentTheme))
            if (saved.isNotEmpty()) {
                add(choice(APPLY_THEME, "Saved themes", saved, null, { it.name }, vm::applySavedTheme))
                add(choice(REMOVE_THEME, "Remove a saved theme", saved, null, { it.name }, vm::removeSavedTheme))
            }
            add(action(SHARE_THEME, "Share this theme", "Share", "Sends the theme as text you can paste back"))
            add(text(IMPORT_THEME, "Import a theme", "Paste a shared theme here", vm::importTheme))
        }
    }

    /** A row edited in place as text; [onCommit] gets the trimmed text. */
    fun text(
        id: String,
        label: String,
        placeholder: String,
        onCommit: (String) -> Unit,
    ): SettingItem {
        texts[id] = { value -> if (value.isNotBlank()) onCommit(value) }
        return SettingItem(id, label, placeholder, SettingKind.TEXT)
    }

    /**
     * The post swipe, as the Android feed offers it: an on/off switch, the first, second and third
     * action a right swipe steps through, a vibrate toggle, and swipe left to hide as its own switch.
     */
    private fun postSwipeRows(
        settings: AppSettings,
        vm: SettingsViewModel,
    ): List<SettingItem> {
        val swipes = settings.swipeSettings
        val sequential = swipes.posts.sequential
        val save = { next: com.orbin.core.model.SequentialSwipeSet ->
            vm.setSwipeSettings(
                swipes.withSurface(com.orbin.core.model.SwipeTarget.POST, swipes.posts.copy(sequential = next)),
            )
        }
        val slots =
            (0 until com.orbin.core.model.SequentialSwipeSet.MAX_ACTIONS).map { slot ->
                choice(
                    POST_SWIPE_SLOT_IDS[slot],
                    POST_SWIPE_SLOT_LABELS[slot],
                    listOf(com.orbin.core.model.SwipeAction.NONE) + com.orbin.core.model.SEQUENTIAL_POST_SWIPE_ACTIONS,
                    sequential.actions.getOrNull(slot) ?: com.orbin.core.model.SwipeAction.NONE,
                    { it.label },
                    { action -> save(sequential.copy(actions = sequential.actions.withSlot(slot, action))) },
                )
            }
        return listOf(
            toggle(
                POST_SWIPE_ENABLED,
                "Post swipe actions",
                sequential.enabled,
                { on -> save(sequential.copy(enabled = on)) },
                "Swipe a post right to step through up to three actions",
            ),
        ) + slots +
            listOf(
                toggle(POST_SWIPE_VIBRATE, "Vibrate on each action", sequential.vibrate, { on ->
                    save(sequential.copy(vibrate = on))
                }),
                toggle(
                    SWIPE_TO_HIDE_POSTS,
                    "Swipe left to hide",
                    swipes.swipeToHidePosts,
                    { on -> vm.setSwipeSettings(swipes.copy(swipeToHidePosts = on)) },
                ),
            )
    }

    fun privacyExtras(
        settings: AppSettings,
        vm: SettingsViewModel,
    ) = buildList {
        add(
            toggle(
                "nsfwEachSession",
                strings.get(R.string.settings_nsfw_session),
                settings.nsfwEachSession,
                vm::setNsfwEachSession,
                strings.get(R.string.settings_nsfw_session_hint),
            ),
        )
        if (settings.nsfwEachSession && !settings.hideNsfwBoards && !settings.nsfwSessionRevealed) {
            add(
                action(
                    "nsfwReveal",
                    strings.get(R.string.settings_reveal_nsfw),
                    strings.get(R.string.settings_reveal_nsfw_action),
                ),
            )
        }
        add(
            toggle(
                "coverNsfwMedia",
                strings.get(R.string.settings_cover_nsfw),
                settings.coverNsfwMedia,
                vm::setCoverNsfwMedia,
            ),
        )
        add(
            toggle(
                "privateSavedFiles",
                strings.get(R.string.settings_private_files),
                settings.privateSavedFiles,
                vm::setPrivateSavedFiles,
                strings.get(R.string.settings_private_files_hint),
            ),
        )
        add(
            toggle(
                "askBeforePhotos",
                strings.get(R.string.settings_ask_photos),
                settings.askBeforePhotos,
                vm::setAskBeforePhotos,
                strings.get(R.string.settings_ask_photos_hint),
            ),
        )
        add(
            toggle(
                "showSavedMediaTab",
                strings.get(R.string.settings_saved_tab),
                settings.showSavedMediaTab,
                vm::setShowSavedMediaTab,
            ),
        )
    }

    fun historyAndMediaExtras(
        settings: AppSettings,
        vm: SettingsViewModel,
    ) = listOf(
        toggle(
            "historySessionOnly",
            strings.get(R.string.settings_session_history),
            settings.historySessionOnly,
            vm::setHistorySessionOnly,
            strings.get(R.string.settings_session_history_hint),
        ),
        toggle(
            "fullscreenAutoAdvance",
            strings.get(R.string.settings_auto_advance),
            settings.fullscreenAutoAdvance,
            vm::setFullscreenAutoAdvance,
        ),
    )

    fun readingExtras(
        settings: AppSettings,
        vm: SettingsViewModel,
    ) = listOf(
        choice(
            "threadLayout",
            strings.get(R.string.settings_thread_layout),
            ThreadLayout.entries,
            settings.threadLayout,
            Enum<*>::titleCase,
            vm::setThreadLayout,
        ),
        toggle(
            "autoScrollToLastSeen",
            strings.get(R.string.settings_last_seen),
            settings.autoScrollToLastSeen,
            vm::setAutoScrollToLastSeen,
        ),
        toggle(
            "showStickyThreads",
            strings.get(R.string.settings_sticky),
            settings.showStickyThreads,
            vm::setShowStickyThreads,
        ),
    ) + threadReadingRows(settings.threadReading, vm)

    /** Replies and threads: the new-reply highlight, OP badge, indents, previews, keys and refresh. */
    private fun threadReadingRows(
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
                "Show the OP badge on replies by the original poster, matched by poster ID or tripcode",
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
                "Tapping a quote or reply link shows that post first, with Go to post",
            ),
            toggle(
                VOLUME_KEY_NAVIGATION,
                "Volume keys move between posts",
                reading.volumeKeyNavigation,
                { save(reading.copy(volumeKeyNavigation = it)) },
                "Volume down goes to the next post and volume up to the previous one while a thread is open",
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

    fun filterEditors(settings: AppSettings): List<SettingItem> =
        listOf(
            SettingItem(
                "hiddenThreadPatterns",
                strings.get(R.string.settings_hidden_threads),
                settings.hiddenThreadPatterns.size.toString(),
                SettingKind.TEXT,
                filterRules = settings.hiddenThreadPatterns.map { SettingFilterRule(pattern = it) },
            ),
            SettingItem(
                "postFilterRules",
                strings.get(R.string.settings_hidden_posts),
                settings.postFilterRules.size.toString(),
                SettingKind.TEXT,
                filterRules =
                    settings.postFilterRules.map {
                        SettingFilterRule(it.kind.name, it.pattern, it.regex, it.action.name)
                    },
            ),
        )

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

    /**
     * Strict encrypted DNS, with a hint that turns into a warning while lookups are going through
     * the network's resolver — the only place the app says that its DNS stopped being private.
     */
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
            // A list to pick from with nothing picked (saved themes) shows how many there are.
            value = selected?.let(text) ?: values.size.toString(),
            kind = SettingKind.CHOICE,
            options = values.map(text),
            selected = selected?.let(values::indexOf) ?: -1,
            hint = hint,
        )
    }

    /** Something that happens here: a picker, an export, a check. Dispatched by id in the screen. */
    fun action(
        id: String,
        label: String,
        value: String,
        hint: String? = null,
        destructive: Boolean = false,
    ): SettingItem = SettingItem(id, label, value, SettingKind.ACTION, hint = hint, destructive = destructive)

    private fun screenPrivacyRow(
        settings: AppSettings,
        vm: SettingsViewModel,
    ) = toggle(
        "screenPrivacy",
        strings.get(R.string.settings_screen_privacy),
        settings.screenPrivacyEnabled,
        vm::setScreenPrivacy,
        hint = strings.get(R.string.settings_screen_privacy_hint),
    )

    /** Where links open; the hint says what the in-app browser does differently. */
    private fun openLinksInAppRow(
        settings: AppSettings,
        vm: SettingsViewModel,
    ) = toggle(
        "openLinksInApp",
        strings.get(R.string.settings_open_links_in_app),
        settings.openLinksInApp,
        vm::setOpenLinksInApp,
        hint = strings.get(R.string.settings_open_links_in_app_hint),
    )

    fun preferences(
        settings: AppSettings,
        vm: SettingsViewModel,
        checkUpdatesOnLaunch: Boolean,
    ) = listOfNotNull(
        toggle("hideNsfw", strings.get(R.string.settings_hide_nsfw), settings.hideNsfwBoards, vm::setHideNsfwBoards),
        toggle(
            "coverViolent",
            strings.get(R.string.settings_cover_violent),
            settings.coverViolentMedia,
            vm::setCoverViolentMedia,
        ),
        choice(
            "themeMode",
            strings.get(R.string.settings_theme),
            AppThemeMode.entries,
            settings.themeMode,
            Enum<*>::titleCase,
            vm::setThemeMode,
        ),
        toggle("amoled", strings.get(R.string.settings_true_black), settings.amoled, vm::setAmoled),
        choice(
            "catalogMode",
            strings.get(R.string.settings_catalog_view),
            CatalogMode.entries,
            settings.catalogMode,
            CatalogMode::label,
            vm::setCatalogMode,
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
            "biometric",
            strings.get(R.string.settings_app_lock),
            settings.biometricLockEnabled,
            vm::setBiometricLock,
        ),
        screenPrivacyRow(settings, vm),
        openLinksInAppRow(settings, vm),
        choice(
            "dohProvider",
            strings.get(R.string.settings_doh_provider),
            DohProvider.entries,
            settings.dohProvider,
            DohProvider::label,
            vm::setDohProvider,
        ),
        toggle(
            "saveSearchHistory",
            strings.get(R.string.settings_save_search_history),
            settings.saveSearchHistory,
            vm::setSaveSearchHistory,
            hint = strings.get(R.string.settings_save_search_history_hint),
        ),
        toggle(
            "saveBrowsingHistory",
            strings.get(R.string.settings_save_browsing_history),
            settings.saveBrowsingHistory,
            vm::setSaveBrowsingHistory,
            hint = strings.get(R.string.settings_save_browsing_history_hint),
        ),
        toggle(
            "updateOnLaunch",
            strings.get(R.string.settings_update_on_launch),
            checkUpdatesOnLaunch,
            vm::setCheckUpdatesOnLaunch,
        ),
    )

    /** Only destructive actions carry a hint, and it says what goes. */
    fun data(
        settings: AppSettings,
        vm: SettingsViewModel,
        updateState: String,
        imageCacheLabel: String,
        videoCacheLabel: String,
        clearArmed: Boolean,
        mediaCacheLabel: String,
    ) = mediaPreloadRows(settings, vm) +
        listOf(
            action(
                "clearActivity",
                strings.get(R.string.settings_clear_activity),
                // Confirmed in place: the first tap arms the row, a second tap deletes.
                strings.get(
                    if (clearArmed) R.string.settings_clear_activity_armed else R.string.settings_clear_activity_action,
                ),
                strings.get(R.string.settings_clear_activity_hint),
                destructive = true,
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
                destructive = true,
            ),
            choice(
                "videoCacheLimit",
                strings.get(R.string.settings_video_cache_limit),
                VIDEO_CACHE_MEGABYTE_OPTIONS,
                settings.videoCacheMegabytes,
                ::formatCacheLimitMb,
                vm::setVideoCacheMegabytes,
            ),
            action(
                "clearVideoCache",
                strings.get(R.string.settings_clear_video_cache),
                videoCacheLabel,
                destructive = true,
            ),
            action("checkUpdates", strings.get(R.string.settings_check_updates), updateState),
            action("exportBackup", strings.get(R.string.settings_export), strings.get(R.string.settings_export_action)),
            action("importBackup", strings.get(R.string.settings_import), strings.get(R.string.settings_import_action)),
        )
}

private const val MEGABYTES_PER_GIGABYTE = 1024

private fun formatCacheLimitMb(megabytes: Int): String =
    if (megabytes >= MEGABYTES_PER_GIGABYTE && megabytes % MEGABYTES_PER_GIGABYTE == 0) {
        "${megabytes / MEGABYTES_PER_GIGABYTE} GB"
    } else {
        "$megabytes MB"
    }

/**
 * The rows, plus what each one does.
 *
 * `:ui-next` sees only the rows; the effects stay on this side, keyed by the same id the row
 * carries.
 */
internal class SettingsModel(
    val groups: List<Pair<String, List<SettingItem>>>,
    private val toggles: Map<String, () -> Unit>,
    private val choices: Map<String, (Int) -> Unit>,
    private val texts: Map<String, (String) -> Unit>,
) {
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

/** SYSTEM -> "System". These enums carry no label, and shouting at the reader is not a design. */
private fun Enum<*>.titleCase(): String = name.lowercase().replace('_', ' ').replaceFirstChar(Char::uppercase)

/** The strict encrypted DNS row's inputs: the reader's choice, and whether a fallback is happening. */
internal data class DnsRowState(
    val strict: Boolean = false,
    val fallbackActive: Boolean = false,
)

private const val HIDE_BARS_ON_SCROLL = "hideBarsOnScroll"
private const val TINTED_MEDIA_BACKGROUND = "tintedMediaBackground"
private const val PRELOAD_THUMBNAILS = "preloadThumbnails"
private const val PRELOAD_IMAGES = "preloadImages"
private const val PRELOAD_CLIPS = "preloadClips"
private const val NIGHT_TIMER = "nightTimer"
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

/** Every look row that is always there, in the order they appear at the end of Appearance. */
private val LOOK_IDS =
    listOf(
        NIGHT_TIMER,
        NIGHT_START,
        NIGHT_END,
        CUSTOM_COLOR,
        TITLE_FONT,
        BODY_FONT,
        REPLY_FONT,
        SAVE_THEME,
        APPLY_THEME,
        REMOVE_THEME,
        SHARE_THEME,
        IMPORT_THEME,
    )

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

/** Every post swipe row, in the order they appear under Appearance. */
private val POST_SWIPE_IDS =
    listOf(POST_SWIPE_ENABLED) + POST_SWIPE_SLOT_IDS + listOf(POST_SWIPE_VIBRATE, SWIPE_TO_HIDE_POSTS)

private val POST_SWIPE_SLOT_LABELS = listOf("First swipe action", "Second swipe action", "Third swipe action")

/**
 * [this] with [slot] set to [action], keeping the order of the others: [SwipeAction.NONE] empties
 * the slot, and later slots move up, as the list has no gaps.
 */
internal fun List<com.orbin.core.model.SwipeAction>.withSlot(
    slot: Int,
    action: com.orbin.core.model.SwipeAction,
): List<com.orbin.core.model.SwipeAction> {
    val padded = toMutableList()
    while (padded.size <= slot) padded += com.orbin.core.model.SwipeAction.NONE
    padded[slot] = action
    return padded.filter { it != com.orbin.core.model.SwipeAction.NONE }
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

private fun List<Pair<String, List<SettingItem>>>.insertAfterAppearance(
    extra: List<Pair<String, List<SettingItem>>>,
): List<Pair<String, List<SettingItem>>> {
    if (extra.isEmpty() || isEmpty()) return this + extra
    return listOf(first()) + extra + drop(1)
}
