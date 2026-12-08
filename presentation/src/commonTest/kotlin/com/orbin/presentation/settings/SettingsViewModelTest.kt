package com.orbin.presentation.settings

import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.UpdateStatus
import com.orbin.domain.repository.InMemoryThreadMemoryRepository
import com.orbin.domain.sites.AddSiteUseCase
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.ScreenFlags
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.SiteDetector
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @Test
    fun toggleWritesTheSetting() =
        runOnMain {
            val harness = harness()
            harness.model.onIntent(SettingsIntent.Toggle("amoled"))
            advanceUntilIdle()
            assertTrue(harness.settings.state.value.amoled)
        }

    @Test
    fun chooseWritesTheChoice() =
        runOnMain {
            val harness = harness()
            harness.model.onIntent(SettingsIntent.Choose("themeMode", AppThemeMode.DARK.ordinal))
            advanceUntilIdle()
            assertEquals(AppThemeMode.DARK, harness.settings.state.value.themeMode)
        }

    @Test
    fun editTextWritesPatterns() =
        runOnMain {
            val harness = harness()
            harness.model.onIntent(SettingsIntent.EditText("hiddenThreadPatterns", "spam\n\nads"))
            advanceUntilIdle()
            assertEquals(listOf("spam", "ads"), harness.settings.state.value.hiddenThreadPatterns)
        }

    @Test
    fun activateClearConfirmsThenClearsAndKeepsBookmarks() =
        runOnMain {
            val harness = harness()
            harness.history.entries.value = listOf(HistoryEntry(threadKey(), "Title", lastVisitedMillis = 1))
            harness.model.onIntent(SettingsIntent.Activate("clearActivity"))
            advanceUntilIdle()
            assertEquals(1, harness.history.entries.value.size)
            harness.model.onIntent(SettingsIntent.Activate("clearActivity"))
            advanceUntilIdle()
            assertTrue(
                harness.history.entries.value
                    .isEmpty(),
            )
            assertFalse(harness.downloads.historyCleared)
        }

    @Test
    fun queryIsStored() =
        runOnMain {
            val harness = harness()
            harness.model.onIntent(SettingsIntent.Query("dns"))
            advanceUntilIdle()
            assertEquals("dns", harness.page().query)
        }

    @Test
    fun openChoiceRemembersTheRow() =
        runOnMain {
            val harness = harness()
            harness.model.onIntent(SettingsIntent.OpenChoice("themeMode"))
            advanceUntilIdle()
            assertEquals("themeMode", harness.page().openChoiceId)
        }

    @Test
    fun closeChoiceClearsIt() =
        runOnMain {
            val harness = harness()
            harness.model.onIntent(SettingsIntent.OpenChoice("themeMode"))
            harness.model.onIntent(SettingsIntent.CloseChoice)
            advanceUntilIdle()
            assertNull(harness.page().openChoiceId)
        }

    @Test
    fun siteDraftIsStored() =
        runOnMain {
            val harness = harness()
            harness.model.onIntent(SettingsIntent.SiteDraft("https://example.org"))
            advanceUntilIdle()
            assertEquals("https://example.org", harness.page().siteDraft)
        }

    @Test
    fun addSiteListsIt() =
        runOnMain {
            val harness = harness()
            harness.model.onIntent(SettingsIntent.SiteDraft("https://example.org"))
            harness.model.onIntent(SettingsIntent.AddSite)
            advanceUntilIdle()
            assertEquals(
                listOf("example.org"),
                harness.userSites.sites.value
                    .map { it.address.host },
            )
            assertTrue(harness.page().siteDraft.isEmpty())
        }

    @Test
    fun pickEngineAddsTheChosenOne() =
        runOnMain {
            val gate = CompletableDeferred<List<EngineKind>>()
            val harness =
                harness(
                    detector =
                        SiteDetector {
                            gate.await().let {
                                com.orbin.provider.api.SiteDetection
                                    .Ambiguous(it)
                            }
                        },
                )
            harness.model.onIntent(SettingsIntent.SiteDraft("https://example.org"))
            harness.model.onIntent(SettingsIntent.AddSite)
            gate.complete(listOf(EngineKind.VICHAN, EngineKind.LYNXCHAN))
            advanceUntilIdle()
            assertEquals(2, harness.page().engines.size)
            harness.model.onIntent(SettingsIntent.PickEngine(EngineKind.LYNXCHAN.name))
            advanceUntilIdle()
            assertEquals(
                EngineKind.LYNXCHAN,
                harness.userSites.sites.value
                    .single()
                    .engine,
            )
        }

    @Test
    fun cancelEngineAddsNothing() =
        runOnMain {
            val harness =
                harness(
                    detector =
                        SiteDetector {
                            com.orbin.provider.api.SiteDetection
                                .Ambiguous(listOf(EngineKind.VICHAN, EngineKind.TINYIB))
                        },
                )
            harness.model.onIntent(SettingsIntent.SiteDraft("https://example.org"))
            harness.model.onIntent(SettingsIntent.AddSite)
            advanceUntilIdle()
            harness.model.onIntent(SettingsIntent.CancelEngine)
            advanceUntilIdle()
            assertTrue(
                harness.userSites.sites.value
                    .isEmpty(),
            )
            assertTrue(harness.page().engines.isEmpty())
        }

    @Test
    fun removeSiteKeepsThreadsAndOffersAddAgain() =
        runOnMain {
            val harness = harness()
            harness.history.entries.value =
                listOf(HistoryEntry(threadKey("site:example.org"), "Title", lastVisitedMillis = 1))
            harness.userSites.add(
                com.orbin.provider.api
                    .UserSite(address("example.org"), EngineKind.VICHAN),
            )
            advanceUntilIdle()
            harness.model.onIntent(SettingsIntent.RemoveSite("site:example.org"))
            advanceUntilIdle()
            assertTrue(
                harness.userSites.sites.value
                    .isEmpty(),
            )
            assertEquals(listOf("example.org"), harness.page().removedHosts)
        }

    @Test
    fun dismissNoticeClearsIt() =
        runOnMain {
            val harness = harness()
            harness.model.onIntent(SettingsIntent.Activate("clearActivity"))
            advanceUntilIdle()
            harness.model.onIntent(SettingsIntent.DismissNotice)
            advanceUntilIdle()
            assertNull(harness.page().notice)
        }

    @Test
    fun exportLeavesOutAccentAndCustomColour() {
        val settings = AppSettings(accentTheme = AccentTheme.TEAL, customColorArgb = 0xFF1E88E5, amoled = true)
        val text = ThemeText.capture(settings, "Night", redesign = true)
        assertFalse(text.contains("TEAL"))
        assertFalse(text.contains("1E88E5"))
        assertFalse(text.contains(0xFF1E88E5.toString()))
        val parsed = ThemeText.parse(text, redesign = true)
        assertEquals("Night", parsed?.name)
        assertEquals(AccentTheme.ORBIN, parsed?.accent)
        assertNull(parsed?.color)
    }

    @Test
    fun importIgnoresAccentInAnOldFile() =
        runOnMain {
            val old =
                ThemeText.capture(
                    AppSettings(accentTheme = AccentTheme.TEAL, customColorArgb = 0xFF1E88E5, amoled = true),
                    "Night",
                    redesign = false,
                )
            val parsed = ThemeText.parse(old, redesign = true)
            assertEquals("Night", parsed?.name)
            assertEquals(AccentTheme.ORBIN, parsed?.accent)
            assertNull(parsed?.color)
            val repo = MemorySettings(AppSettings(accentTheme = AccentTheme.ORBIN, customColorArgb = 0xFF010203))
            repo.applyImportedTheme(parsed!!, redesign = true)
            advanceUntilIdle()
            assertEquals(AccentTheme.ORBIN, repo.state.value.accentTheme)
            assertEquals(0xFF010203, repo.state.value.customColorArgb)
            assertTrue(repo.state.value.amoled)
        }

    @Test
    fun themeNameIsStoredUntilSave() =
        runOnMain {
            val harness = harness()
            harness.model.onIntent(SettingsIntent.ThemeName("Night"))
            advanceUntilIdle()
            assertEquals("Night", harness.page().themeName)
            harness.model.onIntent(SettingsIntent.Activate("saveTheme"))
            advanceUntilIdle()
            assertTrue(
                harness.settings.state.value.savedThemes
                    .single()
                    .contains("Night"),
            )
        }

    @Test
    fun importDraftRestoresABackup() =
        runOnMain {
            val harness = harness()
            harness.model.onIntent(SettingsIntent.ImportDraft("{backup}"))
            harness.model.onIntent(SettingsIntent.Activate("importBackup"))
            advanceUntilIdle()
            val notice = harness.page().notice
            assertIs<SettingsNotice.Imported>(notice)
            assertEquals(2, notice.boards)
        }

    @Test
    fun retryLoadsOnlyTheBoardsThatFailed() =
        runOnMain {
            var calls = 0
            val bad = BoardSite("bad", fail = true, onBoards = { calls += 1 })
            val ok = BoardSite("ok", boards = listOf("g"))
            val registry = FakeSiteRegistry(listOf(ok, bad))
            val harness = harness(registry)
            harness.model.onIntent(SettingsIntent.OpenChoice("playbackScope"))
            advanceUntilIdle()
            assertEquals(1, calls)
            val content = harness.model.state.value
            assertIs<ScreenState.Content<SettingsPage>>(content)
            assertEquals(1, content.partialFailures.size)
            harness.model.onIntent(SettingsIntent.Retry)
            advanceUntilIdle()
            assertEquals(2, calls)
        }

    @Test
    fun clearMediaTriesBothCachesAndKeepsHistory() =
        runOnMain {
            val harness = harness()
            harness.services.imageFails = true
            harness.history.entries.value = listOf(HistoryEntry(threadKey(), "Title", lastVisitedMillis = 1))
            harness.model.onIntent(SettingsIntent.Activate("clearMediaCache"))
            harness.model.onIntent(SettingsIntent.Activate("clearMediaCache"))
            advanceUntilIdle()
            assertEquals(1, harness.services.imageClears)
            assertEquals(1, harness.services.videoClears)
            assertEquals(1, harness.history.entries.value.size)
            assertFalse(harness.downloads.historyCleared)
        }

    @Test
    fun strictDnsWarnsWhileLookupsFallBack() =
        runOnMain {
            val harness = harness()
            assertEquals(SettingsCopy.DNS_HINT, hint(harness, "strictDns"))
            harness.services.fallback.value = true
            advanceUntilIdle()
            assertEquals(SettingsCopy.DNS_FALLBACK, hint(harness, "strictDns"))
            harness.model.onIntent(SettingsIntent.Toggle("strictDns"))
            advanceUntilIdle()
            assertEquals(SettingsCopy.DNS_STRICT, hint(harness, "strictDns"))
        }

    @Test
    fun updatesStayAndroidOnly() {
        val android = SettingsCatalog.ids(SettingPlatform.ANDROID)
        val ios = SettingsCatalog.ids(SettingPlatform.IOS)
        assertTrue("checkUpdates" in android)
        assertTrue("updateOnLaunch" in android)
        assertFalse("checkUpdates" in ios)
        assertFalse("updateOnLaunch" in ios)
        assertTrue("saveSearchHistory" in android)
        assertFalse("saveSearchHistory" in ios)
        assertTrue("hideNsfwInRecents" in android)
        assertFalse("hideNsfwInRecents" in ios)
    }

    @Test
    fun clearDownloadHistoryStaysAndroidOnly() {
        val android = SettingsCatalog.ids(SettingPlatform.ANDROID)
        val ios = SettingsCatalog.ids(SettingPlatform.IOS)
        assertTrue("clearDownloadHistory" in android)
        assertFalse("clearDownloadHistory" in ios)
    }

    @Test
    fun everyStoredFieldExceptFirstRunIsReachable() {
        val descriptor = AppSettings.serializer().descriptor
        val names = (0 until descriptor.elementsCount).map { descriptor.getElementName(it) }.toSet()
        assertEquals(emptySet(), names - SETTINGS_EXCLUDED_FIELDS - SettingsCatalog.coveredFields())
        assertEquals(SETTINGS_EXCLUDED_FIELDS, names - SettingsCatalog.coveredFields())
        val hidden = setOf("dynamicColor", "accentTheme", "customColor")
        assertTrue(hidden.none { it in SettingsCatalog.ids(SettingPlatform.ANDROID) })
        assertTrue(hidden.none { it in SettingsCatalog.ids(SettingPlatform.IOS) })
    }

    @Test
    fun rowIdsAreUniqueAndCatalogDefaultsToGrid() {
        val rows = SettingsCatalog.rows(SettingsSnapshot(AppSettings.Default, SettingPlatform.ANDROID))
        assertEquals(emptySet(), rows.groupBy { it.id }.filterValues { it.size > 1 }.keys)
        val catalog = rows.single { it.id == "catalogMode" }
        val choice = catalog.value as SettingValue.Choice
        assertEquals(CatalogMode.GRID.ordinal, choice.selected)
        assertEquals("Grid", choice.options[choice.selected])
    }

    @Test
    fun markReadIsDisabledUntilHistoryIsSaved() {
        val off = SettingsSnapshot(AppSettings(saveBrowsingHistory = false), SettingPlatform.ANDROID)
        val row = SettingsCatalog.rows(off).single { it.id == "markReadOnScroll" }
        assertFalse(row.enabled)
        assertEquals(SettingsCopy.MARK_READ_NEEDS_HISTORY, row.hint)
    }

    @Test
    fun playbackResetClearsABoardOverride() =
        runOnMain {
            val harness = harness()
            val scope = PlaybackScope("ok", "g")
            harness.model.onIntent(SettingsIntent.OpenChoice("playbackScope"))
            advanceUntilIdle()
            val index =
                harness
                    .page()
                    .snapshot.playbackScopes
                    .indexOfFirst { it.scope == scope }
            harness.model.onIntent(SettingsIntent.Choose("playbackScope", index))
            harness.model.onIntent(SettingsIntent.Toggle("ownPlayback"))
            advanceUntilIdle()
            assertTrue(
                harness.settings.state.value.playbackPreferences
                    .hasOverride(scope),
            )
            harness.model.onIntent(SettingsIntent.Activate("resetPlayback"))
            advanceUntilIdle()
            assertFalse(
                harness.settings.state.value.playbackPreferences
                    .hasOverride(scope),
            )
        }

    @Test
    fun exportFailureIsReported() =
        runOnMain {
            val harness = harness()
            harness.services.exportFails = true
            harness.model.onIntent(SettingsIntent.Activate("exportBackup"))
            advanceUntilIdle()
            assertEquals(SettingsCopy.BACKUP_FAILED, harness.page().notice?.copy)
        }

    @Test
    fun aNewerReleaseIsOffered() =
        runOnMain {
            val harness = harness()
            harness.updates.next =
                OrbinResult.Success(
                    UpdateStatus.Available(
                        "v1",
                        "One",
                        "https://example.com",
                        "https://example.com/a.apk",
                        "https://example.com/a.sha256",
                    ),
                )
            harness.model.onIntent(SettingsIntent.Activate("checkUpdates"))
            advanceUntilIdle()
            assertEquals("One", harness.services.offered)
            assertEquals("One", harness.page().snapshot.updateName)
        }

    @Test
    fun theFlagStaysOff() {
        assertFalse(ScreenFlags.SETTINGS)
    }

    @Test
    fun oneAddWaitsWhileAnotherIsRunning() =
        runOnMain {
            val gate = CompletableDeferred<com.orbin.provider.api.SiteDetection>()
            val harness = harness(detector = SiteDetector { gate.await() })
            harness.model.onIntent(SettingsIntent.SiteDraft("https://one.example"))
            harness.model.onIntent(SettingsIntent.AddSite)
            advanceUntilIdle()
            assertTrue(harness.page().addingSite)
            harness.model.onIntent(SettingsIntent.SiteDraft("https://two.example"))
            harness.model.onIntent(SettingsIntent.AddSite)
            gate.complete(
                com.orbin.provider.api.SiteDetection
                    .Found(EngineKind.VICHAN),
            )
            advanceUntilIdle()
            assertEquals(
                listOf("one.example"),
                harness.userSites.sites.value
                    .map { it.address.host },
            )
        }
}

