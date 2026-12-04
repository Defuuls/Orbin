package com.orbin.feature.settings

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.NightSchedule
import com.orbin.core.model.SwipeAction
import com.orbin.core.model.SyncViewMode
import com.orbin.uinext.screens.SettingKind
import org.junit.Test

/** The shape of the settings list: its 12 power-user sections, row ids, and descriptions. */
class SettingsIndexTest {
    @Test
    fun `no row sends you anywhere`() {
        val inPlace =
            setOf(SettingKind.TOGGLE, SettingKind.CHOICE, SettingKind.TEXT, SettingKind.ACTION, SettingKind.INFO)
        assertThat(allRows().map { it.kind }.toSet()).containsAnyIn(inPlace)
        assertThat(allRows().filterNot { it.kind in inPlace }).isEmpty()
    }

    @Test
    fun `settings have the exact 12 power-user sections in order`() {
        assertThat(buildModel().sections.map { it.title })
            .containsExactly(
                "Appearance",
                "Feed and cards",
                "Threads and replies",
                "Gestures",
                "Media and playback",
                "Data and speed",
                "Filters and content",
                "Home, Saved and navigation",
                "Watched and notifications",
                "Privacy and security",
                "Backup and sync",
                "Advanced",
            ).inOrder()
    }

    @Test
    fun `every section has rows and every row has a one-line description`() {
        val empty = buildModel().sections.filter { it.rows.isEmpty() && it.advancedRows.isEmpty() }.map { it.title }
        assertThat(empty).isEmpty()

        val missingHints = allRows().filter { it.hint.isNullOrBlank() }.map { it.id }
        assertThat(missingHints).isEmpty()
    }

    @Test
    fun `no row id appears twice`() {
        val duplicates = allRows().groupBy { it.id }.filterValues { it.size > 1 }.keys
        assertThat(duplicates).isEmpty()
    }

    @Test
    fun `no flat_design row exists and theme has 4 choices including Scheduled`() {
        val ids = allRows().map { it.id }
        assertThat(ids).doesNotContain("flat_design")
        assertThat(ids).doesNotContain("flatDesign")
        assertThat(ids).doesNotContain("syncFabAction")

        val theme = allRows().single { it.id == "themeMode" }
        assertThat(theme.options).containsExactly("Dark", "Light", "System", "Scheduled").inOrder()
        assertThat(theme.value).isEqualTo("System")

        val scheduledModel =
            buildSettings(
                settings = AppSettings(themeMode = AppThemeMode.DARK, nightSchedule = NightSchedule(enabled = true)),
                vm = io.mockk.mockk(relaxed = true),
                updateState = "Up to date",
                strings = ResourceFileStrings,
            )
        val scheduledTheme = scheduledModel.groups.flatMap { it.second }.single { it.id == "themeMode" }
        assertThat(scheduledTheme.value).isEqualTo("Scheduled")
        assertThat(scheduledTheme.selected).isEqualTo(3)
    }

    @Test
    fun `all 15 power-user AppSettings fields are wired in the registry`() {
        val ids = allRows().map { it.id }
        assertThat(ids).containsAtLeast(
            "snap_to_cards",
            "fling_skips_cards",
            "snap_animation_speed",
            "sunsetSunriseTheme",
            "accentStrength",
            "cardImageSharePercent",
            "roundedCorners",
            "reduceMotionOverride",
            "dimOverlayLevel",
            "stickyThreadsMode",
            "nsfwMode",
            "autoCollapseDepth",
            "watchedArchiveDays",
            "historyRetentionDays",
            "developerOverlay",
            "restoreAllDefaults",
        )
    }

    @Test
    fun `synonym search finds both primary and advanced rows`() {
        val sections = buildModel().sections
        val oledMatches = filterPowerUserSections(sections, "oled").flatMap { it.rows + it.advancedRows }
        assertThat(oledMatches.map { it.id }).contains("amoled")

        val motionMatches = filterPowerUserSections(sections, "motion").flatMap { it.rows + it.advancedRows }
        assertThat(motionMatches.map { it.id }).contains("reduceMotionOverride")
    }

    @Test
    fun `catalog view defaults to grid with list and card choices`() {
        val catalog = allRows().single { it.id == "catalogMode" }
        assertThat(catalog.kind).isEqualTo(SettingKind.CHOICE)
        assertThat(catalog.options).containsExactly("List", "Grid", "Card").inOrder()
        assertThat(catalog.value).isEqualTo("Grid")
        assertThat(catalog.selected).isEqualTo(1)
    }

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
        assertThat(allRows().single { it.id == "postSwipeAction3" }.value).isEqualTo("Share")
        assertThat(allRows().single { it.id == "postSwipeEnabled" }.value).isEqualTo("Off")
        assertThat(allRows().single { it.id == "swipeToHidePosts" }.value).isEqualTo("On")

        val watch = SwipeAction.WATCH
        val save = SwipeAction.SAVE
        val share = SwipeAction.SHARE
        val none = SwipeAction.NONE
        assertThat(listOf(watch, save, share).withSlot(1, share)).containsExactly(watch, share, share).inOrder()
        assertThat(listOf(watch, save, share).withSlot(0, none)).containsExactly(save, share).inOrder()
        assertThat(listOf(watch).withSlot(2, save)).containsExactly(watch, save).inOrder()
    }

    @Test
    fun `android reader rows default the way a fresh install should`() {
        val rows = allRows().associateBy { it.id }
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
                settings = AppSettings(syncViewMode = SyncViewMode.COMPACT),
                vm = io.mockk.mockk(relaxed = true),
                updateState = "Up to date",
                strings = ResourceFileStrings,
            )
        val row = compact.groups.flatMap { it.second }.single { it.id == "layout_singleLineTitles" }
        assertThat(row.value).isEqualTo("On")
        assertThat(row.hint).contains("Compact")
    }

    private fun allRows() = buildModel().groups.flatMap { it.second }

    private fun buildModel(dns: DnsRowState = DnsRowState()) =
        buildSettings(
            settings = AppSettings(),
            vm = io.mockk.mockk(relaxed = true),
            updateState = "Up to date",
            strings = ResourceFileStrings,
            dns = dns,
        )
}
