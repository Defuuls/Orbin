package com.orbin.data.deletedarchive

import com.orbin.core.model.ProviderId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * One shipped archive's published board list. Loaded from the committed JSON, never from the
 * network. [enabled] is not a field of the file: every shipped archive stays off until a reader
 * turns it on.
 */
internal data class DeletedThreadArchiveCatalog(
    val id: String,
    val name: String,
    val host: String,
    val mediaHosts: Set<String>,
    val source: String,
    val retrievedFrom: String,
    val fetched: String,
    val boards: Set<String>,
) {
    val providerId: ProviderId = ProviderId("archive:$id")

    val origin: String = "https://$host"

    fun allowsMediaHost(host: String): Boolean {
        val bare = host.trim().lowercase().removePrefix("www.")
        return bare in mediaHosts
    }
}

internal object ShippedDeletedThreadArchiveCatalogs {
    val all: List<DeletedThreadArchiveCatalog> =
        DeletedThreadArchiveCatalogJson.documents.map(::parseDeletedThreadArchiveCatalog)
}

internal fun parseDeletedThreadArchiveCatalog(text: String): DeletedThreadArchiveCatalog {
    val root = Json.parseToJsonElement(text) as? JsonObject ?: error("Archive board list is not a JSON object")
    val id = root.requiredText("id")
    val host = root.requiredText("host")
    val mediaHosts = root.requiredTexts("mediaHosts").map { it.lowercase() }.toSet()
    val boards = root.requiredTexts("boards").map { it.lowercase() }.toSet()
    val fetched = root.requiredText("fetched")
    val source = root.requiredText("source")
    val retrievedFrom = root.requiredText("retrievedFrom")
    require(ARCHIVE_ID.matches(id)) { "Unsafe archive id" }
    require(ARCHIVE_HOST.matches(host)) { "Unsafe archive host" }
    require(host.lowercase() in mediaHosts) { "Archive host must be an allowed media host" }
    require(mediaHosts.all { ARCHIVE_HOST.matches(it) }) { "Unsafe media host" }
    require(boards.isNotEmpty() && boards.all { ARCHIVE_BOARD.matches(it) }) { "Unsafe board list" }
    require(FETCHED_ON.matches(fetched)) { "Board list is missing the date it was fetched" }
    require(source.startsWith("https://")) { "Board list source must be an https URL" }
    require(retrievedFrom.startsWith("https://")) { "Board list retrieval URL must be https" }
    return DeletedThreadArchiveCatalog(
        id = id,
        name = root.requiredText("name"),
        host = host.lowercase(),
        mediaHosts = mediaHosts,
        source = source,
        retrievedFrom = retrievedFrom,
        fetched = fetched,
        boards = boards,
    )
}

private fun JsonObject.requiredText(key: String): String {
    val primitive = this[key] as? JsonPrimitive ?: error("Archive board list is missing $key")
    if (primitive is JsonNull || !primitive.isString) error("Archive board list $key must be a string")
    return primitive.content.takeIf { it.isNotBlank() } ?: error("Archive board list $key is blank")
}

private fun JsonObject.requiredTexts(key: String): List<String> {
    val array = this[key] as? JsonArray ?: error("Archive board list is missing $key")
    return array.map { element ->
        val primitive = element as? JsonPrimitive ?: error("Archive board list $key has a non-string")
        if (primitive is JsonNull || !primitive.isString) error("Archive board list $key must be strings")
        primitive.content.takeIf { it.isNotBlank() } ?: error("Archive board list $key has a blank entry")
    }
}

internal val ARCHIVE_BOARD = Regex("^[a-z0-9]+$")

private val ARCHIVE_ID = Regex("^[a-z0-9-]+$")

private val ARCHIVE_HOST = Regex("^[a-z0-9.-]+$")

private val FETCHED_ON = Regex("""^\d{4}-\d{2}-\d{2}$""")
