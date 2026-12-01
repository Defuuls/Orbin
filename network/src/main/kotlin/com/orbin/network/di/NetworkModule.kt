package com.orbin.network.di

import android.content.Context
import com.orbin.network.DohFallbackTracker
import com.orbin.network.MediaResponseCache
import com.orbin.network.NetworkConfigProvider
import com.orbin.network.dns.DynamicDns
import com.orbin.network.interceptor.HeadersInterceptor
import com.orbin.network.interceptor.HttpsOnlyInterceptor
import com.orbin.network.interceptor.InMemoryCookieJar
import com.orbin.network.interceptor.MediaResponseCacheInterceptor
import com.orbin.network.interceptor.PowBlockInterceptor
import com.orbin.network.interceptor.VideoRetryAfterInterceptor
import com.orbin.network.ktor.orbinHttpClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

/** Qualifies the base OkHttpClient shared by providers and image loaders. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class BaseOkHttp

/** Qualifies the OkHttpClient used exclusively for video/audio CDN requests. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class VideoOkHttp

/**
 * Provides the shared networking primitives: an [OkHttpClient]
 * configured for secure defaults (HTTPS-only, modern TLS, always-on DNS-over-HTTPS), the
 * user-agent interceptor and opt-in logging.
 *
 * A [NetworkConfigProvider] binding must be supplied by the app/data layer; :data provides one
 * backed by DataStore. A default fallback is provided here so the module is usable standalone
 * (and in tests) before settings exist.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    @BaseOkHttp
    fun providesOkHttpClient(
        @ApplicationContext context: Context,
        configProvider: NetworkConfigProvider,
        dohFallbackTracker: DohFallbackTracker,
        mediaCache: MediaResponseCache,
    ): OkHttpClient {
        val config = configProvider.current()
        val cookieJar = InMemoryCookieJar()

        // Certificate revocation is left to Android/Conscrypt. The old `ocsp.enable` /
        // `com.sun.security.enableCRLDP` System properties are HotSpot-only and never affected
        // this client; setting them here was misleading, so they are not touched.

        // Bootstrap client used only to resolve the DoH endpoint itself.
        val bootstrap =
            OkHttpClient
                .Builder()
                .connectTimeout(config.connectTimeoutSeconds, TimeUnit.SECONDS)
                .connectionSpecs(
                    listOf(
                        okhttp3.ConnectionSpec.RESTRICTED_TLS,
                        okhttp3.ConnectionSpec.MODERN_TLS,
                    ),
                ).build()

        // Browsing responses must not duplicate encrypted history in a plaintext disk cache.
        val legacyCache = File(context.cacheDir, "http-cache")
        check(!legacyCache.exists() || legacyCache.deleteRecursively()) { "Could not retire legacy HTTP cache" }

        // Always negotiate modern TLS. Cleartext is intentionally absent from the connection
        // specs so HTTPS-only remains a hard privacy boundary.
        val httpsOnly = HttpsOnlyInterceptor(configProvider)
        return OkHttpClient
            .Builder()
            .connectTimeout(config.connectTimeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(config.readTimeoutSeconds, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .connectionSpecs(
                listOf(
                    okhttp3.ConnectionSpec.RESTRICTED_TLS,
                    okhttp3.ConnectionSpec.MODERN_TLS,
                ),
            ).cookieJar(cookieJar)
            .cache(null)
            .addInterceptor(httpsOnly)
            .addNetworkInterceptor(httpsOnly)
            // Before HeadersInterceptor so that gate-clearance sub-requests still carry the
            // configured User-Agent and Accept headers.
            .addInterceptor(PowBlockInterceptor())
            .addInterceptor(HeadersInterceptor(configProvider))
            .addInterceptor(MediaResponseCacheInterceptor(mediaCache, cookieJar))
            .apply {
                dns(
                    DynamicDns(
                        configProvider = configProvider,
                        fallbackTracker = dohFallbackTracker,
                        encryptedDnsFactory = DynamicDns.encryptedDnsFactory(bootstrap),
                    ),
                )
                if (config.enableHttpLogging) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC },
                    )
                }
            }.build()
    }

    /**
     * The Ktor client the shared providers use, made by the same factory as iOS's, running on the
     * [BaseOkHttp] client. Its interceptors apply the shared request policy and POWBlock gate (and
     * DoH and cookies), so the Ktor plugins stay off. Ktor follows redirects itself and
     * refuses an HTTPS-to-HTTP downgrade.
     */
    @Provides
    @Singleton
    fun providesHttpClient(
        @BaseOkHttp client: OkHttpClient,
        configProvider: NetworkConfigProvider,
    ): HttpClient =
        orbinHttpClient(
            engine = OkHttp.create { preconfigured = client },
            configProvider = configProvider,
            engineAppliesPolicy = true,
        )

    @Provides
    @Singleton
    @VideoOkHttp
    fun providesVideoOkHttpClient(
        @BaseOkHttp base: OkHttpClient,
        mediaCache: MediaResponseCache,
    ): OkHttpClient =
        base
            .newBuilder()
            .apply { interceptors().removeAll { it is MediaResponseCacheInterceptor } }
            // Disable plaintext OkHttp caching; the encrypted media cache below handles full/range responses.
            .cache(null)
            // Keep video requests CDN-friendly even when the URL does not have a media extension.
            .addInterceptor { chain ->
                val req =
                    chain
                        .request()
                        .newBuilder()
                        .removeHeader("Cache-Control")
                        .removeHeader("Pragma")
                        .header("Accept", "video/webm,video/mp4,video/*,*/*;q=0.9")
                        // Preserve the same-origin Referer installed by HeadersInterceptor. Some
                        // imageboard media proxies reject hotlink-looking requests with a foreign
                        // referrer, and the previous hard-coded 4chan value broke those hosts.
                        .build()
                chain.proceed(req)
            }.addInterceptor(MediaResponseCacheInterceptor(mediaCache, base.cookieJar))
            .addInterceptor(VideoRetryAfterInterceptor())
            .build()
}
