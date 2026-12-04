package com.orbin.uinext.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {
    private val groups =
        listOf(
            "Appearance" to
                listOf(
                    SettingItem("theme", "Theme", "System", SettingKind.CHOICE, options = listOf("Light", "Dark")),
                ),
            "Privacy and safety" to
                listOf(
                    SettingItem("lock", "App lock", "Off", hint = "Authenticate before browsing"),
                    SettingItem(
                        "secret",
                        "Password",
                        "hidden-token",
                        SettingKind.TEXT,
                        text = "hidden-token",
                        secret = true,
                    ),
                ),
        )

    @Test
    fun searchMatchesSectionsOptionsAndHintsIgnoringCaseAndWhitespace() {
        assertEquals(listOf("theme"), ids("  APPEARANCE   dark "))
        assertEquals(listOf("lock"), ids("authenticate"))
        assertEquals(listOf("lock", "secret"), ids("safety"))
    }

    @Test
    fun searchRequiresEveryWordAndOmitsEmptyGroups() {
        assertTrue(filterSettings(groups, "theme lock").isEmpty())
        assertEquals(listOf("Appearance"), filterSettings(groups, "dark").map { it.first })
        assertEquals(groups, filterSettings(groups, "  "))
    }

    @Test
    fun searchNeverReadsSecretValuesOrTextDrafts() {
        assertTrue(filterSettings(groups, "hidden-token").isEmpty())
        assertEquals(listOf("secret"), ids("password"))
    }

    @Test
    fun searchMapsSynonymsToExpectedSections() {
        val specGroups =
            listOf(
                "Appearance" to listOf(SettingItem("themeMode", "Theme", "System")),
                "Feed and cards" to listOf(SettingItem("catalogMode", "Catalog view", "List")),
                "Privacy and security" to listOf(SettingItem("dohProvider", "DNS over HTTPS", "System")),
                "Backup and sync" to listOf(SettingItem("exportBackup", "Backup file", "Ready")),
            )
        assertEquals(listOf("Appearance"), filterSettings(specGroups, "dark").map { it.first })
        assertEquals(listOf("Appearance"), filterSettings(specGroups, "night").map { it.first })
        assertEquals(listOf("Appearance"), filterSettings(specGroups, "amoled").map { it.first })
        assertEquals(listOf("Feed and cards"), filterSettings(specGroups, "snap").map { it.first })
        assertEquals(listOf("Privacy and security"), filterSettings(specGroups, "dns").map { it.first })
        assertEquals(listOf("Backup and sync"), filterSettings(specGroups, "export").map { it.first })
    }

    private fun ids(query: String) = filterSettings(groups, query).flatMap { it.second }.map { it.id }
}
