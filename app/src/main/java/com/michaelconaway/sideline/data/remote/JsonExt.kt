package com.michaelconaway.sideline.data.remote

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

// Tolerant readers for ESPN's unofficial API. ESPN omits keys freely and switches between strings and numbers,
// so every accessor returns null instead of throwing (the Kotlin twin of FlexString / FlexInt / Lossy on iOS).

internal operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)

internal val JsonElement?.obj: JsonObject? get() = this as? JsonObject

internal val JsonElement?.arr: List<JsonElement> get() = (this as? JsonArray) ?: emptyList()

/** A string, number or bool as a String. */
internal val JsonElement?.str: String?
    get() {
        val p = this as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        if (p.isString) return p.content
        p.doubleOrNull?.let { d ->
            return if (d == Math.rint(d) && kotlin.math.abs(d) < 1e15) d.toLong().toString() else d.toString()
        }
        return p.content
    }

/** An int, double or numeric string as an Int. */
internal val JsonElement?.int: Int?
    get() {
        val p = this as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        return p.content.toIntOrNull() ?: p.content.toDoubleOrNull()?.let { Math.round(it).toInt() }
    }

internal val JsonElement?.double: Double?
    get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toDoubleOrNull()

internal val JsonElement?.bool: Boolean?
    get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.booleanOrNull
