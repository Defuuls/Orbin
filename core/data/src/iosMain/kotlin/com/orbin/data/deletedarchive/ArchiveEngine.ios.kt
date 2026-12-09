package com.orbin.data.deletedarchive

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.engine.darwin.KtorNSURLSessionDelegate
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSHTTPCookieAcceptPolicy
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration

/**
 * The archive engine. An ephemeral session of its own: no cookie storage, cookies are not
 * accepted or set, and nothing is written to the URL cache. This is not the shared URLSession.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun archiveDarwinEngine(): HttpClientEngine {
    val configuration =
        NSURLSessionConfiguration.ephemeralSessionConfiguration.apply {
            HTTPShouldSetCookies = false
            HTTPCookieAcceptPolicy = NSHTTPCookieAcceptPolicy.NSHTTPCookieAcceptPolicyNever
            setHTTPCookieStorage(null)
            setURLCache(null)
            setRequestCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
        }
    val delegate = KtorNSURLSessionDelegate()
    val session =
        NSURLSession.sessionWithConfiguration(
            configuration,
            delegate,
            delegateQueue = null,
        )
    return Darwin.create {
        usePreconfiguredSession(session, delegate)
    }
}

/** Archive requests on iOS. The shared client, and its cookie store, are not used. */
fun archiveHttpClient(): HttpClient = archiveHttpClient(archiveDarwinEngine())