private class Harness(
    val settings: MemorySettings,
    val history: MemoryHistory,
    val downloads: MemoryDownloads,
    val userSites: MemoryUserSites,
    val services: MemoryServices,
    val updates: MemoryUpdates,
    val model: SettingsViewModel,
)

private fun harness(
    registry: FakeSiteRegistry = FakeSiteRegistry(listOf(BoardSite("ok", listOf("g")))),
    detector: SiteDetector =
        SiteDetector {
            com.orbin.provider.api.SiteDetection
                .Found(EngineKind.VICHAN)
        },
): Harness {
    val settings = MemorySettings()
    val history = MemoryHistory()
    val downloads = MemoryDownloads()
    val userSites = MemoryUserSites()
    val services = MemoryServices()
    val updates = MemoryUpdates()
    val model =
        SettingsViewModel(
            registry,
            SettingsStores(
                settings,
                history,
                MemorySearch(),
                downloads,
                InMemoryThreadMemoryRepository(),
                MemoryBookmarks(),
                userSites,
                AddSiteUseCase(registry, userSites, detector),
                updates,
            ),
            services,
            SettingPlatform.ANDROID,
            versionName = "1-Test",
        )
    return Harness(settings, history, downloads, userSites, services, updates, model)
}

private fun Harness.page(): SettingsPage {
    val state = model.state.value
    assertIs<ScreenState.Content<SettingsPage>>(state)
    return state.data
}

private fun page(model: SettingsViewModel): SettingsPage {
    val state = model.state.value
    assertIs<ScreenState.Content<SettingsPage>>(state)
    return state.data
}

private fun hint(
    harness: Harness,
    id: String,
) = harness
    .page()
    .rows
    .single { it.id == id }
    .hint

private fun threadKey(provider: String = "ok") =
    ThreadKey(
        com.orbin.core.model
            .ProviderId(provider),
        com.orbin.core.model
            .BoardId("g"),
        ThreadId(1),
    )

private fun address(host: String) =
    (
        com.orbin.provider.api.SiteAddress.parse(
            "https://$host",
        ) as com.orbin.provider.api.SiteAddress.Parsed.Valid
    ).address
