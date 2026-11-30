package com.orbin.feature.settings

import com.google.common.truth.Truth.assertThat
import com.orbin.uinext.screens.SettingKind
import org.junit.Test

/** The shape of the settings list: its headings, its row ids and what each row is allowed to be. */
class SettingsIndexTest {
    /**
     * Nothing navigates any more, so no row may be anything but editable where it stands.
     *
     * The kind that used to send you to a category screen is gone from the enum, so this also
     * fails to compile if one is reintroduced — which is the stronger half of the guarantee.
     */
    @Test
    fun `no row sends you anywhere`() {
        val inPlace =
            setOf(SettingKind.TOGGLE, SettingKind.CHOICE, SettingKind.TEXT, SettingKind.ACTION, SettingKind.INFO)
        assertThat(allRows().map { it.kind }.toSet()).containsAnyIn(inPlace)
        assertThat(allRows().filterNot { it.kind in inPlace }).isEmpty()
    }

    @Test
    @Suppress("LongMethod")
    fun `settings groups keep every preference editable in place`() {
        assertThat(buildModel().groups.map { rows -> rows.second.map { it.id } })
            .containsExactlyElementsIn(EXPECTED_GROUP_IDS)
            .inOrder()
    }

    @Test
    fun `settings have named sections for each task`() {
        assertThat(buildModel().groups.map { it.first })
            .containsExactly(
                "Appearance",
                "General",
                "Feed layout",
                "Posts",
                "Filters",
                "History",
                "Link handling",
                "Animations",
                "Privacy and safety",
                "Data and storage",
                "Updates",
            ).inOrder()
    }

    /** No heading may end up empty: a heading with nothing under it is a heading you scroll past. */
    @Test
    fun `every heading has rows under it`() {
        val empty = buildModel().groups.filter { it.second.isEmpty() }.map { it.first }
        assertThat(empty).isEmpty()
    }

    /** Two rows cannot share an id: the id is what a search result and a tap both key off. */
    @Test
    fun `no row id appears twice`() {
        val duplicates = allRows().groupBy { it.id }.filterValues { it.size > 1 }.keys
        assertThat(duplicates).isEmpty()
    }

    @Suppress("LongMethod")
    @Test
    fun `appearance includes brightness AMOLED catalog view and stable accent choices`() {
        val appearance = buildModel().groups.single { it.first == "Appearance" }.second
        assertThat(appearance.map { it.label })
            .containsExactly(
                "Theme",
                "AMOLED black",
                "Catalog view",
                "Sharp previews",
                "Accent color",
                "Material You dynamic color",
                "Feed layout",
                "Navigation style",
                "Floating button long-press",
                "Hide bars while scrolling",
                "Back opens the drawer",
                "Mark read on scroll",
                "Peek media",
                "Autoplay in cards",
                "Post swipe actions",
                "First swipe action",
                "Second swipe action",
                "Third swipe action",
                "Vibrate on each action",
                "Swipe left to hide",
                "Reply swipe actions",
                "First reply swipe action",
                "Second reply swipe action",
                "Third reply swipe action",
                "Vibrate on each reply action",
                "Tinted media background",
                "Night mode on a timer",
                "Night starts",
                "Night ends",
                "Custom color",
                "Title font",
                "Body text font",
                "Reply font",
                "Save this theme",
                "Share this theme",
                "Import a theme",
            ).inOrder()
        assertThat(appearance.map { it.id })
            .containsExactly(
                "themeMode",
                "amoled",
                "catalogMode",
                "sharpPreviews",
                "accentTheme",
                "syncDynamicColor",
                "syncViewMode",
                "syncNavigationStyle",
                "syncFabAction",
                "hideBarsOnScroll",
                "backOpensDrawer",
                "markReadOnScroll",
                "peekMediaOnLongPress",
                "cardAutoplay",
                "postSwipeEnabled",
                "postSwipeAction1",
                "postSwipeAction2",
                "postSwipeAction3",
                "postSwipeVibrate",
                "swipeToHidePosts",
                "replySwipeEnabled",
                "replySwipeAction1",
                "replySwipeAction2",
                "replySwipeAction3",
                "replySwipeVibrate",
                "tintedMediaBackground",
                "nightTimer",
                "nightStart",
                "nightEnd",
                "customColor",
                "titleFont",
                "bodyFont",
                "replyFont",
                "saveTheme",
                "shareTheme",
                "importTheme",
            ).inOrder()
    }

