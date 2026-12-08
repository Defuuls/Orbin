package com.orbin.provider.common

import com.orbin.provider.api.ProviderException
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.appendPathSegments
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import io.ktor.utils.io.readBuffer
import kotlinx.io.readByteArray
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json

/** The largest JSON body an engine reads. A board's whole catalog stays well under this. */
const val MAX_JSON_BYTES: Int = 16 * 1024 * 1024

/**
 * GETs [path] under [baseUrl] and decodes the body with [deserializer], reading at most [maxBytes].
 *
 * The body is streamed into a bounded buffer instead of Ktor's unbounded saved response, and an
 * error status is thrown as [ResponseException] before its body is read, so a hostile or broken
 * server cannot make the app buffer an arbitrarily large body. Use inside [providerCall], which
 * maps the failures to the provider contract.
 */
suspend fun <T> HttpClient.getBoundedJson(
    json: Json,
    deserializer: DeserializationStrategy<T>,
    baseUrl: String,
    path: List<String>,
    query: Map<String, String> = emptyMap(),
    maxBytes: Int = MAX_JSON_BYTES,
): T = json.decodeFromString(deserializer, getBoundedBytes(baseUrl, path, query, maxBytes).decodeToString())

/** The body of a GET of [path] under [baseUrl], at most [maxBytes] long; see [getBoundedJson]. */
suspend fun HttpClient.getBoundedBytes(
    baseUrl: String,
    path: List<String>,
    query: Map<String, String> = emptyMap(),
    maxBytes: Int = MAX_JSON_BYTES,
): ByteArray =
    prepareGet {
        // Keep both success and error bodies out of Ktor's unbounded saved-response path.
        expectSuccess = false
        url {
            takeFrom(baseUrl)
            appendPathSegments(path)
        }
        query.forEach { (name, value) -> parameter(name, value) }
    }.execute { response ->
        if (!response.status.isSuccess()) throw ResponseException(response, "")
        val channel = response.bodyAsChannel()
        val bytes = channel.readBuffer(maxBytes.toLong() + 1).readByteArray()
        if (bytes.size > maxBytes) {
            channel.cancel(null)
            throw ProviderException.Parse("Response exceeded maximum allowed size")
        }
        bytes
    }

/**
 * Rejects a board code that could change the request path: only letters, digits, `_` and `-`.
 * Throws [IllegalArgumentException], as an invalid argument is a caller bug, not a site failure.
 */
fun requireSafeBoardSegment(board: String) {
    require(board.isNotEmpty() && board.all { it.isLetterOrDigit() || it == '_' || it == '-' }) {
        "Invalid board code"
    }
}
