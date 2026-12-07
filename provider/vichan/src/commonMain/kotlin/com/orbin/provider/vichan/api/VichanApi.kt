package com.orbin.provider.vichan.api

import com.orbin.provider.common.getBoundedJson
import com.orbin.provider.common.requireSafeBoardSegment
import com.orbin.provider.vichan.ThreadPath
import io.ktor.client.HttpClient
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * The vichan/4chan JSON API. The base URL is supplied per provider instance (see
 * [com.orbin.provider.vichan.VichanSite]); paths are relative to it.
 */
interface VichanApi {
    /** Site-wide board list. Not all engines expose this; callers handle a 404 gracefully. */
    suspend fun boards(): VichanBoardsResponse

    /** Full catalog (all pages) for a board. */
    suspend fun catalog(board: String): List<VichanCatalogPage>

    /** OP numbers retained by 4chan's read-only archive for boards that enable it. */
    suspend fun archive(board: String): List<Long>

    /** A single thread by its OP number. */
    suspend fun thread(
        board: String,
        no: Long,
    ): VichanThreadResponse
}

/**
 * [VichanApi] over Ktor, so the same code runs on Android (OkHttp engine) and iOS (Darwin engine).
 *
 * Non-2xx responses surface as Ktor's `ResponseException` and transport failures as `IOException`;
 * [com.orbin.provider.vichan.VichanProvider] maps both to the provider contract.
 */
class KtorVichanApi(
    private val client: HttpClient,
    private val baseUrl: String,
    private val json: Json,
    private val threadPath: ThreadPath,
) : VichanApi {
    override suspend fun boards(): VichanBoardsResponse = get(VichanBoardsResponse.serializer(), "boards.json")

    override suspend fun catalog(board: String): List<VichanCatalogPage> {
        requireSafeBoardSegment(board)
        return get(ListSerializer(VichanCatalogPage.serializer()), board, "catalog.json")
    }

    override suspend fun archive(board: String): List<Long> {
        requireSafeBoardSegment(board)
        return get(ListSerializer(Long.serializer()), board, "archive.json")
    }

    override suspend fun thread(
        board: String,
        no: Long,
    ): VichanThreadResponse {
        requireSafeBoardSegment(board)
        return get(VichanThreadResponse.serializer(), board, threadPath.segment, "$no.json")
    }

    private suspend fun <T> get(
        deserializer: DeserializationStrategy<T>,
        vararg path: String,
    ): T = client.getBoundedJson(json, deserializer, baseUrl, path.toList())
}
