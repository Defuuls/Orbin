package com.orbin.app.ch

import com.orbin.network.DohFallbackTracker
import com.orbin.network.MediaResponseCache
import com.orbin.network.NetworkConfigProvider
import com.orbin.network.di.BaseOkHttp
import com.orbin.network.di.NetworkModule
import com.orbin.network.di.VideoOkHttp
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import io.ktor.client.HttpClient
import okhttp3.OkHttpClient
import javax.inject.Singleton

/**
 * The real network graph, with one addition for the video characterization (CH) scenarios: the
 * video client also trusts [ChOrigin]'s test certificate and resolves [ChOrigin.HOST] to loopback.
 *
 * Every provider delegates to [NetworkModule], so the request policy, interceptors and DoH stay the
 * production ones. Only a request to [ChOrigin.HOST] behaves differently, and no other test uses
 * that host. The video client is built by [NetworkModule.providesVideoOkHttpClient] itself, on a
 * base that differs from production only in DNS and trust, so the stack under test is the real one.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [NetworkModule::class])
object ChNetworkModule {
    @Provides
    @Singleton
    @BaseOkHttp
    fun base(
        configProvider: NetworkConfigProvider,
        dohFallbackTracker: DohFallbackTracker,
        mediaCache: MediaResponseCache,
    ): OkHttpClient = NetworkModule.providesOkHttpClient(configProvider, dohFallbackTracker, mediaCache)

    @Provides
    @Singleton
    fun http(
        @BaseOkHttp client: OkHttpClient,
        configProvider: NetworkConfigProvider,
    ): HttpClient = NetworkModule.providesHttpClient(client, configProvider)

    @Provides
    @Singleton
    @VideoOkHttp
    fun video(
        @BaseOkHttp base: OkHttpClient,
        mediaCache: MediaResponseCache,
    ): OkHttpClient = NetworkModule.providesVideoOkHttpClient(ChOrigin.trusting(base), mediaCache)
}