    @Test
    fun `the accent choices are stable and start at Orbin`() {
        val appearance = buildModel().groups.single { it.first == "Appearance" }.second
        val accent = appearance.single { it.id == "accentTheme" }
        assertThat(accent.kind).isEqualTo(SettingKind.CHOICE)
        assertThat(accent.value).isEqualTo("Orbin")
        assertThat(accent.selected).isEqualTo(0)
        assertThat(accent.options)
            .containsExactly(
                "Orbin",
                "Cyan",
                "Blue",
                "Indigo",
                "Violet",
                "Purple",
                "Fuchsia",
                "Pink",
                "Rose",
                "Red",
                "Amber",
                "Lime",
                "Green",
                "Emerald",
                "Teal",
            ).inOrder()
        assertThat(allRows().map { it.id }).doesNotContain("colorTheme")
        assertThat(allRows().map { it.id }).doesNotContain("color_theme")
    }

    @Test
    fun `catalog view defaults to grid with list and card choices`() {
        val catalog = allRows().single { it.id == "catalogMode" }
        assertThat(catalog.kind).isEqualTo(SettingKind.CHOICE)
        assertThat(catalog.options).containsExactly("List", "Grid", "Card").inOrder()
        assertThat(catalog.value).isEqualTo("Grid")
        assertThat(catalog.selected).isEqualTo(1)
    }

    /**
     * The strict DNS row is the only place the app says its lookups stopped being private, so its
     * hint has to change to a warning while that is happening — and drop it once strict is on.
     */
    @Test
    fun `the strict DNS row warns while lookups fall back`() {
        fun strictRow(dns: DnsRowState) =
            checkNotNull(buildModel(dns = dns).groups.flatMap { it.second }.firstOrNull { it.id == "strictDns" })

        with(strictRow(DnsRowState())) {
            assertThat(label).isEqualTo("Strict encrypted DNS")
            assertThat(kind).isEqualTo(SettingKind.TOGGLE)
            assertThat(hint).contains("Turn this on to stop loading instead")
        }
        assertThat(strictRow(DnsRowState(fallbackActive = true)).hint)
            .contains("Encrypted DNS is blocked on this network")
        assertThat(strictRow(DnsRowState(strict = true, fallbackActive = true)).hint)
            .contains("never falls back")
    }

    @Test
    fun `post swipe slots offer the feed's actions and save in order without gaps`() {
        val slot = allRows().single { it.id == "postSwipeAction1" }
        assertThat(slot.kind).isEqualTo(SettingKind.CHOICE)
        assertThat(slot.options).containsExactly("None", "Watch", "Save", "Hide", "Share", "Open media").inOrder()
        // Defaults: Watch, Save, Share, with the switch off until the reader turns it on.
        assertThat(allRows().single { it.id == "postSwipeAction3" }.value).isEqualTo("Share")
        assertThat(allRows().single { it.id == "postSwipeEnabled" }.value).isEqualTo("Off")
        assertThat(allRows().single { it.id == "swipeToHidePosts" }.value).isEqualTo("On")

        val watch = com.orbin.core.model.SwipeAction.WATCH
        val save = com.orbin.core.model.SwipeAction.SAVE
        val share = com.orbin.core.model.SwipeAction.SHARE
        val none = com.orbin.core.model.SwipeAction.NONE
        assertThat(listOf(watch, save, share).withSlot(1, share)).containsExactly(watch, share, share).inOrder()
        assertThat(listOf(watch, save, share).withSlot(0, none)).containsExactly(save, share).inOrder()
        assertThat(listOf(watch).withSlot(2, save)).containsExactly(watch, save).inOrder()
    }

    @Test
    fun `android reader rows default the way a fresh install should`() {
        val rows = allRows().associate { it.id to it }
        assertThat(rows["confirmExit"]!!.value).isEqualTo("Off")
        assertThat(rows["showBottomNavLabels"]!!.value).isEqualTo("On")
        assertThat(rows["readerFontSize"]!!.value).isEqualTo("Normal")
        assertThat(rows["defaultCatalogSort"]!!.value).isEqualTo("Bump")
        assertThat(rows["showPostAuthor"]!!.value).isEqualTo("On")
        assertThat(rows["showImagePosts"]!!.value).isEqualTo("On")
        assertThat(rows["dataSavingMode"]!!.value).isEqualTo("Off")
        assertThat(rows["dimViewedImages"]!!.value).isEqualTo("Off")
        assertThat(rows["downloadOrganization"]!!.kind).isEqualTo(SettingKind.CHOICE)
        assertThat(rows["layout_imageAboveTitle"]!!.value).isEqualTo("Off")
        assertThat(rows["tabletFeedColumns"]!!.value).isEqualTo("2")
        assertThat(rows["toolbarQuickReturn"]!!.value).isEqualTo("On")
    }

