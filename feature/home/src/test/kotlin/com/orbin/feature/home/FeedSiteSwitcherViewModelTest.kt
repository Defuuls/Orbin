package com.orbin.feature.home

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.orbin.core.testing.MainDispatcherRule
import com.orbin.core.testing.repository.FakeImageBoardProvider
import com.orbin.core.testing.repository.FakeProviderRegistry
import org.junit.Rule
import org.junit.Test

class FeedSiteSwitcherViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `Home defaults to all sites and retains its source filter in saved state`() {
        val state = SavedStateHandle()
        val model = FeedSiteSwitcherViewModel(FakeProviderRegistry(), state)
        assertThat(model.activeProviderId.value).isNull()

        val source =
            model.sites.value
                .single()
                .id
        model.selectSite(source)
        val restored = FeedSiteSwitcherViewModel(FakeProviderRegistry(), state)
        assertThat(restored.activeProviderId.value).isEqualTo(source)

        restored.selectSite(null)
        assertThat(restored.activeProviderId.value).isNull()
    }

    @Test
    fun `favorites scope restores independently and selecting a site returns to follows`() {
        val state = SavedStateHandle()
        val model = FeedSiteSwitcherViewModel(FakeProviderRegistry(), state)
        model.selectFavorites()
        assertThat(model.favoritesOnly.value).isTrue()
        assertThat(model.activeProviderId.value).isNull()
        val restored = FeedSiteSwitcherViewModel(FakeProviderRegistry(), state)
        assertThat(restored.favoritesOnly.value).isTrue()
        restored.selectSite(
            restored.sites.value
                .single()
                .id,
        )
        assertThat(restored.favoritesOnly.value).isFalse()
    }

    @Test
    fun `unregistered site filters are ignored`() {
        val model = FeedSiteSwitcherViewModel(FakeProviderRegistry(), SavedStateHandle())
        model.selectSite("missing")
        assertThat(model.activeProviderId.value).isNull()
    }

    @Test
    fun `the site list follows sites being added and removed`() {
        val registry = FakeProviderRegistry(FakeImageBoardProvider(id = "fourchan", displayName = "4chan"))
        val model = FeedSiteSwitcherViewModel(registry, SavedStateHandle())

        val added = FakeImageBoardProvider(id = "site:example.org", displayName = "example.org")
        registry.setSites(registry.all() + added)
        assertThat(model.sites.value.map { it.id }).containsExactly("fourchan", "site:example.org").inOrder()
        model.selectSite("site:example.org")
        assertThat(model.activeProviderId.value).isEqualTo("site:example.org")

        // Removing the selected site falls back to all sites, and it can't be selected again.
        registry.setSites(registry.all() - added)
        assertThat(model.sites.value.map { it.id }).containsExactly("fourchan")
        assertThat(model.activeProviderId.value).isNull()
        model.selectSite("site:example.org")
        assertThat(model.activeProviderId.value).isNull()
    }
}
