package com.drift.stream.data.local.db

internal sealed interface JsonVal {
    data class Obj(
        val entries: Map<String, JsonVal>,
    ) : JsonVal

    data class Arr(
        val items: List<JsonVal>,
    ) : JsonVal

    data class Str(
        val value: String,
    ) : JsonVal

    data class Prim(
        val raw: String,
    ) : JsonVal

    data object Null : JsonVal
}

internal fun parseJson(input: String): JsonVal = JsonCursor(input).parseRoot()

internal fun JsonVal.asObj(): JsonVal.Obj = this as JsonVal.Obj

internal fun JsonVal.asArr(): JsonVal.Arr = this as JsonVal.Arr

internal fun JsonVal.asStr(): String = (this as JsonVal.Str).value

internal fun JsonVal.asBool(): Boolean = (this as JsonVal.Prim).raw.toBooleanStrict()

internal fun JsonVal.asInt(): Int = (this as JsonVal.Prim).raw.toInt()

private class JsonCursor(
    private val text: String,
) {
    private var pos = 0

    fun parseRoot(): JsonVal {
        val result = parseValue()
        skipWhitespace()
        check(pos == text.length) { "Trailing characters at index $pos" }
        return result
    }

    private fun parseValue(): JsonVal {
        skipWhitespace()
        check(pos < text.length) { "Unexpected end of JSON" }
        return when (text[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> JsonVal.Str(parseString())
            'n' -> parseNull()
            else -> parsePrimitive()
        }
    }

    private fun parseObject(): JsonVal.Obj {
        pos++
        val map = linkedMapOf<String, JsonVal>()
        skipWhitespace()
        if (peek() == '}') {
            pos++
            return JsonVal.Obj(map)
        }
        while (true) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            expect(':')
            map[key] = parseValue()
            skipWhitespace()
            when (peek()) {
                ',' -> {
                    pos++
                }

                '}' -> {
                    pos++
                    return JsonVal.Obj(map)
                }

                else -> {
                    error("Expected ',' or '}' in object at index $pos")
                }
            }
        }
    }

    private fun parseArray(): JsonVal.Arr {
        pos++
        val list = mutableListOf<JsonVal>()
        skipWhitespace()
        if (peek() == ']') {
            pos++
            return JsonVal.Arr(list)
        }
        while (true) {
            list.add(parseValue())
            skipWhitespace()
            when (peek()) {
                ',' -> {
                    pos++
                }

                ']' -> {
                    pos++
                    return JsonVal.Arr(list)
                }

                else -> {
                    error("Expected ',' or ']' in array at index $pos")
                }
            }
        }
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (pos < text.length) {
            val ch = text[pos++]
            when (ch) {
                '"' -> {
                    return sb.toString()
                }

                '\\' -> {
                    check(pos < text.length) { "Unterminated escape sequence" }
                    sb.append(readEscapedChar())
                }

                else -> {
                    sb.append(ch)
                }
            }
        }
        error("Unterminated string literal")
    }

    private fun readEscapedChar(): Char =
        when (val esc = text[pos++]) {
            '"', '\\', '/' -> esc
            'b' -> '\b'
            'f' -> '\u000C'
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            'u' -> readUnicodeEscape()
            else -> error("Invalid escape '\\$esc' at $pos")
        }

    private fun readUnicodeEscape(): Char {
        val hex = text.substring(pos, pos + HEX_DIGITS)
        pos += HEX_DIGITS
        return hex.toInt(HEX_RADIX).toChar()
    }

    private fun parseNull(): JsonVal.Null {
        check(text.startsWith("null", pos)) { "Invalid token at $pos" }
        pos += NULL_LEN
        return JsonVal.Null
    }

    private fun parsePrimitive(): JsonVal.Prim {
        val start = pos
        while (pos < text.length && text[pos] !in DELIMITERS) {
            pos++
        }
        check(pos > start) { "Empty token at $pos" }
        return JsonVal.Prim(text.substring(start, pos))
    }

    private fun skipWhitespace() {
        while (pos < text.length && text[pos].isWhitespace()) {
            pos++
        }
    }

    private fun expect(expected: Char) {
        check(pos < text.length && text[pos] == expected) {
            "Expected '$expected' at index $pos"
        }
        pos++
    }

    private fun peek(): Char {
        check(pos < text.length) { "Unexpected end of JSON" }
        return text[pos]
    }

    private companion object {
        const val HEX_DIGITS = 4
        const val HEX_RADIX = 16
        const val NULL_LEN = 4
        val DELIMITERS = setOf(',', '}', ']', ' ', '\t', '\r', '\n')
    }
}
