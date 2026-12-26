package me.grok.meridian.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Parses the restricted JavaScript literals used for Meridian's bundled desk
 * records: objects with unquoted keys, arrays, numbers, booleans, null, and
 * backtick or quoted strings.
 */
class JsLiteralParser(private val src: String, start: Int = 0) {
    var index: Int = start
        private set

    fun parseValue(): JsonElement {
        skipWs()
        if (index >= src.length) error("Unexpected end of JavaScript literal")
        return when (val c = src[index]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '`', '"', '\'' -> JsonPrimitive(parseString())
            't' -> parseKeyword("true", JsonPrimitive(true))
            'f' -> parseKeyword("false", JsonPrimitive(false))
            'n' -> parseKeyword("null", JsonNull)
            '-', in '0'..'9' -> parseNumber()
            else -> error("Unexpected character '$c' at $index")
        }
    }

    private fun parseObject(): JsonObject {
        expect('{')
        val map = linkedMapOf<String, JsonElement>()
        skipWs()
        if (peek('}')) {
            index++
            return JsonObject(map)
        }
        while (true) {
            skipWs()
            val key = parseKey()
            skipWs()
            expect(':')
            map[key] = parseValue()
            skipWs()
            when {
                peek(',') -> {
                    index++
                    skipWs()
                    if (peek('}')) {
                        index++
                        break
                    }
                }
                peek('}') -> {
                    index++
                    break
                }
                else -> error("Expected ',' or '}' at $index")
            }
        }
        return JsonObject(map)
    }

    private fun parseArray(): JsonArray {
        expect('[')
        val items = mutableListOf<JsonElement>()
        skipWs()
        if (peek(']')) {
            index++
            return JsonArray(items)
        }
        while (true) {
            items += parseValue()
            skipWs()
            when {
                peek(',') -> {
                    index++
                    skipWs()
                    if (peek(']')) {
                        index++
                        break
                    }
                }
                peek(']') -> {
                    index++
                    break
                }
                else -> error("Expected ',' or ']' at $index")
            }
        }
        return JsonArray(items)
    }

    private fun parseKey(): String {
        skipWs()
        val c = src[index]
        if (c == '"' || c == '\'' || c == '`') return parseString()
        val start = index
        if (!isIdentStart(c)) error("Expected object key at $index")
        index++
        while (index < src.length && isIdentPart(src[index])) index++
        return src.substring(start, index)
    }

    private fun parseString(): String {
        val quote = src[index]
        index++
        val out = StringBuilder()
        while (index < src.length) {
            val c = src[index++]
            when {
                c == quote -> return out.toString()
                c == '\\' -> {
                    if (index >= src.length) error("Unterminated escape")
                    when (val e = src[index++]) {
                        '\\', '"', '\'', '`', '/' -> out.append(e)
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            val hex = src.substring(index, (index + 4).coerceAtMost(src.length))
                            index += 4
                            out.append(hex.toInt(16).toChar())
                        }
                        else -> out.append(e)
                    }
                }
                else -> out.append(c)
            }
        }
        error("Unterminated string")
    }

    private fun parseNumber(): JsonPrimitive {
        val start = index
        if (peek('-')) index++
        while (index < src.length && src[index].isDigit()) index++
        if (peek('.')) {
            index++
            while (index < src.length && src[index].isDigit()) index++
        }
        if (index < src.length && (src[index] == 'e' || src[index] == 'E')) {
            index++
            if (index < src.length && (src[index] == '+' || src[index] == '-')) index++
            while (index < src.length && src[index].isDigit()) index++
        }
        val raw = src.substring(start, index)
        return if (raw.contains('.') || raw.contains('e', true)) {
            JsonPrimitive(raw.toDouble())
        } else {
            JsonPrimitive(raw.toLong())
        }
    }

    private fun parseKeyword(word: String, value: JsonElement): JsonElement {
        if (!src.startsWith(word, index)) error("Expected $word at $index")
        index += word.length
        return value
    }

    private fun skipWs() {
        while (index < src.length && src[index].isWhitespace()) index++
    }

    private fun expect(c: Char) {
        skipWs()
        if (index >= src.length || src[index] != c) error("Expected '$c' at $index")
        index++
    }

    private fun peek(c: Char): Boolean = index < src.length && src[index] == c

    private fun isIdentStart(c: Char) = c.isLetter() || c == '_' || c == '$'
    private fun isIdentPart(c: Char) = isIdentStart(c) || c.isDigit()
}

fun parseJsLiteral(src: String, start: Int = 0): JsonElement = JsLiteralParser(src, start).parseValue()
