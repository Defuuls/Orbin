package com.orbin.app.pulse

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.Clip
import com.orbin.core.testing.MainDispatcherRule
import com.orbin.core.testing.repository.FakeBookmarkRepository
import com.orbin.core.testing.repository.FakeClipRepository
import com.orbin.core.testing.repository.FakeHistoryRepository
import com.orbin.core.testing.repository.FakeSavedThreadRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PulseLibraryViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val clips = FakeClipRepository()

    private fun viewModel(repository: FakeClipRepository = clips) =
        PulseLibraryViewModel(
            FakeBookmarkRepository(),
            FakeSavedThreadRepository(),
            FakeHistoryRepository(),
            repository,
        )

    @Test
    fun clippingASafeLinkStoresItWithItsSource() =
        runTest {
            val viewModel = viewModel()
            viewModel.clips.launchIn(backgroundScope)

            viewModel.clip("https://example.com/a", "/g/ 42")

            val stored = viewModel.clips.first { it.isNotEmpty() }.single()
            assertThat(stored.url).isEqualTo("https://example.com/a")
            assertThat(stored.title).isEqualTo("example.com/a")
            assertThat(stored.source).isEqualTo("/g/ 42")
        }

    @Test
    fun clippingTheSameLinkTwiceKeepsOne() =
        runTest {
            val viewModel = viewModel()
            viewModel.clips.launchIn(backgroundScope)

            viewModel.clip("https://example.com/a", "/g/ 1")
            viewModel.clip("https://example.com/a", "/g/ 2")

            val all = viewModel.clips.first { it.isNotEmpty() }
            assertThat(all).hasSize(1)
            assertThat(all.single().source).isEqualTo("/g/ 1")
        }

    @Test
    fun anUnsafeLinkIsNeverStored() =
        runTest {
            val viewModel = viewModel()
            viewModel.clips.launchIn(backgroundScope)

            viewModel.clip("javascript:alert(1)", "/g/ 1")
            viewModel.clip("http://example.com", "/g/ 1")

            assertThat(clips.observeClips().first()).isEmpty()
        }

    @Test
    fun existingClipsAreListed() =
        runTest {
            val seeded = FakeClipRepository(listOf(Clip("https://a.com", "a", "", 1L)))
            val viewModel = viewModel(seeded)
            viewModel.clips.launchIn(backgroundScope)

            assertThat(viewModel.clips.first { it.isNotEmpty() }.map { it.url }).containsExactly("https://a.com")
        }
}
