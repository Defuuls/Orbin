package com.orbin.app.navigation

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.orbin.platform.AndroidShareSheet
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class RedesignThreadShareTest {
    @Test
    fun anEmptyShareOpensNoSheet() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        assertThat(shareThreadPage(AndroidShareSheet(app), "")).isFalse()
        assertThat(shareThreadPage(AndroidShareSheet(app), "   ")).isFalse()
        assertThat(shadowOf(app).nextStartedActivity).isNull()
    }
}
