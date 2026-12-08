package com.orbin.presentation.firstrun

import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/**
 * Whether this cold start should open first run.
 *
 * The same reconciliation as Android's startup path: read the follows once, and write
 * [com.orbin.core.model.AppSettings.onboardingCompleted] so it matches them. A reader who already
 * follows a board is set up. A reader with no follows is not. A failed write still follows the
 * boards, so an existing reader is not shown first run on every launch.
 */
@Suppress("TooGenericExceptionCaught")
suspend fun readerNeedsFirstRun(
    settingsRepository: SettingsRepository,
    registry: ProviderRegistry,
    boardPreferences: BoardPreferencesRepository,
): Boolean {
    val completed = settingsRepository.settings.first().onboardingCompleted
    val providers = registry.all()
    val hasFeedBoards =
        providers.isNotEmpty() &&
            combine(
                providers.map { provider ->
                    boardPreferences.observeSubscribedBoards(provider.metadata.id)
                },
            ) { sets -> sets.any { boards -> boards.isNotEmpty() } }.first()
    if (completed != hasFeedBoards) {
        try {
            settingsRepository.setOnboardingCompleted(hasFeedBoards)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The next launch can persist it. The decision still follows the boards.
        }
    }
    // After the write, "setup is incomplete" and "no follows" are the same fact.
    return !hasFeedBoards
}
