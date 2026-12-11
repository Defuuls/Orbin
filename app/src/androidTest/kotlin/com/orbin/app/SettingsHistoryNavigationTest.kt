package com.orbin.app

import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.orbin.app.navigation.Route
import com.orbin.app.settings.SettingsRoute
import com.orbin.core.model.ProviderId
import com.orbin.core.testing.repository.FakeBookmarkRepository
import com.orbin.core.testing.repository.FakeDownloadRepository
import com.orbin.core.testing.repository.FakeHistoryRepository
import com.orbin.core.testing.repository.FakeProviderRegistry
import com.orbin.core.testing.repository.FakeSearchRepository
import com.orbin.core.testing.repository.FakeSettingsRepository
import com.orbin.core.testing.repository.FakeUpdateRepository
import com.orbin.domain.repository.InMemoryThreadMemoryRepository
import com.orbin.domain.repository.UserSiteRepository
import com.orbin.domain.sites.AddSiteUseCase
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingsServices
import com.orbin.presentation.settings.SettingsStores
import com.orbin.presentation.settings.SettingsViewModel
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.SiteDetection
import com.orbin.provider.api.SiteDetector
import com.orbin.provider.api.UserSite
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Settings → History on the redesigned screen. [redesign] is passed in, so the check does not
 * follow [com.orbin.presentation.flags.ScreenFlags.SETTINGS].
 */
@RunWith(AndroidJUnit4::class)
class SettingsHistoryNavigationTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun openingHistoryFromSettingsShowsHistory() {
        lateinit var controller: NavHostController
        compose.setContent {
            val navigation = rememberNavController()
            controller = navigation
            val model =
                remember {
                    SettingsViewModel(
                        sites = FakeProviderRegistry(),
                        stores = stores(),
                        services = object : SettingsServices {},
                        device = SettingPlatform.ANDROID,
                        versionName = "test",
                        redesign = true,
                    )
                }
            NavHost(navigation, startDestination = Route.Settings) {
                composable<Route.Settings> {
                    SettingsRoute(
                        model = model,
                        onHistory = { navigation.navigate(Route.History) },
                    )
                }
                composable<Route.History> {
                    Text("Browsing history")
                }
            }
        }

        compose.waitUntil(READY_TIMEOUT_MS) {
            compose.onAllNodesWithContentDescription("Search settings").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Search settings").performTextInput("History")
        compose.waitForIdle()
        compose.onNodeWithTag("settings-link-history").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Browsing history").assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(controller.currentDestination!!.hasRoute(Route.History::class))
        }
    }
}

private fun stores(): SettingsStores {
    val registry = FakeProviderRegistry()
    val sites = IdleUserSites()
    return SettingsStores(
        repository = FakeSettingsRepository(),
        history = FakeHistoryRepository(),
        search = FakeSearchRepository(),
        downloads = FakeDownloadRepository(),
        memory = InMemoryThreadMemoryRepository(),
        bookmarks = FakeBookmarkRepository(),
        userSites = sites,
        addSite = AddSiteUseCase(registry, sites, SiteDetector { SiteDetection.Found(EngineKind.VICHAN) }),
        updates = FakeUpdateRepository(),
    )
}

private class IdleUserSites : UserSiteRepository {
    override val sites = MutableStateFlow<List<UserSite>>(emptyList())

    override suspend fun add(site: UserSite): Boolean = true

    override suspend fun remove(id: ProviderId) = Unit
}

private const val READY_TIMEOUT_MS = 5_000L
