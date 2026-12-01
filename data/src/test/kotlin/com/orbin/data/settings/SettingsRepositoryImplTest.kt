package com.orbin.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.FormFactor
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SharpPreviewsMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

private const val ROBOLECTRIC_SDK = 35

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [ROBOLECTRIC_SDK])
class SettingsRepositoryImplTest {
    @Test
    fun `fresh preferences start with the app defaults`() =
        runTest {
            assertThat(repository().settings.first()).isEqualTo(AppSettings.Default)
        }

    @Test
    fun `a stored NSFW hide choice from an older version is ignored`() =
        runTest {
            val older =
                repository { dataStore ->
                    dataStore.edit { it[booleanPreferencesKey("hide_nsfw_boards")] = true }
                }
            assertThat(older.settings.first()).isEqualTo(AppSettings.Default)
        }

    @Test
    fun `every app setting setter persists and reads back`() =
        runTest {
            val repository = repository()

            applyAllSettings(repository)

            assertThat(repository.settings.first()).isEqualTo(expectedSettings())
        }

    private suspend fun applyAllSettings(repository: SettingsRepositoryImpl) {
        repository.setCoverViolentMedia(false)
        repository.setDeepMediaScan(true)
        repository.setThemeMode(AppThemeMode.DARK)
        repository.setAmoled(true)
        repository.setBiometricLockEnabled(true)
        repository.setActiveProviderId(ProviderId("test-provider"))
        repository.setOnboardingCompleted(true)
        repository.setFeedColumns(FormFactor.FOLDABLE, 3)
        repository.setFeedColumns(FormFactor.TABLET, 4)
        repository.setSharpPreviews(SharpPreviewsMode.ALWAYS)
    }

    private fun expectedSettings(): AppSettings =
        AppSettings.Default.copy(
            coverViolentMedia = false,
            deepMediaScan = true,
            themeMode = AppThemeMode.DARK,
            amoled = true,
            biometricLockEnabled = true,
            activeProviderId = "test-provider",
            onboardingCompleted = true,
            unfoldedFeedColumns = 3,
            tabletFeedColumns = 4,
            sharpPreviews = SharpPreviewsMode.ALWAYS,
        )

    private suspend fun kotlinx.coroutines.test.TestScope.repository(
        prepare: suspend (DataStore<Preferences>) -> Unit = {},
    ): SettingsRepositoryImpl {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dataStore =
            PreferenceDataStoreFactory.create(scope = backgroundScope) {
                context.preferencesDataStoreFile("settings-${UUID.randomUUID()}")
            }
        prepare(dataStore)
        return SettingsRepositoryImpl(SettingsStore(dataStore), BoardPreferencesStore(dataStore))
    }
}
