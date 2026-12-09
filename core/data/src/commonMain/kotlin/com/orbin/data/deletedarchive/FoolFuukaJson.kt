package com.orbin.data.deletedarchive

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** FoolFuuka encodes the same field as a JSON string or a JSON number, depending on the archive. */
internal fun JsonObject.text(key: String): String? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (primitive is JsonNull) return null
    return primitive.content.takeIf { it.isNotBlank() }
}

internal fun JsonObject.long(key: String): Long? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (primitive is JsonNull) return null
    return primitive.content.toLongOrNull()
}

internal fun JsonObject.flag(key: String): Boolean {
    val primitive = this[key] as? JsonPrimitive ?: return false
    if (primitive is JsonNull) return false
    val content = primitive.content
    return content == "1" || content.equals("true", ignoreCase = true)
}

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.postList(): List<JsonObject> =
    when (val posts = this["posts"]) {
        is JsonArray -> posts.mapNotNull { it as? JsonObject }
        is JsonObject -> posts.values.mapNotNull { it as? JsonObject }
        else -> emptyList()
    }
