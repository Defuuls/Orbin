package com.orbin.network.archive

import okhttp3.CookieJar
import okhttp3.OkHttpClient

/**
 * The shared client with its [com.orbin.network.interceptor.InMemoryCookieJar] removed.
 * Archive requests use this, so a clearance cookie is neither sent nor stored.
 */
fun OkHttpClient.forDeletedThreadArchives(): OkHttpClient = newBuilder().cookieJar(CookieJar.NO_COOKIES).build()
