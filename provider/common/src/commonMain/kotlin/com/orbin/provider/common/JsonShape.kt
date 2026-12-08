package com.orbin.provider.common

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Small checks of a JSON answer's shape, for engines recognising their own API in detection. */
object JsonShape {
    /** [text] as a JSON object, or null if it is not JSON or not an object. */
    fun objectOrNull(text: String?): JsonObject? =
        try {
            text?.let { Json.parseToJsonElement(it) } as? JsonObject
        } catch (
            @Suppress("SwallowedException") notJson: SerializationException,
        ) {
            null
        }

    /** [name] in this object as an array, or null. */
    fun JsonObject.array(name: String): JsonArray? = this[name] as? JsonArray

    /** [name] in this object as an object, or null. */
    fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject

    /** Whether [name] in this object is a string. */
    fun JsonObject.hasString(name: String): Boolean = (this[name] as? JsonPrimitive)?.isString == true

    /** Whether every element of this array is an object with a string [name]. */
    fun JsonArray.allObjectsWithString(name: String): Boolean =
        all { element: JsonElement -> (element as? JsonObject)?.hasString(name) == true }
}
