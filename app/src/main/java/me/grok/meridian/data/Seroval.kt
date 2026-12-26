package me.grok.meridian.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Minimal encoder/decoder for the seroval JSON dialect used by TanStack Start
 * server functions on dailybriefing-fa.grok.me.
 *
 * Type tags observed on the live desk:
 * - 0 number, 1 string, 2 special (0 null, 1 undefined, 2 true, 3 false),
 * - 9 array, 10/11 object, 25 error.
 */
object Seroval {
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(text: String): JsonElement = decode(json.parseToJsonElement(text))

    fun decode(element: JsonElement): JsonElement {
        val refs = mutableMapOf<Int, JsonElement>()
        val node = unwrapEnvelope(element)
        return decodeNode(node, refs)
    }

    private fun unwrapEnvelope(element: JsonElement): JsonElement {
        val obj = element as? JsonObject ?: return element
        val inner = obj["t"]
        return if (inner is JsonObject && obj.containsKey("f")) inner else element
    }

    fun decodeResult(text: String): JsonElement {
        val root = decode(text)
        val obj = root as? JsonObject ?: return root
        obj["error"]?.let { err ->
            if (err !is JsonNull) {
                val message = (err as? JsonObject)
                    ?.get("message")
                    ?.let { (it as? JsonPrimitive)?.contentOrNull ?: it.toString() }
                    ?: err.toString()
                throw MeridianException(message)
            }
        }
        return obj["result"] ?: root
    }

    fun encodeUndefined(): String = """{"t":{"t":2,"s":1},"f":127,"m":[]}"""

    fun encodeData(data: JsonObject?): String {
        val payload = buildJsonObject {
            put(
                "t",
                buildJsonObject {
                    put("t", 10)
                    put("i", 0)
                    put(
                        "p",
                        buildJsonObject {
                            put("k", buildJsonArray { add(JsonPrimitive("data")) })
                            put(
                                "v",
                                buildJsonArray {
                                    add(if (data == null) special(1) else encodeValue(data, 1).first)
                                },
                            )
                        },
                    )
                    put("o", 0)
                },
            )
            put("f", 127)
            put("m", JsonArray(emptyList()))
        }
        return payload.toString()
    }

    fun encodeDataMap(values: Map<String, Any?>): String {
        val obj = buildJsonObject {
            values.forEach { (key, value) ->
                when (value) {
                    null -> put(key, JsonNull)
                    is String -> put(key, value)
                    is Int -> put(key, value)
                    is Long -> put(key, value)
                    is Double -> put(key, value)
                    is Boolean -> put(key, value)
                    else -> put(key, value.toString())
                }
            }
        }
        return encodeData(obj)
    }

    private fun encodeValue(element: JsonElement, nextId: Int): Pair<JsonElement, Int> {
        var id = nextId
        return when (element) {
            is JsonNull -> special(0) to id
            is JsonPrimitive -> {
                when {
                    element.isString -> buildJsonObject {
                        put("t", 1)
                        put("s", element.content)
                    } to id
                    element.booleanOrNull != null -> special(if (element.booleanOrNull == true) 2 else 3) to id
                    element.longOrNull != null -> buildJsonObject {
                        put("t", 0)
                        put("s", element.longOrNull!!)
                    } to id
                    element.doubleOrNull != null -> buildJsonObject {
                        put("t", 0)
                        put("s", element.doubleOrNull!!)
                    } to id
                    else -> buildJsonObject {
                        put("t", 1)
                        put("s", element.content)
                    } to id
                }
            }
            is JsonArray -> {
                val self = id++
                val items = mutableListOf<JsonElement>()
                element.forEach { child ->
                    val encoded = encodeValue(child, id)
                    items += encoded.first
                    id = encoded.second
                }
                buildJsonObject {
                    put("t", 9)
                    put("i", self)
                    put("a", JsonArray(items))
                } to id
            }
            is JsonObject -> {
                val self = id++
                val keys = element.keys.toList()
                val values = mutableListOf<JsonElement>()
                keys.forEach { key ->
                    val encoded = encodeValue(element.getValue(key), id)
                    values += encoded.first
                    id = encoded.second
                }
                buildJsonObject {
                    put("t", 10)
                    put("i", self)
                    put(
                        "p",
                        buildJsonObject {
                            put("k", JsonArray(keys.map { JsonPrimitive(it) }))
                            put("v", JsonArray(values))
                        },
                    )
                    put("o", 0)
                } to id
            }
        }
    }

    private fun special(code: Int): JsonObject = buildJsonObject {
        put("t", 2)
        put("s", code)
    }

    private fun decodeNode(element: JsonElement, refs: MutableMap<Int, JsonElement>): JsonElement {
        val obj = element as? JsonObject ?: return element
        val tag = obj["t"]?.jsonPrimitive?.intOrNull ?: return element
        val id = obj["i"]?.jsonPrimitive?.intOrNull
        if (id != null && refs.containsKey(id) && tag != 0 && tag != 1 && tag != 2) {
            return refs.getValue(id)
        }
        val decoded = when (tag) {
            0 -> JsonPrimitive(obj["s"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0).let { number ->
                val raw = obj["s"]?.jsonPrimitive?.content ?: "0"
                if (raw.contains('.') || raw.contains('e', ignoreCase = true)) {
                    JsonPrimitive(raw.toDouble())
                } else {
                    raw.toLongOrNull()?.let { JsonPrimitive(it) } ?: number
                }
            }
            1 -> JsonPrimitive(obj["s"]?.jsonPrimitive?.content ?: "")
            2 -> when (obj["s"]?.jsonPrimitive?.intOrNull) {
                0, 1 -> JsonNull
                2 -> JsonPrimitive(true)
                3 -> JsonPrimitive(false)
                else -> JsonNull
            }
            9 -> {
                val array = JsonArray(emptyList())
                if (id != null) refs[id] = array
                val items = obj["a"]?.jsonArray?.map { decodeNode(it, refs) } ?: emptyList()
                JsonArray(items).also { if (id != null) refs[id] = it }
            }
            10, 11 -> {
                val placeholder = JsonObject(emptyMap())
                if (id != null) refs[id] = placeholder
                val props = obj["p"]?.jsonObject
                val keys = props?.get("k")?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
                val values = props?.get("v")?.jsonArray ?: JsonArray(emptyList())
                val map = linkedMapOf<String, JsonElement>()
                keys.forEachIndexed { index, key ->
                    map[key] = values.getOrNull(index)?.let { decodeNode(it, refs) } ?: JsonNull
                }
                JsonObject(map).also { if (id != null) refs[id] = it }
            }
            25 -> {
                val message = obj["s"]
                throw MeridianException(message?.toString() ?: "Seroval error")
            }
            else -> element
        }
        if (id != null) refs[id] = decoded
        return decoded
    }
}

class MeridianException(message: String, cause: Throwable? = null) : Exception(message, cause)