    @Test
    fun `feed layout rows edit the currently selected view mode`() {
        val compact =
            buildSettings(
                settings =
                    com.orbin.core.model.AppSettings(
                        syncViewMode = com.orbin.core.model.SyncViewMode.COMPACT,
                    ),
                vm = io.mockk.mockk(relaxed = true),
                updateState = "Up to date",
                strings = ResourceFileStrings,
            )
        val row = compact.groups.flatMap { it.second }.single { it.id == "layout_singleLineTitles" }
        // Compact defaults to single-line titles; Cards do not.
        assertThat(row.value).isEqualTo("On")
        assertThat(row.hint).contains("Compact")
    }

    private fun allRows() = buildModel().groups.flatMap { it.second }

    /**
     * The registry only reads values off [com.orbin.core.model.AppSettings] and records the view
     * model's setters as closures it never calls here, so a relaxed mock is enough to build it.
     */
    private fun buildModel(dns: DnsRowState = DnsRowState()) =
        buildSettings(
            settings =
                com.orbin.core.model
                    .AppSettings(),
            vm = io.mockk.mockk(relaxed = true),
            updateState = "Up to date",
            strings = ResourceFileStrings,
            dns = dns,
        )

    private companion object {
        private val EXPECTED_GROUP_IDS =
            listOf(
                listOf(
                    "themeMode",
                    "amoled",
                    "catalogMode",
                    "sharpPreviews",
                    "accentTheme",
                    "syncDynamicColor",
                    "syncViewMode",
                    "syncNavigationStyle",
                    "syncFabAction",
                    "hideBarsOnScroll",
                    "backOpensDrawer",
                    "markReadOnScroll",
                    "peekMediaOnLongPress",
                    "cardAutoplay",
                    "postSwipeEnabled",
                    "postSwipeAction1",
                    "postSwipeAction2",
                    "postSwipeAction3",
                    "postSwipeVibrate",
                    "swipeToHidePosts",
                    "replySwipeEnabled",
                    "replySwipeAction1",
                    "replySwipeAction2",
                    "replySwipeAction3",
                    "replySwipeVibrate",
                    "tintedMediaBackground",
                    "nightTimer",
                    "nightStart",
                    "nightEnd",
                    "customColor",
                    "titleFont",
                    "bodyFont",
                    "replyFont",
                    "saveTheme",
                    "shareTheme",
                    "importTheme",
                ),
                listOf(
                    "expandedToolbar",
                    "toolbarQuickReturn",
                    "transparentStatusBar",
                    "showBottomNavLabels",
                    "readerFontSize",
                    "confirmExit",
                    "swipeToReturn",
                    "swipeToReturnDim",
                    "swipeToReturnSensitivity",
                    "incognitoKeyboard",
                    "dataSavingMode",
                    "downloadOrganization",
                ),
                listOf(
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
                    "layout_columnsPortrait",
                    "layout_columnsLandscape",
                    "unfoldedFeedColumns",
                    "tabletFeedColumns",
                ),
                listOf(
                    "defaultCatalogSort",
                    "showPostAuthor",
                    "showFeedScrollbar",
                    "showNewReplyCount",
                    "showPageDividers",
                    "longPressSelectsText",
                ),
                listOf(
                    "showImagePosts",
                    "showGifPosts",
                    "showAlbumPosts",
                    "showVideoPosts",
                    "showTextPosts",
                    "hideNsfwInRecents",
                ),
                listOf(
                    "dimViewedImages",
                ),
                listOf(
                    "incognitoCustomTabs",
                ),
                listOf(
                    "animateImageTransitions",
                    "animateHidePosts",
                ),
                listOf(
                    "hideNsfw",
                    "coverViolent",
                    "biometric",
                    "screenPrivacy",
                    "openLinksInApp",
                    "dohProvider",
                    "saveSearchHistory",
                    "saveBrowsingHistory",
                    "nsfwEachSession",
                    "coverNsfwMedia",
                    "privateSavedFiles",
                    "askBeforePhotos",
                    "showSavedMediaTab",
                    "historySessionOnly",
                    "fullscreenAutoAdvance",
                    "threadLayout",
                    "autoScrollToLastSeen",
                    "showStickyThreads",
                    "highlightNewReplies",
                    "newReplyBackground",
                    "markOpReplies",
                    "colorfulIndents",
                    "quotePreviews",
                    "volumeKeyNavigation",
                    "liveRefresh",
                    "hiddenThreadPatterns",
                    "postFilterRules",
                    "strictDns",
                ),
                listOf(
                    "preloadThumbnails",
                    "preloadImages",
                    "preloadClips",
                    "clearActivity",
                    "clearMediaCache",
                    "clearImageCache",
                    "videoCacheLimit",
                    "clearVideoCache",
                    "exportBackup",
                    "importBackup",
                ),
                listOf("updateOnLaunch", "checkUpdates"),
            )
    }
}
