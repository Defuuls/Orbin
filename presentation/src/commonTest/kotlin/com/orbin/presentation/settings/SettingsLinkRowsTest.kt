package com.orbin.presentation.settings

import com.orbin.core.model.AppSettings
import com.orbin.core.model.allowsSystemNetworkFeatures
import com.orbin.domain.link.LinkPolicy
import com.orbin.presentation.runOnMain
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Which link rows each platform shows, and the request each one emits. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsLinkRowsTest {
    @Test
    fun androidShowsHistoryHelpAndGitHub() {
        val rows = links(SettingPlatform.ANDROID)
        assertEquals(listOf("history", "help", "github"), rows.map { it.id })
        assertEquals(SettingsSection.HISTORY, rows.first { it.id == "history" }.section)
        assertEquals(LinkDestination.IN_APP, (rows.first { it.id == "history" }.value as SettingValue.Link).destination)
        assertEquals(SettingsSection.ABOUT, rows.first { it.id == "help" }.section)
        assertEquals(LinkDestination.EXTERNAL, (rows.first { it.id == "help" }.value as SettingValue.Link).destination)
        assertEquals(
            LinkDestination.EXTERNAL,
            (rows.first { it.id == "github" }.value as SettingValue.Link).destination,
        )
    }

    @Test
    fun iosShowsHelpAndGitHubAndNotHistory() {
        val rows = links(SettingPlatform.IOS)
        assertEquals(listOf("help", "github"), rows.map { it.id })
        assertTrue(rows.none { it.id == "history" })
        assertTrue(rows.all { it.section == SettingsSection.ABOUT })
        assertTrue(rows.all { (it.value as SettingValue.Link).destination == LinkDestination.EXTERNAL })
    }

    @Test
    fun theAddressesAreTheExistingWikiAndRepository() {
        assertEquals("https://github.com/Defuuls/Orbin/wiki", SettingsLinks.HELP)
        assertEquals("https://github.com/Defuuls/Orbin", SettingsLinks.PROJECT)
        assertEquals(SettingsLinks.HELP, LinkPolicy.sanitize(SettingsLinks.HELP))
        assertEquals(SettingsLinks.PROJECT, LinkPolicy.sanitize(SettingsLinks.PROJECT))
    }

    @Test
    fun eachRowEmitsItsRequest() =
        runOnMain {
            val android = harness(platform = SettingPlatform.ANDROID, redesign = true)
            advanceUntilIdle()
            android.model.onIntent(SettingsIntent.OpenLink("history"))
            advanceUntilIdle()
            assertEquals(SettingsRequest.OpenHistory, android.page().request)
            android.model.onIntent(SettingsIntent.ConsumeRequest)
            advanceUntilIdle()
            assertNull(android.page().request)

            android.model.onIntent(SettingsIntent.OpenLink("help"))
            advanceUntilIdle()
            assertEquals(SettingsRequest.OpenExternal(SettingsLinks.HELP, inAppBrowser = false), android.page().request)

            android.model.onIntent(SettingsIntent.OpenLink("github"))
            advanceUntilIdle()
            assertEquals(
                SettingsRequest.OpenExternal(SettingsLinks.PROJECT, inAppBrowser = false),
                android.page().request,
            )

            val ios = harness(platform = SettingPlatform.IOS, redesign = true)
            advanceUntilIdle()
            ios.model.onIntent(SettingsIntent.OpenLink("history"))
            advanceUntilIdle()
            assertNull(ios.page().request)
            ios.model.onIntent(SettingsIntent.OpenLink("help"))
            advanceUntilIdle()
            assertEquals(SettingsRequest.OpenExternal(SettingsLinks.HELP, inAppBrowser = true), ios.page().request)
            ios.model.onIntent(SettingsIntent.OpenLink("github"))
            advanceUntilIdle()
            assertEquals(SettingsRequest.OpenExternal(SettingsLinks.PROJECT, inAppBrowser = false), ios.page().request)
        }

    @Test
    fun strictDnsOpensNoExternalLinkAndStillOpensHistory() =
        runOnMain {
            val android = harness(platform = SettingPlatform.ANDROID, redesign = true)
            android.settings.state.value = AppSettings(strictDohEnabled = true)
            advanceUntilIdle()
            android.model.onIntent(SettingsIntent.OpenLink("help"))
            android.model.onIntent(SettingsIntent.OpenLink("github"))
            advanceUntilIdle()
            assertNull(android.page().request)
            assertEquals(SettingsNotice.Plain(SettingsCopy.LINK_DNS), android.page().notice)
            android.model.onIntent(SettingsIntent.OpenLink("history"))
            advanceUntilIdle()
            assertEquals(SettingsRequest.OpenHistory, android.page().request)
            assertEquals(SettingsNotice.Plain(SettingsCopy.LINK_DNS), android.page().notice)

            val ios = harness(platform = SettingPlatform.IOS, redesign = true)
            ios.settings.state.value = AppSettings(strictDohEnabled = true)
            advanceUntilIdle()
            ios.model.onIntent(SettingsIntent.OpenLink("help"))
            advanceUntilIdle()
            assertNull(ios.page().request)
            assertEquals(SettingsNotice.Plain(SettingsCopy.LINK_DNS), ios.page().notice)
            ios.model.onIntent(SettingsIntent.OpenLink("github"))
            advanceUntilIdle()
            assertEquals(SettingsNotice.Plain(SettingsCopy.LINK_DNS), ios.page().notice)
            assertFalse(ios.settings.state.value.allowsSystemNetworkFeatures)
        }

    @Test
    fun strictDnsNoticeSurvivesARefreshAndClearsWhenStrictDnsTurnsOff() =
        runOnMain {
            val android = harness(platform = SettingPlatform.ANDROID, redesign = true)
            android.settings.state.value = AppSettings(strictDohEnabled = true)
            advanceUntilIdle()
            android.model.onIntent(SettingsIntent.OpenLink("help"))
            advanceUntilIdle()
            assertEquals(SettingsNotice.Plain(SettingsCopy.LINK_DNS), android.page().notice)

            android.model.onIntent(SettingsIntent.Query("help"))
            android.services.fallback.value = true
            advanceUntilIdle()
            assertEquals(SettingsNotice.Plain(SettingsCopy.LINK_DNS), android.page().notice)

            android.model.onIntent(SettingsIntent.OpenLink("history"))
            advanceUntilIdle()
            assertEquals(SettingsRequest.OpenHistory, android.page().request)
            assertEquals(SettingsNotice.Plain(SettingsCopy.LINK_DNS), android.page().notice)

            android.model.onIntent(SettingsIntent.Toggle("strictDns"))
            advanceUntilIdle()
            assertNull(android.page().notice)
            assertFalse(android.settings.state.value.strictDohEnabled)
        }
}

private fun links(device: SettingPlatform): List<SettingRow> =
    SettingsCatalog.rows(SettingsSnapshot(AppSettings.Default, device)).filter { it.value is SettingValue.Link }
