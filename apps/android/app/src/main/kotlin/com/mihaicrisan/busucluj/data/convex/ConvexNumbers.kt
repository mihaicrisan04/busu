package com.mihaicrisan.busucluj.data.convex

import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.json.jsonPrimitive

/**
 * `v.number()` is float64, so whole numbers arrive as `1.0` and the plain Int
 * decoder throws on them. The SDK's own `@ConvexNum` Int decoder doesn't help —
 * it only unwraps `{"$integer": …}` and passes primitives straight through.
 */
object ConvexInt : JsonTransformingSerializer<Int>(Int.serializer()) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        JsonPrimitive(element.jsonPrimitive.content.toDouble().toInt())

    override fun transformSerialize(element: JsonElement): JsonElement =
        JsonPrimitive(element.jsonPrimitive.content.toDouble())
}
