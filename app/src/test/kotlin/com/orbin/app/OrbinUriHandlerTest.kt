package com.orbin.app

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.AppSettings
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35])
class OrbinUriHandlerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val external = mutableListOf<String>()

    @Test
    fun `safe links open in the system browser, trimmed`() {
        handler { AppSettings() }.openUri(" https://example.org/a ")

        assertThat(external).containsExactly("https://example.org/a")
    }

    @Test
    fun `unsafe links open nowhere`() {
        val handler = handler { AppSettings() }
        listOf(
            "http://example.org",
            "javascript:alert(1)",
            "intent://x#Intent;end",
            "file:///x",
            "",
        ).forEach(handler::openUri)

        assertThat(external).isEmpty()
    }

    @Test
    fun `under strict encrypted DNS no link opens, read at tap time`() {
        var settings = AppSettings(strictDohEnabled = true)
        val handler = handler { settings }

        handler.openUri("https://example.org/a")
        assertThat(external).isEmpty()

        settings = settings.copy(strictDohEnabled = false)
        handler.openUri("https://example.org/a")
        assertThat(external).containsExactly("https://example.org/a")
    }

    private fun handler(settings: () -> AppSettings) =
        OrbinUriHandler(
            context,
            settings = settings,
            openExternal = {
                external += it
                true
            },
        )
}
