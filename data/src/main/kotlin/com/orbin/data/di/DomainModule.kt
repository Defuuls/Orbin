package com.orbin.data.di

import android.content.Context
import com.orbin.data.backup.BackupService
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.ManagedMediaFiles
import com.orbin.domain.repository.MediaLibraryRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.repository.ThreadMemoryRepository
import com.orbin.domain.repository.ThreadRepository
import com.orbin.domain.usecase.BuildReplyGraphUseCase
import com.orbin.domain.usecase.ObserveActiveProviderUseCase
import com.orbin.domain.usecase.ObserveThreadUseCase
import com.orbin.provider.api.ProviderRegistry
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

/**
 * Hilt bindings for the domain use cases and data-layer services.
 *
 * `:domain` is shared with iOS and so carries no DI annotations; the Android graph builds its use
 * cases here instead of through `@Inject` constructors. Each is stateless, so none is scoped.
 */
@Module
@InstallIn(SingletonComponent::class)
object DomainModule {
    @Provides
    fun providesObserveActiveProvider(
        registry: ProviderRegistry,
        settingsRepository: SettingsRepository,
    ) = ObserveActiveProviderUseCase(registry, settingsRepository)

    @Provides
    fun providesObserveThread(threadRepository: ThreadRepository) = ObserveThreadUseCase(threadRepository)

    @Provides
    fun providesBuildReplyGraph() = BuildReplyGraphUseCase()

    @Provides
    @Suppress("LongParameterList")
    fun providesBackupService(
        settingsRepository: SettingsRepository,
        boardPreferences: BoardPreferencesRepository,
        bookmarkRepository: BookmarkRepository,
        searchRepository: SearchRepository,
        registry: ProviderRegistry,
        historyRepository: HistoryRepository,
        threadMemoryRepository: ThreadMemoryRepository,
        mediaLibraryRepository: MediaLibraryRepository,
        managedMediaFiles: ManagedMediaFiles,
        @ApplicationContext context: Context,
    ) = BackupService(
        settingsRepository = settingsRepository,
        boardPreferences = boardPreferences,
        bookmarkRepository = bookmarkRepository,
        searchRepository = searchRepository,
        registry = registry,
        historyRepository = historyRepository,
        threadMemoryRepository = threadMemoryRepository,
        mediaLibraryRepository = mediaLibraryRepository,
        managedMediaFiles = managedMediaFiles,
        context = context,
    )
}
