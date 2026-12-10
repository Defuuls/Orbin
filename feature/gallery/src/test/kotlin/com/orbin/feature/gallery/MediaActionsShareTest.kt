package com.orbin.feature.gallery

import android.app.Application
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class MediaActionsShareTest {
    @Test
    fun anEmptyShareOpensNoSheet() {
        val app = RuntimeEnvironment.getApplication()

        app.shareLink("")
        app.shareLink("   ")
        assertThat(shadowOf(app).nextStartedActivity).isNull()
    }
}
