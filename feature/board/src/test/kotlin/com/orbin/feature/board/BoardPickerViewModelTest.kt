package com.orbin.feature.board

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.AppSettings
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.testing.MainDispatcherRule
import com.orbin.core.testing.repository.FakeBoardRepository
import com.orbin.core.testing.repository.FakeImageBoardProvider
import com.orbin.core.testing.repository.FakeProviderRegistry
import com.orbin.core.testing.repository.FakeSettingsRepository
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class BoardPickerViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun nsfwBoardsAreListedWithoutConflatingSitesWithTheSameBoardPath() =
        runTest {
            val settings = FakeSettingsRepository(AppSettings.Default)
            val viewModel =
                BoardPickerViewModel(
                    FakeBoardRepository(
                        listOf(Board(BoardId("g"), "General"), Board(BoardId("other"), "Other", isNsfw = true)),
                    ),
                    registry(),
                    settings,
                )
            viewModel.options.filter { it.isNotEmpty() }.test {
                val visible = awaitItem()
                assertThat(visible).hasSize(4)
                assertThat(visible.filter { it.boardId == "g" }.map { it.providerId })
                    .containsExactly("fourchan", "bbwchan")
                assertThat(visible.map { it.boardId }).containsExactly("g", "g", "other", "other")
            }
        }

    @Test
    fun browserActionUsesTheOwningSiteAndIsAbsentForAnUnknownProvider() {
        val viewModel = BoardPickerViewModel(FakeBoardRepository(), registry(), FakeSettingsRepository())
        assertThat(viewModel.boardWebUrl("fourchan", "g")).isEqualTo("https://boards.4chan.org/g/")
        assertThat(viewModel.boardWebUrl("bbwchan", "g")).isEqualTo("https://example.org/g/")
        assertThat(viewModel.boardWebUrl("missing", "g")).isNull()
    }

    @Test
    fun boardChoicesFollowSitesBeingAddedAndRemoved() =
        runTest {
            val builtIn = FakeImageBoardProvider("fourchan", "4chan")
            val added = FakeImageBoardProvider("site:example.org", "example.org")
            val registry = FakeProviderRegistry(builtIn)
            val viewModel = BoardPickerViewModel(FakeBoardRepository(), registry, FakeSettingsRepository())
            viewModel.options.filter { it.isNotEmpty() }.test {
                assertThat(awaitItem().map { it.providerId }).containsExactly("fourchan")
                registry.setSites(listOf(builtIn, added))
                assertThat(awaitItem().map { it.providerId }).containsExactly("fourchan", "site:example.org")
                registry.setSites(listOf(builtIn))
                assertThat(awaitItem().map { it.providerId }).containsExactly("fourchan")
            }
            assertThat(viewModel.boardWebUrl("site:example.org", "g")).isNull()
        }

    private fun registry(): ProviderRegistry =
        object : ProviderRegistry {
            private val sites =
                listOf(FakeImageBoardProvider("fourchan", "4chan"), FakeImageBoardProvider("bbwchan", "BBWChan"))

            override fun all(): List<ImageBoardProvider> = sites

            override fun get(id: ProviderId): ImageBoardProvider? = sites.firstOrNull { it.metadata.id == id }

            override fun default(): ImageBoardProvider = sites.first()
        }
}
